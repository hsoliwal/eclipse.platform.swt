# Native inset and outset borders

Controls that already have a native frame can select an inset, outset or
etched appearance for that frame. The API is the opt-in Control relief
property:

```java
Composite panel = new Composite(parent, SWT.BORDER);
panel.setBorderRelief(SWT.SHADOW_IN);  // Sunken edge.
panel.setBorderRelief(SWT.SHADOW_OUT); // Raised edge.
panel.setBorderRelief(SWT.DEFAULT);    // Restore the original platform edge.
```

`Control.getBorderRelief()` initially returns `SWT.DEFAULT`. The setter accepts
`SWT.DEFAULT`, `SWT.SHADOW_NONE`, `SWT.SHADOW_IN`, `SWT.SHADOW_OUT`,
`SWT.SHADOW_ETCHED_IN` and `SWT.SHADOW_ETCHED_OUT`. Any other value raises
`SWT.ERROR_INVALID_ARGUMENT`. `Control.getBorderStyle()` and
`Control.setBorderStyle(int)` are aliases of `getBorderRelief()` and
`setBorderRelief(int)`. There is one relief state and one renderer per
platform.

A second, separate property changes only the appearance of an existing
border and never its geometry: `Control.setBorderBevel(int)` and
`Control.getBorderBevel()`, from SWT #534. It is described in
[Appearance-only bevel](#appearance-only-bevel-setborderbevel) below, with a
comparison of the two properties.

The full contract is in [native-border-relief.md](native-border-relief.md),
whose backend table is reconciled with master's code. Its "API and
precedence" section says that `SWT.SHADOW_NONE` removes only the
supplemental relief and that `WS_BORDER` may remain; master's code does not
do that. On Win32, `SWT.SHADOW_NONE` removes the whole native edge,
including `WS_BORDER`, as the Win32 row below and the Win32 sections of
[M3_NATIVE_CONTROL_BORDERS.md](M3_NATIVE_CONTROL_BORDERS.md) describe.
Those Win32 sections also describe the interaction with
`Composite.setBevelBorder(int)`. Both files now describe master's Cocoa bezel-band relief. This page keeps the
user-facing notes of SWT #534 that hold under master's code, and documents
the Win32 and GTK frame-owner details added together with it.

## Method values, not constructor styles

These are individual **method arguments**. They must not be ORed into an
arbitrary widget's constructor styles: SWT reuses those bit values for other
widget-specific features. Existing `Group`, `Label`, and `CLabel` constructor
shadow behavior is unchanged.

## The frame stays where it is

The border belongs to the stationary native frame. A `Canvas` or
`LayeredViewport` continues scrolling and painting inside its existing client
area. This API does not create a wrapper control or a border object per item.
Outset describes the shading direction; it does not paint outside the
control's allocation.

## Native frame owners

| Backend | Frame owner and rendering |
| --- | --- |
| Win32 | The control's existing HWND. `Control` saves the original edge bits on the first override. All four visible values select `WS_EX_CLIENTEDGE`. `SHADOW_IN` is that native client edge. Direct `Composite` and `Canvas` repaint it with their existing `DrawEdge` bevel painter. On other controls, `SHADOW_OUT` and the etched values draw `OS.DrawEdge` (`EDGE_RAISED`, `EDGE_ETCHED` / `EDGE_BUMP`) over the client edge after the native non-client paint. `WS_EX_WINDOWEDGE` is not used, because Windows clears it on a child window without a dialog or sizing frame. `SHADOW_NONE` removes the whole native edge: the extended edge bits and `WS_BORDER`. `getBorderWidth()` reports the selected edge, and a layout is requested only when that width changes. A `Shell` or `Decorations` created with `SWT.TITLE`, and any other window with a native caption (`WS_CAPTION`), refuses every value except `SWT.DEFAULT` with `SWT.ERROR_NOT_IMPLEMENTED` before any native change, because its frame is the window caption. This also holds while `Shell.setFullScreen(true)` has removed the caption. The selection never clears `WS_BORDER` while `WS_DLGFRAME` is set. A captionless `Shell` or `Decorations` accepts every value. `SHADOW_OUT` and the etched values are also refused when the border handle is a different window than the control (a `Tree` once it has created its header parent window). |
| GTK 3 and GTK 4 | A per-Control CSS provider, separate from the colour provider, attached to `borderHandle()`. That is the `GtkScrolledWindow` for a `Scrollable` that has one (for example a bordered or scrolling `Composite` or `Canvas`, `Table`, `Tree` and multi-line `Text`), and the `GtkEntry` / `GtkSpinButton` itself for single-line `Text` and `Spinner`. |
| Cocoa | Relief is drawn over the existing `NSScrollView` bezel of a bordered `Scrollable`. The etched values need at least two points of bezel on each side. `SHADOW_NONE` and other frame types refuse with `SWT.ERROR_NOT_IMPLEMENTED`. |
| Mobile (Android, iOS) | Delegated to `MobilePlatform.setBorderRelief`. A transport that does not support a value refuses it with `SWT.ERROR_NOT_IMPLEMENTED`. |

### GTK single-line Text and Spinner

`Spinner` and single-line `Text` now override `borderHandle()` to return their
own entry widget, and multi-line `Text` keeps the `Scrollable` owner. Neither
widget creates a `GtkScrolledWindow`, so `Scrollable.borderHandle()` already
resolved to the same widget. The overrides pin that owner explicitly and do
not change which widget receives the CSS today.

### Win32 custom-colored frames

With custom colors, `DateTime` and `TabFolder` paint their own `SWT.BORDER`
frame instead of the themed one. Once an explicit relief is selected
(`getBorderRelief() != SWT.DEFAULT`), both skip that custom frame, on screen
(`WM_NCPAINT`) and when printed (`WM_PRINT`), so the selected relief is what
appears. At `SWT.DEFAULT` their custom frame is unchanged.

### Win32 printing

Direct `Composite` and `Canvas` already print their bevel through
`Composite.wmPrint`. Other controls with a raised or etched relief print the
same edge that `Control.WM_NCPAINT` paints on screen: one shared drawing
kernel serves both messages. In `WM_PRINT` the caller's HDC state is saved and
restored around the edge. The client area is excluded, and a hidden HWND is
skipped under `PRF_CHECKVISIBLE`, just as the native procedure skips it. Inset
on these controls is the native client edge and still prints through the
native procedure.

## Appearance-only bevel: setBorderBevel

SWT #534 defined a border property with its own state and a strict,
geometry-preserving contract. It first used the name `setBorderStyle(int)`,
which master keeps as the alias of `setBorderRelief(int)`. By the owner's
decision of 2026-12-07 the #534 property is added under its own name, so both
contracts exist side by side:

```java
Composite panel = new Composite(parent, SWT.BORDER);
panel.setBorderBevel(SWT.SHADOW_IN);  // Sunken appearance of the existing edge.
panel.setBorderBevel(SWT.SHADOW_OUT); // Raised appearance of the existing edge.
panel.setBorderBevel(SWT.DEFAULT);    // Show the platform edge and any relief again.
```

`Control.getBorderBevel()` initially returns `SWT.DEFAULT`. The setter accepts
`SWT.DEFAULT`, `SWT.SHADOW_IN`, `SWT.SHADOW_OUT`, `SWT.SHADOW_ETCHED_IN` and
`SWT.SHADOW_ETCHED_OUT`. `SWT.SHADOW_NONE`, `SWT.NONE`, combined and unknown
values raise `SWT.ERROR_INVALID_ARGUMENT`: this property never removes a
border. An explicit appearance needs an existing native border, normally
created with `SWT.BORDER`; otherwise, and on every `Shell`, it raises
`SWT.ERROR_NOT_IMPLEMENTED` (`SWTError`) and keeps the previous selection.
The setting changes appearance only. It preserves the native peer, style
bits, window styles, border width, client area, `computeTrim`, child
placement, scroll bars, input mapping and accessibility identity. Normal SWT
thread and disposal checks apply.

| | `setBorderStyle` / `setBorderRelief` | `setBorderBevel` |
| --- | --- | --- |
| State | One relief per Control; `setBorderStyle` is an alias | A separate bevel field per Control |
| `SWT.SHADOW_NONE` | Accepted; on Win32 removes the whole native edge | `ERROR_INVALID_ARGUMENT` |
| Control without `SWT.BORDER` | May add an edge (Win32 `WS_EX_CLIENTEDGE`) | `ERROR_NOT_IMPLEMENTED`, except a Win32 direct `Composite`/`Canvas` with a `setBevelBorder` bevel |
| `Shell` | Win32 refuses captioned windows and `SWT.TITLE`; a captionless `Shell` is accepted | Every `Shell` refuses |
| Border width and client area | May change; a layout is requested when the width changes | Never change |
| Win32 rendering | Native edge bits; `DrawEdge` for raised and etched | `DrawEdge` inside the existing ring for all four values, on every supported control |
| Mobile etched values | Delegated to the transport | Refused: the one-point border cannot hold two rings |

When both are set, the bevel is drawn last, over the edge that the relief
leaves: Win32 skips the relief kernel and the Composite bevel painter while a
bevel is selected, Cocoa and the mobile backends draw the bevel after the
relief, and the GTK bevel provider is attached at
`GTK_STYLE_PROVIDER_PRIORITY_APPLICATION + 2`, above the relief provider, and
changes only `border-style`. A relief that removes the edge also hides the
bevel, because the bevel never adds one.

| Backend | Bevel frame owner and rendering | Supported appearance |
| --- | --- | --- |
| Win32 | The existing border HWND. `Control.wmNCPaint` and `Control.wmPrint` let the native procedure finish, then draw `OS.DrawEdge` clipped to the native ring; printing restores the caller's HDC. `TabFolder`, `DateTime` and `Composite` printing defer to it while a bevel is selected. | Inset, outset, etched inward/outward. A one-pixel ring clips a two-line edge. |
| GTK 3 and GTK 4 | `borderBevelHandle()`: the `GtkScrolledWindow` of a `Scrollable`, the entry of single-line `Text` and `Spinner`. A separate CSS provider sets only `border-style`. | Inset, outset, groove, ridge when all four CSS border edges are positive. |
| Cocoa | The existing `NSScrollView` bezel, banded after AppKit and the relief painter (`Scrollable.drawRect`). | Inset/outset; etched values need two points of bezel per side. |
| Android | `PeerView` border bands over the whole existing border (`MobilePlatform.setBorderBevel`). | Inset/outset. |
| iOS | `swtDrawBorderBevel` over the whole existing border; native `OS.setBorderBevel`, registered as `setBorderBevel` in `SWTUIKit.m`. | Inset/outset. |

Older `MobilePlatform` transports stay binary compatible through a default
`setBorderBevel` method that refuses an explicit value.

### Constructor bevels are still not taken from SWT #534

SWT #534 also kept Win32 constructor bevels: a direct `Composite` or `Canvas`
created with a `SHADOW_*` style bit drew a native bevel, even without
`SWT.BORDER`, and `SWT.DEFAULT` restored it. Master's `Composite` contract is
that constructor style bits never select a bevel (`SWT.SHADOW_ETCHED_IN` is
also `SWT.NO_SCROLL`), and its tests assert a zero border width for such a
constructor. The two cannot both hold under any method name, so constructor
bevels are not part of this merge. The #534 Win32 test that used them now
selects the same bevels with `Composite.setBevelBorder(int)`, and
`setBorderBevel` accepts a direct `Composite` or `Canvas` whose border comes
from that bevel.

## Acceptance

Java compilation does not establish native platform acceptance, and neither
do portable transport tests. Each backend still needs its own native build
plus runtime checks of rendering, themes, DPI and printing.

Win32 pixel tests now cover the raised and sunken direction of a direct
`Composite` and `Canvas` and the raised direction of a `Button`, on screen and
in `WM_PRINT`, with the caller's GC and HDC state checked after printing
(`Test_org_eclipse_swt_widgets_ControlBorder` in the Win32 tests). The
Win32 `Composite` tests check the client-edge selection for raised relief on
a `Button`, the refusal on a captioned `Shell` and a captioned child
`Decorations` (also while full screen has removed the caption, with the
caption intact after `SWT.DEFAULT`), the accepted relief on a captionless
`Shell`, and the `Tree` refusal once its header parent window exists. A
further test pins a known gap: a relief set on a `Tree` before its header
parent window exists stays on the inner tree handle, and `SWT.DEFAULT` does
not remove it (master behaves the same way for `SHADOW_IN` and etched). The screen half of the pixel
test is skipped, with a message, when the window DC returns `CLR_INVALID`
(no interactive desktop), but only if the control is visible and a shell
pixel outside the control is unreadable too; otherwise it fails. A cross-platform test checks that invalid
values are refused without changing any observable state. The Win32
`DateTime` and `TabFolder` custom-frame paths still have no dedicated pixel
tests for the relief.

The bevel has its own tests. `Test_org_eclipse_swt_widgets_ControlBorderBevel`
in `AllWidgetTests` covers screen pixels, print direction and GC state,
restored default pixels, unchanged client pixels and geometry, children,
selection, tiny controls, invalid values including `SWT.SHADOW_NONE`, the
`Shell` refusal, independence from the relief, and thread and disposal
checks. The Win32 `Test_org_eclipse_swt_widgets_ControlBorderBevel` in
`AllWin32Tests` covers custom-coloured `TabFolder` and `DateTime` screen and
print paths and the override and reset of a `setBevelBorder` bevel with
unchanged trim and window styles. `MobileBorderBevelContractJUnitTest` covers
transport refusal, failure atomicity, unchanged peers and geometry, printing
and lifecycle, and the UIKit renderer harness has inset/outset pixel checks.
None of these tests has been run against this merge.

## GTK explicit relief CSS precedence (review candidate, 2026-11-24)

GTK4 `Group(SWT.SHADOW_IN)` installs a native `frame` CSS declaration at
`GTK_STYLE_PROVIDER_PRIORITY_APPLICATION` (600). The existing explicit
`Control.setBorderRelief` provider originally used the wildcard `*` at
the same priority. Native GTK3 experiments show the observed edge can then
depend on provider insertion order; that is not a deterministic explicit
setter override.

The proposed correction stays in the existing GTK `Control` owner:

- Add the existing `nativeBorderProvider` to the border-owning widget's
  `GtkStyleContext` at `GTK_STYLE_PROVIDER_PRIORITY_APPLICATION + 1`,
  below user CSS priority. Do not add another provider or widget.
- Match that existing widget's CSS class name through the already-bound
  `display.gtk_widget_class_get_css_name(borderWidget)`, preserving
  `Scrollable.borderHandle()` and the direct `Text` / `Spinner` owners.
- Retain `NativeBorderRelief.gtkDeclaration`, the independent color
  provider, `SWT.DEFAULT` clearing, `SHADOW_NONE`, disposal, native
  widget identity, bounds, public APIs and earlier GTK3/GTK4 mappings.

The paired Synexia source-sealed snapshot is PR #19063, CI admission
PR #19105, and GTK3 component qualification PR #19155. The
exact canonical receiver files are `Control.java`, the existing
GTK `AllGTKTests.java` suite selector and the new original-owner
`Test_GtkNativeBorderRelief.java`. This draft applies only those three
postimages, with no JNI change or extra rendering layer.

**Acceptance HOLD:** Native GTK3 C-library testing passed 345 component
assertions with real GtkFrame/GtkScrolledWindow across three installed
themes, but full SWT Java21/25 compilation, OpenRewrite executed LST
fixed point, real SWT GTK3/GTK4 JUnit, X11/Wayland screen pixels, color
and layout parity, provider refcount/lifetime, JNI and Maya regression
have not been established for this receiver revision. A merge requires
actual source-bound CI and platform execution, not this document or
a successful source-hash comparison.
