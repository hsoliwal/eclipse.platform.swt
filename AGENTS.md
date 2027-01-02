# Start here: M3 and MOP in one page (owner, 2026-12-20)
<!-- MOP-SIMPLE-CORE-PREAMBLE-2026-12-20-1 -->
<!-- MOP-ONE-SCOPE-PER-LLM-PASS-2026-12-20-1 -->
<!-- MOP-STUB-LOG-FILL-2026-12-20-1 -->
<!-- MOP-LOCAL-CHROME-LLM-2026-12-20-1 -->
<!-- MOP-EASE-RECORD-2026-12-20-1 -->

Everything else in this file is detail. **LDD (SYNEXIA-LDD-PROGRESSIVE-SCAFFOLDING-1):** Start from a chat prompt or TODO as a candidate, not an approved contract. Seal the public contract and scope, scaffold top-down (repository → project → module → package → file → class → method; inventory imports and caller/callee edges), and log each down/up review handoff and bounded observed behavior. Atomize and patternize only when behavior, effects and public interfaces are preserved. Fold code and docs upward after independent diff, lint, compile, tests and runtime checks; missing evidence stays NOT_RUN. Keep raw logs and exact source pins; MOP/M3 and CPULLM summaries are navigation only. No stub, summary, unchecked dependency or model output can approve promotion. This applies to repository, nested project and agent guidance without overriding stricter rules. The work itself is one loop:

1. **Pick one unit:** a file, package, module, project or recipe, at a pinned revision. One LLM
   pass works on one unit and never edits a file outside it.
2. **Pack it:** the unit's bytes and hashes, its parent's public contract, the rules that apply,
   the gates, and earlier evidence for the same input.
3. **Run one pass:** an existing recipe first, the local Chrome model next, a larger model only for
   what is left. A model answer is only a candidate; the gates decide. New code and refactoring: a
   recipe scaffolds stubs that log every call and state WHAT the method does, HOW, WHY, IN, OUT,
   EFFECTS, COST and EXAMPLES; a driver runs them; each body is synthesized from that description
   and its logged examples, one method per pass, and enters the source only through a recipe.
4. **Gate it:** a gate that did not run, for any reason (not configured, skipped, no runner), has
   the result NOT_RUN: never FAIL, never PASS. Other results are PASS or FAIL. Run diff, lint,
   compile, tests, runtime, in that order, never failing fast (Maven `-fae`).
5. **Record it:** if this input and pass were already recorded, reuse that result instead of
   rerunning; otherwise keep the new one. Summarize a log cheapest first: compiler codes first,
   then CAESAR goal classes, regex rules, Luhn ranking, and a model last.
6. **Widen** to the parent unit only when every child passed.

Recipes do two things to the code they read: they atomize it and patternize it. The same hand edit
in more than two units becomes a recipe. A recipe bug is fixed in the recipe, with a JUnit that
fails before the fix and passes after; the fixed recipe then runs on every copy of the bug, and a
second run on its own output changes nothing.
Agents: one session commits; each helper prepares one unit's candidate and never commits. Model
sessions and worker threads come from the measured CPU, RAM, GPU and VRAM, never a fixed number.
Kept easy on purpose: each way M3 was made easy for LLMs is recorded with its reason. Add to it;
never remove without the owner's dated decision. This page stays first and under 40 lines.

Full rules: owner invariants SYNEXIA-MOP-SIMPLE-CORE-1, SYNEXIA-MOP-ONE-SCOPE-PER-LLM-PASS-1,
SYNEXIA-MOP-STUB-LOG-FILL-1 and SYNEXIA-MOP-LOCAL-CHROME-LLM-1, kept with `tools/mop/mop.py` in the
owner's private Synexia workspace. This repository's own rules, licences and history stay in force;
never rebase or force-push the default branch; licensing is the owner's call. Policy record only:
not evidence that any code here has been processed or verified.

## Fix bugs from the log (owner, 2026-12-25)
<!-- MOP-LOG-FIRST-FIX-2026-12-25-1 -->
Bugs are fixed with the same drill-down logging that scaffolds new code. Reproduce the failure
(red) on the pinned revision in a scratch copy. Add test-only debug probes, log lines at the failing
unit's boundaries: entry, exit, each branch, each input and output, each dependency call. Rerun
only the failing case and summarize its log cheapest first. Fix at the first divergence, the first
logged line that breaks the contract: in the owning recipe or unit, entering the source only
through a recipe, with a test that fails before the fix and passes after. Keep the log and its
summary as evidence; remove the debug-only lines before review. A log line never changes behavior.
Unresolved stubs HOLD, never fake success. Full rule: owner invariant SYNEXIA-LDD-1,
sections 11 and 12, kept with the invariants above.

# AGENTS.md - Eclipse SWT Guide for AI Tools

## Clean output rule (owner directive, 2026-11-14) - read first

This rule overrides any older text in this file.

- This fork is clean output: one coherent Eclipse SWT repository. M3 work lives
  inside the project's own classes and packages, written the way the project
  writes its code. It is not stamped across folders.
- Do not add `m3/`, `.m3/`, `docs/m3/` or `tools/m3*` folders.
- Do not add any of the following. They belong in `hsoliwal/com.synexia`, the
  convergence workspace:
  - qualification bundles;
  - evidence, receipts and benchmark tables;
  - work orders;
  - donor copies;
  - recipe sources or recipe resources.
- Do not add parallel `M3`-prefixed types or `*.m3` packages where an existing
  class owns the behaviour. Change that class in place, keep it internal unless
  the owner admits new API, and follow the project's naming.
- A pull request here contains only the product change, plus its tests in the
  project's own test layout. Put the proof material in the paired `com.synexia`
  pull request and link to it.
- This fork's merged pull-request history shows the intended direction.




## Priority 0 — additive best-of-best API superset, full-history merge custody (2026-11-18)

Before any code merge, preserve the accepted upstream plus fork-specific **backward-compatible superset** (public API/ABI, behavior, fixes, native lifecycle, optimizations and applicable test contracts). Compare competing historical branches, tags and PRs and choose the best *proven* algorithm/implementation; never silently overwrite or delete an earlier accepted capability. Review earliest reachable ancestors through all relevant heads, both merge parents, merged/closed/reverted PRs, rename/delete history and regressions; never rebase `develop`. Record in the canonical Synexia last-checked register a pinned ref/head SHA, checked date, scope, oldest ancestry covered, last verified SHA, PR/branch coverage, lost-code findings, and PENDING/PARTIAL/VERIFIED/HOLD. A new HEAD snapshot is **not** a complete history audit. Source changes remain recipe-first and qualified in Synexia; this clean receiving product accepts executed postimages and product-native tests, not recipe copies or evidence crates. Prefer Apache-2.0 for newly authored separable contributions, but retain original OpenJDK/Eclipse/upstream licenses and NOTICE; LLM rewriting of donor code does not erase copyright or license obligations. Canonical policy: Synexia full-history superset merge (`SYNEXIA-ADDITIVE-MERGE-FULL-HISTORY-20261118`), maintained in the canonical recipe owner (private). Initial 236-repo inventory is PENDING, not a certified historical audit.

## Project Overview

This is the **Eclipse Platform SWT** (Standard Widget Toolkit) repository - a cross-platform GUI library for JVM-based desktop applications. SWT is the foundation for the Eclipse IDE and many other desktop applications.

## Architecture

SWT consists of two main parts:
1. **Java code** - Platform-independent widget implementations and APIs
2. **Native code (C)** - Platform-specific implementations using native windowing systems

### Platform Support
- **Linux**: GTK3 (stable) and GTK4 (experimental)
- **Windows**: Win32 API
- **macOS**: Cocoa

### Key Components
- `bundles/org.eclipse.swt` - Main SWT bundle with Java and native code
- `bundles/org.eclipse.swt.svg` - SVG support
- `bundles/org.eclipse.swt.tools` - Build and development tools
- `binaries/` - Platform-specific binary fragments
- `examples/` - Example code and snippets
- `tests/` - JUnit tests

### Native binaries

This repository uses Git Large File Storage (LFS) to store precompiled native binaries.
The `.gitattributes` file specifies which files are stored using LFS.

If Git LFS is not installed and configured the LFS pointer files are not resolved on checkout and the binaries have to be compiled locally.
For that, see the `Build Commands` section below.

**NOTE**:
For GitHub Copilot agent sessions Git LFS checkout is disabled.

Cross-compiling binaries for operating systems other than the one currently in use is not possible, just as testing code for other platforms is not possible.
If you make changes to code (Java or native) for other platforms, the binaries cannot be rebuilt and the changes cannot be tested locally.
Instead, rely on the GitHub PR workflows created for each platform to test the changes.

## Build System

### Technology Stack
- **Build Tool**: Maven with Tycho plugin
- **Java API/runtime minimum**: JavaSE-21 per `bundles/org.eclipse.swt/META-INF/MANIFEST.MF`.
- **CI build JDKs**: the current `.github/workflows/maven.yml` matrix configures Temurin Java 21 and Java 25; runtime compatibility requires successful source-bound execution for each claimed platform.
- **Supported Architectures**: x86_64, aarch64, loongarch64, ppc64le, riscv64

### Build Commands
```bash
# Build the entire project
mvn clean verify

# Skip tests
mvn clean verify -DskipTests
```

### Building native binaries

See `bundles/org.eclipse.swt/Readme.md#building-native-binaries` for instructions how to build the SWT native binaries.

**CRITICAL**: Files like `os.c`, `os_stats.c`, `os_stats.h` are **auto-generated**. Never edit them directly!
Instead: modify Java source (e.g., `OS.java`), regenerate the C files, then run the native build command above.
To regenerate without the Eclipse IDE, run at the repository root:
```bash
mvn --non-recursive -Pjni-generator exec:exec@run-jni-generator
```
The pull-request checks run this command and fail if the committed generated files are outdated.

**CRITICAL**: Never commit any built native binary files to git. These are built and committed by the CI. This includes:
- Linux: `libswt-*.so`
- MacOS: `libswt-*.jnilib`, `libswt-*.dylib`
- Windows: `swt-*.dll`

See `docs/*.md` and `bundles/org.eclipse.swt/Readme*.md` files for detailed instructions.

Usually only the native binaries of the targeted platform can be built locally.

## Coding Standards

### Java Code
- **Indentation**: Tabs (as per Eclipse project conventions)
- **Line Length**: Keep lines reasonably short, no strict limit
- **Naming**: Follow standard Java conventions (camelCase for methods/variables, PascalCase for classes)
- **Comments**: Use JavaDoc for public APIs; inline comments where needed for clarity
- **Assertions**: Use assertions for runtime checks (enabled in tests, disabled in production)

### Native Code (C)
- **Platform-specific**: Code goes in platform folders (gtk/, win32/, cocoa/)
- **JNI**: Communication between Java and native code uses JNI
- **OS.java**: Central file for native method declarations
- **Never commit built binaries** (`*.so`, `*.dll`, `*.jnilib`, `*.dylib`) — They will be built and committed by the CI.

### Code Organization
- Platform-independent code: `bundles/org.eclipse.swt/Eclipse SWT/common/`
- Platform-specific code: `bundles/org.eclipse.swt/Eclipse SWT/{gtk,win32,cocoa}/`
- JNI layer: `bundles/org.eclipse.swt/Eclipse SWT PI/{gtk,win32,cocoa}/`
- Emulated widgets: `bundles/org.eclipse.swt/Eclipse SWT/emulated/`

### OSGi Bundle Dependencies
SWT is an OSGi bundle. Check `bundles/org.eclipse.swt/META-INF/MANIFEST.MF` before using external classes.
If needed, add packages to `Import-Package` or `Require-Bundle`.

## Testing

### Running Tests
```bash
# Run all tests
mvn clean verify

# Run specific test class (append `#testMethodName` for a single test)
mvn verify -pl :THE_BUNDLE_WITH_THE_ACTUAL_TEST -am -DskipNativeTests=false -Dsurefire.failIfNoSpecifiedTests=false -Dtest=ClassName
```

### Test Location
- Main tests: `tests/org.eclipse.swt.tests/`
- Tests automatically run with assertions enabled

### Writing Tests
- Follow existing test patterns in the repository
- Platform-specific tests should be in appropriate fragments
- Use JUnit for all tests

## Development Workflow

### Making Changes

1. **Java-only changes**: Can be tested without rebuilding natives
2. **Native changes**: Require rebuilding the platform-specific binary fragment
3. **Cross-platform changes**: Test on all affected platforms

### Pull Request Guidelines
- Sign the Eclipse Foundation Contributor License Agreement (CLA)
- Ensure all tests pass
- Follow the contribution guidelines in CONTRIBUTING.md
- Reference related GitHub issues

### CI/CD
- GitHub Actions runs builds on Linux, Windows, and macOS
- The current matrix configures Java 21 and Java 25 on Linux, Windows and macOS. The declared JavaSE-21 runtime minimum requires successful Java 21 compatibility evidence before release.
- A test source not selected by `AllTests` (or a documented focused CI lane) is not executed coverage. Run `python3 tools/release/audit_suite_inventory.py --root . --strict` to audit the full default-suite graph; the release mode additionally requires no remaining omissions.
- Native, GUI, Javadoc, JNI, resource/disposal, and executed Surefire evidence must pass on every claimed platform. Keep missing or disabled lanes PENDING.
- All required tests must pass before merge

## Important Files and Patterns

### Key Files
- `OS.java` - Central native method declarations for platform integration
- `Display.java` - Main event loop and display management
- `Widget.java` - Base class for all widgets
- `Control.java` - Base class for all controls

### Common Patterns
- **Resource Management**: Always dispose of SWT resources (Display, Shell, Image, etc.)
- **Threading**: UI operations must run on the UI thread (use `Display.asyncExec()` or `Display.syncExec()`)
- **Event Handling**: Use listeners (typed or untyped) for event handling
- **Layout Management**: Use layout managers (GridLayout, FillLayout, etc.) instead of absolute positioning

## Platform-Specific Considerations

### GTK (Linux)
- Communication from Java to C happens through `OS.java`
- GTK3 is stable; GTK4 is experimental
- Can be toggled using `SWT_GTK4` environment variable
- See `docs/gtk-dev-guide.md` for comprehensive GTK development guide

### Windows
- Uses Win32 API
- WebView2 support available (see `Readme.WebView2.md`)
- Platform-specific code in `win32/` directories

### macOS
- Uses Cocoa framework
- Supports both x86_64 and aarch64 (Apple Silicon)
- Platform-specific code in `cocoa/` directories

## Resources

- **Main README**: [`README.md`](README.md)
- **Contributing Guide**: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- **GTK Development Guide**: [`docs/gtk-dev-guide.md`](docs/gtk-dev-guide.md)
- **GitHub Discussions**: Use for questions and general discussions
- **GitHub Issues**: Use for bug reports and feature requests

## Critical Development Rules

### Resource Disposal
**YOU MUST DISPOSE:** `Image`, `GC`, `Cursor`, `Region`, `Path`, `Pattern`
**Auto-disposed (no manual disposal needed):** `Color`, `Font` (as of recent SWT versions)
**DO NOT DISPOSE:** System colors/fonts, `ImageRegistry` images, Display/Shell (framework-managed)

```java
Image image = new Image(display, 100, 100);
try {
    // Use image
} finally {
    image.dispose();
}
```

### Threading
**All SWT code must run on the Display thread!**
```java
display.asyncExec(() -> button.setText("Updated"));
```

### Adding GTK Functions
1. Add native method declaration to `OS.java` with JavaDoc annotations (`@param cast=`, `@method flags=dynamic`)
2. Regenerate `os.c` and friends: `mvn --non-recursive -Pjni-generator exec:exec@run-jni-generator` (or clean and rebuild the `org.eclipse.swt` project in the IDE)
3. Rebuild natives: `cd bundles/org.eclipse.swt/Eclipse SWT PI/gtk/library && export GTK_VERSION=3.0 && ./build.sh install`

## Tips for AI Tools

- Always include proper resource disposal in generated code
- Ensure UI operations use `Display.syncExec/asyncExec`
- Platform-specific code goes in `{gtk,win32,cocoa}/` directories
- When adding native methods, declare in `OS.java` first
- Never edit auto-generated files (`os.c`, `os_stats.*`)
- Use snippets in `examples/org.eclipse.swt.snippets/` as reference
- Test cross-platform compatibility
- Check MANIFEST.MF for OSGi dependencies

## Synexia donor-convergence and recipe invariant

For Synexia-origin work, `hsoliwal/com.synexia` owns convergence and the reusable Maven/OpenRewrite
recipe crate, fixtures, pre/postimage seals, provenance and proof receipts. Apply the qualified
recipe to generate SWT changes. Keep the canonical recipe/evidence in Synexia; any target-local
mirror is revision/hash/license pinned. Send target improvements back as new convergence evidence.

SWT may freely reuse eligible Synexia-owned Apache-2.0 code **and recipes**, with their license,
NOTICE, attribution and modification notices. The recipe's license does not relicense existing
SWT/Eclipse code, donor-derived payloads, generated postimages or image assets. Preserve their
original notices. SWT owns API/JNI compatibility, rendering, widget lifetime and platform testing;
no Synexia runtime service dependency is required to reuse the source.

Use compiler/behavior, fixed-point/refusal and native/platform evidence before promotion. For
viewport/resource work include measured CPU, Java heap and native/process memory; row/facade
counts alone are insufficient. Report partial coverage and pending gates explicitly. The canonical
policy is Synexia's convergence model, maintained in the canonical recipe owner (private).

For virtual Tree resource qualification, sample the model actually attached to GtkTreeView via
JNI, including expanded and collapsed states. Report peak native-view rows separately from Java
facade counts. Preserve CPU/RSS/heap budgets and negative controls. Qualifying the explicit logical
model does not qualify or change the default model; distinguish both in evidence and release claims.

Viewport screenshot acceptance must use SWT's own screen-capture API:
`new GC(display).copyArea(image, screenX, screenY)` after UI painting settles. Retain
`Control.print` / control-GC rendering as separately labelled evidence; it cannot stand in for
visible screen pixels. Verify repaint freshness, display-coordinate cropping and overlapping
controls with known pixel oracles and decoded PNGs. Record capture API, bounds, DPI, pixel size,
backend and hashes. Dispose every created GC/Image. Unsupported capture remains an explicit
platform gate; a blank or stale screenshot is not a pass. Keep capture work outside CPU/RSS
measurement intervals and preserve the existing resource budgets.

SWT-VIEWPORT-AUTOMATED-VISION-1: Acceptance is automated; no manual QA or screenshot sign-off is required. Combine SWT native capture, JUnit behavior/pixel assertions, OpenCV persisted-image geometry/repaint/overlap/clip checks and independent heap/RSS/CPU gates. OpenCV must reject blank, stale, shifted, cropped, missing-overlap and clip-leak controls. PNGs are diagnostic evidence, not a substitute for assertions.

Capture-contract qualification must reject hidden/disposed/empty, off-display and ancestor-clipped
targets and invalid thread access. Edge-touching contained bounds remain valid. Exercise all
existing capture paths and deterministic output failures while tracking SWT GC/Image ownership;
prove the observer detects retained Image/GC controls. This complements, and does not replace,
the independent process RSS/heap/CPU qualification. Reuse existing SWT geometry and OpenCV
operators; record algorithm donor-category comparisons without importing unlicensed solutions.

## SWT naming for distilled capabilities

Keep product APIs and generated runtime code in SWT terminology: Canvas, GC,
Image, Control, Table, Tree, ScrolledComposite, ScrollBar, and their existing
packages/contracts. Adapt donor ideas into these owners; do not introduce Swing
widget/facade names or a second toolkit naming layer. Donor names belong in
provenance. Preserve already-existing interoperability APIs and third-party
notices; this rule does not authorize renaming or removing compatible APIs.

## Additive historical-convergence owner directive (2026-11-18)

Before a merge, loss repair or API enhancement, survey all accessible commits to history roots, all branches/tags, and paginated accepted/rejected/closed/merged PRs and head/merge refs. Compare actual pre/post class/member/atom source and tests: a merged PR or ancestry alone is not delivered code. Identify and restore lost working APIs, behavior and measured optimizations; never erase history to make a bad commit disappear.

Choose the strongest *compatible* correct algorithms and atoms from every qualifying revision; the outcome is an additive, backward-compatible superset. Preserve source/binary/reflective behavior, callbacks, concurrency, native lifetime, resource budgets and regression tests for this toolkit. All reusable atomization/patternization and Java/Maven/OpenRewrite recipes remain canonically in `hsoliwal/com.synexia`; this product fork receives only legitimate code/test postimages.

Prefer Apache-2.0 for separately original eligible contributions; preserve original upstream and per-file licenses (EPL/GPL/Apache/other), NOTICE, provenance and license exceptions. Algorithmic ideas may be independently reimplemented from lawful specifications, but LLM rewriting copyrighted code does not waive its rights or relevant patents.

Central last-checked checkpoint: the `SYNEXIA-HISTORY-REVIEW-LAST-CHECKED.tsv` register in the canonical recipe owner (private). Record exact checked SHA/date and root/ref/PR coverage; label unverified/lost-source reviews PARTIAL. Do not store history audit bundles in this clean product repository.


## Superset merge and history-audit rule (2026-11-18)

Read [.github/MERGE_RULE.md](.github/MERGE_RULE.md) before changing an existing implementation or integrating any branch or PR.
Preserve the supported additive API/behavior superset and select implementations by correctness, predictability, measured performance, then elegance.
Audit all reachable history back to every root, all branches/tags and all PR states for lost code or regressions; preserve append-only history.
Record actual UTC coverage and remaining work in [.github/HISTORY_AUDIT.tsv](.github/HISTORY_AUDIT.tsv); policy installation is not a completed source-history audit.
Prefer verified Apache-2.0 sources and independent implementations while preserving all existing third-party rights; LLM rewriting does not remove license obligations.
Detailed private recipe/proof records remain in canonical Synexia; the compact local policy and checkpoint make the rule discoverable here.
<!-- MERGE-SUPERSET-HISTORY-20261118-2 -->

## MOP SDK cross-repository agent read gate (2026-11-18)
<!-- MOP-AGENT-2026-11-18-1 -->
Before any source analysis, refactor, PR, merge, licensing decision, or history checkpoint, also read [AGENT.md](AGENT.md). It governs bidirectional atomization/patternization, documented contract-sealed atoms, additive best-of-best API supersets, complete available-history loss checks, dated last-verified proof, Apache-2.0 eligibility and upstream rights. Existing stronger project-specific and locked-canon constraints remain in force. Installation of this pointer does not establish that a source or historical audit has run.

<!-- m3scale-mop-lock:begin -->
## M3Scale protocol for Machine-Oriented Programming

M3Scale is the scaffolding protocol for Machine-Oriented Programming. FLLDCIM is how the machine moves through it. Apply this protocol to source transformations in this repository.

1. Inventory the project, module, package, file and code element. Identify the observable contract before editing. Extract cohesive private atoms where the caller can compose them while preserving results, effects, evaluation order, exceptions and resource ownership.
2. Prepare independent files in parallel from a sealed baseline. Apply passes serially within each file. Give each pass a bound and record its fixed point, refusal or remaining obligation.
3. Resolve dependencies and affected consumers, including same-package calls and relevant runtime bindings. Use normalized logic hashes, structural hashes and SimHash to nominate reuse. Record pattern roles and the evidence for substitution.
4. Before accepting the combined edits, check each consumer assumption against its provider’s declared guarantees. Bind the combined verification result to the exact source revisions and dependency context. Hold changes with stale or incomplete evidence. Use the repository’s existing review and verification gates for publication.

Policy ID `SYNEXIA-MOP-SDK-CORE-INVARIANTS-1`. Canonical clause SHA-256 `9e649643fd9672b47f0536c4df4394f7bf4b25cce39c4513ae2f439527e80a73` at Synexia revision `43223a4d8673a6c9325de94c28685ee19d27f562`. This local instruction records adoption. Verification of a particular transformation requires its own evidence.
<!-- m3scale-mop-lock:end -->

## Priority 0 — M3Scale / Machine-Oriented Programming code-entry invariant (owner-locked 2026-12-06)

Every change that enters this repository follows owner invariant **SYNEXIA-OWNER-LOCK-M3SCALE-MOP-1**, kept in the private Synexia convergence workspace. M3Scale is the scaffolding protocol for Machine-Oriented Programming, and FLLDCIM is how the machine moves through it.

- **Downward:** project → module → package → file → code element. Extract cohesive behavior into private atoms so each upstream method reads as a composition of private and public atoms, and keep its contract unchanged. Cohesion matters more than line count.
- **Across:** independent files may be transformed in parallel. The unit of independence is the **sealed contract**: API/ABI, behavior, exceptions, state, ordering, concurrency, serialization and resources. A change that crosses it is widened to the parent and verified there.
- **Upward:** rebuild dependencies from imports, then resolved symbols, then runtime evidence. Exact, normalized-logic, structural and SimHash fingerprints nominate reuse candidates. They never prove equivalence.
- **Code becomes protocol:** an admitted atom states what it requires, guarantees and can affect, and what evidence makes substitution safe. Unrecognized structure is recorded as typed residue, never guessed.
- **Parallel candidates, serial truth:** workers produce candidates and proofs. Only verified changes advance shared state, through serial admission and merge commits. No model or agent certifies its own output.
- **Verification order:** diff → linter → compile → tests → runtime. Results are recorded literally as PASS, FAIL, HOLD or NOT_RUN.
- **History decides:** inventory history and every PR state before changing an owner, preserve the additive superset, and restore lost code from exact history.

Existing license, provenance, custody and repository-specific rules stay in force. This pointer is a policy record, not evidence that any code has already been transformed or verified.

<!-- BEGIN SYNEXIA-LDD-INVARIANT-1 -->
## Owner invariant — LDD: Log-Driven Scaffolding Development (2026-12-24)

LDD is mandatory for new development, repair, atomization and patternization, in addition to existing M3/MOP, recipe-first, consolidation-first and acceptance rules. It applies to human and agent work. A chat prompt, TODO, issue or accepted FAQ is a work input, not evidence of an implemented contract.

1. **Establish the truth first.** Pin the source revision, prompt/TODO identity, scope, existing tests, contracts, callers/callees and known gaps. Document the business intent, interface, inputs/outputs, exceptions, effects, state/lifetime, cost and examples; mark unknowns, conflicts and assumptions explicitly. No invented behavior or automatic promotion of model output.
2. **Drill down progressively:** repository → project → module → package → file → class → function/method → imports, dependencies and atoms. Record each scope's owner, parent, requirements and source evidence. Resolve imports, symbol bindings, call boundaries and dependencies with the compiler/AST/LST, not text guesses. Scaffold from the top down in an isolated candidate/fixture; each unresolved body remains a conspicuous failing stub, never a fake successful production implementation.
3. **Log at each boundary, down and up.** All new scaffolds and changed method boundaries require structured entry/exit/failure evidence with stable scope/call/parent IDs, source revision, phase and outcome. Use the project's logging/tracing facility, bounded diagnostics and redaction; never log raw secrets, personal data or arbitrary argument/result payloads. Instrumentation must preserve semantics, performance budgets, exceptions, ordering and lifetime; no logging-induced behavior changes. Logs establish observed facts only; missing observations are UNKNOWN, not proof of correctness or absence.
4. **Make each unit self-sufficient within its contract:** document caller/callee obligations, inputs, outputs, pre/postconditions, effects, errors, dependency ownership, concurrency and examples; atomize cohesive internal logic and patternize repeated structures through qualified, reusable recipes. Preserve external signatures, public contract and behavior unless separately approved. Tests for reusable recipes and retained counterexamples are mandatory; no unresolved stubs in delivered production paths.
5. **Drill up and reconcile:** atom/method → class/file → package → module → project → repository (and consuming repositories). Keep linked documentation synchronized in both directions. Verify caller/callee and dependency closure and run diff, lint, compile, regression tests and runtime gates as applicable. Record PASS/FAIL/NOT_RUN independently; do not report an unrun gate as pass. No widening or promotion while a required child gate fails or is unrun; retain all failures and residuals.
6. **CPU-first evidence and refinement:** use the existing MOP/M3 orchestration, build-log signals and CPULLM extractive/hierarchical/Luhn summarizers where available, pinned to input/tool revisions. Keep byte/hash-indexed sources, diagnostics, coverage/residuals and append-only receipts. Summary and LLM results are candidates, never acceptance evidence on their own. Reuse exact-input receipts, refine recipes/tools from verified failures, and require deterministic replay/idempotence where applicable.
7. **Delivery:** keep scoped, additive changes and preserve existing instruction files and contracts. No force-push, rebase or squash of protected append-only development history. Reconcile with the canonical owner before publishing reusable recipes/tools; product repositories receive qualified outputs, not unverified donor code. If shared tools or gates are unavailable, record the limitation and keep work unqualified.

This invariant governs implementation and documentation; it does not supersede stricter safety, privacy, licensing, repository-specific constraints or required approval gates.

<!-- SYNEXIA-LDD-DEBUG-CONSOLIDATION-20261225 -->
**Consolidation-first debug and repair (2026-12-25; SYNEXIA-LDD-1).** Applies to every project and module, including bugs, docs, requirements, proposals, tests and process changes. Before new work, reconcile the local source, history, tests, recipes and catalogues; reuse/configure/bridge the qualified owner first. Fork or build only for a documented gap with compatibility and license checks. Scaffold only missing behavior; a reached stub stays unimplemented and blocks the affected callers and ancestor scopes, not unrelated passing scopes. Use the project's existing tracing/test facilities to capture a bounded, redacted, source-pinned observation at the first failing boundary. A log localizes the problem; an independent red/green test verifies the fix. Preserve local gates and contracts, replan if source or relevant dependency edges drift, and remove debug-only instrumentation before admission. Prefer an existing small Maven goal where applicable. Use deterministic M3/MOP CPU extraction/summarization first; use bounded CpuLLM only for typed residue. Deposit only permitted evidence; a policy update does not establish execution or release qualification.
**LDD debugging and regression loop (2026-12-25).** Apply the same FLLDCIM/MOP/M3 traversal to bugs, enhancements, documentation, proposals, SDK glue and the development tools themselves. Begin with a pinned reproducible observation or a typed unresolved requirement. Record the expected outcome, actual outcome and failure fingerprint. Use the existing logger, debugger, test harness or build-log owner to place bounded, redacted diagnostic probes at the project, module, file, method and relevant atom boundaries. Follow actual callers, callees and dependencies and refine the smallest scope that distinguishes the same failure from success. Keep working behavior intact; stubs are only for missing behavior or isolated test doubles, and a reached unfinished stub fails explicitly. Retain the original failure and trace, compare the recipe-emitted candidate against the same stimulus and acceptance oracle, then re-run affected behavior, caller closure and parent gates bottom-up. Use existing MOP/M3 deterministic tools and extractive or hierarchical CPULLM summaries before sending typed residuals to a model. Debug text, assertions and summaries are observations, not independent verification. Preserve append-only receipts and counterexamples, record unobserved paths and unrun gates, and deposit authorized evidence in canonical Synexia, GitHub and Drive. Every nested agent instruction inherits this rule; repository-local stricter rules still apply.

**FAQ-Driven Development (M3-FAQDD).** Carry each work question as a stable, source-bound FAQ requirement with its answer or explicit unknown, observable acceptance and counterexamples, owning scope, dependencies, current test and evidence references. Reconcile the FAQ and documentation with execution facts from the same LDD traversal. Independent acceptance evidence is required at every affected boundary.

<!-- END SYNEXIA-LDD-INVARIANT-1 -->


<!-- M3-DCD-LDD-1:2026-12-26 -->
## M3-DCD-LDD-1 — mandatory donor-first / debug-log development across modules
For bugs, docs, proposals, enhancements, refactors, tests and process changes, pin donor implementation/license/API/fixture before coding, then reuse > compose > bridge > adapt > fork > new code for typed residual only. M3/MOP FAQDD LDD CPU-first parser/index/dedup and Luhn/Sumy, bounded untrusted CpuLLM residue. Drill project>module>package>class>method>import/caller/callee, scaffold typed WHAT/HOW/WHY/IN/OUT/EFFECTS/COST/EXAMPLES stubs and controlled structured debug logs (correlation/span/hash/redacted shape/branch/outcome/elapsed); compare good/bad traces for earliest contract divergence. Independent bottom-up diff/lint/compile/tests/runtime/license/privacy gates, NOT_RUN!=PASS; logs are not proof. Preserve upstream and nested stricter invariants, Maven-first and OpenAPI for established HTTP, refine recipes and deposit permitted evidence to GitHub/Drive without archives.
<!-- /M3-DCD-LDD-1:2026-12-26 -->

<!-- SYNEXIA-LDD-2026-12-24:BEGIN -->
## Mandatory LDD — Log-Driven Scaffolding Development

Applies to every task, repository, project and agent, including a natural-language chat prompt or TODO. Reconcile existing work and pin the contract, source, task and applicable rules first. LDD extends the existing M3/MOP stub-log-fill invariant (SYNEXIA-MOP-STUB-LOG-FILL-1); it does not replace existing laws.

- **Drill down:** repository → project → module → package → file → class → function/method → resolved imports, symbols and caller/callee contracts. Scaffold progressively and add structured entry/exit/error/effect evidence and documentation at each level, without changing existing signatures or behavior. Atomize and patternize through tested recipes. A new unimplemented stub must fail explicitly; never return fabricated success.
- **Drill up:** verify the leaf and its real callers/callees, then reconcile file → package → module → project → repository and cross-repository consumers. Update documentation and traceable summaries at every boundary. Never widen or promote over failed, missing, stale or untested required evidence.
- Each method packet is self-sufficient: identity, WHAT/HOW/WHY/IN/OUT/EFFECTS/COST/EXAMPLES, contract, resolved dependencies, caller assumptions, behavioral evidence, gate requirements and unknowns; one bounded unit per pass. Reuse MOP/M3 CPU-first tools (BLLSE, CAESAR, lexical/AST signals, regex and CPULLM/Luhn summarizers); local model for typed residue only.
- Logs are observations, not proof. Preserve original evidence and source hashes; use digests/redaction, bounded capture and test-only scaffolding; never ship instrumentation or stubs in product postimages. Model outputs remain candidates; promote through tested recipe fixed point and independent diff → lint → compile → tests → runtime gates, with NOT_RUN distinct from PASS and FAIL.
- Retain append-only source-pinned receipts, counterexamples and reviewed improvements to the process. Preserve repository-specific rules, licensing, ownership, single-writer leases, NRD and product/convergence boundaries. No history rewrite. Policy presence does not certify execution.

Canonical owner: Synexia, SYNEXIA-MOP-STUB-LOG-FILL-1, LDD extension dated 2026-12-24. This portable rule is binding even when private canonical files are inaccessible.
<!-- SYNEXIA-LDD-2026-12-24:END -->

<!-- MOP-CONTRACT-BASE-CONCRETE-2026-12-27-1:BEGIN -->
## Owner invariant — Interface / abstract base / concrete implementation (2026-12-27)

For every software unit, including existing or new implementation, bug fixes,
tests, tools and recipes, explicitly account for the **contract/interface**,
**shared abstract implementation** and **concrete implementation**, in that
scaffolding order where each is necessary. Reuse existing owners first.
Record each role's owner or a justified absent, inapplicable, refused or
unresolved disposition. Use language-native equivalents; do not manufacture
empty interfaces, wrappers, bases or fake implementations.

Apply LDD (contract first, shared behavior second, concrete behavior last),
MOP/M3 atomization and patternization, recipe-first and independent gates.
A pass gets one contract-sealed implementation slot. Preserve existing
inheritance, public API/ABI, behavior, reflection, serialization, dispatch,
native contracts, resource ownership and all stronger local requirements.
Composition is preferable where inheritance is incompatible. Inventory and
qualify existing code before any transformation; policy is not proof of
conversion or execution.

Canonical owner: SYNEXIA-UNIVERSAL-API-ATOM-PATTERN-EVOLUTION-1, owner addendum
2026-12-27 ([canonical policy](https://github.com/hsoliwal/com.synexia/blob/develop/docs/M3-SCALE/invariants/SYNEXIA-UNIVERSAL-API-ATOM-PATTERN-EVOLUTION-1.md)).
Reuse the existing M3InterfaceAbstractBaseRecipe and class/API evolution
owners in Synexia; public product repositories receive only qualified
postimages and policy pointers. Canonical rollout tracker:
https://github.com/hsoliwal/com.synexia/issues/21625.
<!-- MOP-CONTRACT-BASE-CONCRETE-2026-12-27-1:END -->
