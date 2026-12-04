# SWT tests and release coverage

Requires the `org.eclipse.test.performance` plug-in from the Eclipse releng target.
The test bundle uses JUnit Jupiter and the JUnit Platform suite engine. The normal
Maven selector is `AllTests`, configured in this bundle's `pom.xml`; adding a class
to this source directory alone does not put it in that explicit suite.

## Normal platform tests

From the repository root, on a provisioned native host:

```sh
mvn --batch-mode --no-transfer-progress clean verify \
  -Dnative=gtk.linux.x86_64 -DskipNativeTests=false
```

Use the corresponding `win32.win32.x86_64`, `cocoa.macosx.x86_64` or
`cocoa.macosx.aarch64` native coordinate on those hosts. Cocoa tests need the
existing `-XstartOnFirstThread` configuration. GUI tests require a desktop (Xvfb
or a Wayland compositor is used in Linux CI). See the
[native build guide](../../bundles/org.eclipse.swt/Readme.md) and the
[matrix](../../.github/workflows/maven.yml).

The matrix executes Java 21 and Java 25. Its API/Javadoc profiles remain on the
Java 25 legs because the current parent configures that documentation toolchain.
A Java source compile and a native JUnit run are recorded as different gates.

This bundle is compiled on every platform (GTK, win32 and Cocoa), so its sources
must not use a platform's internal types (`org.eclipse.swt.internal.win32`,
`org.eclipse.swt.internal.ole.win32`, win32-only render types such as
`BackBuffer`) or a field that one port lacks (`Widget.nativeZoom` of win32, or
`Control.handle`, which Cocoa controls do not have). A test of the win32
implementation belongs in `tests/org.eclipse.swt.tests.win32` and its
`AllWin32Tests` suite (built only on Windows), as the GTK and Cocoa tests belong
in their bundles; it may use the helpers this bundle exports
(`org.eclipse.swt.tests.junit`, for example `ViewportDifferential` and the
suites' resource leak check `SuiteResourceLeakCheck`). A neutral test that only
needs to look at a platform internal reads it reflectively behind an assumption,
as `ViewportDifferential` does.

## Contract test discovery

`AllTests` includes `AllNonBrowserTests` and its `AllWidgetTests` and
`AllM3DifferentialTests` suites. Contract tests follow their current SWT owner
names, including `Test_org_eclipse_swt_internal_*` and
`Test_org_eclipse_swt_widgets_*`; some integration tests retain `Test_M3*`
names. A `Test_M3*` selector alone therefore misses renamed contracts.
Maintain the explicit suite selectors when adding a test class, and check the
current source graph from the repository root:

```sh
python3 tools/release/audit_suite_inventory.py --root . --strict --release
```

This inventories the main JUnit source directory and nested suite references.
It does not execute tests or include every platform-specific test bundle.
Use the actual JUnit XML for pass, failure, error and skip counts.

For a focused native run of the asynchronous filter and widget integration
contracts, select their existing names explicitly:

```sh
mvn --batch-mode --no-transfer-progress verify -pl :org.eclipse.swt.tests -am \
  -Dnative=gtk.linux.x86_64 -DskipNativeTests=false \
  '-Dtest=Test_M3FilterAsync,Test_M3SortFilterWidgets'
```

Run viewport and original modes in fresh JVMs by repeating with
`-Dswt.widget.mode=viewport` and `-Dswt.widget.mode=original`. Keep both result sets;
a merged coverage file does not establish equivalent outcomes in each mode.

`AllM3DifferentialTests` selects nine existing differential classes. Eight
require independent official SWT recordings for candidate replay. Recording
creation remains a separate reference stage.
The scale-only `Test_M3SortFilterDifferential` runs its existing seeded campaign
up to one million rows when the default suite selects it; qualify the added
runtime and memory cost on each release platform.

Use the existing differential harness and the
[differential test requirements](../../docs/RELEASE_PREPARATION.md#registered-differentialoracle-tests-still-requiring-executed-evidence)
to supply the independent oracle, mode and budget; the harness is maintained
outside this repository. A missing recording may be reported as a JUnit skip, so
the exact report gate must follow a successful complete `AllTests` run.
Derive the expected classes, methods and justified mode-specific skips from the
same candidate source; fixed totals from older release reviews are stale after
tests are added or renamed. Every required recorded-oracle comparison must pass
in each applicable mode. The focused command above does not satisfy the complete
release-report contract.

## Headless contract scope

These eight existing classes execute without creating a native Display:

- `Test_org_eclipse_swt_internal_Collation`
- `Test_org_eclipse_swt_internal_ColumnFilter`
- `Test_org_eclipse_swt_internal_ColumnSort`
- `Test_org_eclipse_swt_internal_ItemRange`
- `Test_org_eclipse_swt_internal_RowPatch`
- `Test_org_eclipse_swt_internal_TextMatch`
- `Test_org_eclipse_swt_internal_TextSegments`
- `Test_org_eclipse_swt_internal_TokenMatch`

They can be selected individually with `-Dtest` after the target is resolved and
compiled. Execute the current methods through the actual JUnit provider and bind
the results to the exact source, test and classfile hashes. Historical reports
remain evidence only for their recorded inputs; adding tests does not increase
an old pass count.

`VirtualRowExtentsTests`, a test of a package-private common owner, also runs
headless from the SWT bundle's own `Eclipse SWT Tests/win32` folder. It is outside
the main JUnit directory audited above. Its existing tests cover SMART and AUTO
alignment, anchoring, sparse maximum row counts, asymmetric cache windows and
overflow boundaries. Include it explicitly in focused runs; the folder name
does not establish a native Win32 execution.

A headless run of these contracts does not execute asynchronous `Display`
callbacks or the Table/Tree integration in the native test classes. Java 21,
Java 25 and each native backend remain separate qualification gates.

## Coverage evidence

The Maven test JVM consumes `tycho.testArgLine`. To collect execution data for a
focused run, supply a pinned JaCoCo runtime agent through that property, for
example `-Dtycho.testArgLine=-javaagent:/absolute/path/jacocoagent.jar=destfile=/absolute/path/run.exec`.
Use the matching class files from that build when generating the report. Keep the
same exact source checkout, agent version and classfile hashes; recompiled or
historical class files are not interchangeable inputs.

Retain JUnit XML, the execution data, JaCoCo XML/CSV, source and classfile hashes,
full command/toolchain identity, platform, mode and candidate commit. Report
measured line/branch counters without replacing uncovered throwing paths with
manually increased percentages. JaCoCo can leave a calling line uncovered when
an invoked error method throws before the next probe; see its
[exception-probe explanation](https://www.jacoco.org/jacoco/trunk/doc/flow.html).
Keep those raw counters and any unreachable branches in the declared source
denominator, and explain the limitation separately. An independent model
harness, source inventory or historical CSV cannot replace executed JUnit and
instrumented coverage from the candidate.

Canonical transformations, recipe tests and qualification evidence belong in
the companion Synexia repository under the repository's clean-output policy.
Keep product tests and these instructions in the SWT native project layout.

The SWT M3 release requirements published in this repository are in the
[release preparation guide](../../docs/RELEASE_PREPARATION.md) and the
[release-readiness guide](../../docs/RELEASE_READINESS.md). The complete release
guide is maintained outside this repository.
