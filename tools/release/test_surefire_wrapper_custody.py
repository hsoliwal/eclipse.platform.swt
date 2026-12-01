# SPDX-License-Identifier: EPL-2.0
"""Source-bound Surefire wrapper-counters and symlink-custody adversarial tests."""
from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SOURCE = Path(__file__).with_name('check_junit_coverage.py')
SPEC = importlib.util.spec_from_file_location('swt_wrapper_custody', SOURCE)
assert SPEC is not None and SPEC.loader is not None
checker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(checker)
FQCN = tuple('org.eclipse.swt.tests.junit.' + x for x in checker.REQUIRED)


class SurefireWrapperCustodyTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.reports = self.root / 'reports'
        self.reports.mkdir()

    def cases(self, extra=''):
        return ''.join(f'<testcase classname="{name}" name="testProof"/>' for name in FQCN) + extra

    def document(self, wrapper='', child=''):
        return (f'<testsuites {wrapper}><testsuite tests="2" failures="0" errors="0" skipped="0" {child}>'
                + self.cases() + '</testsuite></testsuites>')

    def check(self, xml):
        (self.reports / 'TEST-wrapper.xml').write_text(xml, encoding='utf-8')
        return checker.audit(self.reports)

    def test_wrapped_valid_counters_remain_accepted(self):
        result = self.check(self.document('tests="2" failures="0" errors="0" skipped="0"'))
        self.assertTrue(result['passed'])
        self.assertEqual(2, result['all_junit_testcases']['passed'])
        self.assertEqual('SWT_M3_JUNIT_EXECUTION_V1', result['schema'])

    def test_wrapped_namespaced_valid_counters_remain_accepted(self):
        document = self.document('xmlns="urn:surefire" tests="2" failures="0"')
        self.assertTrue(self.check(document)['passed'])

    def test_wrapped_absent_counts_remain_accepted(self):
        self.assertTrue(self.check(self.document())['passed'])

    def test_root_suite_unaffected_by_wrapped_counter_policy(self):
        xml = '<testsuite tests="2" failures="0">' + self.cases() + '</testsuite>'
        self.assertTrue(self.check(xml)['passed'])

    def test_wrapped_test_count_understates_reality(self):
        self.assertFalse(self.check(self.document('tests="0"'))['passed'])

    def test_wrapped_test_count_overstates_reality(self):
        self.assertFalse(self.check(self.document('tests="3"'))['passed'])

    def test_wrapped_failure_counter_without_failure_case_refuses(self):
        self.assertFalse(self.check(self.document('failures="1"'))['passed'])

    def test_wrapped_error_counter_without_error_case_refuses(self):
        self.assertFalse(self.check(self.document('errors="1"'))['passed'])

    def test_wrapped_skipped_counter_without_skipped_case_refuses(self):
        self.assertFalse(self.check(self.document('skipped="1"'))['passed'])

    def test_wrapped_invalid_integer_refuses_without_overflow(self):
        for invalid in ('-1', 'unknown', '2.0', '２', ' 2', '9' * 2500):
            with self.subTest(invalid=invalid[:10]):
                self.assertFalse(self.check(self.document(f'tests="{invalid}"'))['passed'])

    def test_wrapper_diagnostics_name_the_aggregate_not_the_child_suite(self):
        report = self.check(self.document('tests="1"'))
        self.assertTrue(any('testsuites tests count' in x for x in report['parse_errors']))
        self.assertFalse(any('inconsistent testsuite tests count' in x for x in report['parse_errors']))

    def test_symlinked_surefire_report_cannot_inject_green_evidence(self):
        outside = self.root / 'outside.xml'
        outside.write_text(self.document('tests="2"'), encoding='utf-8')
        (self.reports / 'TEST-wrapper.xml').symlink_to(outside)
        result = checker.audit(self.reports)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])
        self.assertTrue(any('symlinked' in e for e in result['parse_errors']))

    def test_symlinked_surefire_root_is_not_an_evidence_boundary(self):
        physical = self.root / 'physical'
        physical.mkdir()
        (physical / 'TEST-evidence.xml').write_text(self.document('tests="2"'), encoding='utf-8')
        alias = self.root / 'reports-alias'
        alias.symlink_to(physical, target_is_directory=True)
        result = checker.audit(alias)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])

    def test_symlinked_ancestor_of_reports_root_refuses(self):
        physical = self.root / 'physical-parent'
        (physical / 'report-directory').mkdir(parents=True)
        (physical / 'report-directory' / 'TEST-evidence.xml').write_text(
            self.document('tests="2"'), encoding='utf-8')
        alias = self.root / 'parent-alias'
        alias.symlink_to(physical, target_is_directory=True)
        result = checker.audit(alias / 'report-directory')
        self.assertFalse(result['passed'])
        self.assertTrue(any('symlink' in e for e in result['parse_errors']))

    def test_contradictory_skipped_and_failed_testcase_refuses(self):
        cases = ('<testcase classname="' + FQCN[0] + '" name="testProof">'
                 '<skipped/><failure/></testcase>' +
                 '<testcase classname="' + FQCN[1] + '" name="testProof"/>')
        report = self.check('<testsuite>' + cases + '</testsuite>')
        self.assertFalse(report['passed'])
        self.assertTrue(any('contradictory testcase outcome' in e for e in report['parse_errors']))

    def test_valid_unrelated_failure_with_accurate_wrapper_counters_keeps_scope(self):
        extra = '<testcase classname="other.Helper" name="fails"><failure/></testcase>'
        doc = ('<testsuites tests="3" failures="1" errors="0" skipped="0">'
               '<testsuite tests="3" failures="1" errors="0" skipped="0">'
               + self.cases(extra) + '</testsuite></testsuites>')
        report = self.check(doc)
        self.assertTrue(report['passed'])
        self.assertEqual(['other.Helper'], report['failed_class_names'])


if __name__ == '__main__':
    unittest.main()
