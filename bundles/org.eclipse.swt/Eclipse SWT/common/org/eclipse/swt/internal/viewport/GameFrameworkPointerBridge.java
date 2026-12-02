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

    // SDL3 contacts are identified by (touchID, fingerID), not fingerID alone.
    // Keep 16 collision-free negative synthetic IDs distinct from libGDX's
    // positive pointer indexes. This state is parent-owned, bounded and pooled.
    private final long[] sdlTouchDevices = new long[GamePointerGestures.MAX_POINTERS];
    private final long[] sdlFingerIds = new long[GamePointerGestures.MAX_POINTERS];
    private final boolean[] sdlOccupied = new boolean[GamePointerGestures.MAX_POINTERS];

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
    /**
     * Historical finger-only SDL entry point. Retains the original raw ID
     * contract for callers that also use motionFrame with raw finger IDs.
     * Use the device-aware overload for SDL3's full (touchID, fingerID) tuple.
     * SDL3's normalized coordinates can legitimately extend beyond [0,1]
     * for letterboxed presentations or out-of-window motion.
     */
    public boolean sdlFinger(long timeNs, int phase, long fingerId, float nx, float ny) {
        if (!Float.isFinite(nx) || !Float.isFinite(ny)) return false;
        return gestures.pointer(timeNs, phase, fingerId, nx * width, ny * height);
    }
    /**
     * SDL3 tuple-aware finger event. Identical finger IDs on separate devices
     * cannot alias, and these reserved contact IDs cannot alias libGDX indexes.
     * SDL3 cancellation cancels the whole gesture rather than producing a fling.
     */
    public boolean sdlFinger(long timeNs, int phase, long touchDeviceId,
            long fingerId, float nx, float ny) {
        if (phase == GamePointerGestures.CANCEL) return cancel(timeNs);
        if (!Float.isFinite(nx) || !Float.isFinite(ny)) return false;
        int existing = findSdlContact(touchDeviceId, fingerId);
        if (phase == GamePointerGestures.DOWN) {
            if (existing >= 0) return false;
            for (int i = 0; i < sdlOccupied.length; i++) {
                if (!sdlOccupied[i]) {
                    if (!gestures.pointer(timeNs, phase, scopedId(i), nx * width, ny * height)) return false;
                    sdlTouchDevices[i] = touchDeviceId;
                    sdlFingerIds[i] = fingerId;
                    sdlOccupied[i] = true;
                    return true;
                }
            }
            return false;
        }
        if (existing < 0 || (phase != GamePointerGestures.MOVE
                && phase != GamePointerGestures.UP)) return false;
        if (phase == GamePointerGestures.UP) {
            // Release the mapping before the engine's release callback, so a
            // reentrant new DOWN can reuse its slot without an identity leak.
            sdlOccupied[existing] = false;
            if (gestures.pointer(timeNs, phase, scopedId(existing), nx * width, ny * height)) return true;
            sdlOccupied[existing] = true; // stale/invalid UP did not happen
            return false;
        }
        return gestures.pointer(timeNs, phase, scopedId(existing), nx * width, ny * height);
    }
    private int findSdlContact(long touchDeviceId, long fingerId) {
        for (int i = 0; i < sdlOccupied.length; i++) {
            if (sdlOccupied[i] && sdlTouchDevices[i] == touchDeviceId
                    && sdlFingerIds[i] == fingerId) return i;
        }
        return -1;
    }
    private static long scopedId(int slot) { return Long.MIN_VALUE + slot; }
    /** Android/iOS platform adapters can supply a coherent multi-finger frame. */
    public boolean motionFrame(long timeNs, long[] pointerIds, float[] x, float[] y, int count) {
        return gestures.moveFrame(timeNs, pointerIds, x, y, count);
    }
    public boolean cancel(long timeNs) {
        if (!gestures.pointer(timeNs, GamePointerGestures.CANCEL, 0, 0, 0)) return false;
        for (int i = 0; i < sdlOccupied.length; i++) sdlOccupied[i] = false;
        return true;
    }
}
