/*******************************************************************************
 * Copyright (c) 2026 Vector Informatik GmbH and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Vector Informatik GmbH - initial API and implementation
 *******************************************************************************/
package org.eclipse.swt.tests.win32.widgets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Region;
import org.eclipse.swt.internal.DPIUtil;
import org.eclipse.swt.internal.win32.OS;
import org.eclipse.swt.internal.win32.RECT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Decorations;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeColumn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

/**
 * Automated Tests for class org.eclipse.swt.widgets.Composite
 * for Windows specific behavior
 *
 * @see org.eclipse.swt.widgets.Composite
 */
@SuppressWarnings("restriction")
public class Test_org_eclipse_swt_widgets_Composite {

	private static Display display;
	private Shell shell;

	@BeforeAll
	public static void setUpClass() {
		display = Display.getDefault();
	}

	@AfterAll
	public static void tearDownClass() {
		display.dispose();
	}

	@BeforeEach
	public void setUp() {
		display = Display.getDefault();
		shell = new Shell(display);
	}

	@AfterEach
	public void tearDown() {
		display.dispose();
		shell.dispose();
	}

	@Test
	public void test_parentStaysCompositedWhileTransparentChildrenExist() {
		Composite first = new Composite(shell, SWT.TRANSPARENT);
		Composite second = new Composite(shell, SWT.TRANSPARENT);
		assertTrue(isComposited(shell), "parent must be composited for its transparent children");

		first.dispose();
		assertTrue(isComposited(shell), "parent must stay composited for the remaining transparent child");

		second.dispose();
		assertFalse(isComposited(shell), "parent must not stay composited without transparent children");
	}

	@Test
	public void test_parentStopsBeingCompositedWithOpaqueChildrenOnly() {
		Composite transparent = new Composite(shell, SWT.TRANSPARENT);
		new Composite(shell, SWT.NONE);
		assertTrue(isComposited(shell), "parent must be composited for its transparent child");

		transparent.dispose();
		assertFalse(isComposited(shell), "an opaque child must not keep the parent composited");
	}

	/**
	 * A direct Composite/Canvas owns the DrawEdge non-client painter. Raised
	 * Control relief must retain CLIENTEDGE rather than selecting WINDOWEDGE,
	 * which would bypass that painter. The saved #532 bevel precedence remains.
	 */
	@Test
	public void test_nativeOutsetKeepsDirectClientEdgeAndRestoresSavedBevel() {
		Composite[] controls = {
				new Composite(shell, SWT.BORDER),
				new Canvas(shell, SWT.BORDER)
		};
		for (Composite control : controls) {
			try {
				control.setSize(120, 64);
				int initialWidth = control.getBorderWidth();
				int initialExStyle = OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE);
				assertTrue(initialWidth > 0);
				control.setBevelBorder(SWT.SHADOW_IN);
				control.setBorderRelief(SWT.SHADOW_OUT);
				int raisedExStyle = OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE);
				assertTrue((raisedExStyle & OS.WS_EX_CLIENTEDGE) != 0,
						"Direct Composite/Canvas DrawEdge needs CLIENTEDGE native trim");
				assertEquals(0, raisedExStyle & OS.WS_EX_WINDOWEDGE,
						"Direct GDI edge must not be replaced by the WINDOWEDGE frame");
				assertEquals(SWT.SHADOW_IN, control.getBevelBorder(),
						"Control override must not destroy the saved Composite bevel");
				assertEquals(SWT.SHADOW_OUT, control.getBorderRelief());
				assertEquals(initialWidth, control.getBorderWidth());
				control.setBorderRelief(SWT.DEFAULT);
				assertEquals(SWT.SHADOW_IN, control.getBevelBorder(),
						"DEFAULT restores the saved #532 Composite border");
				control.setBevelBorder(SWT.NONE);
				assertEquals(initialWidth, control.getBorderWidth());
				int edgeMask = OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE | OS.WS_EX_WINDOWEDGE;
				assertEquals(initialExStyle & edgeMask,
						OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE) & edgeMask);
			} finally {
				control.dispose();
			}
		}
	}

	@Test
	public void test_nativeEtchedTransitionsPreserveFrameAndBevelPrecedence() {
		Composite control = new Composite(shell, SWT.NONE);
		try {
			control.setSize(100, 50);
			control.setBorderRelief(SWT.SHADOW_ETCHED_IN);
			int frameBefore = OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE);
			assertTrue((frameBefore & OS.WS_EX_CLIENTEDGE) != 0);
			control.setBorderRelief(SWT.SHADOW_ETCHED_OUT);
			assertEquals(frameBefore & (OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE),
					OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE)
							& (OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE),
					"Both etched styles share frame bits; the non-client pixels still require repaint");
			assertEquals(SWT.SHADOW_ETCHED_OUT, control.getBorderRelief());
			control.setBevelBorder(SWT.SHADOW_OUT);
			assertEquals(SWT.DEFAULT, control.getBorderRelief(),
					"Explicit Composite setter is the latest writer");
			assertEquals(SWT.SHADOW_OUT, control.getBevelBorder());
			control.setBorderRelief(SWT.SHADOW_IN);
			control.setBorderRelief(SWT.DEFAULT);
			assertEquals(SWT.SHADOW_OUT, control.getBevelBorder(),
					"Reset restores the last explicitly selected Composite bevel");
		} finally {
			control.dispose();
		}
	}

	/**
	 * Windows clears WS_EX_WINDOWEDGE on a child HWND without a dialog or
	 * sizing frame, so raised relief on a control other than a direct
	 * Composite/Canvas reserves the CLIENTEDGE ring and the Control edge
	 * kernel repaints it with EDGE_RAISED. DEFAULT restores the original bits.
	 */
	@Test
	public void test_nativeOtherControlOutsetUsesClientEdgeAndRaisedEdge() {
		Button button = new Button(shell, SWT.PUSH);
		try {
			button.setBounds(10, 10, 96, 36);
			shell.setSize(240, 160);
			shell.open();
			int edgeMask = OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE | OS.WS_EX_WINDOWEDGE;
			int originalExStyle = OS.GetWindowLong(button.handle, OS.GWL_EXSTYLE);
			int originalStyle = OS.GetWindowLong(button.handle, OS.GWL_STYLE);
			int originalWidth = button.getBorderWidth();
			button.setBorderRelief(SWT.SHADOW_OUT);
			assertEquals(SWT.SHADOW_OUT, button.getBorderRelief());
			int raisedExStyle = OS.GetWindowLong(button.handle, OS.GWL_EXSTYLE);
			assertTrue((raisedExStyle & OS.WS_EX_CLIENTEDGE) != 0,
					"Raised relief must reserve the native CLIENTEDGE ring");
			assertEquals(0, raisedExStyle & OS.WS_EX_WINDOWEDGE,
					"A child HWND cannot hold WINDOWEDGE; it must not be selected");
			assertTrue(button.getBorderWidth() > 0, "Raised relief needs native trim");

			RECT rect = new RECT();
			assertTrue(OS.GetWindowRect(button.handle, rect));
			int width = rect.right - rect.left, height = rect.bottom - rect.top;
			assertTrue(width > 8 && height > 8);
			Image image = new Image(display, width + 8, height + 8);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				gc.fillRectangle(image.getBounds());
				int centerX = width / 2, centerY = height / 2;
				int clientBefore = OS.GetPixel(gc.handle, centerX, centerY);
				int outsideBefore = OS.GetPixel(gc.handle, width + 4, height + 4);
				assertTrue(clientBefore != -1 && outsideBefore != -1);
				var clipBefore = gc.getClipping();
				RECT clipBoxBefore = new RECT();
				int complexityBefore = OS.GetClipBox(gc.handle, clipBoxBefore);
				OS.SendMessage(button.handle, OS.WM_PRINT, gc.handle, OS.PRF_NONCLIENT);
				assertEquals(clipBefore, gc.getClipping(), "WM_PRINT changed the caller clip");
				RECT clipBoxAfter = new RECT();
				assertEquals(complexityBefore, OS.GetClipBox(gc.handle, clipBoxAfter),
						"WM_PRINT must restore the caller's native clipping region");
				assertArrayEquals(
						new int[] {clipBoxBefore.left, clipBoxBefore.top, clipBoxBefore.right, clipBoxBefore.bottom},
						new int[] {clipBoxAfter.left, clipBoxAfter.top, clipBoxAfter.right, clipBoxAfter.bottom},
						"WM_PRINT must restore the caller's native clip box");
				assertEquals(clientBefore, OS.GetPixel(gc.handle, centerX, centerY),
						"Raised relief must not paint into client pixels");
				assertEquals(outsideBefore, OS.GetPixel(gc.handle, width + 4, height + 4),
						"Raised relief must not paint outside the native frame");
				int top = brightness(OS.GetPixel(gc.handle, centerX, 0));
				int bottom = brightness(OS.GetPixel(gc.handle, centerX, height - 1));
				assertTrue(top > bottom,
						"Raised WM_PRINT ring must be lighter at the top than at the bottom");
			} finally {
				gc.dispose();
				image.dispose();
			}

			button.setBorderRelief(SWT.DEFAULT);
			assertEquals(SWT.DEFAULT, button.getBorderRelief());
			assertEquals(originalExStyle & edgeMask,
					OS.GetWindowLong(button.handle, OS.GWL_EXSTYLE) & edgeMask);
			assertEquals(originalStyle & OS.WS_BORDER,
					OS.GetWindowLong(button.handle, OS.GWL_STYLE) & OS.WS_BORDER);
			assertEquals(originalWidth, button.getBorderWidth());
		} finally {
			button.dispose();
		}
	}

	/**
	 * A captioned Shell's frame is its caption; WS_CAPTION includes WS_BORDER.
	 * Every relief except DEFAULT is refused with ERROR_NOT_IMPLEMENTED before
	 * any native change, through both the relief API and its alias.
	 */
	@Test
	public void test_nativeShellReliefRefusedBeforeNativeChange() {
		Shell topLevel = new Shell(display, SWT.SHELL_TRIM);
		Shell dialog = new Shell(shell, SWT.DIALOG_TRIM);
		try {
			for (Shell target : new Shell[] {topLevel, dialog}) {
				target.setSize(240, 160);
				target.open();
				assertCaptionedReliefRefused(target);
			}
		} finally {
			dialog.dispose();
			topLevel.dispose();
		}
	}

	/**
	 * The refusal follows the native caption, not the widget class: a child
	 * Decorations created with SWT.TITLE has WS_CAPTION, so it is refused before
	 * any native change and keeps its title bar.
	 */
	@Test
	public void test_nativeCaptionedDecorationsReliefRefusedBeforeNativeChange() {
		shell.setSize(320, 240);
		shell.open();
		Decorations child = new Decorations(shell, SWT.TITLE);
		try {
			child.setBounds(10, 10, 200, 120);
			child.setVisible(true);
			assertCaptionedReliefRefused(child);
		} finally {
			child.dispose();
		}
	}

	/**
	 * A Shell without a caption has no title bar to lose. It keeps its relief
	 * behaviour as on master: every visible relief reserves the native
	 * CLIENTEDGE ring, the relief round-trips through both setters, the caption
	 * bits stay clear, and DEFAULT restores the original edge bits.
	 */
	@Test
	public void test_nativeCaptionlessShellAcceptsReliefAndRestoresDefault() {
		Shell popup = new Shell(display, SWT.NO_TRIM | SWT.ON_TOP);
		try {
			popup.setBounds(40, 40, 200, 120);
			popup.open();
			int edgeMask = OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE | OS.WS_EX_WINDOWEDGE;
			int style = OS.GetWindowLong(popup.handle, OS.GWL_STYLE);
			int exStyle = OS.GetWindowLong(popup.handle, OS.GWL_EXSTYLE);
			assertEquals(0, style & OS.WS_CAPTION, "Fixture shell must not have caption bits");
			int originalWidth = popup.getBorderWidth();
			for (int relief : new int[] {SWT.SHADOW_IN, SWT.SHADOW_OUT,
					SWT.SHADOW_ETCHED_IN, SWT.SHADOW_ETCHED_OUT}) {
				for (boolean alias : new boolean[] {false, true}) {
					if (alias) {
						popup.setBorderStyle(relief);
					} else {
						popup.setBorderRelief(relief);
					}
					assertEquals(relief, popup.getBorderRelief());
					assertEquals(relief, popup.getBorderStyle());
					assertTrue((OS.GetWindowLong(popup.handle, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE) != 0,
							"Visible relief must reserve the native CLIENTEDGE ring");
					assertEquals(0, OS.GetWindowLong(popup.handle, OS.GWL_EXSTYLE) & OS.WS_EX_WINDOWEDGE);
					assertEquals(0, OS.GetWindowLong(popup.handle, OS.GWL_STYLE) & OS.WS_CAPTION,
							"Relief must not add caption bits");
					assertTrue(popup.getBorderWidth() > 0, "Visible relief needs native trim");
				}
			}
			popup.setBorderStyle(SWT.DEFAULT);
			assertEquals(SWT.DEFAULT, popup.getBorderRelief());
			assertEquals(exStyle & edgeMask, OS.GetWindowLong(popup.handle, OS.GWL_EXSTYLE) & edgeMask);
			assertEquals(style & OS.WS_BORDER, OS.GetWindowLong(popup.handle, OS.GWL_STYLE) & OS.WS_BORDER);
			assertEquals(originalWidth, popup.getBorderWidth());
		} finally {
			popup.dispose();
		}
	}

	/**
	 * Shell.setFullScreen(true) removes WS_CAPTION at runtime and
	 * setFullScreen(false) restores it. The refusal follows the SWT.TITLE style,
	 * which survives full screen, so every relief is refused while the caption
	 * is gone. After leaving full screen, DEFAULT keeps WS_CAPTION and
	 * WS_DLGFRAME and does not change the native style, trim, bounds or client
	 * area.
	 */
	@Test
	public void test_nativeFullScreenShellReliefRefusedAndDefaultKeepsCaption() {
		Shell topLevel = new Shell(display, SWT.SHELL_TRIM);
		try {
			topLevel.setBounds(40, 40, 240, 160);
			topLevel.open();
			assertEquals(OS.WS_CAPTION, OS.GetWindowLong(topLevel.handle, OS.GWL_STYLE) & OS.WS_CAPTION,
					"Fixture shell needs a native caption");
			topLevel.setFullScreen(true);
			assertEquals(0, OS.GetWindowLong(topLevel.handle, OS.GWL_STYLE) & OS.WS_CAPTION,
					"Full screen must remove WS_CAPTION");
			assertTitledReliefRefusedWithoutCaption(topLevel);
			topLevel.setFullScreen(false);
			assertDefaultKeepsCaption(topLevel);
		} finally {
			topLevel.dispose();
		}
	}

	/**
	 * The same sequence for a child Decorations created with SWT.TITLE.
	 * setFullScreen is Shell API, so the test removes and restores WS_CAPTION
	 * with the same native style change that Shell.setFullScreen makes.
	 */
	@Test
	public void test_nativeTitleDecorationsReliefRefusedWithoutCaptionAndDefaultKeepsCaption() {
		shell.setSize(320, 240);
		shell.open();
		Decorations child = new Decorations(shell, SWT.TITLE);
		try {
			child.setBounds(10, 10, 200, 120);
			child.setVisible(true);
			int style = OS.GetWindowLong(child.handle, OS.GWL_STYLE);
			assertEquals(OS.WS_CAPTION, style & OS.WS_CAPTION, "Fixture child needs a native caption");
			setNativeStyle(child.handle, style & ~OS.WS_CAPTION);
			assertTitledReliefRefusedWithoutCaption(child);
			setNativeStyle(child.handle, style);
			assertDefaultKeepsCaption(child);
		} finally {
			child.dispose();
		}
	}

	/**
	 * Defence in depth for a window without SWT.TITLE: relief is accepted while
	 * the window has no caption, then WS_CAPTION is added natively. DEFAULT must
	 * not clear WS_BORDER while WS_DLGFRAME is set, so the caption survives
	 * even though the snapshot recorded WS_BORDER as clear. The relief edge bits
	 * are still restored.
	 */
	@Test
	public void test_nativeDefaultKeepsCaptionAddedAfterRelief() {
		Shell popup = new Shell(display, SWT.NO_TRIM | SWT.ON_TOP);
		try {
			popup.setBounds(40, 40, 200, 120);
			popup.open();
			/* Windows recomputes WS_EX_WINDOWEDGE once the window has a caption. */
			int edgeMask = OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE;
			int style = OS.GetWindowLong(popup.handle, OS.GWL_STYLE);
			int exStyle = OS.GetWindowLong(popup.handle, OS.GWL_EXSTYLE);
			assertEquals(0, style & OS.WS_CAPTION, "Fixture shell must not have caption bits");
			popup.setBorderRelief(SWT.SHADOW_IN);
			assertEquals(SWT.SHADOW_IN, popup.getBorderRelief());
			assertEquals(0, OS.GetWindowLong(popup.handle, OS.GWL_STYLE) & OS.WS_BORDER);
			setNativeStyle(popup.handle, OS.GetWindowLong(popup.handle, OS.GWL_STYLE) | OS.WS_CAPTION);
			popup.setBorderRelief(SWT.DEFAULT);
			assertEquals(SWT.DEFAULT, popup.getBorderRelief());
			int restored = OS.GetWindowLong(popup.handle, OS.GWL_STYLE);
			assertEquals(OS.WS_CAPTION, restored & OS.WS_CAPTION, "DEFAULT must keep WS_CAPTION");
			assertEquals(exStyle & edgeMask, OS.GetWindowLong(popup.handle, OS.GWL_EXSTYLE) & edgeMask,
					"DEFAULT must restore the original edge bits");
		} finally {
			popup.dispose();
		}
	}

	/**
	 * Known gap, pinned as it is today. A relief set before a Tree creates its
	 * header parent window stays on the inner tree handle: Tree.createParent
	 * clears only WS_BORDER on that handle, so its WS_EX_CLIENTEDGE survives
	 * and getBorderRelief still reports the relief. DEFAULT then works on the
	 * header parent window only and never removes the inner CLIENTEDGE. Master
	 * behaves the same way for SHADOW_IN and the etched reliefs. When the gap
	 * is fixed, the inner-handle assertions after DEFAULT must be inverted.
	 */
	@Test
	public void test_nativeTreeReliefBeforeHeaderParentStaysOnInnerHandle() {
		shell.setSize(400, 240);
		shell.open();
		int edgeMask = OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE | OS.WS_EX_WINDOWEDGE;
		for (int relief : new int[] {SWT.SHADOW_IN, SWT.SHADOW_ETCHED_IN, SWT.SHADOW_ETCHED_OUT,
				SWT.SHADOW_OUT}) {
			Tree tree = new Tree(shell, SWT.NONE);
			try {
				tree.setBounds(10, 10, 160, 100);
				assertEquals(shell.handle, OS.GetParent(tree.handle),
						"Fixture tree must not have a header parent window");
				assertEquals(0, OS.GetWindowLong(tree.handle, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE,
						"Fixture tree must start without CLIENTEDGE");
				tree.setBorderRelief(relief);
				assertTrue((OS.GetWindowLong(tree.handle, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE) != 0,
						"Relief " + relief + " must reserve CLIENTEDGE on the tree handle");
				new TreeColumn(tree, SWT.NONE).setWidth(80);
				long hwndParent = OS.GetParent(tree.handle);
				assertNotEquals(shell.handle, hwndParent, "A column must create the header parent window");
				int parentEx = OS.GetWindowLong(hwndParent, OS.GWL_EXSTYLE);
				int parentStyle = OS.GetWindowLong(hwndParent, OS.GWL_STYLE);
				assertEquals(relief, tree.getBorderRelief(), "Relief " + relief + " is still reported");
				assertTrue((OS.GetWindowLong(tree.handle, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE) != 0,
						"Relief " + relief + ": createParent keeps the inner CLIENTEDGE");
				tree.setBorderRelief(SWT.DEFAULT);
				assertEquals(SWT.DEFAULT, tree.getBorderRelief());
				assertTrue((OS.GetWindowLong(tree.handle, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE) != 0,
						"Relief " + relief + ": known gap, DEFAULT does not reach the inner handle");
				assertEquals(parentEx & edgeMask, OS.GetWindowLong(hwndParent, OS.GWL_EXSTYLE) & edgeMask,
						"Relief " + relief + ": the header parent keeps its edge bits");
				assertEquals(parentStyle & OS.WS_BORDER, OS.GetWindowLong(hwndParent, OS.GWL_STYLE) & OS.WS_BORDER,
						"Relief " + relief + ": the header parent keeps its WS_BORDER bit");
			} finally {
				tree.dispose();
			}
		}
	}

	/**
	 * The Control edge kernel paints only the receiver's own HWND frame. Before
	 * a Tree creates its header parent window it owns its border, so raised
	 * relief is accepted and round-trips. Once a column creates that parent
	 * window, raised and etched relief are refused with ERROR_NOT_IMPLEMENTED
	 * before any native change; sunken relief, which needs no painter, is
	 * still accepted on the parent window.
	 */
	@Test
	public void test_nativeTreeRaisedReliefRefusedOnceHeaderParentExists() {
		shell.setSize(400, 240);
		shell.open();
		int edgeMask = OS.WS_EX_CLIENTEDGE | OS.WS_EX_STATICEDGE | OS.WS_EX_WINDOWEDGE;
		Tree plain = new Tree(shell, SWT.BORDER);
		Tree columns = new Tree(shell, SWT.BORDER);
		try {
			plain.setBounds(10, 10, 160, 100);
			assertEquals(shell.handle, OS.GetParent(plain.handle), "Fixture tree must not have a header parent window");
			int plainEx = OS.GetWindowLong(plain.handle, OS.GWL_EXSTYLE);
			plain.setBorderRelief(SWT.SHADOW_OUT);
			assertEquals(SWT.SHADOW_OUT, plain.getBorderRelief());
			assertTrue((OS.GetWindowLong(plain.handle, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE) != 0,
					"Raised relief must reserve the native CLIENTEDGE ring");
			plain.setBorderRelief(SWT.DEFAULT);
			assertEquals(SWT.DEFAULT, plain.getBorderRelief());
			assertEquals(plainEx & edgeMask, OS.GetWindowLong(plain.handle, OS.GWL_EXSTYLE) & edgeMask);

			columns.setBounds(190, 10, 160, 100);
			new TreeColumn(columns, SWT.NONE).setWidth(80);
			long hwndParent = OS.GetParent(columns.handle);
			assertNotEquals(shell.handle, hwndParent, "A column must create the header parent window");
			int treeStyle = OS.GetWindowLong(columns.handle, OS.GWL_STYLE);
			int treeEx = OS.GetWindowLong(columns.handle, OS.GWL_EXSTYLE);
			int parentStyle = OS.GetWindowLong(hwndParent, OS.GWL_STYLE);
			int parentEx = OS.GetWindowLong(hwndParent, OS.GWL_EXSTYLE);
			int width = columns.getBorderWidth();
			var bounds = columns.getBounds();
			for (int relief : new int[] {SWT.SHADOW_OUT, SWT.SHADOW_ETCHED_IN, SWT.SHADOW_ETCHED_OUT}) {
				SWTError error = assertThrows(SWTError.class, () -> columns.setBorderRelief(relief));
				assertEquals(SWT.ERROR_NOT_IMPLEMENTED, error.code);
				assertEquals(SWT.DEFAULT, columns.getBorderRelief());
				assertEquals(treeStyle, OS.GetWindowLong(columns.handle, OS.GWL_STYLE));
				assertEquals(treeEx, OS.GetWindowLong(columns.handle, OS.GWL_EXSTYLE));
				assertEquals(parentStyle, OS.GetWindowLong(hwndParent, OS.GWL_STYLE),
						"Refused relief must not change the header parent style");
				assertEquals(parentEx, OS.GetWindowLong(hwndParent, OS.GWL_EXSTYLE),
						"Refused relief must not change the header parent extended style");
				assertEquals(width, columns.getBorderWidth());
				assertEquals(bounds, columns.getBounds());
			}
			columns.setBorderRelief(SWT.SHADOW_IN);
			assertEquals(SWT.SHADOW_IN, columns.getBorderRelief());
			assertTrue((OS.GetWindowLong(hwndParent, OS.GWL_EXSTYLE) & OS.WS_EX_CLIENTEDGE) != 0);
			columns.setBorderRelief(SWT.DEFAULT);
			assertEquals(SWT.DEFAULT, columns.getBorderRelief());
			assertEquals(parentEx & edgeMask, OS.GetWindowLong(hwndParent, OS.GWL_EXSTYLE) & edgeMask);
			assertEquals(parentStyle & OS.WS_BORDER, OS.GetWindowLong(hwndParent, OS.GWL_STYLE) & OS.WS_BORDER);
		} finally {
			columns.dispose();
			plain.dispose();
		}
	}

	/* The caller has opened or shown a window that has WS_CAPTION. */
	private static void assertCaptionedReliefRefused(Decorations target) {
		int style = OS.GetWindowLong(target.handle, OS.GWL_STYLE);
		int exStyle = OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE);
		assertEquals(OS.WS_CAPTION, style & OS.WS_CAPTION, "Fixture window needs a native caption");
		int[] trim = nativeTrim(target);
		var bounds = target.getBounds();
		var client = target.getClientArea();
		for (int relief : new int[] {SWT.SHADOW_NONE, SWT.SHADOW_IN, SWT.SHADOW_OUT,
				SWT.SHADOW_ETCHED_IN, SWT.SHADOW_ETCHED_OUT}) {
			for (boolean alias : new boolean[] {false, true}) {
				SWTError error = assertThrows(SWTError.class, () -> {
					if (alias) {
						target.setBorderStyle(relief);
					} else {
						target.setBorderRelief(relief);
					}
				});
				assertEquals(SWT.ERROR_NOT_IMPLEMENTED, error.code);
				assertEquals(SWT.DEFAULT, target.getBorderRelief());
				assertEquals(SWT.DEFAULT, target.getBorderStyle());
				assertEquals(style, OS.GetWindowLong(target.handle, OS.GWL_STYLE),
						"Refused relief must not change the native style");
				assertEquals(exStyle, OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE),
						"Refused relief must not change the native extended style");
				assertArrayEquals(trim, nativeTrim(target), "Refused relief must not change the trim");
				assertEquals(bounds, target.getBounds());
				assertEquals(client, target.getClientArea());
			}
		}
		target.setBorderRelief(SWT.DEFAULT);
		target.setBorderStyle(SWT.DEFAULT);
		assertEquals(SWT.DEFAULT, target.getBorderRelief());
		assertEquals(style, OS.GetWindowLong(target.handle, OS.GWL_STYLE));
		assertEquals(exStyle, OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE));
		assertArrayEquals(trim, nativeTrim(target));
	}

	/* The window has SWT.TITLE but its caption is currently removed. */
	private static void assertTitledReliefRefusedWithoutCaption(Decorations target) {
		int style = OS.GetWindowLong(target.handle, OS.GWL_STYLE);
		int exStyle = OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE);
		assertEquals(0, style & OS.WS_CAPTION, "Fixture window must have no caption now");
		for (int relief : new int[] {SWT.SHADOW_NONE, SWT.SHADOW_IN, SWT.SHADOW_OUT,
				SWT.SHADOW_ETCHED_IN, SWT.SHADOW_ETCHED_OUT}) {
			SWTError error = assertThrows(SWTError.class, () -> target.setBorderRelief(relief));
			assertEquals(SWT.ERROR_NOT_IMPLEMENTED, error.code);
			assertEquals(SWT.DEFAULT, target.getBorderRelief());
			assertEquals(style, OS.GetWindowLong(target.handle, OS.GWL_STYLE),
					"Refused relief must not change the native style");
			assertEquals(exStyle, OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE),
					"Refused relief must not change the native extended style");
		}
	}

	/* The caption is back; DEFAULT must not change the window at all. */
	private static void assertDefaultKeepsCaption(Decorations target) {
		int style = OS.GetWindowLong(target.handle, OS.GWL_STYLE);
		int exStyle = OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE);
		assertEquals(OS.WS_CAPTION, style & OS.WS_CAPTION, "Fixture window needs its caption back");
		int[] trim = nativeTrim(target);
		var bounds = target.getBounds();
		var client = target.getClientArea();
		target.setBorderRelief(SWT.DEFAULT);
		assertEquals(SWT.DEFAULT, target.getBorderRelief());
		int after = OS.GetWindowLong(target.handle, OS.GWL_STYLE);
		int dialogFrame = OS.WS_CAPTION & ~OS.WS_BORDER; // WS_DLGFRAME
		assertEquals(OS.WS_CAPTION, after & OS.WS_CAPTION, "DEFAULT must keep WS_CAPTION");
		assertEquals(dialogFrame, after & dialogFrame, "DEFAULT must keep WS_DLGFRAME");
		assertEquals(style, after, "DEFAULT must not change the native style");
		assertEquals(exStyle, OS.GetWindowLong(target.handle, OS.GWL_EXSTYLE));
		assertArrayEquals(trim, nativeTrim(target), "DEFAULT must not change the trim");
		assertEquals(bounds, target.getBounds());
		assertEquals(client, target.getClientArea());
	}

	/* The native style change that Shell.setFullScreen makes, applied to any window. */
	private static void setNativeStyle(long hwnd, int style) {
		OS.SetWindowLong(hwnd, OS.GWL_STYLE, style);
		OS.SetWindowPos(hwnd, 0, 0, 0, 0, 0, OS.SWP_NOMOVE | OS.SWP_NOSIZE | OS.SWP_NOZORDER
				| OS.SWP_NOACTIVATE | OS.SWP_FRAMECHANGED);
	}

	private static int[] nativeTrim(Control control) {
		RECT window = new RECT();
		RECT client = new RECT();
		assertTrue(OS.GetWindowRect(control.handle, window));
		assertTrue(OS.GetClientRect(control.handle, client));
		return new int[] {
				(window.right - window.left) - (client.right - client.left),
				(window.bottom - window.top) - (client.bottom - client.top)
		};
	}


	/**
	 * Control's etched GDI painter shares one native frame kernel between
	 * WM_NCPAINT and WM_PRINT. Small native frames must not spill pixels
	 * beyond the HWND or permanently modify the caller's clipping region.
	 */
	@Test
	public void test_nativeControlEtchedTinyFramePrintKeepsCallerHdc() {
		Button button = new Button(shell, SWT.PUSH);
		try {
			button.setBounds(10, 10, 96, 32);
			shell.setSize(240, 160);
			shell.open();
			button.setBorderRelief(SWT.SHADOW_ETCHED_IN);
			assertEquals(SWT.SHADOW_ETCHED_IN, button.getBorderRelief());
			Image image = new Image(display, 144, 96);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				for (int extent : new int[] {0, 1, 2, 3, 4}) {
					button.setSize(extent, extent);
					gc.fillRectangle(image.getBounds());
					int outsideBefore = OS.GetPixel(gc.handle, 80, 60);
					assertTrue(outsideBefore != -1);
					Region before = new Region(display);
					Region after = new Region(display);
					try {
						gc.getClipping(before);
						assertTrue(before.contains(80, 60));
						OS.SendMessage(button.handle, OS.WM_PRINT, gc.handle, OS.PRF_NONCLIENT);
						gc.getClipping(after);
						assertTrue(after.contains(80, 60),
								"Etched WM_PRINT must restore the caller's clipping region");
						assertEquals(outsideBefore, OS.GetPixel(gc.handle, 80, 60),
								"Custom edge must not write outside the native frame");
					} finally {
						after.dispose();
						before.dispose();
					}
				}
			} finally {
				gc.dispose();
				image.dispose();
			}
		} finally {
			button.dispose();
		}
	}

	/**
	 * WM_PRINT receives a caller HDC, not a window DC. Verify actual
	 * GDI border pixels, no client-pixel damage and a restored caller clip.
	 */
	@Test
	public void test_nativeReliefPrintingMatchesBevelAndPreservesCallerDC() {
		for (Composite control : new Composite[] {
				new Composite(shell, SWT.BORDER),
				new Canvas(shell, SWT.BORDER) }) {
			try {
				control.setSize(160, 92);
				control.setBevelBorder(SWT.SHADOW_OUT);
				int[] raised = printNativeReliefSamples(control);
				assertTrue(raised[0] > raised[1],
						"Raised WM_PRINT bevel must have a lighter top than bottom");

				control.setBorderRelief(SWT.SHADOW_IN);
				assertEquals(SWT.SHADOW_OUT, control.getBevelBorder(),
						"Control overlay must preserve the saved Composite bevel");
				int[] sunken = printNativeReliefSamples(control);
				assertTrue(sunken[0] < sunken[1],
						"Sunken WM_PRINT bevel must have a darker top than bottom");

				control.setBorderRelief(SWT.DEFAULT);
				assertEquals(SWT.SHADOW_OUT, control.getBevelBorder());
				int[] restored = printNativeReliefSamples(control);
				assertTrue(restored[0] > restored[1],
						"DEFAULT must restore saved raised bevel in WM_PRINT");
				control.setBevelBorder(SWT.NONE);
				assertEquals(SWT.NONE, control.getBevelBorder());
				assertEquals(SWT.DEFAULT, control.getBorderRelief());
			} finally {
				control.dispose();
			}
		}
	}

	private static int[] printNativeReliefSamples(Composite control) {
		RECT rect = new RECT();
		assertTrue(OS.GetWindowRect(control.handle, rect));
		int width = rect.right - rect.left, height = rect.bottom - rect.top;
		assertTrue(width > 8 && height > 8);
		Image image = new Image(display, width + 4, height + 4);
		GC gc = new GC(image);
		try {
			gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
			gc.fillRectangle(image.getBounds());
			int centerX = width / 2, centerY = height / 2;
			int clientBefore = OS.GetPixel(gc.handle, centerX, centerY);
			assertTrue(clientBefore != -1, "Offscreen GDI client is addressable");
			var clipBefore = gc.getClipping();
			OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle, OS.PRF_NONCLIENT);
			assertEquals(clipBefore, gc.getClipping(), "WM_PRINT changed the caller clip");
			assertEquals(clientBefore, OS.GetPixel(gc.handle, centerX, centerY),
					"Relief must not paint into client pixels");
			return new int[] {
					brightness(OS.GetPixel(gc.handle, centerX, 0)),
					brightness(OS.GetPixel(gc.handle, centerX, height - 1))
			};
		} finally {
			gc.dispose();
			image.dispose();
		}
	}

	private static int brightness(int colorRef) {
		assertTrue(colorRef != -1, "Border samples must lie inside the HDC");
		return (colorRef & 0xff) + ((colorRef >>> 8) & 0xff) + ((colorRef >>> 16) & 0xff);
	}


	/**
	 * PRF_CHECKVISIBLE must suppress the custom native bevel for a hidden
	 * HWND, just as it suppresses the default Windows non-client paint.
	 */
	@Test
	public void test_nativeReliefPrintingRespectsPRFCheckVisible() {
		Composite control = new Composite(shell, SWT.BORDER);
		try {
			control.setBounds(12, 12, 120, 68);
			shell.setSize(260, 180);
			shell.open();
			control.setBevelBorder(SWT.SHADOW_OUT);
			assertTrue(OS.IsWindowVisible(control.handle));
			Image image = new Image(display, 144, 80);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				gc.fillRectangle(image.getBounds());
				int sentinel = OS.GetPixel(gc.handle, 60, 0);
				var originalClip = gc.getClipping();
				assertTrue(sentinel != -1);
				control.setVisible(false);
				assertFalse(OS.IsWindowVisible(control.handle));
				OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
						OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
				assertEquals(sentinel, OS.GetPixel(gc.handle, 60, 0),
						"PRF_CHECKVISIBLE must not paint a hidden native bevel");
				assertEquals(originalClip, gc.getClipping());

				control.setVisible(true);
				assertTrue(OS.IsWindowVisible(control.handle));
				OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
						OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
				assertTrue(OS.GetPixel(gc.handle, 60, 0) != sentinel,
						"The visible native window must print its raised bevel");
				assertEquals(originalClip, gc.getClipping());
			} finally {
				gc.dispose();
				image.dispose();
			}
		} finally {
			control.dispose();
		}
	}

	/**
	 * Even without a custom Composite bevel, SWT's inherited themed
	 * WS_EX_CLIENTEDGE print pass must respect PRF_CHECKVISIBLE.
	 */
	@Test
	public void test_hiddenThemedClientEdgeRespectsPRFCheckVisible() {
		Composite control = new Composite(shell, SWT.BORDER);
		try {
			control.setBounds(12, 12, 120, 68);
			shell.setSize(260, 180);
			shell.open();
			assertEquals(SWT.NONE, control.getBevelBorder());
			assertEquals(SWT.DEFAULT, control.getBorderRelief());
			assertTrue((OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE)
					& OS.WS_EX_CLIENTEDGE) != 0, "Native themed client edge required");
			Image image = new Image(display, 144, 80);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				gc.fillRectangle(image.getBounds());
				int sentinel = OS.GetPixel(gc.handle, 60, 0);
				var beforeClip = gc.getClipping();
				assertTrue(sentinel != -1);
				control.setVisible(false);
				assertFalse(OS.IsWindowVisible(control.handle));
				OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
						OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
				assertEquals(sentinel, OS.GetPixel(gc.handle, 60, 0),
						"Hidden default theme border must not modify print pixels");
				assertEquals(beforeClip, gc.getClipping(),
						"Hidden themed WM_PRINT must preserve caller clip");
				control.setVisible(true);
				assertTrue(OS.IsWindowVisible(control.handle));
				OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
						OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
				assertTrue(OS.GetPixel(gc.handle, 60, 0) != sentinel,
						"Visible native themed border must still be printed");
			} finally {
				gc.dispose();
				image.dispose();
			}
		} finally {
			control.dispose();
		}
	}

	/**
	 * The inherited Win32 themed WM_PRINT path must restore the caller's
	 * HDC clipping region for a visible, ordinarily bordered control. The
	 * old ExcludeClipRect implementation removed the center clip permanently.
	 */
	@Test
	public void test_visibleThemedClientEdgeRestoresCallerHdcClip() {
		Composite control = new Composite(shell, SWT.BORDER);
		try {
			control.setBounds(12, 12, 120, 68);
			shell.setSize(260, 180);
			shell.open();
			assertEquals(SWT.NONE, control.getBevelBorder());
			assertEquals(SWT.DEFAULT, control.getBorderRelief());
			assertTrue(OS.IsWindowVisible(control.handle));
			assertTrue((OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE)
					& OS.WS_EX_CLIENTEDGE) != 0);
			Image image = new Image(display, 144, 80);
			GC gc = new GC(image);
			Region before = new Region(display);
			Region after = new Region(display);
			try {
				gc.getClipping(before);
				assertTrue(before.contains(60, 40), "Caller center is initially clipped in");
				var originalClip = gc.getClipping();
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				gc.fillRectangle(image.getBounds());
				int sentinel = OS.GetPixel(gc.handle, 60, 0);
				assertTrue(sentinel != -1);
				OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
						OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
				gc.getClipping(after);
				assertTrue(after.contains(60, 40),
						"Native themed frame must not exclude caller's client clip");
				assertEquals(originalClip, gc.getClipping());
				assertTrue(OS.GetPixel(gc.handle, 60, 0) != sentinel,
						"Visible themed non-client border must still print");
			} finally {
				after.dispose();
				before.dispose();
				gc.dispose();
				image.dispose();
			}
		} finally {
			control.dispose();
		}
	}

	/**
	 * The same native non-client edge atom serves WM_NCPAINT and WM_PRINT.
	 * Zero/tiny HWND geometry must not expand its DrawEdge ring into the
	 * caller-owned client area or leave the print HDC clipped afterwards.
	 */
	@Test
	public void test_nativeReliefTinyFrameKeepsPrintDCUnchanged() {
		Composite control = new Composite(shell, SWT.BORDER);
		try {
			control.setBevelBorder(SWT.SHADOW_OUT);
			shell.setSize(240, 160);
			shell.open();
			Image image = new Image(display, 128, 96);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				for (int extent : new int[] {0, 1, 2, 3, 4}) {
					control.setSize(extent, extent);
					gc.fillRectangle(image.getBounds());
					int untouched = OS.GetPixel(gc.handle, 80, 60);
					var initialClip = gc.getClipping();
					assertTrue(untouched != -1);
					OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
							OS.PRF_NONCLIENT);
					assertEquals(initialClip, gc.getClipping(),
								"Tiny native bevel must restore caller HDC clip");
					assertEquals(untouched, OS.GetPixel(gc.handle, 80, 60),
								"Tiny HWND must not draw outside its frame");
				}
			} finally {
				gc.dispose();
				image.dispose();
			}
		} finally {
			control.dispose();
		}
	}


	/**
	 * The ordinary Win32 WS_EX_CLIENTEDGE theme renderer shares the same
	 * bounded native client exclusion as the Composite/Control bevel painters.
	 * Degenerate HWND sizes and the native print path must not mutate the
	 * caller's clipping state or paint outside the native HWND bounds.
	 */
	@Test
	public void test_nativeThemedTinyFramePrintKeepsCallerHdc() {
		Composite control = new Composite(shell, SWT.BORDER);
		try {
			shell.setSize(240, 160);
			shell.open();
			assertEquals(SWT.DEFAULT, control.getBorderRelief());
			assertEquals(SWT.NONE, control.getBevelBorder());
			assertTrue((OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE)
					& OS.WS_EX_CLIENTEDGE) != 0);
			Image image = new Image(display, 128, 96);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				for (int extent : new int[] {0, 1, 2, 3, 4, 8, 12}) {
					control.setSize(extent, extent);
					gc.fillRectangle(image.getBounds());
					int outsideBefore = OS.GetPixel(gc.handle, 80, 60);
					assertTrue(outsideBefore != -1);
					var originalClip = gc.getClipping();
					OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
							OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
					assertEquals(originalClip, gc.getClipping(),
							"Themed WM_PRINT must restore the caller's HDC clip");
					assertEquals(outsideBefore, OS.GetPixel(gc.handle, 80, 60),
							"Themed WM_PRINT must not spill beyond a tiny HWND");
				}
			} finally {
				gc.dispose();
				image.dispose();
			}
		} finally {
			control.dispose();
		}
	}


	/**
	 * Native GDI must report an empty caller clip, which all three original
	 * Win32 non-client painters must preserve. Verify pixels after restoring
	 * the offscreen image's full clipping rectangle.
	 */
	@Test
	public void test_nativeNullClipSkipsNonclientPaintAndPreservesCallerDC() {
		Composite themed = new Composite(shell, SWT.BORDER);
		Composite bevel = new Composite(shell, SWT.BORDER);
		Button etched = new Button(shell, SWT.PUSH);
		try {
			themed.setBounds(8, 8, 128, 72);
			bevel.setBounds(8, 8, 128, 72);
			etched.setBounds(8, 8, 128, 72);
			bevel.setBevelBorder(SWT.SHADOW_OUT);
			etched.setBorderRelief(SWT.SHADOW_ETCHED_IN);
			shell.setSize(260, 180);
			shell.open();
			for (Control control : new Control[] {themed, bevel, etched}) {
				assertTrue(OS.IsWindowVisible(control.handle));
				Image image = new Image(display, 160, 96);
				GC gc = new GC(image);
				try {
					gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
					gc.fillRectangle(image.getBounds());
					int topBefore = OS.GetPixel(gc.handle, 64, 0);
					int clientBefore = OS.GetPixel(gc.handle, 64, 36);
					assertTrue(topBefore != -1 && clientBefore != -1);
					gc.setClipping(0, 0, 0, 0);
					var emptyBefore = gc.getClipping();
					assertEquals(OS.NULLREGION, OS.GetClipBox(gc.handle, new RECT()),
							"Fixture HDC must have no drawable clip");
					OS.SendMessage(control.handle, OS.WM_PRINT, gc.handle,
							OS.PRF_NONCLIENT | OS.PRF_CHECKVISIBLE);
					assertEquals(OS.NULLREGION, OS.GetClipBox(gc.handle, new RECT()),
							"WM_PRINT must preserve the empty native GDI clip");
					assertEquals(emptyBefore, gc.getClipping(),
							"WM_PRINT must restore caller-owned clipping");
					gc.setClipping(image.getBounds());
					assertEquals(topBefore, OS.GetPixel(gc.handle, 64, 0),
							"Non-client print must not change pixels under NULLREGION");
					assertEquals(clientBefore, OS.GetPixel(gc.handle, 64, 36),
							"Native print must not change client pixels under NULLREGION");
				} finally {
					gc.dispose();
					image.dispose();
				}
			}
		} finally {
			etched.dispose();
			bevel.dispose();
			themed.dispose();
		}
	}


	/**
	 * DefWindowProc(WM_PRINT, PRF_CLIENT) synchronously dispatches
	 * WM_PRINTCLIENT. The SWT Canvas paint listener disposes the receiver
	 * inside that nested callback, before Widget's themed frame continuation.
	 * The original native result path must not dereference a disposed widget
	 * or leave the caller's offscreen HDC clipped after this reentrant return.
	 */
	@Test
	public void test_themedWMPrintSurvivesCanvasDisposalDuringPrintClient() {
		Canvas canvas = new Canvas(shell, SWT.BORDER);
		try {
			canvas.setBounds(10, 10, 128, 72);
			shell.setSize(260, 180);
			shell.open();
			assertTrue((OS.GetWindowLong(canvas.handle, OS.GWL_EXSTYLE)
					& OS.WS_EX_CLIENTEDGE) != 0, "Themed client edge is required");
			Image image = new Image(display, 164, 100);
			GC gc = new GC(image);
			try {
				gc.setBackground(display.getSystemColor(SWT.COLOR_MAGENTA));
				gc.fillRectangle(image.getBounds());
				int outsideBefore = OS.GetPixel(gc.handle, 148, 90);
				assertTrue(outsideBefore != -1);
				var clippingBefore = gc.getClipping();
				int[] paintCount = {0};
				GC[] eventGC = {null};
				canvas.addPaintListener(event -> {
					paintCount[0]++;
					eventGC[0] = event.gc;
					canvas.dispose();
				});
				long hwnd = canvas.handle;
				assertTrue(OS.IsWindowVisible(hwnd));
				OS.SendMessage(hwnd, OS.WM_PRINT, gc.handle,
						OS.PRF_NONCLIENT | OS.PRF_CLIENT | OS.PRF_CHECKVISIBLE);
				assertEquals(1, paintCount[0],
						"WM_PRINTCLIENT must reenter the SWT Paint listener exactly once");
				assertTrue(canvas.isDisposed(),
						"The Canvas must have been disposed inside nested WM_PRINTCLIENT");
				assertNotNull(eventGC[0], "WM_PRINTCLIENT must supply a temporary SWT Paint GC");
				assertTrue(eventGC[0].isDisposed(), "WM_PRINTCLIENT must dispose the event GC after callback");
				assertEquals(clippingBefore, gc.getClipping(),
						"WM_PRINT reentry must restore the caller-owned HDC clip");
				assertEquals(outsideBefore, OS.GetPixel(gc.handle, 148, 90),
						"Reentrant WM_PRINT must not paint beyond the native window");
			} finally {
				gc.dispose();
				image.dispose();
			}
		} finally {
			if (!canvas.isDisposed()) canvas.dispose();
		}
	}

	/**
	 * The default themed WM_NCPAINT Canvas frame uses the same independent
	 * X/Y native client exclusion as WM_PRINT and the explicit native bevel.
	 * A non-client redraw must preserve the center of the drawable client,
	 * including after transitions through degenerate native frame sizes.
	 */
	@Test
	public void test_nativeDefaultThemedWmNcPaintPreservesCanvasClient() {
		Canvas canvas = new Canvas(shell, SWT.BORDER);
		try {
			canvas.setBounds(10, 10, 96, 72);
			shell.setSize(260, 180);
			shell.open();
			assertEquals(SWT.DEFAULT, canvas.getBorderRelief());
			assertEquals(SWT.NONE, canvas.getBevelBorder());
			assertTrue((OS.GetWindowLong(canvas.handle, OS.GWL_EXSTYLE)
					& OS.WS_EX_CLIENTEDGE) != 0);
			for (int extent : new int[] {0, 1, 2, 3, 4, 8, 12, 72}) {
				canvas.setSize(extent, extent);
				long hwnd = canvas.handle;
				RECT rect = new RECT();
				assertTrue(OS.GetWindowRect(hwnd, rect));
				int width = rect.right - rect.left;
				int height = rect.bottom - rect.top;
				if (width > 20 && height > 20) {
					int x = width / 2, y = height / 2;
					long beforeDC = OS.GetWindowDC(hwnd);
					assertTrue(beforeDC != 0, "Visible Canvas must have a window DC");
					int before;
					try {
						before = OS.GetPixel(beforeDC, x, y);
						assertTrue(before != -1, "Canvas client pixel must be readable");
					} finally {
						OS.ReleaseDC(hwnd, beforeDC);
					}
					OS.SendMessage(hwnd, OS.WM_NCPAINT, 1, 0);
					long afterDC = OS.GetWindowDC(hwnd);
					assertTrue(afterDC != 0, "Canvas window DC must remain available");
					try {
						assertEquals(before, OS.GetPixel(afterDC, x, y),
								"Non-client paint must not redraw the center client pixel");
					} finally {
						OS.ReleaseDC(hwnd, afterDC);
					}
				} else {
					OS.SendMessage(hwnd, OS.WM_NCPAINT, 1, 0);
				}
				assertFalse(canvas.isDisposed());
			}
		} finally {
			canvas.dispose();
		}
	}

	private static boolean isComposited(Control control) {
		return (OS.GetWindowLong(control.handle, OS.GWL_EXSTYLE) & OS.WS_EX_COMPOSITED) != 0;
	}

	/**
	 * A canvas that prints itself must use a font scaled for its own zoom. The
	 * device zoom is not a valid substitute: with monitor-specific scaling it
	 * reflects the zoom of the shell whose monitor scaling has changed most
	 * recently, which is a different one as soon as the shells of an application
	 * are spread over monitors with different scale factors.
	 */
	@Test
	public void test_printClientUsesFontOfControlZoom() {
		Shell shell = new Shell(display);
		int deviceZoom = DPIUtil.getNativeDeviceZoom();
		try {
			Canvas canvas = new Canvas(shell, SWT.NONE);
			canvas.setSize(100, 50);
			FontData[] printedFontData = new FontData[1];
			canvas.addPaintListener(event -> printedFontData[0] = event.gc.getFont().getFontData()[0]);
			FontData expectedFontData = canvas.getFont().getFontData()[0];

			Image image = new Image(display, canvas.getSize().x, canvas.getSize().y);
			GC gc = new GC(image);
			try {
				// let the device zoom deviate from the zoom of the canvas, as it does
				// when another shell resides on a monitor with a different scale factor
				DPIUtil.setDeviceZoom(deviceZoom * 2);
				OS.SendMessage(canvas.handle, OS.WM_PRINT, gc.handle, OS.PRF_CLIENT);
			} finally {
				DPIUtil.setDeviceZoom(deviceZoom);
				gc.dispose();
				image.dispose();
			}

			assertNotNull(printedFontData[0], "canvas has not been painted on WM_PRINT");
			assertEquals(expectedFontData.getHeight(), printedFontData[0].getHeight(),
					"printed canvas must use the font for the zoom of the canvas");
		} finally {
			shell.dispose();
		}
	}

}
