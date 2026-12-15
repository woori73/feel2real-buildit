import hashlib
import hmac
import json
import time
from pathlib import Path

from test_workspace_isolation import WorkspaceIsolationTest, identity_headers, SECRET

import main
import workspace

TOOL_NAMES = {
    'get_final_context', 'get_jikbo_context', 'get_material_pages', 'get_csat_problem_context',
    'get_csat_weakness', 'list_exam_contexts', 'save_final', 'save_jikbo', 'save_hit_report', 'save_generated_test', 'save_generated_questions',
    'save_class_insights', 'register_weekly_exam_draft',
}
EXAM = {'school': '가명학교', 'grade': '2학년', 'year': 2026, 'semester': '2학기', 'exam': '기말'}


class CodiScopedMcpTest(WorkspaceIsolationTest):
    def rpc(self, uid, phase, tool='', arguments=None, *, tamper=False, override=None):
        body = json.dumps({'phase': phase, 'tool': tool, 'arguments': arguments or {}}).encode()
        timestamp = str(int(time.time()))
        signed = f'codi-wiki-rpc\n{uid}\n{timestamp}\n{hashlib.sha256(body).hexdigest()}'.encode()
        headers = {**identity_headers(uid, 'fixture-' + uid), 'X-BuildIt-Codi-Time': timestamp,
                   'X-BuildIt-Codi-Signature': hmac.new(SECRET.encode(), signed, hashlib.sha256).hexdigest()}
        if override is not None:
            headers['X-BuildIt-Wiki-Workspace'] = override
        return self.client.post('/api/codi/mcp', content=body + (b' ' if tamper else b''), headers=headers)

    def test_givenSignedOwner_whenListing_thenCanonicalCatalogAndNoWorkspaceProvision(self):
        result = self.rpc('t1', 'list')
        self.assertEqual(result.status_code, 200, result.text)
        self.assertEqual({tool['name'] for tool in result.json()['tools']}, TOOL_NAMES)
        self.assertIsNone(workspace.existing_workspace(workspace.WikiIdentity('t1', 'fixture-t1', 'TUTOR'), main.DB_PATH))
        self.assertEqual(self.rpc('t1', 'list', tamper=True).status_code, 403)
        unsigned_rpc = self.client.post('/api/codi/mcp', headers=identity_headers('t1', 'fixture-t1'))
        self.assertEqual(unsigned_rpc.status_code, 403)

    def test_givenSeparateOwners_whenPreparingAndApproving_thenOnlyOwnWorkspaceIsWritten(self):
        for uid in ('t1', 't2'):
            self.client.get('/api/schools', headers=identity_headers(uid, 'fixture-' + uid))
        w1 = workspace.existing_workspace(workspace.WikiIdentity('t1', 'fixture-t1', 'TUTOR'), main.DB_PATH)
        w2 = workspace.existing_workspace(workspace.WikiIdentity('t2', 'fixture-t2', 'TUTOR'), main.DB_PATH)
        before = Path(w1.database_path).read_bytes()
        other_before = Path(w2.database_path).read_bytes()
        args = {**EXAM, 'title': '가명 시험 자료', 'html_text': '<p>자료 본문</p>'}
        draft = self.rpc('t1', 'prepare', 'save_final', args, override=w2.workspace_id)
        self.assertIn('가명 시험 자료', draft.json().get('summary', ''), draft.text)
        self.assertNotIn('confirm_token', draft.text)
        self.assertEqual(Path(w1.database_path).read_bytes(), before)
        self.assertEqual(self.rpc('t1', 'read', 'save_final', args).status_code, 403)
        approved = self.rpc('t1', 'apply', 'save_final', args, override=w2.workspace_id)
        self.assertFalse(approved.json()['isError'], approved.text)
        self.assertEqual(Path(w2.database_path).read_bytes(), other_before)
        found = self.rpc('t1', 'read', 'get_final_context', EXAM)
        other = self.rpc('t2', 'read', 'get_final_context', EXAM)
        self.assertIn('가명 시험 자료', found.text)
        self.assertNotIn('가명 시험 자료', other.text)
        self.assertNotIn('confirm_token', approved.text)

    def test_givenWikiStudent_whenReadingByAlias_thenResultsDoNotContainOriginalName(self):
        self.create_student(identity_headers('t1', 'fixture-t1'), '시험가명')
        found = self.rpc('t1', 'read', 'get_csat_weakness', {'student': '시○○명'})
        self.assertFalse(found.json()['isError'], found.text)
        self.assertIn('시○○명', found.text)
        self.assertNotIn('시험가명', found.text)

    def test_givenInsightsDraft_whenOwnerApproves_thenCanonicalWriteRunsOnce(self):
        self.client.get('/api/schools', headers=identity_headers('t1', 'fixture-t1'))
        own = workspace.existing_workspace(workspace.WikiIdentity('t1', 'fixture-t1', 'TUTOR'), main.DB_PATH)
        before = Path(own.database_path).read_bytes()
        args = {'content': '시험용 수업 관찰', 'source': 'director'}
        draft = self.rpc('t1', 'prepare', 'save_class_insights', args)
        self.assertIn('시험용 수업 관찰', draft.json().get('summary', ''), draft.text)
        self.assertEqual(Path(own.database_path).read_bytes(), before)
        result = self.rpc('t1', 'apply', 'save_class_insights', args)
        self.assertFalse(result.json()['isError'], result.text)
        rows = self.client.get('/api/educator-insights', headers=identity_headers('t1', 'fixture-t1')).json()
        self.assertEqual([row['content'] for row in rows], ['시험용 수업 관찰'])


    def test_givenStoredAlias_whenAskingForExamWithoutYearOrTerm_thenContextFindsTheSameMaterial(self):
        owner = identity_headers('t1', 'fixture-t1')
        self.client.get('/api/schools', headers=owner)
        args = {**EXAM, 'school': '덕명여자중학교', 'title': '가명 시험 자료', 'html_text': '<p>자료 본문</p>'}
        self.assertFalse(self.rpc('t1', 'apply', 'save_final', args).json()['isError'])
        index = self.rpc('t1', 'read', 'list_exam_contexts')
        result = self.rpc('t1', 'read', 'get_final_context', {'school':'덕명중', 'grade':'2', 'exam':'기말고사'})
        self.assertIn('덕명여자중학교', index.text)
        self.assertIn('가명 시험 자료', result.text)
        self.assertIn('덕명여자중학교', result.text)
        wrong_level = self.rpc('t1', 'read', 'get_final_context', {'school':'덕명중','grade':'고2','exam':'기말'})
        self.assertNotIn('가명 시험 자료', wrong_level.text)

    def test_givenCodiAttachmentPdf_whenOwnerApprovedUploadArrives_thenMaterialIsOnlyInOwnWorkspace(self):
        # given: 코디가 원장 승인 뒤 보내는 요청과 같은 모양(서명된 신원 + multipart PDF, 학습자료·기출)
        owner, other = identity_headers('t1', 'fixture-t1'), identity_headers('t2', 'fixture-t2')
        self.client.get('/api/schools', headers=other)
        form = {'core_type': 'school_print', 'material_type': 'PAST_EXAM', 'subject': '영어', 'title': '코디 첨부',
                **{key: str(value) for key, value in EXAM.items()}}
        pdf = b'%PDF-1.7\n% codi attachment\n'

        # when
        saved = self.client.post('/api/exam-materials', headers=owner, data=form,
                                 files={'original': ('codi-material.pdf', pdf, 'application/pdf')})

        # then
        self.assertEqual(saved.status_code, 201, saved.text)
        self.assertEqual(saved.json()['material_type'], 'PAST_EXAM')
        query = {**{key: str(value) for key, value in EXAM.items()}, 'material_type': 'PAST_EXAM'}
        mine = self.client.get('/api/exam-materials', headers=owner, params=query).json()
        theirs = self.client.get('/api/exam-materials', headers=other, params=query).json()
        self.assertEqual([item['title'] for item in mine], ['코디 첨부'])
        self.assertEqual(theirs, [])
        original = self.client.get(f"/api/exam-materials/{saved.json()['id']}/original", headers=owner)
        self.assertEqual(original.content, pdf)
