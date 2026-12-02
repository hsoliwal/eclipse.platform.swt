/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.internal.viewport;

import java.util.Objects;

/**
 * Allocation-free (after construction) game-style pointer gesture normalizer.
 * Coordinates are physical client pixels; OS adapters own DPI conversion,
 * SWT UI-thread affinity and pointer capture. Not thread-safe.
 * Neither a game engine nor a new SWT event loop is loaded.
 */
public final class GamePointerGestures {
    public static final int MAX_POINTERS = 16;
    public static final int DOWN = 1, MOVE = 2, UP = 3, CANCEL = 4;
    private static final float MAX_VELOCITY = 10000f;
    private static final long RELEASE_WINDOW_NS = 100_000_000L;

    public interface Sink {
        void pan(float dx, float dy, float centerX, float centerY);
        void transform(float dx, float dy, float scale, float rotationRadians,
                float centerX, float centerY);
        void release(float velocityX, float velocityY);
        default void cancelled() { }
    }

    private final Sink sink;
    private final long[] ids = new long[MAX_POINTERS];
    private final float[] xs = new float[MAX_POINTERS], ys = new float[MAX_POINTERS];
    private final float[] stagedX = new float[MAX_POINTERS], stagedY = new float[MAX_POINTERS];
    private final long[] oneId = new long[1];
    private final float[] oneX = new float[1], oneY = new float[1];
    private int active;
    private long lastTime = Long.MIN_VALUE, lastMotionTime = Long.MIN_VALUE;
    private float velocityX, velocityY;

    public GamePointerGestures(Sink sink) { this.sink = Objects.requireNonNull(sink, "sink"); }
    public int activePointers() { return active; }

    private int locate(long id) {
        for (int i = 0; i < active; i++) if (ids[i] == id) return i;
        return -1;
    }
    private static boolean finite(float x, float y) {
        return Float.isFinite(x) && Float.isFinite(y)
                && Math.abs(x) <= 1048576f && Math.abs(y) <= 1048576f;
    }
    private boolean validTime(long time) { return time >= 0 && time >= lastTime; }

    public boolean pointer(long time, int action, long id, float x, float y) {
        if (!validTime(time) || (action != CANCEL && !finite(x, y))) return false;
        if (action == CANCEL) {
            active = 0;
            velocityX = velocityY = 0;
            lastMotionTime = Long.MIN_VALUE;
            lastTime = time;
            sink.cancelled();
            return true;
        }
        int index = locate(id);
        if (action == DOWN) {
            if (index >= 0 || active == MAX_POINTERS) return false;
            ids[active] = id;
            xs[active] = x;
            ys[active] = y;
            active++;
            velocityX = velocityY = 0;
            lastMotionTime = Long.MIN_VALUE; // membership changes rebase gesture
            lastTime = time;
            return true;
        }
        if (index < 0) return false;
        if (action == MOVE) {
            oneId[0] = id; oneX[0] = x; oneY[0] = y;
            return moveFrame(time, oneId, oneX, oneY, 1);
        }
        if (action != UP) return false;
        boolean last = active == 1;
        float vx = last && lastMotionTime != Long.MIN_VALUE
                && time - lastMotionTime <= RELEASE_WINDOW_NS ? velocityX : 0;
        float vy = last && lastMotionTime != Long.MIN_VALUE
                && time - lastMotionTime <= RELEASE_WINDOW_NS ? velocityY : 0;
        for (int i = index; i + 1 < active; i++) {
            ids[i] = ids[i + 1]; xs[i] = xs[i + 1]; ys[i] = ys[i + 1];
        }
        active--;
        velocityX = velocityY = 0;
        lastMotionTime = Long.MIN_VALUE;
        lastTime = time;
        if (last) sink.release(vx, vy);
        return true;
    }

    /**
     * Atomic coalesced multi-pointer move for native batched motion events.
     * Unknown/duplicate pointers, malformed arrays, stale times or nonfinite
     * pixels leave all active contacts unchanged and dispatch no callbacks.
     */
    public boolean moveFrame(long time, long[] movedIds, float[] movedXs,
            float[] movedYs, int count) {
        if (!validTime(time) || count < 1 || count > active || movedIds == null
                || movedXs == null || movedYs == null || movedIds.length < count
                || movedXs.length < count || movedYs.length < count) return false;
        System.arraycopy(xs, 0, stagedX, 0, active);
        System.arraycopy(ys, 0, stagedY, 0, active);
        int seen = 0;
        for (int i = 0; i < count; i++) {
            int at = locate(movedIds[i]);
            if (at < 0 || (seen & (1 << at)) != 0 || !finite(movedXs[i], movedYs[i])) return false;
            seen |= 1 << at;
            stagedX[at] = movedXs[i];
            stagedY[at] = movedYs[i];
        }
        float oldX = 0, oldY = 0, newX = 0, newY = 0;
        for (int i = 0; i < active; i++) {
            oldX += xs[i]; oldY += ys[i];
            newX += stagedX[i]; newY += stagedY[i];
        }
        oldX /= active; oldY /= active;
        newX /= active; newY /= active;
        float dx = newX - oldX, dy = newY - oldY;
        float scale = 1, rotation = 0;
        if (active == 2) {
            double ox = (double) xs[1] - xs[0], oy = (double) ys[1] - ys[0];
            double nx = (double) stagedX[1] - stagedX[0], ny = (double) stagedY[1] - stagedY[0];
            double oldLen = Math.hypot(ox, oy), newLen = Math.hypot(nx, ny);
            if (oldLen > 0.0001 && newLen > 0.0001) {
                scale = (float) (newLen / oldLen);
                rotation = (float) Math.atan2(ox * ny - oy * nx, ox * nx + oy * ny);
            }
        }
        System.arraycopy(stagedX, 0, xs, 0, active);
        System.arraycopy(stagedY, 0, ys, 0, active);
        if (active == 1 && lastTime != Long.MIN_VALUE && time > lastTime) {
            double seconds = (time - lastTime) / 1_000_000_000.0;
            velocityX = (float) Math.max(-MAX_VELOCITY, Math.min(MAX_VELOCITY, dx / seconds));
            velocityY = (float) Math.max(-MAX_VELOCITY, Math.min(MAX_VELOCITY, dy / seconds));
            lastMotionTime = time;
        }
        lastTime = time;
        if (active == 1) {
            if (dx != 0 || dy != 0) sink.pan(dx, dy, newX, newY);
        } else if (active >= 2 && (dx != 0 || dy != 0 || scale != 1 || rotation != 0)) {
            sink.transform(dx, dy, scale, rotation, newX, newY);
        }
        return true;
    }
}
