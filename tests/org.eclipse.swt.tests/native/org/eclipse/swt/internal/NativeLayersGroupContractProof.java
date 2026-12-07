/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
package org.eclipse.swt.internal;

import org.eclipse.swt.widgets.Control;

/** Java 21 original-backend compatibility proof: no Maya DLL or UI needed. */
public final class NativeLayersGroupContractProof {
    private NativeLayersGroupContractProof() { }

    private static final class LegacyBackend implements NativeLayers {
        @Override public long create(Control control) { return 0; }
        @Override public long addLayer(long composition, int width, int height) { return 0; }
        @Override public int upload(long layer, int[] pixels) { return 0; }
        @Override public int apply(long composition, long[] layers, float[] props, int count) { return 0; }
        @Override public void removeLayer(long composition, long layer) { }
        @Override public int waitForCommit(long composition) { return 0; }
        @Override public void dispose(long composition) { }
    }

    public static void main(String[] args) {
        NativeLayers original = new LegacyBackend(); // only original abstract APIs
        if (original.capabilities(0) != 0
                || original.applyGroupTree(0, new long[0], new int[0], new int[0],
                        new float[0], 0) != -1
                || NativeLayers.GROUP_TREE != 8L
                || NativeLayers.GROUP_FLOATS != 7
                || NativeLayers.GROUP_NODE_GROUP != 1
                || NativeLayers.GROUP_NODE_IMAGE != 2
                || NativeLayers.GROUP_VISIBLE != 256
                || NativeLayers.GROUP_CLIPPED != 512) {
            throw new AssertionError("additive native group default contract changed");
        }
        System.out.println("NativeLayersGroupContractProof PASS: legacy backend remains source/binary-compatible");
    }
}
