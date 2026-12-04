import io
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path

from fastapi import HTTPException, UploadFile

BACKEND = Path(__file__).resolve().parents[1] / 'backend'
sys.path.insert(0, str(BACKEND))
os.environ.setdefault('BUILDIT_WIKI_DB_PATH', str(Path(tempfile.gettempdir()) / 'buildit-wiki-textbook-bootstrap.db'))
os.environ.setdefault('BUILDIT_WIKI_WORKSPACE', tempfile.gettempdir())
import main  # noqa: E402
import workspace  # noqa: E402


def _pdf(name: str, body: bytes = b'%PDF-1.4 fake', content_type: str = 'application/pdf') -> UploadFile:
    return UploadFile(filename=name, file=io.BytesIO(body), headers={'content-type': content_type})


def _create(**kw):
    # FastAPI Form(...) 기본값은 요청 처리 시점에만 해석된다. 함수를 직접 부르는 단위 테스트는
    # 모든 인자를 명시해야 한다(create_exam_material 테스트와 동일 패턴).
    params = dict(grade='', publisher='', lesson='', title='', tags='', author='',
                  page_total=0, page_extracted=0, content_html='')
    params.update(kw)
    params.setdefault('file', _pdf('m.pdf'))
    return main.create_textbook_material(**params)


class TextbookMaterialTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        main.DB_PATH = str(Path(self.temp.name) / 'test.db')
        main.init_db(); main.migrate_schema()

    def tearDown(self): self.temp.cleanup()

    def test_original_blob_and_content_persist_and_are_downloadable(self):
        created = _create(
            grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='2과',
            title='2과 문제자료', tags='본문,문법', author='박정민 원장',
            page_total=55, page_extracted=55, content_html='<p>추출 본문</p>',
            file=_pdf('yunjeongmi-2.pdf', b'%PDF-1.4 ' + b'x' * 5000))
        self.assertEqual(55, created['page_total'])
        self.assertEqual(1, created['has_content'])

        listing = main.list_textbook_materials(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='2과')
        self.assertEqual([created['id']], [row['id'] for row in listing])
        self.assertNotIn('original_blob', listing[0])

        original = main.open_textbook_material_original(created['id'])
        self.assertTrue(original.body.startswith(b'%PDF-1.4'))
        self.assertEqual(len(b'%PDF-1.4 ' + b'x' * 5000), len(original.body))
        self.assertIn('추출 본문', main.open_textbook_material_content(created['id']).body.decode('utf-8'))

    def test_partial_page_extraction_is_recorded_not_hidden(self):
        created = _create(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='3과', title='부분추출',
            page_total=55, page_extracted=8, content_html='<p>8쪽만</p>', file=_pdf('big.pdf'))
        row = main.list_textbook_materials(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='3과')[0]
        self.assertEqual(55, row['page_total'])
        self.assertEqual(8, row['page_extracted'])

    def test_content_update_can_backfill_missing_pages_later(self):
        created = _create(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='4과', title='나중 보강',
            page_total=55, page_extracted=8, content_html='<p>8쪽</p>', file=_pdf('later.pdf'))
        main.update_textbook_material_content(created['id'], main.TextbookContentUpdate(
            content_html='<p>55쪽 전체</p>', page_extracted=55, page_total=55))
        row = main.list_textbook_materials(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='4과')[0]
        self.assertEqual(55, row['page_extracted'])
        self.assertIn('55쪽 전체', main.open_textbook_material_content(created['id']).body.decode('utf-8'))

    def test_upload_without_file_is_rejected(self):
        with self.assertRaises(HTTPException) as raised:
            _create(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='1과',
                    title='no file', file=UploadFile(filename='', file=io.BytesIO(b'')))
        self.assertEqual(400, raised.exception.status_code)

    def test_delete_removes_row_and_404s_afterwards(self):
        created = _create(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='5과', title='삭제대상',
            file=_pdf('drop.pdf'))
        self.assertEqual(204, main.delete_textbook_material(created['id']).status_code)
        self.assertEqual([], main.list_textbook_materials(grade='중2 (2022 개정)', publisher='동아(윤정미)', lesson='5과'))
        with self.assertRaises(HTTPException) as raised:
            main.delete_textbook_material(created['id'])
        self.assertEqual(404, raised.exception.status_code)

    def test_textbook_table_is_workspace_isolation_aware(self):
        self.assertIn('textbook_materials', workspace.OWNED_TABLES)
        with main.get_db() as conn:
            columns = {row[1] for row in conn.execute('PRAGMA table_info(textbook_materials)')}
            workspace.migrate_owned_tables(conn, workspace.LEGACY_WORKSPACE_ID)
            after = {row[1] for row in conn.execute('PRAGMA table_info(textbook_materials)')}
        self.assertNotIn('workspace_id', columns)
        self.assertIn('workspace_id', after)

    def test_library_original_round_trip_and_retry(self):
        original = b'%PDF-1.4\noriginal unit file'
        fields = dict(
            grade='고2', publisher='대수 · 천재', lesson='Ⅱ. 수열',
            title='수열 단원별 문제', tags='내신위키:수학:단원별 문제',
            content_html='<p>not part of the original</p>', page_total=1)
        created = _create(**fields, file=_pdf('수열.pdf', original))
        retry = _create(**fields, file=_pdf('수열 사본.pdf', original))
        other_unit = _create(**{**fields, 'lesson': 'Ⅲ. 지수함수'}, file=_pdf('수열.pdf', original))

        self.assertEqual(created['id'], retry['id'])
        self.assertNotEqual(created['id'], other_unit['id'])
        self.assertEqual(0, created['has_content'])
        self.assertEqual({created['id'], other_unit['id']}, {
            row['id'] for row in main.list_textbook_materials(grade='고2')})
        download = main.open_textbook_material_original(created['id'])
        self.assertEqual(original, download.body)
        self.assertIn("filename*=UTF-8''%EC%88%98%EC%97%B4.pdf", download.headers['content-disposition'])

    def test_library_rejects_an_invalid_original(self):
        with self.assertRaises(HTTPException) as raised:
            _create(grade='중1', publisher='천재', lesson='1단원', tags='내신위키:수학:교과서 원문',
                    file=_pdf('invalid.pdf', b'not a PDF'))
        self.assertEqual(400, raised.exception.status_code)
        self.assertEqual([], main.list_textbook_materials())

    def test_high_school_mock_listening_mp3_round_trip_and_retry(self):
        # A Layer III frame follows an empty ID3v2.4 header.
        audio = bytes.fromhex('49443304000000000000fffb9064') + b'\x00' * 413
        def upload():
            return UploadFile(filename='영어 듣기.mp3', file=io.BytesIO(audio),
                              headers={'content-type': 'application/octet-stream'})

        fields = dict(grade='고3', publisher='수능 모의평가', lesson='2018년 6월',
                      tags='내신위키:영어:모의고사 원본', title='듣기')
        created = _create(**fields, file=upload())
        self.assertEqual(created['id'], _create(**fields, file=upload())['id'])
        self.assertEqual('audio/mpeg', created['original_type'])
        saved = main.open_textbook_material_original(created['id'])
        self.assertEqual(audio, saved.body)
        self.assertEqual('audio/mpeg', saved.headers['content-type'])

    def test_listening_mp3_rejects_wrong_archive_location_or_invalid_bytes(self):
        fields = dict(grade='고1', publisher='전국연합학력평가', lesson='2026년 10월',
                      tags='내신위키:영어:모의고사 원본', title='듣기')
        valid_mp3 = bytes.fromhex('fffb9064') + b'\x00' * 413
        for changes, data in [
            ({'grade': '중2'}, valid_mp3),
            ({'tags': '내신위키:수학:모의고사 원본'}, valid_mp3),
            ({'lesson': '2017년 10월'}, valid_mp3),
            ({'lesson': '2026년 13월'}, valid_mp3),
            ({}, b'ID3' + b'not an MP3'),
        ]:
            with self.subTest(changes=changes, bytes=len(data)):
                file = UploadFile(filename='듣기.mp3', file=io.BytesIO(data))
                with self.assertRaises(HTTPException) as raised:
                    _create(**{**fields, **changes}, file=file)
                self.assertEqual(400, raised.exception.status_code)
        self.assertEqual([], main.list_textbook_materials())


if __name__ == '__main__':
    unittest.main()
