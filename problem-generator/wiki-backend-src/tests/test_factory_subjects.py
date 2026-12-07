import os
import sys
import tempfile
import unittest
from unittest.mock import patch
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'backend'))
os.environ.setdefault('BUILDIT_WIKI_DB_PATH', str(Path(tempfile.gettempdir()) / 'wiki-factory-subjects.db'))
import main
import mcp_server


class FactorySubjectTest(unittest.TestCase):
    def setUp(self):
        self.enterContext(patch.dict(os.environ, {mcp_server.MCP_API_KEY_ENV: "unit-test-only"}))
        self.enterContext(patch.object(main.weekly_exam, "_get_db", main.get_db))
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        previous = main.DB_PATH
        self.addCleanup(setattr, main, 'DB_PATH', previous)
        main.DB_PATH = str(Path(folder.name) / 'wiki.db')
        main.init_db()
        main.migrate_schema()

    def test_given_shared_school_exam_when_loading_custom_subject_then_only_its_sources_and_final_appear(self):
        exam = dict(school='연습고', grade='1학년', year=2026, semester='1학기', exam='기말')
        for subject in ['영어', '물리학Ⅰ', '정보']:
            main.create_exam_material('school_print', **exam, subject=subject, title=subject, student_id=None, original=None,
                                     json_text='', json_file=None, html_text='<p>자료</p>')
            args = dict(**exam, subject=subject, title=subject, html_text='<p>완성</p>')
            pending = mcp_server.save_final(**args)
            mcp_server.save_final(**args, confirm_token=pending['confirm_token'])

        for subject in ['영어', '물리학Ⅰ', '정보']:
            where = exam if subject == '영어' else dict(**exam, subject=subject)
            final = mcp_server.get_final_context(**where)
            jikbo = mcp_server.get_jikbo_context(**where)
            self.assertEqual(subject, final['exam_context']['subject'])
            self.assertEqual([subject], [x['title'] for x in final['final_deliverables']])
            self.assertEqual([subject], [x['title'] for x in final['school_prints']])
            self.assertEqual(subject, jikbo['latest_final']['title'])
        self.assertEqual(3, len(main.list_material_contexts()))

    def test_given_confirmed_physics_payload_when_reused_for_history_then_no_history_final_is_written(self):
        args = dict(school='연습고', grade='1학년', year=2026, semester='1학기', exam='기말', html_text='<p>연습</p>')
        token = mcp_server.save_final(**args, subject='물리학Ⅰ')['confirm_token']
        with self.assertRaises(ValueError):
            mcp_server.save_final(**args, subject='한국사', confirm_token=token)
        with main.get_db() as conn:
            self.assertEqual(0, conn.execute('SELECT COUNT(*) FROM final_deliverables').fetchone()[0])
