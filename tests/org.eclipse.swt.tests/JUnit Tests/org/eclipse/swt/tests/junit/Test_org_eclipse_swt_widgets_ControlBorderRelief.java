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
package org.eclipse.swt.tests.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Objects;

import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.List;
import org.eclipse.swt.widgets.Scrollable;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Platform-neutral argument contract of {@link Control#setBorderRelief(int)}
 * and its alias {@link Control#setBorderStyle(int)}.
 *
 * Every value outside SWT.DEFAULT, SHADOW_NONE, SHADOW_IN, SHADOW_OUT,
 * SHADOW_ETCHED_IN and SHADOW_ETCHED_OUT is refused with
 * IllegalArgumentException, and a refused call changes nothing: not the relief,
 * not the constructor style bits returned by getStyle(), not the border width,
 * bounds or client area. This holds both before and after an explicit relief
 * was accepted. A platform or peer that refuses an explicit relief with
 * ERROR_NOT_IMPLEMENTED is checked in its default state only.
 */
public class Test_org_eclipse_swt_widgets_ControlBorderRelief {

	private static final int[] INVALID = {
			SWT.NONE, 1, 2, SWT.BORDER,
			SWT.SHADOW_IN | SWT.SHADOW_OUT,
			SWT.SHADOW_ETCHED_IN | SWT.SHADOW_NONE,
			SWT.SHADOW_IN | SWT.BORDER,
			-2, Integer.MIN_VALUE, Integer.MAX_VALUE
	};

	private Display display;
	private Shell shell;

	@BeforeEach
	public void setUp() {
		display = Display.getDefault();
		shell = new Shell(display);
		shell.setSize(400, 300);
	}

	@AfterEach
	public void tearDown() {
		shell.dispose();
	}

	@Test
	public void test_invalidReliefRefusedWithoutChangingState() {
		Control[] controls = {
				new Composite(shell, SWT.BORDER),
				new Composite(shell, SWT.NONE),
				new Canvas(shell, SWT.BORDER),
				new Button(shell, SWT.PUSH),
				new Label(shell, SWT.NONE),
				new Text(shell, SWT.SINGLE | SWT.BORDER),
				new List(shell, SWT.BORDER),
				shell
		};
		int y = 4;
		for (Control control : controls) {
			if (control != shell) {
				control.setBounds(4, y, 160, 28);
				y += 32;
			}
		}
		shell.open();
		for (Control control : controls) {
			assertEquals(SWT.DEFAULT, control.getBorderRelief(), name(control));
			assertInvalidRefused(control);
			boolean explicit;
			try {
				control.setBorderRelief(SWT.SHADOW_IN);
				explicit = true;
			} catch (SWTError notImplemented) {
				assertEquals(SWT.ERROR_NOT_IMPLEMENTED, notImplemented.code, name(control));
				assertEquals(SWT.DEFAULT, control.getBorderRelief(), name(control));
				explicit = false;
			}
			if (explicit) {
				assertEquals(SWT.SHADOW_IN, control.getBorderRelief(), name(control));
				assertInvalidRefused(control);
				control.setBorderRelief(SWT.DEFAULT);
				assertEquals(SWT.DEFAULT, control.getBorderRelief(), name(control));
			}
		}
	}

	private static void assertInvalidRefused(Control control) {
		State before = new State(control);
		for (int value : INVALID) {
			String detail = name(control) + " value " + value;
			assertThrows(IllegalArgumentException.class, () -> control.setBorderRelief(value),
					detail + ": setBorderRelief");
			assertEquals(before, new State(control), detail + ": state after setBorderRelief");
			assertThrows(IllegalArgumentException.class, () -> control.setBorderStyle(value),
					detail + ": setBorderStyle");
			assertEquals(before, new State(control), detail + ": state after setBorderStyle");
		}
	}

	private static String name(Control control) {
		return control.getClass().getSimpleName() + " style 0x" + Integer.toHexString(control.getStyle());
	}

	/** Observable state that a refused relief argument must leave unchanged. */
	private static final class State {
		final int relief;
		final int borderStyle;
		final int style;
		final int borderWidth;
		final Rectangle bounds;
		final Rectangle clientArea;

		State(Control control) {
			relief = control.getBorderRelief();
			borderStyle = control.getBorderStyle();
			style = control.getStyle();
			borderWidth = control.getBorderWidth();
			bounds = control.getBounds();
			clientArea = control instanceof Scrollable scrollable ? scrollable.getClientArea() : null;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof State that && relief == that.relief && borderStyle == that.borderStyle
					&& style == that.style && borderWidth == that.borderWidth
					&& bounds.equals(that.bounds) && Objects.equals(clientArea, that.clientArea);
		}

		@Override
		public int hashCode() {
			return Objects.hash(relief, borderStyle, style, borderWidth, bounds, clientArea);
		}

		@Override
		public String toString() {
			return "relief=" + relief + " borderStyle=" + borderStyle + " style=0x" + Integer.toHexString(style)
					+ " borderWidth=" + borderWidth + " bounds=" + bounds + " client=" + clientArea;
		}
	}
}
