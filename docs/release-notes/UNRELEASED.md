# SWT (hsoliwal/eclipse.platform.swt fork): unreleased changes

> **Unreleased draft. This is not a release.** No tag, release name, update
> site or date has been chosen (see "Open before release"). The known release
> blockers are listed first, under "Read this first".
>
> - Checked against `master` at `ef7c8e2a4259` (merge of #651, 2026-12-04).
> - Itemises the pull requests from #596 to #655 that reached `master`
>   (merged 2026-11-25 to 2026-12-04). Earlier fork changes are described by
>   area, not itemised. #612 reached `master` through #611, and #617 and #618
>   through #616: they were merged into those pull requests' branches first.
>   #597 was closed without merging. #534 is open and not covered. The draft
>   #640 was closed without merging on 2026-12-04; #655 carries its three
>   restored upstream changes. #641, listed here before as a held draft, was
>   merged on 2026-12-01 (see "Changes in #641 to #655").
> - GitHub counts 624 merged pull requests in this fork (2026-10-03 to
>   2026-12-04). 561 of them were merged into `master`; the others were merged
>   into other branches, and not all of those reached `master` (for example
>   #579; see #604).
> - Measured numbers are copied from the pull request named next to them.
>   Unless a line says otherwise, they come from the author's local runs or from
>   CI probes run in hsoliwal/nebula. They are not benchmarks from this
>   repository's CI.

## Read this first

- **The committed native libraries do not match the Java code.**
  - `Library.java` (`MINOR_VERSION = 976`, `REVISION = 18`) and
    `make_common.mak` expect native revision `4976r18` since the merge of
    upstream `45fd627736` (see "Merge of upstream through `45fd627736`").
    Before that merge the fork expected `4975r24` (`969ea2ba5c`, 2026-11-15),
    which was never committed either; older notes below still name it.
  - The eight built fragments contain only `4975r19` and upstream's `4976r17`
    libraries. The `4976r17` libraries are upstream's Git LFS objects, so they
    cannot contain the native functions this fork added (for example in the
    GTK and win32 `os_custom.c`).
  - A build without `-Dnative=<ws.os.arch>` therefore packages libraries that
    this Java code does not load. Natives must be rebuilt for every platform.
  - #644 added twelve GTK native functions for `GLCanvas` (in `os.c`,
    `gtk3.c` and `gtk4.c`), so the rebuild must include them. #649
    reports that the seven GTK3 `4975r24` libraries compiled and linked in the
    author's local build of its base `10af78f6`, which predates #644; no
    rebuilt library is committed.
- **Some upstream 4.42 changes were lost in fork merges.** The upstream base
  contains them. #637 to #639 restored 13 of them, #644 restored `GLCanvas`
  with `GtkGLArea` on Wayland and GTK4 (`60e34a5bef`), and #655 restored three
  more (`e2d1f88c37`, `6e0937b7db`, `e199091e2d`). None of these restorations
  has a hosted test run (see "Restored upstream 4.42 changes" and "Changes in
  #641 to #655"). Every upstream change that these notes listed as missing is
  now on `master`; further candidates are unverified (see "Known
  limitations").
- **GitHub Actions has not run in this repository since 2026-11-15.** The last
  run on `master` (SWT Matrix Build 43729881492) executed no desktop test, and
  229 pull requests have been merged into `master` since (2026-12-04). No
  Windows, macOS, GTK4 or Wayland test has run on a recent `master` in CI.
  See "Test status".
- **Default behaviour changed.** On Windows, `Table`, `Tree`, `List`, `Combo`,
  `Text`, `CoolBar`, `ExpandBar` and `Composite` run in viewport mode by
  default. So do `CTabFolder` and `StyledText` on every platform, and `List` on
  GTK3. `-Dswt.widget.mode=original` selects the upstream code paths for these
  widgets. See "Each widget is its own viewport".
- **Differences from upstream that applications can see:**
  - `GC` and `FontMetrics` are `sealed` instead of `final`.
  - Native fragments are wired by an OSGi capability instead of `p2.inf`.
  - `org.eclipse.swt` imports `javax.management`.
  - New event type numbers 57 to 59.
  - Some new public API exists only on Windows, and some has no `@since` tag.

  See "Other changes visible to applications" and "New public API".
- **Many merged pull requests describe themselves as unqualified.** 69 merged
  pull requests (64 of them into `master`) have "Draft" or "Hold" in their
  title (2026-12-04). Their descriptions list native Windows, pixel,
  `-Xcheck:jni` or performance gates as not run. `docs/RELEASE_PREPARATION.md`
  states "RELEASE HOLD — native execution and qualification required".

## Open before release

These are owner decisions. These notes do not decide them.

- **Native rebuild.** Rebuild the natives of every built platform from this
  source at revision `4976r18`, including the GTK `GLCanvas` functions of
  #644. Upstream's next native build can also be named `4976r18` with different
  content; raise the fork's revision again if both could share a library cache. This needs the per-OS CI. Whether to remove the `4975r19` copies is
  part of the same decision.
- **CI of record.** Re-enable GitHub Actions for this repository, or name
  another CI whose results count for a release.
- **Release name, update site and versions.** The fork keeps the
  `org.eclipse.swt` bundle and module names, the "Eclipse.org" vendor and
  version 3.138.0. Upstream has raised the minor version by one per release
  (4.41 is 3.135.0, the 4.42 stream is 3.136.0), so a later upstream release can
  carry 3.137 or 3.138 with different content.
- **Viewport mode as the default.** Keep it as the default (Windows widgets
  listed above, `CTabFolder` and `StyledText` everywhere, GTK3 `List`), or ship
  with `original` as the default.
- **`@since` rule.** Fork API is tagged `@since 3.136` and `@since 3.137`
  although the fork never released those versions; its first release would be
  3.138 or later.
- **Untagged and Windows-only public API.** Publish it (add `@since`, implement
  it on every platform) or restrict it (`@noreference` or non-public). The list
  is under "New public API".
- **Upstream changes.** #637 to #639, #644 and #655 restored 17 upstream
  4.42 changes, none of them tested on hosted CI. Review the further
  candidates under "Known limitations", or confirm for each that a fork
  implementation supersedes it.
  Separately, upstream `master` has 73 commits that the fork does not have yet
  (on 2026-12-04), including 4.42 RC1.
- **OSGi wiring.** Keep the capability-based fragment wiring, which comes from
  an upstream commit that upstream `master` does not contain (`27956de355`), or
  return to `p2.inf`.
- **Event type numbers** 57 to 59, which a future upstream event type could
  also take.
- **Fragment folders that are not built** and carry older or no libraries:
  FreeBSD, Solaris, GTK on Windows and loongarch64.
- **Licensing presentation.** See "Licensing facts". No decision is recorded
  here.
- **Public documents (done).** #631 and #632 replaced the links to pages that
  are not public; #632 reports that no such link remains in the tree.

## What the fork is based on

- **Upstream base:** eclipse-platform/eclipse.platform.swt `master` at
  `33f096091f3c` (2026-11-17), which is integration build tag
  `I20261117-2300` of the Eclipse 4.42 stream, with SWT 3.136.0.
  - It lies between 4.42 M3 (`a67dc32d54`) and 4.42 RC1 (`16080ee4c2`). RC1
    and RC2 are the same commit.
  - The last upstream release is 4.41 (tag `R4_41`, SWT 3.135.0). Upstream has
    no `R4_42` tag yet (checked 2026-12-04).
- **Divergence:** on 2026-12-04, GitHub's compare shows the fork 3,891 commits
  ahead of upstream `master` and 73 behind (upstream `master` at
  `0477193cad`). The 73 include the two commits that make up 4.42 RC1. (On
  2026-11-30 it was 3,823 ahead and 30 behind.)
- **Requirements:** the fork keeps the `org.eclipse.swt` bundle and module
  names, the `org.eclipse.swt.*` packages and `JavaSE-21` as minimum Java.

## Versions

| Bundle | Upstream base | Fork `master` |
|---|---|---|
| `org.eclipse.swt` | 3.136.0 | **3.138.0** |
| Built native fragments (Windows x86_64/aarch64, macOS x86_64/aarch64, Linux GTK x86_64/aarch64/ppc64le/riscv64) | 3.136.0 | **3.138.0** |
| `org.eclipse.swt.maya` (new, optional, Windows x86_64) | none | 3.137.0 (no `.qualifier`) |
| `org.eclipse.swt.svg` | 3.133.200 | 3.133.200 |
| `org.eclipse.swt.tools` | 3.112.200 | 3.112.200 |

- The two minor bumps came with new API. Their commits are titled "bump minor
  for logical ScrolledComposite API" (`86340da715`, to 3.137) and "bump minor
  for expanded TreeItem API" (`3f9d0c8928`, to 3.138).
- Fragment folders that `binaries/pom.xml` does not build:
  `gtk.linux.loongarch64` (3.135.0, as upstream), and the new folders
  `gtk.freebsd.aarch64`, `gtk.freebsd.x86_64`, `gtk.win32.x86_64` (3.138.0)
  and `gtk.solaris.x86_64` (3.135.0).

## Each widget is its own viewport

In viewport mode, a widget keeps its native rows and paint work bounded by what
is on screen, inside the original widget class. Item objects are created on
demand and stay while the application holds them or they carry listeners or
data. Exceptions: a VIRTUAL `Table` without a `VirtualPageSource` keeps the
facades it filled pinned (#600), and the Windows `Table`'s type-ahead and column
autosize scan every row (class comment of `TableViewport`). The fork's widgets
also follow these rules:

- no wrapper control, extra `Canvas` or scrolled control is added;
- `SWT.VIRTUAL` is never forced on a widget;
- `SWT.SetData` is sent only to widgets the application created with
  `SWT.VIRTUAL`. #596 made the GTK VIRTUAL `List` send the `SetData` its
  documentation already promised.

Two additions are separate from this: `LayeredViewport` is a new widget that an
application creates on purpose; it does not wrap existing widgets.
`VirtualPageSource` applies only when an application attaches it to a VIRTUAL
`Table` or `Tree`.

**Example, the Windows `Table`** (class comment of `TableViewport`):

- A plain (not `SWT.VIRTUAL`) Table keeps the plain contract: the application
  creates the items, `SetData` is never sent, and native type-ahead finds rows
  by their text.
- The native ListView runs in owner-data mode and asks only for the rows it
  paints.
- Row state lives in lanes owned by the table. A `TableItem` is created on
  demand and stays the same object while the application holds it, or while it
  carries listeners or data.

### Which widgets read the mode switch

| Platform | Widget classes in viewport mode by default |
|---|---|
| Windows | `Table`, `Tree`, `List`, `Combo`, `Text`, `CoolBar`, `ExpandBar`, `Composite` |
| All platforms | `CTabFolder`, `StyledText` |
| GTK3 (not GTK4) | `List`: fixed-height column with a width lane (#601) |
| macOS | only `CTabFolder` and `StyledText` |

On Windows, `Composite` viewport mode keeps the logical bounds of a child
control that lies outside the coordinate range Windows allows for child windows
(class comment of `ViewportPlane`).

### Mode switches and their defaults

Each switch is a system property. Set it at JVM start. `swt.widget.mode*` in
the widget classes listed above, `swt.visibility.*`, `swt.layout.skipNoop`,
`swt.win32.nativeRegionBatch*`, `swt.gpu`, `swt.drawn.renderThread` and
`swt.layerblend.native` are read once, when the class that uses them is
initialised. The exceptions:

- `org.eclipse.swt.custom.StyledText.content` is read for each `StyledText`
  when it creates its default content;
- the three GTK3 switches are read and cached per widget, when the widget
  first needs them;
- the Maya mode (`maya` or `gpu`) is read when each canvas or composite is
  created.

| Property | Default | Effect |
|---|---|---|
| `swt.widget.mode` | unset, which means `viewport` | `original` selects the upstream code paths in every widget class listed above. `custom`, `maya` (also spelled `m3` or `skia`) and `gpu` are accepted by the classes that implement them: on Windows `Table`, `Tree` and `List`, and, through the Maya backend, `Canvas` and self-painting `Composite` subclasses (`maya`, `gpu`). A class that does not implement the requested mode falls back to viewport mode if it has one, otherwise to `original`. A value that names no mode is ignored with a log message and treated as `viewport`, with the same fallback. |
| `swt.widget.mode.<SimpleClassName>` | unset | The same values for one widget class, for example `-Dswt.widget.mode.Table=original`. Overrides the global property; an invalid per-class value does not fall back to the global one. It is read only for the classes listed above and, for `maya` and `gpu`, for `Canvas` and self-painting `Composite` subclasses, where the most derived class with its own property decides. |
| `swt.visibility.gate` (Windows) | on, unless `swt.widget.mode=original` | `false` restores the stock paths of the visibility gate (class comment of `EffectiveVisibility`) |
| `swt.visibility.occlusion` (Windows) | on when the gate is on | `false` turns off only the occlusion tracker |
| `swt.layout.skipNoop` (Windows) | on, unless `swt.widget.mode=original` | `false` calls `SetWindowPos` even when the bounds do not change, as stock SWT does |
| `swt.win32.nativeRegionBatch` (Windows) | `false` | `true` uses native region batching. With libraries that lack the native entry it falls back to the Java path, unless `swt.win32.nativeRegionBatch.required=true` |
| `swt.gpu` (Windows) | unset (off) | `gdi` or `retained` turns on retained paint planes beneath `GC`; `maya` (also `m3`, `skia`) also uses the Maya renderer. Only the Windows Display installs the hook; on GTK and Cocoa the stock behaviour stays (class comment of `RetainedPlanes`) |
| `swt.drawn.renderThread` (Windows) | `false` | `true` draws the frames of the drawn modes (`custom`, `maya`, `gpu`) of `Table`, `Tree` and `List` on the Display's render thread |
| `swt.layerblend.native` | `false` | `true` loads the optional `swt-layerblend` native library for layer blending; without it, the Java path is used |
| `org.eclipse.swt.custom.StyledText.content` | unset | In viewport mode, `StyledText` installs a paged content model by default; `gap` restores the gap-buffer `DefaultContent` |
| `org.eclipse.swt.internal.gtk.virtualTableBoundedView` (GTK3) | `false` | `true` attaches only the visible rows plus overscan of a VIRTUAL `Table` to the GtkTreeView (#603). Since #650, only rows on screen of a mapped table get `SetData`, with or without a `VirtualPageSource`; overscan rows do not |
| `org.eclipse.swt.internal.gtk.virtualHorizontalViewport` (GTK3) | `false` | `true` adds a horizontal bounded view; it applies only together with the bounded view |
| `org.eclipse.swt.internal.gtk.virtualTreeLogicalNativeModel` (GTK3) | `false` | `true` gives a VIRTUAL `Tree` a logical native model; such a tree gets no `VirtualPageSource` host (#603) |

**Fork changes without a switch.** The GTK `Table` and `Tree` do not read the
mode switch, so the changes of #596, #599 and #624 to them apply in every mode.
The GTK `List` changes of #596 (`EmptinessChanged`, VIRTUAL `SetData`) also do;
only #601's measured column follows `swt.widget.mode.List`. A VIRTUAL GTK3
`Table` always uses the fork's count-only native model; the bounded view above
only narrows what is attached to the GtkTreeView.

## New public API

All of the following is new compared with upstream. The `@since` value is the
one on `master`. Windows, GTK and Cocoa all have each item unless the line says
otherwise.

| `@since` | API |
|---|---|
| 3.136 | Part visibility: `Control.addPartVisibilityListener`, `removePartVisibilityListener`, `isPartVisible`, `setPartHidden`, `getPartHidden`; `PartVisibilityListener`, `PartVisibilityAdapter`, `PartVisibilityEvent`; `SWT.PartVisible` (57), `SWT.PartHidden` (58) |
| 3.136 | Visible-row window: `Scrollable.addViewportListener`, `removeViewportListener`; `ViewportListener`, `ViewportEvent`; `SWT.Viewport` (59) |
| 3.136 | Dispatch priorities: `Synchronizer.INPUT`, `LAYOUT`, `DEFAULT`, `MODEL`, `IDLE`; `Synchronizer.asyncExec(Object, Runnable)`, `asyncExec(int, Object, Runnable)`, `addFrameListener`, `removeFrameListener`, `requestFrame`, `getFrameGeneration`; `FrameListener`; `Display.asyncExec(Object, Runnable)`, `Display.asyncExec(int, Object, Runnable)` |
| 3.136 | `Tree.expandAll`, `collapseAll`, `expandToLevel(int)`, `collapseToLevel(int)`, `expandToLevel(TreeItem, int)`, `collapseToLevel(TreeItem, int)`, `expandSelection`, `expandSelectionToLevel`, `collapseSelection`, `collapseSelectionToLevel`, `Tree.ALL_LEVELS` |
| 3.137 | `Control.beginBatch(int)`, `endBatch(int)`, `runBatch(int, Runnable, Runnable)`; `SWT.PLANE_MAIN`, `PLANE_VIEWPORT`, `PLANE_SCROLLBARS` |
| 3.137 | `ScrolledComposite.setLogicalContentSize(int, int)`, `getLogicalContentSize()`, `clearLogicalContentSize()` |
| 3.137 | VIRTUAL `List`: `List.setItemCount(int)`, `clear(int)`, `clearAll()` |
| 3.137 | `VirtualPageSource`: fetches the rows of a VIRTUAL `Table` or `Tree` in blocks on worker threads and shows placeholders until a block arrives. The win32 and GTK `Table` and `Tree` host it (GTK since #596 and #599); without a host, it uses `SetData` and `clear` |
| 3.137 | `org.eclipse.swt.awt.Java2DCanvas`: a `Canvas` that paints Java2D content into a raster bounded by the client size. `setLogicalContentSize(int, int)`, `setLogicalContentSize(Point)`, `getLogicalContentSize()`, `setViewportOrigin(int, int)` |
| 3.137 | `Tree.m3Splice(int, int, int)`, `TreeItem.m3Splice(int, int, int)`. **Windows only** |
| 3.138 | Raster layers on `Canvas` (19 methods): `addLayer(ImageData)`, `removeLayer`, `removeAllLayers`, `getLayerIds`, `setLayerImage`, `setLayerZOrder` / `getLayerZOrder`, `setLayerOpacity` / `getLayerOpacity`, `setLayerVisible` / `getLayerVisible`, `setLayerInputEnabled` / `getLayerInputEnabled`, `setLayerLocation`, `setLayerTransform` / `getLayerTransform`, `setLayerClip`, `setLayerMask`, `getLayerAtPoint` |
| 3.138 | `Tree.getExpandedItems()`, `setExpandedItems(TreeItem[])` |
| 3.138 | `Display.getPlatformCapabilities()`, `PlatformCapabilities` |
| 3.138 | `Java2DCanvas.getScrollReuse()`, `setScrollReuse(boolean)` |

New public API on `master` without a fitting `@since` tag, and without a
restriction tag:

- **Border relief:** `Control.getBorderRelief`, `setBorderRelief`,
  `getBorderStyle`, `setBorderStyle`; `Composite.getBevelBorder`,
  `setBevelBorder`.
- **`FileDialog.setFilterForcePath(boolean)`.**
- **High-resolution scroll deltas:** the fields `Event.scrollingDeltaY`,
  `MouseEvent.scrollingDeltaY` and `GestureEvent.scrollingDeltaY`.
- **New public classes in `org.eclipse.swt.custom`:** `LayeredViewport` (a
  `Canvas` subclass for layered content), `LayeredRibbon`,
  `LayeredPageDeck`, `LayeredSlidePanel` and `LayeredTransitions`. Recent
  additions to them: `LayeredViewport.addExclusiveControlLayer` (#609),
  `LayeredTransitions.fadeTo` (two overloads, #613), and
  `LayeredViewport.LayerGroup.setNative(boolean)` and `isNative()` (#623).
- **More new public classes in `org.eclipse.swt.custom` (2026-12-04):**
  `LayeredZOrder` (#654, static `reorder` and `bringToFront` for
  `LayeredViewport` layers) and `GameViewportInput` with its nested
  `Listener` interface (#651). See "Changes in #641 to #655".
- **`org.eclipse.swt.graphics.BorderPainter`.**
- **Windows only:** `org.eclipse.swt.widgets.StyleProcessor` (no `@since`) and
  `Button.getStyles()`, which carries `@since 3.131`, a version older than the
  upstream base. #636 replaced its placeholder Javadoc ("test") with a
  description of the returned list.

## Other changes visible to applications

- **`GC` and `FontMetrics` are no longer `final`.** They are `sealed` and
  permit only `GCExtension` and `FontMetricsExtension`, which are `final`.
  - Applications still cannot subclass them.
  - Code that checks `Modifier.isFinal` sees a difference.
  - With the optional Maya drawing mode on Windows, a paint listener can
    receive a `GCExtension`, so `getClass() == GC.class` is false there.
- **Native fragments are wired by an OSGi capability.**
  - The `META-INF/p2.inf` files of `org.eclipse.swt`, `org.eclipse.swt.svg` and
    the OLE example were removed.
  - `org.eclipse.swt` declares
    `Require-Capability: eclipse.swt; filter:="(&(implementation=native)(version=3.135.100))"; cardinality:=multiple`,
    and each of the eight built fragments provides
    `eclipse.swt;implementation="native";version:Version="3.135.100"`.
  - A custom native fragment must provide this capability as well.
  - The change comes from a commit by Hannes Wellmann (`27956de355`,
    2024-01-02) that upstream `master` does not contain.
- **`org.eclipse.swt` imports `javax.management`.** A trimmed runtime image
  needs the `java.management` module.
- **New event type numbers 57, 58 and 59** (`PartVisible`, `PartHidden`,
  `Viewport`). Upstream's highest is 56 (`EmptinessChanged`).

## Merge of upstream through `45fd627736`

#671 merges the 195 upstream commits after the base `33f096091f`. Every widget
keeps its own viewport, and every upstream fix is kept except as listed here.

- **Java 21 stays the minimum.** Upstream now requires Java 25 and uses unnamed
  lambda parameters (`_`), the `AutoCloseable` `Inflater` and `Deflater`, and
  the foreign function API (`WebKitFFM`). Here the parameters have names, the
  compressors are ended in `finally`, and the WebKitGTK binding stays JNI. The
  EGL probe of `c4ab7c2a10` calls the foreign function API by reflection and is
  skipped where that API is not available.
- **Native revision `4976r18`.** Both sides changed native sources, so neither
  upstream's `4976r17` nor an older library matches them. Rebuild the natives.
- **Snippets.** Upstream's Snippet394 and Snippet396 are added as Snippet398
  and Snippet399, because the fork's snippets with those numbers are different
  examples.
- **Not tested.** No native library was built and no UI test was run for this
  merge.

## Changes in #641 to #655

Merged into `master` from 2026-12-01 to 2026-12-04. Every pull request in this
range that changes product code has DRAFT or HOLD in its title, or states in
its description that native tests were not run. None has a CI run in this
repository, because Actions is off (see "Test status").

### Fixes and restored upstream changes

- **GTK VIRTUAL `Tree`, `TreeItem.removeAll()` (#641):** in the default
  `GtkTreeStore` mode (the only mode on GTK4), `removeAll()` now also sets the
  logical child count to 0. `getItemCount()` returns 0, and `getItem`,
  `getItems`, `setExpanded(true)` and `new TreeItem(parent, ...)` no longer
  re-create the removed children as placeholder rows or request `SetData` for
  them. `Tree.remove`, which `setItemCount` uses to shrink, does the same.
  Non-VIRTUAL trees and the GTK3 logical-native mode are unchanged. Merged
  with HOLD in its title.
- **GTK opt-in bounded view of a VIRTUAL `Table` (#650):** a row attached
  only as overscan no longer gets `SetData`; only rows on screen do, with or
  without a `VirtualPageSource`. #650 states that `master` asked for up to
  about 21 rows when about 10 were shown, after the native window was
  replaced. The on-screen check needs a mapped table, so an unmapped bounded
  table (for example one whose shell was never opened) no longer sends
  `SetData` at all, also not from `computeSize` or `pack` (review comment on
  #655). The default full model is unchanged, and the bounded view stays
  opt-in.
- **Windows `Composite` non-client paint (#648):** the themed `WM_NCPAINT`
  fallback now uses the shared client clip that checks the result of
  `ExcludeClipRect`, takes separate `SM_CXEDGE` and `SM_CYEDGE` insets, and
  paints the theme background only when a drawable region is left. An
  explicitly selected bevel no longer falls through to the theme painter when
  no window DC is available, and both paths stop if the widget was disposed
  during the forwarded `WM_NCPAINT`. Marked HOLD; its new Win32 test has not
  run on Windows.
- **`GLCanvas` with `GtkGLArea` on Wayland and GTK4 (#644, upstream
  `60e34a5bef`):**
  - On GTK4 and on Wayland, `GLCanvas` uses a `GtkGLArea` instead of GLX and
    an X11 child window. GTK3 on X11 keeps the GLX path.
  - GDK creates core-profile contexts only, so the fixed-function pipeline
    needs `GDK_GL=legacy` on GTK3. A `GLData` that asks for accumulation or
    stereo buffers, more than 8-bit colour or stencil, or more than 24-bit
    depth fails with `ERROR_UNSUPPORTED_DEPTH`.
  - `GLCanvas` gains public overrides of the inherited `redraw()` and
    `redraw(int, int, int, int, boolean)`.
  - Twelve new GTK JNI functions. Marked HOLD: the natives are not built and
    no GL runtime test has run (see "Known issues and holds" below).
- **GTK `List`, `Table` and `Tree` (#655, upstream `e2d1f88c37`,
  `6e0937b7db` and `e199091e2d`).** These are the three changes of the
  closed draft #640:
  - `List.setSelection(String[])` reads the items once instead of once per
    string; a VIRTUAL `List` still reads its rows lazily.
    `List.indexOf(String, int)` returns -1 for an out-of-range start instead
    of throwing.
  - `Table`, `Tree` and `List` share one cell-renderer lookup (new internal
    class `CellRenderers`).
  - A non-VIRTUAL `Tree` caches its root and per-item child counts and
    invalidates them on every row insertion or removal. A VIRTUAL `Tree`
    keeps its logical counts as before.
  - #655 is titled DRAFT; its description leaves native acceptance pending.
    See "Test status" for the author's local GTK run.

### New API (opt-in, no `@since` tag)

- **`org.eclipse.swt.custom.LayeredZOrder` (#654):**
  - `reorder(LayeredViewport, Layer...)` sets the complete bottom-to-top
    order of a viewport's layers with the fewest `Layer.moveTo` calls, inside
    one `beginUpdate`/`endUpdate`, so native image composition receives only
    the final order.
  - `bringToFront(LayeredViewport, Layer...)` raises the given layers and
    keeps the relative order of the others.
  - Both check every layer before changing anything and return the number of
    moves. Native child controls keep their OS-owned Z order.
  - Its description says DRAFT/HOLD: the new JUnit and Maya pixel tests were
    added but not compiled or run against SWT.
- **`org.eclipse.swt.custom.GameViewportInput` (#651):** an opt-in pointer
  helper. A `Listener` receives pan, transform, release and cancel callbacks,
  fed from libGDX-style `touchDown`/`touchDragged`/`touchUp` calls, SDL3
  normalized finger events or batched multi-finger frames, for up to 16
  pointers. It installs no listener and changes no existing widget, event
  dispatch or JNI. It is common desktop code that the platform fragments
  compile, not part of the separate mobile build.
  Marked HOLD; it states that its CI and mobile hardware runs have not
  happened.

### Performance

- **GTK VIRTUAL `Table` with a `VirtualPageSource` (#652):** when a block of
  rows arrives, only the materialized `TableItem`s in the refreshed range are
  invalidated, found through `VirtualItemStorage`'s sorted index (as in
  #624), instead of a lookup for every logical row in the range. No timing is
  claimed. #652 states that its new GTK test has not run.

### CI and build

- **Release tool `tools/release/check_junit_coverage.py` (#643, #646):** a
  test case counts only from a `testsuite` directly under the root. Refused:
  nested `testsuite` elements inside `properties`, summary counters that
  contradict the observed test cases (also on a `testsuites` wrapper),
  symlinked or non-regular reports and report directories, a DOCTYPE, and a
  test case marked both skipped and failed. Surefire's `flakyFailure`,
  `flakyError`, `rerunFailure` and `rerunError` now count as failed attempts.
  New Python tests cover this. No SWT Java code changes.
- **`m3-release-readiness.yml` (#646):** runs every `tools/release/test_*.py`
  module and writes a test-execution receipt
  (`SWT_RELEASE_TEST_EXECUTION.json`) with the test count and source SHA-256
  values. It has not run, because Actions is off.
- **`win32-native-region-batch-20261122.yml` (#647):** adds
  `tests/org.eclipse.swt.tests/verify_win32_print_junit_reports.py`, which
  requires exactly one successful, unskipped Surefire result for each of 12
  Win32 border and `WM_PRINT` test methods, and corrects the region-batch
  summary from 2/2 to 3/3. The workflow file no longer parses; see "Known
  issues and holds".
- **SWT tools project (#645):** `bundles/org.eclipse.swt.tools/.classpath`
  names `JavaSE-21` again, matching the tools `MANIFEST.MF` and JDT
  preferences. The Tycho build does not read `.classpath`.

### Tests

- **#649:** nine new headless test methods in `VirtualRowExtentsTests`,
  `Test_org_eclipse_swt_internal_ColumnFilter`, `..._ItemRange` and
  `..._RowPatch`, and refreshed `docs/RELEASE_PREPARATION.md`,
  `docs/RELEASE_READINESS.md` and `tests/org.eclipse.swt.tests/Readme.md`. No
  production code changes. #649 reports 106/106 headless JUnit tests passing
  in the author's local run, and no native JUnit test run.
- **Regression tests added with the changes above:** #641 (14 `Tree` tests:
  upstream's two VIRTUAL tests from `e199091e2d` and twelve GTK tests), #648
  (one Win32 `Composite` test), #650 (a tighter bounded-`Table` assertion),
  #652 (one GTK `Table` test), #654 (`Test_org_eclipse_swt_custom_LayeredZOrder`,
  registered in `AllWidgetTests`, and one Maya native-layer pixel test), #655
  (three `Tree` child-count tests and one GTK `List.indexOf` assertion) and
  #651 (four standalone programs under `tests/org.eclipse.swt.tests/native`
  and a workflow that runs them). None has run in this repository's CI.

### Known issues and holds

- **A bounded virtual `Table` test now needs the table mapped.**
  `test_virtualGtkBoundedTableProviderRemovalClearsRendererIterLeases` drives
  `cellDataProc` on a bounded VIRTUAL table whose shell was never opened.
  After #650's visible-row `SetData` gate, its `SetData` listener is not
  called. The review comments on #650 and #655 report that it failed 3 of 3
  times in each GTK3 mode on #655's head in the author's local run, and
  passed on `master` at `10af78f6`. The test must open and lay out the shell and
  show the row before driving `cellDataProc`; that change is not on `master`.
  The #650 comment said the pull request was held until then; it was merged.
- **`GLCanvas` on Wayland and GTK4 (#644):** the natives and the GL runtime
  tests are pending. The twelve new natives exist as source only; they need
  the coordinated `4975r24` rebuild (see "Read this first"), and no C compile
  was done. The runtime tests #644 asks for have not run: create,
  `setCurrent`, `swapBuffers`, resize and dispose on X11/GTK3, Wayland/GTK3
  and GTK4 with a GL-capable runner and `-Xcheck:jni`, plus the OpenGL
  snippets by hand.
- **`win32-native-region-batch-20261122.yml` does not parse after #647.** The
  two report paths under `path: |` in its upload step are not indented below
  `path:`, and a YAML parser (PyYAML) stops at line 96. The file parsed
  before #647; #647's description does not mention the problem.
- **Merged with DRAFT or HOLD in the title:** #641, #644, #647, #648, #651,
  #653 and #655. #650, #652 and #654 state in their descriptions that their
  native or platform tests have not run.

### Not itemised

#642 (the previous refresh of these notes) and #653 (one row in
`.github/HISTORY_AUDIT.tsv`, which records its own coverage as partial; no
product change).

## Changes in #596 to #639

### GTK (#596, #598, #599, #601, #603, #612, #624)

- **#596:**
  - The GTK `Table` and `List` send `SWT.EmptinessChanged`, as on Windows.
  - A VIRTUAL GTK `List` sends the `SetData` it documented.
  - The GTK `Table` hosts `VirtualPageSource`.
  - The emulated `CoolItem.getPreferredSize` (GTK and Cocoa) reports at least
    the grabber trim.
  - Starting point: GTK `AllTests` first ran end to end in hsoliwal/nebula run
    45445598676 (SWT `16b74941`): 7,467 tests, 175 failures and 18 errors, 34 of
    the failures in fork features. #596 made 23 of those 34 pass and skipped 9
    with a stated reason; #599 fixed the other two. #598 fixed eight more test
    bugs, all on the test side.
- **#599:**
  - The GTK `Tree` hosts `VirtualPageSource`.
  - The check states of a VIRTUAL GTK `Table` live in lanes owned by the table.
  - `setTopIndex` on a VIRTUAL GTK3 table moves the rows at once; GTK's own
    scroll animation had stopped after its first frame.
  - `Tree.getTopItem` no longer answers the selected row instead of the top
    row.
- **#601:** a GTK3 `List` measures only the rows it shows. `computeSize` stays
  exact up to 4,096 rows; above that, it measures one window of 4,096 rows. The
  pull request estimates about 50 ms per refill instead of about 1.2 s per
  100,000 rows, from a measured 12 µs per row, and notes that the window itself
  was not timed again. `-Dswt.widget.mode.List=original` keeps the stock column.
- **#603:** the opt-in bounded view for VIRTUAL Tables now matches the full
  model.
  - Fixed: selection, focus, keyboard and scroll-bar events, `isSelected` out
    of range, and a disposal leak.
  - At 200,000 rows with 10 visible, GTK probes counted 18 to 26 native rows in
    the bounded view against 200,000 in the full model, with 10 rows painted
    per redraw in both.
  - The default stays the full model: one probe with the bounded view as the
    default failed existing tests, and not every cause was established.
- **#612** (reached `master` with #611): `GC.drawLine` on GTK restores the
  caller's antialias mode after its BEST-mode stroke. #611 adds the matching
  test.
- **#624:** `Table.clear(start, end)` and the SetData-in-progress check of a
  VIRTUAL GTK `Table` visit only the materialized rows in the range, found by
  binary search, instead of every materialized row. No timing is claimed.
  - The change applies to the GTK VIRTUAL `Table` in every mode.
  - The pull request states that it has no green native or PDE test run. Only
    the headless `Test_VirtualItemStorage`, which includes its regression, has
    passed (hsoliwal/nebula run 46335722855). The GTK3 `AllTests` run under
    "Test status" predates it.

### All platforms (#600, #602)

- **#600:** identity lookups of virtual facades (`Table.indexOf(TableItem)` and
  item state reads during paint) use an open-addressing table in
  `VirtualItemStorage` instead of a scan. Measured on the store alone (JDK 21):

| Materialized facades | 30,000 state reads, before to after | Materialize and pin, before to after |
|---:|---:|---:|
| 1,000 | 14 ms to 3 ms | 0 ms to 0 ms |
| 10,000 | 106 ms to 3 ms | 49 ms to 6 ms |
| 50,000 | 506 ms to 3 ms | 807 ms to 45 ms |

- **#602:** `StyledText`
  - In exact mode (variable line heights, up to 65,536 lines), scroll-bar and
    pixel queries no longer loop over every line. The line store keeps sums per
    block of 64 lines (40 bytes per block). Measured on Windows on a loaded
    machine, at 60,000 wrapped lines the renderer height fell from 128.5 µs to
    2.5 µs. Paint, redraw, edit and scroll times were the same within noise.
  - Not changed, according to #602: lines without a measured height (for
    example while a re-wrap is in progress) are still visited one by one, an
    edit still lays out every line above the top line, and the pixel searches
    fall back to the old loop while any stored height is negative.
  - The layout cache of a `StyledText` taller than the display (for example
    sized to its content inside a `ScrolledComposite`) is capped by the display
    height. At 2,000 lines it went from 6,003 slots and 2,000 live layouts to
    219 and 219. Scrolling the parent to a band never shown before is 1 to
    4.5 ms slower, because those lines must be laid out.

### Windows border relief (#604, #605, #606, #610, #634)

Native bevel and etched borders refuse to paint on frames too small for them.
They share one GDI client clip that checks the result of `ExcludeClipRect`, and
themed `WM_PRINT` keeps the caller's DC. #604 restores a guard that #579 had
merged only on a side branch. #634 handles a widget that is disposed while it
prints: the themed `WM_PRINT` frame paint checks `isDisposed()` again after the
native call, and `Composite`'s `WM_PRINTCLIENT` stops when `forceResize()`
disposed the canvas, always disposes its temporary Paint `GC` and restores the
caller's saved DC. All five are marked HOLD; they state that native Windows
tests were not run.

### Layered viewport and the Maya backend (#609, #613, #615 to #618, #621, #623, #625 to #627, #629, #630)

- `LayeredViewport.addExclusiveControlLayer` refuses a second live layer for
  the same native control (#609).
- Image-layer fades and cross-fades on the existing animation controller
  (`LayeredTransitions.fadeTo`, #613).
- On Windows, the optional Maya DirectComposition backend gains:
  - sparse Z reordering (#615);
  - native group visuals behind an optional JNI entry, with ordering checks
    (#616 to #618);
  - skipping of unchanged group setters and frames (#621, #626);
  - reuse of copied frame buffers (#625);
  - cheaper group-ID checks (#627), and a fix for their slow path on ordered,
    reversed and all-equal ID sets larger than 8,192 (#630);
  - an opt-in bridge from `LayerGroup` to native groups with a strict fallback
    (#623), and image-size handling for it (#629).
- **These pull requests are marked DRAFT or HOLD.** They state that the
  Windows MSVC build, DWM pixel tests, `-Xcheck:jni` and frame-time
  measurements were not run. #615 and #621 claim fewer native calls, not a
  measured frame-rate gain. #630's timings are host-only CPU sort timings.

### Mobile preview (#619, #620, #622)

The Android bitmap copy no longer uses `@FastNative` (#619). The mobile `Link`
caches its text extents (#620) and reports the VoiceOver link trait on iOS
(#622). The mobile code is not part of the desktop bundles.

### Restored upstream 4.42 changes (#637, #638, #639)

These upstream Eclipse SWT 4.42-cycle commits are in the fork's history, but
their code was lost when fork merges were resolved. #637 to #639 apply them
again inside the fork's own code and keep the fork's guards, extensions and
braced code style.

| Upstream commit | Change | Pull request |
|---|---|---|
| `6fd93fa298` | GTK4 port of `PrintDialog` (GTK `PrintDialog` and `Printer`) | #637 |
| `50a2ccc60b` | Windows `GC` clipping into a region that already has a handle | #637 |
| `624254c9b2` | Windows `Button` focus rectangle. Upstream's snippet is added as Snippet397, because the fork's Snippet395 is a different example | #637 |
| `dc607acfb3` | GTK4 context-menu parent (GTK `Control`) | #637 |
| `fb1b2143fc` | GTK drag detection before the `isWayland` check (GTK `Control`) | #637 |
| `c8fa719325` | GTK `gtk_draw` clips only for Paint listeners (GTK `Control`) | #637 |
| `613b099f08`, `9a5f59e452` | Windows `TextLayout` tab stops: no collapsed tab stops at fractional zoom, and tab stops resolved in points. `TextLayoutWin32Tests` is equal to upstream again | #638 |
| `677457e00c` | `StyledTextRenderer` line size reset: only out-of-range line indexes stop being reset and counted. The rest of that commit is already covered by the fork's line store (#602) | #638 |
| `88504ef620` | `Arrays.copyOf` and `clone` for array copies in common code, with no behaviour change. Upstream's `EventTable` hunk is not taken: the fork's code there already uses `Arrays.copyOf` | #639 |
| `0a1e917be7` | `Arrays` utilities in the `CTabFolder` gradient setters | #639 |
| `48ef8ad62f` | GTK: MULTI `List` models are cleared in browse selection mode (Bug 499850) | #639 |
| `087e006f84` | GTK `Table` and `Tree`: the search column is set in one `updateSearchColumn` method | #639 |

- **Windows `TextLayout` (#638):** tab stops are compared and accumulated in
  points, and the final position is converted once. `setDefaultTabWidth`,
  which `StyledText` already calls, now sets an exact space grid; on win32 it
  was unused. According to #638, this fixes tabs that collapsed at 125%, 150%
  and 175% zoom (eclipse.platform.ui#3052).
- **GTK `Table.removeAll` (#639, a GTK behaviour restoration):** it again
  resets the interactive-search column to the first column for searchable,
  non-VIRTUAL tables. That upstream branch had been lost in the fork.
- **Viewport code:** in the GTK `List`, `Table` and `Tree`, only the native
  clear call and the search column change; residency, `SetData`, width
  bookkeeping, `Emptiness.changed` and the virtual tree topology are unchanged,
  and the GTK `Tree` keeps the fork's `usesVirtualNativeModel()` guard (#639).
  #637 touches no `List`, `Table` or `Tree` viewport code, and #638 no viewport
  residency or paint-bounding code.
- **Not tested.** SWT JUnit (GTK3, GTK4, win32 and Cocoa), UI and pixel
  checks, the natives, the Tycho build and API Tools were not run for any of
  the three. #637 gives disabled Actions as the reason; #638 and #639 add that
  this Java code loads native revision `r24`, which is not built yet (see
  "Read this first"). The pull requests report javac 21 compiles of the GTK
  and win32 source sets, and for #639 also Cocoa, with 0 errors.
- **Later:** the draft #640 was closed without merging, and #655 carries its
  three restored changes; #641 was merged. Both are described under
  "Changes in #641 to #655".

### Build, CI and documentation (#628, #631, #632, #633)

- **#628:** the headless workflow `doop-list-headless.yml` also compiles
  `VirtualItemStorage` and runs `Test_VirtualItemStorage` on Java 21. It has
  not run in this repository, because Actions is off.
- **#631:** `README.md`, `docs/RELEASE_PACKAGING.md` and
  `docs/RELEASE_PREPARATION.md` no longer link to pages that are not public, and
  Javadoc no longer cites a document that is not in the repository. Comments
  and documentation only.
- **#632:** the remaining documents and test comments no longer link to pages
  that are not public or cite missing documents. Documentation and comments
  only.
- **#633:** the release tool `tools/release/check_junit_coverage.py` counts a
  test case only when it is a named `testcase` directly under a `testsuite` or
  `testsuites` root; nine new Python tests cover this. No SWT Java code
  changes.

### Not itemised

#607 (CI), #608 (Javadoc of a test), #611 (test; it carries #612), #614
(Maya pixel test and its runner script) and #635 (these release notes). #636
is described under "New public API" and "Known limitations".

## Optional Windows Maya backend

- `bundles/org.eclipse.swt.maya` builds the `org.eclipse.swt.maya` fragment
  only with `-Dmaya.retainedBackend=true` (profile `maya-retained-backend`).
- It ships `maya.dll`, its ICU data (`icudtl.dat`) and a version file.
- According to `Eclipse SWT Maya/README.md`, the library started as HumbleUI
  Skija 0.116.3, was cut down to what SWT uses and renamed, and no Skija jar is
  used.
- It is selected with `swt.widget.mode=maya` (or `gpu`), globally or per
  class. In that mode every `Canvas` subclass and every self-painting
  `Composite` gets the backend. `SWT.MAYA` is honoured only in that mode, and is
  needed only for a `GLCanvas` or an `SWT.EMBEDDED` canvas. With no such mode
  set, every canvas paints as before (`Display.registerM3Canvas`,
  `RasterCanvasFactory`). `SWT.MAYA` is marked `@noreference` (experimental).

## Mobile preview

`mobile/` holds a separate Maven build (`org.eclipse.swt.mobile`,
0.1.0-SNAPSHOT) of SWT owners for Android (minimum Android 15, API 35) and iOS.
According to its README:

- it is independent of the desktop Maven/Tycho build, and Android and iOS are
  not qualified targets of the desktop build;
- its tests do not qualify Android or iOS rendering, native lifetime,
  performance or ABI;
- the iOS JAR is not an AOT executable, embedded JVM, signed application or
  Apple device result.

## Platform notes

- **Built fragments:** Windows x86_64 and aarch64, macOS x86_64 and aarch64,
  Linux GTK x86_64, aarch64, ppc64le and riscv64 (`binaries/pom.xml`).
- **Fragment folders not built:** FreeBSD aarch64 and x86_64 (`4975r15`
  libraries), GTK on Windows x86_64 (`4965r11` and `4967r8`), Solaris and
  loongarch64 (no libraries).
- **Tested platforms:** GTK3 on X11 is the only desktop platform tested on a
  recent `master` in CI, through hsoliwal/nebula's CI (see "Test status").
  GTK4, Wayland, Windows and macOS have no CI test run on a recent `master`.
  The author's local GTK3 and GTK4 run on #655's head is described under
  "Test status".
- **`GLCanvas` on Wayland and GTK4** uses upstream 4.42's `GtkGLArea`
  implementation again since #644, but its natives are not built and it has
  no runtime test (see "Known limitations").

## Known limitations

- **Upstream 4.42 changes that were missing from `master`.** The upstream
  base contains them; merges into the fork lost them. All four that these
  notes listed are on `master` again, untested on hosted CI:
  - `GLCanvas` with `GtkGLArea` on Wayland and GTK4 (`60e34a5bef`), by #644;
    its natives are not built and its runtime tests have not run;
  - the GTK `List.setSelection(String[])` fetch fix (`e2d1f88c37`), the
    shared GTK cell-renderer lookups (`6e0937b7db`, `CellRenderers.java`) and
    the GTK cached `Tree` and `TreeItem` child counts (`e199091e2d`), by #655,
    which replaced the closed draft #640.

  **Unverified:** a line-level comparison of the upstream 4.42-cycle commits
  flags more candidates that may be partly missing, for example `711b8fbda1`
  (StyledText selection of many rows). Each needs review; a fork rewrite may
  supersede some of them.
- **VIRTUAL GTK `Tree` after `TreeItem.removeAll()`:** fixed by #641 (merged
  2026-12-01 with HOLD in its title; see "Changes in #641 to #655"). Its
  tests have no CI run; the review comment on #655 reports that #641's 14
  tests passed in the author's local GTK run in all four modes it tried.
- **GTK3 test `test_virtualGtkBoundedTableProviderRemovalClearsRendererIterLeases`**
  expects `SetData` from a table that is not mapped, which #650 no longer
  sends. The test needs to map the table first; see "Known issues and holds"
  under "Changes in #641 to #655".
- **`win32-native-region-batch-20261122.yml`** does not parse as YAML since
  #647 (see "Known issues and holds" under "Changes in #641 to #655").
- **Platform-asymmetric public API:** `Tree.m3Splice`, `TreeItem.m3Splice`,
  `StyleProcessor` and `Button.getStyles()` exist only on Windows. Code that
  uses them compiles against the Windows fragment and fails elsewhere.
- **`StyleProcessor`** no longer writes to the console (#636). Before #636 it
  printed and called `printStackTrace()` for a style name that is not an SWT
  field, which the shipped configuration never reached.
- **`@since` values** do not match a released version (see "Open before
  release").
- **Opt-in GTK3 bounded view:** not yet the default; see #603 for the open
  differences. #650 removed the overscan `SetData` difference and states that
  the page-source end-anchor and header-pixel differences remain.
- **Skipped tests:** the latest GTK3 `AllTests` run skipped 519 tests, among
  them several `*ViewportDifferential` test classes.

## Licensing facts

Facts only. No licensing decision is recorded here.

- 727 files on `master` at `ef7c8e2a4259`, not counting these notes, contain
  `Apache-2.0 OR EPL-2.0`; the upstream base has none. (718 at #639; #651
  and #654 added nine new files that carry it, and no file lost it.)
- `LICENSE`, `NOTICE` and `bundles/org.eclipse.swt/about.html` are unchanged
  from the upstream base.
- The `org.eclipse.swt.maya` fragment manifest says
  `Bundle-License: https://www.eclipse.org/legal/epl-2.0/`, and the fragment
  folder has no `about.html` or licence file. The Skija Apache-2.0 licence,
  Skia's licence and a packaging notice are in `docs/licenses/`, which is not
  part of any bundle.
- The repository root has a rights notice, `M3-SYNEXIA-RIGHTS.md`.

## Test status at the time of writing

- **This repository's GitHub Actions:**
  - The newest run of any kind is from 2026-11-15 (run 43729888720). #628
    (2026-11-29) states that the fork's Actions "were disabled because of
    repository-scale usage".
  - The last `master` run (SWT Matrix Build 43729881492, 2026-11-15) executed no
    desktop test.
  - The last `master` run that executed the desktop test suites was SWT Matrix
    Build 37772479345 on 2026-10-08, on Java 25 at `17c8d0bc`: 5,052 tests,
    5,020 passed, 28 skipped, 4 failed. 475 pull requests have been merged
    into `master` since (2026-12-04).
  - None of the pull requests #641 to #655 has a check run.
- **Runs in hsoliwal/nebula's CI:**
  - **GTK3 `AllTests` at SWT `448e608f81`** (merge of #601, 2026-11-25): run
    45626880970 built the GTK natives from source (`-Dnative=gtk.linux.x86_64`)
    and ran 7,507 tests with 0 failures, 0 errors and 519 skipped. Since then,
    54 of the pull requests listed above have reached `master`, among them the
    restored upstream changes of #637 to #639, #644 and #655, which no CI run
    covers.
  - **`Test_VirtualItemStorage` at SWT `3bf3209f59`** (merge of #625): run
    46335722855 (2026-11-30) passed. `VirtualItemStorage.java` and
    `Test_VirtualItemStorage.java` are byte-identical on today's `master`
    (`ef7c8e2a4259`).
- **The author's local GTK run on #655's head** (review comment on #655,
  2026-12-04; not CI). Setup: WSL, a dedicated Xvfb on X11 and `r24` natives;
  #655's head `9323bade` against `master` at `10af78f6`, each difference
  rerun three times. #655's head already contained the changes of #641,
  #650 and #652, but not those of #644, #648, #649, #651 or #654.
  - Failed on #655's head, passed on `master`:
    `test_virtualGtkBoundedTableProviderRemovalClearsRendererIterLeases`, 3 of
    3 in GTK3 default, logical and bounded mode (see "Known issues and holds").
  - Failed on `master`, passed on #655's head:
    `List` `test_indexOfLjava_lang_StringI` in all four modes tried, and the
    bounded-`Table` focus-scroll test (21 rows asked with 10 visible on
    `master`).
  - #641's 14 tests passed in all four modes; the three new `Tree` count
    tests and #652's test passed. A seeded test plan for the `Tree`
    child-count cache passed 26/26 in GTK3 default, GTK3 logical and GTK4.
    The `Tree`, `TreeItem`, `List` and `Table` suites and 105 viewport and
    virtual test classes differed from `master` only in flakes that failed on
    both trees in reruns.
  - Not run: Wayland, GTK4 logical mode, the full `AllTests` suite, Tycho and
    hosted CI.
- **Not run on the current `master`:** Windows, macOS, GTK4 and Wayland test
  suites, API Tools, Javadoc, JNI regeneration and native builds.
