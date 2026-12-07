# SPDX-License-Identifier: EPL-2.0
"""Source-bound Surefire wrapper-counters and symlink-custody adversarial tests."""
from __future__ import annotations

import importlib.util
import inspect
import os
from unittest.mock import patch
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


    def test_required_flaky_failure_is_not_a_clean_pass(self):
        result = self._rerun_case('flakyFailure')
        self.assertFalse(result['passed'])
        self.assertEqual(1, result['testcase_counts'][checker.REQUIRED[0]]['failed'])

    def test_required_flaky_error_is_not_a_clean_pass(self):
        result = self._rerun_case('flakyError')
        self.assertFalse(result['passed'])
        self.assertEqual(1, result['testcase_counts'][checker.REQUIRED[0]]['failed'])

    def test_required_rerun_failure_is_not_a_clean_pass(self):
        result = self._rerun_case('rerunFailure')
        self.assertFalse(result['passed'])
        self.assertEqual(1, result['testcase_counts'][checker.REQUIRED[0]]['failed'])

    def test_required_rerun_error_is_not_a_clean_pass(self):
        result = self._rerun_case('rerunError')
        self.assertFalse(result['passed'])
        self.assertEqual(1, result['testcase_counts'][checker.REQUIRED[0]]['failed'])

    def _rerun_case(self, tag):
        # Surefire explicitly reports flaky* / rerun* under testcase but may
        # declare zero *final* failures. A release gate still needs to see
        # the failed attempt for each mandatory class.
        first = (f'<testcase classname="{FQCN[0]}" name="testProof">'
                 f'<{tag} message="previous failure"/></testcase>')
        other = f'<testcase classname="{FQCN[1]}" name="testProof"/>'
        return self.check('<testsuite tests="2" failures="0" errors="0" skipped="0">'
                          + first + other + '</testsuite>')

    def test_unrelated_flaky_failure_is_reported_without_changing_gate_scope(self):
        unrelated = '<testcase classname="other.Flaky" name="flaky"><flakyFailure/></testcase>'
        result = self.check('<testsuite tests="3" failures="0" errors="0">'
                            + self.cases(unrelated) + '</testsuite>')
        self.assertTrue(result['passed'])
        self.assertEqual(['other.Flaky'], result['failed_class_names'])
        self.assertEqual(1, result['all_junit_testcases']['failed'])

    def test_unrelated_rerun_error_is_reported_without_changing_gate_scope(self):
        unrelated = '<testcase classname="other.Flaky" name="flaky"><rerunError/></testcase>'
        result = self.check('<testsuite tests="3" failures="0" errors="0">'
                            + self.cases(unrelated) + '</testsuite>')
        self.assertTrue(result['passed'])
        self.assertEqual(['other.Flaky'], result['failed_class_names'])

    def test_named_wrapped_suites_allow_properties_outside_testcase_counts(self):
        inner = ''.join(f'<testsuite name="{cls}" tests="1"><properties/>'
                        f'<testcase classname="{cls}" name="testProof"/>'
                        '</testsuite>' for cls in FQCN)
        self.assertTrue(self.check('<testsuites tests="2">' + inner + '</testsuites>')['passed'])

    def test_named_surefire_suites_with_matching_testcase_classes_pass(self):
        inner = ''.join(f'<testsuite name="{cls}" tests="1">'
                        f'<testcase classname="{cls}" name="testProof"/>'
                        '</testsuite>' for cls in FQCN)
        self.assertTrue(self.check('<testsuites tests="2">'+inner+'</testsuites>')['passed'])

    def test_mismatched_named_suite_cannot_impersonate_required_classes(self):
        result = self.check('<testsuite name="other.Fake" tests="2">'
                            + self.cases() + '</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('classname differs' in msg for msg in result['parse_errors']))

    def test_wrapped_named_suites_cannot_cross_attribute_required_methods(self):
        inner = ''.join('<testsuite name="other.Fake" tests="1">'
                        + f'<testcase classname="{cls}" name="testProof"/>'
                        + '</testsuite>' for cls in FQCN)
        result = self.check('<testsuites tests="2">'+inner+'</testsuites>')
        self.assertFalse(result['passed'])
        self.assertEqual(2, result['all_junit_testcases']['passed'])

    def test_skipped_and_flaky_failure_is_contradictory(self):
        first = (f'<testcase classname="{FQCN[0]}" name="testProof">'
                 '<skipped/><flakyFailure/></testcase>')
        second = f'<testcase classname="{FQCN[1]}" name="testProof"/>'
        result = self.check('<testsuite>'+first+second+'</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('contradictory testcase outcome' in x
                            for x in result['parse_errors']))

    def test_failure_and_error_same_testcase_are_contradictory(self):
        first = (f'<testcase classname="{FQCN[0]}" name="testProof">'
                 '<failure/><error/></testcase>')
        second = f'<testcase classname="{FQCN[1]}" name="testProof"/>'
        result = self.check('<testsuite>'+first+second+'</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('contradictory testcase outcome' in x
                            for x in result['parse_errors']))

    def test_named_real_suite_with_standard_output_preserves_pass(self):
        inner = ''.join(f'<testsuite name="{cls}" tests="1" errors="0">'
                        f'<testcase classname="{cls}" name="testProof">'
                        '<system-out>output</system-out></testcase></testsuite>'
                        for cls in FQCN)
        result = self.check('<testsuites tests="2">'+inner+'</testsuites>')
        self.assertTrue(result['passed'])
        self.assertEqual(2, result['all_junit_testcases']['passed'])


    def test_internal_dtd_entity_cannot_forge_executed_required_tests(self):
        fake_cases = self.cases()
        xml = ("<!DOCTYPE testsuite [<!ENTITY forged '" + fake_cases + "'>]>"
               "<testsuite tests=\"2\" failures=\"0\">&forged;</testsuite>")
        result = self.check(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])
        self.assertTrue(any('DOCTYPE not allowed' in e for e in result['parse_errors']))

    def test_dtd_can_not_inject_two_suites_inside_testsuites_wrapper(self):
        inner = ''.join('<testsuite name="' + cls + '">' +
                        '<testcase classname="' + cls + '" name="testProof"/>' +
                        '</testsuite>' for cls in FQCN)
        xml = ("<!DOCTYPE testsuites [<!ENTITY forged '" + inner + "'>]>"
               '<testsuites tests="2">&forged;</testsuites>')
        result = self.check(xml)
        self.assertFalse(result['passed'])
        self.assertTrue(any('DOCTYPE not allowed' in e for e in result['parse_errors']))

    def test_external_system_doctype_refuses_even_without_entity_use(self):
        xml = ('<!DOCTYPE testsuite SYSTEM "file:///not-a-surefire-report.dtd">'
               '<testsuite tests="2">' + self.cases() + '</testsuite>')
        result = self.check(xml)
        self.assertFalse(result['passed'])
        self.assertTrue(any('DOCTYPE not allowed' in e for e in result['parse_errors']))

    def test_public_doctype_refuses_even_without_entity_use(self):
        xml = ('<!DOCTYPE testsuite PUBLIC "-//FAKE//SUREFIRE" "https://invalid.example/dtd">'
               '<testsuite tests="2">' + self.cases() + '</testsuite>')
        result = self.check(xml)
        self.assertFalse(result['passed'])
        self.assertTrue(any('DOCTYPE not allowed' in e for e in result['parse_errors']))

    def test_empty_internal_subset_does_not_override_doctype_refusal(self):
        result = self.check('<!DOCTYPE testsuite []><testsuite tests="2">'
                            + self.cases() + '</testsuite>')
        self.assertFalse(result['passed'])
        self.assertTrue(any('DOCTYPE not allowed' in e for e in result['parse_errors']))

    def test_xml_prolog_and_comment_cannot_hide_a_doctype(self):
        xml = ('<?xml version="1.0" encoding="UTF-8"?>\n'
               '<!-- standard header -->\n'
               '<!DOCTYPE testsuite [<!ENTITY alias "ignored">]>\n'
               '<testsuite tests="2">' + self.cases() + '</testsuite>')
        result = self.check(xml)
        self.assertFalse(result['passed'])
        self.assertTrue(any('DOCTYPE not allowed' in e for e in result['parse_errors']))

    def test_real_surefire_xml_declaration_without_doctype_still_passes(self):
        xml = '<?xml version="1.0" encoding="UTF-8"?>\n' + (
            '<testsuite name="' + FQCN[0] + '" tests="1">'
            '<testcase classname="' + FQCN[0] + '" name="testProof"/>'
            '</testsuite>')
        # Only one required class must never be mistaken for both.
        result = self.check(xml)
        self.assertFalse(result['passed'])
        self.assertEqual(1, result['all_junit_testcases']['passed'])
        self.assertEqual([], result['parse_errors'])

    def test_literal_doctype_in_cdata_is_not_a_real_dtd(self):
        first = (f'<testcase classname="{FQCN[0]}" name="testProof">'
                 '<system-out><![CDATA[<!DOCTYPE fake [<!ENTITY x "payload">]>]]>'
                 '</system-out></testcase>')
        second = f'<testcase classname="{FQCN[1]}" name="testProof"/>'
        result = self.check('<testsuite tests="2">' + first + second + '</testsuite>')
        self.assertTrue(result['passed'])
        self.assertEqual([], result['parse_errors'])

    def test_literal_doctype_in_xml_comment_is_not_a_real_dtd(self):
        xml = ('<testsuite tests="2"><!-- <!DOCTYPE fake [not a DTD]> -->'
               + self.cases() + '</testsuite>')
        result = self.check(xml)
        self.assertTrue(result['passed'])
        self.assertEqual([], result['parse_errors'])


    def test_report_deleted_after_discovery_emits_refusal_receipt(self):
        report = self.reports / 'TEST-race.xml'
        report.write_text(self.document('tests="2"'), encoding='utf-8')
        # Simulate a file removed between enumeration and parser access.
        with patch.object(checker.ET, 'parse', side_effect=FileNotFoundError(
                2, 'report removed after glob')):
            result = checker.audit(self.reports)
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])
        self.assertTrue(any('report removed after glob' in e
                            for e in result['parse_errors']))

    def test_permission_denied_after_discovery_emits_refusal_receipt(self):
        report = self.reports / 'TEST-race.xml'
        report.write_text(self.document('tests="2"'), encoding='utf-8')
        with patch.object(checker.ET, 'parse', side_effect=PermissionError(
                13, 'read denied after glob')):
            result = checker.audit(self.reports)
        self.assertFalse(result['passed'])
        self.assertTrue(any('read denied after glob' in e
                            for e in result['parse_errors']))

    @unittest.skipUnless(hasattr(os, 'O_NOFOLLOW'), 'requires OS O_NOFOLLOW')
    def test_report_swapped_to_symlink_after_symlink_guard_refuses(self):
        report = self.reports / 'TEST-race.xml'
        report.write_text('<testsuite/>', encoding='utf-8')
        outside = self.root / 'unrelated-external-report.xml'
        outside.write_text(self.document('tests="2"'), encoding='utf-8')
        original_check = Path.is_file
        swapped = [False]

        def replace_after_guard(path):
            regular = original_check(path)
            if path == report and regular and not swapped[0]:
                report.unlink()
                report.symlink_to(outside)
                swapped[0] = True
            return regular

        with patch.object(Path, 'is_file', replace_after_guard):
            result = checker.audit(self.reports)
        self.assertTrue(swapped[0])
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])
        self.assertTrue(any('TEST-race.xml' in e for e in result['parse_errors']))

    @unittest.skipUnless(hasattr(os, 'O_NONBLOCK') and hasattr(os, 'mkfifo'),
                         'requires OS FIFO nonblocking open')
    def test_file_swapped_to_fifo_does_not_block_or_pass(self):
        # The preimage parser would block on an unexpected FIFO. Ensure RED
        # fails before triggering that unsafe legacy behavior.
        self.assertIn('O_NONBLOCK', inspect.getsource(checker.audit),
                      'missing nonblocking descriptor-open guard')
        report = self.reports / 'TEST-race.xml'
        report.write_text('<testsuite/>', encoding='utf-8')
        original_check = Path.is_file
        swapped = [False]

        def replace_after_guard(path):
            regular = original_check(path)
            if path == report and regular and not swapped[0]:
                report.unlink()
                os.mkfifo(report)
                swapped[0] = True
            return regular

        with patch.object(Path, 'is_file', replace_after_guard):
            result = checker.audit(self.reports)
        self.assertTrue(swapped[0])
        self.assertFalse(result['passed'])
        self.assertEqual(0, result['all_junit_testcases']['passed'])
        self.assertTrue(any('nonregular' in e for e in result['parse_errors']))

    def test_valid_report_still_passes_after_descriptor_open(self):
        result = self.check(self.document('tests="2" failures="0"'))
        self.assertTrue(result['passed'])
        self.assertEqual([], result['parse_errors'])


if __name__ == '__main__':
    unittest.main()
