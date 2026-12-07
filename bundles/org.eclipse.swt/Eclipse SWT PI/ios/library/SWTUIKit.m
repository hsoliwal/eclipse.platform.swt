/* Copyright (c) 2026 Hitesh Soliwal and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *
 * Hand-written UIKit/CoreGraphics implementation, not SWT's generated os.c.
 * Its JNI declarations and event constants are generated from ios/OS.java by
 * javac -h. No SDL/OpenJDK Mobile/desktop Cocoa implementation is copied here.
 */
#import <UIKit/UIKit.h>
#import <CoreText/CoreText.h>
#import <QuartzCore/QuartzCore.h>
#include <limits.h>
#include <math.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "SWTUIKit.h"
#include "org_eclipse_swt_internal_ios_OS.h"

#define JNI(name) Java_org_eclipse_swt_internal_ios_OS_##name
#define SWT(name) org_eclipse_swt_internal_ios_OS_##name
#define JNI_ARGS JNIEnv *env, jclass clazz __attribute__((unused))

@class SWTUIKitView;
@class SWTUIKitImage;
@class SWTUIKitGraphics;

/* The handle owner uses parallel C arrays, without boxed keys or entry objects.
 * Strong slots start zeroed and are explicitly set to nil before old storage is
 * freed. Arrays retain their high-water capacity/generations across disconnects,
 * reuse vacant slots, and never make a disposed handle valid again. */
typedef struct {
	id __strong *values;
	uint32_t *generation;
	uint32_t *freeHeap;
	uint32_t length, capacity, freeCount;
	uint8_t kind;
} SWTHandleRegistry;

typedef enum { SWTRegistryOK, SWTRegistryMemory, SWTRegistryCapacity, SWTRegistryGeneration } SWTRegistryError;
#define SWT_SLOT_MASK UINT32_C(0x0fffffff)

static uint32_t swtRegistryIndex(SWTHandleRegistry *registry, jlong handle) {
	uint64_t token = (uint64_t)handle;
	uint32_t slot = (uint32_t)(token & SWT_SLOT_MASK);
	if (handle <= 0 || (token >> 60) != registry->kind || slot == 0 || slot > registry->length) return UINT32_MAX;
	uint32_t index = slot - 1;
	if (registry->values[index] == nil || registry->generation[index] != (uint32_t)(token >> 28)) return UINT32_MAX;
	return index;
}

static id swtRegistryGet(SWTHandleRegistry *registry, jlong handle) {
	uint32_t index = swtRegistryIndex(registry, handle);
	return index == UINT32_MAX ? nil : registry->values[index];
}

/* A parent-owned primitive min heap retains the first vacant handle slot.
 * Image, GC and UIView ownership remain unchanged; no entry objects are added. */
static void swtRegistryFreePush(SWTHandleRegistry *registry, uint32_t index) {
	uint32_t i = registry->freeCount++;
	while (i > 0) {
		uint32_t parent = (i - 1) >> 1;
		if (registry->freeHeap[parent] <= index) break;
		registry->freeHeap[i] = registry->freeHeap[parent];
		i = parent;
	}
	registry->freeHeap[i] = index;
}

static void swtRegistryFreePop(SWTHandleRegistry *registry) {
	uint32_t last = registry->freeHeap[--registry->freeCount], i = 0;
	while ((uint64_t)i * 2 + 1 < registry->freeCount) {
		uint32_t child = (i << 1) + 1;
		if (child + 1 < registry->freeCount &&
			registry->freeHeap[child + 1] < registry->freeHeap[child]) child++;
		if (last <= registry->freeHeap[child]) break;
		registry->freeHeap[i] = registry->freeHeap[child];
		i = child;
	}
	if (registry->freeCount != 0) registry->freeHeap[i] = last;
}

static jlong swtRegistryAdd(SWTHandleRegistry *registry, id value, SWTRegistryError *error) {
	*error = SWTRegistryOK;
	if (value == nil) { *error = SWTRegistryMemory; return 0; }
	uint32_t index = registry->freeCount == 0 ? registry->length : registry->freeHeap[0];
	if (index == registry->capacity) {
		if (registry->capacity == SWT_SLOT_MASK) { *error = SWTRegistryCapacity; return 0; }
		uint32_t capacity = registry->capacity == 0 ? 32 : (uint32_t)MIN((uint64_t)registry->capacity * 2, (uint64_t)SWT_SLOT_MASK);
		id __strong *values = (id __strong *)calloc(capacity, sizeof(id));
		uint32_t *generation = calloc(capacity, sizeof(uint32_t));
		uint32_t *freeHeap = calloc(capacity, sizeof(uint32_t));
		if (values == NULL || generation == NULL || freeHeap == NULL) {
			free(values); free(generation); free(freeHeap); *error = SWTRegistryMemory; return 0;
		}
		for (uint32_t i = 0; i < registry->length; i++) {
			values[i] = registry->values[i];
			registry->values[i] = nil;
			generation[i] = registry->generation[i];
		}
		if (registry->freeCount != 0)
			memcpy(freeHeap, registry->freeHeap, registry->freeCount * sizeof(uint32_t));
		free(registry->values); free(registry->generation); free(registry->freeHeap);
		registry->values = values; registry->generation = generation; registry->freeHeap = freeHeap;
		registry->capacity = capacity;
	}
	if (registry->generation[index] == UINT32_MAX) { *error = SWTRegistryGeneration; return 0; }
	if (registry->freeCount == 0) registry->length++; else swtRegistryFreePop(registry);
	registry->generation[index]++;
	registry->values[index] = value;
	uint64_t token = ((uint64_t)registry->kind << 60) | ((uint64_t)registry->generation[index] << 28) | (index + UINT64_C(1));
	return (jlong)token;
}

static void swtRegistryRemove(SWTHandleRegistry *registry, jlong handle) {
	uint32_t index = swtRegistryIndex(registry, handle);
	if (index != UINT32_MAX) {
		registry->values[index] = nil;
		swtRegistryFreePush(registry, index);
	}
}

static void swtRegistryClear(SWTHandleRegistry *registry) {
	for (uint32_t i = 0; i < registry->length; i++) {
		registry->values[i] = nil;
		registry->freeHeap[i] = i;
	}
	registry->freeCount = registry->length;
}

static JavaVM *swtVM;
/* All UIKit/sink fields below are accessed only on UIKit's main thread. */
static __weak UIView *swtRoot;
static BOOL swtHostTerminated;
static SWTHandleRegistry swtViews = {.kind = 1};
static jobject swtSink;
static jmethodID swtInput, swtTextChanged, swtResize, swtPaint, swtClose, swtLifecycle, swtAccessibility, swtTerminate;
static id swtActiveObserver, swtInactiveObserver, swtTerminationObserver;
/* Images and graphics belong to the connected Java Display thread. */
static SWTHandleRegistry swtImages = {.kind = 2};
static SWTHandleRegistry swtGraphics = {.kind = 3};
static pthread_t swtDisplayThread;
static pthread_mutex_t swtOwnerLock = PTHREAD_MUTEX_INITIALIZER;
/* Reserve connection ownership before touching non-atomic worker state. */
static _Atomic int swtConnectionState; /* 0 disconnected, 1 connecting, 2 connected */
/* A callback exception is kept until the Display's checkFailure consumes it. */
static pthread_mutex_t swtFailureLock = PTHREAD_MUTEX_INITIALIZER;
static jthrowable swtCallbackFailure;
static BOOL swtCallbackBridgeFailure;

static void swtThrow(JNIEnv *env, const char *type, const char *message) {
	if ((*env)->ExceptionCheck(env)) return;
	jclass cls = (*env)->FindClass(env, type);
	if (cls != NULL) {
		(*env)->ThrowNew(env, cls, message);
		(*env)->DeleteLocalRef(env, cls);
	}
}

static BOOL swtOnDisplayThread(JNIEnv *env) {
	pthread_mutex_lock(&swtOwnerLock);
	BOOL owner = atomic_load_explicit(&swtConnectionState, memory_order_acquire) == 2 && pthread_equal(swtDisplayThread, pthread_self());
	pthread_mutex_unlock(&swtOwnerLock);
	if (!owner) {
		swtThrow(env, "java/lang/IllegalStateException", "Native resource belongs to the connected SWT Display thread");
		return NO;
	}
	return YES;
}

/* JNI is never invoked with the calling worker's JNIEnv inside this block. */
static BOOL swtUI(JNIEnv *env, void (^operation)(void)) {
	__block NSString *failure = nil;
	void (^guarded)(void) = ^{
		@try { operation(); }
		@catch (NSException *exception) { failure = exception.reason ?: @"UIKit operation failed"; }
	};
	if (NSThread.isMainThread) guarded(); else dispatch_sync(dispatch_get_main_queue(), guarded);
	if (failure != nil) {
		swtThrow(env, "java/lang/IllegalStateException", failure.UTF8String);
		return NO;
	}
	return YES;
}

static NSString *swtString(JNIEnv *env, jstring value) {
	if (value == NULL) { swtThrow(env, "java/lang/NullPointerException", "text"); return nil; }
	jsize length = (*env)->GetStringLength(env, value);
	const jchar *chars = (*env)->GetStringChars(env, value, NULL);
	if (chars == NULL) return nil;
	NSString *text = [[NSString alloc] initWithCharacters:(const unichar *)chars length:(NSUInteger)length];
	(*env)->ReleaseStringChars(env, value, chars);
	if (text == nil) swtThrow(env, "java/lang/OutOfMemoryError", "UTF-16 text allocation failed");
	return text;
}

static jintArray swtInts(JNIEnv *env, const jint *values, jsize count) {
	jintArray result = (*env)->NewIntArray(env, count);
	if (result != NULL) (*env)->SetIntArrayRegion(env, result, 0, count, values);
	return result;
}

static void swtCaptureFailure(JNIEnv *env) {
	if (!(*env)->ExceptionCheck(env)) return;
	jthrowable local = (*env)->ExceptionOccurred(env);
	(*env)->ExceptionClear(env);
	jthrowable global = (jthrowable)(*env)->NewGlobalRef(env, local);
	(*env)->DeleteLocalRef(env, local);
	BOOL allocationFailed = global == NULL;
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
	pthread_mutex_lock(&swtFailureLock);
	if (swtCallbackFailure == NULL && !swtCallbackBridgeFailure) {
		swtCallbackFailure = global;
		swtCallbackBridgeFailure = allocationFailed;
		global = NULL;
	}
	pthread_mutex_unlock(&swtFailureLock);
	if (global != NULL) (*env)->DeleteGlobalRef(env, global);
}

/* UIKit must never wait for an application listener. EventSink only enqueues. */
static void swtCallback(void (^call)(JNIEnv *, jobject)) {
	if (swtSink == NULL || swtVM == NULL) return;
	pthread_mutex_lock(&swtFailureLock);
	BOOL failed = swtCallbackFailure != NULL || swtCallbackBridgeFailure;
	pthread_mutex_unlock(&swtFailureLock);
	if (failed) return;
	JNIEnv *env = NULL;
	BOOL attached = NO;
	jint status = (*swtVM)->GetEnv(swtVM, (void **)&env, JNI_VERSION_1_8);
	if (status == JNI_EDETACHED) {
		status = (*swtVM)->AttachCurrentThreadAsDaemon(swtVM, (void **)&env, NULL);
		attached = status == JNI_OK;
	}
	if (status != JNI_OK || env == NULL) {
		pthread_mutex_lock(&swtFailureLock);
		swtCallbackBridgeFailure = YES;
		pthread_mutex_unlock(&swtFailureLock);
		return;
	}
	if ((*env)->PushLocalFrame(env, 16) == 0) {
		call(env, swtSink);
		swtCaptureFailure(env);
		(*env)->PopLocalFrame(env, NULL);
	} else {
		swtCaptureFailure(env);
	}
	if (attached) (*swtVM)->DetachCurrentThread(swtVM);
}

static jint swtTime(NSTimeInterval seconds) {
	/* SWT event time is a wrapping 32-bit millisecond value. */
	return (jint)(uint32_t)(uint64_t)(seconds * 1000.0);
}

static void swtSendInput(jlong peer, jint type, CGPoint point, jint button,
	jint keyCode, jchar character, jint state, jint count, NSTimeInterval time) {
	swtCallback(^(JNIEnv *env, jobject sink) {
		(*env)->CallVoidMethod(env, sink, swtInput, peer, type, (jint)floor(point.x),
			(jint)floor(point.y), button, keyCode, character, state, count, swtTime(time));
	});
}

static jint swtSpecialKey(UIKeyboardHIDUsage usage) {
	switch (usage) {
		case UIKeyboardHIDUsageKeyboardUpArrow: return SWT(ARROW_UP);
		case UIKeyboardHIDUsageKeyboardDownArrow: return SWT(ARROW_DOWN);
		case UIKeyboardHIDUsageKeyboardLeftArrow: return SWT(ARROW_LEFT);
		case UIKeyboardHIDUsageKeyboardRightArrow: return SWT(ARROW_RIGHT);
		case UIKeyboardHIDUsageKeyboardPageUp: return SWT(PAGE_UP);
		case UIKeyboardHIDUsageKeyboardPageDown: return SWT(PAGE_DOWN);
		case UIKeyboardHIDUsageKeyboardHome: return SWT(HOME);
		case UIKeyboardHIDUsageKeyboardEnd: return SWT(END);
		case UIKeyboardHIDUsageKeyboardInsert: return SWT(INSERT);
		case UIKeyboardHIDUsageKeyboardDeleteOrBackspace: return '\b';
		case UIKeyboardHIDUsageKeyboardReturnOrEnter: return '\r';
		case UIKeyboardHIDUsageKeyboardEscape: return 0x1b;
		case UIKeyboardHIDUsageKeyboardTab: return '\t';
		case UIKeyboardHIDUsageKeyboardDeleteForward: return 0x7f;
		case UIKeyboardHIDUsageKeyboardLeftShift: case UIKeyboardHIDUsageKeyboardRightShift: return SWT(SHIFT);
		case UIKeyboardHIDUsageKeyboardLeftControl: case UIKeyboardHIDUsageKeyboardRightControl: return SWT(CTRL);
		case UIKeyboardHIDUsageKeyboardLeftAlt: case UIKeyboardHIDUsageKeyboardRightAlt: return SWT(ALT);
		case UIKeyboardHIDUsageKeyboardLeftGUI: case UIKeyboardHIDUsageKeyboardRightGUI: return SWT(COMMAND);
		default: return 0;
	}
}

static jint swtKeyState(jint type, jint code, UIKeyModifierFlags modifiers) {
	jint state = ((modifiers & UIKeyModifierShift) ? SWT(SHIFT) : 0)
		| ((modifiers & UIKeyModifierControl) ? SWT(CTRL) : 0)
		| ((modifiers & UIKeyModifierAlternate) ? SWT(ALT) : 0)
		| ((modifiers & UIKeyModifierCommand) ? SWT(COMMAND) : 0);
	if (code == SWT(SHIFT) || code == SWT(CTRL) || code == SWT(ALT) || code == SWT(COMMAND))
		state = type == SWT(KEY_DOWN) ? state & ~code : state | code;
	return state;
}

static CGFloat swtBorderWidth(jint style, jint relief) {
	if (relief == SWT(DEFAULT)) return (style & SWT(BORDER)) != 0 ? 1 : 0;
	if (relief == SWT(SHADOW_NONE)) return 0;
	return 2;
}

static CGRect swtClientBounds(CGRect bounds, jint style, jint relief) {
	CGFloat border = swtBorderWidth(style, relief);
	return CGRectMake(bounds.origin.x + border, bounds.origin.y + border,
		MAX(0, bounds.size.width - border * 2), MAX(0, bounds.size.height - border * 2));
}

static CGPoint swtClientPoint(CGPoint point, jint style, jint relief) {
	CGFloat border = swtBorderWidth(style, relief);
	return CGPointMake(point.x - border, point.y - border);
}

/* Native CoreGraphics two-tone edge, no extra UIView or CALayer. */
static void swtBorderRing(CGContextRef gc, CGFloat width, CGFloat height, CGFloat inset,
		CGColorRef topLeft, CGColorRef bottomRight) {
	CGFloat left = inset, top = inset;
	CGFloat right = width - inset, bottom = height - inset;
	if (right <= left || bottom <= top) return;
	CGFloat edgeX = MIN(1, right - left), edgeY = MIN(1, bottom - top);
	CGContextSetFillColorWithColor(gc, topLeft);
	CGContextFillRect(gc, CGRectMake(left, top, right - left, edgeY));
	CGContextFillRect(gc, CGRectMake(left, top + edgeY, edgeX, MAX(0, bottom - top - edgeY)));
	CGContextSetFillColorWithColor(gc, bottomRight);
	CGContextFillRect(gc, CGRectMake(left + edgeX, bottom - edgeY,
			MAX(0, right - left - edgeX), edgeY));
	CGContextFillRect(gc, CGRectMake(right - edgeX, top + edgeY,
			edgeX, MAX(0, bottom - top - edgeY)));
}

static void swtDrawBorder(CGContextRef context, CGRect bounds, jint style, jint relief) {
	CGFloat border = swtBorderWidth(style, relief), width = bounds.size.width, height = bounds.size.height;
	if (border == 0 || width <= 0 || height <= 0) return;
	CGContextSaveGState(context);
	CGContextTranslateCTM(context, bounds.origin.x, bounds.origin.y);
	CGContextSetShouldAntialias(context, NO);
	if (relief == SWT(DEFAULT)) {
		/* Preserve original SWT.BORDER grey line, unchanged. */
		CGFloat top = MIN(border, height), bottom = MAX(top, height - border);
		CGFloat left = MIN(border, width), right = MAX(left, width - border);
		CGContextSetRGBFillColor(context, 128 / 255.0, 128 / 255.0, 128 / 255.0, 1);
		CGContextFillRect(context, CGRectMake(0, 0, width, top));
		CGContextFillRect(context, CGRectMake(0, bottom, width, height - bottom));
		CGContextFillRect(context, CGRectMake(0, top, left, bottom - top));
		CGContextFillRect(context, CGRectMake(right, top, width - right, bottom - top));
	} else {
		UIColor *highlight = [UIColor secondarySystemBackgroundColor];
		UIColor *shadow = [UIColor tertiaryLabelColor];
		BOOL raised = relief == SWT(SHADOW_OUT) || relief == SWT(SHADOW_ETCHED_OUT);
		BOOL etched = relief == SWT(SHADOW_ETCHED_IN) || relief == SWT(SHADOW_ETCHED_OUT);
		CGColorRef topLeft = raised ? highlight.CGColor : shadow.CGColor;
		CGColorRef bottomRight = raised ? shadow.CGColor : highlight.CGColor;
		swtBorderRing(context, width, height, 0, topLeft, bottomRight);
		swtBorderRing(context, width, height, 1, etched ? bottomRight : topLeft,
				etched ? topLeft : bottomRight);
	}
	CGContextRestoreGState(context);
}

/* Control.setBorderBevel: inset/outset bands over the whole existing border,
 * drawn after swtDrawBorder; never changes the border width or client. */
static void swtDrawBorderBevel(CGContextRef context, CGRect bounds, jint style, jint relief, jint bevel) {
	if (bevel == SWT(DEFAULT)) return;
	CGFloat border = swtBorderWidth(style, relief), width = bounds.size.width, height = bounds.size.height;
	if (border == 0 || width <= 0 || height <= 0) return;
	CGFloat top = MIN(border, height), bottom = MAX(top, height - border);
	CGFloat left = MIN(border, width), right = MAX(left, width - border);
	CGContextSaveGState(context);
	CGContextTranslateCTM(context, bounds.origin.x, bounds.origin.y);
	CGContextSetShouldAntialias(context, NO);
	CGFloat leading = bevel == SWT(SHADOW_OUT) ? 1 : 128 / 255.0;
	CGFloat trailing = bevel == SWT(SHADOW_IN) ? 1 : 128 / 255.0;
	CGContextSetRGBFillColor(context, leading, leading, leading, 1);
	CGContextFillRect(context, CGRectMake(0, 0, width, top));
	CGContextFillRect(context, CGRectMake(0, top, left, bottom - top));
	CGContextSetRGBFillColor(context, trailing, trailing, trailing, 1);
	CGContextFillRect(context, CGRectMake(0, bottom, width, height - bottom));
	CGContextFillRect(context, CGRectMake(right, top, width - right, bottom - top));
	CGContextRestoreGState(context);
}

@interface SWTUIKitView : UIView <UITextFieldDelegate, UITextViewDelegate>
@property(nonatomic) jlong peer;
@property(nonatomic) jlong owner;
@property(nonatomic) jint kind;
@property(nonatomic) jint style;
@property(nonatomic) jint borderRelief;
@property(nonatomic) jint borderBevel;
@property(nonatomic) jint accessibilityRole;
@property(nonatomic, strong) UIView *clientView;
@property(nonatomic, strong) UIView *nativeEditor;
@property(nonatomic) BOOL suppressTextCallbacks;
@property(nonatomic) NSInteger textLimit;
@property(nonatomic) BOOL disposed;
@property(nonatomic, strong) UITouch *primaryTouch;
@property(nonatomic) BOOL enabled;
@property(nonatomic) CGImageRef snapshot;
@end

@implementation SWTUIKitView
- (instancetype)initWithFrame:(CGRect)frame {
	self = [super initWithFrame:frame];
	if (self) {
		self.opaque = NO;
		self.clipsToBounds = YES;
		self.contentMode = UIViewContentModeRedraw;
		self.multipleTouchEnabled = YES;
		self.enabled = YES;
		self.borderRelief = SWT(DEFAULT);
		self.borderBevel = SWT(DEFAULT);
		self.hidden = YES;
		_clientView = [[UIView alloc] initWithFrame:self.bounds];
		_clientView.clipsToBounds = YES;
		[self addSubview:_clientView];
	}
	return self;
}
/** Native UIKit editor is a peer child; Java SWT Text owns its canonical string. */
- (void)installNativeEditor {
	if (_kind != SWT(TEXT)) return;
	if ((_style & SWT(MULTI)) != 0) {
		UITextView *editor = [[UITextView alloc] initWithFrame:CGRectZero];
		editor.delegate = self;
		editor.backgroundColor = UIColor.clearColor;
		editor.font = [UIFont systemFontOfSize:17];
		editor.scrollEnabled = YES;
		_nativeEditor = editor;
	} else {
		UITextField *editor = [[UITextField alloc] initWithFrame:CGRectZero];
		editor.delegate = self;
		editor.backgroundColor = UIColor.clearColor;
		editor.font = [UIFont systemFontOfSize:17];
		editor.secureTextEntry = (_style & SWT(PASSWORD)) != 0;
		editor.returnKeyType = UIReturnKeyDone;
		[editor addTarget:self action:@selector(fieldChanged:) forControlEvents:UIControlEventEditingChanged];
		_nativeEditor = editor;
	}
	_textLimit = INT_MAX;
	[_clientView addSubview:_nativeEditor];
}
- (void)publishNativeText {
	if (_disposed || _suppressTextCallbacks || _peer == 0 || _nativeEditor == nil || swtTextChanged == NULL) return;
	NSString *copy = nil;
	if ([_nativeEditor isKindOfClass:UITextField.class]) copy = ((UITextField *)_nativeEditor).text;
	else copy = ((UITextView *)_nativeEditor).text;
	if (copy == nil) copy = @"";
	id<UITextInput> editor = (id<UITextInput>)_nativeEditor;
	UITextRange *selection = editor.selectedTextRange;
	jint start = 0, end = 0;
	if (selection != nil) {
		start = (jint)[editor offsetFromPosition:editor.beginningOfDocument toPosition:selection.start];
		end = (jint)[editor offsetFromPosition:editor.beginningOfDocument toPosition:selection.end];
	}
	jlong peer = _peer;
	swtCallback(^(JNIEnv *env, jobject sink) {
		if (copy.length > INT_MAX) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Text input exceeds JNI UTF-16 capacity");
			return;
		}
		unichar *chars = calloc(MAX((NSUInteger)1, copy.length), sizeof(unichar));
		if (chars == NULL) {
			swtThrow(env, "java/lang/OutOfMemoryError", "Cannot copy native UTF-16 text");
			return;
		}
		[copy getCharacters:chars range:NSMakeRange(0, copy.length)];
		jstring text = (*env)->NewString(env, (const jchar *)chars, (jsize)copy.length);
		free(chars);
		if (text == NULL) return;
		(*env)->CallVoidMethod(env, sink, swtTextChanged, peer, text, start, end);
		(*env)->DeleteLocalRef(env, text);
	});
}
- (void)fieldChanged:(UITextField *)editor { (void)editor; [self publishNativeText]; }
- (void)textViewDidChange:(UITextView *)editor { (void)editor; [self publishNativeText]; }
- (void)textViewDidChangeSelection:(UITextView *)editor { (void)editor; [self publishNativeText]; }
- (void)textFieldDidChangeSelection:(UITextField *)editor { (void)editor; [self publishNativeText]; }
- (void)textFieldDidBeginEditing:(UITextField *)editor {
	(void)editor;
	swtSendInput(_peer, SWT(FOCUS_IN), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
}
- (void)textFieldDidEndEditing:(UITextField *)editor {
	(void)editor;
	swtSendInput(_peer, SWT(FOCUS_OUT), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
}
- (void)textViewDidBeginEditing:(UITextView *)editor {
	(void)editor;
	swtSendInput(_peer, SWT(FOCUS_IN), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
}
- (void)textViewDidEndEditing:(UITextView *)editor {
	(void)editor;
	swtSendInput(_peer, SWT(FOCUS_OUT), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
}
- (BOOL)textFieldShouldReturn:(UITextField *)editor {
	(void)editor;
	swtSendInput(_peer, SWT(DEFAULT_SELECTION), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
	return NO;
}
- (BOOL)textField:(UITextField *)field shouldChangeCharactersInRange:(NSRange)range replacementString:(NSString *)text {
	return range.location <= field.text.length
		&& range.length <= field.text.length - range.location
		&& field.text.length - range.length + text.length <= (NSUInteger)_textLimit;
}
- (BOOL)textView:(UITextView *)editor shouldChangeTextInRange:(NSRange)range replacementText:(NSString *)text {
	return range.location <= editor.text.length
		&& range.length <= editor.text.length - range.location
		&& editor.text.length - range.length + text.length <= (NSUInteger)_textLimit;
}
- (void)dealloc { if (_snapshot != NULL) CGImageRelease(_snapshot); }
- (void)setSnapshot:(CGImageRef)value {
	/* Native resize may precede the queued Java Resize callback. A late paint
	 * must not recreate retained storage for an empty native client. */
	if (value != NULL && CGRectIsEmpty(swtClientBounds(self.bounds, _style, _borderRelief))) value = NULL;
	if (value != NULL) CGImageRetain(value);
	if (_snapshot != NULL) CGImageRelease(_snapshot);
	_snapshot = value;
	[self setNeedsDisplay];
}
- (void)drawRect:(CGRect)rect {
	(void)rect;
	if (_disposed) return;
	CGContextRef gc = UIGraphicsGetCurrentContext();
	swtDrawBorder(gc, self.bounds, _style, _borderRelief);
	swtDrawBorderBevel(gc, self.bounds, _style, _borderRelief, _borderBevel);
	CGRect client = swtClientBounds(self.bounds, _style, _borderRelief);
	if (_snapshot == NULL || CGRectIsEmpty(client)) return;
	CGContextSaveGState(gc);
	CGContextTranslateCTM(gc, client.origin.x, client.origin.y + client.size.height);
	CGContextScaleCTM(gc, 1, -1);
	CGContextDrawImage(gc, CGRectMake(0, 0, client.size.width, client.size.height), _snapshot);
	CGContextRestoreGState(gc);
	/* Present must not schedule another SWT Paint event. */
}
- (void)layoutSubviews {
	[super layoutSubviews];
	CGRect client = swtClientBounds(self.bounds, _style, _borderRelief);
	_clientView.frame = client;
	if (_nativeEditor != nil) _nativeEditor.frame = _clientView.bounds;
	if (CGRectIsEmpty(client)) self.snapshot = NULL;
	if (_disposed || _peer == 0) return;
	jlong peer = _peer;
	CGSize size = self.bounds.size;
	swtCallback(^(JNIEnv *env, jobject sink) {
		(*env)->CallVoidMethod(env, sink, swtResize, peer, (jint)size.width, (jint)size.height);
	});
	swtCallback(^(JNIEnv *env, jobject sink) { (*env)->CallVoidMethod(env, sink, swtPaint, peer); });
}
- (void)didMoveToWindow {
	[super didMoveToWindow];
	if (_disposed || _peer == 0 || self.window == nil) return;
	jlong peer = _peer;
	swtCallback(^(JNIEnv *env, jobject sink) { (*env)->CallVoidMethod(env, sink, swtPaint, peer); });
}
- (BOOL)canBecomeFirstResponder { return !_disposed && _enabled && (_style & SWT(NO_FOCUS)) == 0; }
- (BOOL)becomeFirstResponder {
	if (_nativeEditor != nil) return [_nativeEditor becomeFirstResponder];
	BOOL was = self.isFirstResponder;
	BOOL result = [super becomeFirstResponder];
	if (result && !was && !_disposed) swtSendInput(_peer, SWT(FOCUS_IN), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
	return result;
}
- (BOOL)resignFirstResponder {
	if (_nativeEditor != nil) return [_nativeEditor resignFirstResponder];
	BOOL was = self.isFirstResponder;
	BOOL result = [super resignFirstResponder];
	if (result && was && !_disposed) swtSendInput(_peer, SWT(FOCUS_OUT), CGPointZero, 0, 0, 0, 0, 0, NSProcessInfo.processInfo.systemUptime);
	return result;
}
- (void)touchesBegan:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
	if (_disposed || !_enabled || _primaryTouch != nil) return;
	_primaryTouch = touches.anyObject;
	if (_primaryTouch == nil) return;
	[self becomeFirstResponder];
	CGPoint point = swtClientPoint([_primaryTouch locationInView:self], _style, _borderRelief);
	swtSendInput(_peer, SWT(MOUSE_ENTER), point, 0, 0, 0, 0, 0, event.timestamp);
	swtSendInput(_peer, SWT(MOUSE_DOWN), point, 1, 0, 0, 0, (jint)_primaryTouch.tapCount, event.timestamp);
}
- (void)touchesMoved:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
	if (!_disposed && _primaryTouch != nil && [touches containsObject:_primaryTouch]) {
		swtSendInput(_peer, SWT(MOUSE_MOVE), swtClientPoint([_primaryTouch locationInView:self], _style, _borderRelief), 0, 0, 0, SWT(BUTTON1), 0, event.timestamp);
	}
}
- (void)touchesEnded:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
	if (_disposed || _primaryTouch == nil || ![touches containsObject:_primaryTouch]) return;
	CGPoint point = swtClientPoint([_primaryTouch locationInView:self], _style, _borderRelief);
	jint count = (jint)_primaryTouch.tapCount;
	_primaryTouch = nil;
	swtSendInput(_peer, SWT(MOUSE_UP), point, 1, 0, 0, SWT(BUTTON1), count, event.timestamp);
	swtSendInput(_peer, SWT(MOUSE_EXIT), point, 0, 0, 0, 0, 0, event.timestamp);
}
- (void)touchesCancelled:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
	if (_disposed || _primaryTouch == nil || ![touches containsObject:_primaryTouch]) return;
	CGPoint point = swtClientPoint([_primaryTouch locationInView:self], _style, _borderRelief);
	_primaryTouch = nil;
	/* A cancelled gesture must not activate an original widget's MouseUp handler. */
	swtSendInput(_peer, SWT(MOUSE_EXIT), point, 0, 0, 0, 0, 0, event.timestamp);
}
- (void)sendPresses:(NSSet<UIPress *> *)presses type:(jint)type event:(UIPressesEvent *)event {
	if (_disposed || !_enabled) return;
	if (@available(iOS 13.4, *)) {
		for (UIPress *press in presses) {
			UIKey *key = press.key;
			if (key == nil) continue;
			jint code = swtSpecialKey(key.keyCode);
			if (code == 0 && key.charactersIgnoringModifiers.length != 0) code = [key.charactersIgnoringModifiers characterAtIndex:0];
			jint state = swtKeyState(type, code, key.modifierFlags);
			jchar character = key.characters.length == 0 ? 0 : [key.characters characterAtIndex:0];
			swtSendInput(_peer, type, CGPointZero, 0, code, character, state, 1, event.timestamp);
		}
	}
}
- (void)pressesBegan:(NSSet<UIPress *> *)presses withEvent:(UIPressesEvent *)event { [self sendPresses:presses type:SWT(KEY_DOWN) event:event]; }
- (void)pressesEnded:(NSSet<UIPress *> *)presses withEvent:(UIPressesEvent *)event { [self sendPresses:presses type:SWT(KEY_UP) event:event]; }
- (void)pressesCancelled:(NSSet<UIPress *> *)presses withEvent:(UIPressesEvent *)event { [self sendPresses:presses type:SWT(KEY_UP) event:event]; }
- (BOOL)accessibilityActivate {
	if (_disposed || !_enabled || _accessibilityRole == SWT(ROLE_SLIDER)) return NO;
	jlong peer = _peer;
	swtCallback(^(JNIEnv *env, jobject sink) { (*env)->CallVoidMethod(env, sink, swtAccessibility, peer, (jint)SWT(ACTION_ACTIVATE)); });
	return YES;
}
- (void)accessibilityIncrement {
	if (_disposed || !_enabled || _accessibilityRole != SWT(ROLE_SLIDER)) return;
	jlong peer = _peer;
	swtCallback(^(JNIEnv *env, jobject sink) {
		(*env)->CallVoidMethod(env, sink, swtAccessibility, peer, (jint)SWT(ACTION_INCREMENT));
	});
}
- (void)accessibilityDecrement {
	if (_disposed || !_enabled || _accessibilityRole != SWT(ROLE_SLIDER)) return;
	jlong peer = _peer;
	swtCallback(^(JNIEnv *env, jobject sink) {
		(*env)->CallVoidMethod(env, sink, swtAccessibility, peer, (jint)SWT(ACTION_DECREMENT));
	});
}
- (BOOL)accessibilityScroll:(UIAccessibilityScrollDirection)direction {
	if (_disposed || !_enabled || (_accessibilityRole != SWT(ROLE_LIST) && _accessibilityRole != SWT(ROLE_TABLE))) return NO;
	jint action;
	switch (direction) {
		case UIAccessibilityScrollDirectionUp: action = SWT(ACTION_INCREMENT); break;
		case UIAccessibilityScrollDirectionDown: action = SWT(ACTION_DECREMENT); break;
		default: return NO;
	}
	jlong peer = _peer;
	swtCallback(^(JNIEnv *env, jobject sink) {
		(*env)->CallVoidMethod(env, sink, swtAccessibility, peer, action);
	});
	return YES;
}
@end

static SWTUIKitView *swtView(jlong peer) {
	SWTUIKitView *view = swtRegistryGet(&swtViews, peer);
	if (peer <= 0 || view == nil || view.disposed) {
		[NSException raise:NSInvalidArgumentException format:@"SWT UIKit peer is disposed or unknown"];
	}
	return view;
}

void SWTUIKitSetRootView(UIView *view) {
	if (!NSThread.isMainThread || swtSink != NULL) {
		[NSException raise:NSInternalInconsistencyException format:@"Install the SWT root on main before connecting its Display"];
	}
	swtRoot = view;
	swtHostTerminated = NO;
}

void SWTUIKitHostTerminated(void) {
	if (!NSThread.isMainThread) [NSException raise:NSInternalInconsistencyException format:@"Host destruction must run on main"];
	swtHostTerminated = YES;
	swtCallback(^(JNIEnv *env, jobject sink) { (*env)->CallVoidMethod(env, sink, swtTerminate); });
}

JNIEXPORT void JNICALL JNI(checkFailure)(JNI_ARGS) {
	@autoreleasepool {
		pthread_mutex_lock(&swtFailureLock);
		jthrowable failure = swtCallbackFailure;
		BOOL bridgeFailure = swtCallbackBridgeFailure;
		swtCallbackFailure = NULL;
		swtCallbackBridgeFailure = NO;
		pthread_mutex_unlock(&swtFailureLock);
		if (failure != NULL) {
			(*env)->Throw(env, failure);
			(*env)->DeleteGlobalRef(env, failure);
		} else if (bridgeFailure) {
			swtThrow(env, "java/lang/IllegalStateException", "Unable to attach UIKit callback thread or preserve callback exception");
		}
	}
}

JNIEXPORT void JNICALL JNI(connect)(JNI_ARGS, jobject sink) {
	@autoreleasepool {
		if (sink == NULL) { swtThrow(env, "java/lang/NullPointerException", "sink"); return; }
		if (swtVM == NULL) { swtThrow(env, "java/lang/IllegalStateException", "Register the SWT iOS native owner before connecting a Display"); return; }
		if (NSThread.isMainThread) { swtThrow(env, "java/lang/IllegalStateException", "SWT Display must run on the Java application worker, not UIKit main"); return; }
		jclass type = (*env)->GetObjectClass(env, sink);
		if (type == NULL) return;
		jmethodID input = (*env)->GetMethodID(env, type, "input", "(JIIIIICIII)V");
		jmethodID textChanged = input == NULL ? NULL : (*env)->GetMethodID(env, type,
			"textChanged", "(JLjava/lang/String;II)V");
		jmethodID resize = textChanged == NULL ? NULL : (*env)->GetMethodID(env, type, "resize", "(JII)V");
		jmethodID paint = resize == NULL ? NULL : (*env)->GetMethodID(env, type, "paint", "(J)V");
		jmethodID close = paint == NULL ? NULL : (*env)->GetMethodID(env, type, "close", "(J)V");
		jmethodID lifecycle = close == NULL ? NULL : (*env)->GetMethodID(env, type, "lifecycle", "(Z)V");
		jmethodID accessibility = lifecycle == NULL ? NULL : (*env)->GetMethodID(env, type, "accessibility", "(JI)V");
		jmethodID terminate = accessibility == NULL ? NULL : (*env)->GetMethodID(env, type, "terminate", "()V");
		(*env)->DeleteLocalRef(env, type);
		if (terminate == NULL) return;
		jobject retained = (*env)->NewGlobalRef(env, sink);
		if (retained == NULL) return;
		int disconnected = 0;
		if (!atomic_compare_exchange_strong_explicit(&swtConnectionState, &disconnected, 1,
			memory_order_acq_rel, memory_order_acquire)) {
			(*env)->DeleteGlobalRef(env, retained);
			swtThrow(env, "java/lang/IllegalStateException", "SWT Display already connected or connecting"); return;
		}
		BOOL success = swtUI(env, ^{
			if (swtRoot == nil || swtRoot.window.windowScene == nil || swtHostTerminated || swtSink != NULL) [NSException raise:NSInternalInconsistencyException format:@"Install one live UIKit scene root before connecting SWT"];
			swtInput = input; swtTextChanged = textChanged; swtResize = resize; swtPaint = paint; swtClose = close;
			swtLifecycle = lifecycle; swtAccessibility = accessibility; swtTerminate = terminate;
			NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
			@try {
				swtActiveObserver = [center addObserverForName:UISceneDidActivateNotification object:nil queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
					if (note.object != swtRoot.window.windowScene) return;
					swtCallback(^(JNIEnv *callbackEnv, jobject callbackSink) { (*callbackEnv)->CallVoidMethod(callbackEnv, callbackSink, swtLifecycle, JNI_TRUE); });
				}];
				swtInactiveObserver = [center addObserverForName:UISceneWillDeactivateNotification object:nil queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
					if (note.object != swtRoot.window.windowScene) return;
					swtCallback(^(JNIEnv *callbackEnv, jobject callbackSink) { (*callbackEnv)->CallVoidMethod(callbackEnv, callbackSink, swtLifecycle, JNI_FALSE); });
				}];
				swtTerminationObserver = [center addObserverForName:UIApplicationWillTerminateNotification object:nil queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
					(void)note;
					SWTUIKitHostTerminated();
				}];
				/* Publish only after the complete observer set has been installed. */
				swtSink = retained;
				jboolean active = swtRoot.window.windowScene.activationState == UISceneActivationStateForegroundActive ? JNI_TRUE : JNI_FALSE;
				swtCallback(^(JNIEnv *callbackEnv, jobject callbackSink) { (*callbackEnv)->CallVoidMethod(callbackEnv, callbackSink, swtLifecycle, active); });
			} @catch (NSException *exception) {
				if (swtSink == retained) swtSink = NULL;
				if (swtActiveObserver != nil) [center removeObserver:swtActiveObserver];
				if (swtInactiveObserver != nil) [center removeObserver:swtInactiveObserver];
				if (swtTerminationObserver != nil) [center removeObserver:swtTerminationObserver];
				swtActiveObserver = swtInactiveObserver = swtTerminationObserver = nil;
				swtRegistryClear(&swtViews);
				@throw exception;
			}
		});
		if (!success) {
			(*env)->DeleteGlobalRef(env, retained);
			atomic_store_explicit(&swtConnectionState, 0, memory_order_release); return;
		}
		pthread_mutex_lock(&swtOwnerLock);
		swtDisplayThread = pthread_self();
		atomic_store_explicit(&swtConnectionState, 2, memory_order_release);
		pthread_mutex_unlock(&swtOwnerLock);
	}
}

JNIEXPORT void JNICALL JNI(disconnect)(JNI_ARGS) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		__block jobject retained = NULL;
		swtUI(env, ^{
			/* Silence callbacks before removing views; no delayed event can use old refs. */
			retained = swtSink; swtSink = NULL;
			NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
			if (swtActiveObserver != nil) [center removeObserver:swtActiveObserver];
			if (swtInactiveObserver != nil) [center removeObserver:swtInactiveObserver];
			if (swtTerminationObserver != nil) [center removeObserver:swtTerminationObserver];
			swtActiveObserver = swtInactiveObserver = swtTerminationObserver = nil;
			for (uint32_t i = 0; i < swtViews.length; i++) {
				SWTUIKitView *view = swtViews.values[i];
				if (view == nil) continue;
				view.disposed = YES; view.primaryTouch = nil; view.snapshot = NULL;
			if ([view.nativeEditor isKindOfClass:UITextView.class])
				((UITextView *)view.nativeEditor).delegate = nil;
			if ([view.nativeEditor isKindOfClass:UITextField.class])
				((UITextField *)view.nativeEditor).delegate = nil;
				[view removeFromSuperview];
			}
			swtRegistryClear(&swtViews);
		});
		if (retained != NULL) (*env)->DeleteGlobalRef(env, retained);
		swtRegistryClear(&swtGraphics); swtRegistryClear(&swtImages);
		atomic_store_explicit(&swtConnectionState, 0, memory_order_release);
	}
}

/* Safe area is queried on UIKit main, but the JNI owner is the SWT Display thread. */
JNIEXPORT jintArray JNICALL JNI(safeAreaInsets)(JNI_ARGS) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return NULL;
		__block UIEdgeInsets insets = UIEdgeInsetsZero;
		if (!swtUI(env, ^{ insets = swtRoot.safeAreaInsets; })) return NULL;
		/* Round outward, so fractional safe areas never expose an unsafe pixel. */
		jint values[] = {
			(jint)ceil(MAX(0.0, insets.left)), (jint)ceil(MAX(0.0, insets.top)),
			(jint)ceil(MAX(0.0, insets.right)), (jint)ceil(MAX(0.0, insets.bottom))
		};
		return swtInts(env, values, 4);
	}
}

JNIEXPORT jintArray JNICALL JNI(displayBounds)(JNI_ARGS) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return NULL;
		__block CGRect bounds = CGRectZero;
		if (!swtUI(env, ^{ bounds = swtRoot.bounds; })) return NULL;
		jint values[] = {0, 0, (jint)floor(bounds.size.width), (jint)floor(bounds.size.height)};
		return swtInts(env, values, 4);
	}
}

JNIEXPORT jintArray JNICALL JNI(dpi)(JNI_ARGS) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return NULL;
		/* SWT uses logical points here. This is nominal CoreText DPI, not physical panel DPI. */
		jint values[] = {72, 72};
		return swtInts(env, values, 2);
	}
}

JNIEXPORT jlong JNICALL JNI(createControl)(JNI_ARGS, jint kind, jlong parent, jint style) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return 0;
		if ((kind != SWT(SHELL) && kind != SWT(COMPOSITE) && kind != SWT(CANVAS) && kind != SWT(TEXT)) || (kind != SWT(SHELL) && parent == 0)) { swtThrow(env, "java/lang/IllegalArgumentException", "Unsupported peer kind or missing parent"); return 0; }
		__block jlong peer = 0;
		swtUI(env, ^{
			SWTUIKitView *owner = parent == 0 ? nil : swtView(parent);
			if (kind == SWT(SHELL) && owner != nil && owner.kind != SWT(SHELL)) {
				[NSException raise:NSInvalidArgumentException format:@"A Shell owner must be a Shell"];
			}
			/* An owned Shell is a window in display coordinates, not a clipped
			 * child control in its owner's coordinate system. */
			UIView *host = kind == SWT(SHELL) ? swtRoot : owner.clientView;
			if (host == nil) [NSException raise:NSInternalInconsistencyException format:@"UIKit root is unavailable"];
			SWTUIKitView *view = [[SWTUIKitView alloc] initWithFrame:CGRectZero];
			view.kind = kind; view.owner = parent; view.style = style;
			SWTRegistryError error;
			peer = swtRegistryAdd(&swtViews, view, &error);
			if (peer == 0) [NSException raise:error == SWTRegistryMemory ? NSMallocException : NSInternalInconsistencyException format:@"Cannot allocate SWT UIKit peer registry slot (%u)", (unsigned)error];
			view.peer = peer;
			@try {
				if (kind == SWT(TEXT)) [view installNativeEditor];
				[host addSubview:view];
			}
			@catch (NSException *exception) {
				view.disposed = YES;
				swtRegistryRemove(&swtViews, peer);
				@throw exception;
			}
		});
		return (*env)->ExceptionCheck(env) ? 0 : peer;
	}
}

JNIEXPORT void JNICALL JNI(disposeControl)(JNI_ARGS, jlong peer) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		swtUI(env, ^{
			SWTUIKitView *view = swtView(peer);
			/* Widget/Composite disposes child owners first. Refuse an orphaning call. */
			for (UIView *child in view.clientView.subviews) if ([child isKindOfClass:SWTUIKitView.class] && !((SWTUIKitView *)child).disposed) {
				[NSException raise:NSInternalInconsistencyException format:@"Dispose SWT child peers before their parent"];
			}
			if (view.kind == SWT(SHELL)) for (uint32_t i = 0; i < swtViews.length; i++) {
				SWTUIKitView *owned = swtViews.values[i];
				if (owned != nil && !owned.disposed && owned.owner == peer) {
					[NSException raise:NSInternalInconsistencyException format:@"Dispose owned SWT Shell peers before their owner"];
				}
			}
			view.disposed = YES; view.primaryTouch = nil; view.snapshot = NULL;
			[view resignFirstResponder]; [view removeFromSuperview]; swtRegistryRemove(&swtViews, peer);
		});
	}
}

JNIEXPORT void JNICALL JNI(setBounds)(JNI_ARGS, jlong peer, jint x, jint y, jint width, jint height) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		if (width < 0 || height < 0) { swtThrow(env, "java/lang/IllegalArgumentException", "Negative bounds"); return; }
		swtUI(env, ^{
			SWTUIKitView *view = swtView(peer);
			BOOL fillViewport = view.kind == SWT(SHELL) && x == 0 && y == 0
				&& width == (jint)floor(swtRoot.bounds.size.width) && height == (jint)floor(swtRoot.bounds.size.height);
			view.autoresizingMask = fillViewport ? UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight : UIViewAutoresizingNone;
			view.frame = CGRectMake(x, y, width, height);
			if (CGRectIsEmpty(swtClientBounds(view.bounds, view.style, view.borderRelief))) view.snapshot = NULL;
		});
	}
}
JNIEXPORT void JNICALL JNI(setBorderRelief)(JNI_ARGS, jlong peer, jint relief) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		if (relief != SWT(DEFAULT) && relief != SWT(SHADOW_NONE)
				&& relief != SWT(SHADOW_IN) && relief != SWT(SHADOW_OUT)
				&& relief != SWT(SHADOW_ETCHED_IN) && relief != SWT(SHADOW_ETCHED_OUT)) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Invalid native border relief");
			return;
		}
		swtUI(env, ^{
			SWTUIKitView *view = swtView(peer);
			if (view.borderRelief == relief) return;
			view.borderRelief = relief;
			/* Previous raster was sized for a different native client. */
			view.snapshot = NULL;
			[view setNeedsLayout];
			[view setNeedsDisplay];
		});
	}
}
JNIEXPORT void JNICALL JNI(setBorderBevel)(JNI_ARGS, jlong peer, jint bevel) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		if (bevel != SWT(DEFAULT) && bevel != SWT(SHADOW_IN) && bevel != SWT(SHADOW_OUT)) {
			swtThrow(env, "java/lang/UnsupportedOperationException", "This native border supports inset and outset only");
			return;
		}
		__block BOOL supported = NO;
		if (!swtUI(env, ^{
			SWTUIKitView *view = swtView(peer);
			supported = bevel == SWT(DEFAULT) || swtBorderWidth(view.style, view.borderRelief) != 0;
			if (supported && view.borderBevel != bevel) {
				view.borderBevel = bevel;
				[view setNeedsDisplay];
			}
		})) return;
		if (!supported) swtThrow(env, "java/lang/UnsupportedOperationException", "Control has no native border");
	}
}

JNIEXPORT void JNICALL JNI(setVisible)(JNI_ARGS, jlong peer, jboolean visible) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		swtUI(env, ^{ SWTUIKitView *view = swtView(peer); view.hidden = !visible; if (visible) [view setNeedsLayout]; });
	}
}
JNIEXPORT void JNICALL JNI(setEnabled)(JNI_ARGS, jlong peer, jboolean enabled) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		swtUI(env, ^{
			SWTUIKitView *view = swtView(peer); view.enabled = enabled; view.userInteractionEnabled = enabled;
			if ([view.nativeEditor isKindOfClass:UITextField.class])
				((UITextField *)view.nativeEditor).enabled = enabled;
			if ([view.nativeEditor isKindOfClass:UITextView.class])
				((UITextView *)view.nativeEditor).userInteractionEnabled = enabled;
			if (enabled) view.accessibilityTraits &= ~UIAccessibilityTraitNotEnabled; else view.accessibilityTraits |= UIAccessibilityTraitNotEnabled;
			if (!enabled) { view.primaryTouch = nil; [view resignFirstResponder]; }
		});
	}
}
JNIEXPORT void JNICALL JNI(setTitle)(JNI_ARGS, jlong peer, jstring title) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		NSString *value = swtString(env, title); if (value == nil) return;
		swtUI(env, ^{ swtView(peer).accessibilityLabel = value; });
	}
}
JNIEXPORT jboolean JNICALL JNI(requestFocus)(JNI_ARGS, jlong peer) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return JNI_FALSE;
		__block BOOL focused = NO;
		swtUI(env, ^{ focused = [swtView(peer) becomeFirstResponder]; });
		return focused ? JNI_TRUE : JNI_FALSE;
	}
}
JNIEXPORT jstring JNICALL JNI(getClipboardText)(JNI_ARGS) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return NULL;
		__block NSString *text = @"";
		if (!swtUI(env, ^{ text = UIPasteboard.generalPasteboard.string ?: @""; })) return NULL;
		if (text.length > INT_MAX) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Clipboard text exceeds UTF-16 JNI capacity");
			return NULL;
		}
		unichar *chars = calloc(MAX((NSUInteger)1, text.length), sizeof(unichar));
		if (chars == NULL) {
			swtThrow(env, "java/lang/OutOfMemoryError", "Cannot copy clipboard UTF-16 text");
			return NULL;
		}
		[text getCharacters:chars range:NSMakeRange(0, text.length)];
		jstring result = (*env)->NewString(env, (const jchar *)chars, (jsize)text.length);
		free(chars);
		return result;
	}
}
JNIEXPORT void JNICALL JNI(setClipboardText)(JNI_ARGS, jstring value) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		NSString *text = swtString(env, value);
		if (text == nil) return;
		swtUI(env, ^{ UIPasteboard.generalPasteboard.string = text; });
	}
}

JNIEXPORT void JNICALL JNI(textContent)(JNI_ARGS, jlong peer, jstring value,
	jint start, jint end, jboolean editable, jint limit, jstring hint) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		NSString *text = swtString(env, value);
		NSString *placeholder = swtString(env, hint);
		if (text == nil || placeholder == nil) return;
		if (limit <= 0) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Text limit must be positive");
			return;
		}
		swtUI(env, ^{
			SWTUIKitView *view = swtView(peer);
			if (view.kind != SWT(TEXT) || view.nativeEditor == nil) {
				[NSException raise:NSInvalidArgumentException format:@"TEXT peer is required"];
			}
			view.suppressTextCallbacks = YES;
			@try {
				view.textLimit = limit;
				if ([view.nativeEditor isKindOfClass:UITextField.class]) {
					UITextField *field = (UITextField *)view.nativeEditor;
					if (![field.text isEqualToString:text]) field.text = text;
					field.enabled = editable && view.enabled;
					field.placeholder = placeholder;
				} else {
					UITextView *editor = (UITextView *)view.nativeEditor;
					if (![editor.text isEqualToString:text]) editor.text = text;
					editor.editable = editable;
					editor.userInteractionEnabled = view.enabled;
					editor.accessibilityHint = placeholder;
				}
				id<UITextInput> editor = (id<UITextInput>)view.nativeEditor;
				NSUInteger length = text.length;
				NSInteger left = MAX(0, MIN((NSInteger)start, (NSInteger)length));
				NSInteger right = MAX(left, MIN((NSInteger)end, (NSInteger)length));
				UITextPosition *begin = editor.beginningOfDocument;
				UITextPosition *from = [editor positionFromPosition:begin offset:left];
				UITextPosition *to = [editor positionFromPosition:begin offset:right];
				if (from != nil && to != nil) editor.selectedTextRange = [editor textRangeFromPosition:from toPosition:to];
			} @finally { view.suppressTextCallbacks = NO; }
		});
	}
}

/* VoiceOver traits follow the existing SWT ACC role/state owner.
 * Sharing this pure computation with native tests preserves old widget mappings. */
static UIAccessibilityTraits swtAccessibilityTraits(jint role, jint state, BOOL enabled) {
	UIAccessibilityTraits traits = UIAccessibilityTraitNone;
	if (role == SWT(ROLE_PUSHBUTTON) || role == SWT(ROLE_CHECKBUTTON) || role == SWT(ROLE_RADIOBUTTON) || role == SWT(ROLE_COMBOBOX)) traits |= UIAccessibilityTraitButton;
	if (role == SWT(ROLE_LABEL)) traits |= UIAccessibilityTraitStaticText;
	if (role == SWT(ROLE_LINK)) traits |= UIAccessibilityTraitLink;
	if (role == SWT(ROLE_SLIDER)) traits |= UIAccessibilityTraitAdjustable;
	if ((state & (SWT(STATE_SELECTED) | SWT(STATE_CHECKED))) != 0) traits |= UIAccessibilityTraitSelected;
	if ((state & SWT(STATE_DISABLED)) != 0 || !enabled) traits |= UIAccessibilityTraitNotEnabled;
	return traits;
}

JNIEXPORT void JNICALL JNI(setAccessibility)(JNI_ARGS, jlong peer, jstring label, jint role, jint state) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		if (role == SWT(ROLE_SPINBUTTON)) {
			swtThrow(env, "java/lang/UnsupportedOperationException", "Spin button accessibility requires its original SWT widget integration"); return;
		}
		NSString *value = swtString(env, label); if (value == nil) return;
		swtUI(env, ^{
			SWTUIKitView *view = swtView(peer);
			/* Roles/states are the unchanged ACC constants, not a new widget model. */
			UIAccessibilityTraits traits = swtAccessibilityTraits(role, state, view.enabled);
			view.isAccessibilityElement = role != 0 || value.length != 0;
			view.accessibilityRole = role;
			view.accessibilityLabel = role == SWT(ROLE_SLIDER) ? @"Scale" : value;
			view.accessibilityValue = role == SWT(ROLE_SLIDER) ? value : nil;
			view.accessibilityTraits = traits;
			UIAccessibilityPostNotification(UIAccessibilityLayoutChangedNotification, nil);
		});
	}
}

/* CoreGraphics image and GC implementation follows. */

@interface SWTUIKitImage : NSObject
@property(nonatomic) jlong peer;
@property(nonatomic) size_t width;
@property(nonatomic) size_t height;
@property(nonatomic) CGContextRef context;
@property(nonatomic) jlong activeGraphics;
@property(nonatomic) BOOL disposed;
@end
@implementation SWTUIKitImage
- (void)dealloc {
	if (_context != NULL) CGContextRelease(_context);
}
@end

@interface SWTUIKitGraphics : NSObject
@property(nonatomic, strong) SWTUIKitImage *image;
@property(nonatomic) uint32_t foreground;
@property(nonatomic) uint32_t background;
@property(nonatomic) CGFloat alpha;
@property(nonatomic) CGFloat lineWidth;
@property(nonatomic) BOOL antialias;
@property(nonatomic) BOOL textAntialias;
@property(nonatomic) CGAffineTransform transform;
@property(nonatomic) BOOL clipped;
@property(nonatomic) CGRect clip;
@property(nonatomic) CTFontRef font;
@end
@implementation SWTUIKitGraphics
- (void)dealloc { if (_font != NULL) CFRelease(_font); }
@end

static SWTUIKitImage *swtImage(JNIEnv *env, jlong handle) {
	if (!swtOnDisplayThread(env)) return nil;
	SWTUIKitImage *image = swtRegistryGet(&swtImages, handle);
	if (handle <= 0 || image == nil || image.disposed) {
		swtThrow(env, "java/lang/IllegalStateException", "SWT image is disposed or unknown"); return nil;
	}
	return image;
}
static SWTUIKitGraphics *swtGC(JNIEnv *env, jlong handle) {
	if (!swtOnDisplayThread(env)) return nil;
	SWTUIKitGraphics *graphics = swtRegistryGet(&swtGraphics, handle);
	if (handle <= 0 || graphics == nil || graphics.image.disposed) {
		swtThrow(env, "java/lang/IllegalStateException", "SWT GC or its image is disposed or unknown"); return nil;
	}
	return graphics;
}

/* UIKit-compatible BGRA storage is premultiplied; Java's ARGB ingress is straight. */
static uint32_t swtPremultiply(uint32_t color) {
	uint32_t alpha = color >> 24;
	uint32_t red = (((color >> 16) & 255) * alpha + 127) / 255;
	uint32_t green = (((color >> 8) & 255) * alpha + 127) / 255;
	uint32_t blue = ((color & 255) * alpha + 127) / 255;
	return (alpha << 24) | (red << 16) | (green << 8) | blue;
}
static uint32_t swtUnpremultiply(uint32_t color) {
	uint32_t alpha = color >> 24;
	if (alpha == 0) return 0;
	uint32_t red = (((color >> 16) & 255) * 255 + alpha / 2) / alpha;
	uint32_t green = (((color >> 8) & 255) * 255 + alpha / 2) / alpha;
	uint32_t blue = ((color & 255) * 255 + alpha / 2) / alpha;
	return (alpha << 24) | (MIN(red, 255) << 16) | (MIN(green, 255) << 8) | MIN(blue, 255);
}

JNIEXPORT jlong JNICALL JNI(createImage)(JNI_ARGS, jint width, jint height, jintArray argb) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return 0;
		if (width <= 0 || height <= 0 || (uint64_t)width * (uint64_t)height > INT_MAX
			|| (size_t)width > SIZE_MAX / 4 / (size_t)height) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Invalid or overflowing image dimensions"); return 0;
		}
		jsize count = width * height;
		if (argb != NULL && (*env)->GetArrayLength(env, argb) != count) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Pixel array does not match the image dimensions"); return 0;
		}
		SWTUIKitImage *image = [SWTUIKitImage new];
		image.width = (size_t)width; image.height = (size_t)height;
		CGColorSpaceRef colorSpace = CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
		if (colorSpace == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "sRGB color space"); return 0; }
		/* CoreGraphics owns the allocation and any copy-on-write snapshot storage. */
		image.context = CGBitmapContextCreate(NULL, (size_t)width, (size_t)height, 8,
			(size_t)width * 4, colorSpace, kCGBitmapByteOrder32Little | kCGImageAlphaPremultipliedFirst);
		CGColorSpaceRelease(colorSpace);
		if (image.context == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "CoreGraphics bitmap context"); return 0; }
		uint32_t *pixels = CGBitmapContextGetData(image.context);
		if (pixels == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "Image pixels"); return 0; }
		if (argb != NULL) {
			/* Initialize before publishing or taking any snapshot; later mutations
			 * go through CoreGraphics so its copy-on-write ownership stays intact. */
			(*env)->GetIntArrayRegion(env, argb, 0, count, (jint *)pixels);
			if ((*env)->ExceptionCheck(env)) return 0;
			for (jsize i = 0; i < count; i++) pixels[i] = swtPremultiply(pixels[i]);
		} else {
			memset(pixels, 0, (size_t)count * sizeof(uint32_t));
		}
		/* Original SWT coordinates have y increasing downward. */
		CGContextTranslateCTM(image.context, 0, height);
		CGContextScaleCTM(image.context, 1, -1);
		SWTRegistryError error;
		image.peer = swtRegistryAdd(&swtImages, image, &error);
		if (image.peer == 0) { swtThrow(env, error == SWTRegistryMemory ? "java/lang/OutOfMemoryError" : "java/lang/IllegalStateException", "Cannot allocate SWT image registry slot"); return 0; }
		return image.peer;
	}
}

JNIEXPORT void JNICALL JNI(disposeImage)(JNI_ARGS, jlong handle) {
	@autoreleasepool {
		SWTUIKitImage *image = swtImage(env, handle); if (image == nil) return;
		image.disposed = YES;
		swtRegistryRemove(&swtImages, handle);
		/* An outstanding GC retains only the allocation until close; all draws refuse. */
	}
}

JNIEXPORT jintArray JNICALL JNI(imagePixels)(JNI_ARGS, jlong handle) {
	@autoreleasepool {
		SWTUIKitImage *image = swtImage(env, handle); if (image == nil) return NULL;
		jsize count = (jsize)(image.width * image.height);
		jintArray result = (*env)->NewIntArray(env, count);
		if (result == NULL) return NULL;
		uint32_t *pixels = CGBitmapContextGetData(image.context);
		jint block[512];
		for (jsize start = 0; start < count;) {
			jsize length = MIN((jsize)512, count - start);
			for (jsize i = 0; i < length; i++) block[i] = (jint)swtUnpremultiply(pixels[start + i]);
			(*env)->SetIntArrayRegion(env, result, start, length, block);
			if ((*env)->ExceptionCheck(env)) return NULL;
			start += length;
		}
		return result;
	}
}

JNIEXPORT void JNICALL JNI(present)(JNI_ARGS, jlong peer, jlong handle) {
	@autoreleasepool {
		SWTUIKitImage *image = swtImage(env, handle); if (image == nil) return;
		/* CGBitmapContextCreateImage defines an immutable snapshot, including when
		 * CoreGraphics implements it using copy-on-write. Never expose mutable pixels. */
		CGImageRef snapshot = CGBitmapContextCreateImage(image.context);
		if (snapshot == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "Image snapshot"); return; }
		swtUI(env, ^{ swtView(peer).snapshot = snapshot; });
		CGImageRelease(snapshot);
	}
}

JNIEXPORT jlong JNICALL JNI(createGraphics)(JNI_ARGS, jlong handle) {
	@autoreleasepool {
		SWTUIKitImage *image = swtImage(env, handle); if (image == nil) return 0;
		if (image.activeGraphics != 0) { swtThrow(env, "java/lang/IllegalStateException", "Image already has an active GC"); return 0; }
		SWTUIKitGraphics *gc = [SWTUIKitGraphics new];
		gc.image = image; gc.foreground = 0xff000000; gc.background = 0xffffffff;
		gc.alpha = 1; gc.lineWidth = 1; gc.antialias = YES; gc.textAntialias = YES; gc.transform = CGAffineTransformIdentity;
		gc.font = CTFontCreateWithName(CFSTR("Helvetica"), 12, NULL);
		if (gc.font == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "CoreText font"); return 0; }
		SWTRegistryError error;
		jlong peer = swtRegistryAdd(&swtGraphics, gc, &error);
		if (peer == 0) { swtThrow(env, error == SWTRegistryMemory ? "java/lang/OutOfMemoryError" : "java/lang/IllegalStateException", "Cannot allocate SWT GC registry slot"); return 0; }
		image.activeGraphics = peer;
		return peer;
	}
}

JNIEXPORT void JNICALL JNI(disposeGraphics)(JNI_ARGS, jlong handle) {
	@autoreleasepool {
		if (!swtOnDisplayThread(env)) return;
		SWTUIKitGraphics *gc = swtRegistryGet(&swtGraphics, handle);
		if (gc == nil) { swtThrow(env, "java/lang/IllegalStateException", "GC is disposed or unknown"); return; }
		if (gc.image.activeGraphics == handle) gc.image.activeGraphics = 0;
		swtRegistryRemove(&swtGraphics, handle);
	}
}
JNIEXPORT void JNICALL JNI(setForeground)(JNI_ARGS, jlong handle, jint argb) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc != nil) gc.foreground = (uint32_t)argb;
	}
}
JNIEXPORT void JNICALL JNI(setBackground)(JNI_ARGS, jlong handle, jint argb) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc != nil) gc.background = (uint32_t)argb;
	}
}
JNIEXPORT void JNICALL JNI(setAlpha)(JNI_ARGS, jlong handle, jint alpha) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (alpha < 0 || alpha > 255) { swtThrow(env, "java/lang/IllegalArgumentException", "alpha outside 0..255"); return; }
		gc.alpha = alpha / 255.0;
	}
}
JNIEXPORT void JNICALL JNI(setLineWidth)(JNI_ARGS, jlong handle, jfloat width) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (!isfinite(width) || width < 0) { swtThrow(env, "java/lang/IllegalArgumentException", "Invalid line width"); return; }
		gc.lineWidth = width == 0 ? 1 : width;
	}
}
JNIEXPORT void JNICALL JNI(setAntialias)(JNI_ARGS, jlong handle, jboolean enabled) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc != nil) gc.antialias = enabled;
	}
}
JNIEXPORT void JNICALL JNI(setTextAntialias)(JNI_ARGS, jlong handle, jboolean enabled) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc != nil) gc.textAntialias = enabled;
	}
}
JNIEXPORT void JNICALL JNI(setFont)(JNI_ARGS, jlong handle, jstring family, jfloat size, jint style) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (!isfinite(size) || size <= 0) { swtThrow(env, "java/lang/IllegalArgumentException", "Invalid font size"); return; }
		NSString *name = swtString(env, family); if (name == nil) return;
		CTFontRef font = CTFontCreateWithName((__bridge CFStringRef)name, size, NULL);
		if (font == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "CoreText font"); return; }
		CTFontSymbolicTraits traits = ((style & 1) ? kCTFontBoldTrait : 0) | ((style & 2) ? kCTFontItalicTrait : 0);
		if (traits != 0) {
			CTFontRef variant = CTFontCreateCopyWithSymbolicTraits(font, size, NULL, traits, kCTFontBoldTrait | kCTFontItalicTrait);
			if (variant != NULL) { CFRelease(font); font = variant; }
		}
		double height = ceil(CTFontGetAscent(font)) + ceil(CTFontGetDescent(font)) + ceil(CTFontGetLeading(font));
		if (!isfinite(height) || height < 0 || height > INT_MAX) {
			CFRelease(font); swtThrow(env, "java/lang/IllegalArgumentException", "Font metrics exceed SWT integer coordinates"); return;
		}
		CTFontRef old = gc.font; gc.font = font; if (old != NULL) CFRelease(old);
	}
}
JNIEXPORT void JNICALL JNI(setTransform)(JNI_ARGS, jlong handle, jfloatArray matrix) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (matrix == NULL) { gc.transform = CGAffineTransformIdentity; return; }
		if ((*env)->GetArrayLength(env, matrix) != 6) { swtThrow(env, "java/lang/IllegalArgumentException", "Affine matrix needs six values"); return; }
		jfloat values[6]; (*env)->GetFloatArrayRegion(env, matrix, 0, 6, values);
		if ((*env)->ExceptionCheck(env)) return;
		for (int i = 0; i < 6; i++) if (!isfinite(values[i])) { swtThrow(env, "java/lang/IllegalArgumentException", "Non-finite transform"); return; }
		gc.transform = CGAffineTransformMake(values[0], values[1], values[2], values[3], values[4], values[5]);
	}
}
JNIEXPORT void JNICALL JNI(setClipping)(JNI_ARGS, jlong handle, jboolean enabled, jint x, jint y, jint width, jint height) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (enabled && (width < 0 || height < 0)) { swtThrow(env, "java/lang/IllegalArgumentException", "Negative clip dimensions"); return; }
		gc.clipped = enabled; gc.clip = CGRectMake(x, y, width, height);
	}
}

static CGContextRef swtBegin(SWTUIKitGraphics *gc) {
	CGContextRef context = gc.image.context;
	CGContextSaveGState(context);
	CGContextConcatCTM(context, gc.transform);
	if (gc.clipped) CGContextClipToRect(context, gc.clip);
	CGContextSetAlpha(context, gc.alpha);
	CGContextSetLineWidth(context, gc.lineWidth);
	CGContextSetShouldAntialias(context, gc.antialias);
	uint32_t fg = gc.foreground, bg = gc.background;
	CGContextSetRGBStrokeColor(context, ((fg >> 16) & 255) / 255.0, ((fg >> 8) & 255) / 255.0, (fg & 255) / 255.0, (fg >> 24) / 255.0);
	CGContextSetRGBFillColor(context, ((bg >> 16) & 255) / 255.0, ((bg >> 8) & 255) / 255.0, (bg & 255) / 255.0, (bg >> 24) / 255.0);
	return context;
}

static CGRect swtClipBounds(SWTUIKitGraphics *gc) {
	CGContextRef context = swtBegin(gc);
	CGRect bounds = CGContextGetClipBoundingBox(context);
	CGContextRestoreGState(context);
	return bounds;
}

JNIEXPORT jintArray JNICALL JNI(getClipping)(JNI_ARGS, jlong handle) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return NULL;
		CGRect bounds = swtClipBounds(gc);
		jint values[4] = {0, 0, 0, 0};
		if (!CGRectIsNull(bounds) && !CGRectIsEmpty(bounds)) {
			double x = floor(CGRectGetMinX(bounds)), y = floor(CGRectGetMinY(bounds));
			double width = ceil(CGRectGetMaxX(bounds)) - x, height = ceil(CGRectGetMaxY(bounds)) - y;
			if (!isfinite(x) || !isfinite(y) || !isfinite(width) || !isfinite(height)
					|| x < INT_MIN || x > INT_MAX || y < INT_MIN || y > INT_MAX
					|| width < 0 || width > INT_MAX || height < 0 || height > INT_MAX) {
				swtThrow(env, "java/lang/IllegalArgumentException", "Clip bounds exceed SWT integer coordinates"); return NULL;
			}
			values[0] = (jint)x; values[1] = (jint)y; values[2] = (jint)width; values[3] = (jint)height;
		}
		return swtInts(env, values, 4);
	}
}

JNIEXPORT void JNICALL JNI(drawLine)(JNI_ARGS, jlong handle, jint x1, jint y1, jint x2, jint y2) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		CGContextRef context = swtBegin(gc);
		CGContextBeginPath(context); CGContextMoveToPoint(context, x1, y1); CGContextAddLineToPoint(context, x2, y2);
		CGContextStrokePath(context); CGContextRestoreGState(context);
	}
}
JNIEXPORT void JNICALL JNI(drawShape)(JNI_ARGS, jlong handle, jint kind, jboolean fill, jint x, jint y, jint width, jint height) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (kind < 0 || kind > 1) { swtThrow(env, "java/lang/IllegalArgumentException", "Unknown shape"); return; }
		CGRect rect = CGRectStandardize(CGRectMake(x, y, width, height));
		CGContextRef context = swtBegin(gc);
		if (kind == 0) {
			if (fill) CGContextFillRect(context, rect); else CGContextStrokeRect(context, rect);
		} else {
			if (fill) CGContextFillEllipseInRect(context, rect); else CGContextStrokeEllipseInRect(context, rect);
		}
		CGContextRestoreGState(context);
	}
}
/* JNI and the real simulator harness call the same current renderer helpers. */
static BOOL swtDrawRoundRectangle(SWTUIKitGraphics *gc, BOOL fill, CGRect bounds, CGFloat arcWidth, CGFloat arcHeight) {
	CGRect rect = CGRectStandardize(bounds);
	CGFloat rx = MIN(rect.size.width, fabs(arcWidth)) / 2;
	CGFloat ry = MIN(rect.size.height, fabs(arcHeight)) / 2;
	CGPathRef path = rx == 0 || ry == 0 ? CGPathCreateWithRect(rect, NULL)
			: CGPathCreateWithRoundedRect(rect, rx, ry, NULL);
	if (path == NULL) return NO;
	CGContextRef context = swtBegin(gc);
	CGContextBeginPath(context); CGContextAddPath(context, path);
	if (fill) CGContextFillPath(context); else CGContextStrokePath(context);
	CGContextRestoreGState(context); CGPathRelease(path);
	return YES;
}

static BOOL swtDrawArc(SWTUIKitGraphics *gc, BOOL fill, CGRect bounds, jint startAngle, jint arcAngle) {
	CGRect rect = CGRectStandardize(bounds);
	if (rect.size.width == 0 || rect.size.height == 0 || arcAngle == 0) return YES;
	if (fabs((double)arcAngle) >= 360) {
		CGContextRef context = swtBegin(gc);
		if (fill) CGContextFillEllipseInRect(context, rect); else CGContextStrokeEllipseInRect(context, rect);
		CGContextRestoreGState(context); return YES;
	}
	CGMutablePathRef path = CGPathCreateMutable();
	if (path == NULL) return NO;
	CGFloat cx = CGRectGetMidX(rect), cy = CGRectGetMidY(rect);
	CGAffineTransform ellipse = CGAffineTransformMake(rect.size.width / 2, 0, 0, rect.size.height / 2, cx, cy);
	if (fill) CGPathMoveToPoint(path, NULL, cx, cy);
	/* SWT uses counterclockwise positive angles in its y-down image space. */
	CGFloat start = -fmod((double)startAngle, 360) * (CGFloat)M_PI / 180;
	CGFloat end = start - (CGFloat)arcAngle * (CGFloat)M_PI / 180;
	CGPathAddArc(path, &ellipse, 0, 0, 1, start, end, arcAngle > 0);
	if (fill) CGPathCloseSubpath(path);
	CGContextRef context = swtBegin(gc);
	CGContextBeginPath(context); CGContextAddPath(context, path);
	if (fill) CGContextFillPath(context); else CGContextStrokePath(context);
	CGContextRestoreGState(context); CGPathRelease(path);
	return YES;
}

JNIEXPORT void JNICALL JNI(drawRoundRectangle)(JNI_ARGS, jlong handle, jboolean fill, jint x, jint y, jint width, jint height, jint arcWidth, jint arcHeight) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (!swtDrawRoundRectangle(gc, fill, CGRectMake(x, y, width, height), arcWidth, arcHeight))
			swtThrow(env, "java/lang/OutOfMemoryError", "Rounded rectangle path");
	}
}
JNIEXPORT void JNICALL JNI(drawArc)(JNI_ARGS, jlong handle, jboolean fill, jint x, jint y, jint width, jint height, jint startAngle, jint arcAngle) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (!swtDrawArc(gc, fill, CGRectMake(x, y, width, height), startAngle, arcAngle))
			swtThrow(env, "java/lang/OutOfMemoryError", "Arc path");
	}
}
JNIEXPORT void JNICALL JNI(drawPolygon)(JNI_ARGS, jlong handle, jintArray points, jboolean fill) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		if (points == NULL) { swtThrow(env, "java/lang/NullPointerException", "points"); return; }
		jsize length = (*env)->GetArrayLength(env, points);
		if ((length & 1) != 0) { swtThrow(env, "java/lang/IllegalArgumentException", "Polygon requires coordinate pairs"); return; }
		if (length == 0) return;
		if ((size_t)length > SIZE_MAX / sizeof(jint)) { swtThrow(env, "java/lang/OutOfMemoryError", "Polygon too large"); return; }
		jint *values = malloc((size_t)length * sizeof(jint));
		if (values == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "Polygon coordinates"); return; }
		(*env)->GetIntArrayRegion(env, points, 0, length, values);
		if ((*env)->ExceptionCheck(env)) { free(values); return; }
		CGContextRef context = swtBegin(gc);
		CGContextBeginPath(context); CGContextMoveToPoint(context, values[0], values[1]);
		for (jsize i = 2; i < length; i += 2) CGContextAddLineToPoint(context, values[i], values[i + 1]);
		CGContextClosePath(context);
		if (fill) CGContextFillPath(context); else CGContextStrokePath(context);
		CGContextRestoreGState(context); free(values);
	}
}

/* Shape with CoreText, preserving UTF-16. Mnemonics are rendering metadata;
 * tabs use actual space advances and delimiters do not split surrogate pairs. */
static BOOL swtLayoutText(SWTUIKitGraphics *gc, NSString *text, jint flags, CGSize *extent,
	void (^draw)(CTLineRef, CGFloat, CGFloat)) {
	CGFloat ascent = ceil(CTFontGetAscent(gc.font));
	CGFloat lineHeight = ascent + ceil(CTFontGetDescent(gc.font)) + ceil(CTFontGetLeading(gc.font));
	if (lineHeight < 1) lineHeight = 1;
	NSDictionary *attributes = @{(__bridge NSString *)kCTFontAttributeName: (__bridge id)gc.font,
		(__bridge NSString *)kCTForegroundColorFromContextAttributeName: @YES};
	NSAttributedString *spaceString = [[NSAttributedString alloc] initWithString:@" " attributes:attributes];
	CTLineRef space = CTLineCreateWithAttributedString((__bridge CFAttributedStringRef)spaceString);
	if (space == NULL) return NO;
	CGFloat tabWidth = MAX(1.0, CTLineGetTypographicBounds(space, NULL, NULL, NULL) * 8);
	CFRelease(space);
	CGFloat x = 0, y = 0, maximum = 0;
	NSMutableString *segment = [NSMutableString string];
	NSMutableIndexSet *underlines = [NSMutableIndexSet indexSet];
	BOOL mnemonic = NO;
	NSUInteger length = text.length;
	for (NSUInteger i = 0; i <= length; i++) {
		unichar ch = i == length ? 0 : [text characterAtIndex:i];
		BOOL delimiter = (flags & SWT(DRAW_DELIMITER)) != 0 && (ch == '\r' || ch == '\n');
		BOOL tab = (flags & SWT(DRAW_TAB)) != 0 && ch == '\t';
		if (i == length || delimiter || tab) {
			NSMutableAttributedString *run = [[NSMutableAttributedString alloc] initWithString:segment attributes:attributes];
			[underlines enumerateIndexesUsingBlock:^(NSUInteger index, BOOL *stop) {
				(void)stop;
				NSUInteger count = 1;
				if (index + 1 < segment.length && CFStringIsSurrogateHighCharacter([segment characterAtIndex:index])
					&& CFStringIsSurrogateLowCharacter([segment characterAtIndex:index + 1])) count = 2;
				[run addAttribute:(__bridge NSString *)kCTUnderlineStyleAttributeName value:@(kCTUnderlineStyleSingle) range:NSMakeRange(index, count)];
			}];
			CTLineRef line = CTLineCreateWithAttributedString((__bridge CFAttributedStringRef)run);
			if (line == NULL) return NO;
			CGFloat advance = CTLineGetTypographicBounds(line, NULL, NULL, NULL);
			if (draw != nil) draw(line, x, y + ascent);
			CFRelease(line);
			x += advance; maximum = MAX(maximum, x);
			[segment setString:@""]; [underlines removeAllIndexes]; mnemonic = NO;
			if (delimiter) {
				x = 0; y += lineHeight;
				if (ch == '\r' && i + 1 < length && [text characterAtIndex:i + 1] == '\n') i++;
			} else if (tab) {
				x = (floor(x / tabWidth) + 1) * tabWidth; maximum = MAX(maximum, x);
			}
			continue;
		}
		if ((flags & SWT(DRAW_MNEMONIC)) != 0 && ch == '&') {
			if (i + 1 < length && [text characterAtIndex:i + 1] == '&') { i++; }
			else { mnemonic = YES; continue; }
		}
		if (mnemonic) { [underlines addIndex:segment.length]; mnemonic = NO; }
		[segment appendString:[NSString stringWithCharacters:&ch length:1]];
	}
	*extent = CGSizeMake(ceil(maximum), ceil(y + lineHeight));
	return YES;
}

static BOOL swtDrawText(SWTUIKitGraphics *gc, NSString *text, jint x, jint y, jint flags) {
	CGContextRef context = swtBegin(gc);
	CGSize extent;
	if ((flags & SWT(DRAW_TRANSPARENT)) == 0) {
		if (!swtLayoutText(gc, text, flags, &extent, nil)) { CGContextRestoreGState(context); return NO; }
		CGContextFillRect(context, CGRectMake(x, y, extent.width, extent.height));
	}
	uint32_t fg = gc.foreground;
	CGContextSetRGBFillColor(context, ((fg >> 16) & 255) / 255.0, ((fg >> 8) & 255) / 255.0, (fg & 255) / 255.0, (fg >> 24) / 255.0);
	CGContextSetShouldAntialias(context, gc.textAntialias);
	CGContextSetTextMatrix(context, CGAffineTransformMakeScale(1, -1));
	BOOL result = swtLayoutText(gc, text, flags, &extent, ^(CTLineRef line, CGFloat offsetX, CGFloat baseline) {
		CGContextSetTextPosition(context, x + offsetX, y + baseline);
		CTLineDraw(line, context);
	});
	CGContextRestoreGState(context);
	return result;
}

JNIEXPORT void JNICALL JNI(drawText)(JNI_ARGS, jlong handle, jstring value, jint x, jint y, jint flags) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		NSString *text = swtString(env, value); if (text == nil) return;
		if (!swtDrawText(gc, text, x, y, flags)) swtThrow(env, "java/lang/OutOfMemoryError", "CoreText layout");
	}
}
JNIEXPORT jintArray JNICALL JNI(textExtent)(JNI_ARGS, jlong handle, jstring value, jint flags) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return NULL;
		NSString *text = swtString(env, value); if (text == nil) return NULL;
		CGSize extent;
		if (!swtLayoutText(gc, text, flags, &extent, nil)) { swtThrow(env, "java/lang/OutOfMemoryError", "CoreText layout"); return NULL; }
		if (!isfinite(extent.width) || !isfinite(extent.height) || extent.width > INT_MAX || extent.height > INT_MAX) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Text extent exceeds SWT integer coordinates"); return NULL;
		}
		jint values[] = {(jint)extent.width, (jint)extent.height};
		return swtInts(env, values, 2);
	}
}
JNIEXPORT jintArray JNICALL JNI(fontMetrics)(JNI_ARGS, jlong handle) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return NULL;
		double ascent = ceil(CTFontGetAscent(gc.font));
		double descent = ceil(CTFontGetDescent(gc.font));
		double leading = ceil(CTFontGetLeading(gc.font));
		CGSize alphabet;
		if (!swtLayoutText(gc, @"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ", 0, &alphabet, nil)) {
			swtThrow(env, "java/lang/OutOfMemoryError", "CoreText layout"); return NULL;
		}
		double average = ceil(alphabet.width / 52), height = ascent + descent + leading;
		if (!isfinite(ascent) || !isfinite(descent) || !isfinite(leading) || !isfinite(average)
			|| ascent < 0 || descent < 0 || leading < 0 || average < 0
			|| height > INT_MAX || average > INT_MAX) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Font metrics exceed SWT integer coordinates"); return NULL;
		}
		jint values[] = {(jint)ascent, (jint)descent, (jint)average, (jint)leading, (jint)height};
		return swtInts(env, values, 5);
	}
}

JNIEXPORT void JNICALL JNI(drawImage)(JNI_ARGS, jlong handle, jlong sourceHandle,
	jint sx, jint sy, jint sw, jint sh, jint dx, jint dy, jint dw, jint dh) {
	@autoreleasepool {
		SWTUIKitGraphics *gc = swtGC(env, handle); if (gc == nil) return;
		SWTUIKitImage *source = swtImage(env, sourceHandle); if (source == nil) return;
		if (sx < 0 || sy < 0 || sw < 0 || sh < 0 || dw < 0 || dh < 0
			|| (uint64_t)(uint32_t)sx + (uint64_t)(uint32_t)sw > source.width
			|| (uint64_t)(uint32_t)sy + (uint64_t)(uint32_t)sh > source.height) {
			swtThrow(env, "java/lang/IllegalArgumentException", "Invalid source or destination image rectangle"); return;
		}
		if (sw == 0 || sh == 0 || dw == 0 || dh == 0) return;
		CGImageRef snapshot = CGBitmapContextCreateImage(source.context);
		if (snapshot == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "Source snapshot"); return; }
		CGImageRef cropped = CGImageCreateWithImageInRect(snapshot, CGRectMake(sx, sy, sw, sh));
		CGImageRelease(snapshot);
		if (cropped == NULL) { swtThrow(env, "java/lang/OutOfMemoryError", "Image crop"); return; }
		CGContextRef context = swtBegin(gc);
		CGContextTranslateCTM(context, dx, (CGFloat)dy + dh); CGContextScaleCTM(context, 1, -1);
		CGContextDrawImage(context, CGRectMake(0, 0, dw, dh), cropped);
		CGContextRestoreGState(context); CGImageRelease(cropped);
	}
}

static JNINativeMethod swtMethods[] = {
	{"connect", "(Lorg/eclipse/swt/internal/mobile/MobilePlatform$EventSink;)V", (void *)JNI(connect)},
	{"disconnect", "()V", (void *)JNI(disconnect)},
	{"checkFailure", "()V", (void *)JNI(checkFailure)},
	{"displayBounds", "()[I", (void *)JNI(displayBounds)},
	{"dpi", "()[I", (void *)JNI(dpi)},
	{"createControl", "(IJI)J", (void *)JNI(createControl)},
	{"disposeControl", "(J)V", (void *)JNI(disposeControl)},
	{"setBounds", "(JIIII)V", (void *)JNI(setBounds)},
	{"setVisible", "(JZ)V", (void *)JNI(setVisible)},
	{"setEnabled", "(JZ)V", (void *)JNI(setEnabled)},
	{"setBorderRelief", "(JI)V", (void *)JNI(setBorderRelief)},
	{"setBorderBevel", "(JI)V", (void *)JNI(setBorderBevel)},
	{"setTitle", "(JLjava/lang/String;)V", (void *)JNI(setTitle)},
	{"textContent", "(JLjava/lang/String;IIZILjava/lang/String;)V", (void *)JNI(textContent)},
	{"getClipboardText", "()Ljava/lang/String;", (void *)JNI(getClipboardText)},
	{"setClipboardText", "(Ljava/lang/String;)V", (void *)JNI(setClipboardText)},
	{"requestFocus", "(J)Z", (void *)JNI(requestFocus)},
	{"setAccessibility", "(JLjava/lang/String;II)V", (void *)JNI(setAccessibility)},
	{"present", "(JJ)V", (void *)JNI(present)},
	{"createImage", "(II[I)J", (void *)JNI(createImage)},
	{"disposeImage", "(J)V", (void *)JNI(disposeImage)},
	{"imagePixels", "(J)[I", (void *)JNI(imagePixels)},
	{"createGraphics", "(J)J", (void *)JNI(createGraphics)},
	{"disposeGraphics", "(J)V", (void *)JNI(disposeGraphics)},
	{"setForeground", "(JI)V", (void *)JNI(setForeground)},
	{"setBackground", "(JI)V", (void *)JNI(setBackground)},
	{"setAlpha", "(JI)V", (void *)JNI(setAlpha)},
	{"setLineWidth", "(JF)V", (void *)JNI(setLineWidth)},
	{"setAntialias", "(JZ)V", (void *)JNI(setAntialias)},
	{"setTextAntialias", "(JZ)V", (void *)JNI(setTextAntialias)},
	{"setFont", "(JLjava/lang/String;FI)V", (void *)JNI(setFont)},
	{"setTransform", "(J[F)V", (void *)JNI(setTransform)},
	{"setClipping", "(JZIIII)V", (void *)JNI(setClipping)},
	{"getClipping", "(J)[I", (void *)JNI(getClipping)},
	{"drawLine", "(JIIII)V", (void *)JNI(drawLine)},
	{"drawShape", "(JIZIIII)V", (void *)JNI(drawShape)},
	{"drawRoundRectangle", "(JZIIIIII)V", (void *)JNI(drawRoundRectangle)},
	{"drawArc", "(JZIIIIII)V", (void *)JNI(drawArc)},
	{"drawPolygon", "(J[IZ)V", (void *)JNI(drawPolygon)},
	{"drawText", "(JLjava/lang/String;III)V", (void *)JNI(drawText)},
	{"drawImage", "(JJIIIIIIII)V", (void *)JNI(drawImage)},
	{"textExtent", "(JLjava/lang/String;I)[I", (void *)JNI(textExtent)},
	{"fontMetrics", "(J)[I", (void *)JNI(fontMetrics)}
};

jint SWTUIKitRegister(JavaVM *vm, JNIEnv *env) {
	if (vm == NULL || env == NULL || (swtVM != NULL && swtVM != vm)) return JNI_ERR;
	jclass type = (*env)->FindClass(env, "org/eclipse/swt/internal/ios/OS");
	if (type == NULL) return JNI_ERR;
	jint result = (*env)->RegisterNatives(env, type, swtMethods, (jint)(sizeof(swtMethods) / sizeof(swtMethods[0])));
	(*env)->DeleteLocalRef(env, type);
	if (result == JNI_OK) swtVM = vm;
	return result;
}

/* Optional static-library convention. The explicit bootstrap calls the same
 * registration owner, avoiding dlsym assumptions and linker dead stripping. */
JNIEXPORT jint JNICALL JNI_OnLoad_swt_ios(JavaVM *vm, void *reserved) {
	(void)reserved;
	JNIEnv *env = NULL;
	if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_8) != JNI_OK) return JNI_ERR;
	return SWTUIKitRegister(vm, env) == JNI_OK ? JNI_VERSION_1_8 : JNI_ERR;
}
