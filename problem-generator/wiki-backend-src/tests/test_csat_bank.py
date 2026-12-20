"""WIKI ⑥ 유형별 문제은행 — 저장(덮어쓰기)·조회·요약·듣기 mp3·권한·작업 공간 분리 계약."""

import hashlib
import hmac
import os
import sys
import tempfile
import time
import unittest
from pathlib import Path
from fastapi.testclient import TestClient

BACKEND = Path(__file__).resolve().parents[1] / 'backend'
sys.path.insert(0, str(BACKEND))
tmp = tempfile.NamedTemporaryFile(suffix='.db', delete=False); tmp.close()
os.environ['BUILDIT_WIKI_DB_PATH'] = tmp.name
import main
import csat_bank


def signed_headers(role, user_id, login_id):
    timestamp = str(int(time.time()))
    identity = main.wiki_workspace.WikiIdentity(user_id, login_id, role)
    payload = main.wiki_workspace.signature_payload(identity, timestamp)
    signature = hmac.new(os.environ['WIKI_IDENTITY_SECRET'].encode(), payload, hashlib.sha256).hexdigest()
    return {'x-buildit-user-id': user_id, 'x-buildit-login-id': login_id, 'x-buildit-role': role,
            'x-buildit-timestamp': timestamp, 'x-buildit-signature': signature}


ADMIN = signed_headers('ADMIN', '1', 'admin-f2r')
MP3 = b'ID3\x04\x00\x00\x00\x00\x00\x00' + b'\x00' * 64


def item(key, type_name='빈칸', **extra):
    return {'bank_key': key, 'type_name': type_name, 'source_label': f'하프 1회 {key}번', **extra}


class CsatBankTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        main.DB_PATH = Path(tmp.name)
        main.init_db()
        main.migrate_schema()
        cls.client = TestClient(main.app)

    def setUp(self):
        with main.get_db() as conn:
            csat_bank.ensure_schema(conn)
            conn.execute('DELETE FROM csat_bank_items')

    def post(self, items, headers=ADMIN):
        return self.client.post('/api/csat/bank/items', json={'items': items}, headers=headers)

    def test_import_creates_then_updates_by_key(self):
        # given: 빈 문제은행
        # when: 두 문항을 넣고, 같은 key 하나를 고쳐 다시 넣는다
        first = self.post([item('a', hard=True, hard_reason='중복', other_sources=['오답 1회 3번']), item('b', '듣기', script='W: Hi.')])
        second = self.post([item('a', prompt='고친 발문')])
        # then: 처음엔 2개 생성, 두 번째는 1개 갱신이고 목록에 바뀐 값이 보인다
        self.assertEqual({'created': 2, 'updated': 0}, first.json())
        self.assertEqual({'created': 0, 'updated': 1}, second.json())
        rows = self.client.get('/api/csat/bank/items', headers=ADMIN).json()
        self.assertEqual(2, rows['total'])
        saved = next(row for row in rows['items'] if row['bank_key'] == 'a')
        self.assertEqual('고친 발문', saved['prompt'])
        self.assertEqual([], saved['other_sources'])
        self.assertNotIn('audio_blob', saved)

    def test_list_filters_by_type_hard_and_text(self):
        # given: 유형·고난도·대본이 다른 문항들
        self.post([item('a', hard=True), item('b'), item('c', '듣기', script='M: The museum opens at nine.')])
        # when: 유형, 고난도, 검색어로 각각 거른다
        by_type = self.client.get('/api/csat/bank/items', params={'type_name': '듣기'}, headers=ADMIN).json()
        by_hard = self.client.get('/api/csat/bank/items', params={'hard': 'true'}, headers=ADMIN).json()
        by_text = self.client.get('/api/csat/bank/items', params={'q': 'museum'}, headers=ADMIN).json()
        # then: 조건에 맞는 문항만 나온다
        self.assertEqual(['c'], [row['bank_key'] for row in by_type['items']])
        self.assertEqual(['a'], [row['bank_key'] for row in by_hard['items']])
        self.assertEqual(['c'], [row['bank_key'] for row in by_text['items']])

    def test_summary_counts_per_type(self):
        # given: 빈칸 2(고난도 1), 듣기 1(대본 있음)
        self.post([item('a', hard=True, sort_order=2), item('b', sort_order=3), item('c', '듣기', script='W: Hi.', sort_order=1)])
        # when: 요약을 본다
        summary = self.client.get('/api/csat/bank/summary', headers=ADMIN).json()
        # then: 유형별 개수·고난도·대본 수가 정렬 순서대로 나온다
        self.assertEqual(3, summary['total'])
        self.assertEqual(1, summary['hard'])
        self.assertEqual(['듣기', '빈칸'], [row['type_name'] for row in summary['types']])
        self.assertEqual({'type_name': '빈칸', 'total': 2, 'hard': 1, 'scripts': 0, 'audios': 0, 'variants': 0}, summary['types'][1])

    def test_audio_upload_and_play_survives_reimport(self):
        # given: 듣기 문항 하나
        self.post([item('c', '듣기', script='W: Hi.')])
        item_id = self.client.get('/api/csat/bank/items', headers=ADMIN).json()['items'][0]['id']
        # when: mp3를 올리고, 같은 문항을 다시 넣는다
        put = self.client.put(f'/api/csat/bank/items/{item_id}/audio', files={'file': ('c.mp3', MP3, 'audio/mpeg')}, headers=ADMIN)
        self.post([item('c', '듣기', script='W: Hello.')])
        audio = self.client.get(f'/api/csat/bank/items/{item_id}/audio', headers=ADMIN)
        # then: 소리는 그대로 남고 audio/mpeg로 내려온다
        self.assertEqual(200, put.status_code)
        self.assertEqual(MP3, audio.content)
        self.assertEqual('audio/mpeg', audio.headers['content-type'])
        self.assertTrue(self.client.get('/api/csat/bank/items', headers=ADMIN).json()['items'][0]['has_audio'])

    def test_audio_rejects_non_mp3(self):
        # given: 문항 하나
        self.post([item('c', '듣기')])
        item_id = self.client.get('/api/csat/bank/items', headers=ADMIN).json()['items'][0]['id']
        # when: mp3가 아닌 파일을 올린다
        response = self.client.put(f'/api/csat/bank/items/{item_id}/audio', files={'file': ('c.mp3', b'not audio', 'audio/mpeg')}, headers=ADMIN)
        # then: 400
        self.assertEqual(400, response.status_code)

    def test_duplicate_keys_in_one_import_rejected(self):
        # given/when: 같은 key 두 개를 한 번에 넣는다
        response = self.post([item('a'), item('a')])
        # then: 400이고 아무것도 저장되지 않는다
        self.assertEqual(400, response.status_code)
        self.assertEqual(0, self.client.get('/api/csat/bank/items', headers=ADMIN).json()['total'])

    def test_delete_item(self):
        # given: 문항 하나
        self.post([item('a')])
        item_id = self.client.get('/api/csat/bank/items', headers=ADMIN).json()['items'][0]['id']
        # when: 지운다
        deleted = self.client.delete(f'/api/csat/bank/items/{item_id}', headers=ADMIN)
        # then: 204, 다시 지우면 404
        self.assertEqual(204, deleted.status_code)
        self.assertEqual(404, self.client.delete(f'/api/csat/bank/items/{item_id}', headers=ADMIN).status_code)

    def test_tutor_cannot_write_and_sees_only_own_workspace(self):
        # given: ADMIN(원장 작업 공간)이 문항을 넣었다
        self.post([item('a')])
        tutor = signed_headers('TUTOR', '902', 'tutor-bank')
        # when: 다른 선생님이 쓰기와 읽기를 한다
        blocked = self.post([item('b')], headers=tutor)
        listed = self.client.get('/api/csat/bank/items', headers=tutor)
        # then: 쓰기는 403, 읽기는 자기 작업 공간이라 원장 문항이 보이지 않는다
        self.assertEqual(403, blocked.status_code)
        self.assertEqual(200, listed.status_code)
        self.assertEqual(0, listed.json()['total'])

    def test_level_is_saved_and_filterable(self):
        # given: Light 교재 문항 하나는 「고2 수준」, 하나는 수준 없음
        self.post([item('light', level='고2 수준'), item('plain')])
        # when: 수준으로 거른다
        listed = self.client.get('/api/csat/bank/items', params={'level': '고2 수준'}, headers=ADMIN).json()
        # then: 고2 수준 문항만 보이고 응답에 수준이 담긴다
        self.assertEqual(1, listed['total'])
        self.assertEqual('고2 수준', listed['items'][0]['level'])

    def test_ensure_schema_adds_level_to_old_table(self):
        # given: 수준 칸이 없던 예전 표
        with main.get_db() as conn:
            conn.execute('DROP TABLE csat_bank_items')
            conn.execute(csat_bank.SCHEMA.replace("    level TEXT NOT NULL DEFAULT '',\n", ''))
            # when: 처음 쓸 때처럼 표를 점검한다
            csat_bank.ensure_schema(conn)
            columns = {row[1] for row in conn.execute('PRAGMA table_info(csat_bank_items)')}
        # then: 수준 칸이 생긴다
        self.assertIn('level', columns)

    def test_audio_by_bank_key(self):
        # given: 문항 하나
        self.post([item('서바이벌 12쪽 1번', '듣기')])
        # when: 파일 이름(bank_key)으로 mp3를 넣고, 없는 key로도 넣어 본다
        ok = self.client.put('/api/csat/bank/audio', params={'bank_key': '서바이벌 12쪽 1번'}, files={'file': ('a.mp3', MP3, 'audio/mpeg')}, headers=ADMIN)
        missing = self.client.put('/api/csat/bank/audio', params={'bank_key': '없는 문항'}, files={'file': ('b.mp3', MP3, 'audio/mpeg')}, headers=ADMIN)
        # then: 있는 문항에는 들어가고, 없는 문항은 404
        self.assertEqual(200, ok.status_code)
        self.assertEqual(404, missing.status_code)
        listed = self.client.get('/api/csat/bank/items', headers=ADMIN).json()
        self.assertTrue(listed['items'][0]['has_audio'])

    def test_legacy_tutor_modu_can_write(self):
        # given: 원장 작업 공간을 함께 쓰는 운영 계정(modu)
        modu = signed_headers('TUTOR', '7', 'modu')
        # when: 문항을 넣는다
        created = self.post([item('m1')], headers=modu)
        # then: 들어가고 ADMIN 화면에서도 보인다(같은 작업 공간)
        self.assertEqual(201, created.status_code)
        self.assertEqual(1, self.client.get('/api/csat/bank/items', headers=ADMIN).json()['total'])

    def test_variant_saved_listed_and_kept_on_reimport(self):
        # given: 문항 하나와 그 문항의 변형·해설
        self.post([item('a', prompt='원문 발문')])
        variant = {'type': '빈칸', 'answer': '③', 'sentences': [{'en': 'A b.', 'ko': '가 나.'}]}
        # when: 변형을 저장하고, 원문 문항을 다시 올린 뒤 목록을 본다
        saved = self.client.post('/api/csat/bank/variants', json={'items': [{'bank_key': 'a', 'variant': variant},
                                                                          {'bank_key': 'zz', 'variant': variant}]}, headers=ADMIN)
        self.post([item('a', prompt='고친 원문 발문')])
        listed = self.client.get('/api/csat/bank/items', headers=ADMIN).json()['items'][0]
        summary = self.client.get('/api/csat/bank/summary', headers=ADMIN).json()
        # then: 있는 key만 저장되고, 원문을 다시 올려도 변형은 남으며 요약에 변형 수가 보인다
        self.assertEqual({'saved': 1, 'missing': ['zz']}, saved.json())
        self.assertEqual(variant, listed['variant'])
        self.assertEqual('고친 원문 발문', listed['prompt'])
        self.assertEqual(1, summary['types'][0]['variants'])

    def test_variant_absent_is_none_and_tutor_cannot_save(self):
        # given: 변형이 없는 문항
        self.post([item('a')])
        tutor = signed_headers('TUTOR', '902', 'tutor-bank')
        # when: 목록을 보고, 다른 선생님이 변형을 저장하려 한다
        listed = self.client.get('/api/csat/bank/items', headers=ADMIN).json()['items'][0]
        blocked = self.client.post('/api/csat/bank/variants', json={'items': [{'bank_key': 'a', 'variant': {}}]}, headers=tutor)
        # then: 변형은 None이고 쓰기는 403
        self.assertIsNone(listed['variant'])
        self.assertEqual(403, blocked.status_code)

    def test_ensure_schema_adds_variant_to_old_table(self):
        # given: 변형 칸이 없던 예전 표
        with main.get_db() as conn:
            conn.execute('DROP TABLE csat_bank_items')
            conn.execute(csat_bank.SCHEMA.replace("    variant_json TEXT NOT NULL DEFAULT '',\n", ''))
            # when: 표를 점검한다
            csat_bank.ensure_schema(conn)
            columns = {row[1] for row in conn.execute('PRAGMA table_info(csat_bank_items)')}
        # then: 변형 칸이 생긴다
        self.assertIn('variant_json', columns)

    def test_is_mp3(self):
        # given/when/then: ID3 머리말과 MPEG 프레임 동기 비트는 mp3, 그 밖은 아님
        self.assertTrue(csat_bank.is_mp3(b'ID3\x04'))
        self.assertTrue(csat_bank.is_mp3(b'\xff\xfb\x90'))
        self.assertFalse(csat_bank.is_mp3(b'RIFF'))


if __name__ == '__main__':
    unittest.main()
