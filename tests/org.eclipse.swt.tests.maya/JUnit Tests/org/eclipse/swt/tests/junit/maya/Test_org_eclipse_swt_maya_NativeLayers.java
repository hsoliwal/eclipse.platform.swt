/*******************************************************************************
 * Copyright (c) 2026 Synexia, Hitesh Soliwal (hsoliwal@gmail.com) and others.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Apache License 2.0 or the Eclipse Public License 2.0.
 *
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
package org.eclipse.swt.tests.junit.maya;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.LayeredViewport;
import org.eclipse.swt.custom.LayeredViewport.Layer;
import org.eclipse.swt.custom.LayeredZOrder;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.internal.maya.MayaComposition;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * LayeredViewport image layers composited by the window system through maya (DirectComposition): opacity,
 * visibility and Z order change without the viewport repainting. Optional affine/clip native support preserves
 * native image layers while zooming; older libraries retain the painted fallback. Pixels are read from the screen.
 */
public class Test_org_eclipse_swt_maya_NativeLayers {

	private static final RGB WHITE = new RGB(255, 255, 255), RED = new RGB(255, 0, 0), BLUE = new RGB(0, 0, 255);

	private Display display;
	private Shell shell;
	private LayeredViewport viewport;
	private Image red, blue;
	private int paints;

	@BeforeEach
	public void setUp() {
		display = Display.getDefault();
		shell = new Shell(display, SWT.NO_TRIM | SWT.ON_TOP);
		shell.setLayout(new FillLayout());
		viewport = new LayeredViewport(shell, SWT.NONE);
		viewport.setBackground(display.getSystemColor(SWT.COLOR_WHITE));
		shell.setBounds(60, 60, 320, 260);
		red = solid(SWT.COLOR_RED);
		blue = solid(SWT.COLOR_BLUE);
		viewport.addListener(SWT.Paint, e -> paints++);
	}

	@AfterEach
	public void tearDown() {
		shell.dispose();
		red.dispose();
		blue.dispose();
	}

	private Image solid(int color) {
		Image image = new Image(display, 40, 40);
		GC gc = new GC(image);
		gc.setBackground(display.getSystemColor(color));
		gc.fillRectangle(0, 0, 40, 40);
		gc.dispose();
		return image;
	}

	private void pump(long millis) {
		long end = System.currentTimeMillis() + millis;
		while (System.currentTimeMillis() < end) {
			while (display.readAndDispatch()) {
				// drain
			}
			try {
				Thread.sleep(10);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	private RGB screen(int x, int y) {
		Point at = viewport.toDisplay(x, y);
		Image pixel = new Image(display, 1, 1);
		try {
			GC gc = new GC(display);
			try {
				gc.copyArea(pixel, at.x, at.y);
			} finally {
				gc.dispose();
			}
			ImageData data = pixel.getImageData();
			return data.palette.getRGB(data.getPixel(0, 0));
		} finally {
			pixel.dispose(); // also release this native Image after a failing screen copy
		}
	}

	/**
	 * An incorrect initial native pixel still fails this test. Follow-up bounded
	 * sampling only distinguishes slow DWM presentation from persistent grey.
	 * Neither a successful JNI call nor zero JNI warnings proves a visible pixel.
	 */
	private void assertNativePixelPresented(RGB expected, int x, int y) {
		RGB first = screen(x, y);
		if (expected.equals(first)) return;
		RGB last = first;
		int samples = 1;
		long started = System.nanoTime();
		long deadline = started + 1_000_000_000L;
		boolean recovered = false;
		while (System.nanoTime() < deadline && !display.isDisposed() && !shell.isDisposed()) {
			for (int i = 0; i < 64 && display.readAndDispatch(); i++) {
				// Limit the event batch even if a native widget keeps posting messages.
			}
			try {
				Thread.sleep(10);
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				throw new AssertionError("interrupted while diagnosing native pixel readback", interrupted);
			}
			last = screen(x, y);
			samples++;
			if (expected.equals(last)) {
				recovered = true;
				break;
			}
		}
		long elapsedMillis = (System.nanoTime() - started) / 1_000_000L;
		assertEquals(expected, first, "MAYA_PIXEL_" + (recovered ? "LATE" : "PERSISTENT")
				+ ": first screen pixel differs at (" + x + "," + y + ")"
				+ "; first=" + first + "; last=" + last + "; samples=" + samples
				+ "; follow-upMillis=" + elapsedMillis
				+ "; origin=(" + viewport.getOriginX() + "," + viewport.getOriginY() + ")"
				+ "; zero JNI warnings do not prove OS-composited pixels");
	}

    /** Preserve the strict initial-pixel assertion while supplying call-site context. */
    private void assertNativePixelPresented(RGB expected, int x, int y, String context) {
        try {
            assertNativePixelPresented(expected, x, y);
        } catch (AssertionError pixelMismatch) {
            throw new AssertionError(context + ": " + pixelMismatch.getMessage(), pixelMismatch);
        }
    }

	private static void assertNear(RGB expected, RGB actual) {
		assertTrue(Math.abs(expected.red - actual.red) <= 2 && Math.abs(expected.green - actual.green) <= 2
				&& Math.abs(expected.blue - actual.blue) <= 2, "expected " + expected + ", was " + actual);
	}

	private boolean sceneSupported() {
		// Probe a separate Shell target; the viewport continues to own its target.
		long probe = MayaComposition._nCreate(shell.handle);
		assertNotEquals(0, probe, "capability probe needs a live native composition");
		try {
			long required = MayaComposition.CAP_AFFINE_2D | MayaComposition.CAP_LOCAL_RECT_CLIP;
			boolean available = (MayaComposition.capabilities(probe) & required) == required;
			if (Boolean.getBoolean("swt.maya.scene.required")) {
				assertTrue(available, "required native affine/clip scene ABI is missing");
			}
			return available;
		} finally {
			MayaComposition._nDispose(probe);
		}
	}

    @Test
    public void topmostImageGroupPromotesToMayaAndDemotesWhenCoveredByPaintedLayer() {
        LayeredViewport.LayerGroup group = viewport.addLayerGroup("native ribbon", 20, 20, 80, 80);
        group.addImageChild("red", red, 0, 0);
        group.addImageChild("blue", blue, 20, 20);
        shell.open();
        pump(250);
        boolean nativeNow = group.setNative(true);
        if (Boolean.getBoolean("swt.maya.group.required"))
            assertTrue(nativeNow, "Maya native group capability required by the Windows rig");
        assumeTrue(nativeNow, "old DLL, non-100% OS zoom or unsupported native group backend");
        pump(300);
        assertNativePixelPresented(RED, 25, 25);
        assertNativePixelPresented(BLUE, 50, 50);

        group.getLayer().setOpacity(128);
        pump(300);
        assertNear(new RGB(255, 127, 127), screen(25, 25));
        assertNear(new RGB(127, 127, 255), screen(50, 50));
        group.getLayer().setOpacity(255);
        group.getLayer().setWorldBounds(30, 20, 80, 80);
        pump(300);
        assertNativePixelPresented(WHITE, 25, 25);
        assertNativePixelPresented(RED, 35, 25);
        assertNativePixelPresented(BLUE, 55, 45);

        // A painted layer later in Z cannot legally lie behind a native
        // Maya group. Admission is revoked, native images are retired, and
        // the original logical group is painted at the same pixel geometry.
        viewport.addPaintLayer("overlay", 0, 0, 120, 120, (gc, ctx) -> { });
        assertFalse(group.isNative(), "adding a higher painted Z layer revokes native promotion");
        pump(300);
        assertNativePixelPresented(RED, 35, 25);
        assertNativePixelPresented(BLUE, 55, 45);
        group.setNative(false);
        assertFalse(group.isNative());
        assertFalse(red.isDisposed() || blue.isDisposed(), "borrowed SWT images retain application ownership");
    }

	@Test
	public void nativeImageLayersChangeWithoutRepaintingTheViewport() {
		Layer below = viewport.addImageLayer("red", red, 20, 20);
		Layer above = viewport.addImageLayer("blue", blue, 40, 40);
		shell.open();
		pump(250);
		assertTrue(below.setNative(true), "maya composites the layer");
		assertTrue(above.setNative(true));
		pump(300);
		assertNativePixelPresented(RED, 25, 25);
		assertNativePixelPresented(BLUE, 50, 50, "blue above red");
		assertNativePixelPresented(WHITE, 150, 150);
		paints = 0;
		above.setOpacity(128);
		pump(300);
		assertNear(new RGB(128, 0, 127), screen(50, 50)); // half blue over red, blended by the window system
		below.moveTo(1);
		pump(300);
		assertNativePixelPresented(RED, 50, 50, "red now above blue");
		above.setVisible(false);
		pump(300);
		assertNativePixelPresented(WHITE, 70, 70, "hidden");
		assertEquals(0, paints, "opacity, order and visibility of native layers repaint nothing");
	}

	@Test
	public void newlyAddedImageCanBecomeNativeBeforeTheNextPaint() {
		shell.open();
		pump(250);
		// The first paint published an empty stack. The append marks the order dirty.
		Layer added = viewport.addImageLayer("new layer", red, 20, 20);
		assertTrue(added.setNative(true), "native activation must publish the freshly appended layer");
		pump(300);
		assertEquals(RED, screen(25, 25));
	}

	@Test
	public void aPanAndZoomPreserveNativeOrPaintedLayerPixels() {
		Layer layer = viewport.addImageLayer("red", red, 20, 20);
		shell.open();
		pump(250);
		boolean affineScene = sceneSupported();
		assertTrue(layer.setNative(true));
		viewport.setOrigin(-30, 0);
		pump(300);
		assertNativePixelPresented(RED, 55, 25, "a pan moves the native layer");
		assertNativePixelPresented(WHITE, 25, 25);
		viewport.setZoom(2);
		pump(300);
		assertEquals(affineScene, layer.isNative(), "zoom uses advertised affine support or the old painted fallback");
		assertNativePixelPresented(RED, 150, 50, "presented at twice the size");
		viewport.setZoom(1);
		pump(300);
		assertTrue(layer.isNative(), "native again at zoom 1");
		assertNativePixelPresented(RED, 55, 25);
		layer.setNative(false);
		pump(300);
		assertFalse(layer.isNative());
		assertNativePixelPresented(RED, 55, 25, "painted again, in the same place");
	}

	@Test
	public void nativeViewportScaleAndWorldClipMatchThePaintedFallback() {
		Layer layer = viewport.addImageLayer("scaled clipped image", red, 20, 20);
		shell.open();
		pump(250);
		assumeTrue(sceneSupported(), "optional native affine/clip scene ABI is not packaged");
		assertTrue(layer.setNative(true));
		viewport.setZoom(2);
		layer.setWorldClip(new LayeredViewport.WorldBounds(25, 25, 10, 10));
		pump(300);
		assertTrue(layer.isNative(), "the existing image layer consumes native affine and clip capabilities");
		assertEquals(RED, screen(55, 55));
		assertEquals(WHITE, screen(45, 55));
		assertEquals(WHITE, screen(75, 55));
		layer.setNative(false);
		pump(300);
		assertFalse(layer.isNative());
		assertEquals(RED, screen(55, 55), "painted fallback has the same clipped interior");
		assertEquals(WHITE, screen(45, 55));
		assertEquals(WHITE, screen(75, 55));
		assertFalse(red.isDisposed(), "native presentation never takes ownership of the caller Image");
		assertTrue(layer.setNative(true));
		viewport.setZoom(1);
		pump(300);
		assertEquals(RED, screen(30, 30));
		assertEquals(WHITE, screen(50, 30));
		layer.setWorldClip(null); // ordinary legacy apply must clear the previous native local clip
		pump(300);
		assertTrue(layer.isNative());
		assertEquals(RED, screen(50, 30));
	}

	@Test
	public void nativeScaledPixelBoundaryAndPanMatchOpaquePaintedImage() {
		GC ink = new GC(red);
		try {
			ink.setBackground(display.getSystemColor(SWT.COLOR_BLUE));
			ink.fillRectangle(20, 0, 20, 40);
		} finally {
			ink.dispose();
		}
		Layer layer = viewport.addImageLayer("contrasting source pixels", red, 20, 20);
		shell.open();
		pump(250);
		assumeTrue(sceneSupported(), "optional native affine/clip scene ABI is not packaged");
		viewport.setZoom(2);
		pump(300);
		assertFalse(layer.isNative());
		assertEquals(RED, screen(79, 60), "last red pixel of the opaque painted image");
		assertEquals(BLUE, screen(80, 60), "first blue pixel of the opaque painted image");
		assertTrue(layer.setNative(true));
		pump(300);
		assertEquals(RED, screen(79, 60), "native nearest sampling must not blend the source boundary");
		assertEquals(BLUE, screen(80, 60));
		viewport.setOrigin(5, 0); // same scale and clip; only the physical client origin changes
		pump(300);
		assertTrue(layer.isNative());
		assertEquals(RED, screen(69, 60), "a scene pan updates its folded matrix translation");
		assertEquals(BLUE, screen(70, 60));
		layer.setNative(false);
		pump(300);
		assertEquals(RED, screen(69, 60));
		assertEquals(BLUE, screen(70, 60));
		assertFalse(red.isDisposed(), "the original layer still references the caller's image");
	}


	@Test
	public void partialNativeImageRedrawChangesOnlyOneRectangle() {
		Layer layer = viewport.addImageLayer("partially dirty", red, 20, 20);
		shell.open();
		pump(250);
		assertTrue(layer.setNative(true));
		pump(300);
		assertEquals(RED, screen(25, 25));
		long identity = layer.getId();
		GC ink = new GC(red);
		try {
			ink.setBackground(display.getSystemColor(SWT.COLOR_BLUE));
			ink.fillRectangle(7, 8, 6, 5);
		} finally {
			ink.dispose();
		}
		paints = 0;
		layer.redraw(new Rectangle(7, 8, 6, 5));
		pump(300);
		assertEquals(BLUE, screen(29, 30), "native changed region");
		assertEquals(RED, screen(25, 25), "outside dirty region retained");
		assertEquals(identity, layer.getId(), "stable logical layer identity");
		assertTrue(layer.isNative());
		assertEquals(0, paints, "native dirty pixels need no SWT Canvas paint");
	}

	@Test
	public void batchedNativeImageDamageUsesTwoRectsAndOneCommit() {
		int probe = MayaComposition.uploadDirty(0, new int[0], new int[0], 0);
		if (Boolean.getBoolean("swt.maya.dirty.required")) {
			assertNotEquals(-1, probe, "required native dirty upload ABI is missing");
		}
		assumeTrue(probe != -1, "native dirty image ABI not yet packaged");
		Layer layer = viewport.addImageLayer("two changed regions", red, 20, 20);
		shell.open();
		pump(250);
		assertTrue(layer.setNative(true));
		pump(300);
		GC ink = new GC(red);
		try {
			ink.setBackground(display.getSystemColor(SWT.COLOR_BLUE));
			ink.fillRectangle(4, 5, 5, 4);
			ink.setBackground(display.getSystemColor(SWT.COLOR_GREEN));
			ink.fillRectangle(23, 24, 6, 4);
		} finally {
			ink.dispose();
		}
		paints = 0;
		layer.redrawRegions(new Rectangle(4, 5, 5, 4), new Rectangle(23, 24, 6, 4));
		pump(300);
		assertEquals(BLUE, screen(25, 26), "first rectangle");
		assertEquals(new RGB(0, 255, 0), screen(46, 46), "second rectangle");
		assertEquals(RED, screen(35, 35), "pixels between rectangles preserved");
		assertTrue(layer.isNative());
		assertEquals(0, paints, "CPU-staged native changes never require a Canvas repaint");
	}

	@Test
	public void aPinnedNativeHeaderStaysWhileTheRowsPanUnderIt() {
		// a row, then a header above it in Z pinned vertically: both composited by the window system
		Layer row = viewport.addImageLayer("row", blue, 0, 60);
		Layer header = viewport.addImageLayer("header", red, 0, 0);
		header.setPinned(SWT.VERTICAL);
		shell.open();
		pump(250);
		assertTrue(row.setNative(true), "maya composites the row");
		assertTrue(header.setNative(true), "and the pinned header");
		pump(300);
		assertNativePixelPresented(BLUE, 20, 70);
		viewport.setOrigin(0, 40); // the row scrolls up to 20..60, under the header at 0..40
		pump(300);
		assertNativePixelPresented(RED, 20, 10, "the pinned header stays at the top");
		assertNativePixelPresented(RED, 20, 30, "above the row that scrolled under it");
		assertNativePixelPresented(BLUE, 20, 50, "the row moved up");
		viewport.setOrigin(25, 40); // a horizontal pan moves both
		pump(300);
		assertNativePixelPresented(RED, 10, 10);
		assertNativePixelPresented(WHITE, 20, 10, "the header followed the horizontal pan");
		assertTrue(header.isNative() && row.isNative(), "still composited by the window system");
		header.setNative(false);
		pump(300);
		assertNativePixelPresented(RED, 10, 10, "painted in the store, pinned in the same place");
		assertNativePixelPresented(WHITE, 20, 10);
	}

	@Test
	public void batchedNativeZTransactionKeepsPinnedRibbonAndTooltipPixels() {
		// A real native-image ribbon and tooltip share an overlapping screen pixel.
		// This extends the existing strict grey-frame oracle, not a mock compositor.
		Layer body = viewport.addImageLayer("body red", red, 20, 20);
		Layer ribbon = viewport.addImageLayer("pinned ribbon blue", blue, 20, 20);
		Layer tooltip = viewport.addImageLayer("fixed tooltip red", red, 20, 20);
		ribbon.setPinned(SWT.VERTICAL);
		tooltip.setPinned(SWT.HORIZONTAL | SWT.VERTICAL);
		long bodyId = body.getId(), ribbonId = ribbon.getId(), tooltipId = tooltip.getId();
		shell.open();
		pump(250);
		assertTrue(body.setNative(true), "body must be a native visual");
		assertTrue(ribbon.setNative(true), "ribbon must be a native visual");
		assertTrue(tooltip.setNative(true), "tooltip must be a native visual");
		pump(300);
		assertNativePixelPresented(RED, 25, 25, "initial tooltip covers ribbon");
		paints = 0;

		assertEquals(1, LayeredZOrder.reorder(viewport, tooltip, body, ribbon),
				"one visual moves; the LIS stays in place");
		assertEquals(0, LayeredZOrder.reorder(viewport, tooltip, body, ribbon),
				"unchanged complete order needs no native frame");
		pump(300);
		assertNativePixelPresented(BLUE, 25, 25, "pinned native ribbon is now topmost");
		assertEquals(0, paints, "native Z-only changes must not repaint Canvas");

		assertEquals(1, LayeredZOrder.bringToFront(viewport, tooltip));
		pump(300);
		assertNativePixelPresented(RED, 25, 25, "tooltip is restored above native ribbon");
		assertEquals(0, paints, "native reordering retains the backing store");
		assertEquals(bodyId, body.getId());
		assertEquals(ribbonId, ribbon.getId());
		assertEquals(tooltipId, tooltip.getId());

		viewport.setOrigin(10, 40);
		pump(300);
		assertNativePixelPresented(RED, 25, 25, "tooltip stays fixed through XY pan");
		assertTrue(body.isNative() && ribbon.isNative() && tooltip.isNative(),
				"pinning and pan preserve native image residency");
		paints = 0;
		assertEquals(1, LayeredZOrder.bringToFront(viewport, ribbon));
		pump(300);
		assertNativePixelPresented(BLUE, 25, 25,
				"the native pinned ribbon is above the fixed tooltip after one reordered frame");
		assertEquals(0, paints, "native reorder after pan must not request a Canvas paint");
		assertEquals(ribbon, viewport.hitTest(25, 25), "logical hit Z matches native compositor");
	}
}
