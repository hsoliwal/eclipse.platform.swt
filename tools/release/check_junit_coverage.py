#!/usr/bin/env python3
# SPDX-License-Identifier: EPL-2.0
"""Require real Surefire XML evidence for the M3 sparse-state JUnit tests.

This is an execution gate, not a statement/branch coverage percentage, and
cannot substitute for UI/native/ABI test results on the corresponding platform.
"""
from __future__ import annotations

import argparse
import json
import os
import stat
import xml.etree.ElementTree as ET
from pathlib import Path

REQUIRED = ("Test_ItemBitSetDifferential", "Test_ItemBitSetMaximumPosition")
# Keep receipt keys stable, but admit only the actual SWT test-class identities.
REQUIRED_CLASSES = {"org.eclipse.swt.tests.junit." + name: name for name in REQUIRED}
# Surefire may report failed reruns under these distinct XML tags while
# declaring zero final failures. They are not clean first-try test passes.
RERUN_FAILURES = {"flakyFailure", "flakyError", "rerunFailure", "rerunError"}
FAILED_RESULTS = {"failure", "error"} | RERUN_FAILURES


class DtdRejectingTreeBuilder(ET.TreeBuilder):
    """Refuse DTD entity expansion rather than counting fabricated testcases.

    ElementTree's default XMLParser expands internal entity definitions into
    parsed elements. Genuine Surefire execution XML needs no DTD; forbid it
    at the parser callback, not with a string scan that rejects valid CDATA.
    """

    def doctype(self, name: str, pubid: str | None, system: str | None) -> None:
        raise ET.ParseError("DOCTYPE not allowed in Surefire execution evidence")


def local_name(tag: str) -> str:
    """Recognize Surefire element tags with or without an XML namespace."""
    return tag.rsplit("}", 1)[-1]


def audit(reports_root: Path) -> dict:
    # A symlinked report root is not the caller's evidence directory.
    root_is_link = any(path.is_symlink() for path in (reports_root, *reports_root.parents))
    reports = sorted(reports_root.glob("TEST-*.xml")) if reports_root.is_dir() and not root_is_link else []
    counts = {name: {"passed": 0, "failed": 0, "skipped": 0} for name in REQUIRED}
    # All testcase observations make CI execution breadth measurable without
    # confusing class/test counts with instrumented statement/branch coverage.
    total = {"passed": 0, "failed": 0, "skipped": 0}
    observed = {}
    errors = ["reports root is a symlink"] if root_is_link else []
    for file in reports:
        if file.is_symlink() or not file.is_file():
            errors.append(f"{file.name}: symlinked or nonregular Surefire report")
            continue
        try:
            # Open the report itself without following a swapped symlink.
            # Nonblocking open prevents a regular file -> FIFO race hanging CI.
            flags = (os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0)
                     | getattr(os, "O_NONBLOCK", 0) | getattr(os, "O_BINARY", 0))
            descriptor = os.open(file, flags)
            with os.fdopen(descriptor, "rb") as report:
                if not stat.S_ISREG(os.fstat(report.fileno()).st_mode):
                    errors.append(f"{file.name}: nonregular Surefire report at open")
                    continue
                root = ET.parse(report, parser=ET.XMLParser(
                    target=DtdRejectingTreeBuilder())).getroot()
        except (ET.ParseError, OSError) as error:
            # A report deleted, replaced, or denied after glob discovery is
            # an evidence refusal, not an uncaught exception without JSON.
            errors.append(f"{file.name}: {error}")
            continue
        # Testcase elements must belong to the actual Surefire root/suite tree.
        # A nested <testsuite> under <properties> was previously counted as real
        # execution even though no direct Surefire suite owned its cases.
        kind = local_name(root.tag)
        if kind == "testsuite":
            suites = [root]
        elif kind == "testsuites":
            suites = []
            for child in root:
                if local_name(child.tag) == "testsuite":
                    suites.append(child)
                else:
                    errors.append(f"{file.name}: unexpected testsuites child")
        else:
            errors.append(f"{file.name}: expected Surefire testsuite root")
            continue
        if not suites:
            errors.append(f"{file.name}: no direct Surefire testsuite")
            continue
        accepted_suites = {id(suite) for suite in suites}
        accepted_cases = {id(case) for suite in suites for case in suite
                          if local_name(case.tag) == "testcase"}
        for node in root.iter():
            name = local_name(node.tag)
            if name == "testsuite" and id(node) not in accepted_suites:
                errors.append(f"{file.name}: nested or misplaced testsuite")
            elif name == "testcase" and id(node) not in accepted_cases:
                errors.append(f"{file.name}: testcase outside direct Surefire testsuite")
        for suite in suites:
            # Counters must agree with actually present testcase nodes when
            # Surefire supplies them. Missing counters remain valid for legacy
            # synthetic receipts; contradictory counters are never silently ignored.
            suite_counts = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
            for case in suite:
                if local_name(case.tag) != "testcase":
                    continue
                suite_counts["tests"] += 1
                kinds = {local_name(child.tag) for child in case}
                if (("skipped" in kinds and kinds & FAILED_RESULTS)
                        or ("failure" in kinds and "error" in kinds)):
                    errors.append(f"{file.name}: contradictory testcase outcome")
                suite_counts["failures"] += int("failure" in kinds)
                suite_counts["errors"] += int("error" in kinds)
                suite_counts["skipped"] += int("skipped" in kinds)
                if not case.get("name", "").strip():
                    errors.append(f"{file.name}: missing testcase name")
                    continue
                full_name = case.get("classname", "").strip()
                # In standard Surefire XML a named suite identifies the class
                # whose methods it ran. An unrelated suite must not borrow
                # required SWT class names in nested testcase attributes.
                suite_name = suite.get("name", "").strip()
                if suite_name and full_name and suite_name != full_name:
                    errors.append(f"{file.name}: testcase classname differs from testsuite name")
                required_name = REQUIRED_CLASSES.get(full_name)
                # Classify rerun/flaky elements as observed failed attempts,
                # even if Maven ultimately marked the build successful.
                # Suite-level final-failure counters still count only failure
                # and error tags, so unrelated flaky tests remain diagnostic.
                status = ("failed" if kinds & FAILED_RESULTS else
                          "skipped" if "skipped" in kinds else "passed")
                total[status] += 1
                if full_name:
                    counters = observed.setdefault(
                        full_name, {"passed": 0, "failed": 0, "skipped": 0})
                    counters[status] += 1
                if required_name is not None:
                    counts[required_name][status] += 1
            for label, actual in suite_counts.items():
                declared = suite.get(label)
                if declared is not None and (len(declared) > 20 or not declared.isascii()
                                             or not declared.isdecimal()
                                             or int(declared) != actual):
                    errors.append(f"{file.name}: inconsistent testsuite {label} count")
        if kind == "testsuites":
            # Optional outer counters must agree with all direct suite cases.
            # They previously could contradict their children while a green
            # receipt was still emitted.
            aggregates = {label: 0 for label in ("tests", "failures", "errors", "skipped")}
            for suite in suites:
                for case in suite:
                    if local_name(case.tag) != "testcase":
                        continue
                    tags = {local_name(child.tag) for child in case}
                    aggregates["tests"] += 1
                    for label, tag in (("failures", "failure"), ("errors", "error"),
                                       ("skipped", "skipped")):
                        aggregates[label] += int(tag in tags)
            for label, actual in aggregates.items():
                declared = root.get(label)
                if declared is not None and (len(declared) > 20 or not declared.isascii()
                                             or not declared.isdecimal()
                                             or int(declared) != actual):
                    errors.append(f"{file.name}: inconsistent testsuites {label} count")
    valid = bool(reports) and not errors and all(
        stats["passed"] > 0 and stats["failed"] == 0 and stats["skipped"] == 0
        for stats in counts.values()
    )
    return {
        "schema": "SWT_M3_JUNIT_EXECUTION_V1",
        "scope": "Surefire XML for two mandatory registered JUnit classes",
        "reports_read": len(reports),
        "testcase_counts": counts,
        "all_junit_testcases": total,
        "observed_junit_classes": len(observed),
        "failed_class_names": sorted(name for name, counts in observed.items()
                                     if counts["failed"] > 0),
        "skipped_class_names": sorted(name for name, counts in observed.items()
                                      if counts["skipped"] > 0),
        "parse_errors": errors,
        "passed": valid,
        "disclaimer": "does not establish complete SWT test/line coverage or native UI parity",
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reports-root", type=Path, required=True)
    parser.add_argument("--json-out", type=Path)
    parser.add_argument("--strict", action="store_true")
    args = parser.parse_args()
    report = audit(args.reports_root)
    output = json.dumps(report, indent=2, sort_keys=True) + "\n"
    if args.json_out:
        args.json_out.parent.mkdir(parents=True, exist_ok=True)
        args.json_out.write_text(output, encoding="utf-8")
    print(output, end="")
    return 0 if report["passed"] or not args.strict else 1


if __name__ == "__main__":
    raise SystemExit(main())
