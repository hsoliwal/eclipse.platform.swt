/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: EPL-2.0
 ******************************************************************************/
package org.eclipse.swt.custom;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.LayeredViewport.Layer;

/**
 * Applies a complete logical layer Z permutation with one outer viewport update.
 * Native image composition receives the final order rather than one intermediate
 * frame per moved layer. Child SWT Controls remain in their original OS-owned
 * stacking plane; their {@code moveAbove} operations are not an atomic OS frame.
 *
 * <p>All membership/uniqueness checks happen before mutation. Once updates begin,
 * SWT event or native backend failures can leave a partially changed logical
 * order; this method deliberately never tries a recursive GUI rollback.</p>
 *
 * <p>The planner retains a longest increasing subsequence of original Z ranks
 * and moves only the other layers, from the back towards a placed successor.
 * Thus a valid permutation needs exactly {@code N - LIS} {@code moveTo} calls,
 * with O(N log N) planning and packed-bit membership/keep masks.</p>
 */
public final class LayeredZOrder {
    private LayeredZOrder() { }

    /**
     * Sets the complete bottom-to-top order. No-op returns zero without a native
     * frame. Every target must be a distinct live layer belonging to this viewport.
     *
     * @return the number of logical moves (the minimum for this permutation)
     */
    public static int reorder(LayeredViewport viewport, Layer... bottomToTop) {
        if (viewport == null || bottomToTop == null) SWT.error(SWT.ERROR_NULL_ARGUMENT);
        Layer[] current = viewport.getLayers(); // also validates SWT UI-thread ownership
        int n = current.length;
        if (bottomToTop.length != n) SWT.error(SWT.ERROR_INVALID_ARGUMENT);
        if (n == 0) return 0;

        int words = (n >>> 6) + ((n & 63) == 0 ? 0 : 1);
        long[] seen = new long[words];
        int[] ranks = new int[n];
        boolean differs = false;
        for (int i = 0; i < n; i++) {
            Layer layer = bottomToTop[i];
            if (layer == null) SWT.error(SWT.ERROR_NULL_ARGUMENT);
            int old = layer.getZIndex();
            if (old < 0 || old >= n || current[old] != layer) SWT.error(SWT.ERROR_INVALID_ARGUMENT);
            long bit = 1L << (old & 63);
            if ((seen[old >>> 6] & bit) != 0) SWT.error(SWT.ERROR_INVALID_ARGUMENT);
            seen[old >>> 6] |= bit;
            ranks[i] = old;
            differs |= old != i;
        }
        if (!differs) return 0;

        int[] tails = new int[n];
        int[] predecessors = new int[n];
        int length = 0;
        for (int i = 0; i < n; i++) {
            int low = 0, high = length;
            while (low < high) {
                int mid = (low + high) >>> 1;
                if (ranks[tails[mid]] < ranks[i]) low = mid + 1;
                else high = mid;
            }
            predecessors[i] = low == 0 ? -1 : tails[low - 1];
            tails[low] = i;
            if (low == length) length++;
        }
        long[] keep = new long[words];
        for (int i = tails[length - 1]; i >= 0; i = predecessors[i]) {
            keep[i >>> 6] |= 1L << (i & 63);
        }

        int moved = 0;
        viewport.beginUpdate();
        try {
            Layer next = null;
            for (int i = n - 1; i >= 0; i--) {
                Layer layer = bottomToTop[i];
                if ((keep[i >>> 6] & (1L << (i & 63))) == 0) {
                    int source = layer.getZIndex();
                    int destination = next == null ? n - 1 : next.getZIndex();
                    if (next != null && source < destination) destination--;
                    if (source != destination) {
                        layer.moveTo(destination);
                        moved++;
                    }
                }
                next = layer;
            }
        } finally {
            if (!viewport.isDisposed()) viewport.endUpdate();
        }
        return moved;
    }

    /**
     * Raises selected layers in the stated bottom-to-top order; every other
     * layer keeps its relative Z rank. Explicitly include any tooltip that
     * must remain above the raised content. Empty selection is a no-op.
     *
     * @return the number of logical moves
     */
    public static int bringToFront(LayeredViewport viewport, Layer... selected) {
        if (viewport == null || selected == null) SWT.error(SWT.ERROR_NULL_ARGUMENT);
        Layer[] current = viewport.getLayers();
        if (selected.length > current.length) SWT.error(SWT.ERROR_INVALID_ARGUMENT);
        if (selected.length == 0) return 0;
        int n = current.length;
        long[] chosen = new long[(n >>> 6) + ((n & 63) == 0 ? 0 : 1)];
        for (Layer layer : selected) {
            if (layer == null) SWT.error(SWT.ERROR_NULL_ARGUMENT);
            int at = layer.getZIndex();
            if (at < 0 || at >= n || current[at] != layer) SWT.error(SWT.ERROR_INVALID_ARGUMENT);
            long bit = 1L << (at & 63);
            if ((chosen[at >>> 6] & bit) != 0) SWT.error(SWT.ERROR_INVALID_ARGUMENT);
            chosen[at >>> 6] |= bit;
        }
        Layer[] desired = new Layer[n];
        int at = 0;
        for (int i = 0; i < n; i++) {
            if ((chosen[i >>> 6] & (1L << (i & 63))) == 0) desired[at++] = current[i];
        }
        for (Layer layer : selected) desired[at++] = layer;
        return reorder(viewport, desired);
    }
}
