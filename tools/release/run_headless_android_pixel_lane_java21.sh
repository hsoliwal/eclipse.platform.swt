#!/usr/bin/env bash
# SPDX-License-Identifier: EPL-2.0
# Compile the actual Android SWT pixel-copy owner with a test-only Bitmap shim.
set -euo pipefail
cd "$(dirname "$0")/../.."
out=target/m3-swt-android-pixel-lane
mkdir -p "$out/classes"
java_cmd="${JAVA_HOME:+$JAVA_HOME/bin/}java"
javac_cmd="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
"$java_cmd" -version > "$out/java-version.txt" 2>&1
"$javac_cmd" -version > "$out/javac-version.txt" 2>&1
owner='bundles/org.eclipse.swt/Eclipse SWT/android/org/eclipse/swt/internal/android/AndroidPixels.java'
native='bundles/org.eclipse.swt/Eclipse SWT PI/android/library/swt_pixels.c'
stub='tools/release/headless-stubs/android/graphics/Bitmap.java'
contract='tools/release/java/org/eclipse/swt/internal/android/AndroidPixelLaneContract.java'
# The real native implementation locks pixels and copies a possibly unbounded rectangle.
# A fast JNI annotation here could delay GC; keep the actual Android source JDK21-compilable.
if grep -Eq '^[[:space:]]*@(FastNative|CriticalNative)[[:space:]]*$' "$owner"; then
  echo 'refused: unbounded bitmap lock/copy must use regular JNI' >&2
  exit 1
fi
grep -q 'AndroidBitmap_lockPixels' "$native"
sha256sum "$owner" "$native" "$stub" "$contract" > "$out/SOURCE_SHA256SUMS"
"$javac_cmd" --release 21 -Xlint:all -Werror -d "$out/classes" \
 "$owner" "$stub" "$contract" > "$out/compile.log" 2>&1
"$java_cmd" -ea -cp "$out/classes" org.eclipse.swt.internal.android.AndroidPixelLaneContract \
 | tee "$out/run.log"
sha256sum "$out/SOURCE_SHA256SUMS" "$out/compile.log" "$out/run.log" \
 > "$out/EVIDENCE_SHA256SUMS"
