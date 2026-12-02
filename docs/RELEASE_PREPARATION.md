<!-- SPDX-License-Identifier: EPL-2.0 -->
# SWT M3 fork: release preparation and evidence matrix

Status: **RELEASE HOLD — native execution and qualification required** (2026-11-15).
This fork is a separately qualified SWT product target, **not** an implicit
component of a successfully tested M3JDK21 image. Do not publish a tag or
claim cross-platform compatibility merely because a source branch builds.

## Naming and compatibility boundaries

| Contract | Preserved release identity |
| --- | --- |
| Product | Eclipse Standard Widget Toolkit (SWT), experimental M3 downstream fork |
| OSGi symbolic name | `org.eclipse.swt`, unchanged; do not rebrand it as `com.m3.swt` |
| Java automatic module | `org.eclipse.swt`, unchanged |
| Public Java API | Existing `org.eclipse.swt.*` package names, type/member descriptors and behavioral contracts |
| Required execution environment | `JavaSE-21` in the current bundle manifest |
| CI compiler/test JDK | Java **21 and 25** are configured in the current `maven.yml` matrix; compatibility requires successful execution for each claimed platform |
| Internal M3 implementation | Existing `org.eclipse.swt.internal.*` packages and `M3*` helpers only as explicitly qualified internal owners |
| Native ABI | Platform-specific JNI entry points and generated glue must match Java declarations and the native fragment |
| Licensing | Preserve upstream EPL-2.0 and rights-holder-specific license/NOTICE headers; do not apply another license to upstream files |

Maintain the platform-specific `gtk`, `win32`, and `cocoa` backends,
`META-INF/MANIFEST.MF`, and the Javadoc/API baseline. An implementation
optimization may not change the public symbol spelling, event order,
thread-affinity, disposal rules, accessibility, clipboard/drag-and-drop,
printing or native resource ownership.

The [developer guide](DEVELOPMENT_GUIDE.md) is the build/setup authority.
`AGENTS.md` and the convergence model it refers to, which is maintained outside
this repository, govern recipe provenance and receiving history. Do not copy
donor recipe projects into this public target.

## Executed test coverage, not just test filenames

The current main Maven test module selects `AllTests` in
`tests/org.eclipse.swt.tests/pom.xml`. `AllTests.java` itself has an
explicit `@SelectClasses` list. A test file appearing in the checkout is
**not** evidence that JUnit discovered or executed it.

This preparation change makes the following two tests mandatory:

| Test | Primary purpose | Acceptance requirement |
| --- | --- | --- |
| `Test_ItemBitSetDifferential` | Seeded `java.util.BitSet` parity for sparse/dense/ranged item-state operations, 65,536-position boundaries and next/count queries | Included in `AllTests`, compiled and reported as passed in Surefire XML |
| `Test_ItemBitSetMaximumPosition` | Existing `Integer.MAX_VALUE`, high-container and shift boundary proof | Included in `AllTests`, compiled and reported as passed in Surefire XML |

[`check_release_surface.py`](../tools/release/check_release_surface.py)
fail-closes on manifest naming changes, missing matrix declarations, missing
JUnit sources or missing `AllTests` registrations.
[`check_junit_coverage.py`](../tools/release/check_junit_coverage.py)
reads actual `TEST-*.xml` Surefire results and requires **at least one
successful testcase per required class, with no failed or skipped cases**.
The common platform build workflow now runs this XML gate after Maven; both
static and XML checkers have synthetic refusal tests. Static discovery and
JUnit execution remain different receipts.

### Default JUnit suite coverage inventory

The additional [suite audit](../tools/release/audit_suite_inventory.py)
walks `AllTests` and its nested `@SelectClasses` suites, without treating
commented-out class names as execution. It inventories `Test_*.java` and
`*Test.java` classes in the main JUnit directory and reports the exact source
set, reachable candidates, missing suite references and unreferenced classes.
Run it on the candidate being reviewed; counts from an older checkout do not
describe later tests. Platform-specific bundles and the SWT bundle's own test
folders are outside this scan.

The differential contracts are selected by `AllM3DifferentialTests` through
`AllNonBrowserTests`. The
[reviewed baseline](../tools/release/unreferenced-suite-baseline.txt)
preserves former omissions as historical comments and contains zero active
waivers. Maintain the existing suite graph rather than registering those tests
again.

`--strict` rejects newly unreferenced classes, missing suite members,
deleted baseline sources or obsolete active baseline entries.
`--release` additionally demands **zero** default-suite omissions.
It can pass at *static source discovery* while the product remains on
release HOLD: actual JUnit/Surefire XML, original-SWT recording
comparison, native GUI backends, instrumentation, resource lifecycle and
API/JNI compatibility still require executed evidence.

```sh
python3 tools/release/audit_suite_inventory.py --root . --strict \
  --json-out target/swt-default-suite-inventory.json
# Static source-graph gate only; not a release authorization:
python3 tools/release/audit_suite_inventory.py --root . --strict --release
```

The focused contract tests cover a bounded **M3 sparse-state release slice**.
They do not establish all-widget statement/branch coverage, JNI/native memory
safety, or correctness of every viewport implementation. The suite audit
checks static registration, and the JUnit XML consumer reports observed
testcase counts, failed and skipped class names for each platform. **Proving
the recording-dependent differentials against independent official-SWT
reference runs and collecting exact-source instrumented line/branch coverage
remain necessary for release.** No coverage percentage is inferred from
filenames.

### Registered differential/oracle tests still requiring executed evidence

The nine classes selected by `AllM3DifferentialTests` are **source-reachable**;
that registration does not establish PASS. Eight compare stock SWT recordings
against fork behavior with the same platform, seed and script; the sort/filter
test uses a deterministic in-process Java oracle. Capture the following:

| Source-reachable class | Reference contract and required evidence |
| --- | --- |
| `Test_org_eclipse_swt_widgets_BatchScopeDifferential` | Official unbatched Table/List/Tree edits vs M3 grouped updates, identical public state |
| `Test_org_eclipse_swt_widgets_RowDiffDifferential` | Official item rebuild vs M3 diff/splice, identical items and selection |
| `Test_org_eclipse_swt_widgets_PrefetchDifferential` | Official plain/virtual widget public state after shared operations; internal prefetch-window checks remain separate |
| `Test_org_eclipse_swt_internal_ProxyModelDifferential` | Official virtual Table `SetData` model vs M3 proxy filtered/sorted rows |
| `Test_org_eclipse_swt_widgets_ResidencyDifferential` | Official public Table/List visible rows and counts; internal residency/materialization checks remain separate |
| `Test_org_eclipse_swt_widgets_RowMathDifferential` | Official public Tree preorder vs M3 row/subtree/scroll mathematics |
| `Test_org_eclipse_swt_widgets_ScrollBarModelDifferential` | Official scrollbar getters vs M3 scrollbar state lanes |
| `Test_org_eclipse_swt_widgets_ScrollMementoDifferential` | Official top-index remapping vs M3 save/remap/restore |
| `Test_M3SortFilterDifferential` | Seeded in-process List/filter/sort oracle vs M3 indexed results and mutation behavior |

For each executed comparison, retain the exact source/reference revisions,
backend and machine, command/flags, raw JUnit/recording outputs, verdict and
SHA-256. Recording-dependent tests that skip because no oracle was supplied
do **not** satisfy the release gate. Closure of default-suite registration
does not waive their runtime obligations.

The source-audit JSON now binds the **exact candidate test-source set**,
**nested suite-definition set** and **reviewed omission baseline** to
domain-separated SHA-256 fingerprints. Unit tests prove that changing
either a candidate source or a suite changes the corresponding digest
without silently changing the other. These fingerprints provide a
reproducible audit input, **not** executed JUnit results or bytecode
instrumentation. The naming preflight also rejects any platform matrix
that silently drops Java 21 or Java 25 from Linux, Windows or macOS;
a declared matrix still needs real green native/backend executions.

### Exact PR check status at review (2026-11-11)

The draft PR head currently has **zero GitHub check runs** and no
pull-request workflow runs. Do not treat this as green. The repository's
existing default-branch SWT matrix has recent failed runs as well as
successful result-publication jobs; those default-branch runs are not
evidence for this PR's exact source commit. The PR requires an explicit
CI execution/receipt before it can leave draft or satisfy release admission.

## Native-independent Java 21 acceptance slice

The [headless Java 21 runner](../tools/release/run_headless_java21.sh)
now compiles three sources with `javac --release 21 -Xlint:all -Werror`:
the actual product `PackedHeapGrowth.java` and `ItemBitSet.java`, plus
[`M3SwtHeadlessContract.java`](../tools/release/java/org/eclipse/swt/internal/residency/M3SwtHeadlessContract.java).
The Java main class uses a seeded independent `java.util.BitSet` oracle
for sparse/ranged mutations, next-set, cardinality, 65,536-position
boundaries and `Integer.MAX_VALUE`, plus deterministic growth/pressure
arithmetic. No Mockito, JUnit, native fragment, UI thread or Maven build
is needed for this **narrow exact-source check**.

```sh
# Run with JAVA_HOME pointing to a Java 21 JDK
bash tools/release/run_headless_java21.sh
# Outputs include COMMIT, TREE, SOURCE_SHA256SUMS, toolchain versions, compile.log, run.log and SHA256SUMS.
```

The existing [pull-request checks](../.github/workflows/pr-checks.yml)
now invoke this test alongside Python naming/suite audits, so it has a
pre-existing workflow entrypoint on PRs. The dedicated
[`release-preflight.yml`](../.github/workflows/release-preflight.yml)
runs it again on `release/**` and explicit dispatch; for a release branch
it also executes the suite auditor with `--release`, which requires
zero source-level omissions. The seven previously omitted oracle-dependent
tests are now registered; their actual execution remains a separate blocker.
Both paths
upload source-bound test logs and hashes. A green Java 21 run would prove
only the compiled subset: **it is not an installed SWT bundle test,
Java 21 execution of every public class, a JNI/OSGi proof or a native UI
claim**. Those still require the platform matrix and runtime acceptance.

### Instrumented coverage acceptance

The default suite census and Surefire XML identify **which classes/tests
were selected and executed**, not how many source lines or branches ran.
Before claiming M3-modified SWT implementation coverage, collect real
instrumented line **and** branch counts for each changed contract-bearing
Java atom and a reviewed source/method inventory. Use the M3JDK21 release
engineering target of at least **90% line and branch coverage per changed
atom**, with 99% as the critical-path objective, but do not invent a measured
percentage when instrumentation is absent. Preserve raw JaCoCo or equivalent
XML, source SHA-256, exclusions and tests linked to each method. JNI/C native
source, platform event/resource lifecycles and UI screenshots require separate
target-specific proof. **Instrumented SWT coverage is currently PENDING.**

## Required platform qualification

| Lane | Release acceptance |
| --- | --- |
| Linux GTK3/X11 | Source and native build, JUnit suite, focused Table/Tree/List/scrolling and event-loop tests, JNI consistency, screenshot/viewport geometry evidence |
| Linux GTK4/X11 and GTK4/Wayland | Own green native, event, selection, disposal and screenshot checks; an ignored `gtk4-todo` group is not evidence of compatibility |
| Windows Win32 | Win32 native fragment, test suite, DPI/scaling, focus, accessibility, printing, native handle and resource teardown |
| macOS Cocoa x86_64 and aarch64 | Native fragment, headful JUnit, coordinate/DPI, selection, rendering, event scheduling and disposal |
| Shared `org.eclipse.swt.*` contracts | ABI/API/Javadoc consistency, preserved module and OSGi identities, no behavior-changing rename |
| M3 viewport/residency | CPU model and GPU/window surface are independently tested; distant offsets, huge virtual lists/trees, overscan, selection, scrollbars and memory bounds have verified native evidence |
| License/provenance | EPL-2.0 and donor attribution preserved; original source and generated JNI inputs reconciled |
| Distribution | Installed JARs and matching native fragments load in a standalone application; version and SHA-256 are tied to the exact tagged source |

Use actual host-native CI reports, not an unrelated stock JDK/JAR run or
cross-compilation alone. `viewport-screenshots.yml` and the
`superset-viewport-matrix.yml` provide additional evidence surfaces where
configured. Flag all missing, canceled, or skipped platform lanes as
**PENDING**, not `PASS`.

## Commands and required receipts

```sh
git rev-parse HEAD 'HEAD^{tree}'
python3 -m unittest discover -s tools/release -p 'test_*.py' -v
python3 tools/release/check_release_surface.py --root . --strict \
  --json-out target/release-preflight.json
mvn --non-recursive -Pjni-generator exec:exec@run-jni-generator
git diff --exit-code
# Then use the OS/display-specific Maven matrix documented in .github/workflows/maven.yml.
```

The JNI generation command mutates generated files; review its diff and keep
Java declarations/generated native glue consistent. To establish **executed**
test coverage, run a properly provisioned platform build, preserve
`tests/org.eclipse.swt.tests/target/surefire-reports/TEST-*.xml`, then run:

```sh
python3 tools/release/check_junit_coverage.py \
  --reports-root tests/org.eclipse.swt.tests/target/surefire-reports \
  --json-out tests/org.eclipse.swt.tests/target/release-junit-coverage.json \
  --strict
```

Record exact commit and tree, toolchain, OS/architecture, selected native
fragment, JUnit test and skip totals, screenshot diffs, JNI generation diff,
leaks/GC/native-memory checks, artifact hashes, exclusions and known failures.
A passing preflight only proves its stated static checks; the release remains
blocked until the complete native/GUI/platform and license gates pass.

## Integrated receiving candidate

The record of the current additive receiving scope is maintained outside this
repository. The unresolved native and platform gates, including the preserved
module and OSGi identities, are listed under
[Required platform qualification](#required-platform-qualification) above; the
OSGi naming checks are described in the [release-readiness guide](RELEASE_READINESS.md).
