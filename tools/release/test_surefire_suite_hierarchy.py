# SPDX-License-Identifier: EPL-2.0
"""Verify Surefire suite ancestry and summary counters cannot forge execution."""
from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SOURCE = Path(__file__).with_name("check_junit_coverage.py")
SPEC = importlib.util.spec_from_file_location("swt_surefire_suite_hierarchy", SOURCE)
assert SPEC is not None and SPEC.loader is not None
checker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(checker)

FQCN = tuple("org.eclipse.swt.tests.junit." + name for name in checker.REQUIRED)


class SurefireSuiteHierarchyTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    @staticmethod
    def xml_case(cls: str, child: str = "") -> str:
        return f'<testcase classname="{cls}" name="testProof">{child}</testcase>'

    def cases(self) -> str:
        return "".join(self.xml_case(cls) for cls in FQCN)

    def audit(self, text: str) -> dict:
        (self.root / "TEST-SuiteHierarchy.xml").write_text(text, encoding="utf-8")
        return checker.audit(self.root)

    def test_valid_named_suite_with_matching_counters(self):
        result = self.audit('<testsuite tests="2" errors="0" failures="0" skipped="0">'
                            + self.cases() + '</testsuite>')
        self.assertTrue(result['passed'])
        self.assertEqual(2, result['all_junit_testcases']['passed'])
        self.assertEqual('SWT_M3_JUNIT_EXECUTION_V1', result['schema'])

    def test_valid_qualified_wrapped_suites(self):
        child = ''.join(f'<testsuite tests="1" failures="0" errors="0">{self.xml_case(cls)}</testsuite>'
                        for cls in FQCN)
        result = self.audit('<testsuites xmlns="urn:qualified">' + child + '</testsuites>')
        self.assertTrue(result['passed'])

    def test_unrelated_failure_with_consistent_suite_totals_preserves_gate_scope(self):
        other = self.xml_case('other.Unrelated', '<failure/>')
        result = self.audit('<testsuite tests="3" failures="1" errors="0" skipped="0">'
                            + self.cases() + other + '</testsuite>')
        self.assertTrue(result['passed'])
        self.assertEqual(['other.Unrelated'], result['failed_class_names'])

    def test_hidden_suite_inside_properties_cannot_forge_both_classes(self):
        xml = '<testsuites><properties><testsuite>' + self.cases() + '</testsuite></properties></testsuites>'
        result = self.audit(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])

    def test_hidden_suite_under_suite_properties_cannot_forge_both_classes(self):
        xml = '<testsuite><properties><testsuite>' + self.cases() + '</testsuite></properties></testsuite>'
        result = self.audit(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])

    def test_nested_suite_cannot_join_legitimate_required_class(self):
        xml = ('<testsuites><testsuite>' + self.xml_case(FQCN[0]) + '</testsuite>'
               + '<properties><testsuite>' + self.xml_case(FQCN[1])
               + '</testsuite></properties></testsuites>')
        result = self.audit(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(1, result['all_junit_testcases']['passed'])

    def test_wrapper_with_unexpected_child_is_refused(self):
        xml = '<testsuites><properties/>' + '<testsuite>' + self.cases() + '</testsuite></testsuites>'
        result = self.audit(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(2, result['all_junit_testcases']['passed'])

    def test_contradictory_suite_test_count_refuses(self):
        result = self.audit('<testsuite tests="0">' + self.cases() + '</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('tests' in x for x in result['parse_errors']))

    def test_reported_failure_without_failure_node_refuses(self):
        result = self.audit('<testsuite tests="2" failures="1">' + self.cases() + '</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('failures' in x for x in result['parse_errors']))

    def test_reported_error_without_error_node_refuses(self):
        result = self.audit('<testsuite tests="2" errors="1">' + self.cases() + '</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('errors' in x for x in result['parse_errors']))

    def test_reported_skip_without_skipped_node_refuses(self):
        result = self.audit('<testsuite tests="2" skipped="1">' + self.cases() + '</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('skipped' in x for x in result['parse_errors']))

    def test_invalid_or_negative_suite_counter_refuses(self):
        for value in ('oops', '-1', '1.5', ' 2', '２', '2' * 5_000):
            with self.subTest(value=value):
                result = self.audit(f'<testsuite tests="{value}">' + self.cases() + '</testsuite>')
                self.assertFalse(result['passed'])

    def test_inconsistent_unrelated_failure_counter_does_not_forge_receipt(self):
        xml = '<testsuite tests="3" failures="0">' + self.cases() \
              + self.xml_case('other.Helper', '<failure/>') + '</testsuite>'
        result = self.audit(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(['other.Helper'], result['failed_class_names'])


if __name__ == '__main__':
    unittest.main()
