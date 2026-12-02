/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.custom;

/** Public SWT-custom facade proof: no internal types leak to the caller. */
public final class GameViewportInputProof {
    private GameViewportInputProof() { }
    private static final class Listener implements GameViewportInput.Listener {
        int pan, transform, release, cancelled;
        float dx;
        @Override public void pan(float dx,float dy,float x,float y) { pan++;this.dx=dx; }
        @Override public void transform(float dx,float dy,float scale,float radians,float x,float y) { transform++; }
        @Override public void released(float vx,float vy) { release++; }
        @Override public void cancelled() { cancelled++; }
    }
    public static void main(String[] args) {
        Listener observer=new Listener();
        GameViewportInput input=new GameViewportInput(observer,1000,500);
        if (!input.touchDown(0,50,30,0) || !input.touchDragged(10_000_000,100,30,0)
                || observer.pan!=1 || observer.dx!=50 || !input.touchUp(20_000_000,100,30,0)
                || observer.release!=1 || input.activePointers()!=0) throw new AssertionError("single pointer");
        if (!input.sdlFinger(30_000_000,1,100,0.2f,0.2f)
                || !input.sdlFinger(30_000_000,1,101,0.8f,0.2f)
                || !input.moveFrame(40_000_000,new long[]{100,101},new float[]{300,900},new float[]{100,100},2)
                || observer.transform!=1 || !input.cancel(50_000_000) || observer.cancelled!=1)
            throw new AssertionError("two pointer and cancel");
        System.out.println("GameViewportInputProof PASS: SWT/Nebula-compatible exported facade");
    }
}
