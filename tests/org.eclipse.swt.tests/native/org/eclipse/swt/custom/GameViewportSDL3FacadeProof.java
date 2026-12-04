/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.custom;

/** Compile/run through the exported public facade, without internal imports. */
public final class GameViewportSDL3FacadeProof {
    private GameViewportSDL3FacadeProof() { }
    private static final class Listener implements GameViewportInput.Listener {
        int transforms, releases, cancels;
        @Override public void pan(float dx,float dy,float x,float y) { }
        @Override public void transform(float dx,float dy,float scale,float radians,float x,float y) { transforms++; }
        @Override public void released(float vx,float vy) { releases++; }
        @Override public void cancelled() { cancels++; }
    }
    public static void main(String[] ignored) {
        Listener listener = new Listener();
        GameViewportInput input = new GameViewportInput(listener,1000,500);
        if (!input.sdlFinger(0,1,111,3,-0.1f,0.3f)
                || !input.sdlFinger(0,1,222,3,1.1f,0.3f)
                || !input.sdlFinger(10,2,111,3,0.1f,0.3f)
                || !input.sdlFinger(20,2,222,3,0.9f,0.3f)
                || listener.transforms != 2 || input.activePointers()!=2
                || !input.cancel(30) || listener.cancels!=1
                || input.activePointers()!=0) throw new AssertionError("SDL3 public facade contract");
        System.out.println("GameViewportSDL3FacadeProof PASS: SWT exported SDL3 tuple ingress");
    }
}
