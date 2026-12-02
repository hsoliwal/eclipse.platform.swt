# Mobile game-framework input convergence for SWT and Nebula (2026-12-02)

This source-first change introduces a dependency-free, Java 21 native-input
normalization layer for the *existing SWT owner*, not a new GUI toolkit or
event loop. Nebula can reuse the same internal kernel through SWT once an
optional widget input adapter is independently qualified.

## Concrete donors and scope
- libGDX `InputProcessor`: touchDown/touchDragged/touchUp callback semantics,
  pointer indices and gesture detector composition. The new bridge accepts
  primitive callback values; no libGDX jar or copied donor code is required.
- SDL3: normalized per-finger touch coordinates and per-window dimensions,
  with a direct primitive callback mapping; no SDL runtime dependency.
- Android MotionEvent/iOS touch batches: atomic multi-finger move frames
  via a single primitive-array call, avoiding sequential pinch artifacts.
- bgfx, Metal, Vulkan, Godot: *future optional rendering/lifecycle donors*,
  not yet wired into this input-only change. Replacing SWT's focus/layout,
  accessibility, event loop or NativeLayers is out of scope.

## Native/SWT contract
`GamePointerGestures` owns at most 16 stable pointer IDs and their last
physical coordinates. `GameFrameworkPointerBridge` maps libGDX callback
arguments or SDL3 normalized coordinates, and accepts atomic pointer batches.
Callbacks deliver pan translation, two-contact centroid/scale/rotation, or
bounded final release velocity; membership changes rebase the gesture.
Invalid/stale/nonfinite/duplicate/out-of-capacity events are rejected before
mutating the pointer array. After construction the hot path uses only primitive
arrays, without one object per pointer event.

The SWT Display thread and widget receiving the input continue to own thread
affinity, DPI transforms, focus, capture, screen-reader semantics, and widget
disposal. Game engine input is an *optional ingress*, not a replacement SWT
event dispatch. No mobile OS backend or actual native GPU widget is claimed.
No native DLL/JNI/NDK or platform entitlement is required to build the
Java 21 proof. SDL3 finger IDs and libGDX pointer indices must use separate
bridge instances or a caller-managed namespace.

## Gates
This PR includes a standalone Java 21 compiler/run proof in the original SWT
native-safety testing tree and a targeted GitHub Action. User-facing bridge
installation to LayeredViewport/Nebula is a separate guarded integration
because mixed painted/native controls and gesture ownership must be handled
on the SWT UI thread. Android/iOS touch, permissions, surface lifecycle,
text/IME/accessibility and native framerate tests remain NOT_RUN.

Source provenance: concepts only, no copied third-party engine implementations.
Retain upstream copyright/license notices if adding future donor source.

## Exported SWT/Nebula facade

The existing exported org.eclipse.swt.custom package now also contains
`GameViewportInput`. Its Listener exposes only primitive pan/transform/release
callbacks and no internal viewport types. Both SWT custom widgets and Nebula
widgets can construct it without importing org.eclipse.swt.internal.viewport
(which is an implementation detail and may not be an exported OSGi package).
One facade can be attached per viewport/control and must be disposed by
dropping the owner reference and cancelling the active gesture before closing
the SWT Display. It does not install SWT TouchListeners automatically.

The targeted GitHub Java 21 workflow compiles this facade and executes a
second standalone smoke test. No game framework/runtime is required.

## SDL3 tuple-identity and outside-window fix (2026-12-02)

SDL3's actual event identifier is the pair (touchID, fingerID), and its
normalized x/y fields are explicitly **not clamped** to [0,1]; letterboxed
and out-of-window motion may legitimately report negative or >1 values.
The original finger-only API retains its raw ID behavior so existing
motionFrame users are unaffected. The new sdlFinger(...) overload carries
the full touch-device/finger tuple through a bounded 16-slot internal
namespace and does not alias libGDX's positive pointer indices. A stale
release leaves its slot allocated; cancellation clears all slots, without
inventing a release/fling. Out-of-window coordinates still obey the
underlying finite ±1,048,576 physical-pixel guard.

The public SWT custom facade exposes the same additive overload to
Nebula. Two independent Java 21 regression mains cover duplicate finger
numbers on separate devices, negative and >1 normalized coordinates,
reentrant-safe release ordering, stale time rejection, cancellation and
the public facade. Tests use only original Java classes and do not load
the SDL3 library. Native SDL3, window/surface/DPI and Android/iOS runtime
integration remain separate qualifications. Upstream contract:
https://wiki.libsdl.org/SDL3/SDL_TouchFingerEvent
