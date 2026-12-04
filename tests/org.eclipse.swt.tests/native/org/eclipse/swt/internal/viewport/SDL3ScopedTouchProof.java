/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.internal.viewport;

/** SDL3 tuple identity, letterboxing and legacy-input contract proof. */
public final class SDL3ScopedTouchProof {
    private SDL3ScopedTouchProof() { }
    private static final class Listener implements GamePointerGestures.Sink {
        int pans, transforms, releases, cancels;
        @Override public void pan(float dx,float dy,float x,float y) { pans++; }
        @Override public void transform(float dx,float dy,float scale,float rad,float x,float y) { transforms++; }
        @Override public void release(float vx,float vy) { releases++; }
        @Override public void cancelled() { cancels++; }
    }
    private static void ok(boolean pass) { if (!pass) throw new AssertionError(); }
    public static void main(String[] ignored) {
        Listener sink = new Listener();
        GamePointerGestures core = new GamePointerGestures(sink);
        GameFrameworkPointerBridge bridge = new GameFrameworkPointerBridge(core, 800, 600);
        final int down=GamePointerGestures.DOWN, move=GamePointerGestures.MOVE,
                up=GamePointerGestures.UP, cancel=GamePointerGestures.CANCEL;
        // SDL3 permits normalized values outside the nominal [0,1] window.
        ok(bridge.sdlFinger(0,down,17,42,-0.125f,1.125f));
        ok(bridge.sdlFinger(0,down,18,42,1.125f,-0.125f));
        ok(core.activePointers()==2);
        ok(!bridge.sdlFinger(0,down,17,42,0.5f,0.5f));
        ok(!bridge.sdlFinger(1,move,19,42,0.5f,0.5f));
        ok(bridge.sdlFinger(10,move,17,42,0.2f,0.3f));
        ok(bridge.sdlFinger(20,move,18,42,0.8f,0.3f));
        ok(!bridge.sdlFinger(19,up,17,42,0,0)); // stale UP cannot lose mapping
        ok(bridge.sdlFinger(30,up,17,42,0,0));
        ok(!bridge.sdlFinger(31,move,17,42,0,0));
        ok(bridge.sdlFinger(40,up,18,42,0,0));
        ok(core.activePointers()==0);
        // Compatible old SDL bridge still works with raw finger IDs in moveFrame.
        ok(bridge.sdlFinger(50,down,123,-0.25f,0.5f));
        ok(bridge.motionFrame(60,new long[]{123},new float[]{100},new float[]{300},1));
        ok(bridge.sdlFinger(70,up,123,0.25f,0.5f));
        // Different source namespaces, same small IDs.
        ok(bridge.libGdxTouchDown(80,10,10,0));
        ok(bridge.sdlFinger(80,down,22,1,0.4f,0.4f));
        ok(core.activePointers()==2);
        ok(bridge.sdlFinger(90,up,22,1,0.5f,0.5f));
        ok(bridge.libGdxTouchUp(100,10,10,0));
        // Cancellation erases composite identities, allowing re-admission.
        ok(bridge.sdlFinger(110,down,22,1,0.2f,0.2f));
        ok(bridge.sdlFinger(120,cancel,22,1,0.2f,0.2f));
        ok(core.activePointers()==0 && sink.cancels==1);
        ok(bridge.sdlFinger(130,down,22,1,0.2f,0.2f));
        ok(bridge.sdlFinger(140,up,22,1,0.3f,0.3f));
        ok(!bridge.sdlFinger(150,down,55,999,Float.NaN,0));
        ok(core.activePointers()==0);
        System.out.println("SDL3ScopedTouchProof PASS: tuple identity, unbounded normalized touch, cancellation");
    }
}
