/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.internal.viewport;

import java.util.Objects;

/**
 * Callback-semantic adapter for optional game framework input.
 * Does not link SDL3/libGDX into SWT: callers feed primitive input events
 * and keep ownership of the SWT Display, widget focus and accessibility.
 */
public final class GameFrameworkPointerBridge {
    private final GamePointerGestures gestures;
    private int width, height;

    public GameFrameworkPointerBridge(GamePointerGestures gestures, int width, int height) {
        this.gestures = Objects.requireNonNull(gestures, "gestures");
        resize(width, height);
    }
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("positive client extent required");
        this.width = width;
        this.height = height;
    }
    /** libGDX InputProcessor-compatible stable pointer index until release. */
    public boolean libGdxTouchDown(long timeNs, int screenX, int screenY, int pointer) {
        return pointer >= 0 && pointer < GamePointerGestures.MAX_POINTERS
                && gestures.pointer(timeNs, GamePointerGestures.DOWN, pointer + 1L, screenX, screenY);
    }
    public boolean libGdxTouchDragged(long timeNs, int screenX, int screenY, int pointer) {
        return pointer >= 0 && pointer < GamePointerGestures.MAX_POINTERS
                && gestures.pointer(timeNs, GamePointerGestures.MOVE, pointer + 1L, screenX, screenY);
    }
    public boolean libGdxTouchUp(long timeNs, int screenX, int screenY, int pointer) {
        return pointer >= 0 && pointer < GamePointerGestures.MAX_POINTERS
                && gestures.pointer(timeNs, GamePointerGestures.UP, pointer + 1L, screenX, screenY);
    }
    /** SDL3 finger coordinates are normalized to the current input window. */
    public boolean sdlFinger(long timeNs, int phase, long fingerId, float nx, float ny) {
        if (!Float.isFinite(nx) || !Float.isFinite(ny)
                || nx < 0 || nx > 1 || ny < 0 || ny > 1) return false;
        return gestures.pointer(timeNs, phase, fingerId, nx * width, ny * height);
    }
    /** Android/iOS platform adapters can supply a coherent multi-finger frame. */
    public boolean motionFrame(long timeNs, long[] pointerIds, float[] x, float[] y, int count) {
        return gestures.moveFrame(timeNs, pointerIds, x, y, count);
    }
    public boolean cancel(long timeNs) {
        return gestures.pointer(timeNs, GamePointerGestures.CANCEL, 0, 0, 0);
    }
}
