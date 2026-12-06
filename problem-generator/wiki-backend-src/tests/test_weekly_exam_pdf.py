"""Binary preservation and HTML compatibility for weekly paper uploads."""
import base64
import io
import zipfile
import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from fastapi import FastAPI, HTTPException
from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'backend'))
import weekly_exam
import workspace

PDF = b'%PDF-1.7\n%\xe2\xe3\xcf\xd3\n1 0 obj<</Type/Catalog>>endobj\n%%EOF\n'
PDF_DATA = weekly_exam.PDF_PREFIX + base64.b64encode(PDF).decode('ascii')


class WeeklyExamPdfTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = str(Path(self.tmp.name) / 'weekly.db')
        self.identity = workspace.set_current_identity(workspace.WikiIdentity('1', 'teacher', 'TUTOR'))
        self.scope = workspace.set_current_workspace(workspace.WikiWorkspace('pdf-owner', self.path, False))
        with self.db() as conn:
            weekly_exam.init_schema(conn)
        weekly_exam.configure(self.db, lambda *args: {}, lambda value: value)
        app = FastAPI()
        app.include_router(weekly_exam.router)
        self.client = TestClient(app)

    def db(self):
        conn = sqlite3.connect(self.path)
        conn.row_factory = sqlite3.Row
        return conn

    def tearDown(self):
        self.client.close()
        workspace.reset_current_workspace(self.scope)
        workspace.reset_current_identity(self.identity)
        self.tmp.cleanup()

    def payload(self, **overrides):
        values = dict(school='압구정중', grade='2학년', year=2026, semester='2학기',
                      examType='기말고사', round=1, questionCount=40,
                      studentPaper=PDF_DATA, studentPaperName='문제지.PDF',
                      answerExplanation=PDF_DATA, answerExplanationName='정답해설.pdf',
                      productionVerification='# 출제검수')
        values.update(overrides)
        return values

    def test_given_pdf_when_register_view_download_then_preserve_all_binary_bytes(self):
        created = self.client.post('/api/weekly-exams/draft', json=self.payload())
        self.assertEqual(201, created.status_code, created.text)
        row = created.json()
        self.assertEqual('FINAL', row['status'])
        for kind in ('student-paper', 'answer-explanation'):
            for suffix in ('', '/download'):
                response = self.client.get(f"/api/weekly-exams/{row['id']}/artifacts/{kind}{suffix}")
                self.assertEqual(200, response.status_code)
                self.assertEqual(PDF, response.content)
                self.assertEqual('application/pdf', response.headers['content-type'])
                self.assertIn('.pdf', response.headers['content-disposition'])
                self.assertEqual('no-store', response.headers['cache-control'])
        self.assertNotIn(PDF_DATA, str(row))

    def test_given_mixed_pdf_html_when_register_then_keep_html_layout_and_clean_script(self):
        html = '<!doctype html><style>@page{size:A4}</style><h1>해설</h1><script>alert(1)</script>'
        row = weekly_exam.register_draft(weekly_exam.WeeklyExamReviewRequest(**self.payload(
            answerExplanation=html, answerExplanationName='해설.html')))
        response = weekly_exam.view_artifact(row['id'], 'answer-explanation')
        self.assertIn(b'@page{size:A4}', response.body)
        self.assertNotIn(b'<script>', response.body)
        self.assertTrue(response.headers['content-type'].startswith('text/html'))

    def test_given_html_draft_when_replace_with_pdf_then_other_artifacts_stay_unchanged(self):
        row = weekly_exam.register_draft(weekly_exam.WeeklyExamReviewRequest(**self.payload(
            studentPaper='<h1>기존 문제지</h1>', studentPaperName='paper.html')))
        updated = self.client.put(f"/api/weekly-exams/{row['id']}/artifacts", json={
            'studentPaper': PDF_DATA, 'studentPaperName': 'new.pdf'})
        self.assertEqual(200, updated.status_code, updated.text)
        self.assertEqual('new.pdf', updated.json()['student_paper_name'])
        self.assertEqual(row['answer_explanation_hash'], updated.json()['answer_explanation_hash'])
        self.assertEqual(row['verification_hash'], updated.json()['verification_hash'])
        self.assertEqual(PDF, weekly_exam.view_artifact(row['id'], 'student-paper').body)
        # Switching back to HTML must restore HTML MIME and extension too.
        weekly_exam.replace_artifacts(row['id'], weekly_exam.WeeklyExamArtifactsUpdate(
            studentPaper='<h1>수정 문제지</h1>', studentPaperName='new.html'))
        self.assertTrue(weekly_exam.view_artifact(row['id'], 'student-paper').headers['content-type'].startswith('text/html'))

    def test_given_final_when_replace_pdf_then_old_version_is_preserved(self):
        row = weekly_exam.register_draft(weekly_exam.WeeklyExamReviewRequest(**self.payload()))
        with self.db() as conn:
            conn.execute("UPDATE weekly_exam_sets SET status='FINAL' WHERE id=?", (row['id'],))
        replacement = b'%PDF-1.7\n%replacement\n%%EOF\n'
        data = weekly_exam.PDF_PREFIX + base64.b64encode(replacement).decode('ascii')
        new = weekly_exam.replace_artifacts(row['id'], weekly_exam.WeeklyExamArtifactsUpdate(
            studentPaper=data, studentPaperName='revision.pdf'))
        self.assertEqual('FINAL', new['status'])
        self.assertEqual(2, new['version'])
        self.assertEqual(PDF, weekly_exam.view_artifact(row['id'], 'student-paper').body)
        self.assertEqual(replacement, weekly_exam.view_artifact(new['id'], 'student-paper').body)

    def test_given_invalid_pdf_when_register_then_reject_without_a_saved_set(self):
        for content in (weekly_exam.PDF_PREFIX + '%%%invalid',
                        weekly_exam.PDF_PREFIX + base64.b64encode(b'<html>fake</html>').decode(),
                        '<h1>HTML with PDF extension</h1>', 'data:text/html;base64,PHNjcmlwdD4='):
            with self.subTest(content=content[:50]):
                response = self.client.post('/api/weekly-exams/draft', json=self.payload(studentPaper=content))
                self.assertEqual(400, response.status_code)
        with self.db() as conn:
            self.assertEqual(0, conn.execute('SELECT COUNT(*) FROM weekly_exam_sets').fetchone()[0])
        with patch.object(weekly_exam, 'MAX_PAPER_BYTES', 5):
            with self.assertRaises(HTTPException):
                weekly_exam._clean_paper(PDF_DATA, 'too-large.pdf')

    def test_given_anonymous_when_viewing_pdf_then_require_the_same_operator_login(self):
        row = weekly_exam.register_draft(weekly_exam.WeeklyExamReviewRequest(**self.payload()))
        token = workspace.set_current_identity(None)
        try:
            response = self.client.get(f"/api/weekly-exams/{row['id']}/artifacts/student-paper")
            self.assertEqual(401, response.status_code)
        finally:
            workspace.reset_current_identity(token)

    def test_given_no_verification_when_registering_then_save_papers_without_a_fake_md(self):
        for round_, value in enumerate(('omitted', None, '', '   \n'), start=1):
            with self.subTest(value=value):
                payload = self.payload(round=round_)
                if value == 'omitted':
                    payload.pop('productionVerification')
                else:
                    payload['productionVerification'] = value
                response = self.client.post('/api/weekly-exams/draft', json=payload)
                self.assertEqual(201, response.status_code, response.text)
                row = response.json()
                self.assertEqual('', row['verification_name'])
                self.assertEqual('', row['verification_hash'])
                self.assertEqual(PDF, weekly_exam.view_artifact(row['id'], 'student-paper').body)
                updated = weekly_exam.replace_artifacts(row['id'], weekly_exam.WeeklyExamArtifactsUpdate(
                    studentPaper=PDF_DATA, studentPaperName='revision.pdf'))
                self.assertEqual('', updated['verification_name'])
                self.assertEqual('', updated['verification_hash'])
                for suffix in ('', '/download'):
                    absent = self.client.get(f"/api/weekly-exams/{row['id']}/artifacts/production-verification{suffix}")
                    self.assertEqual(404, absent.status_code)

    def test_given_optional_md_when_supplied_then_preserve_the_original_name_and_body(self):
        verification = '  # 제작·검수\n\n- 원문을 그대로 보관합니다.\n'
        created = self.client.post('/api/weekly-exams/draft', json=self.payload(
            productionVerification=verification, productionVerificationName='출제검수.md'))
        self.assertEqual(201, created.status_code, created.text)
        row = created.json()
        self.assertEqual('출제검수.md', row['verification_name'])
        response = self.client.get(f"/api/weekly-exams/{row['id']}/artifacts/production-verification/download")
        self.assertEqual(verification.encode('utf-8'), response.content)

    def document(self, ext):
        if ext in ('.doc', '.hwp'):
            return bytes.fromhex('d0cf11e0a1b11ae1') + bytes(range(256)) * 2
        output = io.BytesIO()
        with zipfile.ZipFile(output, 'w') as archive:
            names = ('[Content_Types].xml', 'word/document.xml') if ext == '.docx' else ('mimetype', 'Contents/content.hpf')
            for name in names:
                archive.writestr(name, 'original content')
        return output.getvalue()

    def test_given_office_originals_when_registered_replaced_and_downloaded_then_preserve_bytes(self):
        for round_, ext in enumerate(('.hwp', '.hwpx', '.doc', '.docx'), 1):
            with self.subTest(ext=ext):
                data = self.document(ext)
                mime = weekly_exam.BINARY_FORMATS[ext]
                envelope = f'data:{mime};base64,' + base64.b64encode(data).decode()
                created = self.client.post('/api/weekly-exams/draft', json=self.payload(
                    round=round_, studentPaper=envelope, studentPaperName='문제'+ext.upper(),
                    answerExplanation=envelope, answerExplanationName='정답'+ext))
                self.assertEqual(201, created.status_code, created.text)
                row = created.json()
                for kind in ('student-paper', 'answer-explanation'):
                    for suffix in ('', '/download'):
                        response = self.client.get(f"/api/weekly-exams/{row['id']}/artifacts/{kind}{suffix}")
                        self.assertEqual(data, response.content)
                        self.assertEqual(mime, response.headers['content-type'])
                        self.assertTrue(response.headers['content-disposition'].startswith('attachment;'))
                        self.assertIn(ext, response.headers['content-disposition'])
                updated = self.client.put(f"/api/weekly-exams/{row['id']}/artifacts", json={
                    'studentPaper': PDF_DATA, 'studentPaperName': 'replacement.pdf'})
                self.assertEqual(200, updated.status_code, updated.text)
                self.assertEqual(data, self.client.get(f"/api/weekly-exams/{row['id']}/artifacts/answer-explanation/download").content)

    def test_given_collection_when_saved_then_keep_numbered_rounds_and_context_separate(self):
        numbered = self.client.post('/api/weekly-exams/draft', json=self.payload()).json()
        created = self.client.post('/api/weekly-exams/draft', json=self.payload(
            round=0, materialScope='collection', paperLayout='combined', questionCount=400,
            answerExplanation='', roundLabel='1~10회 전체 모음'))
        self.assertEqual(201, created.status_code, created.text)
        collection = created.json()
        self.assertEqual('collection', collection['material_scope'])
        self.assertEqual('combined', collection['paper_layout'])
        self.assertEqual('', collection['answer_explanation_name'])
        self.assertEqual(PDF, self.client.get(f"/api/weekly-exams/{collection['id']}/artifacts/student-paper/download").content)
        self.assertEqual(404, self.client.get(f"/api/weekly-exams/{collection['id']}/artifacts/answer-explanation").status_code)
        args = ('압구정중', '2학년', 2026, '2학기', '기말고사')
        self.assertEqual(2, len(weekly_exam.list_weekly_exams(*args)))
        self.assertEqual([numbered['id']], [row['id'] for row in weekly_exam.final_context_items(*args)])
        self.assertEqual([1], [row['round'] for row in weekly_exam.list_public_weekly_metadata(*args)])
        # Existing artifact replacement also works for a combined collection.
        updated = self.client.put(f"/api/weekly-exams/{collection['id']}/artifacts", json={
            'studentPaper': PDF_DATA, 'studentPaperName': 'updated.pdf'})
        self.assertEqual(200, updated.status_code, updated.text)
        self.assertEqual('combined', updated.json()['paper_layout'])
        self.assertEqual(400, self.client.put(f"/api/weekly-exams/{collection['id']}/artifacts", json={
            'answerExplanation': PDF_DATA, 'answerExplanationName': 'answer.pdf'}).status_code)

    def test_given_different_collection_names_when_registered_then_both_remain_and_same_name_is_rejected(self):
        first = self.client.post('/api/weekly-exams/draft', json=self.payload(
            round=0, materialScope='collection', roundLabel='직보 문제와 정답'))
        second = self.client.post('/api/weekly-exams/draft', json=self.payload(
            round=0, materialScope='collection', roundLabel='교재와 예상문제 1-9회 정답'))
        self.assertEqual(201, first.status_code, first.text)
        self.assertEqual(201, second.status_code, second.text)
        duplicate = self.client.post('/api/weekly-exams/draft', json=self.payload(
            round=0, materialScope='collection', roundLabel='  직보 문제와 정답  '))
        self.assertEqual(409, duplicate.status_code)
        self.assertIn('같은 이름', duplicate.json()['detail'])
        for row in (first.json(), second.json()):
            self.assertEqual(PDF, self.client.get(
                f"/api/weekly-exams/{row['id']}/artifacts/student-paper").content)
        # Deleting one collection must preserve the other collection's files.
        self.assertEqual(200, self.client.delete(f"/api/weekly-exams/{first.json()['id']}").status_code)
        self.assertEqual(PDF, self.client.get(
            f"/api/weekly-exams/{second.json()['id']}/artifacts/student-paper").content)

    def test_given_separate_collection_when_saved_then_both_originals_remain_available(self):
        created = self.client.post('/api/weekly-exams/draft', json=self.payload(
            round=0, materialScope='collection', questionCount=400))
        self.assertEqual(201, created.status_code, created.text)
        self.assertEqual('전체 모음', created.json()['round_name'])
        for kind in ('student-paper', 'answer-explanation'):
            self.assertEqual(PDF, self.client.get(f"/api/weekly-exams/{created.json()['id']}/artifacts/{kind}/download").content)

    def test_given_invalid_document_or_scope_then_reject_without_saving(self):
        for ext, mime in weekly_exam.BINARY_FORMATS.items():
            fake = f'data:{mime};base64,' + base64.b64encode(b'<html>not a document</html>').decode()
            response = self.client.post('/api/weekly-exams/draft', json=self.payload(studentPaper=fake, studentPaperName='bad'+ext))
            self.assertEqual(400, response.status_code, response.text)
        for fields in ({'round': 0}, {'round': 1, 'materialScope': 'collection'},
                       {'questionCount': 201}, {'answerExplanation': ''},
                       {'paperLayout': 'combined', 'answerExplanation': ''}):
            self.assertEqual(422, self.client.post('/api/weekly-exams/draft', json=self.payload(**fields)).status_code)
        with self.db() as conn:
            self.assertEqual(0, conn.execute('SELECT COUNT(*) FROM weekly_exam_sets').fetchone()[0])


if __name__ == '__main__':
    unittest.main()
