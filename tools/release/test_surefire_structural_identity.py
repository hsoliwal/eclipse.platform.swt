# SPDX-License-Identifier: EPL-2.0
"""Adversarial Surefire XML structure tests; not SWT/native execution proof."""
from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SOURCE = Path(__file__).with_name("check_junit_coverage.py")
SPEC = importlib.util.spec_from_file_location("swt_surefire_structure", SOURCE)
assert SPEC is not None and SPEC.loader is not None
checker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(checker)

CLASSES = tuple("org.eclipse.swt.tests.junit." + x for x in checker.REQUIRED)


class SurefireStructureTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)

    def write(self, xml):
        (self.root / "TEST-structural.xml").write_text(xml, encoding="utf-8")
        return checker.audit(self.root)

    def xml_case(self, cls, name="verifiedTest"):
        return f'<testcase classname="{cls}" name="{name}"/>'

    def valid_cases(self):
        return "".join(self.xml_case(cls) for cls in CLASSES)

    def test_ordinary_surefire_suite_preserves_v1_receipts(self):
        result = self.write("<testsuite>" + self.valid_cases() + "</testsuite>")
        self.assertTrue(result["passed"])
        self.assertEqual("SWT_M3_JUNIT_EXECUTION_V1", result["schema"])
        self.assertEqual(2, result["all_junit_testcases"]["passed"])

    def test_testsuites_wrapper_with_real_children_passes(self):
        inner = "".join("<testsuite>" + self.xml_case(cls) + "</testsuite>"
                        for cls in CLASSES)
        self.assertTrue(self.write("<testsuites>" + inner + "</testsuites>")["passed"])

    def test_namespaced_suite_with_real_children_passes(self):
        body = "".join(self.xml_case(cls) for cls in CLASSES)
        self.assertTrue(self.write('<testsuite xmlns="urn:surefire">' + body + "</testsuite>")["passed"])

    def test_missing_method_name_is_not_executed(self):
        body = "".join(f'<testcase classname="{cls}"/>' for cls in CLASSES)
        result = self.write("<testsuite>" + body + "</testsuite>")
        self.assertFalse(result["passed"])
        self.assertTrue(any("testcase name" in err for err in result["parse_errors"]))
        self.assertEqual(0, result["all_junit_testcases"]["passed"])

    def test_blank_method_name_does_not_override_other_real_test(self):
        body = self.xml_case(CLASSES[0], " ") + self.xml_case(CLASSES[1])
        result = self.write("<testsuite>" + body + "</testsuite>")
        self.assertFalse(result["passed"])
        self.assertEqual(1, result["all_junit_testcases"]["passed"])
        self.assertEqual(0, result["testcase_counts"][checker.REQUIRED[0]]["passed"])

    def test_arbitrary_root_cannot_impersonate_surefire(self):
        result = self.write("<report>" + self.valid_cases() + "</report>")
        self.assertFalse(result["passed"])
        self.assertEqual(0, result["all_junit_testcases"]["passed"])

    def test_nested_properties_testcases_are_not_execution(self):
        result = self.write("<testsuite><properties>" + self.valid_cases()
                            + "</properties></testsuite>")
        self.assertFalse(result["passed"])
        self.assertEqual(0, result["all_junit_testcases"]["passed"])

    def test_nested_forgery_refuses_even_when_both_real_classes_pass(self):
        result = self.write("<testsuite>" + self.valid_cases() + "<properties>"
                            + self.xml_case(CLASSES[0]) + "</properties></testsuite>")
        self.assertFalse(result["passed"])
        self.assertEqual(2, result["all_junit_testcases"]["passed"])

    def test_root_testcase_cannot_qualify(self):
        result = self.write(self.xml_case(CLASSES[0]))
        self.assertFalse(result["passed"])
        self.assertEqual(0, result["all_junit_testcases"]["passed"])


if __name__ == "__main__":
    unittest.main()
