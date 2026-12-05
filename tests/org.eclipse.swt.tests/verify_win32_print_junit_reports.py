#!/usr/bin/env python3
# SPDX-License-Identifier: EPL-2.0
"""Fail-closed admission of original SWT Win32 border/WM_PRINT JUnit cases.

The native Windows suite must execute these methods, exactly once each, and
report no failure, error or skip. Pure-stdlib self-tests need no SWT or Maven.
"""
from __future__ import annotations

import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

CLASSNAME = "org.eclipse.swt.tests.win32.widgets.Test_org_eclipse_swt_widgets_Composite"
REQUIRED = frozenset({
    "test_nativeOutsetKeepsDirectClientEdgeAndRestoresSavedBevel",
    "test_nativeEtchedTransitionsPreserveFrameAndBevelPrecedence",
    "test_nativeOtherControlOutsetUsesClientEdgeAndRaisedEdge",
    "test_nativeShellReliefRefusedBeforeNativeChange",
    "test_nativeCaptionedDecorationsReliefRefusedBeforeNativeChange",
    "test_nativeCaptionlessShellAcceptsReliefAndRestoresDefault",
    "test_nativeTreeRaisedReliefRefusedOnceHeaderParentExists",
    "test_nativeFullScreenShellReliefRefusedAndDefaultKeepsCaption",
    "test_nativeTitleDecorationsReliefRefusedWithoutCaptionAndDefaultKeepsCaption",
    "test_nativeDefaultKeepsCaptionAddedAfterRelief",
    "test_nativeTreeReliefBeforeHeaderParentStaysOnInnerHandle",
    "test_nativeControlEtchedTinyFramePrintKeepsCallerHdc",
    "test_nativeReliefPrintingMatchesBevelAndPreservesCallerDC",
    "test_nativeReliefPrintingRespectsPRFCheckVisible",
    "test_hiddenThemedClientEdgeRespectsPRFCheckVisible",
    "test_visibleThemedClientEdgeRestoresCallerHdcClip",
    "test_nativeReliefTinyFrameKeepsPrintDCUnchanged",
    "test_nativeThemedTinyFramePrintKeepsCallerHdc",
    "test_nativeNullClipSkipsNonclientPaintAndPreservesCallerDC",
    "test_themedWMPrintSurvivesCanvasDisposalDuringPrintClient",
})
REPORT_DIRS = (
    Path("tests/org.eclipse.swt.tests.win32/target/surefire-reports"),
    Path("tests/org.eclipse.swt.tests/target/surefire-reports"),
)
SUITE_SOURCE = Path(
    "tests/org.eclipse.swt.tests.win32/JUnit Tests/org/eclipse/swt/tests/win32/AllWin32Tests.java"
)
TEST_SOURCE = Path(
    "tests/org.eclipse.swt.tests.win32/JUnit Tests/org/eclipse/swt/tests/win32/widgets/"
    "Test_org_eclipse_swt_widgets_Composite.java"
)


def collect_reports(directories: tuple[Path, ...] = REPORT_DIRS) -> list[Path]:
    """Accept both Tycho pomless Win32 reports and host Surefire reports."""
    return sorted({file.resolve() for directory in directories
                   for file in directory.glob("TEST-*.xml") if file.is_file()})


def check_source_registration() -> None:
    suite = SUITE_SOURCE.read_text(encoding="utf-8")
    src = TEST_SOURCE.read_text(encoding="utf-8")
    if "Test_org_eclipse_swt_widgets_Composite.class" not in suite:
        raise ValueError("Original Win32 Composite JUnit was removed from AllWin32Tests")
    for name in sorted(REQUIRED):
        if src.count("void " + name + "(") != 1:
            raise ValueError("Required original Win32 JUnit method missing/duplicated: " + name)


def verify(reports: list[Path]) -> Counter[str]:
    if not reports:
        raise ValueError("No TEST-*.xml from either Win32 or host Surefire report directory")
    counts: Counter[str] = Counter()
    for file in reports:
        try:
            root = ET.parse(file).getroot()
        except ET.ParseError as exc:
            raise ValueError(f"Unparseable Surefire XML {file}: {exc}") from exc
        for case in root.iter("testcase"):
            if case.get("classname") != CLASSNAME:
                continue
            name = case.get("name", "")
            if name not in REQUIRED:
                continue
            for status in ("failure", "error", "skipped"):
                if case.find(status) is not None:
                    raise ValueError(f"Unqualified native Win32 JUnit: {file} {name}: {status}")
            counts[name] += 1
            if counts[name] != 1:
                raise ValueError(f"Duplicate Win32 native JUnit report: {name}")
    missing = REQUIRED - counts.keys()
    if missing:
        raise ValueError("Missing native Win32 JUnit executions: " + ", ".join(sorted(missing)))
    return counts


class ReportVerifierTests(unittest.TestCase):
    def setUp(self) -> None:
        self._tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self._tmp.cleanup)
        self.directory = Path(self._tmp.name)

    def report(self, names: set[str] | frozenset[str] = REQUIRED, *,
               cls: str = CLASSNAME, issue: str | None = None,
               issue_name: str | None = None, filename: str = "TEST-fixture.xml") -> Path:
        root = ET.Element("testsuite", {"name": "Win32"})
        for name in sorted(names):
            testcase = ET.SubElement(root, "testcase", {"classname": cls, "name": name})
            if issue and name == (issue_name or sorted(names)[0]):
                ET.SubElement(testcase, issue)
        p = self.directory / filename
        ET.ElementTree(root).write(p, encoding="utf-8", xml_declaration=True)
        return p

    def test_all_twenty_pass(self) -> None:
        self.assertEqual(len(REQUIRED), 20)
        self.assertEqual(len(verify([self.report()])), 20)

    def test_extra_unrelated_cases_do_not_satisfy_a_missing_native_case(self) -> None:
        missing = next(iter(REQUIRED))
        p = self.report(REQUIRED - {missing}, filename="TEST-missing.xml")
        with self.assertRaisesRegex(ValueError, "Missing native"):
            verify([p])

    def test_duplicate_method_across_two_reports_refused(self) -> None:
        one = next(iter(REQUIRED))
        p = self.report(filename="TEST-first.xml")
        q = self.report({one}, filename="TEST-second.xml")
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            verify([p, q])

    def test_failures_errors_and_skips_refused(self) -> None:
        for issue in ("failure", "error", "skipped"):
            with self.subTest(issue=issue):
                p = self.report(issue=issue)
                with self.assertRaisesRegex(ValueError, "Unqualified"):
                    verify([p])

    def test_wrong_class_is_not_accepted(self) -> None:
        with self.assertRaisesRegex(ValueError, "Missing native"):
            verify([self.report(cls="org.eclipse.swt.tests.win32.AllWin32Tests")])

    def test_empty_or_malformed_report_is_refused(self) -> None:
        with self.assertRaisesRegex(ValueError, "No TEST"):
            verify([])
        p = self.directory / "TEST-bad.xml"
        p.write_text("<testsuite><testcase>", encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "Unparseable"):
            verify([p])

    def test_surefire_report_directory_discovery(self) -> None:
        p = self.report()
        self.assertEqual(collect_reports((self.directory,)), [p.resolve()])

    def test_stray_test_does_not_replace_required_test(self) -> None:
        p = self.report()
        tree = ET.parse(p)
        ET.SubElement(tree.getroot(), "testcase", {
            "classname": CLASSNAME, "name": "test_otherMethod"
        })
        tree.write(p)
        self.assertEqual(len(verify([p])), 20)


def main() -> int:
    if "--self-test" in sys.argv[1:]:
        suite = unittest.defaultTestLoader.loadTestsFromTestCase(ReportVerifierTests)
        result = unittest.TextTestRunner(verbosity=2).run(suite)
        return 0 if result.wasSuccessful() else 1
    try:
        check_source_registration()
        count = verify(collect_reports())
    except (ValueError, OSError) as exc:
        print(f"FAIL Win32 border/print JUnit admission: {exc}", file=sys.stderr)
        return 1
    print(f"PASS native Win32 border/WM_PRINT JUnit: {len(count)}/{len(REQUIRED)} exact methods executed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
