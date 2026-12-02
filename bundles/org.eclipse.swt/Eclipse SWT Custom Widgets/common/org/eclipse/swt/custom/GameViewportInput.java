/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.custom;

import java.util.Objects;
import org.eclipse.swt.internal.viewport.GameFrameworkPointerBridge;
import org.eclipse.swt.internal.viewport.GamePointerGestures;

/**
 * Opt-in game-style pointer ingress shared by SWT custom and Nebula widgets.
 * Does not replace SWT touch/keyboard/focus/accessibility or install listeners.
 * Invoke only on the owning Display thread; coordinates are physical pixels.
 */
public final class GameViewportInput {
    public interface Listener {
        void pan(float dx, float dy, float x, float y);
        void transform(float dx, float dy, float scale, float radians, float x, float y);
        void released(float velocityX, float velocityY);
        default void cancelled() { }
    }
    private final GamePointerGestures core;
    private final GameFrameworkPointerBridge bridge;

    public GameViewportInput(Listener listener, int width, int height) {
        Objects.requireNonNull(listener, "listener");
        core = new GamePointerGestures(new GamePointerGestures.Sink() {
            @Override public void pan(float dx,float dy,float x,float y) {
                listener.pan(dx,dy,x,y);
            }
            @Override public void transform(float dx,float dy,float scale,float angle,float x,float y) {
                listener.transform(dx,dy,scale,angle,x,y);
            }
            @Override public void release(float vx,float vy) { listener.released(vx,vy); }
            @Override public void cancelled() { listener.cancelled(); }
        });
        bridge = new GameFrameworkPointerBridge(core,width,height);
    }
    public int activePointers() { return core.activePointers(); }
    public void resize(int pixelWidth,int pixelHeight) { bridge.resize(pixelWidth,pixelHeight); }
    public boolean touchDown(long nanoTime,int x,int y,int pointer) {
        return bridge.libGdxTouchDown(nanoTime,x,y,pointer);
    }
    public boolean touchDragged(long nanoTime,int x,int y,int pointer) {
        return bridge.libGdxTouchDragged(nanoTime,x,y,pointer);
    }
    public boolean touchUp(long nanoTime,int x,int y,int pointer) {
        return bridge.libGdxTouchUp(nanoTime,x,y,pointer);
    }
    public boolean sdlFinger(long nanoTime,int action,long id,float normalizedX,float normalizedY) {
        return bridge.sdlFinger(nanoTime,action,id,normalizedX,normalizedY);
    }
    /** SDL3 contact identity includes a touch device ID plus a finger ID. */
    public boolean sdlFinger(long nanoTime, int action, long touchDeviceId,
            long fingerId, float normalizedX, float normalizedY) {
        return bridge.sdlFinger(nanoTime, action, touchDeviceId, fingerId, normalizedX, normalizedY);
    }
    public boolean moveFrame(long nanoTime,long[] ids,float[] pixelX,float[] pixelY,int count) {
        return bridge.motionFrame(nanoTime,ids,pixelX,pixelY,count);
    }
    public boolean cancel(long nanoTime) { return bridge.cancel(nanoTime); }
}
