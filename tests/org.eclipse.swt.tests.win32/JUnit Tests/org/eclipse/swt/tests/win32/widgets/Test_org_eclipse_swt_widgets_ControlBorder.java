/*******************************************************************************
 * Copyright (c) 2026 Hitesh Soliwal and Contributors to the Synexia Project.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.swt.tests.win32.widgets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.internal.win32.OS;
import org.eclipse.swt.internal.win32.RECT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Win32 pixel direction of explicit raised and sunken relief, on screen and in
 * the WM_PRINT path, and the caller's GC state across printing.
 *
 * On screen the native frame is read back from the window DC after a
 * synchronous non-client repaint; in print it is read from an offscreen SWT GC
 * whose foreground, background, line attributes, font, clipping and native HDC
 * state are set before WM_PRINT and compared afterwards. Raised relief must be
 * lighter at the top edge than at the bottom edge, and sunken relief darker.
 *
 * Screen readback needs an interactive, unobscured desktop. Without one,
 * GetPixel on the window DC returns CLR_INVALID; the print checks still run
 * and the test is then skipped by an assumption that names the cause. The
 * skip applies only when the control is visible and a reference pixel of the
 * shell, outside the control, is unreadable too; otherwise the test fails.
 */
@SuppressWarnings("restriction")
public class Test_org_eclipse_swt_widgets_ControlBorder {

	/* GetPixel result for a pixel outside the DC's clipping region. */
	private static final int CLR_INVALID = 0xFFFFFFFF;

	private Display display;
	private Shell shell;
	private boolean screenReadbackUnavailable;

	@BeforeEach
	public void setUp() {
		display = Display.getDefault();
		shell = new Shell(display);
		shell.setSize(360, 240);
		shell.open();
	}

	@AfterEach
	public void tearDown() {
		shell.dispose();
	}

	/** Direct Composite and Canvas: their bevel painter draws both directions. */
	@Test
	public void test_raisedAndSunkenDirectionOnScreenAndInPrint() {
		Composite[] controls = {new Composite(shell, SWT.BORDER), new Canvas(shell, SWT.BORDER)};
		try {
			for (Composite control : controls) {
				control.setBounds(20, 20, 160, 96);
				assertDirection(control, SWT.SHADOW_OUT, true);
				assertDirection(control, SWT.SHADOW_IN, false);
				control.setBorderRelief(SWT.DEFAULT);
				assertEquals(SWT.DEFAULT, control.getBorderRelief());
				control.setBounds(0, 0, 0, 0);
			}
		} finally {
			for (Control control : controls) {
				control.dispose();
			}
		}
		assumeScreenReadback();
	}

	/** A control other than a direct Composite/Canvas: the Control edge kernel draws raised relief. */
	@Test
	public void test_raisedDirectionOnScreenAndInPrintForOtherControl() {
		Button button = new Button(shell, SWT.PUSH);
		try {
			button.setBounds(20, 20, 120, 48);
			assertDirection(button, SWT.SHADOW_OUT, true);
			button.setBorderRelief(SWT.DEFAULT);
			assertEquals(SWT.DEFAULT, button.getBorderRelief());
		} finally {
			button.dispose();
		}
		assumeScreenReadback();
	}

	private void assertDirection(Control control, int relief, boolean raised) {
		control.setBorderRelief(relief);
		assertEquals(relief, control.getBorderRelief());
		RECT rect = new RECT();
		assertTrue(OS.GetWindowRect(control.handle, rect));
		int width = rect.right - rect.left, height = rect.bottom - rect.top;
		assertTrue(width > 8 && height > 8, "fixture frame too small");
		String name = control.getClass().getSimpleName() + " relief " + relief;

		int[] print = printSamples(control, width, height);
		if (raised) {
			assertTrue(print[0] > print[1], name + ": raised printed frame must be lighter at the top");
		} else {
			assertTrue(print[0] < print[1], name + ": sunken printed frame must be darker at the top");
		}
		int[] screen = screenSamples(control, width, height);
		if (screen == null) {
			screenReadbackUnavailable = true;
		} else if (raised) {
			assertTrue(screen[0] > screen[1], name + ": raised screen frame must be lighter at the top");
		} else {
			assertTrue(screen[0] < screen[1], name + ": sunken screen frame must be darker at the top");
		}
	}

	/* Every print check has run; report a skipped screen check instead of a pass. */
	private void assumeScreenReadback() {
		assumeFalse(screenReadbackUnavailable, "GetPixel on the window DC returned CLR_INVALID:"
				+ " the screen pixel check needs an interactive, unobscured desktop."
				+ " The WM_PRINT direction and GC-state checks ran and passed.");
	}

	/* Returns null when the window DC has no readable desktop pixels. */
	private int[] screenSamples(Control control, int width, int height) {
		// Repaint the native frame synchronously, then read it back from the window DC.
		assertTrue(OS.RedrawWindow(control.handle, null, 0,
				OS.RDW_INVALIDATE | OS.RDW_FRAME | OS.RDW_UPDATENOW));
		while (display.readAndDispatch()) {
			// flush pending paint messages
		}
		assertTrue(OS.IsWindowVisible(control.handle), "control must be visible before screen readback");
		long dc = OS.GetWindowDC(control.handle);
		assertTrue(dc != 0, "visible control must have a window DC");
		try {
			int top = OS.GetPixel(dc, width / 2, 0);
			int bottom = OS.GetPixel(dc, width / 2, height - 1);
			if (top == CLR_INVALID || bottom == CLR_INVALID) {
				/* Environmental only if a pixel that does not depend on the control is unreadable too. */
				assertEquals(CLR_INVALID, shellReferencePixel(), "control pixels are CLR_INVALID while"
						+ " a shell pixel outside the control is readable: the control is hidden or clipped");
				return null;
			}
			return new int[] {brightness(top), brightness(bottom)};
		} finally {
			OS.ReleaseDC(control.handle, dc);
		}
	}

	/* A shell client pixel outside every fixture control; the controls start at (20, 20). */
	private int shellReferencePixel() {
		long dc = OS.GetDC(shell.handle);
		assertTrue(dc != 0, "visible shell must have a client DC");
		try {
			return OS.GetPixel(dc, 4, 4);
		} finally {
			OS.ReleaseDC(shell.handle, dc);
		}
	}

	private int[] printSamples(Control control, int width, int height) {
		Image image = new Image(display, width + 8, height + 8);
		GC gc = new GC(image);
		try {
			Color foreground = display.getSystemColor(SWT.COLOR_DARK_GREEN);
			Color background = display.getSystemColor(SWT.COLOR_MAGENTA);
			Font font = display.getSystemFont();
			Rectangle clip = image.getBounds();
			gc.setBackground(background);
			gc.fillRectangle(clip);
			gc.setForeground(foreground);
			gc.setLineWidth(3);
			gc.setLineStyle(SWT.LINE_DASH);
			gc.setFont(font);
			gc.setClipping(clip);
			int[] nativeBefore = nativeState(gc);
			Rectangle clipBefore = gc.getClipping();
			int centerX = width / 2, centerY = height / 2;
			int clientBefore = OS.GetPixel(gc.handle, centerX, centerY);
			int outsideBefore = OS.GetPixel(gc.handle, width + 4, height + 4);
			assertTrue(clientBefore != -1 && outsideBefore != -1);

			OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle, OS.PRF_NONCLIENT);

			assertEquals(foreground, gc.getForeground(), "WM_PRINT changed the GC foreground");
			assertEquals(background, gc.getBackground(), "WM_PRINT changed the GC background");
			assertEquals(3, gc.getLineWidth(), "WM_PRINT changed the GC line width");
			assertEquals(SWT.LINE_DASH, gc.getLineStyle(), "WM_PRINT changed the GC line style");
			assertEquals(font, gc.getFont(), "WM_PRINT changed the GC font");
			assertEquals(clipBefore, gc.getClipping(), "WM_PRINT changed the GC clipping");
			assertArrayEquals(nativeBefore, nativeState(gc), "WM_PRINT changed the native HDC state");
			assertEquals(clientBefore, OS.GetPixel(gc.handle, centerX, centerY),
					"relief must not paint into client pixels");
			assertEquals(outsideBefore, OS.GetPixel(gc.handle, width + 4, height + 4),
					"relief must not paint outside the native frame");
			return new int[] {
					brightness(OS.GetPixel(gc.handle, centerX, 0)),
					brightness(OS.GetPixel(gc.handle, centerX, height - 1))
			};
		} finally {
			gc.dispose();
			image.dispose();
		}
	}

	private static int[] nativeState(GC gc) {
		RECT box = new RECT();
		int complexity = OS.GetClipBox(gc.handle, box);
		return new int[] {
				complexity, box.left, box.top, box.right, box.bottom,
				OS.GetTextColor(gc.handle), OS.GetBkColor(gc.handle),
				OS.GetROP2(gc.handle), OS.GetGraphicsMode(gc.handle),
				Long.hashCode(OS.GetCurrentObject(gc.handle, OS.OBJ_FONT))
		};
	}

	private static int brightness(int colorRef) {
		assertTrue(colorRef != CLR_INVALID, "border samples must lie inside the HDC");
		return (colorRef & 0xff) + ((colorRef >>> 8) & 0xff) + ((colorRef >>> 16) & 0xff);
	}
}
