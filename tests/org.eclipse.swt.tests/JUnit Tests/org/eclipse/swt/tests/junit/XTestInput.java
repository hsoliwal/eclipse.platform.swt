/*******************************************************************************
 * Copyright (c) 2026 vogella GmbH and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Lars Vogel - initial API and implementation
 *******************************************************************************/
package org.eclipse.swt.tests.junit;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Array;
import java.util.Locale;
import java.util.Optional;

/**
 * Real pointer and key input through the X server's XTest extension, which unlike
 * Display.post also holds the button for the motion events that follow a press.
 */
final class XTestInput implements AutoCloseable {
	private static final long XK_ESCAPE = 0xff1b;

	private final long display;
	private final MethodHandle fakeMotion;
	private final MethodHandle fakeButton;
	private final MethodHandle fakeKey;
	private final MethodHandle keysymToKeycode;
	private final MethodHandle flush;
	private final MethodHandle closeDisplay;
	private boolean buttonDown;

	private XTestInput(long display) throws ReflectiveOperationException {
		this.display = display;
		fakeMotion = downcall("libXtst.so.6", "XTestFakeMotionEvent", int.class, long.class, int.class, int.class, int.class, long.class);
		fakeButton = downcall("libXtst.so.6", "XTestFakeButtonEvent", int.class, long.class, int.class, int.class, long.class);
		fakeKey = downcall("libXtst.so.6", "XTestFakeKeyEvent", int.class, long.class, int.class, int.class, long.class);
		keysymToKeycode = downcall("libX11.so.6", "XKeysymToKeycode", byte.class, long.class, long.class);
		flush = downcall("libX11.so.6", "XFlush", int.class, long.class);
		closeDisplay = downcall("libX11.so.6", "XCloseDisplay", int.class, long.class);
	}

	/** Opens a connection to the X server of DISPLAY, or returns null if XTest is not available. */
	static XTestInput open() {
		try {
			downcall("libXtst.so.6", "XTestFakeMotionEvent", int.class, long.class, int.class, int.class, int.class, long.class);
			long display = (long) downcall("libX11.so.6", "XOpenDisplay", long.class, long.class).invokeExact(0L);
			return display == 0 ? null : new XTestInput(display);
		} catch (Throwable e) {
			return null;
		}
	}

	/** A downcall handle; the Foreign Function API is reached by reflection as it is final only since Java 22. Pointers are longs. */
	private static MethodHandle downcall(String library, String symbol, Class<?> result, Class<?>... arguments) throws ReflectiveOperationException {
		Class<?> arena = Class.forName("java.lang.foreign.Arena"), symbolLookup = Class.forName("java.lang.foreign.SymbolLookup");
		Class<?> memoryLayout = Class.forName("java.lang.foreign.MemoryLayout"), valueLayout = Class.forName("java.lang.foreign.ValueLayout");
		Class<?> functionDescriptor = Class.forName("java.lang.foreign.FunctionDescriptor"), linker = Class.forName("java.lang.foreign.Linker");
		Class<?> option = Class.forName("java.lang.foreign.Linker$Option");
		Object lookup = symbolLookup.getMethod("libraryLookup", String.class, arena).invoke(null, library, arena.getMethod("global").invoke(null));
		Object address = ((Optional<?>) symbolLookup.getMethod("find", String.class).invoke(lookup, symbol)).orElseThrow();
		Object layouts = Array.newInstance(memoryLayout, arguments.length);
		for (int i = 0; i < arguments.length; i++) {
			Array.set(layouts, i, valueLayout.getField("JAVA_" + arguments[i].getName().toUpperCase(Locale.ROOT)).get(null));
		}
		Object descriptor = functionDescriptor.getMethod("of", memoryLayout, layouts.getClass())
				.invoke(null, valueLayout.getField("JAVA_" + result.getName().toUpperCase(Locale.ROOT)).get(null), layouts);
		return (MethodHandle) linker.getMethod("downcallHandle", Class.forName("java.lang.foreign.MemorySegment"), functionDescriptor, option.arrayType())
				.invoke(linker.getMethod("nativeLinker").invoke(null), address, descriptor, Array.newInstance(option, 0));
	}

	void move(int x, int y) {
		call(() -> {
			int result1 = (int) fakeMotion.invokeExact(display, -1, x, y, 0L);
		});
	}

	void button(boolean down) {
		buttonDown = down;
		call(() -> {
			int result2 = (int) fakeButton.invokeExact(display, 1, down ? 1 : 0, 0L);
		});
	}

	void escape() {
		call(() -> {
			int keycode = Byte.toUnsignedInt((byte) keysymToKeycode.invokeExact(display, XK_ESCAPE));
			int result3 = (int) fakeKey.invokeExact(display, keycode, 1, 0L);
			int result4 = (int) fakeKey.invokeExact(display, keycode, 0, 0L);
		});
	}

	/** Presses at a display point, optionally presses Escape, then moves past the drag threshold and releases. */
	void pressMoveRelease(int x, int y, boolean escapeWhileHeld) throws InterruptedException {
		move(x, y);
		SwtTestUtil.processEvents(100, null);
		button(true);
		SwtTestUtil.processEvents(100, null);
		if (escapeWhileHeld) {
			escape();
			SwtTestUtil.processEvents(100, null);
		}
		for (int i = 1; i <= 6; i++) {
			move(x, y + 4 * i);
			SwtTestUtil.processEvents(30, null);
		}
		SwtTestUtil.processEvents(200, null);
		button(false);
		SwtTestUtil.processEvents(200, null);
	}

	@Override
	public void close() {
		if (buttonDown) button(false);
		try {
			int result5 = (int) closeDisplay.invokeExact(display);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private interface NativeCall {
		void run() throws Throwable;
	}

	private void call(NativeCall action) {
		try {
			action.run();
			int result6 = (int) flush.invokeExact(display);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}
}
