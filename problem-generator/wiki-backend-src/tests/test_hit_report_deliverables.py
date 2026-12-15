"""적중률 리포트 칸(원장 지시 2026-12-15): 시험 Context별 저장·목록·Context 노출·삭제, MCP 저장은 확인 뒤에만."""
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from fastapi import HTTPException

BACKEND = Path(__file__).resolve().parents[1] / 'backend'
sys.path.insert(0, str(BACKEND))
os.environ.setdefault('BUILDIT_WIKI_DB_PATH', str(Path(tempfile.gettempdir()) / 'buildit-wiki-hit-report.db'))
os.environ.setdefault('BUILDIT_WIKI_WORKSPACE', tempfile.gettempdir())
import main  # noqa: E402
import mcp_server  # noqa: E402

CTX = dict(school='가짜중', grade='중1', year=2026, semester='2학기', exam='기말고사')


class HitReportDeliverableTest(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.old_db = main.DB_PATH
        main.DB_PATH = str(Path(self.temp_dir.name) / 'test.db')
        main.init_db(); main.migrate_schema()

    def tearDown(self):
        main.DB_PATH = self.old_db
        self.temp_dir.cleanup()

    def save(self, title='적중률 리포트', html='<p>29/31 · 93.5%</p>'):
        return main.create_hit_report_deliverable(CTX['school'], CTX['grade'], CTX['year'], CTX['semester'], CTX['exam'],
                                                  title, None, None, '', html_text=html)

    def test_givenHtml_whenSaving_thenListedForSameExamOnly(self):
        # given
        created = self.save()
        main.create_hit_report_deliverable('다른중', '중1', 2026, '2학기', '기말고사', '다른 학교', None, None, '', html_text='<p>x</p>')
        # when
        rows = main.list_hit_report_deliverables(**CTX)
        # then
        self.assertEqual([created['id']], [row['id'] for row in rows])
        self.assertEqual(1, rows[0]['has_html'])
        self.assertEqual('<p>29/31 · 93.5%</p>', main.open_hit_report_html(created['id']).body.decode())

    def test_givenNothing_whenSaving_thenRejected(self):
        # given / when / then
        with self.assertRaises(HTTPException) as raised:
            self.save(html='')
        self.assertEqual(400, raised.exception.status_code)

    def test_givenSavedReport_whenReadingFinalContext_thenHitReportsIncluded(self):
        # given
        self.save(title='2학기말 적중률')
        # when
        context = main.get_final_workspace_context(**CTX)
        # then
        items = context['hit_report_deliverables']
        self.assertEqual(['2학기말 적중률'], [item['title'] for item in items])
        self.assertEqual('hit_report', items[0]['type'])

    def test_givenSavedReport_whenDeleting_thenGoneAndSecondDelete404(self):
        # given
        created = self.save()
        # when
        main.delete_hit_report_deliverable(created['id'])
        # then
        self.assertEqual([], main.list_hit_report_deliverables(**CTX))
        with self.assertRaises(HTTPException) as raised:
            main.delete_hit_report_deliverable(created['id'])
        self.assertEqual(404, raised.exception.status_code)


class SaveHitReportToolTest(unittest.TestCase):
    def setUp(self):
        self.env = mock.patch.dict(os.environ, {mcp_server.MCP_API_KEY_ENV: 'test-key'})
        self.env.start()
        self.saved = []
        self.patch = mock.patch.object(mcp_server, '_save_hit_report',
                                       side_effect=lambda *a: self.saved.append(a) or {'id': 7})
        self.patch.start()

    def tearDown(self):
        self.patch.stop()
        self.env.stop()

    def test_givenNoToken_whenSaveHitReport_thenNotSavedAndSummaryShown(self):
        # given / when
        out = mcp_server.save_hit_report(**CTX, title='적중률', html_text='<p>x</p>')
        # then
        self.assertEqual('needs_confirmation', out['status'])
        self.assertIn('적중률 리포트 저장', out['summary'])
        self.assertEqual([], self.saved)

    def test_givenSameValuesAndToken_whenSaveHitReport_thenSavedOnce(self):
        # given
        first = mcp_server.save_hit_report(**CTX, html_text='<p>x</p>')
        # when
        out = mcp_server.save_hit_report(**CTX, html_text='<p>x</p>', confirm_token=first['confirm_token'])
        # then
        self.assertEqual({'id': 7}, out)
        self.assertEqual(1, len(self.saved))

    def test_givenTokenFromFinal_whenSaveHitReport_thenRejected(self):
        # given
        first = mcp_server.save_final(**CTX, html_text='<p>x</p>')
        # when / then
        with self.assertRaisesRegex(ValueError, '다릅니다'):
            mcp_server.save_hit_report(**CTX, html_text='<p>x</p>', confirm_token=first['confirm_token'])
        self.assertEqual([], self.saved)


if __name__ == '__main__':
    unittest.main()
