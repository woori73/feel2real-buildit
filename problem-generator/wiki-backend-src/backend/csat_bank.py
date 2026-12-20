"""수능영어 Wiki ⑥ 유형별 문제은행 — 원장 작업 공간(Wiki workspace DB)에만 저장되는 사설·EBS 문항 칸.

평가원 기출(csat_exams/csat_questions)과 섞지 않는다. 같은 지문을 하나로 합친 문항을 유형별로 두고,
고난도·수준(고2 수준 등) 표시·출처·Final 모의고사와 같은지·듣기 대본·듣기 mp3를 함께 보관한다.
테이블은 workspace DB마다 처음 쓸 때 만든다(이미 있는 workspace DB에도 init_db 없이 생기도록).
"""

from __future__ import annotations

import json
from datetime import datetime
from typing import Callable, Optional

from fastapi import APIRouter, File, HTTPException, Request, UploadFile
from fastapi.responses import Response
from pydantic import BaseModel, Field

router = APIRouter(prefix='/api/csat/bank', tags=['csat-bank'])
_get_db: Optional[Callable] = None
_require_admin: Optional[Callable] = None

MAX_AUDIO_BYTES = 20 * 1024 * 1024
MAX_IMPORT_ITEMS = 500

SCHEMA = '''CREATE TABLE IF NOT EXISTS csat_bank_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    bank_key TEXT NOT NULL UNIQUE,
    type_name TEXT NOT NULL,
    hard INTEGER NOT NULL DEFAULT 0,
    hard_reason TEXT NOT NULL DEFAULT '',
    level TEXT NOT NULL DEFAULT '',
    source_label TEXT NOT NULL,
    other_sources_json TEXT NOT NULL DEFAULT '[]',
    final_same TEXT NOT NULL DEFAULT '',
    prompt TEXT NOT NULL DEFAULT '',
    passage TEXT NOT NULL DEFAULT '',
    script TEXT NOT NULL DEFAULT '',
    answer TEXT NOT NULL DEFAULT '',
    variant_json TEXT NOT NULL DEFAULT '',
    sort_order INTEGER NOT NULL DEFAULT 0,
    audio_name TEXT NOT NULL DEFAULT '',
    audio_blob BLOB,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    workspace_id TEXT
)'''


def configure(get_db: Callable, require_admin: Callable) -> None:
    global _get_db, _require_admin
    _get_db, _require_admin = get_db, require_admin


def _db():
    if _get_db is None:
        raise RuntimeError('csat_bank is not configured')
    conn = _get_db()
    ensure_schema(conn)
    return conn


def ensure_schema(conn) -> None:
    conn.execute(SCHEMA)
    columns = {row[1] for row in conn.execute('PRAGMA table_info(csat_bank_items)')}
    if 'level' not in columns:
        conn.execute("ALTER TABLE csat_bank_items ADD COLUMN level TEXT NOT NULL DEFAULT ''")
    if 'variant_json' not in columns:
        conn.execute("ALTER TABLE csat_bank_items ADD COLUMN variant_json TEXT NOT NULL DEFAULT ''")
    conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_bank_type ON csat_bank_items(type_name, hard, sort_order)')


class BankItemIn(BaseModel):
    bank_key: str = Field(min_length=1, max_length=200)
    type_name: str = Field(min_length=1, max_length=40)
    hard: bool = False
    hard_reason: str = Field('', max_length=100)
    level: str = Field('', max_length=40)
    source_label: str = Field(min_length=1, max_length=200)
    other_sources: list[str] = Field(default_factory=list, max_length=50)
    final_same: str = Field('', max_length=500)
    prompt: str = Field('', max_length=2000)
    passage: str = Field('', max_length=20000)
    script: str = Field('', max_length=20000)
    answer: str = Field('', max_length=20)
    sort_order: int = 0


class BankImport(BaseModel):
    items: list[BankItemIn] = Field(min_length=1, max_length=MAX_IMPORT_ITEMS)


class BankVariantIn(BaseModel):
    """풀이전략에 맞춘 변형 문항 + 정답해설(문장별 번역·선택지별 이유). 원문 문항은 그대로 둔다."""
    bank_key: str = Field(min_length=1, max_length=200)
    variant: dict


class BankVariantImport(BaseModel):
    items: list[BankVariantIn] = Field(min_length=1, max_length=MAX_IMPORT_ITEMS)


def item_response(row) -> dict:
    item = {key: row[key] for key in row.keys() if key not in ('audio_blob', 'other_sources_json', 'workspace_id', 'variant_json')}
    item['hard'] = bool(row['hard'])
    item['variant'] = json.loads(row['variant_json']) if row['variant_json'] else None
    item['other_sources'] = json.loads(row['other_sources_json'] or '[]')
    item['has_audio'] = bool(row['audio_name'])
    return item


def upsert_items(conn, items: list[BankItemIn], now: str) -> dict:
    """bank_key가 같으면 내용을 바꾸고(듣기 mp3는 유지), 없으면 새로 넣는다."""
    created = updated = 0
    for item in items:
        values = (item.type_name, int(item.hard), item.hard_reason, item.level, item.source_label,
                  json.dumps(item.other_sources, ensure_ascii=False), item.final_same, item.prompt,
                  item.passage, item.script, item.answer, item.sort_order)
        exists = conn.execute('SELECT id FROM csat_bank_items WHERE bank_key=?', (item.bank_key,)).fetchone()
        if exists:
            conn.execute('''UPDATE csat_bank_items SET type_name=?,hard=?,hard_reason=?,level=?,source_label=?,other_sources_json=?,
                final_same=?,prompt=?,passage=?,script=?,answer=?,sort_order=?,updated_at=? WHERE id=?''',
                         (*values, now, exists['id']))
            updated += 1
        else:
            conn.execute('''INSERT INTO csat_bank_items(bank_key,type_name,hard,hard_reason,level,source_label,other_sources_json,
                final_same,prompt,passage,script,answer,sort_order,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
                         (item.bank_key, *values, now, now))
            created += 1
    return {'created': created, 'updated': updated}


def save_variants(conn, items: list[BankVariantIn], now: str) -> dict:
    """bank_key가 있는 문항에만 변형·해설을 넣는다(덮어쓰기). 없는 key는 missing으로 돌려준다."""
    saved, missing = 0, []
    for item in items:
        cur = conn.execute('UPDATE csat_bank_items SET variant_json=?,updated_at=? WHERE bank_key=?',
                           (json.dumps(item.variant, ensure_ascii=False), now, item.bank_key))
        if cur.rowcount:
            saved += 1
        else:
            missing.append(item.bank_key)
    return {'saved': saved, 'missing': missing}


def is_mp3(data: bytes) -> bool:
    return data[:3] == b'ID3' or (len(data) > 1 and data[0] == 0xFF and (data[1] & 0xE0) == 0xE0)


@router.get('/summary')
def bank_summary():
    with _db() as conn:
        rows = conn.execute('''SELECT type_name, COUNT(*) total, SUM(hard) hard, SUM(script<>'') scripts,
            SUM(audio_name<>'') audios, SUM(variant_json<>'') variants, MIN(sort_order) first_order FROM csat_bank_items GROUP BY type_name
            ORDER BY first_order''').fetchall()
        types = [{'type_name': row['type_name'], 'total': row['total'], 'hard': row['hard'] or 0,
                  'scripts': row['scripts'] or 0, 'audios': row['audios'] or 0, 'variants': row['variants'] or 0} for row in rows]
        return {'total': sum(item['total'] for item in types), 'hard': sum(item['hard'] for item in types), 'types': types}


@router.get('/items')
def list_bank_items(type_name: str = '', hard: Optional[bool] = None, level: str = '', q: str = '', limit: int = 50, offset: int = 0):
    limit, offset = max(1, min(limit, 200)), max(0, offset)
    where, params = [], []
    if type_name:
        where.append('type_name=?'); params.append(type_name)
    if hard is not None:
        where.append('hard=?'); params.append(int(hard))
    if level:
        where.append('level=?'); params.append(level)
    if q.strip():
        like = f'%{q.strip()}%'
        where.append('(source_label LIKE ? OR other_sources_json LIKE ? OR prompt LIKE ? OR passage LIKE ? OR script LIKE ?)')
        params += [like] * 5
    clause = f"WHERE {' AND '.join(where)}" if where else ''
    with _db() as conn:
        total = conn.execute(f'SELECT COUNT(*) FROM csat_bank_items {clause}', params).fetchone()[0]
        rows = conn.execute(f'SELECT * FROM csat_bank_items {clause} ORDER BY sort_order, id LIMIT ? OFFSET ?',
                            (*params, limit, offset)).fetchall()
        return {'total': total, 'items': [item_response(row) for row in rows]}


@router.post('/items', status_code=201)
def import_bank_items(payload: BankImport, request: Request):
    _require_admin(request)
    keys = [item.bank_key for item in payload.items]
    if len(set(keys)) != len(keys):
        raise HTTPException(status_code=400, detail='bank_key가 중복되었습니다.')
    with _db() as conn:
        return upsert_items(conn, payload.items, datetime.now().isoformat())


@router.post('/variants')
def import_bank_variants(payload: BankVariantImport, request: Request):
    _require_admin(request)
    with _db() as conn:
        return save_variants(conn, payload.items, datetime.now().isoformat())


@router.delete('/items/{item_id}', status_code=204)
def delete_bank_item(item_id: int, request: Request):
    _require_admin(request)
    with _db() as conn:
        if not conn.execute('SELECT 1 FROM csat_bank_items WHERE id=?', (item_id,)).fetchone():
            raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
        conn.execute('DELETE FROM csat_bank_items WHERE id=?', (item_id,))
    return Response(status_code=204)


def _read_mp3(file: UploadFile) -> bytes:
    data = file.file.read()
    if not data or not is_mp3(data):
        raise HTTPException(status_code=400, detail='mp3 파일만 올릴 수 있습니다.')
    if len(data) > MAX_AUDIO_BYTES:
        raise HTTPException(status_code=400, detail='듣기 파일은 20MB 이하여야 합니다.')
    return data


def _save_audio(conn, item_id: int, name: str, data: bytes) -> dict:
    conn.execute('UPDATE csat_bank_items SET audio_name=?,audio_blob=?,updated_at=? WHERE id=?',
                 ((name or 'audio.mp3')[:200], data, datetime.now().isoformat(), item_id))
    return {'id': item_id, 'has_audio': True, 'bytes': len(data)}


@router.put('/items/{item_id}/audio')
def put_bank_audio(item_id: int, request: Request, file: UploadFile = File(...)):
    _require_admin(request)
    data = _read_mp3(file)
    with _db() as conn:
        if not conn.execute('SELECT 1 FROM csat_bank_items WHERE id=?', (item_id,)).fetchone():
            raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
        return _save_audio(conn, item_id, file.filename, data)


@router.put('/audio')
def put_bank_audio_by_key(bank_key: str, request: Request, file: UploadFile = File(...)):
    """파일 묶음(zip)으로 넣을 때: mp3 파일 이름 = bank_key."""
    _require_admin(request)
    data = _read_mp3(file)
    with _db() as conn:
        row = conn.execute('SELECT id FROM csat_bank_items WHERE bank_key=?', (bank_key,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
        return _save_audio(conn, row['id'], file.filename, data)


@router.get('/items/{item_id}/audio')
def get_bank_audio(item_id: int):
    with _db() as conn:
        row = conn.execute('SELECT audio_blob FROM csat_bank_items WHERE id=?', (item_id,)).fetchone()
        if not row or not row['audio_blob']:
            raise HTTPException(status_code=404, detail='듣기 파일이 없습니다.')
        return Response(row['audio_blob'], media_type='audio/mpeg', headers={'Cache-Control': 'private, max-age=3600'})
