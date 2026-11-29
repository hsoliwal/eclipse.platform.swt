<!-- SPDX-License-Identifier: EPL-2.0 -->
# Android SWT bitmap pixel mover: regular JNI for GC safety (2026-11-29)

Original owner: `AndroidPixels.moveNative(Bitmap,int,int,int,int,int,int)`,
backed by `Eclipse SWT PI/android/library/swt_pixels.c`. The native
owner calls `AndroidBitmap_lockPixels`, copies a potentially unbounded
rectangle and unlocks the bitmap. An ART `@FastNative` transition
can prevent thread suspension for garbage collection while the call
runs; Android explicitly warns against long-running or lock-acquiring
`@FastNative` methods. This is regular JNI again; **no JNI
descriptor, C signature, bitmap movement algorithm, native loader,
SWT public API, or bounded Java fallback is changed**.

A strict Java21 headless gate uses the production `AndroidPixels.java`
(with a test-only Bitmap), the existing 3,008-case random/wide/overlap
oracle, and a native signature reflection check. The shell gate
rejects future fast-native annotations for this unbounded operation and
pins both the actual Java owner and its native C lock/memmove source.
The mobile source SHA-256 manifest is updated only for this file.

Test-first local evidence (JDK 21): baseline failed with two missing
`dalvik.annotation.optimization.FastNative` compiler errors; the
modified production source passed `--release 21 -Xlint:all -Werror`
and **3,008** oracle cases with maximum Java lane **65,536 pixels**.
This proves the Java fallback and binary/native descriptor only.
Actual Android device GC pauses, native image presentation, JNI
performance, APK packaging, iOS and cross-platform releases require
their own native CI/device acceptance.

Donors: Android official JNI guidance
https://developer.android.com/ndk/guides/jni-tips
No foreign source copied; this change keeps the original SWT mobile
widget and Java/JNI owners and the existing OpenRewrite recipe engine.
