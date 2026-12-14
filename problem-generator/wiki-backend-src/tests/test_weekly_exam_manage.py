import hashlib
import os
import sys
import tempfile
import unittest
from pathlib import Path

from fastapi import HTTPException

BACKEND = Path(__file__).resolve().parents[1] / 'backend'
sys.path.insert(0, str(BACKEND))
os.environ['BUILDIT_WIKI_DB_PATH'] = str(Path(tempfile.gettempdir()) / 'weekly-manage.db')
import main
import weekly_exam
import workspace as wiki_workspace


def _sha(text):
    return hashlib.sha256(text.encode('utf-8')).hexdigest()


class WeeklyExamManageTest(unittest.TestCase):
    CTX = dict(school='신구중', grade='2학년', year=2026, semester='2학기', examType='중간고사')

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.db_path = str(Path(self.tmp.name) / 'owner.db')
        main.DB_PATH = self.db_path
        self.workspace_token = wiki_workspace.set_current_workspace(
            wiki_workspace.WikiWorkspace('owner-workspace', self.db_path, False))
        self.identity_token = wiki_workspace.set_current_identity(
            wiki_workspace.WikiIdentity('1', 'teacher', 'TUTOR'))
        main.init_db()
        main.migrate_schema()
        weekly_exam.configure(main.get_db, self.context, main._sanitize_exam_html)

    def tearDown(self):
        wiki_workspace.reset_current_identity(self.identity_token)
        wiki_workspace.reset_current_workspace(self.workspace_token)
        self.tmp.cleanup()

    def context(self, school, grade, year, semester, exam, subject='영어'):
        return {
            'exam_context': dict(school=school, grade=grade, year=year, semester=semester, exam=exam),
            'digital_twin': {'id': 2, 'version': 1},
            'past_exams': [{'id': 49, 'material_type': 'PAST_EXAM'}],
            'school_prints': [{'id': 11, 'material_type': 'SCHOOL_PRINT'}],
            'ai_work_logs': [],
            'student_errors': [],
            'class_insights': [], 'generated_questions': [], 'generated_tests': [],
            'context_budget': {},
        }

    def payload(self, **overrides):
        values = {
            **self.CTX, 'round': 4, 'setType': '70', 'questionCount': 70,
            'studentPaper': '<h1>문제지</h1><p>Q1</p>',
            'answerExplanation': '<h1>해설</h1><p>1. ①</p>',
            'productionVerification': '# 근거\n- v1',
            'sourceMaterialIds': [49, 11], 'contextStatus': 'LIVING',
        }
        values.update(overrides)
        return weekly_exam.WeeklyExamReviewRequest(**values)

    def update_payload(self, **overrides):
        values = {
            'studentPaper': '<h1>문제지</h1><p>Q1 v2</p>',
            'answerExplanation': '<h1>해설</h1><p>1. ②</p>',
            'productionVerification': '# 근거\n- v2',
        }
        values.update(overrides)
        return weekly_exam.WeeklyExamArtifactsUpdate(**values)

    def hashes(self, exam_id):
        with main.get_db() as conn:
            row = conn.execute(
                'SELECT student_paper_hash,answer_explanation_hash,verification_hash FROM weekly_exam_sets WHERE id=?',
                (exam_id,)).fetchone()
            return tuple(row) if row else None

    def audit_count(self, exam_id):
        with main.get_db() as conn:
            return conn.execute('SELECT COUNT(*) c FROM weekly_exam_audit WHERE weekly_exam_id=?',
                                (exam_id,)).fetchone()['c']

    def test_draft_delete_success_removes_set_and_audit(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        out = weekly_exam.delete_weekly_exam(saved['id'])
        self.assertEqual(saved['id'], out['id'])
        self.assertEqual(4, out['round'])
        self.assertEqual([], weekly_exam.list_weekly_exams(
            '신구중', '2학년', 2026, '2학기', '중간고사'))
        self.assertIsNone(self.hashes(saved['id']))
        self.assertEqual(0, self.audit_count(saved['id']))
        with self.assertRaises(HTTPException) as missing:
            weekly_exam.view_artifact(saved['id'], 'student-paper')
        self.assertEqual(404, missing.exception.status_code)

    def test_final_delete_is_rejected(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        weekly_exam.transition_weekly_exam(
            saved['id'], weekly_exam.TransitionRequest(action='finalize'), None)
        with self.assertRaises(HTTPException) as denied:
            weekly_exam.delete_weekly_exam(saved['id'])
        self.assertEqual(409, denied.exception.status_code)
        self.assertEqual(1, len(weekly_exam.list_weekly_exams(
            '신구중', '2학년', 2026, '2학기', '중간고사')))

    def test_missing_delete_is_404(self):
        with self.assertRaises(HTTPException) as missing:
            weekly_exam.delete_weekly_exam(9999)
        self.assertEqual(404, missing.exception.status_code)

    def test_draft_replace_keeps_id_status_and_snapshot(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before_hashes = self.hashes(saved['id'])
        before_snapshot = weekly_exam.view_context_snapshot(saved['id'])['contextHash']
        out = weekly_exam.replace_weekly_exam_artifacts(saved['id'], self.update_payload())
        self.assertEqual(saved['id'], out['id'])
        self.assertEqual('FINAL', out['status'])
        self.assertEqual(saved['version'], out['version'])
        self.assertEqual(saved['round'], out['round'])
        self.assertEqual(saved['set_type'], out['set_type'])
        after_hashes = self.hashes(saved['id'])
        self.assertNotEqual(before_hashes, after_hashes)
        self.assertEqual(_sha('<h1>문제지</h1><p>Q1 v2</p>'), after_hashes[0])
        self.assertEqual(
            before_snapshot, weekly_exam.view_context_snapshot(saved['id'])['contextHash'])
        body = weekly_exam.view_artifact(saved['id'], 'student-paper').body.decode()
        self.assertIn('Q1 v2', body)
        md = weekly_exam.view_artifact(saved['id'], 'production-verification').body.decode()
        self.assertIn('v2', md)

    def test_full_replacement_of_final_preserves_original_and_versions_files(self):
        # given
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        exam_id = saved['id']
        weekly_exam.transition_weekly_exam(exam_id, weekly_exam.TransitionRequest(action='finalize'), None)
        original = self.hashes(exam_id)
        snapshot = weekly_exam.view_context_snapshot(exam_id)['contextHash']

        # when
        update = self.update_payload()
        revised = weekly_exam.replace_weekly_exam_artifacts(exam_id, update)

        # then
        self.assertNotEqual(exam_id, revised['id'])
        self.assertEqual(saved['version'] + 1, revised['version'])
        self.assertEqual(original, self.hashes(exam_id))
        self.assertEqual(snapshot, weekly_exam.view_context_snapshot(revised['id'])['contextHash'])
        expected = (_sha(update.studentPaper), _sha(update.answerExplanation), _sha(update.productionVerification))
        self.assertEqual(expected, self.hashes(revised['id']))

    def test_replace_with_unknown_source_ref_is_rejected_without_change(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before_hashes = self.hashes(saved['id'])
        with self.assertRaises(HTTPException) as bad:
            weekly_exam.replace_weekly_exam_artifacts(
                saved['id'], self.update_payload(sourceMaterialIds=[9999]))
        self.assertEqual(400, bad.exception.status_code)
        self.assertEqual(before_hashes, self.hashes(saved['id']))

    def test_missing_replace_is_404(self):
        with self.assertRaises(HTTPException) as missing:
            weekly_exam.replace_weekly_exam_artifacts(9999, self.update_payload())
        self.assertEqual(404, missing.exception.status_code)

    def test_partial_replace_paper_only_keeps_others(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before = self.hashes(saved['id'])
        out = weekly_exam.replace_weekly_exam_artifacts(
            saved['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                studentPaper='<h1>문제지</h1><p>Q1 v2</p>'))
        self.assertEqual(saved['id'], out['id'])
        self.assertEqual('FINAL', out['status'])
        self.assertEqual(saved['version'], out['version'])
        after = self.hashes(saved['id'])
        self.assertEqual(_sha('<h1>문제지</h1><p>Q1 v2</p>'), after[0])
        self.assertEqual(before[1], after[1])
        self.assertEqual(before[2], after[2])
        body = weekly_exam.view_artifact(saved['id'], 'student-paper').body.decode()
        self.assertIn('Q1 v2', body)
        expl = weekly_exam.view_artifact(saved['id'], 'answer-explanation').body.decode()
        self.assertIn('1. ①', expl)

    def test_partial_replace_explanation_only_keeps_paper(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before = self.hashes(saved['id'])
        weekly_exam.replace_weekly_exam_artifacts(
            saved['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                answerExplanation='<h1>해설</h1><p>1. ③</p>'))
        after = self.hashes(saved['id'])
        self.assertEqual(before[0], after[0])
        self.assertEqual(_sha('<h1>해설</h1><p>1. ③</p>'), after[1])
        self.assertEqual(before[2], after[2])

    def test_replace_with_no_files_is_rejected(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before = self.hashes(saved['id'])
        with self.assertRaises(HTTPException) as bad:
            weekly_exam.replace_weekly_exam_artifacts(
                saved['id'], weekly_exam.WeeklyExamArtifactsUpdate())
        self.assertEqual(400, bad.exception.status_code)
        self.assertEqual(before, self.hashes(saved['id']))

    def test_partial_replacement_of_final_preserves_original_and_versions_files(self):
        # given
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        exam_id = saved['id']
        weekly_exam.transition_weekly_exam(exam_id, weekly_exam.TransitionRequest(action='finalize'), None)
        original = self.hashes(exam_id)
        snapshot = weekly_exam.view_context_snapshot(exam_id)['contextHash']

        # when
        update = weekly_exam.WeeklyExamArtifactsUpdate(studentPaper='<p>새 문제</p>')
        revised = weekly_exam.replace_weekly_exam_artifacts(exam_id, update)

        # then
        self.assertNotEqual(exam_id, revised['id'])
        self.assertEqual(saved['version'] + 1, revised['version'])
        self.assertEqual(original, self.hashes(exam_id))
        self.assertEqual(snapshot, weekly_exam.view_context_snapshot(revised['id'])['contextHash'])
        expected = (_sha('<p>새 문제</p>'), *original[1:])
        self.assertEqual(expected, self.hashes(revised['id']))

    def test_view_artifact_is_no_store(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        for kind in ('student-paper', 'answer-explanation'):
            response = weekly_exam.view_artifact(saved['id'], kind)
            self.assertEqual('no-store', response.headers.get('Cache-Control'))

    def test_metadata_update_sets_question_count_45_and_preserves_artifacts(self):
        # given: 40문항으로 올린 STD 세트
        saved = weekly_exam.register_draft(self.payload(setType='STD', questionCount=40), actor='mcp-agent')
        before_hashes = self.hashes(saved['id'])
        # when: 문항 수만 45로 바꾸면
        out = weekly_exam.update_metadata(
            saved['id'], weekly_exam.WeeklyExamMetadataUpdate(questionCount=45), actor='admin')
        # then: 40/70 구분 없이 45로 저장되고 세트 유형·회차·파일은 그대로다
        self.assertEqual(45, out['question_count'])
        self.assertEqual('STD', out['set_type'])
        self.assertEqual(4, out['round'])
        self.assertEqual(before_hashes, self.hashes(saved['id']))
        with main.get_db() as conn:
            audit = conn.execute(
                "SELECT action,note FROM weekly_exam_audit WHERE weekly_exam_id=? ORDER BY id DESC LIMIT 1",
                (saved['id'],),
            ).fetchone()
        self.assertEqual('METADATA_UPDATED', audit['action'])
        self.assertIn('question_count 40→45', audit['note'])

    def test_metadata_update_keeps_question_count_when_only_set_type_changes(self):
        # given: 기존 70 유형으로 저장된 70문항 세트
        saved = weekly_exam.register_draft(self.payload(setType='70', questionCount=70), actor='mcp-agent')
        # when: 세트 유형만 STD로 바꾸면
        out = weekly_exam.update_metadata(
            saved['id'], weekly_exam.WeeklyExamMetadataUpdate(setType='STD'), actor='admin')
        # then: 문항 수는 유형에 맞춰 바뀌지 않고 그대로 70이다
        self.assertEqual('STD', out['set_type'])
        self.assertEqual(70, out['question_count'])

    def test_metadata_update_rejects_duplicate_round(self):
        # given: 같은 시험의 4회·5회 STD 세트
        saved = weekly_exam.register_draft(self.payload(setType='STD', questionCount=40), actor='mcp-agent')
        other = weekly_exam.register_draft(self.payload(round=5, setType='STD', questionCount=45), actor='mcp-agent')
        # when: 4회를 5회로 바꾸려 하면
        with self.assertRaises(HTTPException) as duplicate:
            weekly_exam.update_metadata(
                saved['id'], weekly_exam.WeeklyExamMetadataUpdate(round=5))
        # then: 409로 막히고 다른 회차는 그대로다
        self.assertEqual(409, duplicate.exception.status_code)
        self.assertEqual(45, other['question_count'])

    def test_partial_replace_md_only_keeps_html(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before = self.hashes(saved['id'])
        weekly_exam.replace_weekly_exam_artifacts(
            saved['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                productionVerification='# 근거\n- v9'))
        after = self.hashes(saved['id'])
        self.assertEqual(before[0], after[0])
        self.assertEqual(before[1], after[1])
        self.assertEqual(_sha('# 근거\n- v9'), after[2])
        expl = weekly_exam.view_artifact(saved['id'], 'answer-explanation').body.decode()
        self.assertIn('1. ①', expl)

    def test_partial_replace_two_combo_keeps_third(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        before = self.hashes(saved['id'])
        weekly_exam.replace_weekly_exam_artifacts(
            saved['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                studentPaper='<h1>문제지</h1><p>Q1 v2</p>',
                answerExplanation='<h1>해설</h1><p>1. ②</p>'))
        after = self.hashes(saved['id'])
        self.assertEqual(_sha('<h1>문제지</h1><p>Q1 v2</p>'), after[0])
        self.assertEqual(_sha('<h1>해설</h1><p>1. ②</p>'), after[1])
        self.assertEqual(before[2], after[2])

    def test_missing_fields_are_not_nulled(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        weekly_exam.replace_weekly_exam_artifacts(
            saved['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                studentPaper='<h1>문제지</h1><p>Q1 v2</p>'))
        with main.get_db() as conn:
            row = conn.execute(
                'SELECT student_paper_name,student_paper_html,answer_explanation_name,'
                'answer_explanation_html,verification_name,verification_md '
                'FROM weekly_exam_sets WHERE id=?', (saved['id'],)).fetchone()
        self.assertTrue(row['student_paper_name'])
        self.assertIn('Q1 v2', row['student_paper_html'])
        self.assertTrue(row['answer_explanation_name'])
        self.assertIn('1. ①', row['answer_explanation_html'])
        self.assertTrue(row['verification_name'])
        self.assertIn('v1', row['verification_md'])
        for key in ('student_paper_html', 'answer_explanation_html', 'verification_md'):
            self.assertIsNotNone(row[key])

    def test_replace_does_not_touch_other_sets(self):
        first = weekly_exam.register_draft(self.payload(round=4), actor='mcp-agent')
        second = weekly_exam.register_draft(self.payload(round=5), actor='mcp-agent')
        other_before = self.hashes(second['id'])
        with main.get_db() as conn:
            other_row_before = dict(conn.execute(
                'SELECT round,set_type,status,version,school,grade FROM weekly_exam_sets WHERE id=?',
                (second['id'],)).fetchone())
        weekly_exam.replace_weekly_exam_artifacts(
            first['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                studentPaper='<h1>문제지</h1><p>Q1 v2</p>'))
        self.assertEqual(other_before, self.hashes(second['id']))
        with main.get_db() as conn:
            other_row_after = dict(conn.execute(
                'SELECT round,set_type,status,version,school,grade FROM weekly_exam_sets WHERE id=?',
                (second['id'],)).fetchone())
        self.assertEqual(other_row_before, other_row_after)

    def test_deleted_key_can_be_registered_again_without_duplicate(self):
        saved = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        weekly_exam.delete_weekly_exam(saved['id'])
        again = weekly_exam.register_draft(self.payload(), actor='mcp-agent')
        self.assertNotEqual(saved['id'], again['id'])
        rows = weekly_exam.list_weekly_exams('신구중', '2학년', 2026, '2학기', '중간고사')
        self.assertEqual(1, len(rows))
        self.assertEqual('FINAL', rows[0]['status'])

    def test_metadata_update_requires_admin(self):
        saved = weekly_exam.register_draft(self.payload(setType='40', questionCount=40), actor='mcp-agent')
        wiki_workspace.reset_current_identity(self.identity_token)
        self.identity_token = wiki_workspace.set_current_identity(
            wiki_workspace.WikiIdentity('2', 'teacher', 'TUTOR'))
        with self.assertRaises(HTTPException) as denied:
            weekly_exam.update_weekly_exam_metadata(
                saved['id'], weekly_exam.WeeklyExamMetadataUpdate(setType='70'))
        self.assertEqual(403, denied.exception.status_code)
        with main.get_db() as conn:
            row = conn.execute('SELECT set_type,question_count FROM weekly_exam_sets WHERE id=?',
                               (saved['id'],)).fetchone()
        self.assertEqual('40', row['set_type'])
        self.assertEqual(40, row['question_count'])
        with self.assertRaises(HTTPException) as empty:
            weekly_exam.update_metadata(
                saved['id'], weekly_exam.WeeklyExamMetadataUpdate())
        self.assertEqual(400, empty.exception.status_code)


if __name__ == '__main__':
    unittest.main()
