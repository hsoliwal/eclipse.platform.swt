# LayeredViewport: native SWT painted Z-stack

This opt-in SWT custom control introduces arbitrary logical painter/raster
layers above a long-coordinate XY world. It is **not** a change to the behavior
of existing Canvas, Composite, Control.moveAbove/moveBelow, or ScrolledComposite.

## Existing fork authorities

- org.eclipse.swt.internal.ViewportRuntime already defines fixed viewport roles:
  BODY, FROZEN, HEADER, EDITOR, SCROLLBAR, FEEDBACK.
- ScrolledComposite and other fork controls use that authority for viewport
  scroll/invalidation. LayeredViewport reuses it while owning a separate
  user-editable Z-stack.
- Skija/native renderers may be introduced behind this additive API later,
  with backend and source-revision qualification.

## Included in the initial implementation

| Capability | Initial behavior |
| --- | --- |
| XY position | signed 64-bit world coordinates and long-valued pan |
| zoom | 1/4096 through 4096, world-to-screen conversion |
| Z | stable layer IDs, reorderable bottom-to-top array stack |
| layers | painted callback or borrowed SWT Image |
| world clip | optional additional rectangular clip for paint and picking |
| visibility/lock | visible layers render; locked layers are skipped for picking |
| alpha | 0..255, Photoshop layer opacity: an image layer is one image draw; a painter layer below 255 is isolated (painted onto a copy of the composite beneath it, then blended once) |
| backing store | the composite of all layers retained between paints (widget pixels) with a dirty region (`ViewportDamageRegion`); a paint recomposes only damage that is dirty, an expose is a copy from the store |
| blend modes | `Layer.setBlendMode(mode)` with the `BLEND_` constants, composited by `org.eclipse.swt.internal.render.LayerArgbCompositor` (its premultiplied kernel, extended with the W3C modes): normal and the W3C Compositing and Blending separable modes (multiply, screen, overlay, darken, lighten, color dodge, color burn, hard light, soft light, difference, exclusion), the layer modes of GIMP, Inkscape and Photoshop. An image layer in a mode other than normal is blended with the store's pixels below it, tile by tile (nearest source pixel, its alpha times the layer's opacity); a painter layer draws normally; a blended layer is never native |
| native layers | `Layer.setNative(true)` on an image layer: the window system composites it (a DirectComposition visual through maya's `MayaComposition`, found by class name through `org.eclipse.swt.internal.NativeLayers`); its pan, opacity, visibility and Z order then change without repainting anything, and it shows above every painted layer, like a control layer. Native only while the image is drawn one to one (zoom 1, world size the image's size, no world clip, 100% device zoom) and a backend exists; otherwise, and as soon as that stops being true, it is painted in the store as before (`isNative()` tells which) |
| control layers | `addControlLayer(name, control, x, y, w, h)` places a native child control (any SWT or Nebula widget) at world bounds; it moves and resizes with every pan and zoom, hides with its layer, at opacity 0 and outside the view; among control layers the native Z order is the layers' order. The window system draws child controls above every painted layer (they cannot be blended). Removing the layer leaves the control where it was |
| retained layers | `Layer.setRetained(true)` keeps the composite of that layer and everything below it in an image of its own with its own dirty region (Photoshop's flatten-below kept as a cache): a change above it is recomposed from that image and the layers beneath are not repainted; a paint brings the retained composites up to date bottom to top, each from the one below it; `Layer.redraw()` declares a layer's own content changed |
| invalidation | a layer change dirties the store and the retained composites at or above its Z index (batched changes keep that precision); old and new projected layer bounds, `redraw()`, zoom: their pixels become dirty; a whole-pixel pan at zoom 1 moves the retained pixels (and the dirty region) and dirties only the band that comes into view; other pans recompose the view |
| pinned layers | `Layer.setPinned(SWT.HORIZONTAL / SWT.VERTICAL / both / SWT.NONE)`: on a pinned axis the layer's world coordinates are measured from the view's origin, so a pan along that axis leaves it in place while the layers under and over it move; zoom still applies. Its bounds, clip, painter `PaintContext` origin, hit tester and pointer events use those view-relative coordinates; a pinned control layer's control and a pinned native layer stay put too. Pinned layers are kept out of the world-space rectangle index (a pan would move them in it) and merged by Z into each paint and hit query, so a pan never rebuilds the index; a whole-pixel pan still blits the store, and only each pinned layer's place and its blitted ghost are recomposed (in the store and in the retained composites at or above it) |
| sticky layers | `Layer.setSticky(axis, inset, limit)`, CSS `position: sticky` on one axis: the layer moves with the world until its leading edge comes within `inset` world units of the view's leading edge, stays there while the view pans on, and moves with the world again once its trailing edge reaches `limit` (the end of its group). It is projected from a per-layer origin (the view's less how far it has been carried), so like a pinned layer it keeps its own world coordinates for painting, clipping and picking, stays out of the rectangle index, and after a blit pan only its place and its ghost are recomposed |
| virtualization | offscreen layer painting culled by the GC dirty clip |
| hit testing | topmost bounding rectangle, optional application hit tester |
| resource contract | borrowed images and paint GCs never disposed by viewport |
| existing SWT API | original widget names and native ordering remain unchanged |

Painter callbacks receive a **GC in widget pixel coordinates**: the viewport's backing store, or for a translucent layer a scratch copy of the composite beneath it.
They should use PaintContext.clip() and transform world geometry using
LayeredViewport.toScreen(). Callbacks must restore any GC settings they change
except alpha/clipping, which the viewport restores. The GC is borrowed.

**Opacity:** for an Image layer, alpha applies to one image draw. A paint
callback layer below 255 paints onto a copy of the composite beneath it (the
scratch image); that copy is then drawn once over the store with the layer's
alpha, so overlapping primitives of one layer form one transparent group (the
test checks that an overlap of two black shapes at 128 over white is the same
grey as either shape alone). Blend modes other than normal apply to image layers (see the table).

The initial clipping region is world-space rectangular; arbitrary alpha masks and per-pixel clip masks are not implemented. The visibility gate is rectangular. It avoids work for fully invisible
layers but does not yet spatially index millions of scattered layers. The
Z-order storage is an array snapshot updated on structure changes, so paint
iteration does not allocate a new layer array every frame.

## Widgets that pinned layers make

A pinned layer is a plane that does not scroll on one or both axes, stacked in the
same Z order as everything else; with a retained base and the blit pan, scrolling
under it repaints only the band that comes into view and the pinned layer's own
pixels.

| Widget | Layers (bottom to top) |
| --- | --- |
| tree or table with a header | rows (world) under a header pinned `SWT.VERTICAL`: the header stays on top while the whole tree scrolls under it, and follows a horizontal pan |
| frozen columns, a row header | the cells (world) under the first columns pinned `SWT.HORIZONTAL`, a corner cell pinned on both axes above both headers |
| spreadsheet | cells, then the column header (vertical), the row header (horizontal) and the corner (both), then the selection and the editor control layer (world) |
| rulers and guides (GIMP, Inkscape) | the canvas, a top ruler pinned vertically and a left ruler pinned horizontally, guides (world) above them |
| map or diagram with a legend, a scale bar, a minimap | the map (retained), the overlays (world), the legend and the minimap pinned on both axes |
| editor gutter | the text (world) under line numbers and folding marks pinned horizontally |
| HUD, toasts, a floating toolbar | content (world) under layers pinned on both axes; a native control layer for real buttons |
| grouped tree or list (mail, a file manager by date, contacts by letter) | rows (world), each group's header sticky vertically with the group's end as its limit, under the column header pinned vertically: a group header sticks under the column header while its group scrolls by and the next group's header pushes it away |
| timeline, Gantt chart | lanes (world), lane labels sticky or pinned horizontally, the time axis pinned vertically, today's marker (world) |

A layer above a pinned one in Z still paints over it (a tooltip or a drag image
over the header), and hit testing follows the same order.

Natively: a pinned or sticky image layer made native (`Layer.setNative(true)`) is
a DirectComposition visual whose offset the pan does not change on its pinned
axis, while the visuals of the rows move under it. The window system moves them;
nothing is painted (`Test_org_eclipse_swt_maya_NativeLayers`, the pinned header
read from the screen through vertical and horizontal pans).

Next for this family: per-layer scroll ratios (parallax, a timeline's coarse and
fine bands), sticky on both axes at once, and frozen planes as `ViewportRuntime`
FROZEN and HEADER roles.

## Editor and workbench widgets as layers

Eclipse and NetBeans already have these widgets, each built as its own shell, a
control or a custom paint. As layers they become one Z stack over one backing
store: an overlay over the text, pinned or sticky planes over the scrolling
lines, or native visuals. Donors (classes checked to exist):

| Widget | Layers | Donor |
| --- | --- | --- |
| content assist (completion popup, its details) | a list and a details layer above the text, placed at the caret in world space, native controls when focus and IME matter | Eclipse `org.eclipse.jface.text.contentassist.ContentAssistant` (eclipse.platform.ui b5dd3381a5, blob b676e022db); NetBeans `org.netbeans.modules.editor.completion.CompletionImpl` (apache/netbeans 3c68d472ff, blob 3e57307767) |
| find and replace overlay | a layer pinned on both axes at the editor's top right, its fields native control layers | Eclipse `org.eclipse.ui.internal.findandreplace.overlay.FindReplaceOverlay` (blob 1163b37d5c); NetBeans `org.netbeans.modules.editor.search.SearchBar` (blob 03e2dac3e6) |
| sticky scroll (the enclosing class and method lines stay on top) | sticky layers, one per enclosing scope, each limited by its scope's end | Eclipse `org.eclipse.ui.internal.texteditor.stickyscroll.StickyScrollingControl` (blob 24653bde4c) |
| breadcrumbs | a bar pinned vertically above the text | Eclipse JDT `org.eclipse.jdt.internal.ui.javaeditor.breadcrumb.EditorBreadcrumb` (eclipse.jdt.ui b1252a6fa4, blob fec0a0d96f) |
| folding | a gutter pinned horizontally (the fold marks) over lines whose layers hide and move | Eclipse `org.eclipse.jface.text.source.projection.ProjectionViewer` (blob ee0a1303f8); NetBeans `org.netbeans.api.editor.fold.FoldHierarchy` (blob 13d3788bb6) |
| quick access / search field | a layer pinned on both axes above the workbench | Eclipse `org.eclipse.ui.internal.quickaccess.SearchField` (blob 6190370d58) |
| slide in, slide out, fade, page flip | a layer whose offset or opacity is animated; natively the compositor animates the visual with no repaint | Nebula `org.eclipse.nebula.effects.stw` (SlideTransition, FadeTransition, CubicRotationTransition, TransitionManager) |
| tabbed ribbon, collapsible groups, shelves | the tab strip pinned vertically, each tab's group a layer shown or hidden (slid in), popups above | Nebula `collapsiblebuttons`, `pshelf`, `pgroup`, `nebulatoolbar` (no ribbon in Nebula: a gap) |
| carousel | slides as layers moved by one offset | Nebula `carousel` |

Next for this family: animated layer offsets and opacity (slide in and out, fade)
with an easing atom after the Nebula transitions, painted layers damaged per frame
and native layers moved by the compositor (DirectComposition animations, Core
Animation, ASurfaceControl transactions).

## Next implementation boundaries

1. **Z-group surfaces:** retained composites below a change are done; next are
   surfaces above a change (a layer's own transparent surface) and OS compositor
   layers (DirectComposition visuals, CALayer, ASurfaceControl, Wayland
   subsurfaces), where Z order, offset and opacity are properties the system
   composites without repainting; then parent/child groups and clip/mask
   propagation. Group opacity for one layer is done.
2. **Paint composition:** source-over, multiply, screen, overlay and other
   explicit blend modes; CPU reference pixels and backend differential tests.
3. **Spatial query:** rectangle index, dirty-tile index, generation fences,
   inverse transform clipping and a memory-budgeted cache.
4. **Transforms:** affine per-layer matrices, independent scroll/frozen
   planes, rotation, nested group transforms and inverse hit tests.
5. **Control overlays:** focus, IME, accessibility, selection, drag/drop and
   editor placement stay with SWT ControlEditor/native controls; do not pretend
   an arbitrary native child is an alpha-blended painted layer.
6. **Skija and M3 convergence:** reuse common M3 array-backed indexing and
   viewport work only after the existing owners are inventoried, pinned,
   and checked against native and source/binary compatibility contracts.

## Reference designs (all run on Windows, macOS and Linux)

GIMP and its engine GEGL/babl (layer modes, layer groups, masks, the Photoshop
layer model), Inkscape (SVG layers and Z order of objects), GTK 4 GSK (render
node composition: opacity, transform, clip, blend nodes) and the W3C
Compositing and Blending specification (the blend formulas). They are used as
designs and as pixel oracles to compare against; no code is copied. Licences
(GPL-3 GIMP, LGPL-3 GEGL/babl, GPL-2+ Inkscape, LGPL-2.1 GTK) are recorded, not
acted on yet (owner, 2026-11-18).

## OS compositor routes (native layers, not bound yet)

Current systems already composite Z-ordered layers themselves: a layer's order,
offset and opacity are properties of a system object, and changing them costs
no repaint. These are the native backends the layer API maps onto, through JNI.
Names are from each platform's public API; the "today" column was measured in
this fork with `git grep` (2026-11-18).

| Platform | Facility | Z order | Offset | Opacity | Content | Since | This fork today |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Windows | DirectComposition (`dcomp.dll`: `DCompositionCreateDevice`, `IDCompositionTarget`, `IDCompositionVisual`) | `IDCompositionVisual::AddVisual(visual, insertAbove, reference)` | `SetOffsetX/Y` | effect group `SetOpacity` | `IDCompositionSurface` or a swap chain | Windows 8 | bound in maya: `org.eclipse.swt.internal.maya.MayaComposition` (one visual per layer, premultiplied pixels uploaded, one `_nApply` per frame for order, offset, opacity, visibility; `Test_org_eclipse_swt_maya_Composition`); used by `LayeredViewport` image layers (`Layer.setNative`; `Test_org_eclipse_swt_maya_NativeLayers`) |
| Windows 10+ | Windows.UI.Composition visual layer (`Compositor`, `ContainerVisual`, `SpriteVisual`) | `Children.InsertAbove` | `Offset` | `Opacity` | composition surface brush | 1803 | none |
| macOS | Core Animation `CALayer` | sublayer order, `zPosition` | `position` | `opacity` | `contents` (CGImage, IOSurface) | 10.5 | `CALayer` class bound, sublayer order and `zPosition` not |
| iOS | `CALayer` under UIKit views | as macOS | as macOS | as macOS | as macOS | 2.0 | mobile port: not bound |
| Android (NDK) | `ASurfaceControl` / `ASurfaceTransaction` | `ASurfaceTransaction_setZOrder` | `setGeometry` (29), `setPosition` (31) | `setBufferAlpha` | `setBuffer` (`AHardwareBuffer`) | API 29 | none |
| Linux, Wayland | `wl_subsurface` | `place_above` / `place_below` | `set_position` | buffer alpha | `wl_surface.attach` | core | none |
| Linux, GTK 4 | GSK render nodes (`GtkSnapshot`: opacity, transform, clip nodes) | node order | transform node | opacity node | texture node | 4.0 | GSK referenced in 5 files |
| Browsers | CSS `z-index`, compositor layers (`will-change: transform, opacity`) | stacking context | `transform` | `opacity` | layer bitmap | - | RAP/RWT route |

Order of work: one native layer per `Layer` on win32 first (DirectComposition:
a visual per retained or translucent layer, the store as the base visual), then
CALayer on cocoa and iOS, ASurfaceControl on Android; the Java composite above
stays the reference implementation every native route is compared with pixel by
pixel.


## Native composition frame scratch contract

The native image-layer route shares a bounded, UI-thread-owned frame transport
between the existing `LayeredViewport` and the optional maya compositor.
For a frame with `count` native layers, `apply` reads exactly `count`
layer handles and `4 * count` properties in bottom-to-top order. Scratch
arrays **may have more capacity than count**; their unused suffix has no
semantic meaning and must never be read by a native backend.

The viewport owns Java primitive-array scratch; the native `Composition`
owns its own typed copied-in scratch. Both may reuse capacity after warm-up,
must use the active prefix only, and must not retain app-owned images or
published paint callbacks. All frame submission stays on the SWT UI thread.
The JNI bridge performs one synchronous copy-in of each active array prefix,
without holding the Java heap pinned while the OS compositor works; it does
not add a JNI call per layer. Native state is destroyed with its composition.
An excessive layer count or invalid frame sizes must fail safely rather than
allow overflowing native array bounds.

Layer structural mutations publish their Z order lazily. Native activation
must discover requests in the authoritative stack and take its current
order snapshot before composing the first frame; a newly appended image
must not disappear until an unrelated paint or getLayers call.

A native backend call may reenter its viewport. The outer call's arrays and
the C++ composition's active prefix must remain immutable until that call
returns. Nested invocations receive temporary private input lanes, while
the ordinary (non-nested) hot path reuses composition-owned capacity.
Every recursion-depth increment must have a matching decrement, including
exceptional exits in Java. This remains distinct from native resource
lifetime and callback ownership.

This is an allocation-efficiency contract, **not** a claim of zero native
allocations, O(1) Z composition, cross-platform GPU acceleration, or HTML/CSS
layout conformance. DirectComposition remains the only active native layer
backend. Native pixel parity and platform tests remain release gates.

## Verification

The accompanying JUnit test exercises ordering, stable IDs, remove,
visibility, opacity, lock, 64-bit origin and hit testing, and on screen pixels:
an expose served from the backing store without calling painters, `redraw()`
still recomposing, a pan in either direction recomposing only the band that
comes into view with pixels equal to a full recomposition, dirty pixels moving
with a pan, isolated group opacity, a retained layer not repainted by changes
above it (batched or not) but recomposed for its own change and for a change
below it, retained composites moving with a pan, a background change after
the first paint, and control layers (a native button following pan, zoom and
its layer's bounds, hiding with the layer, at opacity 0 and outside the view,
released on remove; native Z order following layer order). Run on win32 (JDK 21): 134/134 of the
class with its inherited Canvas tests and the damage region tests (one
inherited test skips itself on win32); the store tests fail on the first
implementation; mutants rejected: 7 of the store and `ViewportDamageRegion.remove`,
9 of the retained layers, 6 of the control layers.

A separate manual snippet demonstrates painted overlapping layers.

Not yet established: GTK and Cocoa runs, platform parity, benchmarks and
release qualification.
Before promotion run the fork's recipe/replay, source and binary API diff,
JDK 21 compilation, widget JUnit tests, native GTK/Win32/Cocoa tests,
pixel comparisons (alpha and damage), and resource/disposal measurements.

## Callback-created damage under a retained backing store (candidate #484)

The damage region has a capture/consume rule. A paint pass snapshots the dirty
rectangles intersecting its clipping rectangle and consumes that **old**
damage before invoking application painter callbacks. If a painter changes a
layer, the resulting `redraw` adds **new** damage, which must remain pending
for a later SWT paint event. On a failed compose the captured old regions are
restored.

This prevents a user callback from having its own new invalidation erased by
a late `dirty.remove`. The primitive snapshot lane is owned by this viewport
and reused after warming. Nested paint work gets separate temporary space.
This does **not** claim native UI reentrancy or disposal behavior has been
qualified for all SWT backends; focused native visual tests and the canonical
source-sealed Synexia result-only handoff are still required.


## Composited layer groups (follow-up)

A group is represented by one existing painter Layer in the parent Z-stack,
with an array-backed, independently reorderable set of local painted or raster
children. The group root is the sole top-level layer, so moving it in Z is
atomic and it needs no native child controls. The root's world bounds define
the group's local origin and clip. Changing those bounds moves every child
together; each child stores relative bounds.

~~~java
LayeredViewport.LayerGroup group =
    viewport.addLayerGroup("Annotations", 100, 200, 800, 600);

group.addPaintChild("labels", 10, 10, 200, 100, (gc, ctx) -> {
    Point at = ctx.toScreen(10, 10);
    gc.drawText("Important", at.x, at.y);
});
group.addImageChild("raster", borrowedImage, 200, 100);

group.getLayer().setOpacity(160); // completed group's alpha, not each child
group.getLayer().setPinned(SWT.VERTICAL);
group.getLayer().moveTo(viewport.getLayers().length - 1);
~~~

GroupPaintContext reports group-to-device coordinates consistent with
pinned and sticky root layers. group.hitTestChild(x,y) returns the topmost
visible, unlocked child. The parent Layer exposes the usual pointer listener
and can use the child query to route events. Group children are not SWT
Controls and do not own SWT Images; removing children invalidates stable
handles but never disposes borrowed images.

The current implementation is one group level and supports isolated GROUP
opacity through the existing paintIsolated backing-store path. Children paint
normally within the group. They do not independently expose blend modes,
opacity, transforms, arbitrary alpha masks or native widgets. A group is
repainted only when its parent scene is damaged. Child traversal uses an array snapshot for up to 32 children, then the existing
LayerRectIndex with group-local bounds for paint and pick queries. Sparse group
views reject offscreen children without scanning every child; overlapping
rectangles can still require linear work.
A child content change must use its setters or call
group.getLayer().redraw() explicitly. Existing retained composites may cache
the final group image but no per-group spatial index or tile LRU exists yet.

Limitations: setBlendMode on a painter root still follows normal painter
blending; non-normal grouped blending and pass-through groups require a later
compositor pass. Group children do not participate in native window-system Z,
focus, accessibility, or IME themselves. OS child Controls should continue
to use addControlLayer.

Verification added: group Z-order and root translation, child pick/visibility/
lock/snapshot identity, local clipping, and an SWT pixel oracle asserting
that overlap is resolved before the GROUP opacity is applied. The native
Tycho/GTK/Win32/Cocoa suites still need to run before promoting the feature.

## Optional native device-loss containment (Win32 Maya)

The native compositor is still **optional**. If the existing DirectComposition
submission path fails, `LayeredViewport` detaches its native layers, disposes
the failed composition and redraws those layer bounds through the original
SWT painted backing store. There is no silent recursive GPU reinitialization.

Applications that know their display/graphics device has recovered may call
`viewport.retryNativeComposition()` explicitly from the SWT UI thread.
The method refuses paint/native-frame/model-batch reentrancy, issues at most
one creation attempt per call, then reuploads borrowed images via the same
`NativeLayers` backend and returns whether the composition is available.
If native recreation or frame commit fails, ordinary software painting remains
authoritative; no automatic retry loop starts.

The Windows Maya owner validates the DirectComposition device state before
native uploads and every frame (even an unchanged-property frame). Lost
devices report their HRESULT and force native scene-cache invalidation. That
failure reaches the already established painted fallback.

See [MAYA_DEVICE_LOSS_RECOVERY.md](MAYA_DEVICE_LOSS_RECOVERY.md) for the
portable C++ health oracle, explicit recovery contract, native UI ownership,
test coverage, and still-unexecuted Windows hardware release gates.

## Optional native viewport-residency window

`LayeredViewport.setNativeResidencyOverscanPixels(int)` enables
viewport-aware admission of **native image surfaces**. Default `-1`
preserves the previous unrestricted membership. Value `0` admits
only overlapping client-space native images; positive values prefetch
within the specified SWT client-pixel margin and retain live surfaces
up to twice that margin to avoid allocation churn.

This policy runs before the optional Maya composition is requested.
Offscreen or clipped-out images keep the same logical layers and
borrowed SWT Images, but do not consume native surface quota.
On re-entry the original native backend recreates and reuploads their
pixels. Fixed/pinned/sticky world projection and source-local clips
are respected; native Control widgets, Z ordering, event-thread
ownership and the software-painted fallback stay unchanged.

The standalone deterministic Java geometry test passes 200,000
cases, while actual SWT/Win32 native pixel and graphics-memory
qualification remains pending. For details, limits and test scope,
see [MAYA_NATIVE_VIEWPORT_RESIDENCY.md](MAYA_NATIVE_VIEWPORT_RESIDENCY.md).

## General layer coordinate policies (candidate — 2026-11-18)

Pinning is one member of a larger family of positioning behaviors. The shared
`ViewportRuntime.LayerPosition` provides **geometry only**, not a new scene
graph, extra native Tree header or independent renderer. It composes with
existing `ViewportPaintGraph`, `ViewportRuntime.ImageLayers`, Canvas
retained/native layers, and the platform-owned Tree/TreeColumn header.

| Policy | Scroll factor Q8 | Anchor | Example |
| --- | --- | --- | --- |
| Normal content | X=256, Y=256 | start/start | long Tree rows, canvas content |
| Fixed overlay | X=0, Y=0 | start/start | toolbar, floating search |
| Fixed right/bottom | X=0, Y=0 | end/end | minimap, status bubble |
| Header | X=256, Y=0 | start/start | native Tree columns |
| Frozen first column | X=0, Y=256 | start/start | spreadsheet row labels |
| Parallax | X/Y=128 | start/start | scroll-rate-dependent background |
| Reverse parallax | negative Q8 | center/center | effects, navigational rulers |
| Sticky start/end | X/Y=256 | start or end | section/group header, footer |

`LayerPosition.coordinate` implements scroll factors from -16x through +16x
in exact 1/256 units, viewport anchoring, and sticky edge clamps. The common
path uses checked 64-bit arithmetic with **no allocations**; arithmetic
overflow uses an exact BigInteger fallback. `LayerPosition.clip` writes
half-open intersections into caller-owned `int[4]` scratch.

`ViewportRuntime.PinnedPlanes` is a four-region specialization for BODY,
HEADER, FROZEN and CORNER, including distinct X/Y invalidation masks.
Its native Tree mapping has no additional native HWND/GTK widget/NSView,
and its geometry projection is expressed through the general positioning
kernel. Native header controls remain the original platform owners.

**Current candidate integration:** `LayeredViewport.Layer.setScrollRates(xQ8,
yQ8)` uses the exact shared scroll-offset kernel. It places independently
scrolling/parallax layers in the existing viewport-relative Z lane, preserving
paint and input order without reindexing the entire normal world on pan.
Fixed, pinned and sticky axes take precedence. The retained backing store's existing
ghost-pixel repair covers differential motion and its regression pixel tests
include half-parallax, zero, reverse and native pin priority.

**Important limits:** the arbitrary viewport-edge anchors and generic sticky
clamps are presently shared model primitives; platform-native Tree headers
still use their existing peers. Automatic policy adoption across all Canvas,
Tree, Table, Nebula and Swing widgets, sticky-section ownership, full
accessibility/IME mapping, and all-platform native pixel verification remain
**pending**. Source presence is not native release qualification.

The source JUnit `Test_ViewportLayerPosition` is registered in `AllTests`.
A standalone OpenJDK 21 model comparison exercised 200,000 exact
BigInteger cases; separate pinned-plane testing exercised 200,000
rectangle comparisons. This is not full SWT GUI/pixel/JNI proof.


## Opt-in native LayerGroup image composition (2026-11-29, candidate)

`LayerGroup.setNative(true)` now requests the existing platform's optional
`NativeLayers.applyGroupTree` transaction. This is **opt-in**: the default
remains the original painted, isolated group; `LayerGroup.isNative()` reports
only an actually committed native frame. A failed or unsupported request returns
false, without losing any logical child, pointer event, hit test, accessibility
identity or application-owned SWT Image. `setNative(false)` drops the native
surfaces, returns to the original painted group and does not dispose images.

**Native eligibility is intentionally conservative.** The group must be the
topmost logical Z item; every child must be an SWT Image (no custom painter),
at its exact source pixel dimensions; the parent must retain the original group
painter, ordinary blend and no world clip or retained snapshot; zoom and OS
image scale must both be 1:1; projected offsets and dimensions must be finite
and within the existing Maya native scene limits. At most one requested group
per viewport is admitted. Competing native image layers or native SWT child
Controls—including controls not registered as logical layers—prohibit admission.
These cases remain painted, avoiding impossible DWM/SWT mixed-Z ordering.

The existing original `LayeredViewport` owns the source-to-native mapping:
stable logical group ID, child native typed image tokens, borrowed SWT Images,
primitive growable arrays of IDs/parents/flags/properties, and one native group
frame per committed change. Child visibility, local bounds, Z-order, image
replacement and removal reuse the existing child handles where possible.
In-place image edits follow the normal `Layer.redraw()` invalidation contract.
Root pan, movement, pinning or alpha can be native property-only frames; a
change in scale, sibling stack, source-size compatibility, blend or native
capability tears down the group's image handles and restores painted pixels.
A device-reset/failure leaves painted content authoritative until explicitly
retried. The original SWT UI thread owns all work; no extra render thread,
native child Control or Java wrapper layer was introduced.

The merged Maya DirectComposition native renderer remains responsible for
validating typed image handles, group IDs, contiguous parent-first tree,
isolated group opacity/clipping, native image ownership and one COM Commit.
The bridge uses its existing `GROUP_TREE` capability, `GROUP_FLOATS=7` record
and native group/image/visibility/clip flags. Older backends inherit an
unsupported default method, and non-Windows SWT keeps the painted compositor.

The original SWT JUnit test verifies refusal/picking after a mixed paint
callback and a non-topmost image group. The Maya native pixel test verifies
opt-in presentation, isolated alpha and translation, and demotion after adding
a higher-Z painted overlay. All pre-existing native pixel assertions retain
strict first-read failure classification (MAYA_PIXEL_LATE/PERSISTENT). The same
native test source includes a syntax correction for seven surplus closing parentheses, eleven
misplaced diagnostic-message arguments, and a contextual overload.

**HOLD gates:** actual Java/SWT module compile, Maven/OpenRewrite source-first
fixed-point and drift refusal, Windows MSVC native linked DLL with
`-Xcheck:jni`, DWM pixel parity, source-sized group uploads, device-loss
rollback, concurrent Display ownership, disposal/Control mixing tests and
measured p50/p95/p99 frame latency. Source change alone is not native DWM
qualification. Native arbitrary nested Java LayerGroup, SVG/HTML layout, and
non-Windows native group backends remain separate features.


## Native LayerGroup image-surface lease stability (2026-11-29 candidate)

Native Maya's image-layer handle represents a **fixed-width, fixed-height**
DirectComposition surface. Its ownership is separate from the borrowed SWT
`Image`, which the application can replace with a differently sized object.
The optional native-group bridge now records the width/height for every
composition-owned child handle. A new image with different source dimensions
stages the old typed handle, creates and uploads a correctly sized new
native surface, and retires the old handle **only after the grouped frame
Commit succeeds**. This avoids a visible empty child caused by a premature
RemoveVisual/Commit. Replacing an image at the *same* dimensions reuses
the native handle. Logical child identity, local bounds, Z order, picking and SWT
Image ownership never change as a side effect of allocation.

The entire native group admission is guarded against **nested SWT/backend
callbacks**, from capability probing through image allocation, pixel upload
and grouped frame submission. Group-local child mutations advance a primitive
revision. After external callbacks the bridge checks the live composition,
backend, requested group, revision, borrowed Image and native handle. A
retired owner, stale child, superseded image, or deferred native resync cannot
publish the old frame. Native exceptions retire staged current-composition
handles on the normal original-owner fallback lane and propagate to callers;
no general exception swallowing or alternate renderer is added.

The original SWT JUnit `RecordingNativeLayers` mock now validates actual
source pixel counts and group-frame borrowed handles. Regressions cover 8x8
to 16x12 replacement in one `beginUpdate/endUpdate` batch, exactly one
old native surface release after grouped Commit, no repeated upload on root
movement, unchanged
group-child hit identity, and callback mutation/exception cleanup during
native upload, plus a failed replacement Commit that disposes both old and
newly allocated surfaces. These are **Java/UI-layer native submission tests**, not
DirectComposition pixel proof.

A successful native group Commit can still be logically stale when a
synchronous backend callback mutates the SWT group while it returns.
The bridge records that committed native tree as active for cleanup,
refuses to promote the stale Java scene, and sends a zero-layer native
frame before restoring the painted pixels. A recording-backend test
checks this exact callback, native reset, released image handles, logical
child hit identity and caller-owned image lifetime.

Required gates remain full SWT/JDT/JUnit compilation, Maven/OpenRewrite
fixed-point replay and source drift refusal, real Windows MSVC/DWM tests,
`-Xcheck:jni`, device-loss/multi-Display handle cleanup and native resource
budgets. No benchmarked FPS or GPU latency result is implied.
