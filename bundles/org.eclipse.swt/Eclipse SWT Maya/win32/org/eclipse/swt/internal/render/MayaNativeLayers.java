/*******************************************************************************
 * Copyright (c) 2026 Synexia, Hitesh Soliwal (hsoliwal@gmail.com) and others.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Apache License 2.0 or the Eclipse Public License 2.0.
 *
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
package org.eclipse.swt.internal.render;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.swt.internal.NativeLayers;
import org.eclipse.swt.internal.maya.MayaComposition;
import org.eclipse.swt.internal.maya.MayaFramePacket;
import org.eclipse.swt.widgets.Control;

/**
 * maya's native layers: {@link NativeLayers} over {@link MayaComposition} (DirectComposition on Windows). SWT finds
 * this class by name ({@link NativeLayers#BACKEND}); without the maya fragment it is absent and layers stay painted.
 */
public final class MayaNativeLayers implements NativeLayers {

	// Off by default: v1 decodes into a native Frame and applies it directly
	// through the legacy compositor transaction owner, without staging JNI
	// arrays. Direct-buffer encoding/decoding still copies bytes; no speedup
	// or true end-to-end zero-copy transport is claimed.
	private static final boolean PACKED_FRAME = Boolean.getBoolean("swt.maya.packedFrame");
	private static volatile int packetSupport; // 0 unknown, 1 supported, -1 missing
	private static final ThreadLocal<MayaFramePacket.Encoder> ENCODER =
			ThreadLocal.withInitial(MayaFramePacket.Encoder::new);
	// A NativeLayers backend is a VM-wide singleton, shared by SWT Display threads.
	// Preserve one unique packet sequence across those threads without sharing
	// an Encoder or changing the optional packed frame's wire format.
	private final AtomicLong epoch = new AtomicLong();

    // Explicit VM-wide opt-in. Zero keeps the previous unlimited behavior.
    // Malformed or negative values must not silently become an unlimited cap.
    private static final long MAX_NATIVE_SURFACE_BYTES = readSurfaceBudgetProperty();

    private static long readSurfaceBudgetProperty() {
        String value = System.getProperty("swt.maya.surfaceBudgetBytes");
        if (value == null) return 0;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }


	@Override
	public long create(Control control) {
        // Fail closed if an explicit budget is malformed. An old Maya DLL
        // cannot satisfy a nonzero cap: retain SWT's painted fallback.
        if (MAX_NATIVE_SURFACE_BYTES < 0) return 0;
        long composition = MayaComposition._nCreate(control.handle);
        if (composition == 0 || MAX_NATIVE_SURFACE_BYTES == 0) return composition;
        if (MayaComposition.setSurfaceBudget(composition, MAX_NATIVE_SURFACE_BYTES) == 0)
            return composition;
        MayaComposition._nDispose(composition);
        return 0;
	}

	@Override
	public long addLayer(long composition, int width, int height) {
		return MayaComposition._nAddLayer(composition, width, height);
	}

	@Override
	public long capabilities(long composition) {
		return MayaComposition.capabilities(composition);
	}

	@Override
	public int upload(long layer, int[] premultipliedArgb) {
		return MayaComposition._nUpload(layer, premultipliedArgb);
	}

	@Override
	public int uploadDirty(long layer, int[] packedArgb, int[] regions, int count) {
		return MayaComposition.uploadDirty(layer, packedArgb, regions, count);
	}

	@Override
	public int apply(long composition, long[] layers, float[] props, int count) {
		if (PACKED_FRAME && packetSupport >= 0 && count >= 64 && count <= MayaFramePacket.MAX_LAYERS) {
			try {
				if (packetSupport == 0) {
					packetSupport = MayaComposition._nFramePacketVersion() == MayaFramePacket.VERSION ? 1 : -1;
				}
				if (packetSupport == 1) {
					ByteBuffer packet = ENCODER.get().encode(layers, props, count, epoch.incrementAndGet());
					return MayaComposition._nApplyPacked(composition, packet, packet.remaining());
				}
			} catch (UnsatisfiedLinkError olderMayaBinary) {
				// Previously packaged seven-symbol Maya DLL/SO: preserve its old ABI.
				packetSupport = -1;
			}
		}
		return MayaComposition._nApply(composition, layers, props, count);
	}

	@Override
	public int applyScene(long composition, long[] layers, float[] packed, int[] flags, int count) {
		return MayaComposition.applyScene(composition, layers, packed, flags, count);
	}

    @Override
    public int applyGroupTree(long composition, long[] ids, int[] parents,
            int[] flags, float[] properties, int count) {
        return MayaComposition.applyGroupTree(composition, ids, parents, flags, properties, count);
    }

	@Override
	public void removeLayer(long composition, long layer) {
		MayaComposition._nRemoveLayer(composition, layer);
	}

	@Override
	public int waitForCommit(long composition) {
		return MayaComposition._nWaitForCommit(composition);
	}

	@Override
	public void dispose(long composition) {
		MayaComposition._nDispose(composition);
	}
}
