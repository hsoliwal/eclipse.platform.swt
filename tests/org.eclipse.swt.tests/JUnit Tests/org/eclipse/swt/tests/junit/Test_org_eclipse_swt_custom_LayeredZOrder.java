/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.tests.junit;

import static org.junit.jupiter.api.Assertions.*;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.LayeredViewport;
import org.eclipse.swt.custom.LayeredViewport.Layer;
import org.eclipse.swt.custom.LayeredZOrder;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.Test;

/** SWT contract: complete Z permutations, minimal moves and preflight safety. */
public class Test_org_eclipse_swt_custom_LayeredZOrder {

    @Test
    public void fullPermutationKeepsLongestSubsequenceAndStableIds() {
        Display display = Display.getDefault();
        Shell shell = new Shell(display);
        shell.setLayout(new FillLayout());
        LayeredViewport view = new LayeredViewport(shell, SWT.NONE);
        try {
            Layer a = layer(view, "a"), b = layer(view, "b");
            Layer c = layer(view, "c"), d = layer(view, "d");
            long[] ids = {a.getId(), b.getId(), c.getId(), d.getId()};
            shell.setSize(260, 170);
            shell.open();
            drain(display);
            assertEquals(2, LayeredZOrder.reorder(view, b, d, a, c));
            assertArrayEquals(new Layer[] {b, d, a, c}, view.getLayers());
            assertSame(c, view.hitTest(12, 12), "topmost painted layer wins picking");
            assertEquals(0, LayeredZOrder.reorder(view, b, d, a, c));
            assertArrayEquals(ids, new long[] {a.getId(), b.getId(), c.getId(), d.getId()});
        } finally {
            shell.dispose();
        }
    }

    @Test
    public void rejectedPermutationNeverChangesExistingStack() {
        Display display = Display.getDefault();
        Shell shell = new Shell(display);
        shell.setLayout(new FillLayout());
        LayeredViewport a = new LayeredViewport(shell, SWT.NONE);
        LayeredViewport b = new LayeredViewport(shell, SWT.NONE);
        try {
            Layer first = layer(a, "first"), second = layer(a, "second");
            Layer foreign = layer(b, "foreign");
            Layer[] original = a.getLayers();
            assertThrows(RuntimeException.class, () -> LayeredZOrder.reorder(a, first));
            assertThrows(RuntimeException.class, () -> LayeredZOrder.reorder(a, first, first));
            assertThrows(RuntimeException.class, () -> LayeredZOrder.reorder(a, first, foreign));
            assertThrows(RuntimeException.class, () -> LayeredZOrder.reorder(a, first, null));
            assertThrows(RuntimeException.class, () -> LayeredZOrder.bringToFront(a, second, second));
            assertThrows(RuntimeException.class, () -> LayeredZOrder.bringToFront(a, foreign));
            assertArrayEquals(original, a.getLayers());
            foreign.remove();
            assertThrows(RuntimeException.class, () -> LayeredZOrder.bringToFront(a, foreign));
            assertArrayEquals(original, a.getLayers());
        } finally {
            shell.dispose();
        }
    }

    @Test
    public void pinnedRibbonAndTooltipAreRaisedExplicitlyWithoutMovingOtherLayers() {
        Display display = Display.getDefault();
        Shell shell = new Shell(display);
        shell.setLayout(new FillLayout());
        LayeredViewport view = new LayeredViewport(shell, SWT.NONE);
        try {
            Layer document = layer(view, "document");
            Layer ribbon = layer(view, "ribbon");
            Layer popover = layer(view, "popover");
            Layer diagnostics = layer(view, "diagnostics");
            ribbon.setPinned(SWT.HORIZONTAL | SWT.VERTICAL);
            popover.setPinned(SWT.HORIZONTAL | SWT.VERTICAL);
            assertEquals(1, LayeredZOrder.bringToFront(view, ribbon, popover));
            assertArrayEquals(new Layer[] {document, diagnostics, ribbon, popover}, view.getLayers());
            assertEquals(0, LayeredZOrder.bringToFront(view, ribbon, popover));
            assertEquals(2, LayeredZOrder.reorder(view, diagnostics, popover, document, ribbon));
            assertArrayEquals(new Layer[] {diagnostics, popover, document, ribbon}, view.getLayers());
        } finally {
            shell.dispose();
        }
    }

    @Test
    public void nestedBatchKeepsItsOwnerAndDoesNotForceAnIntermediateFlush() {
        Display display = Display.getDefault();
        Shell shell = new Shell(display);
        shell.setLayout(new FillLayout());
        LayeredViewport view = new LayeredViewport(shell, SWT.NONE);
        try {
            Layer a = layer(view, "a"), b = layer(view, "b"), c = layer(view, "c");
            view.beginUpdate();
            try {
                assertEquals(1, LayeredZOrder.reorder(view, b, a, c));
                assertArrayEquals(new Layer[] {b, a, c}, view.getLayers());
            } finally {
                view.endUpdate();
            }
            assertArrayEquals(new Layer[] {b, a, c}, view.getLayers());
        } finally {
            shell.dispose();
        }
    }

    private static Layer layer(LayeredViewport viewport, String name) {
        return viewport.addPaintLayer(name, 0, 0, 100, 70, (gc, context) -> { });
    }

    private static void drain(Display display) {
        while (!display.isDisposed() && display.readAndDispatch()) {
            // Deliver SWT paint/resize/OS events.
        }
    }
}
