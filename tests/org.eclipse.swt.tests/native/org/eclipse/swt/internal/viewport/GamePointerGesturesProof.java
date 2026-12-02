/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.internal.viewport;

import java.util.Random;

/** Standalone Java 21 input-contract proof; no SWT window or game runtime. */
public final class GamePointerGesturesProof {
    private GamePointerGesturesProof() { }
    private static final class Recorder implements GamePointerGestures.Sink {
        int pans, transforms, releases, cancels;
        float dx, dy, scale, rotation, vx, vy;
        @Override public void pan(float dx, float dy, float x, float y) {
            pans++; this.dx = dx; this.dy = dy;
        }
        @Override public void transform(float dx, float dy, float scale, float rotation, float x, float y) {
            transforms++; this.dx = dx; this.dy = dy; this.scale = scale; this.rotation = rotation;
        }
        @Override public void release(float vx, float vy) { releases++; this.vx=vx; this.vy=vy; }
        @Override public void cancelled() { cancels++; }
    }
    private static void ok(boolean yes) { if (!yes) throw new AssertionError(); }
    private static void near(float actual, float expected) {
        if (Math.abs(actual - expected) > 0.002f) throw new AssertionError(actual + " != " + expected);
    }
    public static void main(String[] args) {
        Recorder out = new Recorder();
        GamePointerGestures g = new GamePointerGestures(out);
        GameFrameworkPointerBridge bridge = new GameFrameworkPointerBridge(g, 800, 600);
        ok(bridge.libGdxTouchDown(0, 10, 20, 0));
        ok(bridge.libGdxTouchDragged(20_000_000L, 30, 40, 0));
        ok(out.pans == 1); near(out.dx, 20); near(out.dy, 20);
        ok(!bridge.libGdxTouchDown(20_000_000L, 31, 40, 0));
        ok(!bridge.libGdxTouchDragged(19_000_000L, 40, 40, 0));
        ok(!bridge.motionFrame(30_000_000L, new long[]{1,1}, new float[]{20,30}, new float[]{1,2}, 2));
        ok(g.activePointers() == 1);
        ok(bridge.libGdxTouchUp(30_000_000L, 30, 40, 0));
        near(out.vx, 1000); near(out.vy, 1000);
        ok(g.activePointers() == 0 && out.releases == 1);
        ok(bridge.sdlFinger(40_000_000L, GamePointerGestures.DOWN, 101, 0.25f, 0.5f));
        ok(bridge.sdlFinger(40_000_000L, GamePointerGestures.DOWN, 102, 0.75f, 0.5f));
        ok(bridge.motionFrame(50_000_000L, new long[]{101,102},
                new float[]{300,700}, new float[]{300,300}, 2));
        near(out.dx, 100); near(out.dy, 0); near(out.scale, 1);
        ok(bridge.motionFrame(60_000_000L, new long[]{101,102},
                new float[]{300,700}, new float[]{200,400}, 2));
        near(out.scale, (float) Math.hypot(400,200) / 400f);
        ok(out.transforms == 2);
        ok(!bridge.motionFrame(70_000_000L, new long[]{101,102},
                new float[]{Float.NaN,5}, new float[]{0,1}, 2));
        ok(out.transforms == 2);
        ok(bridge.cancel(70_000_000L)); ok(out.cancels == 1 && g.activePointers() == 0);
        Random random = new Random(0x31415926L);
        for (int i=0; i<10_000; i++) {
            long t = 100_000_000L + i*10_000_000L;
            int id = i % 16;
            ok(bridge.libGdxTouchDown(t, random.nextInt(800), random.nextInt(600), id));
            ok(!bridge.libGdxTouchDragged(t-1, 0, 0, id));
            ok(bridge.libGdxTouchDragged(t+5_000_000L, random.nextInt(800),
                    random.nextInt(600), id));
            ok(bridge.libGdxTouchUp(t+9_000_000L, 0, 0, id));
        }
        ok(g.activePointers() == 0);
        System.out.println("GamePointerGesturesProof PASS 10000 hostile cycles; pan="
                + out.pans + " transform=" + out.transforms);
    }
}
