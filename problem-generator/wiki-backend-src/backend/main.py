import io
import base64
import json
import contextlib
import hashlib
import html
import html.parser
import os
import re
import sqlite3
import struct
import zipfile
import zlib
import uuid
from datetime import datetime
from pathlib import Path
from typing import Annotated, Literal, Optional
from urllib.parse import quote

from fastapi import FastAPI, File, Form, HTTPException, Request, UploadFile
from fastapi.responses import FileResponse, HTMLResponse, Response
from pydantic import BaseModel, Field
from pydantic import ValidationError
from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Mm, Pt

import prompt_logic as pl
import ai_router
import private_reference_bank
import question_contract as qc
import workspace as wiki_workspace
import weekly_exam
import csat_weakness

DB_PATH = os.getenv('BUILDIT_WIKI_DB_PATH', '/workspace/data/app.db')
WORKSPACE = Path(os.getenv('BUILDIT_WIKI_WORKSPACE', '/workspace'))
EXPORT_PATH = WORKSPACE / 'feel-to-real-project-export.zip'


def get_db():
    active = wiki_workspace.current_workspace()
    database_path = active.database_path if active else DB_PATH
    if not wiki_workspace.is_read_only():
        os.makedirs(os.path.dirname(database_path), exist_ok=True)
    conn = sqlite3.connect(Path(database_path).resolve().as_uri() + "?mode=ro", uri=True) if wiki_workspace.is_read_only() else sqlite3.connect(database_path)
    if wiki_workspace.is_read_only():
        conn.execute("PRAGMA query_only=ON")
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    with get_db() as conn:
        conn.execute('''CREATE TABLE IF NOT EXISTS studio_runs (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            role TEXT NOT NULL,
            material_type TEXT NOT NULL,
            title TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT '완료',
            created_at TEXT NOT NULL
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS digital_twin_profiles (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            school TEXT NOT NULL,
            grade TEXT NOT NULL DEFAULT '',
            exam TEXT NOT NULL DEFAULT '',
            profile_json TEXT NOT NULL,
            version INTEGER NOT NULL DEFAULT 1,
            is_active INTEGER NOT NULL DEFAULT 1,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS generated_questions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            twin_id INTEGER,
            school TEXT NOT NULL DEFAULT '',
            grade TEXT NOT NULL DEFAULT '',
            exam TEXT NOT NULL DEFAULT '',
            mode TEXT NOT NULL DEFAULT 'new',
            q_kind TEXT NOT NULL DEFAULT 'mc',
            question_type TEXT NOT NULL DEFAULT '',
            stem TEXT NOT NULL DEFAULT '',
            source_text TEXT NOT NULL DEFAULT '',
            options_json TEXT NOT NULL DEFAULT '[]',
            answer_json TEXT NOT NULL DEFAULT '[]',
            multi INTEGER NOT NULL DEFAULT 0,
            score INTEGER NOT NULL DEFAULT 0,
            conditions_json TEXT NOT NULL DEFAULT '[]',
            answer_format TEXT NOT NULL DEFAULT '',
            accepted_answers_json TEXT NOT NULL DEFAULT '[]',
            sample_answer TEXT NOT NULL DEFAULT '',
            grading_rule TEXT NOT NULL DEFAULT '',
            exam_title TEXT NOT NULL DEFAULT '',
            exam_group_id TEXT NOT NULL DEFAULT '',
            favorite INTEGER NOT NULL DEFAULT 0,
            raw_json TEXT NOT NULL DEFAULT '{}',
            schema_version TEXT NOT NULL DEFAULT 'legacy',
            canonical_json TEXT NOT NULL DEFAULT '{}',
            passage_status TEXT NOT NULL DEFAULT 'unknown',
            source_question_number TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            test_id INTEGER
        )''')
        # 내신 실전 제작: 강사 문제 DB에서 선택한 문항으로 구성한 시험지를 실제로 저장한다.
        conn.execute('''CREATE TABLE IF NOT EXISTS exam_papers (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            title TEXT NOT NULL DEFAULT '',
            academy_name TEXT NOT NULL DEFAULT '',
            teacher_name TEXT NOT NULL DEFAULT '',
            question_ids_json TEXT NOT NULL DEFAULT '[]',
            created_at TEXT NOT NULL
        )''')
        # 내신 실전 제작 작업 중인 시험지의 "현재 선택 상태"를 지속시키는 단일 draft 레코드.
        # React state에만 의존하지 않고, 새로고침/페이지 이동 후에도 선택 문항과 순서를 복원하기 위해 사용한다.
        conn.execute('''CREATE TABLE IF NOT EXISTS exam_draft (
            id INTEGER PRIMARY KEY CHECK (id = 1),
            title TEXT NOT NULL DEFAULT '',
            academy_name TEXT NOT NULL DEFAULT '',
            teacher_name TEXT NOT NULL DEFAULT '',
            question_ids_json TEXT NOT NULL DEFAULT '[]',
            updated_at TEXT NOT NULL
        )''')
        # 학생 프로필: 이름/학교/학년/학기/시험(중간·기말)만 저장한다 (단순 유지 요구사항).
        conn.execute('''CREATE TABLE IF NOT EXISTS students (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            school TEXT NOT NULL DEFAULT '',
            grade TEXT NOT NULL DEFAULT '',
            semester TEXT NOT NULL DEFAULT '',
            exam_type TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL
        )''')
        # 학생 오답 관리: 학생별·시험별로 오답 문제 원문(=사용자가 최종 확인/수정한 추출 텍스트)과
        # 정답을 저장한다. 각 저장은 독립된 record이며(덮어쓰지 않고 계속 누적), student_id로
        # 학생과 연결한다.
        # source_text: 오답 사진/PDF에서 추출·정리된 원본 텍스트를 함께 보관한다 (마이그레이션으로 추가).
        # title/question_type: 강사 문제 DB와 유사한 목록/간략보기를 위한 표시용 라벨 (마이그레이션으로 추가).
        conn.execute('''CREATE TABLE IF NOT EXISTS student_wrong_notes (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            student_id INTEGER NOT NULL,
            exam_label TEXT NOT NULL DEFAULT '',
            title TEXT NOT NULL DEFAULT '',
            question_type TEXT NOT NULL DEFAULT '',
            wrong_text TEXT NOT NULL DEFAULT '',
            answer_text TEXT NOT NULL DEFAULT '',
            source_text TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            FOREIGN KEY (student_id) REFERENCES students(id)
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS educator_insights (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            content TEXT NOT NULL,
            school TEXT NOT NULL DEFAULT '',
            grade TEXT NOT NULL DEFAULT '',
            student_context TEXT NOT NULL DEFAULT '',
            lesson_context TEXT NOT NULL DEFAULT '',
            year INTEGER,
            semester TEXT NOT NULL DEFAULT '',
            exam TEXT NOT NULL DEFAULT '',
            source TEXT NOT NULL DEFAULT 'director',
            created_at TEXT NOT NULL
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS exam_material_sets (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            core_type TEXT NOT NULL CHECK (core_type IN ('school_print','student_wrong_note')),
            material_type TEXT NOT NULL DEFAULT '',
            school TEXT NOT NULL DEFAULT '', grade TEXT NOT NULL DEFAULT '',
            year INTEGER NOT NULL, semester TEXT NOT NULL DEFAULT '', exam TEXT NOT NULL DEFAULT '',
            student_id INTEGER, title TEXT NOT NULL DEFAULT '',
            original_name TEXT NOT NULL, original_type TEXT NOT NULL DEFAULT 'application/octet-stream',
            original_blob BLOB NOT NULL, json_text TEXT NOT NULL DEFAULT '{}',
            html_text TEXT NOT NULL DEFAULT '', uploaded_by TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL,
            body_text TEXT NOT NULL DEFAULT '', body_format TEXT NOT NULL DEFAULT '',
            FOREIGN KEY (student_id) REFERENCES students(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_exam_material_context ON exam_material_sets(school, grade, year, semester, exam, core_type)')
        # FINAL/직보 결과물: 시험 Context(학교/학년/연도/학기/시험)별로 외부 LLM(Work/Claude/ChatGPT 등)이나
        # 강사가 완성해 저장하는 최종 산출물이다. exam_material_sets(자료)와 개념이 달라 별도 테이블로 둔다.
        # kind로 FINAL 완성본과 직보 완성본을 구분한다 — 이번 작업은 kind='final' 저장 UI만 연결하고
        # 'jikbo'는 향후 MCP save_jikbo 도구가 같은 API를 그대로 쓸 수 있도록 스키마만 열어 둔다.
        conn.execute('''CREATE TABLE IF NOT EXISTS final_deliverables (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            kind TEXT NOT NULL DEFAULT 'final' CHECK (kind IN ('final','jikbo')),
            school TEXT NOT NULL DEFAULT '', grade TEXT NOT NULL DEFAULT '',
            year INTEGER NOT NULL, semester TEXT NOT NULL DEFAULT '', exam TEXT NOT NULL DEFAULT '',
            title TEXT NOT NULL DEFAULT '',
            original_name TEXT NOT NULL DEFAULT '', original_type TEXT NOT NULL DEFAULT 'application/octet-stream',
            original_blob BLOB NOT NULL, html_text TEXT NOT NULL DEFAULT '', json_text TEXT NOT NULL DEFAULT '{}',
            created_at TEXT NOT NULL
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_final_deliverable_context ON final_deliverables(school, grade, year, semester, exam, kind)')
        # 적중률 리포트(원장 지시 2026-12-15): 실제 시험지와 우리 예상문제·직보를 대조한 결과물을 시험 Context별로 보관한다.
        # final_deliverables의 kind CHECK를 다시 만들지 않으려고 같은 모양의 별도 테이블로 둔다.
        conn.execute('''CREATE TABLE IF NOT EXISTS hit_report_deliverables (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            subject TEXT NOT NULL DEFAULT '영어',
            school TEXT NOT NULL DEFAULT '', grade TEXT NOT NULL DEFAULT '',
            year INTEGER NOT NULL, semester TEXT NOT NULL DEFAULT '', exam TEXT NOT NULL DEFAULT '',
            title TEXT NOT NULL DEFAULT '',
            original_name TEXT NOT NULL DEFAULT '', original_type TEXT NOT NULL DEFAULT 'application/octet-stream',
            original_blob BLOB NOT NULL, html_text TEXT NOT NULL DEFAULT '', json_text TEXT NOT NULL DEFAULT '{}',
            created_at TEXT NOT NULL
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_hit_report_context ON hit_report_deliverables(school, grade, year, semester, exam)')
        # 교과서 DB(TextbookDatabase). 예전에는 원본 파일이 브라우저 IndexedDB, 목록이 localStorage에만
        # 있어서 브라우저 정리·기기 변경·workspace namespace 변경으로 통째로 사라졌다. 이제 학교 프린트와
        # 같은 방식으로 원본 blob + 추출 HTML을 서버 SQLite(/opt/buildit-wiki/data/app.db, 배포 시 보존)에
        # 저장한다. page_total/page_extracted 로 부분 추출을 그대로 노출한다.
        conn.execute('''CREATE TABLE IF NOT EXISTS textbook_materials (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            grade TEXT NOT NULL DEFAULT '', publisher TEXT NOT NULL DEFAULT '', lesson TEXT NOT NULL DEFAULT '',
            title TEXT NOT NULL DEFAULT '', tags TEXT NOT NULL DEFAULT '', author TEXT NOT NULL DEFAULT '',
            original_name TEXT NOT NULL DEFAULT '', original_type TEXT NOT NULL DEFAULT 'application/octet-stream',
            original_blob BLOB NOT NULL, content_html TEXT NOT NULL DEFAULT '',
            page_total INTEGER NOT NULL DEFAULT 0, page_extracted INTEGER NOT NULL DEFAULT 0,
            created_at TEXT NOT NULL, updated_at TEXT NOT NULL DEFAULT ''
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_textbook_material_path ON textbook_materials(grade, publisher, lesson)')
        # 교과서 PDF에서 문항 단위로 분리한 원천 Question DB. canonical_json 은 generated_questions 와
        # 동일한 wiki-question-v1 스키마다(같은 renderer / Chrome Workbench pipeline 재사용). 강사가
        # 만든 문항(generated_questions)과 개념이 달라(원본 vs 생성/변형) 테이블만 분리한다.
        # extraction_status: ok(자동 분리 신뢰) / review(사람 검수 필요) / failed(분리 실패 표시).
        conn.execute('''CREATE TABLE IF NOT EXISTS textbook_questions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            textbook_material_id INTEGER NOT NULL,
            grade TEXT NOT NULL DEFAULT '', publisher TEXT NOT NULL DEFAULT '', lesson TEXT NOT NULL DEFAULT '',
            page INTEGER NOT NULL DEFAULT 0, question_number TEXT NOT NULL DEFAULT '',
            q_kind TEXT NOT NULL DEFAULT 'mc', question_type TEXT NOT NULL DEFAULT '',
            stem TEXT NOT NULL DEFAULT '', source_text TEXT NOT NULL DEFAULT '',
            options_json TEXT NOT NULL DEFAULT '[]', answer_json TEXT NOT NULL DEFAULT '[]',
            sample_answer TEXT NOT NULL DEFAULT '', explanation TEXT NOT NULL DEFAULT '',
            schema_version TEXT NOT NULL DEFAULT 'legacy', canonical_json TEXT NOT NULL DEFAULT '{}',
            extraction_status TEXT NOT NULL DEFAULT 'review'
                CHECK (extraction_status IN ('ok', 'review', 'failed')),
            created_at TEXT NOT NULL, updated_at TEXT NOT NULL DEFAULT '',
            FOREIGN KEY (textbook_material_id) REFERENCES textbook_materials(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_textbook_question_material ON textbook_questions(textbook_material_id, page)')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_textbook_question_path ON textbook_questions(grade, publisher, lesson, question_type)')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_question_sources (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            exam_kind TEXT NOT NULL CHECK (exam_kind IN ('half','full')),
            source_filename TEXT NOT NULL,
            exam_metadata_json TEXT NOT NULL DEFAULT '{}',
            parser TEXT NOT NULL,
            raw_text TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_questions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            source_id INTEGER NOT NULL,
            exam_kind TEXT NOT NULL,
            question_no INTEGER NOT NULL,
            csat_type_id TEXT NOT NULL,
            csat_type_name TEXT NOT NULL,
            passage TEXT NOT NULL DEFAULT '',
            prompt TEXT NOT NULL DEFAULT '',
            choices_json TEXT NOT NULL DEFAULT '[]',
            answer TEXT NOT NULL DEFAULT '',
            solution TEXT NOT NULL DEFAULT '',
            footnote TEXT NOT NULL DEFAULT '',
            group_label TEXT NOT NULL DEFAULT '',
            source_reference TEXT NOT NULL DEFAULT '',
            type_mismatch INTEGER NOT NULL DEFAULT 0,
            mismatch_reason TEXT NOT NULL DEFAULT '',
            raw_json TEXT NOT NULL DEFAULT '{}',
            created_at TEXT NOT NULL,
            FOREIGN KEY (source_id) REFERENCES csat_question_sources(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_questions_kind_no ON csat_questions(exam_kind, question_no)')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_questions_type ON csat_questions(csat_type_id)')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_wrong_answers (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            question_id INTEGER,
            student_name TEXT NOT NULL,
            exam_name TEXT NOT NULL DEFAULT '',
            question_no INTEGER NOT NULL,
            csat_type_id TEXT NOT NULL,
            csat_type_name TEXT NOT NULL,
            wrong_answer TEXT NOT NULL DEFAULT '',
            correct_answer TEXT NOT NULL DEFAULT '',
            memo TEXT NOT NULL DEFAULT '',
            source_filename TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            FOREIGN KEY (question_id) REFERENCES csat_questions(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_wrong_lookup ON csat_wrong_answers(student_name, exam_name, question_no, csat_type_id)')
        # 수능 제작물의 공통 저장 기반. Question 원본/Assessment 구성/Template 표현을 분리한다.
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_assessments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            assessment_type TEXT NOT NULL CHECK (assessment_type IN ('half','full','wrong','daily')),
            title TEXT NOT NULL DEFAULT '',
            template_id TEXT NOT NULL DEFAULT '',
            request_json TEXT NOT NULL DEFAULT '{}',
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_assessment_items (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            assessment_id INTEGER NOT NULL,
            question_id INTEGER NOT NULL,
            position INTEGER NOT NULL,
            day_no INTEGER,
            created_at TEXT NOT NULL,
            FOREIGN KEY (assessment_id) REFERENCES csat_assessments(id),
            FOREIGN KEY (question_id) REFERENCES csat_questions(id),
            UNIQUE (assessment_id, position),
            UNIQUE (assessment_id, question_id)
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_question_usage (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            question_id INTEGER NOT NULL,
            assessment_id INTEGER NOT NULL,
            assessment_type TEXT NOT NULL,
            used_at TEXT NOT NULL,
            FOREIGN KEY (question_id) REFERENCES csat_questions(id),
            FOREIGN KEY (assessment_id) REFERENCES csat_assessments(id),
            UNIQUE (assessment_id, question_id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_assessment_items_order ON csat_assessment_items(assessment_id, day_no, position)')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_usage_lookup ON csat_question_usage(question_id, assessment_type, used_at)')
        # ── 수능영어 Wiki (CSAT English DNA) ──────────────────────────────────────────
        # 내신Wiki의 학교별 digital_twin DNA와 완전히 별도 저장소다. 평가원 시험은
        # csat_exams(1차 식별값)로 관리하고, 원본 파일은 csat_exam_resources에 BLOB로 보존한다.
        # DNA는 CLAIM + EVIDENCE 구조이며 provenance로 실제 문항/공식 해설/강사 분석/위키 종합을 구분한다.
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_exams (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            exam_year INTEGER NOT NULL,
            exam_type TEXT NOT NULL CHECK (exam_type IN ('CSAT','JUNE_MOCK','SEPTEMBER_MOCK')),
            subject TEXT NOT NULL DEFAULT 'ENGLISH',
            exam_date TEXT NOT NULL DEFAULT '',
            label TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            UNIQUE (exam_year, exam_type, subject)
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_exam_resources (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            exam_id INTEGER NOT NULL,
            resource_type TEXT NOT NULL CHECK (resource_type IN ('QUESTION_PAPER','ANSWER','ANALYSIS','TEACHER_NOTE')),
            original_name TEXT NOT NULL,
            original_type TEXT NOT NULL DEFAULT 'application/octet-stream',
            original_blob BLOB NOT NULL,
            created_at TEXT NOT NULL,
            FOREIGN KEY (exam_id) REFERENCES csat_exams(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_exam_resources ON csat_exam_resources(exam_id, resource_type)')
        # LEVEL-2 강사 분석 출처. 영상·자막 전문은 저장하지 않고 URL/메타데이터/구간(초)만 보존한다.
        # target_exam_id는 그 영상이 "어떤 시험을 대상으로 한 분석인지"를 기록한다 (6월/9월/수능).
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_expert_sources (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            expert TEXT NOT NULL,
            target_exam_id INTEGER NOT NULL,
            source_type TEXT NOT NULL DEFAULT 'EXPERT_ANALYSIS' CHECK (source_type IN ('EXPERT_ANALYSIS')),
            video_url TEXT NOT NULL,
            video_title TEXT NOT NULL DEFAULT '',
            published_at TEXT NOT NULL DEFAULT '',
            verified_note TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            UNIQUE (expert, video_url),
            FOREIGN KEY (target_exam_id) REFERENCES csat_exams(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_expert_sources_exam ON csat_expert_sources(target_exam_id, expert)')
        # Wiki ③ 학생 오답: ADMIN이 올린 오답 HTML 원문을 그대로 보관하는 최소 테이블.
        # 업로드 시 파싱·분류·문항 연결을 하지 않으며 분석은 향후 단계의 몫이다.
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_wrong_html (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            student_id INTEGER NOT NULL,
            title TEXT NOT NULL DEFAULT '',
            original_name TEXT NOT NULL,
            original_type TEXT NOT NULL DEFAULT 'text/html',
            original_blob BLOB NOT NULL,
            created_at TEXT NOT NULL,
            FOREIGN KEY (student_id) REFERENCES students(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_wrong_html_student ON csat_wrong_html(student_id, id)')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_question_dna (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            question_id INTEGER NOT NULL,
            exam_id INTEGER,
            entry_type TEXT NOT NULL CHECK (entry_type IN ('DNA','TRAP')),
            tag TEXT NOT NULL,
            choice_no INTEGER,
            note TEXT NOT NULL DEFAULT '',
            evidence_json TEXT NOT NULL DEFAULT '[]',
            importance INTEGER NOT NULL DEFAULT 2 CHECK (importance BETWEEN 1 AND 3),
            provenance TEXT NOT NULL CHECK (provenance IN ('ACTUAL_EXAM','OFFICIAL_SOURCE','EXPERT_ANALYSIS','WIKI_SYNTHESIS')),
            expert TEXT NOT NULL DEFAULT '',
            agreement INTEGER NOT NULL DEFAULT 0,
            expert_source_id INTEGER,
            timestamp_start INTEGER,
            timestamp_end INTEGER,
            agreement_kind TEXT NOT NULL DEFAULT '',
            status TEXT NOT NULL DEFAULT 'AI_PROPOSED' CHECK (status IN ('AI_PROPOSED','TEACHER_CONFIRMED','TEACHER_EDITED','REJECTED')),
            updated_by TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL DEFAULT '',
            FOREIGN KEY (question_id) REFERENCES csat_questions(id),
            FOREIGN KEY (exam_id) REFERENCES csat_exams(id),
            FOREIGN KEY (expert_source_id) REFERENCES csat_expert_sources(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_question_dna_lookup ON csat_question_dna(question_id, entry_type, provenance)')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_question_dna_exam ON csat_question_dna(exam_id, tag)')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_dna_claims (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            exam_id INTEGER NOT NULL,
            claim_type TEXT NOT NULL CHECK (claim_type IN ('CORE_TRAIT','REPEATED_SKILL','MAJOR_TRAP','HIGH_DIFFICULTY','SKILL_DEMAND')),
            tag TEXT NOT NULL DEFAULT '',
            claim_text TEXT NOT NULL,
            evidence_json TEXT NOT NULL DEFAULT '[]',
            importance INTEGER NOT NULL DEFAULT 2 CHECK (importance BETWEEN 1 AND 3),
            provenance TEXT NOT NULL CHECK (provenance IN ('ACTUAL_EXAM','OFFICIAL_SOURCE','EXPERT_ANALYSIS','WIKI_SYNTHESIS')),
            expert TEXT NOT NULL DEFAULT '',
            agreement INTEGER NOT NULL DEFAULT 0,
            expert_source_id INTEGER,
            timestamp_start INTEGER,
            timestamp_end INTEGER,
            agreement_kind TEXT NOT NULL DEFAULT '',
            status TEXT NOT NULL DEFAULT 'AI_PROPOSED' CHECK (status IN ('AI_PROPOSED','TEACHER_CONFIRMED','TEACHER_EDITED','REJECTED')),
            updated_by TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL DEFAULT '',
            FOREIGN KEY (exam_id) REFERENCES csat_exams(id),
            FOREIGN KEY (expert_source_id) REFERENCES csat_expert_sources(id)
        )''')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_dna_claims_exam ON csat_dna_claims(exam_id, claim_type)')
        conn.execute('''CREATE TABLE IF NOT EXISTS csat_dna_comparisons (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            exam_a_id INTEGER NOT NULL,
            exam_b_id INTEGER NOT NULL,
            tag TEXT NOT NULL,
            verdict TEXT NOT NULL CHECK (verdict IN ('REPEATED','STRENGTHENED','REDUCED','NEW','CHANGED')),
            claim_text TEXT NOT NULL,
            evidence_json TEXT NOT NULL DEFAULT '[]',
            provenance TEXT NOT NULL CHECK (provenance IN ('ACTUAL_EXAM','OFFICIAL_SOURCE','EXPERT_ANALYSIS','WIKI_SYNTHESIS')),
            expert TEXT NOT NULL DEFAULT '',
            agreement INTEGER NOT NULL DEFAULT 0,
            expert_source_id INTEGER,
            timestamp_start INTEGER,
            timestamp_end INTEGER,
            agreement_kind TEXT NOT NULL DEFAULT '',
            status TEXT NOT NULL DEFAULT 'AI_PROPOSED' CHECK (status IN ('AI_PROPOSED','TEACHER_CONFIRMED','TEACHER_EDITED','REJECTED')),
            updated_by TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL DEFAULT '',
            FOREIGN KEY (exam_a_id) REFERENCES csat_exams(id),
            FOREIGN KEY (exam_b_id) REFERENCES csat_exams(id),
            FOREIGN KEY (expert_source_id) REFERENCES csat_expert_sources(id),
            UNIQUE (exam_a_id, exam_b_id, tag, verdict)
        )''')
        conn.execute('''CREATE TABLE IF NOT EXISTS ai_ab_evaluations (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            school TEXT NOT NULL DEFAULT '', grade TEXT NOT NULL DEFAULT '', exam TEXT NOT NULL DEFAULT '',
            twin_id INTEGER, question_type TEXT NOT NULL DEFAULT '',
            gemini_provider TEXT NOT NULL, gemini_model TEXT NOT NULL, gemini_result_id TEXT NOT NULL,
            ox_provider TEXT NOT NULL, ox_model TEXT NOT NULL, ox_result_id TEXT NOT NULL,
            choice TEXT NOT NULL CHECK (choice IN ('gemini','ox-alpha','both-revise')),
            created_at TEXT NOT NULL
        )''')
        # Generated Question Store — MCP가 생성한 시험문항을 시험(Test) 단위로 영구 저장한다.
        # source_materials(학습자료) → generated_tests(생성 시험) → generated_questions(문항, test_id로 연결).
        # 기존 generated_questions/exam_material_sets/digital_twin_profiles는 건드리지 않고 위에 얹는다.
        conn.execute('''CREATE TABLE IF NOT EXISTS source_materials (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            school TEXT NOT NULL DEFAULT '',
            grade TEXT NOT NULL DEFAULT '',
            title TEXT NOT NULL DEFAULT '',
            publisher TEXT NOT NULL DEFAULT '',
            lesson TEXT NOT NULL DEFAULT '',
            material_type TEXT NOT NULL DEFAULT '',
            school_print_material_id INTEGER,
            created_at TEXT NOT NULL
        )''')
        if 'subject' not in {row[1] for row in conn.execute('PRAGMA table_info(source_materials)')}:
            conn.execute("ALTER TABLE source_materials ADD COLUMN subject TEXT NOT NULL DEFAULT '영어'")
            conn.execute('DROP INDEX IF EXISTS uk_source_material_ident')
        conn.execute('CREATE UNIQUE INDEX IF NOT EXISTS uk_source_material_ident ON source_materials(school, grade, title, subject)')
        conn.execute('''CREATE TABLE IF NOT EXISTS generated_tests (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            external_id TEXT NOT NULL DEFAULT '',
            source_material_id INTEGER NOT NULL,
            source_page TEXT NOT NULL DEFAULT '',
            school TEXT NOT NULL DEFAULT '',
            grade TEXT NOT NULL DEFAULT '',
            year INTEGER,
            semester TEXT NOT NULL DEFAULT '',
            exam TEXT NOT NULL DEFAULT '',
            test_type TEXT NOT NULL DEFAULT '',
            title TEXT NOT NULL DEFAULT '',
            twin_id INTEGER,
            twin_label TEXT NOT NULL DEFAULT '',
            twin_pattern TEXT NOT NULL DEFAULT '',
            difficulty TEXT NOT NULL DEFAULT '',
            target_vocabulary TEXT NOT NULL DEFAULT '[]',
            target_grammar TEXT NOT NULL DEFAULT '[]',
            target_passage TEXT NOT NULL DEFAULT '',
            generation_source TEXT NOT NULL DEFAULT 'mcp',
            question_count INTEGER NOT NULL DEFAULT 0,
            raw_request_json TEXT NOT NULL DEFAULT '{}',
            created_at TEXT NOT NULL,
            FOREIGN KEY (source_material_id) REFERENCES source_materials(id)
        )''')
        if 'subject' not in {row[1] for row in conn.execute('PRAGMA table_info(generated_tests)')}:
            conn.execute("ALTER TABLE generated_tests ADD COLUMN subject TEXT NOT NULL DEFAULT '영어'")
            conn.execute('DROP INDEX IF EXISTS uk_generated_test_external')
        conn.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_generated_test_external ON generated_tests(subject,external_id) WHERE external_id <> ''")
        conn.execute('CREATE INDEX IF NOT EXISTS idx_generated_test_material ON generated_tests(source_material_id)')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_generated_test_context ON generated_tests(school, grade, exam)')

        for table in ('exam_material_sets', 'final_deliverables', 'digital_twin_profiles', 'generated_questions', 'educator_insights'):
            if 'subject' not in {row[1] for row in conn.execute(f'PRAGMA table_info({table})')}:
                conn.execute(f"ALTER TABLE {table} ADD COLUMN subject TEXT NOT NULL DEFAULT '영어'")
        weekly_exam.init_schema(conn)
        csat_weakness.init_schema(conn)


def _legacy_markup_html(text: str) -> str:
    escaped = html.escape(text or '').replace('\n', '<br>')
    escaped = re.sub(r'\[\[u\]\](.*?)\[\[/u\]\]', r'<u>\1</u>', escaped, flags=re.S)
    return escaped


def _exact_material_passage(conn, row, label: str):
    """같은 학교/학년/시험 자료에서 제목이 정확히 일치하는 단 하나의 section만 복구한다."""
    if not label: return None
    materials=conn.execute('''SELECT id,html_text FROM exam_material_sets
        WHERE school=? AND grade=? AND (exam=? OR exam='') AND html_text<>?''',(row['school'],row['grade'],row['exam'],'')).fetchall()
    found=[]
    heading=re.compile(r'<(h[1-4]|[^>]+(?:data-reading|data-section-title|class=["\'][^"\']*(?:reading-title|lesson-title))[^>]*)>(.*?)</(?:h[1-4]|[^>]+)>',re.I|re.S)
    plain_text=lambda value:re.sub(r'\s+',' ',html.unescape(re.sub(r'<[^>]+>','',value))).strip()
    normalized=lambda value:plain_text(value).lower()
    for material in materials:
        source=material['html_text'] or '';matches=list(heading.finditer(source))
        for index,match in enumerate(matches):
            if normalized(match.group(2))!=normalized(label): continue
            end=matches[index+1].start() if index+1<len(matches) else len(source)
            section=source[match.end():end].strip();plain=plain_text(section)
            if len(plain)>=40: found.append((material['id'],plain,section))
    return found[0] if len(found)==1 else None


def _legacy_canonical(row: sqlite3.Row, recovered=None) -> tuple[dict, str]:
    def loads(name):
        try: return json.loads(row[name] or '[]')
        except (TypeError, json.JSONDecodeError): return []
    stem,source=row['stem'] or '',row['source_text'] or ''
    required=bool(re.search(r'읽고|글의|지문|Reading\s*\d+|본문|밑줄|순서|삽입|내용|주제|제목|요지',f"{stem} {row['question_type']}",re.I))
    if recovered: source=recovered[1];passage_html=recovered[2];status='recovered'
    else: passage_html=_legacy_markup_html(source);status='needs_review' if source else 'missing' if required else 'not_applicable'
    options=loads('options_json');conditions=loads('conditions_json');answers=loads('answer_json');accepted=loads('accepted_answers_json')
    canonical={'schema_version':'wiki-question-v1','kind':row['q_kind'],'question_type':row['question_type'],
      'instruction':{'text':stem,'html':_legacy_markup_html(stem)},
      'passage':{'text':source,'html':passage_html,'status':status},
      'choices':[{'number':i+1,'text':str(v),'html':_legacy_markup_html(str(v))} for i,v in enumerate(options)],
      'conditions':[{'text':str(v),'html':_legacy_markup_html(str(v))} for v in conditions],
      'answer':{'choice_numbers':answers,'accepted_answers':accepted,'sample_answer':row['sample_answer'] or ''},
      'explanation':{'text':row['grading_rule'] or '','html':_legacy_markup_html(row['grading_rule'] or '')},
      'scoring':{'score':row['score'],'multi':bool(row['multi']),'answer_format':row['answer_format'] or '','grading_rule':row['grading_rule'] or ''},
      'source':{'school':row['school'],'grade':row['grade'],'exam':row['exam'],'source_material_id':recovered[0] if recovered else None,'source_question_number':row['source_question_number'] if 'source_question_number' in row.keys() else ''}}
    return canonical,status


def _legacy_canonical_rows(conn):
    return conn.execute("""SELECT * FROM generated_questions
        WHERE schema_version='legacy' AND (canonical_json='{}' OR canonical_json='' OR canonical_json IS NULL)""").fetchall()


def legacy_canonical_backfill(dry_run: bool = True):
    """명시적 legacy 분석/적용 함수. dry-run은 DB를 수정하지 않는다."""
    counts={'total_legacy':0,'complete':0,'recovered':0,'complete_or_recovered':0,
            'needs_review':0,'missing':0,'not_applicable':0,'reading_candidates':0,'updated':0}
    with get_db() as conn:
        rows=_legacy_canonical_rows(conn);counts['total_legacy']=len(rows)
        prepared=[]
        for row in rows:
            label_match=re.search(r'(Reading\s*\d+|\d+과\s*본문|학습지\s*[A-Z가-힣0-9]+)',row['stem'] or '',re.I)
            recovered=_exact_material_passage(conn,row,label_match.group(1)) if label_match else None
            if recovered: counts['reading_candidates']+=1
            canonical,status=_legacy_canonical(row,recovered);counts[status]+=1
            if status in ('complete','recovered'): counts['complete_or_recovered']+=1
            prepared.append((row['id'],canonical,status))
        if not dry_run:
            for question_id,canonical,status in prepared:
                conn.execute("UPDATE generated_questions SET canonical_json=?,schema_version='wiki-question-v1',passage_status=? WHERE id=?",
                    (json.dumps(canonical,ensure_ascii=False),status,question_id))
            counts['updated']=len(prepared)
    return counts


def _canonical_self_contained_issues(canonical: dict) -> list[str]:
    if canonical.get('schema_version')!='wiki-question-v1': return ['schema_version']
    instruction=canonical.get('instruction') or {};passage=canonical.get('passage') or {}
    text=str(instruction.get('text') or '').strip();question_type=str(canonical.get('question_type') or '')
    issues=[]
    if not text: issues.append('instruction')
    if canonical.get('kind')=='mc' and len(canonical.get('choices') or [])<2: issues.append('choices')
    required=bool(re.search(r'읽고|글의|지문|Reading\s*\d+|본문|밑줄|순서|삽입|내용|주제|제목|요지',f'{text} {question_type}',re.I))
    if required and (passage.get('status') not in ('complete','recovered') or not str(passage.get('text') or '').strip()): issues.append('passage_missing')
    markup=f"{instruction.get('html') or ''} {passage.get('html') or ''}"
    if '밑줄' in text and not re.search(r'<u(?:\s|>)|class=["\'][^"\']*\bunderline\b',markup,re.I): issues.append('underline_markup_missing')
    return issues


def migrate_schema():
    """기존에 만들어져 있던 DB에는 없는 컬럼을 안전하게 추가한다.
    기존 데이터/테이블은 그대로 두고 누락된 컬럼만 ALTER TABLE로 보강한다 (데이터 삭제·재생성 없음)."""
    with get_db() as conn:
        weekly_exam.init_schema(conn)
        csat_weakness.init_schema(conn)
        cols = {row['name'] for row in conn.execute("PRAGMA table_info(student_wrong_notes)").fetchall()}
        if 'source_text' not in cols:
            conn.execute("ALTER TABLE student_wrong_notes ADD COLUMN source_text TEXT NOT NULL DEFAULT ''")
        if 'title' not in cols:
            conn.execute("ALTER TABLE student_wrong_notes ADD COLUMN title TEXT NOT NULL DEFAULT ''")
        if 'question_type' not in cols:
            conn.execute("ALTER TABLE student_wrong_notes ADD COLUMN question_type TEXT NOT NULL DEFAULT ''")
        insight_cols = {row['name'] for row in conn.execute("PRAGMA table_info(educator_insights)").fetchall()}
        for name, definition in (
            ('year', 'INTEGER'), ('semester', "TEXT NOT NULL DEFAULT ''"),
            ('exam', "TEXT NOT NULL DEFAULT ''"), ('source', "TEXT NOT NULL DEFAULT 'director'"),
        ):
            if name not in insight_cols:
                conn.execute(f'ALTER TABLE educator_insights ADD COLUMN {name} {definition}')
        material_cols = {row['name'] for row in conn.execute("PRAGMA table_info(exam_material_sets)").fetchall()}
        if 'html_text' not in material_cols:
            conn.execute("ALTER TABLE exam_material_sets ADD COLUMN html_text TEXT NOT NULL DEFAULT ''")
        if 'material_type' not in material_cols:
            conn.execute("ALTER TABLE exam_material_sets ADD COLUMN material_type TEXT NOT NULL DEFAULT ''")
        if 'uploaded_by' not in material_cols:
            conn.execute("ALTER TABLE exam_material_sets ADD COLUMN uploaded_by TEXT NOT NULL DEFAULT ''")
        if 'body_text' not in material_cols:
            conn.execute("ALTER TABLE exam_material_sets ADD COLUMN body_text TEXT NOT NULL DEFAULT ''")
        if 'body_format' not in material_cols:
            conn.execute("ALTER TABLE exam_material_sets ADD COLUMN body_format TEXT NOT NULL DEFAULT ''")
        conn.execute("UPDATE exam_material_sets SET material_type=CASE WHEN core_type='school_print' THEN 'SCHOOL_PRINT' ELSE 'STUDENT_WRONG_NOTE' END WHERE material_type='' OR material_type IS NULL")
        source_cols = {row['name'] for row in conn.execute("PRAGMA table_info(csat_question_sources)").fetchall()}
        for name, definition in (
            ('source_hash', "TEXT NOT NULL DEFAULT ''"),
            ('original_stored', 'INTEGER NOT NULL DEFAULT 0'),
            ('owner_scope', "TEXT NOT NULL DEFAULT 'shared'"),
        ):
            if name not in source_cols:
                conn.execute(f'ALTER TABLE csat_question_sources ADD COLUMN {name} {definition}')
        conn.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_csat_source_hash_kind ON csat_question_sources(source_hash, exam_kind) WHERE source_hash <> ''")
        wrong_cols = {row['name'] for row in conn.execute("PRAGMA table_info(csat_wrong_answers)").fetchall()}
        if 'question_id' not in wrong_cols:
            conn.execute('ALTER TABLE csat_wrong_answers ADD COLUMN question_id INTEGER')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_wrong_question ON csat_wrong_answers(question_id)')
        question_cols = {row['name'] for row in conn.execute("PRAGMA table_info(csat_questions)").fetchall()}
        if 'exam_id' not in question_cols:
            conn.execute('ALTER TABLE csat_questions ADD COLUMN exam_id INTEGER')
        conn.execute('CREATE INDEX IF NOT EXISTS idx_csat_questions_exam ON csat_questions(exam_id, question_no)')
        # EXPERT_ANALYSIS(강사 공개 분석)는 출처 영상·구간·합의 분류를 증거로 함께 보존한다.
        # DAY-1에 만들어진 로컬 DB에는 컬럼이 없으므로 additive ALTER로 보정한다(기존 행·provenance 수정 없음).
        for dna_table in ('csat_question_dna', 'csat_dna_claims', 'csat_dna_comparisons'):
            dna_cols = {row['name'] for row in conn.execute(f'PRAGMA table_info({dna_table})').fetchall()}
            for name, definition in (
                ('expert_source_id', 'INTEGER'),
                ('timestamp_start', 'INTEGER'),
                ('timestamp_end', 'INTEGER'),
                ('agreement_kind', "TEXT NOT NULL DEFAULT ''"),
            ):
                if name not in dna_cols:
                    conn.execute(f'ALTER TABLE {dna_table} ADD COLUMN {name} {definition}')
        gq_cols = {row['name'] for row in conn.execute("PRAGMA table_info(generated_questions)").fetchall()}
        if 'test_id' not in gq_cols:
            conn.execute("ALTER TABLE generated_questions ADD COLUMN test_id INTEGER")
        for name,definition in (
            ('schema_version',"TEXT NOT NULL DEFAULT 'legacy'"),('canonical_json',"TEXT NOT NULL DEFAULT '{}'"),
            ('passage_status',"TEXT NOT NULL DEFAULT 'unknown'"),('source_question_number',"TEXT NOT NULL DEFAULT ''"),
        ):
            if name not in gq_cols: conn.execute(f'ALTER TABLE generated_questions ADD COLUMN {name} {definition}')


def seed_default_twins():
    """기존 HTML에 내장되어 있던 6개 학교(신사중3, 신구중2, 신구중3, 압구정중2, 압구정중3, 언북중3)
    Digital Twin을 기본 데이터로 자동 Insert한다. 이미 같은 학교·학년의 Digital Twin이 있으면
    건드리지 않고, 없는 학교만 채워 넣는다 (기존 학교/업로드 자료를 삭제하거나 덮어쓰지 않음).
    이후 HTML 업로드는 이 6개를 지우지 않고 새 학교만 추가한다."""
    with get_db() as conn:
        now = datetime.now().strftime('%Y.%m.%d %H:%M')
        for profile in pl.DEFAULT_SCHOOL_PROFILES:
            existing = conn.execute(
                'SELECT id FROM digital_twin_profiles WHERE is_active = 1 AND school = ? AND grade = ?',
                (profile['school'], profile['grade']),
            ).fetchone()
            if existing:
                continue
            types = [
                {'name': pl.TYPE_DEF_BY_ID[type_id]['label'], 'description': pl.TYPE_DEF_BY_ID[type_id]['prompt'], 'ratio': '', 'difficulty': ''}
                for type_id in profile['types'] if type_id in pl.TYPE_DEF_BY_ID
            ]
            data = {
                'school': profile['school'], 'grade': profile['grade'], 'exam': '전체',
                'dna': profile['desc'],
                'description': f"{profile['school']} {profile['grade']} 기본 Digital Twin (기존 HTML 기준 데이터)",
                'types': types,
                'rules': ['기존 HTML의 학교 출제 DNA와 유형 순서를 그대로 따른다.', '같은 소재·같은 문장으로 문항을 반복하지 않는다.'],
                'difficulty': pl.DIFFICULTY_LABELS['actual'],
                'questionRatio': {}, 'trapPatterns': [], 'choiceStyle': '', 'writingStyle': '',
                'updatedAt': now, 'rawSource': '',
            }
            conn.execute(
                'INSERT INTO digital_twin_profiles (school, grade, exam, profile_json, version, is_active, created_at, updated_at) VALUES (?,?,?,?,?,1,?,?)',
                (data['school'], data['grade'], data['exam'], json.dumps(data, ensure_ascii=False), 1, now, now),
            )


# ==================================================================================
# Legacy 마이그레이션 — PR #63 이전에 save_generated_questions(구형 tool)로 저장된 특정 MCP
# 문항 묶음을 Generated Test 구조에 1회 연결한다. 문항 내용은 복제·재생성하지 않고 test_id만
# 채운다. exam_group_id별 external_id guard로 완전 idempotent(재배포해도 중복 안 생김).
# 향후 신규 저장은 save_generated_test가 정식 schema로 하므로 여기에 새 항목이 추가될 일은 없다.
# ==================================================================================
_LEGACY_TEST_MIGRATIONS = [
    {
        'exam_group_id': 'mcp_f5061b3f4b5b43778291b2c1e25c37fc',
        'school': '신사중', 'grade': '3학년', 'exam': '전체', 'year': 2026, 'semester': '2학기',
        'source_material': 'The Boiling Frog Myth', 'source_page': '2',
        'material_type': 'ted_ed', 'test_type': 'vocabulary',
        'title': 'The Boiling Frog Myth — Page 2 Vocabulary Test',
        'twin_label': '신사중 3학년 출제자 디지털트윈',
        'twin_pattern': '복수정답·문학개념 전이·심리/담화 추론·조건형 영작',
        'difficulty': '실제 시험 수준의 중상 난이도',
        'delete_question_ids': [83, 84],  # MCP 진단 중 잘못 저장된 dummy — 내용이 test/test3 짧은 것만 삭제
    },
]

# sourceText에 우회 저장된 Digital Twin 태그. 실제 형식은 key:value 쌍이며 대소문자가 섞여 있다:
#   [문항ID:Q30 | 대상어휘:be oblivious to | 어휘등급:CHALLENGE | 난이도:상 | Page:4 | DigitalTwin근거:... | DigitalTwin패턴:...]
# (초기 저장분은 bare 6-value: [대상어휘 | 어휘등급 | 난이도 | Page | 근거 | 패턴] 도 지원)
_LEGACY_TAG_RE = re.compile(r'\[([^\[\]]+)\]')
_LEGACY_TAG_KEYS = {
    '대상어휘': 'target_vocab', '어휘등급': 'vocab_level', '난이도': 'difficulty',
    'page': 'page', 'digitaltwin근거': 'twin_basis', 'digitaltwin패턴': 'twin_pattern',
}


def _parse_legacy_twin_tag(source_text: str) -> Optional[dict]:
    if not source_text:
        return None
    for group in _LEGACY_TAG_RE.findall(source_text):
        if '|' not in group:
            continue
        fields = [f.strip() for f in group.split('|')]
        if all(':' in f for f in fields):
            out: dict = {}
            for field in fields:
                key, _, val = field.partition(':')
                canon = _LEGACY_TAG_KEYS.get(key.strip().lower())
                if canon and val.strip():
                    out.setdefault(canon, val.strip())
            if out.get('target_vocab'):
                return out
        elif len(fields) == 6:
            return {'target_vocab': fields[0], 'vocab_level': fields[1], 'difficulty': fields[2],
                    'page': fields[3], 'twin_basis': fields[4], 'twin_pattern': fields[5]}
    return None


def _aggregate_legacy_vocab(rows) -> list:
    vocab: list = []
    for r in rows:
        tag = _parse_legacy_twin_tag(r['source_text'])
        if tag and tag.get('target_vocab') and tag['target_vocab'] not in vocab:
            vocab.append(tag['target_vocab'])
    return vocab


def _audit_note(conn, school: str, grade: str, year: int, semester: str, exam: str, content: str) -> None:
    conn.execute(
        'INSERT INTO educator_insights (content, school, grade, student_context, lesson_context, '
        'year, semester, exam, source, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)',
        (content, school, grade, '', 'Generated Question Store 마이그레이션', year, semester, exam,
         'claude', datetime.now().isoformat()),
    )


def backfill_legacy_generated_tests():
    with get_db() as conn:
        for m in _LEGACY_TEST_MIGRATIONS:
            ext = 'legacy-migrate-' + m['exam_group_id']
            audit = []
            did_work = False

            # 1) 잘못 저장된 진단 row 삭제 — 내용이 test/test3 짧은 dummy이고 이 묶음 소속이 아닐 때만.
            for qid in m.get('delete_question_ids', []):
                r = conn.execute(
                    'SELECT id, stem, source_text, exam_group_id FROM generated_questions WHERE id = ?', (qid,),
                ).fetchone()
                if not r:
                    continue
                blob = ((r['stem'] or '') + ' ' + (r['source_text'] or '')).strip().lower()
                if r['exam_group_id'] != m['exam_group_id'] and len(blob) <= 12 and 'test' in blob:
                    conn.execute('DELETE FROM generated_questions WHERE id = ?', (qid,))
                    audit.append(f'delete id={qid}: 삭제함 (content={blob!r})')
                    did_work = True
                else:
                    audit.append(f'delete id={qid}: SKIP — 진단 데이터로 확인 안 됨 (content={blob!r}, group={r["exam_group_id"]})')

            group_rows = conn.execute(
                'SELECT * FROM generated_questions WHERE exam_group_id = ? ORDER BY id', (m['exam_group_id'],),
            ).fetchall()
            twin = _match_digital_twin(conn, m['school'], m['grade'], m['exam'])
            twin_id = twin.get('id') if twin else None
            twin_label = m.get('twin_label') or (pl._twin_name(twin) if twin else '') or f"{m['school']} {m['grade']} 출제자 디지털트윈"
            twin_pattern = m.get('twin_pattern') or (twin.get('dna') if twin else '') or ''
            difficulty = m.get('difficulty') or '실제 시험 수준의 중상 난이도'

            existing = conn.execute('SELECT * FROM generated_tests WHERE external_id = ?', (ext,)).fetchone()

            # 2a) 이미 연결됨 — metadata(target_vocabulary/twin_pattern)가 비어 있으면 태그 재파싱으로 보강.
            if existing:
                needs_repair = (not (json.loads(existing['target_vocabulary'] or '[]'))
                                or not existing['twin_pattern'] or not existing['twin_label'])
                if needs_repair and group_rows:
                    vocab = _aggregate_legacy_vocab(group_rows)
                    conn.execute(
                        'UPDATE generated_tests SET target_vocabulary=?, twin_label=?, twin_pattern=?, '
                        'difficulty=?, source_page=?, question_count=? WHERE id=?',
                        (json.dumps(vocab, ensure_ascii=False), twin_label, twin_pattern, difficulty,
                         m['source_page'], len(group_rows), existing['id']),
                    )
                    audit.append(f'repaired generated_test id={existing["id"]}: target_vocabulary={len(vocab)}, '
                                 f'twin_label={twin_label!r}, twin_pattern set')
                    did_work = True
                if did_work:
                    _audit_note(conn, m['school'], m['grade'], m['year'], m['semester'], m['exam'],
                                f'[backfill {m["exam_group_id"]}] ' + ' | '.join(audit))
                continue

            # 2b) 최초 연결 — 문항 내용 복제 없이 test_id만 채운다.
            if not group_rows:
                if did_work:
                    _audit_note(conn, m['school'], m['grade'], m['year'], m['semester'], m['exam'],
                                f'[backfill {m["exam_group_id"]}] 묶음 없음. ' + ' | '.join(audit))
                continue

            vocab = _aggregate_legacy_vocab(group_rows)
            sm_id = _upsert_source_material(conn, m['school'], m['grade'], m['source_material'],
                                           material_type=m['material_type'])
            now = datetime.now().isoformat()
            cur = conn.execute(
                '''INSERT INTO generated_tests
                (external_id, source_material_id, source_page, school, grade, year, semester, exam,
                 test_type, title, twin_id, twin_label, twin_pattern, difficulty, target_vocabulary,
                 target_grammar, target_passage, generation_source, question_count, raw_request_json, created_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
                (ext, sm_id, m['source_page'], m['school'], m['grade'], m['year'], m['semester'],
                 m['exam'], m['test_type'], m['title'], twin_id, twin_label, twin_pattern, difficulty,
                 json.dumps(vocab, ensure_ascii=False), '[]', '',
                 'mcp', len(group_rows), json.dumps({'migrated_from_exam_group_id': m['exam_group_id']}, ensure_ascii=False), now),
            )
            test_id = cur.lastrowid
            conn.execute(
                'UPDATE generated_questions SET test_id = ?, school = ?, grade = ?, exam = ? WHERE exam_group_id = ?',
                (test_id, m['school'], m['grade'], m['exam'], m['exam_group_id']),
            )
            audit.append(f'linked {len(group_rows)}문항 -> generated_test id={test_id}, source_material_id={sm_id}, '
                         f'target_vocabulary={len(vocab)}, twin_id={twin_id}, twin_label={twin_label!r}')
            _audit_note(conn, m['school'], m['grade'], m['year'], m['semester'], m['exam'],
                        f'[backfill {m["exam_group_id"]}] ' + ' | '.join(audit))


@contextlib.asynccontextmanager
async def _lifespan(_app: FastAPI):
    # mcp_server의 StreamableHTTP session manager는 자체 task group을 갖고 있어서
    # app.mount()만으로는 시작되지 않는다 — 부모 app의 lifespan 안에서 명시적으로
    # run()에 진입시켜야 한다. mcp_server는 main을 지연 import하므로 순환 import를
    # 피하기 위해 여기서도 지연 import한다(서버 startup 시점에만 실행됨).
    from mcp_server import mcp as _mcp
    # 모든 모듈 레벨 정의가 끝난 뒤(=서버 startup) 실행한다 — backfill이 파일 뒤쪽의
    # _upsert_source_material / _match_digital_twin 을 참조하므로 import 시점엔 부를 수 없다.
    backfill_legacy_generated_tests()
    async with _mcp.session_manager.run():
        yield


app = FastAPI(lifespan=_lifespan)
app.include_router(weekly_exam.router)
init_db()
migrate_schema()
with get_db() as _legacy_conn:
    wiki_workspace.migrate_owned_tables(_legacy_conn, wiki_workspace.LEGACY_WORKSPACE_ID)
seed_default_twins()


@app.middleware('http')
async def authenticated_workspace(request: Request, call_next):
    # Direct backend access is allowed only for health checks. All user data requests must
    # carry the short-lived identity assertion created by the authenticated Spring proxy.
    if request.url.path == '/api/health':
        return await call_next(request)
    if request.url.path == '/api/codi/mcp':
        from mcp_server import scoped_codi_rpc
        return await scoped_codi_rpc(request, DB_PATH)
    if request.url.path in ('/api/mcp', '/api/mcp/'):
        # External MCP clients authenticate with MCP_API_KEY rather than the browser JWT.
        # They intentionally operate on the admin/modu legacy workspace; the outer exact-path
        # MCP middleware applies the same binding when it intercepts before this middleware.
        token = wiki_workspace.set_current_workspace(wiki_workspace.legacy_workspace(DB_PATH))
        try:
            return await call_next(request)
        finally:
            wiki_workspace.reset_current_workspace(token)
    try:
        identity = wiki_workspace.verify_identity(request.headers)
    except ValueError as exc:
        if os.getenv('BUILDIT_WIKI_ALLOW_UNSIGNED_IDENTITY') == '1':
            identity = wiki_workspace.WikiIdentity('test-legacy', 'admin', 'ADMIN')
        else:
            return Response(content=json.dumps({'detail': str(exc)}), status_code=401, media_type='application/json')
    try:
        readonly = wiki_workspace.verify_read_only(request.headers, identity, request.method,
            request.url.path + ("?" + request.url.query if request.url.query else ""))
    except ValueError:
        return Response(content='{"detail":"invalid read-only delegation"}', status_code=403, media_type='application/json')
    if readonly:
        resolved = wiki_workspace.existing_workspace(identity, DB_PATH)
        if resolved is None:
            return Response(content='{"detail":"workspace_not_provisioned"}', status_code=409, media_type='application/json')
        token = wiki_workspace.set_current_workspace(resolved)
        identity_token = wiki_workspace.set_current_identity(identity)
        readonly_token = wiki_workspace._read_only_context.set(True)
        request.state.wiki_identity = identity
        request.state.wiki_workspace = resolved
        try:
            return await call_next(request)
        finally:
            wiki_workspace._read_only_context.reset(readonly_token)
            wiki_workspace.reset_current_identity(identity_token)
            wiki_workspace.reset_current_workspace(token)
    requested_workspace_id = request.headers.get(wiki_workspace.WORKSPACE_OVERRIDE_HEADER, '').strip()
    if requested_workspace_id:
        if not wiki_workspace.is_workspace_admin(identity):
            return Response(content=json.dumps({'detail': 'admin workspace access required'}), status_code=403, media_type='application/json')
        resolved = wiki_workspace.get_workspace(requested_workspace_id, DB_PATH)
        if resolved is None:
            return Response(content=json.dumps({'detail': 'Wiki workspace not found'}), status_code=404, media_type='application/json')
    else:
        resolved = wiki_workspace.resolve_workspace(identity, DB_PATH)
    token = wiki_workspace.set_current_workspace(resolved)
    identity_token = wiki_workspace.set_current_identity(identity)
    try:
        if not Path(resolved.database_path).exists():
            init_db()
            migrate_schema()
        with get_db() as conn:
            wiki_workspace.migrate_owned_tables(conn, resolved.workspace_id)
        request.state.wiki_identity = identity
        request.state.wiki_workspace = resolved
        return await call_next(request)
    finally:
        wiki_workspace.reset_current_identity(identity_token)
        wiki_workspace.reset_current_workspace(token)


@app.get('/api/workspace/me')
def workspace_me(request: Request):
    identity = request.state.wiki_identity
    resolved = request.state.wiki_workspace
    metadata = next(
        (item for item in wiki_workspace.list_workspaces(DB_PATH) if item['workspace_id'] == resolved.workspace_id),
        None,
    )
    owner_user_id = metadata['user_id'] if metadata else None
    return {
        'workspace_id': resolved.workspace_id,
        'storage_namespace': 'legacy' if resolved.legacy else f'user-{owner_user_id}',
        'legacy': resolved.legacy,
        'user_id': identity.user_id,
        'login_id': identity.login_id,
        'role': identity.role,
        'workspace_admin': wiki_workspace.is_workspace_admin(identity),
        'workspace_owner_login_id': metadata['login_id'] if metadata else None,
    }


def _require_workspace_admin(request: Request) -> None:
    if not wiki_workspace.is_workspace_admin(request.state.wiki_identity):
        raise HTTPException(status_code=403, detail='admin workspace access required')


@app.get('/api/admin/workspaces')
def admin_workspaces(request: Request):
    _require_workspace_admin(request)
    return wiki_workspace.list_workspaces(DB_PATH)


@app.get('/api/admin/workspaces/{workspace_id}')
def admin_workspace(workspace_id: str, request: Request):
    _require_workspace_admin(request)
    resolved = wiki_workspace.get_workspace(workspace_id, DB_PATH)
    if resolved is None:
        raise HTTPException(status_code=404, detail='Wiki workspace not found')
    metadata = next(
        (item for item in wiki_workspace.list_workspaces(DB_PATH) if item['workspace_id'] == workspace_id),
        None,
    )
    if metadata is None:
        raise HTTPException(status_code=404, detail='Wiki workspace not found')
    return metadata


class StudioRun(BaseModel):
    role: str
    material_type: str
    title: str


@app.get('/api/health')
def health():
    return {'ok': True}


@app.get('/api/ai/providers')
def ai_providers():
    """Return capability flags only. Secret values never leave the server."""
    return ai_router.availability()


@app.get('/api/ai/openrouter/free-models')
def openrouter_models():
    """Public-safe model metadata only; the OpenRouter credential remains server-side."""
    return {'models': ai_router.openrouter_free_models(), 'autoModel': ai_router.FREE_ROUTER}


@app.get('/api/runs')
def list_runs():
    with get_db() as conn:
        rows = conn.execute('SELECT * FROM studio_runs ORDER BY id DESC LIMIT 20').fetchall()
        return [dict(row) for row in rows]


@app.post('/api/runs')
def create_run(run: StudioRun):
    if not run.title.strip():
        raise HTTPException(status_code=400, detail='자료 이름을 입력해 주세요.')
    created_at = datetime.now().strftime('%Y.%m.%d %H:%M')
    with get_db() as conn:
        cursor = conn.execute('INSERT INTO studio_runs (role, material_type, title, created_at) VALUES (?, ?, ?, ?)', (run.role, run.material_type, run.title.strip(), created_at))
        row = conn.execute('SELECT * FROM studio_runs WHERE id = ?', (cursor.lastrowid,)).fetchone()
        return dict(row)


# ==================================================================================
# Educator Brain — 수업 직후의 관찰과 판단을 다음 제작 작업에서 다시 쓸 수 있게 축적한다.
# 이번 범위는 기록 생성과 최근 기록 조회다. 기존 기록 수정/삭제는 별도 관리 UX가 생길 때 추가한다.
# ==================================================================================

class EducatorInsightCreate(BaseModel):
    subject: str = '영어'
    content: str
    school: str = ''
    grade: str = ''
    student_context: str = ''
    lesson_context: str = ''
    year: Optional[int] = None
    semester: str = ''
    exam: str = ''
    # 'claude'/'chatgpt'는 MCP save_class_insights(mcp_server.py)가 쓰는 외부 LLM 출처 값이다.
    # 기존 'director'/'school_teacher' 값과 동작·우선순위 정렬(_insight_context_items)은 그대로 유지된다.
    source: Literal['director', 'school_teacher', 'claude', 'chatgpt'] = 'director'


@app.post('/api/educator-insights', status_code=201)
def create_educator_insight(payload: EducatorInsightCreate):
    content = payload.content.strip()
    if not content:
        raise HTTPException(status_code=400, detail='수업에서 발견한 내용을 입력해 주세요.')
    if len(content) > 10000:
        raise HTTPException(status_code=400, detail='수업 인사이트는 10,000자까지 기록할 수 있습니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        cursor = conn.execute(
            '''INSERT INTO educator_insights
               (subject, content, school, grade, student_context, lesson_context, year, semester, exam, source, created_at)
               VALUES (?,?,?,?,?,?,?,?,?,?,?)''',
            (
                payload.subject, content, payload.school.strip()[:100], payload.grade.strip()[:50],
                payload.student_context.strip()[:200], payload.lesson_context.strip()[:200], payload.year,
                payload.semester.strip()[:20], payload.exam.strip()[:80], payload.source, now,
            ),
        )
        row = conn.execute('SELECT * FROM educator_insights WHERE id = ?', (cursor.lastrowid,)).fetchone()
        return dict(row)


@app.get('/api/educator-insights')
def list_educator_insights(limit: int = 5, school: str = '', grade: str = '', year: Optional[int] = None,
                           semester: str = '', exam: str = '', subject: str = '영어'):
    # 호출 측(UI는 limit=100, workspace context는 200)이 실제로 요구하는 상한.
    # 기존 20 cap은 저장 건수가 20을 넘으면 화면의 기록 건수와 목록이 실제 데이터와 어긋났다.
    safe_limit = max(1, min(limit, 200))
    with get_db() as conn:
        clauses, values = ['subject=?'], [subject]
        for column, value in (('school', school), ('grade', grade), ('semester', semester), ('exam', exam)):
            if value:
                clauses.append(f'{column} = ?'); values.append(value)
        if year is not None:
            clauses.append('(year = ? OR year IS NULL)'); values.append(year)
        values.append(safe_limit)
        rows = conn.execute(f"SELECT * FROM educator_insights WHERE {' AND '.join(clauses)} ORDER BY id DESC LIMIT ?", values).fetchall()
        return [dict(row) for row in rows]


def _validate_json_upload(json_file: Optional[UploadFile], json_text: str, required: bool = True) -> str:
    """core_type='school_print'는 JSON을 나중에 추가할 수 있도록 선택 입력으로 둔다
    (NAESIN_WIKI_V1_1_TASK.md STEP1 fix). student_wrong_note는 기존과 동일하게 필수."""
    raw = json_text.strip()
    if json_file and json_file.filename:
        raw = json_file.file.read().decode('utf-8-sig').strip()
    if not raw:
        if required:
            raise HTTPException(status_code=400, detail='JSON 파일을 올리거나 JSON을 붙여넣어 주세요.')
        return '{}'
    try:
        parsed = json.loads(raw)
    except (ValueError, UnicodeDecodeError):
        raise HTTPException(status_code=400, detail='올바른 JSON 형식인지 확인해 주세요.')
    return json.dumps(parsed, ensure_ascii=False)


# 실제 기출: 실물 시험지(PDF/HWP/HWPX/이미지)와, 본문을 그대로 읽어야 하는 텍스트 원본(HTML/MD)을 함께 받는다.
_PAST_EXAM_EXTENSIONS = {'.docx', '.pdf', '.hwp', '.hwpx', '.html', '.htm', '.md', '.markdown', '.jpg', '.jpeg', '.png'}
_PAST_EXAM_MAX_BYTES = 30 * 1024 * 1024
# AI 작업기록: Claude/ChatGPT 등이 시험 준비 과정에서 남긴 작업 로그. 다음 세션에서 MCP가 다시 읽어야 하므로
# 본문을 텍스트로 보관한다. 실물 시험지가 아니라 작업 메모라 텍스트 포맷만 허용한다.
_AI_WORK_LOG_EXTENSIONS = {'.md', '.markdown', '.txt', '.html', '.htm'}
_AI_WORK_LOG_MAX_BYTES = 10 * 1024 * 1024
# 기출 분석: 중간·기말 기출을 분석한 자료(출제 경향·문항별 분석 등). 이미지·폰트를 품은 큰 HTML이 많아
# 상한을 넉넉히 둔다(운영 컨테이너 multipart 상한 200MB 아래). HTML은 본문을 정제해 MCP Context로 전달하고
# PDF·HWPX·DOCX는 원본만 보관한다.
_EXAM_ANALYSIS_EXTENSIONS = {'.html', '.htm', '.pdf', '.hwpx', '.docx'}
_EXAM_ANALYSIS_MAX_BYTES = 150 * 1024 * 1024
# MCP Context 1건에 담는 본문 최대 길이. 넘으면 조용히 잘라내지 않고 body_truncated=true +
# body_length(원문 전체 길이)로 명시해 누락을 감지할 수 있게 한다.
_CONTEXT_BODY_MAX_CHARS = 200_000
# past_exams + ai_work_logs 본문 합산 상한(deterministic). 항목은 저장 순서(year DESC, id DESC)대로
# 배분되며, 상한 때문에 축약/제외되면 context_budget.truncated_items/omitted_items로 명시한다.
_CONTEXT_BODY_TOTAL_BUDGET = 600_000
# 남은 budget이 이보다 작으면 본문을 조금 담는 대신 통째로 제외한다(조각만 남기지 않음).
_CONTEXT_BODY_MIN_SLICE = 2_000

# ---- 시험 HTML 정제 --------------------------------------------------------------
# 편집형(WYSIWYG) HTML 기출에는 toolbar/CSS/스크립트가 함께 들어온다. MCP Context에는
# script/style/편집 UI를 넣지 않고, 시맨틱 본문(제목·문항·지문·선택지·표·보기·밑줄·서답형
# 작성요령)만 최소 마크업으로 남긴다. 원본 파일(original_blob)은 그대로 보존한다.
_HTML_DROP_SUBTREE_TAGS = frozenset({
    'script', 'style', 'noscript', 'template', 'svg', 'math', 'head', 'title', 'link', 'meta',
    'button', 'input', 'select', 'option', 'optgroup', 'datalist', 'textarea',
    'form', 'fieldset', 'nav', 'iframe', 'audio', 'video', 'canvas', 'object', 'embed', 'dialog', 'menu',
})
_HTML_KEEP_TAGS = frozenset({
    'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'p', 'div', 'span', 'section', 'article', 'main', 'header', 'footer',
    'ul', 'ol', 'li', 'dl', 'dt', 'dd',
    'table', 'thead', 'tbody', 'tfoot', 'tr', 'td', 'th', 'caption', 'colgroup', 'col',
    'u', 'b', 'strong', 'em', 'i', 'mark', 'sup', 'sub', 's', 'del', 'ins', 'small',
    'br', 'hr', 'blockquote', 'pre', 'code', 'figure', 'figcaption', 'img', 'ruby', 'rt', 'rp',
})
_HTML_VOID_TAGS = frozenset({'br', 'hr', 'img', 'col'})
_HTML_KEEP_ATTRS = {
    'td': ('colspan', 'rowspan'), 'th': ('colspan', 'rowspan', 'scope'),
    'ol': ('start', 'type'), 'img': ('alt',), 'col': ('span',), 'colgroup': ('span',),
}
# class/id/role 에 이 조각이 있으면 subtree 를 통째로 버린다(대표 에디터 toolbar·chrome·화면전용 요소).
_HTML_CHROME_HINTS = (
    'toolbar', 'menubar', 'statusbar', 'ribbon', 'gutter', 'navbar', 'breadcrumb', 'pagination',
    'cke_', 'ck-toolbar', 'ck-balloon', 'tox-', 'mce-', 'mceeditor', 'ql-toolbar', 'ql-tooltip',
    'prosemirror-menu', 'prosemirror-prompt', 'editor-toolbar', 'editor-controls', 'editor-menu',
    'wysiwyg-toolbar', 'note-toolbar', 'note-popover', 'note-statusbar', 'fr-toolbar', 'fr-popup',
    'trumbowyg-button-pane', 'medium-editor-toolbar', 'tui-toolbar', 'se-toolbar',
    'no-print', 'noprint', 'print-hide', 'screen-only', 'watermark', 'sr-only', 'visually-hidden',
    'a11y-hidden', 'skip-link',
)
_HTML_CHROME_ROLES = frozenset({'toolbar', 'menubar', 'menu', 'navigation', 'banner', 'search', 'tablist'})


class _ExamHtmlSanitizer(html.parser.HTMLParser):
    """allowlist 기반 HTML 정제기. 표준 라이브러리만 사용한다(배포 시 추가 의존성 없음).
    - _HTML_DROP_SUBTREE_TAGS / 편집 UI(chrome)는 여는 태그부터 닫는 태그까지 통째로 버린다.
    - _HTML_KEEP_TAGS 는 허용 속성만 남겨 유지, 그 외 태그는 벗겨내되 자식/텍스트는 보존한다.
    같은 입력에 두 번 적용해도 결과가 같도록(idempotent) 설계한다."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self._out: list[str] = []
        self._drop_stack: list[str] = []

    @staticmethod
    def _is_chrome(attrs) -> bool:
        for name, value in attrs:
            if not value:
                continue
            low = value.lower()
            if name == 'role' and low.strip() in _HTML_CHROME_ROLES:
                return True
            if name in ('class', 'id') and any(hint in low for hint in _HTML_CHROME_HINTS):
                return True
        return False

    def handle_starttag(self, tag, attrs):
        tag = tag.lower()
        if self._drop_stack:
            if tag not in _HTML_VOID_TAGS:
                self._drop_stack.append(tag)
            return
        if tag in _HTML_DROP_SUBTREE_TAGS or self._is_chrome(attrs):
            if tag not in _HTML_VOID_TAGS:
                self._drop_stack.append(tag)
            return
        if tag not in _HTML_KEEP_TAGS:
            return
        kept = _HTML_KEEP_ATTRS.get(tag, ())
        rendered = ''.join(
            f' {name}="{html.escape(value, quote=True)}"'
            for name, value in attrs if name in kept and value
        )
        self._out.append(f'<{tag}{rendered}>')

    def handle_startendtag(self, tag, attrs):
        tag = tag.lower()
        if self._drop_stack or tag not in _HTML_KEEP_TAGS or self._is_chrome(attrs):
            return
        kept = _HTML_KEEP_ATTRS.get(tag, ())
        rendered = ''.join(
            f' {name}="{html.escape(value, quote=True)}"'
            for name, value in attrs if name in kept and value
        )
        self._out.append(f'<{tag}{rendered}>')

    def handle_endtag(self, tag):
        tag = tag.lower()
        if self._drop_stack:
            if tag in self._drop_stack:
                while self._drop_stack:
                    if self._drop_stack.pop() == tag:
                        break
            return
        if tag in _HTML_KEEP_TAGS and tag not in _HTML_VOID_TAGS:
            self._out.append(f'</{tag}>')

    def handle_data(self, data):
        if self._drop_stack:
            return
        self._out.append(html.escape(data, quote=False))

    def result(self) -> str:
        text = ''.join(self._out)
        text = re.sub(r'[ \t]+\n', '\n', text)
        text = re.sub(r'\n{3,}', '\n\n', text)
        return text.strip()


def _sanitize_exam_html(raw_html: str) -> str:
    """편집형 HTML 기출을 MCP Context 용 본문으로 정제한다. 파싱이 깨지면 태그를 벗겨 텍스트만 남긴다."""
    source = raw_html or ''
    parser = _ExamHtmlSanitizer()
    try:
        parser.feed(source)
        parser.close()
        cleaned = parser.result()
    except Exception:
        cleaned = ''
    if cleaned:
        return cleaned
    stripped = re.sub(r'(?is)<(script|style)\b.*?</\1>', ' ', source)
    return re.sub(r'<[^>]+>', ' ', stripped).strip()


def _decode_text_upload(data: bytes, label: str) -> str:
    try:
        return data.decode('utf-8-sig')
    except UnicodeDecodeError:
        raise HTTPException(status_code=400, detail=f'{label} 파일은 UTF-8 형식이어야 합니다.')


def _extract_uploaded_body(suffix: str, data: bytes, *, label: str) -> tuple[str, str]:
    """업로드 원본에서 MCP가 읽을 본문과 그 포맷을 뽑는다. HTML은 script/style/편집 UI를 제거하고
    시맨틱 본문만 남기며, MD/TXT는 원문을 유지한다. PDF·이미지·HWP(X)는 본문 추출 대상이 아니라
    빈 값('','')을 돌려준다(원본 파일만 보관)."""
    if suffix in ('.html', '.htm'):
        cleaned = _sanitize_exam_html(_decode_text_upload(data, label))
        if not cleaned.strip():
            raise HTTPException(status_code=400, detail=f'{label} HTML에서 시험 본문을 찾지 못했습니다.')
        return cleaned, 'html'
    if suffix in ('.md', '.markdown'):
        text = _decode_text_upload(data, label).strip()
        if not text:
            raise HTTPException(status_code=400, detail=f'{label} 파일에 본문이 없습니다.')
        return text, 'markdown'
    if suffix == '.txt':
        text = _decode_text_upload(data, label).strip()
        if not text:
            raise HTTPException(status_code=400, detail=f'{label} 파일에 본문이 없습니다.')
        return text, 'text'
    return '', ''


def _validate_past_exam_upload(original: Optional[UploadFile]) -> tuple[str, str, bytes, str, str]:
    if not original or not original.filename:
        raise HTTPException(status_code=400, detail='기출시험지 원본 파일을 올려 주세요.')
    suffix = Path(original.filename).suffix.lower()
    if suffix not in _PAST_EXAM_EXTENSIONS:
        raise HTTPException(status_code=400, detail='기출시험지는 HTML, PDF, HWPX, DOCX 등 지원되는 자료 파일을 올려 주세요.')
    data = original.file.read()
    if not data or len(data) > _PAST_EXAM_MAX_BYTES:
        raise HTTPException(status_code=400, detail='기출시험지 원본은 30MB 이하의 파일이어야 합니다.')
    _check_upload_signature(suffix, data)
    body_text, body_format = _extract_uploaded_body(suffix, data, label='기출시험지')
    media_type = 'application/pdf' if suffix == '.pdf' else original.content_type or 'application/octet-stream'
    return original.filename[:255], media_type, data, body_text, body_format


def _check_upload_signature(suffix: str, data: bytes) -> None:
    """확장자와 실제 파일 형식이 맞는지 확인한다(기출시험지·학습자료·기출 분석 공통)."""
    if suffix == '.pdf' and not data.startswith(b'%PDF-'):
        raise HTTPException(status_code=400, detail='올바른 PDF 파일인지 확인해 주세요.')
    if suffix in ('.hwp', '.doc') and not data.startswith(bytes.fromhex('D0CF11E0A1B11AE1')):
        raise HTTPException(status_code=400, detail=f'올바른 {suffix[1:].upper()} 파일인지 확인해 주세요.')
    if suffix == '.hwpx':
        try:
            with zipfile.ZipFile(io.BytesIO(data)) as archive:
                names = set(archive.namelist())
                if 'mimetype' not in names or not any(name.startswith('Contents/') for name in names):
                    raise ValueError
        except (ValueError, zipfile.BadZipFile):
            raise HTTPException(status_code=400, detail='올바른 HWPX 파일인지 확인해 주세요.')
    if suffix == '.docx':
        try:
            with zipfile.ZipFile(io.BytesIO(data)) as archive:
                names = set(archive.namelist())
                if '[Content_Types].xml' not in names or 'word/document.xml' not in names:
                    raise ValueError
        except (ValueError, zipfile.BadZipFile):
            raise HTTPException(status_code=400, detail='올바른 DOCX 파일인지 확인해 주세요.')
    if suffix in ('.jpg', '.jpeg') and not data.startswith(b'\xff\xd8\xff'):
        raise HTTPException(status_code=400, detail='올바른 JPG 파일인지 확인해 주세요.')
    if suffix == '.png' and not data.startswith(b'\x89PNG\r\n\x1a\n'):
        raise HTTPException(status_code=400, detail='올바른 PNG 파일인지 확인해 주세요.')
    if suffix in ('.html', '.htm'):
        html_source = _decode_text_upload(data, 'HTML').lstrip().lower()
        if not re.search(r'<!doctype\s+html|<html(?:\s|>)|<body(?:\s|>)', html_source):
            raise HTTPException(status_code=400, detail='올바른 HTML 파일인지 확인해 주세요.')


def _validate_exam_analysis_upload(original: Optional[UploadFile]) -> tuple[str, str, bytes, str, str]:
    if not original or not original.filename:
        raise HTTPException(status_code=400, detail='기출 분석 파일을 올려 주세요.')
    suffix = Path(original.filename).suffix.lower()
    if suffix not in _EXAM_ANALYSIS_EXTENSIONS:
        raise HTTPException(status_code=400, detail='기출 분석은 HTML, PDF, HWPX, DOCX 파일만 지원합니다.')
    data = original.file.read()
    if not data or len(data) > _EXAM_ANALYSIS_MAX_BYTES:
        raise HTTPException(status_code=400, detail='기출 분석은 150MB 이하의 파일이어야 합니다.')
    _check_upload_signature(suffix, data)
    body_text, body_format = _extract_uploaded_body(suffix, data, label='기출 분석')
    return original.filename[:255], original.content_type or 'application/octet-stream', data, body_text, body_format


def _validate_ai_work_log_upload(original: Optional[UploadFile]) -> tuple[str, str, bytes, str, str]:
    if not original or not original.filename:
        raise HTTPException(status_code=400, detail='AI 작업기록 파일을 올려 주세요.')
    suffix = Path(original.filename).suffix.lower()
    if suffix not in _AI_WORK_LOG_EXTENSIONS:
        raise HTTPException(status_code=400, detail='AI 작업기록은 MD, MARKDOWN, TXT, HTML 파일만 지원합니다.')
    data = original.file.read()
    if not data or len(data) > _AI_WORK_LOG_MAX_BYTES:
        raise HTTPException(status_code=400, detail='AI 작업기록은 10MB 이하의 파일이어야 합니다.')
    body_text, body_format = _extract_uploaded_body(suffix, data, label='AI 작업기록')
    if not body_text.strip():
        raise HTTPException(status_code=400, detail='AI 작업기록 파일에 본문이 없습니다.')
    return original.filename[:255], original.content_type or 'text/plain', data, body_text, body_format


@app.post('/api/exam-materials', status_code=201)
def create_exam_material(core_type: Literal['school_print', 'student_wrong_note'] = Form(...),
                         school: str = Form(...), grade: str = Form(...), year: int = Form(...),
                         semester: str = Form(...), exam: str = Form(...), title: str = Form(''),
                         student_id: Optional[int] = Form(None), original: Optional[UploadFile] = File(None),
                         json_file: Optional[UploadFile] = File(None), json_text: str = Form(''),
                         html_text: str = Form(''), material_type: str = Form(''),
                         subject: Annotated[str, Form(min_length=1, max_length=80)] = '영어'):
    # html_text와 마찬가지로, 이 엔드포인트를 파이썬에서 직접 호출할 때는 material_type 인자가
    # 생략돼 Form 기본값 객체가 그대로 들어올 수 있다 — str이 아니면 미지정으로 취급한다.
    raw_material_type = material_type if isinstance(material_type, str) else ''
    normalized_material_type = raw_material_type.strip().upper() or ('SCHOOL_PRINT' if core_type == 'school_print' else 'STUDENT_WRONG_NOTE')
    if normalized_material_type not in ('SCHOOL_PRINT', 'STUDENT_WRONG_NOTE', 'PAST_EXAM', 'AI_WORK_LOG', 'EXAM_ANALYSIS'):
        raise HTTPException(status_code=400, detail='지원하지 않는 자료 유형입니다.')
    if normalized_material_type in ('PAST_EXAM', 'AI_WORK_LOG', 'EXAM_ANALYSIS') and core_type != 'school_print':
        raise HTTPException(status_code=400, detail='실제 기출·AI 작업기록·기출 분석은 학교 자료로만 등록할 수 있습니다.')
    if core_type == 'student_wrong_note' and student_id is None:
        raise HTTPException(status_code=400, detail='학생을 선택해 주세요.')
    has_original = bool(original and original.filename)
    if core_type == 'student_wrong_note' and not has_original:
        raise HTTPException(status_code=400, detail='원본 파일을 올려 주세요.')
    # PAST_EXAM/AI_WORK_LOG/EXAM_ANALYSIS는 붙여넣은 html_text 폼값을 쓰지 않는다 — 본문은 업로드 원본에서 추출한다.
    canonical_html = html_text.strip() if normalized_material_type == 'SCHOOL_PRINT' and isinstance(html_text, str) else ''
    if normalized_material_type == 'SCHOOL_PRINT' and not has_original and not canonical_html:
        raise HTTPException(status_code=400, detail='PDF·HTML 등 자료 파일을 선택하거나 HTML을 붙여넣어 주세요.')
    original_name, original_type, original_bytes = '', 'application/octet-stream', b''
    body_text, body_format = '', ''
    if normalized_material_type == 'PAST_EXAM':
        original_name, original_type, original_bytes, body_text, body_format = _validate_past_exam_upload(original)
    elif normalized_material_type == 'AI_WORK_LOG':
        original_name, original_type, original_bytes, body_text, body_format = _validate_ai_work_log_upload(original)
    elif normalized_material_type == 'EXAM_ANALYSIS':
        original_name, original_type, original_bytes, body_text, body_format = _validate_exam_analysis_upload(original)
    elif has_original and normalized_material_type == 'SCHOOL_PRINT':
        if Path(original.filename).suffix.lower() not in {'.html', '.htm', '.pdf', '.hwpx', '.docx', '.jpg', '.jpeg', '.png'}:
            raise HTTPException(status_code=400, detail='학습자료는 HTML·PDF·HWPX·DOCX·JPG·PNG 파일만 지원합니다.')
        original_name, original_type, original_bytes, body_text, body_format = _validate_past_exam_upload(original)
    elif has_original:
        original_bytes = original.file.read()
        if not original_bytes or len(original_bytes) > 30 * 1024 * 1024:
            raise HTTPException(status_code=400, detail='원본은 30MB 이하의 파일이어야 합니다.')
        original_name, original_type = original.filename[:255], original.content_type or 'application/octet-stream'
    canonical_json = _validate_json_upload(json_file, json_text, required=core_type == 'student_wrong_note')
    now = datetime.now().isoformat()
    with get_db() as conn:
        identity = wiki_workspace.current_identity()
        uploaded_by = identity.login_id if identity else ''
        cursor = conn.execute('''INSERT INTO exam_material_sets
            (subject, core_type, material_type, school, grade, year, semester, exam, student_id, title, original_name,
             original_type, original_blob, json_text, html_text, body_text, body_format, uploaded_by, created_at)
             VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (subject.strip(), core_type, normalized_material_type, school.strip(), grade.strip(), year, semester.strip(), exam.strip(), student_id,
             title.strip()[:150], original_name, original_type,
             original_bytes, canonical_json, canonical_html, body_text, body_format, uploaded_by, now))
        row = conn.execute('''SELECT m.id,m.subject,m.core_type,m.material_type,m.school,m.grade,m.year,m.semester,m.exam,m.student_id,
            s.name student_name,m.title,m.original_name,m.original_type,m.html_text,m.body_format,
            (CASE WHEN m.body_text <> '' THEN 1 ELSE 0 END) AS has_body,m.uploaded_by,m.created_at
            FROM exam_material_sets m LEFT JOIN students s ON s.id=m.student_id WHERE m.id=?''', (cursor.lastrowid,)).fetchone()
        return dict(row)


@app.get('/api/exam-materials')
def list_exam_materials(school: str, grade: str, year: int, semester: str, exam: str,
                        material_type: str = '', all_years: bool = False, subject: str = '영어'):
    with get_db() as conn:
        query = '''SELECT m.id,m.subject,m.core_type,m.material_type,m.school,m.grade,m.year,m.semester,m.exam,m.student_id,
            s.name student_name,m.title,m.original_name,m.original_type,m.uploaded_by,m.created_at,m.body_format,
            (CASE WHEN m.html_text <> '' THEN 1 ELSE 0 END) AS has_html,
            (CASE WHEN m.body_text <> '' THEN 1 ELSE 0 END) AS has_body
            FROM exam_material_sets m LEFT JOIN students s ON s.id=m.student_id
            WHERE m.subject=? AND m.school=? AND m.grade=? AND m.semester=? AND m.exam=?'''
        values = [subject, school, grade, semester, exam]
        if not all_years:
            query += ' AND m.year=?'; values.append(year)
        if material_type:
            query += ' AND m.material_type=?'; values.append(material_type.strip().upper())
        query += ' ORDER BY m.year DESC,m.id DESC'
        rows = conn.execute(query, values).fetchall()
        return [dict(row) for row in rows]


@app.get('/api/exam-materials/{material_id}/original')
def open_exam_material_original(material_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT original_blob,original_type,original_name FROM exam_material_sets WHERE id=?', (material_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        safe_name = re.sub(r'[^0-9A-Za-z._-]', '_', row['original_name'])
        # 사용자 HTML을 같은 origin에서 inline 실행하지 않는다. HTML은 원본 그대로 보존하되
        # attachment로만 내려주고, PDF/이미지는 기존처럼 브라우저에서 열 수 있게 유지한다.
        disposition = 'attachment' if Path(row['original_name']).suffix.lower() in ('.html', '.htm') else 'inline'
        return Response(row['original_blob'], media_type=row['original_type'], headers={'Content-Disposition': f'{disposition}; filename="{safe_name}"'})


@app.get('/api/exam-materials/{material_id}/json')
def open_exam_material_json(material_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT json_text FROM exam_material_sets WHERE id=?', (material_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        return Response(row['json_text'], media_type='application/json; charset=utf-8')


@app.get('/api/exam-materials/{material_id}/html')
def open_exam_material_html(material_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT html_text FROM exam_material_sets WHERE id=?', (material_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        return Response(row['html_text'] or '', media_type='text/html; charset=utf-8')


@app.get('/api/exam-materials/{material_id}/body')
def open_exam_material_body(material_id: int):
    """PAST_EXAM(HTML/MD)·AI_WORK_LOG(MD/TXT/HTML)에서 추출한 본문. HTML은 업로드 시 script/style/
    편집 UI를 제거하고 시맨틱 본문만 남긴 정제본이며(원본 파일은 /original 로 그대로 보존), MCP Context가
    담는 body_text와 같다(단 Context budget 축약 전 전체). HTML은 attachment로만 내려 inline 실행을 막는다."""
    with get_db() as conn:
        row = conn.execute('SELECT body_text, body_format FROM exam_material_sets WHERE id=?', (material_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        if row['body_format'] == 'html':
            return Response(row['body_text'] or '', media_type='text/html; charset=utf-8',
                            headers={'Content-Disposition': 'attachment; filename="past-exam-body.html"'})
        return Response(row['body_text'] or '', media_type='text/plain; charset=utf-8')


@app.delete('/api/exam-materials/{material_id}', status_code=204)
def delete_exam_material(material_id: int):
    """자료 1건 삭제. get_db()가 이미 현재 workspace의 DB로 라우팅되므로 다른 workspace 자료는
    애초에 이 id로 조회되지 않는다(다른 학교/학년/시험 자료도 UI가 현재 Context만 노출한다)."""
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM exam_material_sets WHERE id=?', (material_id,)).fetchone():
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        conn.execute('DELETE FROM exam_material_sets WHERE id=?', (material_id,))
    return Response(status_code=204)


class MaterialTitleRequest(BaseModel):
    title: str


@app.patch('/api/exam-materials/{material_id}/title')
def rename_exam_material_title(material_id: int, payload: MaterialTitleRequest):
    """자료 1건의 제목만 바꾼다(원본·본문·JSON은 그대로). 학교명이 바뀐 뒤 제목에 남은 옛 이름을 고칠 때 쓴다."""
    title = payload.title.strip()
    if not title:
        raise HTTPException(status_code=400, detail='새 제목을 입력해 주세요.')
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM exam_material_sets WHERE id=?', (material_id,)).fetchone():
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        conn.execute('UPDATE exam_material_sets SET title=? WHERE id=?', (title, material_id))
    return {'id': material_id, 'title': title}


# ---- IMAGE PAST_EXAM 본문 추출 -----------------------------------------------------
# JPG/JPEG/PNG 기출은 _extract_uploaded_body가 본문을 만들지 않으므로(원본만 보관),
# 명시적 admin reprocess에서만 1회 vision 추출→저장→이후 Context/MCP 재사용 원칙으로
# 처리한다. 업로드 시점 동기 vision은 timeout/latency/비용/실패 처리상 하지 않는다.
# 기존 자산을 재사용한다: ai_router.generate_multimodal(OpenRouter image_url),
# _sanitize_exam_html(동일 정제 계약), _handle_gemini_error(동일 에러 계약).
# 정제기가 class 속성을 제거하므로 밑줄/빈칸/판독불가 표시는 정제 후에도 남는
# 텍스트+allowlist 태그(u, table, section, h2, p, li, strong)로만 표현하도록 지시한다.
_IMAGE_PAST_EXAM_SUFFIXES = ('.jpg', '.jpeg', '.png')
_IMAGE_PAST_EXAM_MAX_BYTES = 10 * 1024 * 1024
_IMAGE_EXAM_SYSTEM = (
    '영어 내신 기출시험지 이미지 1페이지를 구조화 HTML로 옮기는 추출기다. '
    '이미지에 보이는 문제 번호, 발문, 지문, 선택지(①②③④⑤), 보기 박스, (A)/(B)/(C), '
    '빈칸(____ 또는 [빈칸] 텍스트로 표기), 밑줄 범위(<u> 태그로 표시), 서답형 조건과 배점, '
    '공통지문과 관련 문항의 연결을 빠짐없이 보존한다. '
    '문항별로 <section><h2>[문항 N] (배점 M점)</h2>...' 
    '형태로 구분하고 공통지문은 별도 <section>으로 먼저 둔다. '
    '내용을 창작·요약·변형·누락하지 않고, 판독이 불가능한 곳은 [판독 필요] 텍스트를 남긴다. '
    'script/style/이미지 삽입/background는 금지한다. semantic HTML 본문만 반환한다.'
)


def _image_past_exam_data_url(blob: bytes) -> str:
    """magic bytes로 JPEG/PNG를 구분해 data URL을 만든다. 확장자만 믿지 않는다."""
    if blob.startswith(b'\xff\xd8\xff'):
        mime = 'image/jpeg'
    elif blob.startswith(b'\x89PNG\r\n\x1a\n'):
        mime = 'image/png'
    else:
        raise HTTPException(status_code=400, detail='올바른 JPG/PNG 파일인지 확인해 주세요.')
    return 'data:' + mime + ';base64,' + base64.b64encode(blob).decode('ascii')


def _extract_image_past_exam_body(blob: bytes, source_name: str) -> tuple[str, str]:
    """IMAGE PAST_EXAM 1회 추출. 성공 시 (정제 HTML, 'html'), 실패 시 예외(DB 불변)."""
    if len(blob) > _IMAGE_PAST_EXAM_MAX_BYTES:
        raise HTTPException(status_code=400, detail='이미지 기출 원본은 10MB 이하의 파일이어야 합니다.')
    data_url = _image_past_exam_data_url(blob)
    content = [
        {'type': 'text', 'text': f'SOURCE FILE: {source_name}\n위 시험지 이미지 1페이지를 구조화 HTML로 추출하라.'},
        {'type': 'image_url', 'image_url': {'url': data_url}},
    ]
    try:
        ai = ai_router.generate_multimodal(ai_router.QWEN_MODEL, _IMAGE_EXAM_SYSTEM, content)
    except Exception as exc:
        _handle_gemini_error(exc)
    html_text = re.sub(r'^\s*```(?:html)?|```\s*$', '', (ai.text or '').strip(), flags=re.I)
    cleaned = _sanitize_exam_html(html_text)
    if not cleaned.strip():
        raise HTTPException(status_code=400, detail='기출시험지 이미지에서 시험 본문을 찾지 못했습니다.')
    return cleaned, 'html'


@app.post('/api/exam-materials/{material_id}/reprocess-body')
def reprocess_exam_material_body(material_id: int, request: Request):
    """Legacy PAST_EXAM 본문 복구(admin 전용). body_text/body_format 저장 계약이 생기기 전에
    등록된 기출 row의 original_blob을 읽어 현재 업로드와 동일한 extraction/sanitizer로 본문을
    다시 생성한다. HTML/MD는 _extract_uploaded_body, IMAGE(JPG/JPEG/PNG)는
    _extract_image_past_exam_body(기존 generate_multimodal 재사용, 1회 추출→저장→재사용)를
    사용한다. UPDATE 대상은 body_text/body_format 두 컬럼뿐이며 id·original_blob을 포함한
    나머지 필드는 건드리지 않는다. extraction 실패 시 기존 body를 훼손하지 않고 그대로 둔다
    (UPDATE는 검증된 본문이 확보된 뒤에만 실행되며, 예외 시 connection이 rollback된다)."""
    _require_workspace_admin(request)
    with get_db() as conn:
        row = conn.execute(
            'SELECT id, material_type, original_name, original_blob FROM exam_material_sets WHERE id=?',
            (material_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        if (row['material_type'] or '').upper() != 'PAST_EXAM':
            raise HTTPException(status_code=400, detail='실제 기출(PAST_EXAM) 자료만 본문을 다시 생성할 수 있습니다.')
        blob = bytes(row['original_blob']) if row['original_blob'] else b''
        if not blob:
            raise HTTPException(status_code=400, detail='원본 파일이 없어 본문을 다시 생성할 수 없습니다.')
        suffix = Path(row['original_name'] or '').suffix.lower()
        if suffix in _IMAGE_PAST_EXAM_SUFFIXES:
            body_text, body_format = _extract_image_past_exam_body(blob, row['original_name'] or '')
        else:
            if suffix in ('.html', '.htm'):
                html_source = _decode_text_upload(blob, 'HTML').lstrip().lower()
                if not re.search(r'<!doctype\s+html|<html(?:\s|>)|<body(?:\s|>)', html_source):
                    raise HTTPException(status_code=400, detail='올바른 HTML 파일인지 확인해 주세요.')
            body_text, body_format = _extract_uploaded_body(suffix, blob, label='기출시험지')
        if not (body_text or '').strip():
            raise HTTPException(status_code=400, detail='기출시험지 원본에서 본문을 추출할 수 없습니다.')
        conn.execute('UPDATE exam_material_sets SET body_text=?, body_format=? WHERE id=?',
                     (body_text, body_format, material_id))
        updated = conn.execute(
            '''SELECT m.id, m.material_type, m.body_format,
                (CASE WHEN m.body_text <> '' THEN 1 ELSE 0 END) AS has_body,
                length(m.body_text) AS body_chars
                FROM exam_material_sets m WHERE m.id=?''', (material_id,)).fetchone()
        return dict(updated)


# ==================================================================================
# 교과서 DB — 원본 파일 + 추출 HTML을 서버에 영구 저장한다(예전 브라우저 전용 저장 구조의 소실 대체).
# 학교 프린트(exam_material_sets)와 같은 원본 blob 방식이며, 부분 추출을 page_total/page_extracted로
# 숨기지 않고 그대로 노출한다.
# ==================================================================================

_TEXTBOOK_MAX_BYTES = 60 * 1024 * 1024
_TEXTBOOK_LIBRARY_TAGS = {
    f'내신위키:{subject}:{kind}'
    for subject in ('영어', '수학')
    for kind in ('교과서 원문', '모의고사 원본')
} | {'내신위키:수학:단원별 문제'}
_TEXTBOOK_ENGLISH_MOCK_TAG = '내신위키:영어:모의고사 원본'
_TEXTBOOK_LIBRARY_EXTENSIONS = {'.html', '.htm', '.pdf', '.hwp', '.hwpx', '.doc', '.docx'}
_TEXTBOOK_MATERIAL_FIELDS = '''id, grade, publisher, lesson, title, tags, author, original_name, original_type,
    page_total, page_extracted, created_at, updated_at,
    (CASE WHEN content_html <> '' THEN 1 ELSE 0 END) AS has_content'''


def _check_listening_mp3(data: bytes) -> None:
    offset = 0
    if data.startswith(b'ID3'):
        if len(data) < 10 or data[3] not in (2, 3, 4) or any(byte & 0x80 for byte in data[6:10]):
            raise HTTPException(status_code=400, detail='올바른 MP3 파일인지 확인해 주세요.')
        offset = 10 + sum(byte << shift for byte, shift in zip(data[6:10], (21, 14, 7, 0)))
        if data[3] == 4 and data[5] & 0x10:
            offset += 10
    frame = data[offset:offset + 4]
    if (len(frame) != 4 or frame[0] != 0xFF or frame[1] & 0xE0 != 0xE0
            or frame[1] & 0x18 == 0x08 or frame[1] & 0x06 != 0x02
            or frame[2] & 0xF0 == 0xF0 or frame[2] & 0x0C == 0x0C):
        raise HTTPException(status_code=400, detail='올바른 MP3 파일인지 확인해 주세요.')


@app.post('/api/textbook-materials', status_code=201)
def create_textbook_material(grade: str = Form(''), publisher: str = Form(''), lesson: str = Form(''),
                             title: str = Form(''), tags: str = Form(''), author: str = Form(''),
                             page_total: int = Form(0), page_extracted: int = Form(0),
                             content_html: str = Form(''), file: UploadFile = File(...)):
    if not (file and file.filename):
        raise HTTPException(status_code=400, detail='원본 파일을 올려 주세요.')
    data = file.file.read(_TEXTBOOK_MAX_BYTES + 1)
    if not data:
        raise HTTPException(status_code=400, detail='빈 파일입니다.')
    if len(data) > _TEXTBOOK_MAX_BYTES:
        raise HTTPException(status_code=400, detail=f'원본은 {_TEXTBOOK_MAX_BYTES // (1024 * 1024)}MB 이하여야 합니다.')
    grade, publisher, lesson, tags = grade.strip(), publisher.strip(), lesson.strip(), tags.strip()
    library_original = tags.startswith('내신위키:')
    original_type = file.content_type or 'application/octet-stream'
    if library_original:
        if tags not in _TEXTBOOK_LIBRARY_TAGS or not re.fullmatch('[중고][1-3]', grade):
            raise HTTPException(status_code=400, detail='과목, 학년, 자료 종류를 확인해 주세요.')
        if not publisher or len(publisher) > 180 or not lesson or len(lesson) > 120:
            raise HTTPException(status_code=400, detail='교과서 또는 시험 이름과 단원 또는 시행 연도·월을 확인해 주세요.')
        suffix = Path(file.filename).suffix.lower()
        if suffix == '.mp3':
            if (tags != _TEXTBOOK_ENGLISH_MOCK_TAG or not re.fullmatch(r'고[1-3]', grade)
                    or not re.fullmatch(r'20(?:1[89]|2[0-6])년 (?:[1-9]|1[0-2])월', lesson)):
                raise HTTPException(status_code=400, detail='듣기 MP3는 2018~2026년 고등학교 영어 모의고사에 등록해 주세요.')
            _check_listening_mp3(data)
            original_type = 'audio/mpeg'
        elif suffix in _TEXTBOOK_LIBRARY_EXTENSIONS:
            _check_upload_signature(suffix, data)
        else:
            raise HTTPException(status_code=400, detail='HTML, PDF, HWP, HWPX, DOC, DOCX 또는 고등학교 영어 모의고사 MP3를 올려 주세요.')
        content_html, page_total, page_extracted = '', 0, 0
    now = datetime.now().isoformat()
    with get_db() as conn:
        if library_original:
            conn.execute('BEGIN IMMEDIATE')
            existing = conn.execute(
                f'''SELECT {_TEXTBOOK_MATERIAL_FIELDS} FROM textbook_materials
                    WHERE grade=? AND publisher=? AND lesson=? AND tags=? AND original_blob=?
                    ORDER BY id LIMIT 1''',
                (grade, publisher, lesson, tags, data)).fetchone()
            if existing:
                return dict(existing)
        cursor = conn.execute(
            '''INSERT INTO textbook_materials
               (grade, publisher, lesson, title, tags, author, original_name, original_type,
                original_blob, content_html, page_total, page_extracted, created_at, updated_at)
               VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (grade, publisher, lesson, title.strip()[:200], tags[:300],
             author.strip()[:100], file.filename[:255], original_type,
             data, content_html, max(0, page_total), max(0, page_extracted), now, now))
        return dict(conn.execute(
            f'SELECT {_TEXTBOOK_MATERIAL_FIELDS} FROM textbook_materials WHERE id=?',
            (cursor.lastrowid,)).fetchone())


@app.get('/api/textbook-materials')
def list_textbook_materials(grade: Optional[str] = None, publisher: Optional[str] = None, lesson: Optional[str] = None):
    clauses, values = ['1=1'], []
    for column, value in (('grade', grade), ('publisher', publisher), ('lesson', lesson)):
        if value is not None:
            clauses.append(f'{column}=?'); values.append(value)
    with get_db() as conn:
        rows = conn.execute(
            f'''SELECT {_TEXTBOOK_MATERIAL_FIELDS}
                FROM textbook_materials WHERE {' AND '.join(clauses)} ORDER BY id DESC''', values).fetchall()
        return [dict(row) for row in rows]


@app.get('/api/textbook-materials/{material_id}/original')
def open_textbook_material_original(material_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT original_blob, original_type, original_name FROM textbook_materials WHERE id=?', (material_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
    safe_name = re.sub(r'[^0-9A-Za-z._-]', '_', row['original_name']) or 'textbook'
    encoded_name = quote(row['original_name'], safe='')
    return Response(row['original_blob'], media_type=row['original_type'],
                    headers={'Content-Disposition': f'attachment; filename="{safe_name}"; filename*=UTF-8\'\'{encoded_name}'})


@app.get('/api/textbook-materials/{material_id}/content')
def open_textbook_material_content(material_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT content_html FROM textbook_materials WHERE id=?', (material_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
    return Response(row['content_html'] or '', media_type='text/html; charset=utf-8')


class TextbookContentUpdate(BaseModel):
    content_html: str = ''
    page_extracted: Optional[int] = None
    page_total: Optional[int] = None


@app.put('/api/textbook-materials/{material_id}/content')
def update_textbook_material_content(material_id: int, payload: TextbookContentUpdate):
    with get_db() as conn:
        row = conn.execute('SELECT page_total, page_extracted FROM textbook_materials WHERE id=?', (material_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        page_total = payload.page_total if payload.page_total is not None else row['page_total']
        page_extracted = payload.page_extracted if payload.page_extracted is not None else row['page_extracted']
        conn.execute('UPDATE textbook_materials SET content_html=?, page_total=?, page_extracted=?, updated_at=? WHERE id=?',
                     (payload.content_html, max(0, page_total), max(0, page_extracted), datetime.now().isoformat(), material_id))
    return {'ok': True}


@app.delete('/api/textbook-materials/{material_id}', status_code=204)
def delete_textbook_material(material_id: int):
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM textbook_materials WHERE id=?', (material_id,)).fetchone():
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        conn.execute('DELETE FROM textbook_questions WHERE textbook_material_id=?', (material_id,))
        conn.execute('DELETE FROM textbook_materials WHERE id=?', (material_id,))
    return Response(status_code=204)


# ==================================================================================
# 교과서 문항 DB — 교과서 PDF에서 문항 단위로 분리한 원천 Question. canonical_json 은 강사 문제
# (generated_questions)와 동일한 wiki-question-v1 이므로 QuestionCard / Chrome Workbench 를 그대로
# 재사용한다. 여기서는 원본 문항 저장/조회/수정/삭제만 한다 — AI 변형은 Chrome Workbench 한 곳뿐.
# ==================================================================================

def _project_textbook_question(canonical: dict) -> dict:
    """wiki-question-v1 canonical → textbook_questions 컬럼(호환 투영). canonical 이 source of truth."""
    c = canonical if isinstance(canonical, dict) else {}
    kind = str(c.get('kind') or 'mc')
    choices = c.get('choices') if isinstance(c.get('choices'), list) else []
    answer = c.get('answer') if isinstance(c.get('answer'), dict) else {}
    return {
        'q_kind': 'sa' if kind == 'sa' else 'mc',
        'question_type': str(c.get('question_type') or ('서답형' if kind == 'sa' else '객관식')),
        'stem': str((c.get('instruction') or {}).get('text') or ''),
        'source_text': str((c.get('passage') or {}).get('text') or ''),
        'options': [str(ch.get('text', '')) for ch in choices if isinstance(ch, dict)],
        'answer': [n for n in (answer.get('choice_numbers') or []) if isinstance(n, int)],
        'sample_answer': str(answer.get('sample_answer') or ''),
        'explanation': str((c.get('explanation') or {}).get('text') or ''),
        'score': int((c.get('scoring') or {}).get('score') or 0),
    }


def _textbook_question_row(row: sqlite3.Row) -> dict:
    item = dict(row)
    for jkey in ('options_json', 'answer_json'):
        try:
            item[jkey.replace('_json', '')] = json.loads(item.pop(jkey))
        except (TypeError, json.JSONDecodeError):
            item[jkey.replace('_json', '')] = []
    try:
        item['canonical'] = json.loads(item.pop('canonical_json') or '{}')
    except (TypeError, json.JSONDecodeError):
        item['canonical'] = {}
    # StoredQuestion(강사 문제 DB 응답) 호환 필드 — Chrome Workbench가 분기 없이 렌더/저장한다.
    item['source_kind'] = 'textbook'
    item['conditions'] = []
    item['accepted_answers'] = [item['sample_answer']] if item.get('sample_answer') else []
    item['grading_rule'] = item.get('explanation', '')
    item['answer_format'] = ''
    item['multi'] = 1 if len(item.get('answer') or []) > 1 else 0
    item['score'] = int((item.get('canonical', {}).get('scoring') or {}).get('score') or 0)
    item['school'] = ''
    item['exam'] = ''
    item['exam_title'] = ''
    item['favorite'] = 0
    item['mode'] = 'textbook'
    return item


class TextbookQuestionItem(BaseModel):
    page: int = 0
    question_number: str = ''
    extraction_status: Literal['ok', 'review', 'failed'] = 'review'
    question: dict


class TextbookQuestionsSave(BaseModel):
    replace: bool = False
    items: list[TextbookQuestionItem]


@app.post('/api/textbook-materials/{material_id}/questions', status_code=201)
def save_textbook_questions(material_id: int, payload: TextbookQuestionsSave):
    with get_db() as conn:
        material = conn.execute(
            'SELECT grade, publisher, lesson FROM textbook_materials WHERE id=?', (material_id,)).fetchone()
        if not material:
            raise HTTPException(status_code=404, detail='교과서 자료를 찾지 못했습니다.')
        now = datetime.now().isoformat()
        if payload.replace:
            conn.execute('DELETE FROM textbook_questions WHERE textbook_material_id=?', (material_id,))
        counts = {'ok': 0, 'review': 0, 'failed': 0}
        for item in payload.items:
            canonical = item.question if isinstance(item.question, dict) else {}
            is_v1 = canonical.get('schema_version') == 'wiki-question-v1'
            proj = _project_textbook_question(canonical if is_v1 else {})
            status = item.extraction_status
            if not proj['stem'].strip():
                status = 'failed'
            counts[status] += 1
            conn.execute(
                '''INSERT INTO textbook_questions
                   (textbook_material_id, grade, publisher, lesson, page, question_number, q_kind,
                    question_type, stem, source_text, options_json, answer_json, sample_answer,
                    explanation, schema_version, canonical_json, extraction_status, created_at, updated_at)
                   VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
                (material_id, material['grade'], material['publisher'], material['lesson'],
                 max(0, item.page), item.question_number.strip()[:20], proj['q_kind'], proj['question_type'],
                 proj['stem'], proj['source_text'], json.dumps(proj['options'], ensure_ascii=False),
                 json.dumps(proj['answer'], ensure_ascii=False), proj['sample_answer'], proj['explanation'],
                 'wiki-question-v1' if is_v1 else 'legacy', json.dumps(canonical if is_v1 else {}, ensure_ascii=False),
                 status, now, now))
        rows = conn.execute(
            'SELECT * FROM textbook_questions WHERE textbook_material_id=? ORDER BY page, id', (material_id,)).fetchall()
    return {'total': len(payload.items), **counts,
            'questions': [_textbook_question_row(r) for r in rows]}


@app.get('/api/textbook-materials/{material_id}/questions')
def list_textbook_material_questions(material_id: int):
    with get_db() as conn:
        rows = conn.execute(
            'SELECT * FROM textbook_questions WHERE textbook_material_id=? ORDER BY page, id', (material_id,)).fetchall()
    return [_textbook_question_row(r) for r in rows]


@app.get('/api/textbook-questions')
def search_textbook_questions(grade: Optional[str] = None, publisher: Optional[str] = None,
                              lesson: Optional[str] = None, question_type: Optional[str] = None,
                              status: Optional[str] = None, search: Optional[str] = None, limit: int = 300):
    clauses, values = ['1=1'], []
    for column, value in (('grade', grade), ('publisher', publisher), ('lesson', lesson),
                          ('question_type', question_type), ('extraction_status', status)):
        if value:
            clauses.append(f'{column}=?'); values.append(value)
    if search:
        clauses.append('(stem LIKE ? OR source_text LIKE ?)')
        values.extend([f'%{search}%', f'%{search}%'])
    values.append(max(1, min(limit, 1000)))
    with get_db() as conn:
        rows = conn.execute(
            f"SELECT * FROM textbook_questions WHERE {' AND '.join(clauses)} ORDER BY id DESC LIMIT ?", values).fetchall()
    return [_textbook_question_row(r) for r in rows]


@app.get('/api/textbook-questions/{question_id}')
def get_textbook_question(question_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT * FROM textbook_questions WHERE id=?', (question_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
    return _textbook_question_row(row)


class TextbookQuestionPatch(BaseModel):
    question: dict
    question_number: Optional[str] = None
    page: Optional[int] = None
    extraction_status: Optional[Literal['ok', 'review', 'failed']] = None


@app.patch('/api/textbook-questions/{question_id}')
def update_textbook_question(question_id: int, payload: TextbookQuestionPatch):
    with get_db() as conn:
        row = conn.execute('SELECT * FROM textbook_questions WHERE id=?', (question_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
        canonical = payload.question if isinstance(payload.question, dict) else {}
        is_v1 = canonical.get('schema_version') == 'wiki-question-v1'
        proj = _project_textbook_question(canonical if is_v1 else {})
        if not proj['stem'].strip():
            raise HTTPException(status_code=422, detail='발문을 입력해 주세요.')
        status = payload.extraction_status or row['extraction_status']
        conn.execute(
            '''UPDATE textbook_questions SET question_number=?, page=?, q_kind=?, question_type=?, stem=?,
               source_text=?, options_json=?, answer_json=?, sample_answer=?, explanation=?, schema_version=?,
               canonical_json=?, extraction_status=?, updated_at=? WHERE id=?''',
            (payload.question_number if payload.question_number is not None else row['question_number'],
             payload.page if payload.page is not None else row['page'],
             proj['q_kind'], proj['question_type'], proj['stem'], proj['source_text'],
             json.dumps(proj['options'], ensure_ascii=False), json.dumps(proj['answer'], ensure_ascii=False),
             proj['sample_answer'], proj['explanation'], 'wiki-question-v1' if is_v1 else 'legacy',
             json.dumps(canonical if is_v1 else {}, ensure_ascii=False), status, datetime.now().isoformat(), question_id))
    return get_textbook_question(question_id)


@app.delete('/api/textbook-questions/{question_id}', status_code=204)
def delete_textbook_question(question_id: int):
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM textbook_questions WHERE id=?', (question_id,)).fetchone():
            raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
        conn.execute('DELETE FROM textbook_questions WHERE id=?', (question_id,))
    return Response(status_code=204)


# ==================================================================================
# FINAL/직보 결과물 — 시험 Context별로 완성된 산출물을 저장·조회한다. 학교 프린트(exam_material_sets)와
# 같은 원본+HTML+JSON 3종 저장 방식을 그대로 따라 사용자가 이미 익숙한 방식을 재사용한다.
# 이번 작업에서 LLM이 FINAL을 자동 생성하지는 않는다 — 이 API는 저장·조회 자리만 마련한다.
# ==================================================================================

@app.post('/api/final-deliverables', status_code=201)
def create_final_deliverable(kind: Literal['final', 'jikbo'] = Form('final'),
                             school: str = Form(...), grade: str = Form(...), year: int = Form(...),
                             semester: str = Form(...), exam: str = Form(...), title: str = Form(''),
                             original: Optional[UploadFile] = File(None),
                             json_file: Optional[UploadFile] = File(None), json_text: str = Form(''),
                             html_text: str = Form(''), subject: Annotated[str, Form(min_length=1, max_length=80)] = '영어'):
    has_original = bool(original and original.filename)
    canonical_html = html_text.strip()
    if not has_original and not canonical_html:
        raise HTTPException(status_code=400, detail='결과 파일을 올리거나 HTML을 붙여넣어 주세요.')
    original_name, original_type, original_bytes = '', 'application/octet-stream', b''
    if has_original:
        original_bytes = original.file.read()
        if not original_bytes or len(original_bytes) > 30 * 1024 * 1024:
            raise HTTPException(status_code=400, detail='결과 파일은 30MB 이하여야 합니다.')
        original_name, original_type = original.filename[:255], original.content_type or 'application/octet-stream'
    canonical_json = _validate_json_upload(json_file, json_text, required=False)
    now = datetime.now().isoformat()
    with get_db() as conn:
        cursor = conn.execute('''INSERT INTO final_deliverables
            (subject, kind, school, grade, year, semester, exam, title, original_name, original_type,
             original_blob, html_text, json_text, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (subject.strip(), kind, school.strip(), grade.strip(), year, semester.strip(), exam.strip(),
             title.strip()[:150], original_name, original_type, original_bytes, canonical_html, canonical_json, now))
        row = conn.execute('''SELECT id,subject,kind,school,grade,year,semester,exam,title,original_name,created_at,
            (CASE WHEN html_text <> '' THEN 1 ELSE 0 END) AS has_html
            FROM final_deliverables WHERE id=?''', (cursor.lastrowid,)).fetchone()
        return dict(row)


@app.get('/api/final-deliverables')
def list_final_deliverables(school: str, grade: str, year: int, semester: str, exam: str, kind: Optional[str] = None, subject: str = '영어'):
    with get_db() as conn:
        query = '''SELECT id,subject,kind,school,grade,year,semester,exam,title,original_name,created_at,
            (CASE WHEN html_text <> '' THEN 1 ELSE 0 END) AS has_html
            FROM final_deliverables WHERE subject=? AND school=? AND grade=? AND year=? AND semester=? AND exam=?'''
        values: list = [subject, school, grade, year, semester, exam]
        if kind:
            query += ' AND kind=?'
            values.append(kind)
        query += ' ORDER BY id DESC'
        rows = conn.execute(query, values).fetchall()
        return [dict(row) for row in rows]


@app.get('/api/material-contexts')
def list_material_contexts():
    """자료가 올라와 있는 시험 Context(학교/학년/연도/학기/시험) 목록과 종류별 건수.

    F2R 수업 준비 자료실·제작 공장이 "어느 시험에 기출·학교 프린트·완성본이 있는지"를 한 번에 보려고 쓴다.
    본문·원본·학생 정보는 싣지 않고 건수만 돌려준다. 학생 오답(student_wrong_note)은 세지 않는다.
    """
    contexts: dict[tuple, dict] = {}

    def bucket(row):
        key = (row['school'], row['grade'], row['year'], row['semester'], row['exam'], row['subject'])
        if key not in contexts:
            contexts[key] = {'school': row['school'], 'grade': row['grade'], 'year': row['year'],
                             'semester': row['semester'], 'exam': row['exam'], 'subject': row['subject'], 'past_exam': 0, 'exam_analysis': 0,
                             'school_print': 0, 'ai_work_log': 0, 'final': 0, 'weekly': 0, 'updated_at': ''}
        return contexts[key]

    with get_db() as conn:
        for row in conn.execute("""SELECT school,grade,year,semester,exam,subject,UPPER(material_type) AS t,COUNT(*) AS n,
                MAX(created_at) AS at FROM exam_material_sets WHERE core_type='school_print'
                GROUP BY school,grade,year,semester,exam,subject,UPPER(material_type)""").fetchall():
            item = bucket(row)
            field = {'PAST_EXAM': 'past_exam', 'EXAM_ANALYSIS': 'exam_analysis', 'AI_WORK_LOG': 'ai_work_log'}.get(row['t'], 'school_print')
            item[field] += row['n']
            item['updated_at'] = max(item['updated_at'], row['at'] or '')
        for row in conn.execute("""SELECT school,grade,year,semester,exam,subject,COUNT(*) AS n,MAX(created_at) AS at
                FROM final_deliverables GROUP BY school,grade,year,semester,exam,subject""").fetchall():
            item = bucket(row)
            item['final'] += row['n']
            item['updated_at'] = max(item['updated_at'], row['at'] or '')
        for row in conn.execute("""SELECT school,grade,year,semester,exam,subject,COUNT(*) AS n,MAX(updated_at) AS at
                FROM weekly_exam_sets WHERE """ + weekly_exam.VISIBLE_STATUS_SQL + """
                GROUP BY school,grade,year,semester,exam,subject""").fetchall():
            item = bucket(row)
            item['weekly'] += row['n']
            item['updated_at'] = max(item['updated_at'], row['at'] or '')
    return sorted(contexts.values(), key=lambda c: (c['school'], c['grade'], -int(c['year'] or 0), c['semester'], c['exam']))


@app.get('/api/live-material-candidates')
def list_live_material_candidates(year: int, semester: str, exam: str):
    """현재 signed tutor workspace에서 campaign exact scope의 공개 후보 metadata만 반환한다.

    school/grade는 요청 권한이 아니라 upstream metadata다. 원본 파일명/blob/storage locator와
    student_id는 선택하지 않으며, HTML이 있는 school_print/final만 eligible하다.
    """
    with get_db() as conn:
        school_prints = conn.execute('''SELECT id,school,grade,year,semester,exam,created_at
            FROM exam_material_sets
            WHERE year=? AND semester=? AND exam=? AND core_type='school_print'
              AND html_text IS NOT NULL AND TRIM(html_text) <> ''
            ORDER BY id DESC''', (year, semester, exam)).fetchall()
        finals = conn.execute('''SELECT id,school,grade,year,semester,exam,created_at
            FROM final_deliverables
            WHERE year=? AND semester=? AND exam=? AND kind='final'
              AND html_text IS NOT NULL AND TRIM(html_text) <> ''
            ORDER BY id DESC''', (year, semester, exam)).fetchall()

    result = []
    for source_kind, rows in (('school-print', school_prints), ('final', finals)):
        for row in rows:
            result.append({
                'sourceKind': source_kind,
                'sourceId': row['id'],
                'school': row['school'],
                'grade': row['grade'],
                'year': row['year'],
                'semester': row['semester'],
                'exam': row['exam'],
                'createdAt': row['created_at'],
                'hasHtml': True,
            })
    return result


@app.get('/api/live-update-metadata')
def list_live_update_metadata(year: int, semester: str, exam: str):
    """Signed workspace source -> public-safe activity candidates. No body, ID, filename or locator."""
    with get_db() as conn:
        materials = conn.execute("""SELECT school,grade,year,semester,exam,material_type,created_at
            FROM exam_material_sets WHERE year=? AND semester=? AND exam=?
              AND core_type='school_print' ORDER BY created_at DESC""",
            (year, semester, exam)).fetchall()
        exams = conn.execute("""SELECT school,grade,year,semester,exam,round,set_type,
              question_count,updated_at FROM weekly_exam_sets
            WHERE year=? AND semester=? AND exam=? AND round > 0 AND """ + weekly_exam.VISIBLE_STATUS_SQL + """
            ORDER BY updated_at DESC""", (year, semester, exam)).fetchall()
    updates = []
    for row in materials:
        material_type = (row['material_type'] or '').upper()
        if material_type in ('PAST_EXAM', 'EXAM_ANALYSIS'):
            kind, label = 'PAST_EXAM', '기출·출제패턴 분석 업데이트'
        elif material_type == 'AI_WORK_LOG':
            kind, label = 'PRODUCTION_LOG', '제작·검수 기록 업데이트'
        elif 'NOTE' in material_type or 'HANDWRIT' in material_type:
            kind, label = 'SCHOOL_NOTE', '학교 필기·시험범위 업데이트'
        else:
            kind, label = 'SCHOOL_MATERIAL', '학교 학습자료 업데이트'
        updates.append({
            'school': row['school'], 'grade': row['grade'], 'year': row['year'],
            'semester': row['semester'], 'examType': row['exam'], 'kind': kind,
            'label': label, 'updatedAt': row['created_at'],
        })
    for row in exams:
        updates.append({
            'school': row['school'], 'grade': row['grade'], 'year': row['year'],
            'semester': row['semester'], 'examType': row['exam'], 'kind': 'WEEKLY_EXAM',
            'label': f"{row['round']}회 · {row['set_type']} 세트 · {row['question_count']}문항 제작 완료",
            'round': row['round'], 'setType': row['set_type'],
            'questionCount': row['question_count'], 'updatedAt': row['updated_at'],
        })
    return sorted(updates, key=lambda item: item['updatedAt'] or '', reverse=True)[:100]


@app.get('/api/final-deliverables/{deliverable_id}/original')
def open_final_deliverable_original(deliverable_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT original_blob,original_type,original_name FROM final_deliverables WHERE id=?', (deliverable_id,)).fetchone()
        if not row or not row['original_name']: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        safe_name = re.sub(r'[^0-9A-Za-z._-]', '_', row['original_name'])
        return Response(row['original_blob'], media_type=row['original_type'], headers={'Content-Disposition': f'inline; filename="{safe_name}"'})


@app.delete('/api/final-deliverables/{deliverable_id}', status_code=204)
def delete_final_deliverable(deliverable_id: int):
    """FINAL·직보 완성본 1건 삭제(원장 지시 2026-11-24). 기출·학교 프린트 삭제(exam-materials)와 같이 행을 지운다(되돌릴 수 없음).
    get_db()가 현재 workspace DB로 라우팅되므로 다른 workspace 자료는 이 id로 조회되지 않는다."""
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM final_deliverables WHERE id=?', (deliverable_id,)).fetchone():
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        conn.execute('DELETE FROM final_deliverables WHERE id=?', (deliverable_id,))
    return Response(status_code=204)


@app.get('/api/final-deliverables/{deliverable_id}/html')
def open_final_deliverable_html(deliverable_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT html_text FROM final_deliverables WHERE id=?', (deliverable_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        return Response(row['html_text'] or '', media_type='text/html; charset=utf-8')


@app.get('/api/final-deliverables/{deliverable_id}/json')
def open_final_deliverable_json(deliverable_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT json_text FROM final_deliverables WHERE id=?', (deliverable_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        return Response(row['json_text'], media_type='application/json; charset=utf-8')


@app.post('/api/hit-report-deliverables', status_code=201)
def create_hit_report_deliverable(school: str = Form(...), grade: str = Form(...), year: int = Form(...),
                                  semester: str = Form(...), exam: str = Form(...), title: str = Form(''),
                                  original: Optional[UploadFile] = File(None),
                                  json_file: Optional[UploadFile] = File(None), json_text: str = Form(''),
                                  html_text: str = Form(''), subject: Annotated[str, Form(min_length=1, max_length=80)] = '영어'):
    """적중률 리포트 1건 저장(원장 지시 2026-12-15). FINAL 완성본 저장과 같은 원본+HTML+JSON 방식이다."""
    has_original = bool(original and original.filename)
    canonical_html = html_text.strip()
    if not has_original and not canonical_html:
        raise HTTPException(status_code=400, detail='리포트 파일을 올리거나 HTML을 붙여넣어 주세요.')
    original_name, original_type, original_bytes = '', 'application/octet-stream', b''
    if has_original:
        original_bytes = original.file.read()
        if not original_bytes or len(original_bytes) > 30 * 1024 * 1024:
            raise HTTPException(status_code=400, detail='리포트 파일은 30MB 이하여야 합니다.')
        original_name, original_type = original.filename[:255], original.content_type or 'application/octet-stream'
    canonical_json = _validate_json_upload(json_file, json_text, required=False)
    now = datetime.now().isoformat()
    with get_db() as conn:
        cursor = conn.execute('''INSERT INTO hit_report_deliverables
            (subject, school, grade, year, semester, exam, title, original_name, original_type,
             original_blob, html_text, json_text, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (subject.strip(), school.strip(), grade.strip(), year, semester.strip(), exam.strip(),
             title.strip()[:150], original_name, original_type, original_bytes, canonical_html, canonical_json, now))
        row = conn.execute('''SELECT id,subject,school,grade,year,semester,exam,title,original_name,created_at,
            (CASE WHEN html_text <> '' THEN 1 ELSE 0 END) AS has_html
            FROM hit_report_deliverables WHERE id=?''', (cursor.lastrowid,)).fetchone()
        return dict(row)


@app.get('/api/hit-report-deliverables')
def list_hit_report_deliverables(school: str, grade: str, year: int, semester: str, exam: str, subject: str = '영어'):
    with get_db() as conn:
        rows = conn.execute('''SELECT id,subject,school,grade,year,semester,exam,title,original_name,created_at,
            (CASE WHEN html_text <> '' THEN 1 ELSE 0 END) AS has_html
            FROM hit_report_deliverables WHERE subject=? AND school=? AND grade=? AND year=? AND semester=? AND exam=?
            ORDER BY id DESC''', (subject, school, grade, year, semester, exam)).fetchall()
        return [dict(row) for row in rows]


@app.get('/api/hit-report-deliverables/{report_id}/html')
def open_hit_report_html(report_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT html_text FROM hit_report_deliverables WHERE id=?', (report_id,)).fetchone()
        if not row: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        return Response(row['html_text'] or '', media_type='text/html; charset=utf-8')


@app.get('/api/hit-report-deliverables/{report_id}/original')
def open_hit_report_original(report_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT original_blob,original_type,original_name FROM hit_report_deliverables WHERE id=?', (report_id,)).fetchone()
        if not row or not row['original_name']: raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        safe_name = re.sub(r'[^0-9A-Za-z._-]', '_', row['original_name'])
        return Response(row['original_blob'], media_type=row['original_type'], headers={'Content-Disposition': f'inline; filename="{safe_name}"'})


@app.delete('/api/hit-report-deliverables/{report_id}', status_code=204)
def delete_hit_report_deliverable(report_id: int):
    """적중률 리포트 1건 삭제. FINAL 완성본 삭제와 같이 행을 지운다(되돌릴 수 없음)."""
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM hit_report_deliverables WHERE id=?', (report_id,)).fetchone():
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        conn.execute('DELETE FROM hit_report_deliverables WHERE id=?', (report_id,))
    return Response(status_code=204)


# ==================================================================================
# Digital Twin — HTML 업로드 기반 (AI 분석/Digital Twin 자동 생성 기능은 완전히 삭제됨)
# ==================================================================================

def sanitize_profile_text(value: object) -> str:
    if not isinstance(value, str):
        return ''
    cleaned = re.sub(r'<style[\s\S]*?</style>|<script[\s\S]*?</script>', ' ', value, flags=re.IGNORECASE)
    cleaned = re.sub(r':root\s*\{[^}]*\}|--[\w-]+\s*:[^;{}]+;?', ' ', cleaned, flags=re.IGNORECASE)
    cleaned = re.sub(r'<[^>]*>', ' ', cleaned)
    cleaned = re.sub(r'\s+', ' ', cleaned).strip()
    if re.search(r'(^|\s)(:root|--[\w-]+|\.\w+\s*\{|@media|display\s*:|color\s*:|background\s*:|학교명 미확인)', cleaned, re.IGNORECASE):
        return ''
    return cleaned


def sanitize_profile_data(data: dict) -> dict:
    cleaned = dict(data)
    cleaned['school'] = sanitize_profile_text(cleaned.get('school')) or '업로드 자료'
    for key in ('grade', 'exam', 'dna', 'description', 'difficulty', 'updatedAt', 'choiceStyle', 'writingStyle'):
        cleaned[key] = sanitize_profile_text(cleaned.get(key))
    cleaned['rules'] = [sanitize_profile_text(rule) for rule in cleaned.get('rules', []) if sanitize_profile_text(rule)]
    cleaned['trapPatterns'] = [sanitize_profile_text(rule) for rule in cleaned.get('trapPatterns', []) if sanitize_profile_text(rule)]
    cleaned['types'] = [
        {**item, 'name': sanitize_profile_text(item.get('name')), 'description': sanitize_profile_text(item.get('description')), 'ratio': sanitize_profile_text(item.get('ratio')), 'difficulty': sanitize_profile_text(item.get('difficulty'))}
        for item in cleaned.get('types', []) if isinstance(item, dict) and sanitize_profile_text(item.get('name'))
    ]
    return cleaned


class ImportedTwinProfile(BaseModel):
    school: str
    grade: str = ''
    exam: str = ''
    dna: str = ''
    description: str = ''
    types: list[dict] = []
    rules: list[str] = []
    difficulty: str = ''
    questionRatio: dict = {}
    trapPatterns: list[str] = []
    choiceStyle: str = ''
    writingStyle: str = ''
    updatedAt: str = ''
    rawSource: str = ''


def digital_twin_response(row: sqlite3.Row) -> dict:
    """Return the persisted row contract, not potentially stale profile_json metadata."""
    profile = sanitize_profile_data(json.loads(row['profile_json']))
    return {
        **profile,
        'id': row['id'],
        'school': sanitize_profile_text(row['school']) or profile.get('school', ''),
        'grade': sanitize_profile_text(row['grade']),
        'exam': sanitize_profile_text(row['exam']),
        'version': row['version'],
        'updatedAt': row['updated_at'],
    }


@app.get('/api/digital-twins')
def list_digital_twins(school: Optional[str] = None, grade: Optional[str] = None, exam: Optional[str] = None):
    query = 'SELECT * FROM digital_twin_profiles WHERE is_active = 1'
    values: list[str] = []
    if school:
        query += ' AND school = ?'
        values.append(school)
    if grade:
        query += ' AND grade = ?'
        values.append(grade)
    if exam:
        query += ' AND exam = ?'
        values.append(exam)
    query += ' ORDER BY updated_at DESC'
    with get_db() as conn:
        rows = conn.execute(query, values).fetchall()
        return [digital_twin_response(row) for row in rows]


@app.get('/api/digital-twins/{twin_id}')
def get_digital_twin(twin_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT * FROM digital_twin_profiles WHERE id = ?', (twin_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='Digital Twin을 찾지 못했습니다.')
    return digital_twin_response(row)


@app.post('/api/digital-twins/import')
def import_digital_twin(profile: ImportedTwinProfile):
    """강사가 만든 Digital Twin HTML을 업로드하면 파싱된 정보를 저장한다.
    이 저장을 기준으로 학교 → 학년 → 시험 계층이 자동으로 생성된다 (별도 관리자 입력 불필요)."""
    now = datetime.now().strftime('%Y.%m.%d %H:%M')
    data = sanitize_profile_data(profile.model_dump())
    data['school'] = data['school'] or '업로드 자료'
    data['types'] = data['types'] or [{'name': '기출 분석 대기', 'description': '업로드 자료의 문항 분석이 필요합니다.', 'ratio': '', 'difficulty': ''}]
    data['rules'] = data['rules'] or ['업로드 자료의 문항 구성과 난이도를 기준으로 생성']
    data['updatedAt'] = now
    data['rawSource'] = (data.get('rawSource') or '')[:50000]
    with get_db() as conn:
        latest = conn.execute('SELECT COALESCE(MAX(version), 0) AS version FROM digital_twin_profiles WHERE school = ? AND grade = ? AND exam = ?', (data['school'], data['grade'], data['exam'])).fetchone()
        version = int(latest['version']) + 1
        conn.execute('UPDATE digital_twin_profiles SET is_active = 0 WHERE school = ? AND grade = ? AND exam = ?', (data['school'], data['grade'], data['exam']))
        cursor = conn.execute('INSERT INTO digital_twin_profiles (school, grade, exam, profile_json, version, is_active, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 1, ?, ?)', (data['school'], data['grade'], data['exam'], json.dumps(data, ensure_ascii=False), version, now, now))
        return {**data, 'id': cursor.lastrowid, 'version': version}


@app.delete('/api/digital-twins/{twin_id}')
def delete_digital_twin(twin_id: int):
    with get_db() as conn:
        conn.execute('UPDATE digital_twin_profiles SET is_active = 0 WHERE id = ?', (twin_id,))
    return {'ok': True}


@app.get('/api/schools')
def school_hierarchy():
    """기존 SQLite 전체 기록에서 학교 → 학년 → 시험 계층을 만든다.
    Digital Twin만 조회하던 이전 구현 때문에 학생/문제 기록의 학교가 새 UI에서 누락됐다."""
    with get_db() as conn:
        twin_rows = conn.execute('SELECT id, school, grade, exam, version, updated_at FROM digital_twin_profiles WHERE is_active = 1').fetchall()
        question_rows = conn.execute("SELECT DISTINCT school, grade, exam FROM generated_questions WHERE TRIM(school) <> ''").fetchall()
        student_rows = conn.execute("SELECT DISTINCT school, grade, exam_type AS exam FROM students WHERE TRIM(school) <> ''").fetchall()
    tree: dict[str, dict[str, dict]] = {}
    for row in twin_rows:
        school = sanitize_profile_text(row['school']) or '학교명 미확인'
        grade = sanitize_profile_text(row['grade']) or '학년 미지정'
        exam = sanitize_profile_text(row['exam']) or '시험 미지정'
        tree.setdefault(school, {}).setdefault(grade, {})
        tree[school][grade][exam] = {'twinId': row['id'], 'version': row['version'], 'updatedAt': row['updated_at'], 'hasDigitalTwin': True}
    for row in [*question_rows, *student_rows]:
        school = sanitize_profile_text(row['school']) or '학교명 미확인'
        grade = sanitize_profile_text(row['grade']) or '학년 미지정'
        exam = sanitize_profile_text(row['exam']) or '시험 미지정'
        tree.setdefault(school, {}).setdefault(grade, {}).setdefault(
            exam, {'twinId': None, 'version': None, 'updatedAt': '', 'hasDigitalTwin': False}
        )
    result = []
    for school, grades in tree.items():
        grade_list = []
        for grade, exams in grades.items():
            exam_list = [{'exam': exam, **info} for exam, info in exams.items()]
            grade_list.append({'grade': grade, 'exams': exam_list})
        result.append({'school': school, 'grades': grade_list})
    return result


class SchoolRenameRequest(BaseModel):
    from_school: str
    to_school: str
    dry_run: bool = True


def rename_school_rows(conn: sqlite3.Connection, from_school: str, to_school: str, dry_run: bool) -> dict[str, int]:
    """school 컬럼이 있는 모든 테이블에서 학교명이 from_school인 행을 to_school로 바꾼다.
    테이블 목록을 고정하지 않고 sqlite_master에서 찾는다 — 새 자료 테이블이 생겨도 빠지지 않게 하기 위해서다.
    Digital Twin은 profile_json 안에도 학교명이 있어 함께 바꾼다. 반환값은 테이블별로 바뀐(바뀔) 행 수다."""
    counts: dict[str, int] = {}
    tables = [row[0] for row in conn.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")]
    for table in sorted(tables):
        columns = {row[1] for row in conn.execute(f'PRAGMA table_info("{table}")')}
        if 'school' not in columns:
            continue
        count = conn.execute(f'SELECT COUNT(*) FROM "{table}" WHERE school = ?', (from_school,)).fetchone()[0]
        if not count:
            continue
        counts[table] = count
        if dry_run:
            continue
        if table == 'digital_twin_profiles' and 'profile_json' in columns:
            for twin_id, profile_json in conn.execute('SELECT id, profile_json FROM digital_twin_profiles WHERE school = ?', (from_school,)).fetchall():
                try:
                    profile = json.loads(profile_json or '{}')
                except ValueError:
                    continue
                if isinstance(profile, dict) and profile.get('school') == from_school:
                    profile['school'] = to_school
                    conn.execute('UPDATE digital_twin_profiles SET profile_json = ? WHERE id = ?', (json.dumps(profile, ensure_ascii=False), twin_id))
        conn.execute(f'UPDATE "{table}" SET school = ? WHERE school = ?', (to_school, from_school))
    return counts


@app.post('/api/schools/rename')
def rename_school(payload: SchoolRenameRequest, request: Request):
    """관리자가 학교명을 한 번에 바꾼다(예: '덕명중' → '덕명여중'). dry_run=True면 바뀔 건수만 돌려준다."""
    _require_workspace_admin(request)
    from_school = sanitize_profile_text(payload.from_school)
    to_school = sanitize_profile_text(payload.to_school)
    if not from_school or not to_school:
        raise HTTPException(status_code=400, detail='바꿀 학교명과 새 학교명을 모두 입력해 주세요.')
    if from_school == to_school:
        raise HTTPException(status_code=400, detail='새 학교명이 지금 학교명과 같습니다.')
    with get_db() as conn:
        counts = rename_school_rows(conn, from_school, to_school, payload.dry_run)
    return {'from_school': from_school, 'to_school': to_school, 'dry_run': payload.dry_run,
            'counts': counts, 'total': sum(counts.values())}


# ==================================================================================
# BuildIt Assistant — 기존 Wiki 기억을 최소 범위로 조회하는 대화형 작업 안내.
# 세션 state/history는 브라우저가 보유하며 서버는 DB를 수정하지 않는다.
# ==================================================================================

class AssistantState(BaseModel):
    goal: str = ''
    school: str = ''
    grade: str = ''
    exam: str = ''
    selected_twin_id: Optional[int] = None
    needed_materials: list[str] = Field(default_factory=list)
    recent_request: str = ''
    current_page: str = 'state'


class AssistantMessage(BaseModel):
    role: Literal['user', 'assistant']
    content: str


class AssistantAttachment(BaseModel):
    name: str
    type: str = ''


class AssistantRequest(BaseModel):
    message: str
    api_key: str = ''
    openrouter_api_key: str = ''
    provider: str = 'auto'
    state: AssistantState = Field(default_factory=AssistantState)
    history: list[AssistantMessage] = Field(default_factory=list)
    attachments: list[AssistantAttachment] = Field(default_factory=list)


def _assistant_entities(message: str, state: AssistantState) -> dict:
    school_match = re.search(r'([가-힣A-Za-z0-9]+(?:중학교|중|고등학교|고))(?=\s|\d|$)', message)
    grade_match = re.search(r'(?:중\s*)?([1-3])\s*학년', message) or re.search(r'(?:중학교|중)\s*([1-3])(?=\s|학년|문제|시험|$)', message)
    exam_match = re.search(r'((?:1|2)학기\s*)?(중간고사|기말고사|중간|기말)', message)
    school = school_match.group(1) if school_match else state.school
    grade = f'중{grade_match.group(1)}' if grade_match else state.grade
    exam = (exam_match.group(0).replace(' ', '') if exam_match else state.exam)
    if exam == '중간': exam = '중간고사'
    if exam == '기말': exam = '기말고사'
    goal = state.goal
    if re.search(r'문제|시험지|내신', message): goal = '학교별 내신 문제 제작'
    elif re.search(r'오답|학생', message): goal = '학생 오답 정리'
    elif re.search(r'인사이트|수업\s*기록', message): goal = '수업 인사이트 기록'
    elif re.search(r'Digital\s*Twin|디지털\s*트윈|기출\s*분석', message, re.I): goal = 'Digital Twin 구축'
    return {'school': school, 'grade': grade, 'exam': exam, 'goal': goal or '요청한 작업 준비'}


def _assistant_grade_number(grade: str) -> str:
    """UI/대화의 '중3'과 Digital Twin 저장값 '3학년'을 같은 학년으로 조회한다."""
    match = re.fullmatch(r'(?:중)?\s*([1-3])\s*(?:학년)?', (grade or '').strip())
    return match.group(1) if match else ''


def _assistant_context(entities: dict) -> dict:
    school, grade, exam = entities['school'], entities['grade'], entities['exam']
    grade_number = _assistant_grade_number(grade)
    context = {'twin': None, 'availableExams': [], 'questionTypes': [], 'questionCount': 0, 'studentCount': 0, 'insightCount': 0}
    if not school:
        return context
    with get_db() as conn:
        twin_query = 'SELECT * FROM digital_twin_profiles WHERE is_active=1 AND school=?'
        twin_values: list = [school]
        if grade_number:
            twin_query += " AND REPLACE(REPLACE(grade, '중', ''), '학년', '')=?"; twin_values.append(grade_number)
        if exam:
            twin_query += " AND (exam=? OR exam='전체')"; twin_values.append(exam)
        twin_query += " ORDER BY CASE WHEN exam=? THEN 0 ELSE 1 END, updated_at DESC LIMIT 1"
        twin_values.append(exam)
        twin = conn.execute(twin_query, twin_values).fetchone()
        if twin:
            context['twin'] = digital_twin_response(twin)
        exam_rows = conn.execute(
            "SELECT DISTINCT exam FROM digital_twin_profiles WHERE is_active=1 AND school=? AND (? = '' OR REPLACE(REPLACE(grade, '중', ''), '학년', '')=?) ORDER BY exam",
            (school, grade_number, grade_number),
        ).fetchall()
        context['availableExams'] = [row['exam'] for row in exam_rows if row['exam']]
        if context['twin']:
            context['questionTypes'] = [item.get('name', '') if isinstance(item, dict) else str(item) for item in context['twin'].get('types', []) if item]
        filters, values = ['school=?'], [school]
        if grade_number: filters.append("REPLACE(REPLACE(grade, '중', ''), '학년', '')=?"); values.append(grade_number)
        if exam: filters.append('exam=?'); values.append(exam)
        context['questionCount'] = conn.execute(f"SELECT COUNT(*) n FROM generated_questions WHERE {' AND '.join(filters)}", values).fetchone()['n']
        student_filters, student_values = ['school=?'], [school]
        if grade_number: student_filters.append("REPLACE(REPLACE(grade, '중', ''), '학년', '')=?"); student_values.append(grade_number)
        context['studentCount'] = conn.execute(f"SELECT COUNT(*) n FROM students WHERE {' AND '.join(student_filters)}", student_values).fetchone()['n']
        insight_filters, insight_values = ['school=?'], [school]
        if grade_number: insight_filters.append("REPLACE(REPLACE(grade, '중', ''), '학년', '')=?"); insight_values.append(grade_number)
        context['insightCount'] = conn.execute(f"SELECT COUNT(*) n FROM educator_insights WHERE {' AND '.join(insight_filters)}", insight_values).fetchone()['n']
    return context


def _attachment_route(attachments: list[AssistantAttachment], message: str, goal: str) -> tuple[str, str]:
    names = ' '.join(item.name.lower() for item in attachments)
    if re.search(r'\.(html?|json|txt)$', names): return 'twin', 'Digital Twin 가져오기'
    if re.search(r'오답|학생', message + goal): return 'wrongnote', '학생 오답 OCR 열기'
    if attachments and re.search(r'\.(pdf|png|jpe?g|hwp|hwpx|docx)$', names): return 'school', '학교 프린트 OCR 열기'
    if goal == '학교별 내신 문제 제작': return 'home', '문제 제작 화면 열기'
    if goal == '수업 인사이트 기록': return 'brain', '수업 인사이트 열기'
    if goal == 'Digital Twin 구축': return 'twin', 'Digital Twin 열기'
    return 'state', '현재 상태 보기'


def _assistant_fallback(entities: dict, context: dict, attachments: list[AssistantAttachment]) -> tuple[str, list[str]]:
    school, grade, exam, goal = entities['school'], entities['grade'], entities['exam'], entities['goal']
    target = ' '.join(part for part in (school, grade, exam) if part) or '현재 요청'
    lines = [f'{target}의 목표를 “{goal}”으로 정리했습니다.']
    twin = context['twin']
    if school and twin:
        type_text = ', '.join(context['questionTypes'][:5]) or '저장된 학교별 출제 패턴'
        exam_text = ', '.join(context['availableExams']) or '시험 미지정'
        lines.append(f'{school} {grade} Digital Twin을 확인했습니다. 연결 가능한 시험은 {exam_text}, 출제 유형은 {type_text}입니다. 저장 문제 {context["questionCount"]}개와 학생·수업 기록도 연결할 수 있습니다.')
    elif school:
        lines.append(f'{school} {grade}에 연결된 Digital Twin을 찾지 못했습니다. 기존 학교 기록은 보존한 채 기출 또는 Digital Twin 자료를 먼저 추가할 수 있습니다.')
    else:
        lines.append('연결할 기억을 찾으려면 학교·학년·시험을 알려 주세요.')
    needed = []
    if goal == '학교별 내신 문제 제작':
        if not exam: needed.append('시험')
        if not attachments: needed.extend(['시험 범위 지문 또는 학교 프린트', '시험 범위 주요 문법 사항'])
    if attachments:
        lines.append(f'첨부한 {", ".join(item.name for item in attachments)}은 기존 업로드 도구에서 처리하도록 연결하겠습니다. 파일 내용은 이 대화 API에 저장하지 않습니다.')
    elif needed:
        if goal == '학교별 내신 문제 제작':
            lines.append('이번 시험 범위 지문이나 학교 프린트와 시험 범위 주요 문법 사항이 필요합니다.' + (' 시험도 선택해 주세요.' if not exam else '') + ' 알려 주시면 저장된 출제 유형을 바로 적용하겠습니다.')
        else:
            lines.append('아직 필요한 것은 ' + ', '.join(needed) + '입니다.')
    if goal == '학교별 내신 문제 제작':
        lines.append('준비가 되면 학교·학년·Twin이 채워진 문제 제작 화면을 열겠습니다.')
    return '\n\n'.join(lines), needed


@app.post('/api/assistant/chat')
def assistant_chat(payload: AssistantRequest):
    message = payload.message.strip()
    if not message and not payload.attachments:
        raise HTTPException(status_code=400, detail='요청이나 첨부 자료를 입력해 주세요.')
    entities = _assistant_entities(message, payload.state)
    context = _assistant_context(entities)
    fallback, needed = _assistant_fallback(entities, context, payload.attachments)
    route, action = _attachment_route(payload.attachments, message, entities['goal'])
    text, model = fallback, 'rules-fallback'
    if payload.api_key.strip() or payload.openrouter_api_key.strip() or os.getenv('GEMINI_API_KEY', '').strip() or os.getenv('OPENROUTER_API_KEY', '').strip():
        minimal_context = json.dumps({'goal': entities['goal'], 'school': entities['school'], 'grade': entities['grade'], 'exam': entities['exam'], **context, 'attachments': [a.name for a in payload.attachments]}, ensure_ascii=False)
        recent = payload.history[-6:]
        prompt = f'확인된 컨텍스트: {minimal_context}\n최근 대화: ' + json.dumps([m.model_dump() for m in recent], ensure_ascii=False) + f'\n사용자 요청: {message}\n부족한 항목: {json.dumps(needed, ensure_ascii=False)}. 확인된 사실만 사용해 자연스럽게 답하고, 정적 기능 목록을 반복하지 마라.'
        try:
            result = ai_router.generate(payload.provider, '너는 BuildIt Wiki의 한국어 작업 Assistant다. 링크만 답하지 말고 목표를 요약하고, 확인된 기억과 부족한 자료, 작업 순서를 짧고 친절하게 설명한다. 제공된 최소 컨텍스트 밖의 DB 사실은 추측하지 않는다. 학생 이름·연락처 등 개인정보를 요청하거나 추측하지 않는다. DB 수정이나 저장을 완료했다고 말하지 않는다.', prompt, temperature=0.25, allow_noncritical_fallback=True)
            text, model = result.text, result.provider
        except Exception as exc:
            if payload.provider in ('gemini', 'ox-alpha'):
                _handle_gemini_error(exc)
    next_state = {**payload.state.model_dump(), **entities, 'selected_twin_id': context['twin']['id'] if context['twin'] else None, 'needed_materials': needed, 'recent_request': message}
    return {'text': text, 'state': next_state, 'context': context, 'page': route, 'action': action, 'provider': result.provider if 'result' in locals() else 'rules-fallback', 'model': result.model if 'result' in locals() else model}


class AiCompleteRequest(BaseModel):
    system: str = ''
    prompt: str
    provider: str = 'auto'
    max_output_chars: int = 0
    # optional·backward-compatible. 기존 호출자는 이 필드를 보내지 않으므로 동작이 변하지
    # 않는다. Question Wiki 요청은 아래에서 서버가 marker 기반 스키마를 우선 적용한다.
    request_schema: Optional[dict] = Field(default=None, alias='schema')

    model_config = {'populate_by_name': True}


@app.post('/api/ai/complete')
def ai_complete(payload: AiCompleteRequest):
    # 범용 텍스트 생성 래퍼 — 다른 외부 소비자(예: Academy Builder "AI로 다듬기")가 이 Wiki AI
    # Router의 기존 ai_router.generate()/provider='auto' 정책을 그대로 재사용하기 위한 것이다.
    # 새 provider나 모델 선택 로직을 추가하지 않는다 — generate()에 위임할 뿐이다.
    prompt = payload.prompt.strip()
    if not prompt:
        raise HTTPException(status_code=400, detail='프롬프트를 입력해 주세요.')
    # Question Wiki AI 변형 요청(QUESTION_WIKI_PRIVATE_REFERENCE_REQUEST marker)만 서버가
    # 구조화 출력 계약을 강제한다. type·sourceQuestionId는 요청에서 이미 확정된 값이라
    # 스키마 enum으로 고정한다. 다른 모든 호출자는 marker가 없어 schema=None → 기존 동작.
    schema = private_reference_bank.question_wiki_schema(prompt) or payload.request_schema
    try:
        result = ai_router.generate(payload.provider, payload.system, prompt, schema=schema, temperature=0.25, allow_noncritical_fallback=True)
    except Exception as exc:
        _handle_gemini_error(exc)
        return
    text = result.text.strip()
    if payload.max_output_chars > 0:
        text = text[:payload.max_output_chars]
    return {'text': text, 'provider': result.provider, 'model': result.model}


# ==================================================================================
# 문제 생성 / 기존 문제 변형 — 기존 HTML의 AI 프롬프트 로직을 그대로 사용 (prompt_logic.py)
# ==================================================================================

def _load_twin(conn, twin_id: Optional[int], school: Optional[str], grade: Optional[str], exam: Optional[str]):
    row = None
    if twin_id:
        row = conn.execute('SELECT * FROM digital_twin_profiles WHERE id = ? AND is_active = 1', (twin_id,)).fetchone()
    elif school:
        query = 'SELECT * FROM digital_twin_profiles WHERE is_active = 1 AND school = ?'
        values = [school]
        if grade:
            query += ' AND grade = ?'
            values.append(grade)
        if exam:
            query += ' AND exam = ?'
            values.append(exam)
        query += ' ORDER BY updated_at DESC LIMIT 1'
        row = conn.execute(query, values).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='선택한 학교·학년·시험의 Digital Twin을 찾지 못했습니다. Digital Twin 관리에서 HTML을 먼저 업로드해 주세요.')
    return digital_twin_response(row)


def _save_generated(conn, twin: Optional[dict], mode: str, questions: list[dict], exam_title: str, exam_group_id: str,
                    test_id: Optional[int] = None, subject: str = '영어'):
    """생성/변형된 문항을 DB에 저장하고, 프런트엔드(GET /api/questions와 동일한 snake_case 형태)로
    정규화한 결과를 반환한다. AI 원본 응답의 camelCase 키를 그대로 돌려주면 프런트 표시가 깨지므로 여기서 통일한다."""
    now = datetime.now().isoformat()
    twin_school = twin.get('school', '') if twin else ''
    twin_grade = twin.get('grade', '') if twin else ''
    twin_exam = twin.get('exam', '') if twin else ''
    saved = []
    for q in questions:
        q_kind = q.get('type') or ('sa' if 'conditions' in q else 'mc')
        options = q.get('options', []) or []
        answer = q.get('answer', []) or []
        conditions = q.get('conditions', []) or []
        accepted_answers = q.get('acceptedAnswers', []) or []
        question_type = q.get('questionType', '')
        stem = q.get('stem', '')
        source_text = q.get('sourceText', '')
        multi = bool(q.get('multi'))
        score = int(q.get('score') or 0)
        answer_format = q.get('answerFormat', '')
        sample_answer = q.get('sampleAnswer', '')
        grading_rule = q.get('gradingRule', '')
        canonical = q.get('canonical') or {}
        if canonical:
            canonical_issues=_canonical_self_contained_issues(canonical)
            if canonical_issues:
                raise HTTPException(status_code=422,detail='Self-contained 문항 검증 실패(저장하지 않음): '+', '.join(canonical_issues))
            passage_status = str((canonical.get('passage') or {}).get('status') or 'unknown')
            schema_version = str(canonical.get('schema_version') or 'wiki-question-v1')
            source_question_number = str((canonical.get('source') or {}).get('source_question_number') or q.get('sourceQuestionNumber') or '')
            # compatibility projection은 canonical을 기준으로 만든다.
            stem = str((canonical.get('instruction') or {}).get('text') or stem)
            source_text = str((canonical.get('passage') or {}).get('text') or source_text)
            choices = canonical.get('choices') or []
            if choices: options = [str(item.get('text','')) for item in choices]
            explanation = canonical.get('explanation') or {}
            grading_rule = str(explanation.get('text') or grading_rule)
        else:
            passage_status = 'unknown'; schema_version = 'legacy'; source_question_number = str(q.get('sourceQuestionNumber') or '')
        row_data = (
            twin.get('id') if twin else None, twin_school, twin_grade, twin_exam, mode, q_kind,
            question_type, stem, source_text,
            json.dumps(options, ensure_ascii=False), json.dumps(answer, ensure_ascii=False),
            1 if multi else 0, score,
            json.dumps(conditions, ensure_ascii=False), answer_format,
            json.dumps(accepted_answers, ensure_ascii=False), sample_answer, grading_rule,
            exam_title, exam_group_id, json.dumps(q, ensure_ascii=False), schema_version,
            json.dumps(canonical, ensure_ascii=False), passage_status, source_question_number, now, test_id, subject,
        )
        cursor = conn.execute(
            '''INSERT INTO generated_questions
            (twin_id, school, grade, exam, mode, q_kind, question_type, stem, source_text, options_json, answer_json,
             multi, score, conditions_json, answer_format, accepted_answers_json, sample_answer, grading_rule,
             exam_title, exam_group_id, raw_json, schema_version, canonical_json, passage_status,
             source_question_number, created_at, test_id, subject)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            row_data,
        )
        saved.append({
            'id': cursor.lastrowid, 'twin_id': twin.get('id') if twin else None,
            'school': twin_school, 'grade': twin_grade, 'exam': twin_exam,
            'mode': mode, 'q_kind': q_kind, 'question_type': question_type,
            'stem': stem, 'source_text': source_text, 'options': options, 'answer': answer,
            'multi': 1 if multi else 0, 'score': score, 'conditions': conditions,
            'answer_format': answer_format, 'accepted_answers': accepted_answers,
            'sample_answer': sample_answer, 'grading_rule': grading_rule,
            'exam_title': exam_title, 'exam_group_id': exam_group_id, 'favorite': 0, 'created_at': now,
            'test_id': test_id,
            'schema_version': schema_version, 'canonical': canonical, 'passage_status': passage_status,
            'source_question_number': source_question_number,
        })
    return saved


def _handle_gemini_error(exc):
    if isinstance(exc, ai_router.ProviderError):
        status = exc.status if exc.status in (401, 403, 422, 429, 502, 503, 504) else 502
        message = str(exc)
        if status == 429:
            message = 'AI 요청이 많아 잠시 사용할 수 없습니다. 잠시 후 다시 시도해 주세요.'
        elif status == 504:
            message = 'AI 응답 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요.'
        elif status in (502, 503) and exc.provider == 'ox-alpha':
            message = 'Ox Alpha 연결에 실패했습니다. 잠시 후 다시 시도해 주세요.'
        raise HTTPException(status_code=status, detail={'code': getattr(exc, 'code', 'QUESTION_WIKI_AI_ERROR'), 'message': message, 'provider': exc.provider, 'status': status, 'retryable': getattr(exc, 'retryable', False)})
    if isinstance(exc, pl.GeminiCallError):
        if exc.http_status in (401, 403):
            raise HTTPException(status_code=401, detail='잘못된 API Key입니다. 설정에서 키를 다시 확인해 주세요.')
        raise HTTPException(status_code=502, detail=f'AI 요청을 완료하지 못했습니다: {exc}')
    raise HTTPException(status_code=502, detail='AI 서비스 연결을 확인하지 못했습니다. 네트워크 상태를 확인해 주세요.')


def _parse_generated_json(text: str, repair):
    """Repair only malformed JSON, once. Schema/quality failures are never retried here."""
    try:
        return json.loads(re.sub(r'```json|```', '', text).strip())
    except (json.JSONDecodeError, TypeError):
        repaired = repair()
        try:
            return json.loads(re.sub(r'```json|```', '', repaired).strip())
        except (json.JSONDecodeError, TypeError):
            raise HTTPException(status_code=502, detail='AI 응답 JSON 파싱 실패(repair 1회 포함)')


def _contract_error(exc: ValidationError):
    raise HTTPException(status_code=502, detail='AI 응답 schema validation 실패: ' + qc.validation_fields(exc))


class NewQuestionRequest(BaseModel):
    api_key: str = ''
    openrouter_api_key: str = ''
    provider: str = 'auto'
    twin_id: Optional[int] = None
    school: Optional[str] = None
    grade: Optional[str] = None
    exam: Optional[str] = None
    passage: str
    grammar: str
    count: int = 10
    difficulty: Literal['actual', 'easy', 'hard', 'killer', 'writing'] = 'actual'
    composition: Literal['balanced', 'objective', 'writing'] = 'balanced'
    types: list[str] = []  # 사용자가 직접 유형을 지정하면 이 값을 사용, 비어 있으면 Digital Twin의 유형을 자동 적용


def _composition(total: int, mode: str):
    if mode == 'objective':
        sa = max(1, round(total * 0.15))
    elif mode == 'writing':
        sa = max(2, round(total * 0.35))
    else:
        sa = max(1, round(total * 0.20))
    return total - sa, sa


def _batches(total: int, mc: int, sa: int):
    arr = []
    left, start = total, 1
    while left > 0:
        size = min(5, left)
        bsa = min(sa, max(0, round(size * sa / left))) if left else 0
        if sa > 0 and left == size:
            bsa = sa
        bsa = min(bsa, size)
        bmc = size - bsa
        arr.append({'start': start, 'end': start + size - 1, 'mc': bmc, 'sa': bsa, 'size': size})
        start += size
        left -= size
        mc -= bmc
        sa -= bsa
    return arr


@app.post('/api/questions/generate')
def generate_questions(payload: NewQuestionRequest):
    if not payload.passage.strip() or not payload.grammar.strip():
        raise HTTPException(status_code=400, detail='새 영어 지문과 핵심 문법을 입력해 주세요.')
    with get_db() as conn:
        twin = _load_twin(conn, payload.twin_id, payload.school, payload.grade, payload.exam)
        type_labels = [
            f"{pl.TYPE_DEF_BY_ID[type_id]['label']} — {pl.TYPE_DEF_BY_ID[type_id]['prompt']}"
            for type_id in payload.types if type_id in pl.TYPE_DEF_BY_ID
        ] or None
        mc_total, sa_total = _composition(payload.count, payload.composition)
        batches = _batches(payload.count, mc_total, sa_total)
        all_questions: list[dict] = []
        previous = ''
        for batch in batches:
            rules = pl.build_new_rules(twin, {
                'type_labels': type_labels, 'difficulty': payload.difficulty,
                'start': batch['start'], 'end': batch['end'], 'mc': batch['mc'], 'sa': batch['sa'], 'previous': previous,
            })
            user_msg = f"[시험 범위 주요 문법—문법 문항과 서답형 문항에 최우선 반영]\n{payload.grammar}\n\n[새 지문—내용 일치 문제에서는 이 전체 지문을 제시할 것]\n{payload.passage}"
            batch_questions: list[dict] = []
            quality_issues: list[str] = []
            for quality_attempt in range(2):
                retry_rules = rules
                if quality_issues:
                    retry_rules += ' [직전 응답 품질 오류—모두 수정] ' + ' / '.join(quality_issues)
                try:
                    result = ai_router.generate(payload.provider, retry_rules, user_msg, schema=pl.schema_new(batch['mc'], batch['sa']), temperature=0.35, gemini_key=payload.api_key, openrouter_key=payload.openrouter_api_key)
                    text = result.text
                except Exception as exc:
                    _handle_gemini_error(exc)
                    return
                def repair_json():
                    repair_prompt = '다음 응답의 내용은 바꾸지 말고 유효한 JSON 객체로만 복구하라:\n' + text
                    return ai_router.generate(payload.provider, retry_rules, repair_prompt, schema=pl.schema_new(batch['mc'], batch['sa']), temperature=0, gemini_key=payload.api_key, openrouter_key=payload.openrouter_api_key).text
                parsed = _parse_generated_json(text, repair_json)
                try:
                    parsed = qc.validate_new(parsed)
                except ValidationError as exc:
                    _contract_error(exc)
                mc_qs = [pl.prepare_question({**q, 'type': 'mc'}) for q in parsed.get('mcQuestions', [])]
                sa_qs = []
                for q in parsed.get('saQuestions', []):
                    q['type'] = 'sa'
                    q['acceptedAnswers'] = q.get('acceptedAnswers') or [q.get('sampleAnswer', '')]
                    q['answerFormat'] = q.get('answerFormat') or '정답 한 개를 정확히 작성'
                    q['gradingRule'] = q.get('gradingRule') or '철자와 문법이 모범답안과 일치해야 함'
                    sa_qs.append(q)
                batch_questions = mc_qs + sa_qs
                for question in batch_questions:
                    question['grammarFocus'] = payload.grammar.strip()
                quality_issues = pl.batch_quality_issues(batch_questions)
                if not quality_issues:
                    break
            if quality_issues:
                raise HTTPException(status_code=502, detail='AI가 시험지 형식 검증을 통과하지 못했습니다: ' + '; '.join(quality_issues[:3]))
            all_questions.extend(batch_questions)
            previous = ' || '.join(f"{i+1}. {q.get('questionType','')} / {q.get('stem','')} / {(q.get('sourceText') or '')[:120]}" for i, q in enumerate(all_questions))[-7000:]
        exam_title = f"{twin.get('school','')} {twin.get('grade','')} 맞춤형 시험지".strip()
        exam_group_id = f"exam_{int(datetime.now().timestamp())}"
        saved = _save_generated(conn, twin, 'new', all_questions, exam_title, exam_group_id)
        return {'examTitle': exam_title, 'examGroupId': exam_group_id, 'questions': saved, 'provider': result.provider, 'model': result.model, 'twin': {'id': twin['id'], 'school': twin.get('school', ''), 'version': twin['version']}}


class AbComparisonRequest(NewQuestionRequest):
    provider: str = 'auto'


def _ab_generate(provider: str, payload: AbComparisonRequest, twin: dict) -> dict:
    mc, sa = _composition(payload.count, payload.composition)
    type_labels = [f"{pl.TYPE_DEF_BY_ID[t]['label']} — {pl.TYPE_DEF_BY_ID[t]['prompt']}" for t in payload.types if t in pl.TYPE_DEF_BY_ID] or None
    rules = pl.build_new_rules(twin, {'type_labels': type_labels, 'difficulty': payload.difficulty, 'start': 1, 'end': payload.count, 'mc': mc, 'sa': sa, 'previous': ''})
    prompt = f"[시험 범위 주요 문법]\n{payload.grammar}\n\n[새 지문]\n{payload.passage}"
    result = ai_router.generate(provider, rules, prompt, schema=pl.schema_new(mc, sa), temperature=0.35, gemini_key=payload.api_key, openrouter_key=payload.openrouter_api_key)
    parsed = json.loads(re.sub(r'```json|```', '', result.text).strip())
    questions = [pl.prepare_question({**q, 'type': 'mc'}) for q in parsed.get('mcQuestions', [])]
    questions += [{**q, 'type': 'sa'} for q in parsed.get('saQuestions', [])]
    issues = pl.batch_quality_issues(questions)
    if issues:
        raise ai_router.ProviderError('JSON 문제 구조 검증 실패: ' + '; '.join(issues[:3]), provider)
    return {'resultId': uuid.uuid4().hex, 'provider': result.provider, 'model': result.model, 'questions': questions}


@app.post('/api/questions/ab-compare')
def compare_questions(payload: AbComparisonRequest):
    if ai_router.luna_enabled():
        raise HTTPException(status_code=409, detail="현재 GPT-6 Luna를 사용합니다. 일반 문제 생성을 이용해 주세요.")
    if not payload.passage.strip() or not payload.grammar.strip():
        raise HTTPException(status_code=400, detail='새 영어 지문과 핵심 문법을 입력해 주세요.')
    with get_db() as conn:
        twin = _load_twin(conn, payload.twin_id, payload.school, payload.grade, payload.exam)
    results, errors = {}, {}
    for provider in ('gemini', 'ox-alpha'):
        try:
            results[provider] = _ab_generate(provider, payload, twin)
        except Exception as exc:
            errors[provider] = str(exc)
    if not results:
        raise HTTPException(status_code=502, detail='두 provider 모두 비교 결과를 생성하지 못했습니다.')
    return {'contextContract': {'school': twin.get('school', ''), 'grade': twin.get('grade', ''), 'exam': twin.get('exam', ''), 'twinId': twin['id'], 'types': payload.types, 'grammar': payload.grammar}, 'results': results, 'errors': errors}


class AbEvaluationCreate(BaseModel):
    school: str = ''
    grade: str = ''
    exam: str = ''
    twin_id: Optional[int] = None
    question_type: str = ''
    gemini_model: str
    gemini_result_id: str
    ox_model: str
    ox_result_id: str
    choice: Literal['gemini', 'ox-alpha', 'both-revise']


@app.post('/api/questions/ab-evaluations', status_code=201)
def save_ab_evaluation(payload: AbEvaluationCreate):
    now = datetime.now().isoformat()
    with get_db() as conn:
        cursor = conn.execute('''INSERT INTO ai_ab_evaluations
            (school,grade,exam,twin_id,question_type,gemini_provider,gemini_model,gemini_result_id,ox_provider,ox_model,ox_result_id,choice,created_at)
            VALUES (?,?,?,?,?,'gemini',?,?,'ox-alpha',?,?,?,?)''',
            (payload.school, payload.grade, payload.exam, payload.twin_id, payload.question_type, payload.gemini_model, payload.gemini_result_id, payload.ox_model, payload.ox_result_id, payload.choice, now))
        row = conn.execute('SELECT * FROM ai_ab_evaluations WHERE id=?', (cursor.lastrowid,)).fetchone()
        return dict(row)


@app.get('/api/questions/ab-evaluations')
def list_ab_evaluations(limit: int = 100):
    with get_db() as conn:
        return [dict(row) for row in conn.execute('SELECT * FROM ai_ab_evaluations ORDER BY id DESC LIMIT ?', (max(1, min(limit, 500)),)).fetchall()]


class TransformQuestionRequest(BaseModel):
    api_key: str = ''
    openrouter_api_key: str = ''
    provider: str = 'auto'
    twin_id: Optional[int] = None
    school: Optional[str] = None
    grade: Optional[str] = None
    exam: Optional[str] = None
    original: str
    passage: str = ''
    count: int = 3
    strength: Literal['light', 'normal', 'strong'] = 'normal'
    target: Literal['same', 'related', 'different'] = 'same'
    options: bool = True
    answerPos: bool = True
    harder: bool = False
    schoolStyle: bool = True
    desiredType: Optional[str] = None  # TYPE_DEFS id, 사용자가 "원하는 유형으로 변경"을 직접 선택한 경우


@app.get('/api/question-types')
def question_types():
    """자유 유형 선택 UI용 문제 유형 카탈로그 (기존 HTML TYPE_DEFS)."""
    return pl.TYPE_DEFS


def _recommend_type(twin: dict) -> tuple[Optional[str], Optional[str]]:
    """항목 10: 유형 미지정 시 Digital Twin에서 가장 비중이 높은 유형을 추천."""
    types = twin.get('types') or []
    if not types:
        return None, None

    def ratio_value(item):
        raw = str(item.get('ratio', '') or '')
        m = re.search(r'\d+', raw)
        return int(m.group()) if m else 0

    best = sorted(types, key=ratio_value, reverse=True)[0]
    return best.get('name'), best.get('description')


@app.post('/api/questions/transform')
def transform_questions(payload: TransformQuestionRequest):
    """항목 7~10: 기존 HTML '기존 문제 변형' 기능 이식.
    학교 선택 → Digital Twin DB 읽기 → 학교 출제 DNA 적용 → 문제 변형.
    유형을 지정하지 않으면 Digital Twin을 보고 자동 추천한다."""
    if not payload.original.strip():
        raise HTTPException(status_code=400, detail='기존 문제를 입력해 주세요.')
    with get_db() as conn:
        twin = _load_twin(conn, payload.twin_id, payload.school, payload.grade, payload.exam)
        cfg = {
            'strength': payload.strength, 'target': payload.target, 'count': payload.count,
            'options': payload.options, 'answerPos': payload.answerPos, 'harder': payload.harder, 'schoolStyle': payload.schoolStyle,
        }
        if payload.desiredType:
            type_def = pl.TYPE_DEF_BY_ID.get(payload.desiredType)
            if type_def:
                cfg['desiredTypeLabel'] = type_def['label']
                cfg['desiredTypePrompt'] = type_def['prompt']
            else:
                cfg['desiredTypeLabel'] = payload.desiredType
        elif payload.target != 'same':
            recommended_name, recommended_desc = _recommend_type(twin)
            if recommended_name:
                cfg['recommended'] = recommended_name + (f'({recommended_desc})' if recommended_desc else '')
        rules = pl.build_transform_rules(twin, cfg)
        user_msg = f"[원본 문제]\n{payload.original}\n\n[관련 전체 지문]\n{payload.passage or '제공되지 않음'}"
        try:
            provider_result = ai_router.generate(payload.provider, rules, user_msg, schema=pl.schema_transform(payload.count), temperature=0.35, gemini_key=payload.api_key, openrouter_key=payload.openrouter_api_key)
            text = provider_result.text
        except Exception as exc:
            _handle_gemini_error(exc)
            return
        def repair_json():
            repair_prompt = '다음 응답의 내용은 바꾸지 말고 유효한 JSON 객체로만 복구하라:\n' + text
            return ai_router.generate(payload.provider, rules, repair_prompt, schema=pl.schema_transform(payload.count), temperature=0, gemini_key=payload.api_key, openrouter_key=payload.openrouter_api_key).text
        data = _parse_generated_json(text, repair_json)
        try:
            data = qc.validate_transform(data)
        except ValidationError as exc:
            _contract_error(exc)
        questions = []
        for q in data.get('questions', []):
            q['type'] = 'sa' if q.get('type') == 'sa' else 'mc'
            if q['type'] == 'mc':
                q = pl.repair_transform_question(q)
            else:
                q['conditions'] = q.get('conditions') or []
                q['acceptedAnswers'] = q.get('acceptedAnswers') or []
            questions.append(q)
        quality_issues = pl.batch_quality_issues(questions)
        if quality_issues:
            raise HTTPException(status_code=502, detail='AI가 변형문제 조건 검증을 통과하지 못했습니다: ' + '; '.join(quality_issues[:3]))
        exam_title = data.get('examTitle') or f"{twin.get('school','')} 기존 문제 변형"
        exam_group_id = f"transform_{int(datetime.now().timestamp())}"
        saved = _save_generated(conn, twin, 'transform', questions, exam_title, exam_group_id)
        return {'examTitle': exam_title, 'examGroupId': exam_group_id, 'questions': saved, 'provider': provider_result.provider, 'model': provider_result.model, 'twin': {'id': twin['id'], 'school': twin.get('school', ''), 'version': twin['version']}}


# ==================================================================================
# 강사 문제 DB — SQLite 영구 저장 (React 상태/로컬스토리지 저장 금지)
# ==================================================================================

QUESTION_REVIEW_KEYS = ('evidence', 'verify', 'teacher')


def _attach_question_review(item: dict, raw_json: Optional[str]) -> None:
    """저장 원문(raw_json)에 있는 문항 근거·검증·교사 조치를 응답에 싣는다. 없으면 None."""
    try:
        raw = json.loads(raw_json or '{}')
    except (TypeError, json.JSONDecodeError):
        raw = {}
    for key in QUESTION_REVIEW_KEYS:
        value = raw.get(key) if isinstance(raw, dict) else None
        item[key] = value if isinstance(value, dict) else None


@app.get('/api/questions')
def list_questions(school: Optional[str] = None, grade: Optional[str] = None, exam: Optional[str] = None,
                    mode: Optional[str] = None, search: Optional[str] = None, limit: int = 200,
                    test_id: Optional[int] = None, subject: Optional[str] = None):
    query = 'SELECT * FROM generated_questions WHERE 1=1'
    values: list = []
    for field, value in (('school', school), ('grade', grade), ('exam', exam), ('subject', subject), ('mode', mode), ('test_id', test_id)):
        if value is not None and value != '':
            query += f' AND {field} = ?'
            values.append(value)
    if search:
        query += ' AND (stem LIKE ? OR source_text LIKE ? OR question_type LIKE ?)'
        needle = f'%{search}%'
        values.extend([needle, needle, needle])
    query += ' ORDER BY id DESC LIMIT ?'
    values.append(max(1, min(limit, 1000)))
    with get_db() as conn:
        rows = conn.execute(query, values).fetchall()
    result = []
    for row in rows:
        item = dict(row)
        for jkey in ('options_json', 'answer_json', 'conditions_json', 'accepted_answers_json'):
            try:
                item[jkey.replace('_json', '')] = json.loads(item.pop(jkey))
            except (TypeError, json.JSONDecodeError):
                item[jkey.replace('_json', '')] = []
        _attach_question_review(item, item.pop('raw_json', None))
        try: item['canonical']=json.loads(item.pop('canonical_json') or '{}')
        except (TypeError,json.JSONDecodeError): item['canonical']={}
        result.append(item)
    return result


@app.get('/api/questions/{question_id}')
def get_question(question_id: int):
    with get_db() as conn:
        row=conn.execute('SELECT * FROM generated_questions WHERE id = ?', (question_id,)).fetchone()
    if not row: raise HTTPException(status_code=404,detail='문항을 찾지 못했습니다.')
    item=dict(row)
    for jkey in ('options_json', 'answer_json', 'conditions_json', 'accepted_answers_json'):
        try: item[jkey.replace('_json', '')]=json.loads(item.pop(jkey))
        except (TypeError,json.JSONDecodeError): item[jkey.replace('_json', '')]=[]
    _attach_question_review(item, item.pop('raw_json',None))
    try: item['canonical']=json.loads(item.pop('canonical_json') or '{}')
    except (TypeError,json.JSONDecodeError): item['canonical']={}
    return item


class ManualQuestionsCreate(BaseModel):
    """외부(Claude/MCP 등)에서 이미 제작한 문항을 사용자가 강사 문제 DB에 직접 붙여넣어 저장한다.
    AI 호출·Digital Twin 분석 없이 기존 question_contract + _save_generated만 재사용한다.
    source_material이 있으면 기존 create_generated_test 경로로 Generated Test까지 연결한다."""
    school: str = ''
    grade: str = ''
    year: Optional[int] = None
    semester: str = ''
    exam: str = '전체'
    exam_title: str = ''
    source_material: str = ''
    source_page: str = ''
    digital_twin: str = ''
    questions: list[dict]


@app.post('/api/questions', status_code=201)
def create_manual_questions(payload: ManualQuestionsCreate):
    if not payload.questions:
        raise HTTPException(status_code=422, detail='저장할 문항이 없습니다.')
    if payload.source_material.strip():
        title = payload.exam_title.strip() or f'{payload.source_material.strip()} 수동 저장 문항'
        result = create_generated_test(GeneratedTestCreate(
            school=payload.school, grade=payload.grade, source_material=payload.source_material,
            questions=payload.questions, source_page=payload.source_page, title=title,
            year=payload.year, semester=payload.semester, exam=payload.exam or '전체',
            digital_twin=payload.digital_twin, test_type='manual', generation_source='manual',
        ))
        return {'saved': True, 'question_count': result['question_count'],
                'examGroupId': result.get('external_id', ''), 'test_id': result.get('test_id'),
                'questions': result.get('questions', [])}
    title = payload.exam_title.strip() or f'{payload.school} {payload.grade} 수동 저장 문항'.strip()
    try:
        validated = qc.validate_transform({'examTitle': title, 'questions': payload.questions})
    except ValidationError as exc:
        raise HTTPException(status_code=422, detail='문항 검증 실패(저장하지 않음): ' + qc.validation_fields(exc)) from exc
    twin_like = {'id': None, 'school': payload.school.strip(), 'grade': payload.grade.strip(),
                 'exam': (payload.exam or '전체').strip()}
    group_id = f'manual_{uuid.uuid4().hex}'
    try:
        with get_db() as conn:
            saved = _save_generated(conn, twin_like, 'manual', validated['questions'], title, group_id)
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f'문항을 저장하지 못했습니다: {exc}') from exc
    return {'saved': True, 'question_count': len(saved), 'examGroupId': group_id, 'questions': saved}


class QuestionUpdate(BaseModel):
    stem: str
    source_text: str = ''
    options: list[str] = []
    answer: list[int] = []
    score: int = 0
    grading_rule: str = ''
    sample_answer: str = ''
    accepted_answers: list[str] = []


@app.patch('/api/questions/{question_id}')
def update_question(question_id: int, payload: QuestionUpdate):
    with get_db() as conn:
        row=conn.execute('SELECT * FROM generated_questions WHERE id = ?', (question_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='문항을 찾지 못했습니다.')
        kind=row['q_kind']
        if not payload.stem.strip():
            raise HTTPException(status_code=422, detail='발문을 입력해 주세요.')
        if kind=='mc' and (len(payload.options)<2 or not payload.answer):
            raise HTTPException(status_code=422, detail='객관식은 선택지 2개 이상과 정답 번호가 필요합니다.')
        if kind=='sa' and not (payload.sample_answer.strip() or payload.accepted_answers):
            raise HTTPException(status_code=422, detail='서답형은 모범답안 또는 허용답안이 필요합니다.')
        canonical={}
        try:
            canonical=json.loads(row['canonical_json'] or '{}')
        except (TypeError,json.JSONDecodeError):
            canonical={}
        if canonical.get('schema_version')=='wiki-question-v1':
            canonical['instruction']={'text':payload.stem.strip(),'html':_legacy_markup_html(payload.stem.strip())}
            passage=canonical.get('passage') or {}
            passage.update({'text':payload.source_text.strip(),'html':_legacy_markup_html(payload.source_text.strip())})
            if payload.source_text.strip() and passage.get('status') in ('missing','unknown','not_applicable',None): passage['status']='complete'
            canonical['passage']=passage
            canonical['choices']=[{'number':i+1,'text':v.strip(),'html':_legacy_markup_html(v.strip())} for i,v in enumerate(payload.options)]
            answer=canonical.get('answer') or {}
            answer.update({'choice_numbers':payload.answer if kind=='mc' else [],'accepted_answers':[v.strip() for v in payload.accepted_answers if v.strip()],'sample_answer':payload.sample_answer.strip()})
            canonical['answer']=answer
            canonical['explanation']={'text':payload.grading_rule.strip(),'html':_legacy_markup_html(payload.grading_rule.strip())}
            scoring=canonical.get('scoring') or {};scoring['score']=payload.score;canonical['scoring']=scoring
        conn.execute('''UPDATE generated_questions SET stem=?, source_text=?, options_json=?, answer_json=?, score=?, accepted_answers_json=?, sample_answer=?, grading_rule=?, canonical_json=?, passage_status=? WHERE id=?''',(
            payload.stem.strip(),payload.source_text.strip(),json.dumps(payload.options,ensure_ascii=False),json.dumps(payload.answer if kind=='mc' else [],ensure_ascii=False),payload.score,
            json.dumps([v.strip() for v in payload.accepted_answers if v.strip()],ensure_ascii=False),payload.sample_answer.strip(),payload.grading_rule.strip(),
            json.dumps(canonical,ensure_ascii=False) if canonical else row['canonical_json'],(canonical.get('passage') or {}).get('status',row['passage_status']) if canonical else row['passage_status'],question_id))
    return get_question(question_id)


@app.delete('/api/questions/{question_id}')
def delete_question(question_id: int):
    with get_db() as conn:
        conn.execute('DELETE FROM generated_questions WHERE id = ?', (question_id,))
    return {'ok': True}


class FavoriteUpdate(BaseModel):
    favorite: bool


@app.patch('/api/questions/{question_id}/favorite')
def update_question_favorite(question_id: int, payload: FavoriteUpdate):
    with get_db() as conn:
        conn.execute('UPDATE generated_questions SET favorite = ? WHERE id = ?', (1 if payload.favorite else 0, question_id))
    return {'ok': True}


# ==================================================================================
# Generated Question Store — MCP가 생성한 시험문항을 시험(Test) 단위로 영구 저장한다.
#   Source Material(학습자료) → Generated Test(생성 시험) → Questions → Answer/Explanation.
# 새 저장 로직을 늘리지 않고 기존 question_contract.validate_transform + _save_generated를 재사용한다.
# 저장은 all-or-nothing이며, 문항 검증은 어떤 것도 쓰기 전에 먼저 한다(요구사항 5: 생성 성공 ≠ 저장 성공).
# ==================================================================================

class GeneratedTestCreate(BaseModel):
    subject: str = '영어'
    school: str
    grade: str
    source_material: str
    questions: list[dict]
    source_page: str = ''
    test_type: str = ''
    title: str = ''
    year: Optional[int] = None
    semester: str = ''
    exam: str = '전체'
    digital_twin: str = ''
    twin_pattern: str = ''
    difficulty: str = ''
    target_vocabulary: list[str] = []
    target_grammar: list[str] = []
    target_passage: str = ''
    publisher: str = ''
    lesson: str = ''
    material_type: str = ''
    external_id: str = ''
    generation_source: str = 'mcp'  # 'mcp'(MCP 자동저장) | 'manual'(사용자 직접 붙여넣기)


def _derive_external_id(school: str, grade: str, source_material: str, source_page: str,
                        title: str, questions: list[dict]) -> str:
    """external_id 미지정 시 요청 내용으로 안정적인 idempotency 키를 만든다 — 같은 요청 재시도가
    같은 시험을 중복 저장하지 않도록 한다(요구사항 5)."""
    stems = [str(q.get('stem', '')) for q in questions]
    seed = '|'.join([school, grade, source_material, source_page, title, *stems])
    return hashlib.sha256(seed.encode('utf-8')).hexdigest()[:16]


def _upsert_source_material(conn, school: str, grade: str, title: str, publisher: str = '',
                            lesson: str = '', material_type: str = '',
                            school_print_material_id: Optional[int] = None, subject: str = '영어') -> int:
    """(school, grade, title) unique 기준 upsert. 이미 있으면 그 id를 재사용하고 빈 필드만 채운다 —
    같은 '학습자료'가 시험마다 중복 생성되지 않게 한다(요구사항 7: 관계 유지)."""
    school, grade, title = school.strip(), grade.strip(), title.strip()
    if not school or not grade or not title:
        raise HTTPException(status_code=422, detail='source material은 school/grade/title이 모두 필요합니다.')
    if school_print_material_id is None:
        needle = f"%{title.split(':')[0].split('(')[0].strip()[:20]}%"
        linked = conn.execute(
            "SELECT id FROM exam_material_sets WHERE core_type='school_print' AND subject=? AND school=? AND grade=? "
            "AND (title LIKE ? OR ? LIKE '%' || title || '%') ORDER BY id DESC LIMIT 1",
            (subject, school, grade, needle, title),
        ).fetchone()
        if linked:
            school_print_material_id = linked['id']
    row = conn.execute(
        'SELECT id, publisher, lesson, material_type, school_print_material_id FROM source_materials '
        'WHERE subject=? AND school=? AND grade=? AND title=?',
        (subject, school, grade, title),
    ).fetchone()
    if row:
        updates, params = [], []
        for field, value in (('publisher', publisher), ('lesson', lesson), ('material_type', material_type)):
            if value and not row[field]:
                updates.append(f'{field}=?')
                params.append(value)
        if school_print_material_id is not None and row['school_print_material_id'] is None:
            updates.append('school_print_material_id=?')
            params.append(school_print_material_id)
        if updates:
            params.append(row['id'])
            conn.execute(f"UPDATE source_materials SET {', '.join(updates)} WHERE id=?", params)
        return row['id']
    cursor = conn.execute(
        'INSERT INTO source_materials (subject, school, grade, title, publisher, lesson, material_type, '
        'school_print_material_id, created_at) VALUES (?,?,?,?,?,?,?,?,?)',
        (subject, school, grade, title, publisher.strip(), lesson.strip(), material_type.strip(),
         school_print_material_id, datetime.now().isoformat()),
    )
    return cursor.lastrowid


def _generated_test_row(row) -> dict:
    item = dict(row)
    for jkey in ('target_vocabulary', 'target_grammar'):
        try:
            item[jkey] = json.loads(item.get(jkey) or '[]')
        except (TypeError, json.JSONDecodeError):
            item[jkey] = []
    item.pop('raw_request_json', None)
    return item


def create_generated_test(payload: GeneratedTestCreate) -> dict:
    """생성 문항을 시험 단위로 저장하는 단일 write 경로. 저장이 성공했을 때만 saved=True를 준다."""
    school, grade = payload.school.strip(), payload.grade.strip()
    source_material = payload.source_material.strip()
    test_type = payload.test_type.strip()
    if not school or not grade or not source_material:
        raise HTTPException(status_code=422, detail='school/grade/source_material은 비어 있을 수 없습니다.')
    if not payload.questions:
        raise HTTPException(status_code=422, detail='questions는 최소 1개 이상이어야 합니다.')
    title = payload.title.strip() or f'{source_material} {test_type or "Test"}'.strip()
    # 1) 어떤 것도 쓰기 전에 문항 계약을 먼저 검증한다 (실패 시 아무 것도 저장하지 않음).
    try:
        validated = qc.validate_transform({'examTitle': title, 'questions': payload.questions})
    except ValidationError as exc:
        raise HTTPException(status_code=422, detail='문항 검증 실패(저장하지 않음): ' + qc.validation_fields(exc)) from exc
    external_id = payload.external_id.strip() or _derive_external_id(
        school, grade, source_material, payload.source_page.strip(), title, payload.questions)
    try:
        with get_db() as conn:
            existing = conn.execute(
                'SELECT t.*, sm.title source_material_title FROM generated_tests t '
                'JOIN source_materials sm ON sm.id = t.source_material_id WHERE t.external_id=? AND t.subject=?',
                (external_id, payload.subject),
            ).fetchone()
            if existing:
                return {
                    'saved': True, 'duplicate': True, 'test_id': existing['id'],
                    'question_count': existing['question_count'],
                    'source_material': existing['source_material_title'], 'source_page': existing['source_page'],
                    'external_id': external_id,
                }
            source_material_id = _upsert_source_material(
                conn, school, grade, source_material, payload.publisher, payload.lesson, payload.material_type, subject=payload.subject)
            twin = _match_digital_twin(conn, school, grade, payload.exam or '전체', subject=payload.subject)
            twin_id = twin.get('id') if twin else None
            twin_label = payload.digital_twin.strip() or (pl._twin_name(twin) if twin else '')
            now = datetime.now().isoformat()
            group_id = f'gtest_{uuid.uuid4().hex}'
            cursor = conn.execute(
                '''INSERT INTO generated_tests
                (subject, external_id, source_material_id, source_page, school, grade, year, semester, exam,
                 test_type, title, twin_id, twin_label, twin_pattern, difficulty, target_vocabulary,
                 target_grammar, target_passage, generation_source, question_count, raw_request_json, created_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
                (payload.subject, external_id, source_material_id, payload.source_page.strip(), school, grade, payload.year,
                 payload.semester.strip(), payload.exam or '전체', test_type, title, twin_id, twin_label,
                 payload.twin_pattern.strip(), payload.difficulty.strip(),
                 json.dumps(payload.target_vocabulary, ensure_ascii=False),
                 json.dumps(payload.target_grammar, ensure_ascii=False), payload.target_passage.strip(),
                 payload.generation_source or 'mcp', 0,
                 json.dumps(payload.model_dump(exclude={'questions'}), ensure_ascii=False), now),
            )
            test_id = cursor.lastrowid
            twin_like = {'id': twin_id, 'school': school, 'grade': grade, 'exam': payload.exam or '전체'}
            saved = _save_generated(conn, twin_like, payload.generation_source or 'mcp',
                                    validated['questions'], title, group_id, test_id=test_id, subject=payload.subject)
            conn.execute('UPDATE generated_tests SET question_count=? WHERE id=?', (len(saved), test_id))
    except HTTPException:
        raise
    except Exception as exc:  # 저장 도중 예기치 못한 실패 — 트랜잭션은 이미 롤백됨. 생성 성공과 구분한다.
        raise HTTPException(status_code=500, detail=f'생성 시험을 저장하지 못했습니다: {exc}') from exc
    return {
        'saved': True, 'duplicate': False, 'test_id': test_id, 'question_count': len(saved),
        'source_material': source_material, 'source_page': payload.source_page.strip(),
        'external_id': external_id, 'questions': saved,
    }


@app.post('/api/generated-tests')
def create_generated_test_endpoint(payload: GeneratedTestCreate):
    return create_generated_test(payload)


@app.get('/api/generated-tests/{test_id}')
def get_generated_test(test_id: int):
    with get_db() as conn:
        row = conn.execute(
            'SELECT t.*, sm.title source_material_title, sm.publisher source_material_publisher, '
            'sm.lesson source_material_lesson, sm.school_print_material_id '
            'FROM generated_tests t JOIN source_materials sm ON sm.id = t.source_material_id WHERE t.id=?',
            (test_id,),
        ).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='생성 시험을 찾지 못했습니다.')
    questions = sorted(list_questions(test_id=test_id, limit=1000), key=lambda q: q['id'])
    return {'test': _generated_test_row(row), 'questions': questions}


@app.delete('/api/generated-tests/{test_id}')
def delete_generated_test(test_id: int):
    """생성 시험 1건과 그 문항(test_id로 연결된 generated_questions)을 함께 지운다.
    같은 external_id로 고친 시험을 다시 저장하려면 먼저 이전 시험을 지워야 한다(저장은 idempotent)."""
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM generated_tests WHERE id=?', (test_id,)).fetchone():
            raise HTTPException(status_code=404, detail='생성 시험을 찾지 못했습니다.')
        deleted = conn.execute('DELETE FROM generated_questions WHERE test_id=?', (test_id,)).rowcount
        conn.execute('DELETE FROM generated_tests WHERE id=?', (test_id,))
    return {'ok': True, 'test_id': test_id, 'deleted_questions': deleted}


@app.get('/api/source-materials')
def list_source_materials(school: Optional[str] = None, grade: Optional[str] = None):
    query = ('SELECT sm.*, (SELECT COUNT(*) FROM generated_tests t WHERE t.source_material_id = sm.id) '
             'test_count FROM source_materials sm WHERE 1=1')
    values: list = []
    for field, value in (('school', school), ('grade', grade)):
        if value:
            query += f' AND sm.{field} = ?'
            values.append(value)
    query += ' ORDER BY sm.id DESC'
    with get_db() as conn:
        rows = conn.execute(query, values).fetchall()
    return [dict(row) for row in rows]


@app.get('/api/source-materials/{material_id}/generated-tests')
def list_generated_tests_for_material(material_id: int):
    with get_db() as conn:
        rows = conn.execute(
            'SELECT * FROM generated_tests WHERE source_material_id=? ORDER BY id DESC', (material_id,),
        ).fetchall()
    return [_generated_test_row(row) for row in rows]


# ==================================================================================
# FINAL/JIKBO Workspace Context — 향후 MCP/외부 LLM이 한 번의 요청으로 읽을 수 있도록
# 화면에 흩어진 자료를 DB 원본 그대로 구조화된 JSON으로 조립한다(화면 HTML을 긁지 않는다).
# 기존 저장/조회 API의 SQL 패턴을 그대로 재사용하고 별도 테이블에 중복 저장하지 않는다.
# read-only이며 이 섹션의 함수들은 아무 것도 쓰지 않는다.
# ==================================================================================

def _match_digital_twin(conn, school: str, grade: str, exam: str, subject: str = '영어') -> Optional[dict]:
    """NaesinWikiV1.tsx FINAL Workspace가 쓰는 것과 같은 우선순위: school+grade가 정확히 같고,
    exam이 정확히 같은 Twin을 우선하되 없으면 '전체' Twin으로 대체한다."""
    row = conn.execute(
        "SELECT * FROM digital_twin_profiles WHERE subject=? AND is_active=1 AND school=? AND grade=? AND (exam=? OR exam='전체') "
        "ORDER BY CASE WHEN exam=? THEN 0 ELSE 1 END, updated_at DESC LIMIT 1",
        (subject, school, grade, exam, exam),
    ).fetchone()
    if not row:
        return None
    twin = digital_twin_response(row)
    return {**twin, 'type': 'digital_twin', 'source': 'digital_twin_profiles', 'title': twin.get('description') or twin.get('dna') or 'Digital Twin'}


def _material_context_items(conn, core_type: str, school: str, grade: str, year: int, semester: str, exam: str, subject: str = '영어') -> list:
    """exam_material_sets를 list_exam_materials와 같은 Context 조건으로 조회하되, 목록 화면과
    달리 AI가 실제로 읽을 수 있도록 html_text/json_text 원문까지 그대로 포함한다."""
    rows = conn.execute(
        '''SELECT m.id, m.core_type, m.material_type, m.school, m.grade, m.year, m.semester, m.exam, m.student_id,
            s.name student_name, m.title, m.original_name, m.html_text, m.json_text, m.uploaded_by, m.created_at
            FROM exam_material_sets m LEFT JOIN students s ON s.id = m.student_id
            WHERE m.core_type=? AND m.school=? AND m.grade=? AND m.year=? AND m.semester=? AND m.exam=? AND m.subject=?
            ORDER BY m.id DESC''',
        (core_type, school, grade, year, semester, exam, subject),
    ).fetchall()
    default_title = '학교 프린트' if core_type == 'school_print' else '학생 오답'
    items = []
    for row in rows:
        try:
            parsed_json = json.loads(row['json_text']) if row['json_text'] else {}
        except (TypeError, json.JSONDecodeError):
            parsed_json = {}
        items.append({
            'id': row['id'], 'type': core_type, 'material_type': row['material_type'],
            'title': row['title'] or row['original_name'] or default_title,
            'created_at': row['created_at'], 'uploaded_by': row['uploaded_by'], 'source': 'exam_material_sets',
            'provenance': {'school': school, 'grade': grade, 'semester': semester, 'exam': exam,
                           'exam_year': row['year'], 'material_type': row['material_type'],
                           'uploaded_by': row['uploaded_by'], 'uploaded_at': row['created_at']},
            'student_id': row['student_id'], 'student_name': row['student_name'],
            'has_original': bool(row['original_name']), 'original_name': row['original_name'],
            'original_api_path': f"/api/exam-materials/{row['id']}/original" if row['original_name'] else None,
            'has_html': bool(row['html_text']), 'html_text': row['html_text'] or None,
            'json_text': parsed_json,
        })
    return items


def _apply_context_body_budget(*item_lists) -> dict:
    """past_exams + exam_analyses + ai_work_logs 항목에 본문을 배분한다. 각 항목의 임시 키 '_body_full'(정제된 본문
    전체)을 저장 순서대로 소비하며 다음 규칙을 deterministic 하게 적용한다.

      - 항목당 최대 _CONTEXT_BODY_MAX_CHARS.
      - past_exams + ai_work_logs 합산 최대 _CONTEXT_BODY_TOTAL_BUDGET.
      - 남은 budget 이 _CONTEXT_BODY_MIN_SLICE 미만이면 본문을 조금 담지 않고 통째로 제외한다.

    각 항목에 body_text / body_included / body_truncated / body_length(원문 전체) / body_chars(실린 길이)를
    기록하고, 축약·제외된 항목을 truncated_items / omitted_items 로 명시해 silent omission 을 막는다."""
    remaining = _CONTEXT_BODY_TOTAL_BUDGET
    truncated: list = []
    omitted: list = []
    for items in item_lists:
        for item in items:
            full = item.pop('_body_full', '') or ''
            total = len(full)
            item['body_length'] = total
            if total == 0:
                item.update(body_text=None, body_included=False, body_truncated=False, body_chars=0)
                continue
            allow = min(total, _CONTEXT_BODY_MAX_CHARS, remaining)
            if allow < total and allow < _CONTEXT_BODY_MIN_SLICE:
                item.update(body_text=None, body_included=False, body_truncated=False, body_chars=0)
                omitted.append({'type': item['type'], 'id': item['id'], 'title': item['title'],
                                'body_length': total, 'reason': 'context_body_budget_exhausted'})
                continue
            body = full[:allow]
            remaining -= len(body)
            is_truncated = len(body) < total
            item.update(body_text=body, body_included=True, body_truncated=is_truncated, body_chars=len(body))
            if is_truncated:
                reason = 'per_item_char_limit' if total > _CONTEXT_BODY_MAX_CHARS and len(body) == _CONTEXT_BODY_MAX_CHARS else 'context_body_budget'
                truncated.append({'type': item['type'], 'id': item['id'], 'title': item['title'],
                                  'body_length': total, 'body_chars': len(body), 'reason': reason})
    return {
        'body_char_limit_per_item': _CONTEXT_BODY_MAX_CHARS,
        'body_char_budget_total': _CONTEXT_BODY_TOTAL_BUDGET,
        'body_chars_used': _CONTEXT_BODY_TOTAL_BUDGET - remaining,
        'body_chars_remaining': remaining,
        'truncated_items': truncated,
        'omitted_items': omitted,
    }


def _past_exam_context_items(conn, school: str, grade: str, semester: str, exam: str, subject: str = '영어') -> list:
    rows = conn.execute(
        '''SELECT m.id, m.core_type, m.material_type, m.school, m.grade, m.year, m.semester, m.exam,
                  m.title, m.original_name, m.body_text, m.body_format, m.uploaded_by, m.created_at
           FROM exam_material_sets m
           WHERE m.material_type='PAST_EXAM' AND m.school=? AND m.grade=? AND m.semester=? AND m.exam=? AND m.subject=?
           ORDER BY m.year DESC, m.id DESC''',
        (school, grade, semester, exam, subject),
    ).fetchall()
    return [{
        'id': row['id'], 'type': 'past_exam', 'material_type': 'PAST_EXAM',
        'title': row['title'] or row['original_name'] or '기출시험지', 'source': 'exam_material_sets',
        'school': row['school'], 'grade': row['grade'], 'semester': row['semester'], 'exam': row['exam'],
        'exam_year': row['year'], 'original_name': row['original_name'],
        'original_api_path': f"/api/exam-materials/{row['id']}/original",
        'has_body': bool(row['body_text']), 'body_format': row['body_format'] or None,
        'body_api_path': f"/api/exam-materials/{row['id']}/body" if row['body_text'] else None,
        'uploaded_by': row['uploaded_by'], 'uploaded_at': row['created_at'],
        'provenance': {'school': row['school'], 'grade': row['grade'], 'semester': row['semester'],
                       'exam': row['exam'], 'exam_year': row['year'], 'material_type': 'PAST_EXAM',
                       'uploaded_by': row['uploaded_by'], 'uploaded_at': row['created_at']},
        '_body_full': row['body_text'] or '',
    } for row in rows]


def _ai_work_log_context_items(conn, school: str, grade: str, semester: str, exam: str, subject: str = '영어') -> list:
    """AI 작업기록(Claude/ChatGPT 등의 작업 로그)을 Context 항목으로 담는다. PAST_EXAM과 같은
    (학교/학년/학기/시험) 조건으로 조회하고 연도별로 누적하며, 본문(body_text)을 그대로 전달해
    다음 세션에서 MCP가 이어서 읽을 수 있게 한다."""
    return _text_material_context_items(conn, 'AI_WORK_LOG', 'ai_work_log', 'AI 작업기록', school, grade, semester, exam, subject)


def _exam_analysis_context_items(conn, school: str, grade: str, semester: str, exam: str, subject: str = '영어') -> list:
    """기출 분석(중간·기말 기출의 출제 경향·문항별 분석)을 Context 항목으로 담는다. 조회 조건과 본문 전달
    방식은 AI 작업기록과 같다. PDF·HWPX·DOCX는 본문 없이 original_api_path만 노출한다."""
    return _text_material_context_items(conn, 'EXAM_ANALYSIS', 'exam_analysis', '기출 분석', school, grade, semester, exam, subject)


def _text_material_context_items(conn, material_type: str, item_type: str, fallback_title: str,
                                 school: str, grade: str, semester: str, exam: str, subject: str = '영어') -> list:
    rows = conn.execute(
        '''SELECT m.id, m.school, m.grade, m.year, m.semester, m.exam, m.title, m.original_name,
                  m.body_text, m.body_format, m.uploaded_by, m.created_at
           FROM exam_material_sets m
           WHERE m.material_type=? AND m.school=? AND m.grade=? AND m.semester=? AND m.exam=? AND m.subject=?
           ORDER BY m.year DESC, m.id DESC''',
        (material_type, school, grade, semester, exam, subject),
    ).fetchall()
    return [{
        'id': row['id'], 'type': item_type, 'material_type': material_type,
        'title': row['title'] or row['original_name'] or fallback_title, 'source': 'exam_material_sets',
        'school': row['school'], 'grade': row['grade'], 'semester': row['semester'], 'exam': row['exam'],
        'exam_year': row['year'], 'original_name': row['original_name'],
        'original_api_path': f"/api/exam-materials/{row['id']}/original",
        'has_body': bool(row['body_text']), 'body_format': row['body_format'] or None,
        'body_api_path': f"/api/exam-materials/{row['id']}/body" if row['body_text'] else None,
        'uploaded_by': row['uploaded_by'], 'uploaded_at': row['created_at'],
        'provenance': {'school': row['school'], 'grade': row['grade'], 'semester': row['semester'],
                       'exam': row['exam'], 'exam_year': row['year'], 'material_type': material_type,
                       'uploaded_by': row['uploaded_by'], 'uploaded_at': row['created_at']},
        '_body_full': row['body_text'] or '',
    } for row in rows]


def _final_deliverable_context_items(conn, kind: str, school: str, grade: str, year: int, semester: str, exam: str, subject: str = '영어') -> list:
    rows = conn.execute(
        '''SELECT id, kind, title, original_name, html_text, json_text, created_at
           FROM final_deliverables WHERE kind=? AND school=? AND grade=? AND year=? AND semester=? AND exam=? AND subject=?
           ORDER BY id DESC''',
        (kind, school, grade, year, semester, exam, subject),
    ).fetchall()
    items = []
    for row in rows:
        try:
            parsed_json = json.loads(row['json_text']) if row['json_text'] else {}
        except (TypeError, json.JSONDecodeError):
            parsed_json = {}
        html_text, html_source = row['html_text'] or None, 'saved' if row['html_text'] else None
        if not html_text:
            html_text = _final_original_html_body(conn, row['id'], row['original_name'])
            html_source = 'original' if html_text else None
        items.append({
            'id': row['id'], 'type': 'final_deliverable', 'title': row['title'] or 'FINAL 완성본',
            'created_at': row['created_at'], 'source': 'final_deliverables', 'kind': row['kind'],
            'has_original': bool(row['original_name']), 'original_name': row['original_name'],
            'has_html': bool(html_text), 'html_text': html_text, 'html_source': html_source,
            'json_text': parsed_json,
        })
    return items


def _hit_report_context_items(conn, school: str, grade: str, year: int, semester: str, exam: str, subject: str = '영어') -> list:
    """같은 시험 Context에 저장된 적중률 리포트. 지난 리포트를 다음 시험 준비·코디 답변에 참고한다."""
    rows = conn.execute(
        '''SELECT id, title, original_name, html_text, created_at FROM hit_report_deliverables
           WHERE school=? AND grade=? AND year=? AND semester=? AND exam=? AND subject=? ORDER BY id DESC''',
        (school, grade, year, semester, exam, subject),
    ).fetchall()
    return [{
        'id': row['id'], 'type': 'hit_report', 'title': row['title'] or '적중률 리포트',
        'created_at': row['created_at'], 'source': 'hit_report_deliverables',
        'has_original': bool(row['original_name']), 'has_html': bool(row['html_text']),
        'html_text': (row['html_text'] or '')[:_CONTEXT_BODY_MAX_CHARS] or None,
    } for row in rows]


def _final_original_html_body(conn, deliverable_id: int, original_name: str) -> Optional[str]:
    """html_text 없이 원본 HTML만 저장된 완성본(이미지가 base64로 들어 있어 큰 파일)은 읽을 때
    원본에서 본문을 뽑아 준다. 이미지(data URI)·script·style은 빠지고, DB 값은 바꾸지 않는다."""
    if Path(original_name or '').suffix.lower() not in ('.html', '.htm'):
        return None
    blob = conn.execute('SELECT original_blob FROM final_deliverables WHERE id=?', (deliverable_id,)).fetchone()
    data = bytes(blob['original_blob']) if blob and blob['original_blob'] else b''
    try:
        raw = data.decode('utf-8-sig')
    except UnicodeDecodeError:
        return None
    body = _sanitize_exam_html(raw).strip()
    return body[:_CONTEXT_BODY_MAX_CHARS] or None


def _question_context_items(school: str, grade: str, exam: str, subject: str = '영어') -> list:
    rows = list_questions(school=school, grade=grade, exam=exam, limit=200, subject=subject)
    return [{
        **row, 'type': 'generated_question', 'source': 'generated_questions',
        'title': f"{row.get('question_type') or '문항'} · {(row.get('stem') or '')[:60]}",
    } for row in rows]


def _generated_test_context_items(conn, school: str, grade: str, exam: str, subject: str = '영어') -> list:
    """Generated Question Store에 저장된 생성 시험을 Context 항목으로 담는다(추적성). exam이 '전체'가
    아니면 그 시험과 '전체' 저장분을 함께 본다 — 기존 Twin 매칭 우선순위와 같은 관대함을 따른다."""
    rows = conn.execute(
        'SELECT t.*, sm.title source_material_title FROM generated_tests t '
        'JOIN source_materials sm ON sm.id = t.source_material_id '
        "WHERE t.subject=? AND t.school=? AND t.grade=? AND (t.exam=? OR t.exam='전체' OR ?='전체') ORDER BY t.id DESC",
        (subject, school, grade, exam, exam),
    ).fetchall()
    items = []
    for row in rows:
        data = _generated_test_row(row)
        items.append({
            'id': data['id'], 'type': 'generated_test', 'source': 'generated_tests',
            'title': data['title'] or data['source_material_title'],
            'source_material': data['source_material_title'], 'source_page': data['source_page'],
            'test_type': data['test_type'], 'question_count': data['question_count'],
            'twin_label': data['twin_label'], 'generation_source': data['generation_source'],
            'created_at': data['created_at'],
        })
    return items


def _insight_context_items(school: str, grade: str, year: int, semester: str, exam: str, after: str = '', subject: str = '영어') -> list:
    """수업 인사이트를 Context 항목 형태(id/type/title/created_at/source)로 변환한다.
    after가 주어지면 그 시각 이후 기록만 남긴다(직보의 post_final_insights용).
    학교 선생님 힌트를 박원장 인사이트보다 먼저 보여주는 기존 화면 우선순위(sortedInsights)를 그대로 따른다."""
    rows = list_educator_insights(200, school, grade, year, semester, exam, subject)
    items = [{
        'id': row['id'], 'type': 'educator_insight', 'title': None, 'content': row['content'],
        'created_at': row['created_at'], 'source': row['source'],
    } for row in rows if not after or row['created_at'] > after]
    items.sort(key=lambda item: 0 if item['source'] == 'school_teacher' else 1)
    return items


def _stored_exam_context(school, grade, year, semester, exam, subject):
    from exam_lookup import resolve_exam_context
    match = resolve_exam_context(list_material_contexts(), school, grade, year, semester, exam, subject)
    if match:
        return tuple(match[key] for key in ('school', 'grade', 'year', 'semester', 'exam', 'subject'))
    return school, grade, year or datetime.now().year, semester, exam, subject


@app.get('/api/workspaces/final/context')
def get_final_workspace_context(school: str, grade: str, year: int | None = None, semester: str = '', exam: str = '', subject: str = '영어'):
    school, grade, year, semester, exam, subject = _stored_exam_context(school, grade, year, semester, exam, subject)
    with get_db() as conn:
        digital_twin = _match_digital_twin(conn, school, grade, exam, subject=subject)
        school_prints = _material_context_items(conn, 'school_print', school, grade, year, semester, exam, subject=subject)
        school_prints = [item for item in school_prints if item['material_type'] not in ('PAST_EXAM', 'AI_WORK_LOG', 'EXAM_ANALYSIS')]
        past_exams = _past_exam_context_items(conn, school, grade, semester, exam, subject=subject)
        exam_analyses = _exam_analysis_context_items(conn, school, grade, semester, exam, subject=subject)
        ai_work_logs = _ai_work_log_context_items(conn, school, grade, semester, exam, subject=subject)
        student_errors = _material_context_items(conn, 'student_wrong_note', school, grade, year, semester, exam, subject=subject)
        final_deliverables = _final_deliverable_context_items(conn, 'final', school, grade, year, semester, exam, subject=subject)
        generated_tests = _generated_test_context_items(conn, school, grade, exam, subject=subject)
        hit_reports = _hit_report_context_items(conn, school, grade, year, semester, exam, subject=subject)
    weekly_exam_finals = weekly_exam.final_context_items(school, grade, year, semester, exam, subject=subject)
    context_budget = _apply_context_body_budget(past_exams, exam_analyses, ai_work_logs)
    return {
        'exam_context': {'school': school, 'grade': grade, 'year': year, 'semester': semester, 'exam': exam, 'subject': subject},
        'digital_twin': digital_twin,
        'past_exams': past_exams,
        'exam_analyses': exam_analyses,
        'ai_work_logs': ai_work_logs,
        'context_budget': context_budget,
        'school_prints': school_prints,
        'student_errors': student_errors,
        'class_insights': _insight_context_items(school, grade, year, semester, exam, subject=subject),
        'generated_questions': _question_context_items(school, grade, exam, subject=subject),
        'generated_tests': generated_tests,
        'final_deliverables': final_deliverables,
        'weekly_exam_finals': weekly_exam_finals,
        'hit_report_deliverables': hit_reports,
    }


@app.get('/api/workspaces/jikbo/context')
def get_jikbo_workspace_context(school: str, grade: str, year: int | None = None, semester: str = '', exam: str = '', subject: str = '영어'):
    """직보는 학교 프린트(학습지 원본)를 근거로 만든다(2026-11 변경 — FINAL이 없어도 동작).
    학교 프린트 원본 → FINAL 완성본(있으면) → FINAL 이후 수업 인사이트 → 학생 반복 오답을 담는다.
    제작 문제/Digital Twin 전체는 담지 않는다. ready는 학교 프린트나 FINAL 중 하나라도 있으면 True."""
    school, grade, year, semester, exam, subject = _stored_exam_context(school, grade, year, semester, exam, subject)
    with get_db() as conn:
        school_prints = _material_context_items(conn, 'school_print', school, grade, year, semester, exam, subject=subject)
        school_prints = [item for item in school_prints if item['material_type'] not in ('PAST_EXAM', 'AI_WORK_LOG', 'EXAM_ANALYSIS')]
        final_items = _final_deliverable_context_items(conn, 'final', school, grade, year, semester, exam, subject=subject)
        latest_final = final_items[0] if final_items else None
        student_weaknesses = _material_context_items(conn, 'student_wrong_note', school, grade, year, semester, exam, subject=subject)
        jikbo_deliverables = _final_deliverable_context_items(conn, 'jikbo', school, grade, year, semester, exam, subject=subject)
    ready = bool(school_prints) or latest_final is not None
    post_final_insights = _insight_context_items(school, grade, year, semester, exam, subject=subject, after=latest_final['created_at']) if latest_final else []
    return {
        'exam_context': {'school': school, 'grade': grade, 'year': year, 'semester': semester, 'exam': exam, 'subject': subject},
        'ready': ready,
        'school_prints': school_prints,
        'latest_final': latest_final,
        'post_final_insights': post_final_insights,
        'student_weaknesses': student_weaknesses,
        'jikbo_deliverables': jikbo_deliverables,
    }


# ==================================================================================
# 내신 실전 제작 — 강사 문제 DB에서 선택한 문항으로 구성한 시험지를 실제로 저장한다.
# ==================================================================================

class ExamPaperCreate(BaseModel):
    title: str
    academy_name: str = ''
    teacher_name: str = ''
    question_ids: list[int] = []


@app.post('/api/exam-papers')
def create_exam_paper(payload: ExamPaperCreate):
    if not payload.question_ids:
        raise HTTPException(status_code=400, detail='저장할 문항을 강사 문제 DB에서 먼저 선택해 주세요.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        rows = conn.execute(
            f"SELECT id FROM generated_questions WHERE id IN ({','.join('?' * len(payload.question_ids))})",
            payload.question_ids,
        ).fetchall()
        valid_ids = [row['id'] for row in rows]
        if not valid_ids:
            raise HTTPException(status_code=400, detail='선택한 문항을 강사 문제 DB에서 찾지 못했습니다.')
        cursor = conn.execute(
            'INSERT INTO exam_papers (title, academy_name, teacher_name, question_ids_json, created_at) VALUES (?,?,?,?,?)',
            (payload.title.strip() or '내신 실전 시험지', payload.academy_name.strip(), payload.teacher_name.strip(), json.dumps(valid_ids), now),
        )
        return {'id': cursor.lastrowid, 'title': payload.title, 'academy_name': payload.academy_name, 'teacher_name': payload.teacher_name, 'question_ids': valid_ids, 'created_at': now}


@app.get('/api/exam-papers')
def list_exam_papers():
    with get_db() as conn:
        rows = conn.execute('SELECT * FROM exam_papers ORDER BY id DESC').fetchall()
    result = []
    for row in rows:
        item = dict(row)
        item['question_ids'] = json.loads(item.pop('question_ids_json'))
        result.append(item)
    return result


# ==================================================================================
# 내신 실전 제작 — 현재 작업 중인 시험지의 선택 문항/순서를 DB에 지속시키는 draft.
# React state에만 두지 않고 새로고침·페이지 이동 후에도 그대로 복원되도록 한다.
# ==================================================================================

class ExamDraftUpdate(BaseModel):
    title: str = ''
    academy_name: str = ''
    teacher_name: str = ''
    question_ids: list[int] = []


@app.get('/api/exam-draft')
def get_exam_draft():
    with get_db() as conn:
        row = conn.execute('SELECT * FROM exam_draft WHERE id = 1').fetchone()
    if not row:
        return {'title': '', 'academy_name': '', 'teacher_name': '', 'question_ids': []}
    return {
        'title': row['title'], 'academy_name': row['academy_name'], 'teacher_name': row['teacher_name'],
        'question_ids': json.loads(row['question_ids_json']),
    }


@app.put('/api/exam-draft')
def save_exam_draft(payload: ExamDraftUpdate):
    now = datetime.now().isoformat()
    with get_db() as conn:
        conn.execute(
            '''INSERT INTO exam_draft (id, title, academy_name, teacher_name, question_ids_json, updated_at)
               VALUES (1, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                 title = excluded.title, academy_name = excluded.academy_name,
                 teacher_name = excluded.teacher_name, question_ids_json = excluded.question_ids_json,
                 updated_at = excluded.updated_at''',
            (payload.title, payload.academy_name, payload.teacher_name, json.dumps(payload.question_ids), now),
        )
    return {'ok': True}


# ==================================================================================
# 내신 실전 제작 — 오피스 2007(.docx) 문제지/정답지 내보내기
# ==================================================================================

_UNDERLINE_RE = re.compile(r'\[\[u\]\](.*?)\[\[/u\]\]', re.DOTALL)
_OPTION_MARKS = ['①', '②', '③', '④', '⑤']


def _render_markup_segments(text: str):
    """[[u]]...[[/u]] 형태로 저장된 밑줄 마크업을 (텍스트, 밑줄여부) 세그먼트 목록으로 변환한다."""
    text = text or ''
    segments: list[tuple[str, bool]] = []
    pos = 0
    for m in _UNDERLINE_RE.finditer(text):
        if m.start() > pos:
            segments.append((text[pos:m.start()], False))
        segments.append((m.group(1), True))
        pos = m.end()
    if pos < len(text):
        segments.append((text[pos:], False))
    if not segments:
        segments.append(('', False))
    return [(seg.replace('[[u]]', '').replace('[[/u]]', ''), underline) for seg, underline in segments]


def _set_korean_font(run, name: str = '맑은 고딕'):
    run.font.name = name
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn('w:rFonts'))
    if rfonts is None:
        rfonts = OxmlElement('w:rFonts')
        rpr.append(rfonts)
    rfonts.set(qn('w:eastAsia'), name)


def _add_markup_run(paragraph, text: str, bold: bool = False):
    for seg_text, underline in _render_markup_segments(text):
        if not seg_text:
            continue
        run = paragraph.add_run(seg_text)
        run.bold = bold
        run.underline = underline
        _set_korean_font(run)
    return paragraph


def _set_columns(section, num: int = 1):
    """섹션 본문을 num단으로 설정한다 (1=단일 칼럼, 2=신문형 2단)."""
    sect_pr = section._sectPr
    cols = sect_pr.find(qn('w:cols'))
    if cols is None:
        cols = OxmlElement('w:cols')
        sect_pr.append(cols)
    cols.set(qn('w:num'), str(num))
    if num > 1:
        cols.set(qn('w:space'), '425')  # 칼럼 사이 간격(약 0.3인치)
    elif qn('w:space') in cols.attrib:
        del cols.attrib[qn('w:space')]


def _configure_a4_section(section, columns: int = 1):
    """문제11(6차): A4 용지 크기와 여백을 명시적으로 지정한다 (python-docx 기본값은 Letter이므로
    A4로 맞춰야 한다). 문제지 본문은 2단, 표지/정답 섹션은 1단으로 재사용한다."""
    section.page_width = Mm(210)
    section.page_height = Mm(297)
    section.top_margin = Mm(15)
    section.bottom_margin = Mm(15)
    section.left_margin = Mm(14)
    section.right_margin = Mm(14)
    _set_columns(section, columns)


def _new_docx_with_korean_style() -> Document:
    doc = Document()
    normal = doc.styles['Normal']
    normal.font.name = '맑은 고딕'
    normal.font.size = Pt(10)
    rpr = normal.element.get_or_add_rPr()
    rfonts = rpr.find(qn('w:rFonts'))
    if rfonts is None:
        rfonts = OxmlElement('w:rFonts')
        rpr.append(rfonts)
    rfonts.set(qn('w:eastAsia'), '맑은 고딕')
    _configure_a4_section(doc.sections[0], columns=1)
    return doc


def _start_section(doc: Document, columns: int, new_page: bool):
    """문제11(6차): 표지(1단) → 본문(2단) → 정답(1단, 새 페이지)처럼 구간별로 칼럼 수가
    다른 섹션을 이어붙인다. new_page=True면 항상 새 페이지에서 시작한다(명시적 page_break 불필요)."""
    section = doc.add_section(WD_SECTION.NEW_PAGE if new_page else WD_SECTION.CONTINUOUS)
    _configure_a4_section(section, columns=columns)
    return section


def _add_doc_heading(doc: Document, title: str, subtitle: str, label: str):
    heading = doc.add_paragraph()
    heading.alignment = WD_ALIGN_PARAGRAPH.CENTER
    heading_run = heading.add_run(title or '문제지')
    heading_run.bold = True
    heading_run.font.size = Pt(18)
    _set_korean_font(heading_run)

    if subtitle:
        sub = doc.add_paragraph()
        sub.alignment = WD_ALIGN_PARAGRAPH.CENTER
        sub_run = sub.add_run(subtitle)
        sub_run.font.size = Pt(11)
        _set_korean_font(sub_run)

    label_p = doc.add_paragraph()
    label_p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    label_run = label_p.add_run(label)
    label_run.bold = True
    _set_korean_font(label_run)


def _build_question_section(doc: Document, questions: list[dict]):
    """문제지 섹션. 객관식 선택지는 ①~⑤ 각각 별도 문단(줄)으로 추가한다
    (한 문단에 이어 붙이지 않는다)."""
    for idx, q in enumerate(questions, start=1):
        head = doc.add_paragraph()
        num_run = head.add_run(f"{idx}. [{q.get('score', 0)}점]  ")
        num_run.bold = True
        _set_korean_font(num_run)
        _add_markup_run(head, q.get('stem', ''))

        if q.get('source_text'):
            src = doc.add_paragraph()
            _add_markup_run(src, q.get('source_text', ''))

        if q.get('q_kind') == 'sa':
            conditions = q.get('conditions') or []
            if conditions:
                cond_p = doc.add_paragraph()
                cond_run = cond_p.add_run('조건: ' + ' / '.join(conditions))
                _set_korean_font(cond_run)
            blank = doc.add_paragraph()
            blank_run = blank.add_run('답: ______________________________________________________')
            _set_korean_font(blank_run)
        else:
            options = q.get('options') or []
            for i, opt in enumerate(options):
                opt_p = doc.add_paragraph()
                mark = _OPTION_MARKS[i] if i < len(_OPTION_MARKS) else str(i + 1)
                mark_run = opt_p.add_run(f"{mark} ")
                _set_korean_font(mark_run)
                _add_markup_run(opt_p, opt)
        doc.add_paragraph('')


def _build_answer_section(doc: Document, questions: list[dict]):
    """정답 섹션. 요청하신 형태(예: "1. ③")대로 문항 번호당 한 줄씩 정답만 간단히 표시한다."""
    for idx, q in enumerate(questions, start=1):
        line = doc.add_paragraph()
        num_run = line.add_run(f"{idx}. ")
        num_run.bold = True
        _set_korean_font(num_run)
        if q.get('q_kind') == 'sa':
            ans_run = line.add_run(f"모범답안: {q.get('sample_answer', '') or '-'}")
        else:
            answer_idx = sorted(set(q.get('answer') or []))
            labels = ', '.join(_OPTION_MARKS[a - 1] if 1 <= a <= len(_OPTION_MARKS) else str(a) for a in answer_idx)
            ans_run = line.add_run(labels or '-')
        ans_run.bold = True
        _set_korean_font(ans_run)
        if q.get('q_kind') == 'sa' and q.get('grading_rule'):
            rule_p = doc.add_paragraph()
            rule_run = rule_p.add_run(f"    채점 기준: {q.get('grading_rule', '')}")
            rule_run.font.size = Pt(9.5)
            _set_korean_font(rule_run)


def _build_combined_exam_document(meta: dict, questions: list[dict]) -> Document:
    """ZIP으로 문제지·정답지 두 파일을 나눠 만들던 방식을 폐지하고, 문제지(A4, 2단) 마지막에
    새 섹션(1단)으로 정답을 이어붙인 단일 .docx(오피스 2007 호환) 하나만 생성한다."""
    doc = _new_docx_with_korean_style()  # 표지: 1단
    subtitle = ' · '.join(filter(None, [meta.get('academy_name', ''), meta.get('teacher_name', '')]))
    _add_doc_heading(doc, meta.get('title') or '내신 실전 시험지', subtitle, '문제지')

    _start_section(doc, columns=2, new_page=False)  # 본문: 2단 (표지 바로 아래에서 이어짐)
    _build_question_section(doc, questions)

    _start_section(doc, columns=1, new_page=True)  # 정답: 새 페이지, 1단
    answer_label = doc.add_paragraph()
    answer_label.alignment = WD_ALIGN_PARAGRAPH.CENTER
    answer_label_run = answer_label.add_run('정답')
    answer_label_run.bold = True
    answer_label_run.font.size = Pt(15)
    _set_korean_font(answer_label_run)
    doc.add_paragraph('')
    _build_answer_section(doc, questions)

    footer = doc.add_paragraph()
    footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
    footer_run = footer.add_run(subtitle)
    footer_run.font.size = Pt(9)
    _set_korean_font(footer_run)
    return doc


def _build_wrong_note_combined_document(title: str, subtitle: str, notes: list[dict], document_label: str = '오답 복습 문제') -> Document:
    """문제9~11(6차): 학생이 선택한 오답 기록 여러 개를 하나의 통합 오답 복습 문제지로 만든다.
    내신 실전 제작(_build_combined_exam_document)과 동일한 A4/2단/맑은 고딕 10pt/페이지 나누기
    helper(_new_docx_with_korean_style, _start_section, _add_doc_heading, _set_korean_font,
    _add_markup_run)를 그대로 재사용한다 — 새로운 스타일 체계를 만들지 않는다."""
    doc = _new_docx_with_korean_style()
    _add_doc_heading(doc, title, subtitle, document_label)

    _start_section(doc, columns=2, new_page=False)
    for idx, note in enumerate(notes, start=1):
        head = doc.add_paragraph()
        num_run = head.add_run(f"{idx}. ")
        num_run.bold = True
        _set_korean_font(num_run)
        if note.get('question_type'):
            type_run = head.add_run(f"[{note['question_type']}]  ")
            type_run.bold = True
            _set_korean_font(type_run)
        if note.get('title'):
            _add_markup_run(head, note['title'])
        body = doc.add_paragraph()
        _add_markup_run(body, note.get('wrong_text', ''))
        doc.add_paragraph('')

    _start_section(doc, columns=1, new_page=True)
    answer_label = doc.add_paragraph()
    answer_label.alignment = WD_ALIGN_PARAGRAPH.CENTER
    answer_label_run = answer_label.add_run('정답')
    answer_label_run.bold = True
    answer_label_run.font.size = Pt(15)
    _set_korean_font(answer_label_run)
    doc.add_paragraph('')
    for idx, note in enumerate(notes, start=1):
        line = doc.add_paragraph()
        num_run = line.add_run(f"{idx}. ")
        num_run.bold = True
        _set_korean_font(num_run)
        ans_run = line.add_run(note.get('answer_text') or '-')
        ans_run.bold = True
        _set_korean_font(ans_run)

    footer = doc.add_paragraph()
    footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
    footer_run = footer.add_run(subtitle)
    footer_run.font.size = Pt(9)
    _set_korean_font(footer_run)
    return doc


class ExamExportRequest(BaseModel):
    title: str = ''
    academy_name: str = ''
    teacher_name: str = ''
    question_ids: list[int] = []


@app.post('/api/exam-papers/export-docx')
def export_exam_docx(payload: ExamExportRequest):
    """선택된 전체 문항을 기준으로 문제지 + 정답을 하나의 오피스 2007(.docx) 파일로 내보낸다.
    각 문항은 강사 문제 DB(generated_questions)에 저장된 전체 데이터(지문/발문/선택지/조건/정답 등)를
    그대로 불러와 렌더링한다 — 실전 제작 화면에서 별도로 재구성하지 않는다."""
    if not payload.question_ids:
        raise HTTPException(status_code=400, detail='내보낼 문항을 먼저 선택해 주세요.')
    with get_db() as conn:
        rows = conn.execute(
            f"SELECT * FROM generated_questions WHERE id IN ({','.join('?' * len(payload.question_ids))})",
            payload.question_ids,
        ).fetchall()
    by_id = {row['id']: dict(row) for row in rows}
    ordered = [by_id[qid] for qid in payload.question_ids if qid in by_id]
    if not ordered:
        raise HTTPException(status_code=400, detail='선택한 문항을 강사 문제 DB에서 찾지 못했습니다.')

    questions = []
    for row in ordered:
        questions.append({
            'score': row.get('score', 0),
            'stem': row.get('stem', ''),
            'source_text': row.get('source_text', ''),
            'q_kind': row.get('q_kind', 'mc'),
            'options': json.loads(row.get('options_json') or '[]'),
            'answer': json.loads(row.get('answer_json') or '[]'),
            'conditions': json.loads(row.get('conditions_json') or '[]'),
            'sample_answer': row.get('sample_answer', ''),
            'grading_rule': row.get('grading_rule', ''),
        })
    meta = {
        'title': payload.title.strip() or '내신 실전 시험지',
        'academy_name': payload.academy_name.strip(),
        'teacher_name': payload.teacher_name.strip(),
    }
    doc = _build_combined_exam_document(meta, questions)

    export_dir = WORKSPACE / 'data' / 'exports'
    export_dir.mkdir(parents=True, exist_ok=True)
    safe_title = re.sub(r'[\\/:*?"<>|]', '_', meta['title']) or '내신_실전_시험지'
    doc_path = export_dir / 'exam-combined.docx'
    doc.save(doc_path)
    return FileResponse(
        doc_path,
        media_type='application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        filename=f'{safe_title}.docx',
    )


# ==================================================================================
# 학생 프로필 — 이름/학교/학년/학기/시험(중간·기말)만 저장한다.
# ==================================================================================

class StudentCreate(BaseModel):
    name: str
    school: str = ''
    grade: str = ''
    semester: str = ''
    exam_type: str = ''


@app.post('/api/students')
def create_student(payload: StudentCreate):
    if not payload.name.strip():
        raise HTTPException(status_code=400, detail='학생 이름을 입력해 주세요.')
    now = datetime.now().strftime('%Y.%m.%d %H:%M')
    with get_db() as conn:
        cursor = conn.execute(
            'INSERT INTO students (name, school, grade, semester, exam_type, created_at) VALUES (?,?,?,?,?,?)',
            (payload.name.strip(), payload.school.strip(), payload.grade.strip(), payload.semester.strip(), payload.exam_type.strip(), now),
        )
        row = conn.execute('SELECT * FROM students WHERE id = ?', (cursor.lastrowid,)).fetchone()
        return dict(row)


@app.get('/api/students')
def list_students():
    with get_db() as conn:
        rows = conn.execute('SELECT * FROM students ORDER BY id DESC').fetchall()
        return [dict(row) for row in rows]


@app.delete('/api/students/{student_id}')
def delete_student(student_id: int):
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM students WHERE id = ?', (student_id,)).fetchone():
            raise HTTPException(status_code=404, detail='학생을 찾을 수 없습니다.')
        conn.execute('DELETE FROM student_wrong_notes WHERE student_id = ?', (student_id,))
        conn.execute('DELETE FROM students WHERE id = ?', (student_id,))
    return {'ok': True}


# ==================================================================================
# 오답 사진/PDF → 텍스트 추출 2차 정리 (Gemini).
# 1차 브라우저 추출(PDF 텍스트 레이어 + 필요 시 OCR)로 얻은 원문을, 요약·재작성 없이
# 원본 시험지 구조(문제 번호/지문/발문/선택지/밑줄/채점 표시 등) 그대로 정돈만 한다.
# 사용자에게 별도 API Key 입력 UI를 새로 만들지 않고, 이미 앱에 설정되어 있는 Gemini 키를 그대로 사용한다.
# ==================================================================================

class OcrCleanRequest(BaseModel):
    api_key: str = ''
    raw_text: str


class PassageRequest(BaseModel):
    api_key: str = ''
    source_text: str


# 2027학년도 6월 모의평가 18~45번을 기준으로 한 번호별 표준 유형이다.
# 번호는 1차 힌트이고, 저장 시 발문/문항 구조를 함께 검사해 불일치를 별도 기록한다.
CSAT_TYPE_RANGES = [
    ((18,), 'purpose', '목적', ('목적으로', 'purpose')),
    ((19,), 'emotion', '심경', ('심경', 'mood', 'feeling')),
    ((20,), 'claim', '주장', ('주장', 'claim')),
    ((21,), 'implication', '함축 의미', ('의미하는', '함축', 'imply')),
    ((22,), 'main_idea', '요지', ('요지', 'main idea')),
    ((23,), 'topic', '주제', ('주제로', 'topic')),
    ((24,), 'title', '제목', ('제목', 'title')),
    ((25,), 'chart', '도표', ('도표', 'graph', 'chart')),
    ((26,), 'content_match', '내용 일치·불일치', ('내용과 일치', '내용과 일치하지')),
    ((27, 28), 'notice', '안내문', ('안내문', 'event', 'competition')),
    ((29,), 'grammar', '어법', ('어법', 'grammar')),
    ((30,), 'vocabulary', '어휘', ('낱말', '어휘', '문맥상 적절하지', 'word')),
    ((31, 32, 33, 34), 'blank', '빈칸', ('빈칸', 'blank')),
    ((35,), 'irrelevant', '무관 문장', ('관계 없는', '무관')),
    ((36, 37), 'order', '글의 순서', ('순서', 'order')),
    ((38, 39), 'insertion', '문장 삽입', ('들어가기에', '삽입')),
    ((40,), 'summary', '요약', ('요약', 'summary')),
    ((41, 42), 'long_complex', '장문 복합', ('41', '42', '윗글')),
    ((43, 44, 45), 'long_sequence_reference_content', '장문 순서·지칭·내용', ('43', '44', '45', '윗글')),
]
HALF_FEATURED_NUMBERS = {21, 24, 29, 30, *range(31, 35), *range(36, 43)}


def csat_type_for_number(question_no: int) -> dict:
    for numbers, type_id, name, signals in CSAT_TYPE_RANGES:
        if question_no in numbers:
            return {'id': type_id, 'name': name, 'signals': signals}
    return {'id': 'other', 'name': '기타', 'signals': ()}


def classify_csat_question(question_no: int, prompt: str, choices: list[str]) -> dict:
    expected = csat_type_for_number(question_no)
    haystack = f"{prompt} {' '.join(choices)}".lower()
    matched = any(signal.lower() in haystack for signal in expected['signals'])
    # 복합문항은 그룹 발문이 한 번만 나올 수 있어 보기 5개 또는 번호 표기도 구조 신호로 인정한다.
    if question_no >= 41 and len(choices) == 5:
        matched = True
    return {
        'type_id': expected['id'], 'type_name': expected['name'],
        'type_mismatch': not matched,
        'mismatch_reason': '' if matched else f"{question_no}번 표준 유형({expected['name']})과 발문/구조 신호가 일치하지 않습니다.",
    }


def classify_csat_prompt(prompt: str, choices: list[str] | None = None) -> dict:
    """발문만으로 분류하되 같은 유형의 여러 수능 번호 중 하나를 임의 선택하지 않는다."""
    # Choice prose routinely contains words such as ``event`` or ``purpose`` and
    # must not override the actual instruction. Classification is prompt-scoped.
    haystack = prompt.lower()
    matches = []
    for numbers, type_id, name, signals in CSAT_TYPE_RANGES:
        if any(signal.lower() in haystack for signal in signals):
            matches.append({'numbers': list(numbers), 'id': type_id, 'name': name})
    if len(matches) > 1:
        singleton = [item for item in matches if len(item['numbers']) == 1]
        if len(singleton) == 1:
            matches = singleton
    if len(matches) > 1:
        exact = [item for item in matches if item['id'] in ('grammar', 'vocabulary', 'blank', 'order', 'insertion', 'summary')]
        if len(exact) == 1:
            matches = exact
    if len(matches) != 1:
        return {'type_id': 'review', 'type_name': 'REVIEW', 'candidate_numbers': [],
                'classification_status': 'review', 'classification_reason': '발문 규칙으로 수능 번호 유형을 하나로 판별하지 못했습니다.'}
    match = matches[0]
    candidates = match['numbers']
    return {'type_id': match['id'], 'type_name': match['name'], 'candidate_numbers': candidates,
            'classification_status': 'classified' if len(candidates) == 1 else 'review',
            'classification_reason': '' if len(candidates) == 1 else f"{','.join(map(str, candidates))}번이 같은 발문 유형이므로 정확한 번호를 검수해 주세요."}


def _html_text(fragment: str) -> str:
    import html
    value = re.sub(r'(?is)<(?:script|style)\b.*?</(?:script|style)>', ' ', fragment)
    value = re.sub(r'(?i)<br\s*/?>', '\n', value)
    value = re.sub(r'(?i)</(?:p|div|li|h[1-6]|section|article)>', '\n', value)
    return re.sub(r'[ \t]+', ' ', html.unescape(re.sub(r'(?s)<[^>]+>', ' ', value))).strip()


def _first_html_part(fragment: str, class_names: tuple[str, ...], tags: str = r'[a-z][\w:-]*') -> str:
    names = '|'.join(re.escape(name) for name in class_names)
    pattern = rf'(?is)<(?P<tag>{tags})\b[^>]*class=["\'][^"\']*\b(?:{names})\b[^"\']*["\'][^>]*>(?P<body>.*?)</(?P=tag)>'
    found = re.search(pattern, fragment)
    return found.group('body').strip() if found else ''


def _question_html_fragments(html_text: str):
    """Yield balanced top-level question containers without truncating nested divs."""
    tag_pattern = re.compile(r'(?is)<(?P<closing>/)?(?P<tag>article|section|div)\b(?P<attrs>[^>]*)>')
    tokens = list(tag_pattern.finditer(html_text))
    for position, token in enumerate(tokens):
        if token.group('closing'):
            continue
        attrs = token.group('attrs')
        marked = re.search(r'(?i)data-question-no\s*=', attrs) or re.search(
            r'(?i)class\s*=\s*["\'][^"\']*\b(?:question|q)\b', attrs)
        if not marked:
            continue
        tag, depth = token.group('tag').lower(), 1
        for end in tokens[position + 1:]:
            if end.group('tag').lower() != tag:
                continue
            depth += -1 if end.group('closing') else 1
            if depth == 0:
                yield html_text[token.start():end.end()], attrs
                break


def split_csat_html(html_text: str) -> list[dict]:
    """Editable HTML을 보수적으로 분리하고 인식한 원문 fragment를 그대로 보존한다."""
    questions = []
    for index, (fragment, attrs) in enumerate(_question_html_fragments(html_text), start=1):
        number_match = re.search(r'(?i)data-(?:source-)?question-no\s*=\s*["\']?(\d{1,2})', attrs)
        visible = _html_text(fragment)
        if not number_match:
            number_match = re.search(r'^\s*(\d{1,2})\s*[.\)]', visible)
        source_no = int(number_match.group(1)) if number_match else index
        prompt_html = _first_html_part(fragment, ('prompt', 'stem', 'instruction'))
        if not prompt_html:
            heading = re.search(r'(?is)<(?:h[1-6]|p)\b[^>]*>(.*?)</(?:h[1-6]|p)>', fragment)
            prompt_html = heading.group(1) if heading else ''
        prompt = re.sub(r'^\s*\d{1,2}\s*[.\)]\s*', '', _html_text(prompt_html))
        passage_html = _first_html_part(fragment, ('passage', 'source-text', 'reading'))
        choices_html = _first_html_part(fragment, ('choices', 'options'))
        choices = [_html_text(item) for item in re.findall(r'(?is)<li\b[^>]*>(.*?)</li>', choices_html or fragment)]
        answer_html = _first_html_part(fragment, ('answer', 'correct-answer'))
        explanation_html = _first_html_part(fragment, ('explanation', 'solution', 'commentary'))
        classification = classify_csat_prompt(prompt, choices)
        questions.append({
            'source_question_no': source_no,
            'question_no': classification['candidate_numbers'][0] if len(classification['candidate_numbers']) == 1 else 0,
            'csat_type_id': classification['type_id'], 'csat_type_name': classification['type_name'],
            'stem': prompt, 'prompt': prompt, 'passage': _html_text(passage_html), 'choices': choices,
            'answer': _html_text(answer_html), 'explanation': _html_text(explanation_html),
            'question_html': fragment, 'explanation_html': explanation_html, **classification,
        })
    return questions


CSAT_JSON_TYPE_ALIASES = {
    '목적': ('purpose', '목적', [18]), '심경': ('emotion', '심경', [19]),
    '주장': ('claim', '필자의 주장', [20]), '함축 의미': ('implication', '함축 의미', [21]),
    '요지': ('main_idea', '요지', [22]), '주제': ('topic', '주제', [23]), '제목': ('title', '제목', [24]),
    '도표': ('chart', '도표', [25]), '내용 일치': ('content_match', '내용 일치·불일치', [26]),
    '내용 불일치': ('content_match', '내용 일치·불일치', [26]), '안내문': ('notice', '안내문', [27, 28]),
    '어법': ('grammar', '어법', [29]),
    '어휘': ('vocabulary', '어휘', [30]), '빈칸': ('blank', '빈칸 추론', [31, 32, 33, 34]),
    '무관한 문장': ('irrelevant', '무관한 문장', [35]), '순서': ('order', '글의 순서', [36, 37]),
    '문장 삽입': ('insertion', '문장 삽입', [38, 39]), '삽입': ('insertion', '문장 삽입', [38, 39]),
    '요약': ('summary', '요약문 완성', [40]), '장문': ('long_complex', '장문', [41, 42, 43, 44, 45]),
    '공통지문': ('long_complex', '장문', [41, 42, 43, 44, 45]),
}


def _normalise_csat_problem_choices(problem: dict, raw_choices: object) -> tuple[dict, list[str]]:
    """Normalize the production V1 layout where choices trail the passage.

    Only a final, sequential circled-number block is extracted. Digits elsewhere
    in the passage are never considered. The original problem remains available
    as ``source_problem`` in raw_json and the source file is retained verbatim.
    """
    if isinstance(raw_choices, list) and raw_choices:
        return {**problem, 'choices': raw_choices}, [str(choice) for choice in raw_choices]
    passage = str(problem.get('passage') or '')
    markers = '①②③④⑤'
    markup = problem.get('markup') if isinstance(problem.get('markup'), list) else []
    # In insertion and underlined-word questions, the source markup is itself the
    # explicit option model. Preserve it instead of inventing text choices.
    for item in markup:
        if not isinstance(item, dict):
            continue
        values = item.get('labels') if item.get('type') == 'insertion_positions' else \
            item.get('tokens') if item.get('type') == 'underline_targets' else None
        if isinstance(values, list) and len(values) >= 2 and all(str(value).strip() for value in values):
            choices = [str(value) for value in values]
            return {**problem, 'choices': choices}, choices

    occurrences = [(match.start(), markers.index(match.group()) + 1)
                   for match in re.finditer(r'[①②③④⑤]', passage)]
    selected = None
    for position, (offset, marker_no) in enumerate(occurrences):
        tail = occurrences[position:]
        numbers = [number for _, number in tail]
        if marker_no == 1 and numbers == list(range(1, len(numbers) + 1)) and len(numbers) >= 2:
            selected = (offset, tail)
    if selected is None:
        return dict(problem), []
    start_offset, tail = selected
    choices = []
    for position, (offset, _) in enumerate(tail):
        end = tail[position + 1][0] if position + 1 < len(tail) else len(passage)
        choices.append(passage[offset:end].strip())
    normalized = {**problem, 'passage': passage[:start_offset].rstrip(), 'choices': choices}
    return normalized, choices


def _parse_csat_number_spec(value: object) -> list[int]:
    """Parse only an explicit CSAT-number field; never mine numbers from prose."""
    if value is None or value == '' or isinstance(value, bool):
        return []
    if isinstance(value, int):
        numbers = [value]
    elif isinstance(value, list):
        if not value or any(isinstance(item, bool) or not isinstance(item, int) for item in value):
            return []
        numbers = value
    elif isinstance(value, str):
        source = value.strip()
        range_match = re.fullmatch(r'(\d{1,2})\s*[-~～〜–—]\s*(\d{1,2})', source)
        if range_match:
            start, end = map(int, range_match.groups())
            if start > end:
                return []
            numbers = list(range(start, end + 1))
        elif re.fullmatch(r'\d{1,2}(?:\s*[·.,]\s*\d{1,2})+', source):
            numbers = [int(item) for item in re.split(r'\s*[·.,]\s*', source)]
        elif re.fullmatch(r'\d{1,2}', source):
            numbers = [int(source)]
        else:
            return []
    else:
        return []
    return numbers if len(numbers) == len(set(numbers)) and all(18 <= number <= 45 for number in numbers) else []


def _normalise_csat_json_question(raw: dict, inherited: dict, index: int) -> dict:
    if not isinstance(raw, dict):
        raise ValueError('문항은 JSON object여야 합니다.')
    problem = raw.get('problem') or {}
    if not isinstance(problem, dict):
        raise ValueError('problem은 JSON object여야 합니다.')
    source_no = int(raw.get('source_question_no', raw.get('number', index)) or index)
    source_number_raw = next((raw[key] for key in ('csat_question_no', 'question_no', 'question_number')
                              if raw.get(key) not in (None, '')), '')
    declared_numbers = _parse_csat_number_spec(source_number_raw)
    explicit_no = declared_numbers[0] if len(declared_numbers) == 1 else 0
    supplied_type = str(raw.get('type') or raw.get('csat_question_type') or '').strip()
    alias = CSAT_JSON_TYPE_ALIASES.get(supplied_type)
    instruction = str(problem.get('instruction', raw.get('instruction', raw.get('prompt', raw.get('stem', '')))) or '')
    raw_choices = problem.get('choices', raw.get('choices', [])) or []
    if not isinstance(raw_choices, list):
        raise ValueError('problem.choices는 array여야 합니다.')
    normalized_problem, choices = _normalise_csat_problem_choices(problem, raw_choices)
    passage = str(normalized_problem.get('passage', raw.get('passage', '')) or '')
    if explicit_no:
        classified = classify_csat_question(explicit_no, instruction, choices)
        classification_status = 'review' if classified['type_mismatch'] else 'classified'
        candidates = [explicit_no]
        candidate_source = 'explicit'
    elif len(declared_numbers) > 1:
        standards = [csat_type_for_number(number) for number in declared_numbers]
        same_type = len({item['id'] for item in standards}) == 1
        classified = {
            'type_id': standards[0]['id'] if same_type else 'review',
            'type_name': standards[0]['name'] if same_type else 'REVIEW',
            'type_mismatch': not same_type,
            'mismatch_reason': '' if same_type else '복합 수능번호가 서로 다른 표준 유형에 걸쳐 있습니다.',
        }
        candidates = declared_numbers
        classification_status = 'review'
        candidate_source = 'declared'
    elif alias:
        type_id, type_name, candidates = alias
        explicit_no = candidates[0] if len(candidates) == 1 else 0
        classified = {'type_id': type_id, 'type_name': type_name, 'type_mismatch': False,
                      'mismatch_reason': '' if explicit_no else f'{supplied_type} 유형의 표준 번호 {candidates} 중 하나를 확인해 주세요.'}
        classification_status = 'classified' if explicit_no else 'review'
        candidate_source = 'mapping'
    else:
        prompt_classification = classify_csat_prompt(instruction, choices)
        candidates = prompt_classification['candidate_numbers']
        explicit_no = candidates[0] if len(candidates) == 1 else 0
        classified = {'type_id': prompt_classification['type_id'], 'type_name': prompt_classification['type_name'],
                      'type_mismatch': prompt_classification['classification_status'] == 'review',
                      'mismatch_reason': prompt_classification['classification_reason']}
        classification_status = prompt_classification['classification_status']
        candidate_source = 'mapping'
    markup = normalized_problem.get('markup', raw.get('markup', [])) or []
    if not isinstance(markup, list) or any(not isinstance(item, dict) for item in markup):
        raise ValueError('problem.markup은 object array여야 합니다.')
    return {
        'source_question_no': source_no, 'source_question_number_raw': source_number_raw,
        'question_no': explicit_no,
        'csat_type_id': classified['type_id'], 'csat_type_name': classified['type_name'],
        'stem': instruction, 'prompt': instruction, 'passage': passage, 'choices': choices,
        'answer': str(raw.get('answer', '') or ''), 'explanation': str(raw.get('explanation', '') or ''),
        'problem': normalized_problem, 'source_problem': problem, 'markup': markup,
        'group_label': str(raw.get('group_label') or raw.get('common_passage_id') or problem.get('shared_group') or ''),
        'common_passage_id': str(raw.get('common_passage_id') or problem.get('shared_group') or ''),
        'classification_status': classification_status, 'candidate_numbers': candidates,
        'candidate_source': candidate_source,
        'classification_reason': classified['mismatch_reason'], **classified,
        '_source_metadata': inherited,
    }


def _resolve_csat_candidate_runs(questions: list[dict]) -> None:
    """Assign an explicit standard candidate range to its complete source-order run.

    Examples are the four blank questions (31–34), two order questions (36–37),
    and two insertion questions (38–39). This uses classifier-declared standard
    mappings, never common-passage group size. Explicit individual numbers win.
    """
    index = 0
    while index < len(questions):
        question = questions[index]
        if question.get('question_no'):
            index += 1
            continue
        candidates = question.get('candidate_numbers') or []
        type_id = question.get('csat_type_id')
        end = index + 1
        while end < len(questions) and not questions[end].get('question_no') \
                and questions[end].get('csat_type_id') == type_id \
                and questions[end].get('candidate_numbers') == candidates:
            end += 1
        group = questions[index:end]
        if len(candidates) == len(group) and len(group) > 1:
            for item, number in zip(group, candidates):
                standard = csat_type_for_number(number)
                item.update({
                    'question_no': number, 'csat_type_id': standard['id'], 'csat_type_name': standard['name'],
                    'type_id': standard['id'], 'type_name': standard['name'], 'candidate_numbers': [number],
                    'classification_status': 'classified', 'classification_reason': '',
                    'type_mismatch': False, 'mismatch_reason': '',
                })
        index = end


def _csat_json_review_reason(question: dict) -> str:
    number = int(question.get('question_no') or 0)
    if not 18 <= number <= 45:
        return '유효한 수능 문항 번호가 필요합니다.'
    if question.get('classification_status') == 'review' or question.get('type_mismatch') or question.get('csat_type_id') == 'review':
        return question.get('classification_reason') or question.get('mismatch_reason') or '표준 유형 검수가 필요합니다.'
    problem = question.get('problem') if isinstance(question.get('problem'), dict) else {}
    if not str(problem.get('instruction') or question.get('prompt') or '').strip() and not str(problem.get('passage') or question.get('passage') or '').strip():
        return '문제 발문 또는 본문이 필요합니다.'
    choices = problem.get('choices', question.get('choices'))
    if not isinstance(choices, list) or not any(str(choice).strip() for choice in choices):
        return '객관식 선택지가 필요합니다.'
    if not str(question.get('answer') or '').strip():
        return '정답이 필요합니다.'
    return ''


def parse_csat_question_json(value: object, ui_source_kind: str = '', ui_metadata: dict | None = None) -> list[dict]:
    """Map CSAT Question JSON Standard V1 (single or multi-round) without rewriting content."""
    if not isinstance(value, dict):
        raise ValueError('최상위 JSON은 object여야 합니다.')
    schema = str(value.get('schema') or '')
    if schema and schema != 'buildit.csat.question.v1':
        raise ValueError('지원하지 않는 schema입니다. buildit.csat.question.v1을 사용해 주세요.')
    base = {
        'source_kind': str(ui_source_kind or value.get('source_kind') or '').lower(),
        'source_title': str((ui_metadata or {}).get('title') or value.get('exam_name') or ''),
        'source_year': str((ui_metadata or {}).get('year') or value.get('year') or ''),
        'source_round': str((ui_metadata or {}).get('round') or value.get('round') or ''),
    }
    rounds = value.get('rounds')
    groups = rounds if isinstance(rounds, list) else [value]
    parsed = []
    for round_index, group in enumerate(groups, start=1):
        if not isinstance(group, dict):
            raise ValueError(f'{round_index}번째 회차는 object여야 합니다.')
        metadata = {
            'source_kind': str(group.get('source_kind') or base['source_kind']).lower(),
            'source_title': str(group.get('exam_name') or group.get('title') or base['source_title']),
            'source_year': str(group.get('year') or base['source_year']),
            'source_round': str(group.get('round') or base['source_round'] or round_index),
        }
        if metadata['source_kind'] not in ('half', 'full', 'wrong', 'daily'):
            raise ValueError('source_kind는 HALF/FULL/WRONG/DAILY 중 하나여야 합니다.')
        questions = group.get('questions')
        if not isinstance(questions, list) or not questions:
            raise ValueError(f'{metadata["source_round"]}회차에 questions가 없습니다.')
        round_questions = [_normalise_csat_json_question(raw, metadata, index)
                           for index, raw in enumerate(questions, start=1)]
        _resolve_csat_candidate_runs(round_questions)
        parsed.extend(round_questions)
    return parsed


def _extract_hwpx_text(data: bytes) -> str:
    try:
        from xml.etree import ElementTree
        with zipfile.ZipFile(__import__('io').BytesIO(data)) as archive:
            section_names = sorted(name for name in archive.namelist() if re.fullmatch(r'Contents/section\d+\.xml', name))
            if not section_names:
                raise ValueError('HWPX 본문 section XML이 없습니다.')
            chunks = []
            for name in section_names:
                root = ElementTree.fromstring(archive.read(name))
                chunks.extend(node.text for node in root.iter() if node.tag.endswith('}t') and node.text)
            return '\n'.join(chunks)
    except (zipfile.BadZipFile, ValueError, ElementTree.ParseError) as error:
        raise HTTPException(status_code=400, detail=f'HWPX 본문을 읽지 못했습니다: {error}') from error


def _hwp_record_payloads(stream: bytes):
    offset = 0
    while offset + 4 <= len(stream):
        header = struct.unpack_from('<I', stream, offset)[0]
        offset += 4
        tag, size = header & 0x3ff, (header >> 20) & 0xfff
        if size == 0xfff:
            if offset + 4 > len(stream):
                raise ValueError('HWP 레코드 길이가 잘렸습니다.')
            size = struct.unpack_from('<I', stream, offset)[0]
            offset += 4
        if offset + size > len(stream):
            raise ValueError('HWP 본문 레코드가 손상되었습니다.')
        yield tag, stream[offset:offset + size]
        offset += size


def _clean_hwp_para_text(payload: bytes) -> str:
    # HWP_TAG_PARA_TEXT payload is UTF-16LE. Inline controls occupy code points below
    # U+0020; tabs/newlines are retained and other binary control markers are removed.
    text = payload.decode('utf-16le', errors='strict')
    return ''.join('\n' if char in ('\r', '\n') else '\t' if char == '\t' else char
                   for char in text if ord(char) >= 32 or char in ('\r', '\n', '\t')).strip()


def _extract_hwp5_text(data: bytes) -> str:
    """Extract HWP 5.x OLE paragraph text without invoking desktop software.

    Encrypted/distributable documents are rejected. We never pretend that partially
    decoded binary is source text.
    """
    if not data.startswith(bytes.fromhex('D0CF11E0A1B11AE1')):
        raise HTTPException(status_code=400, detail='HWP 5.x OLE 문서가 아닙니다. 구형 HWP 3.x 또는 손상 파일은 지원하지 않습니다.')
    try:
        import olefile
        with olefile.OleFileIO(data) as ole:
            required = ('FileHeader',)
            if any(not ole.exists(name) for name in required):
                raise ValueError('HWP FileHeader가 없습니다.')
            header = ole.openstream('FileHeader').read()
            if not header.startswith(b'HWP Document File') or len(header) < 40:
                raise ValueError('HWP 5.x 헤더가 올바르지 않습니다.')
            flags = struct.unpack_from('<I', header, 36)[0]
            compressed, encrypted, distributable = bool(flags & 1), bool(flags & 2), bool(flags & 4)
            if encrypted:
                raise ValueError('암호화된 HWP는 지원하지 않습니다. 암호를 해제한 사본을 올려 주세요.')
            if distributable:
                raise ValueError('배포용 HWP는 본문 추출을 지원하지 않습니다. 편집 가능한 사본을 올려 주세요.')
            sections = sorted((entry for entry in ole.listdir() if len(entry) == 2 and entry[0] == 'BodyText' and re.fullmatch(r'Section\d+', entry[1])), key=lambda entry: int(entry[1][7:]))
            if not sections:
                raise ValueError('HWP BodyText section이 없습니다.')
            paragraphs = []
            for entry in sections:
                stream = ole.openstream(entry).read()
                if compressed:
                    try: stream = zlib.decompress(stream, -15)
                    except zlib.error as error: raise ValueError('압축된 HWP 본문이 손상되었습니다.') from error
                for tag, payload in _hwp_record_payloads(stream):
                    if tag == 67:  # HWP_TAG_PARA_TEXT
                        text = _clean_hwp_para_text(payload)
                        if text: paragraphs.append(text)
            if not paragraphs:
                raise ValueError('HWP에서 읽을 수 있는 문단 텍스트를 찾지 못했습니다.')
            return '\n'.join(paragraphs)
    except HTTPException:
        raise
    except (OSError, ValueError, UnicodeDecodeError) as error:
        raise HTTPException(status_code=400, detail=f'HWP 본문을 읽지 못했습니다: {error}') from error


def _normalise_uploaded_questions(raw_text: str) -> list[dict]:
    """HWPX/TXT/JSON 어댑터의 공통 경계. JSON은 완전 구조화, 문서는 번호 블록을 보수적으로 분리한다."""
    stripped = raw_text.strip()
    if stripped.startswith(('{', '[')):
        try:
            value = json.loads(stripped)
            return value.get('questions', []) if isinstance(value, dict) else value
        except json.JSONDecodeError:
            pass
    matches = list(re.finditer(r'(?m)^\s*(1[8-9]|[2-3]\d|4[0-5])\s*[\.\)]\s*', stripped))
    result = []
    for index, match in enumerate(matches):
        block = stripped[match.end():matches[index + 1].start() if index + 1 < len(matches) else len(stripped)].strip()
        lines = [line.strip() for line in block.splitlines() if line.strip()]
        prompt = lines[0] if lines else ''
        choices = [re.sub(r'^[①②③④⑤]\s*', '', line) for line in lines if re.match(r'^[①②③④⑤]', line)]
        passage = '\n'.join(line for line in lines[1:] if not re.match(r'^[①②③④⑤]', line))
        result.append({'question_no': int(match.group(1)), 'stem': prompt, 'prompt': prompt, 'passage': passage, 'choices': choices})
    return result


def _canonical_question(raw: dict, exam_kind: str, metadata: dict, filename: str, raw_text: str, now: str) -> dict:
    number = int(raw.get('question_number', raw.get('question_no', 0)) or 0)
    choices = [str(choice) for choice in raw.get('choices', [])]
    problem = raw.get('problem') if isinstance(raw.get('problem'), dict) else {}
    stem = str(raw.get('stem', raw.get('prompt', problem.get('instruction', ''))))
    classification = classify_csat_question(number, stem, choices)
    return {
        'source_exam': str(metadata.get('title', metadata.get('source_exam', ''))),
        'year': str(metadata.get('year', '')), 'session': str(metadata.get('round', metadata.get('session', ''))),
        'exam_kind': exam_kind, 'question_number': number, 'question_no': number,
        'csat_type': classification['type_id'], 'csat_type_id': classification['type_id'],
        'csat_type_name': classification['type_name'], 'stem': stem, 'prompt': stem,
        'passage': str(raw.get('passage', problem.get('passage', ''))), 'choices': choices,
        'answer': str(raw.get('answer', '')), 'explanation': str(raw.get('explanation', raw.get('solution', ''))),
        'solution': str(raw.get('explanation', raw.get('solution', ''))), 'footnote': str(raw.get('footnote', '')),
        'group_label': str(raw.get('group_label', '')), 'source_file': filename,
        'source_reference': f'{filename}#question-{number}', 'raw_text': raw_text,
        'source_question_no': raw.get('source_question_no'), 'question_html': str(raw.get('question_html', '')),
        'explanation_html': str(raw.get('explanation_html', '')),
        # Structured JSON V1 content stays in raw_json when the canonical object is committed.
        # This is the lossless master used by renderers; DB columns remain search indexes.
        'problem': problem, 'markup': raw.get('markup', problem.get('markup', [])),
        'common_passage_id': str(raw.get('common_passage_id', '')),
        'classification_status': raw.get('classification_status', 'review' if classification.get('type_mismatch') else 'classified'),
        'created_at': now, **classification,
    }


CsatSourceKind = Literal['half', 'full', 'wrong', 'daily']


def _source_storage_kind(source_kind: str) -> Literal['half', 'full']:
    """Keep the applied half/full schema while source_kind records ingestion intent in metadata."""
    return 'full' if source_kind == 'full' else 'half'


class CsatImportCommit(BaseModel):
    exam_kind: Literal['half', 'full']
    source_kind: Optional[CsatSourceKind] = None
    source_filename: str
    source_hash: str = Field(pattern=r'^[0-9a-f]{64}$')
    parser: str
    metadata: dict = {}
    raw_text: str
    questions: list[dict]


def _csat_question_response(row: sqlite3.Row) -> dict:
    item = dict(row)
    item['choices'] = json.loads(item.pop('choices_json'))
    item['exam_metadata'] = json.loads(item.pop('exam_metadata_json', '{}')) if 'exam_metadata_json' in item else {}
    raw = json.loads(item.get('raw_json') or '{}')
    item['source_kind'] = item['exam_metadata'].get('source_kind') or item.get('exam_kind')
    item['source_title'] = (item['exam_metadata'].get('source_title') or item['exam_metadata'].get('title')
                            or item['exam_metadata'].get('source_name') or item['exam_metadata'].get('exam_name') or '')
    item['source_year'] = str(item['exam_metadata'].get('source_year') or item['exam_metadata'].get('year') or '')
    item['source_round'] = str(item['exam_metadata'].get('source_round') or item['exam_metadata'].get('round') or '')
    item['question_html'] = raw.get('question_html') or ''
    item['explanation_html'] = raw.get('explanation_html') or ''
    item['has_answer'] = bool(str(item.get('answer') or '').strip())
    item['has_explanation'] = bool(str(item.get('solution') or '').strip() or str(raw.get('explanation_html') or '').strip())
    item['review_status'] = 'review' if item.get('type_mismatch') or raw.get('classification_status') == 'review' else 'classified'
    item['type_mismatch'] = bool(item['type_mismatch'])
    return item


@app.get('/api/csat/types')
def list_csat_types():
    return [{'numbers': list(numbers), 'id': type_id, 'name': name} for numbers, type_id, name, _ in CSAT_TYPE_RANGES]


@app.post('/api/csat/uploads', status_code=201)
async def upload_csat_exam(exam_kind: Literal['half', 'full'] = Form(...), metadata_json: str = Form('{}'), file: UploadFile = File(...)):
    filename = file.filename or 'upload'
    suffix = Path(filename).suffix.lower()
    data = await file.read()
    if suffix not in ('.hwp', '.hwpx', '.json', '.txt'):
        raise HTTPException(status_code=415, detail='현재 HWP, HWPX, JSON, TXT를 지원합니다.')
    if not data:
        raise HTTPException(status_code=400, detail='빈 파일은 업로드할 수 없습니다.')
    if len(data) > 30 * 1024 * 1024:
        raise HTTPException(status_code=413, detail='수능 자료 파일은 30MB 이하여야 합니다.')
    parser = {'hwp': 'hwp5-ole-v1', 'hwpx': 'hwpx-xml-v1', 'json': 'json', 'txt': 'txt'}[suffix[1:]]
    raw_text = _extract_hwp5_text(data) if suffix == '.hwp' else _extract_hwpx_text(data) if suffix == '.hwpx' else data.decode('utf-8-sig', errors='strict')
    questions = _normalise_uploaded_questions(raw_text)
    if not questions:
        raise HTTPException(status_code=400, detail='18~45번 문항 블록을 찾지 못했습니다. 구조화 JSON 또는 번호가 포함된 HWPX를 확인해 주세요.')
    try:
        metadata = json.loads(metadata_json or '{}')
    except json.JSONDecodeError as error:
        raise HTTPException(status_code=400, detail='시험 메타데이터 JSON 형식이 올바르지 않습니다.') from error
    now = datetime.now().isoformat()
    canonical = [_canonical_question(raw, exam_kind, metadata, filename, raw_text, now) for raw in questions]
    canonical = [item for item in canonical if 1 <= item['question_number'] <= 99]
    failures = [{'index': index + 1, 'reason': '문항번호를 인식하지 못했습니다.'} for index, raw in enumerate(questions) if not int(raw.get('question_number', raw.get('question_no', 0)) or 0)]
    if not canonical:
        raise HTTPException(status_code=400, detail='저장 가능한 문항을 찾지 못했습니다.')
    return {'source_id': None, 'source_hash': hashlib.sha256(data).hexdigest(), 'parser': parser, 'raw_text': raw_text,
            'metadata': metadata, 'source_filename': filename, 'original_stored': False, 'owner_scope': 'shared',
            'questions': canonical, 'failures': failures, 'requires_review': True}


@app.post('/api/csat/json-imports/preview', status_code=201)
async def preview_csat_json_imports(source_kind: Optional[CsatSourceKind] = Form(None),
                                    metadata_json: str = Form('{}'), files: list[UploadFile] = File(...)):
    if not files or len(files) > 50:
        raise HTTPException(status_code=400, detail='JSON 파일은 한 번에 1~50개까지 업로드할 수 있습니다.')
    try:
        ui_metadata = json.loads(metadata_json or '{}')
    except json.JSONDecodeError as error:
        raise HTTPException(status_code=400, detail='시험 메타데이터 JSON 형식이 올바르지 않습니다.') from error
    with get_db() as conn:
        existing_rows = conn.execute('''SELECT q.raw_json, s.exam_metadata_json FROM csat_questions q
            JOIN csat_question_sources s ON s.id=q.source_id''').fetchall()
    existing = set()
    for row in existing_rows:
        raw = json.loads(row['raw_json'] or '{}')
        metadata = json.loads(row['exam_metadata_json'] or '{}')
        existing.add((str(metadata.get('source_kind') or '').lower(),
                      str(metadata.get('source_title') or metadata.get('title') or ''),
                      str(metadata.get('source_year') or metadata.get('year') or ''),
                      str(metadata.get('source_round') or metadata.get('round') or ''),
                      int(raw.get('source_question_no') or raw.get('question_number') or 0)))
    previews, total_bytes = [], 0
    for file in files:
        filename = file.filename or 'questions.json'
        data = await file.read()
        total_bytes += len(data)
        failure, raw_text = '', ''
        if Path(filename).suffix.lower() != '.json': failure = 'JSON 파일만 업로드할 수 있습니다.'
        elif not data: failure = '빈 JSON 파일입니다.'
        elif len(data) > 10 * 1024 * 1024: failure = 'JSON은 파일당 10MB 이하여야 합니다.'
        elif total_bytes > 30 * 1024 * 1024: failure = '전체 JSON 크기는 30MB 이하여야 합니다.'
        try:
            raw_text = data.decode('utf-8-sig', errors='strict') if not failure else ''
            value = json.loads(raw_text) if raw_text else None
            parsed = parse_csat_question_json(value, source_kind or '', ui_metadata) if value is not None else []
        except (UnicodeDecodeError, json.JSONDecodeError, ValueError, TypeError) as error:
            failure, parsed = f'JSON 검증 실패: {error}', []
        if failure:
            previews.append({'source_id': None, 'source_hash': hashlib.sha256(data).hexdigest(), 'parser': 'csat-json-v1',
                'raw_text': raw_text, 'metadata': {**ui_metadata, 'source_kind': (source_kind or '')},
                'source_filename': filename, 'display_source_name': filename, 'original_stored': False,
                'owner_scope': 'shared', 'questions': [], 'failures': [{'index': 1, 'reason': failure}],
                'requires_review': False, 'status': 'FAILED', 'duplicate_source_id': None})
            continue
        groups = {}
        for question in parsed:
            metadata = question.pop('_source_metadata')
            key = tuple(metadata[field] for field in ('source_kind', 'source_title', 'source_year', 'source_round'))
            groups.setdefault(key, {'metadata': metadata, 'questions': []})['questions'].append(question)
        for key, group in groups.items():
            metadata, questions = group['metadata'], group['questions']
            for question in questions:
                provenance = (*key, int(question['source_question_no']))
                question['source_kind'] = metadata['source_kind']
                question['exam_kind'] = _source_storage_kind(metadata['source_kind'])
                review_reason = _csat_json_review_reason(question)
                question['review_reason'] = review_reason
                question['import_status'] = ('DUPLICATE' if provenance in existing else
                                             'REVIEW' if review_reason else 'READY')
            identity = json.dumps(metadata, sort_keys=True, ensure_ascii=False).encode()
            source_hash = hashlib.sha256(data + b'\0' + identity).hexdigest()
            storage_kind = _source_storage_kind(metadata['source_kind'])
            with get_db() as conn:
                duplicate_source = conn.execute('SELECT id FROM csat_question_sources WHERE source_hash=? AND exam_kind=?',
                                                (source_hash, storage_kind)).fetchone()
            states = [question['import_status'] for question in questions]
            status = 'DUPLICATE' if states and all(state == 'DUPLICATE' for state in states) else 'REVIEW' if 'REVIEW' in states else 'READY'
            display_name = f'{filename} · {metadata["source_round"]}회'
            previews.append({'source_id': None, 'source_hash': source_hash, 'parser': 'csat-json-v1',
                'raw_text': raw_text, 'metadata': metadata, 'source_filename': filename,
                'display_source_name': display_name, 'original_stored': False, 'owner_scope': 'shared',
                'questions': questions, 'failures': [], 'requires_review': 'REVIEW' in states,
                'status': 'DUPLICATE' if duplicate_source else status,
                'duplicate_source_id': duplicate_source['id'] if duplicate_source else None})
    return {'files': previews, 'file_count': len(previews),
            'question_count': sum(len(item['questions']) for item in previews),
            'review_count': sum(state == 'REVIEW' for item in previews for state in [q.get('import_status') for q in item['questions']]),
            'failed_count': sum(item['status'] == 'FAILED' for item in previews),
            'duplicate_count': sum(q.get('import_status') == 'DUPLICATE' for item in previews for q in item['questions'])}


@app.post('/api/csat/html-imports/preview', status_code=201)
async def preview_csat_html_imports(exam_kind: Optional[Literal['half', 'full']] = Form(None),
                                    source_kind: Optional[CsatSourceKind] = Form(None),
                                    metadata_json: str = Form('{}'), files: list[UploadFile] = File(...)):
    if not files or len(files) > 50:
        raise HTTPException(status_code=400, detail='HTML 파일은 한 번에 1~50개까지 업로드할 수 있습니다.')
    try:
        metadata = json.loads(metadata_json or '{}')
    except json.JSONDecodeError as error:
        raise HTTPException(status_code=400, detail='시험 메타데이터 JSON 형식이 올바르지 않습니다.') from error
    selected_source_kind = source_kind or exam_kind
    if not selected_source_kind:
        raise HTTPException(status_code=400, detail='자료 종류(HALF/FULL/WRONG/DAILY)를 선택해 주세요.')
    storage_kind = _source_storage_kind(selected_source_kind)
    metadata = {**metadata, 'source_kind': selected_source_kind}
    previews, total_bytes = [], 0
    for file in files:
        filename = file.filename or 'upload.html'
        data = await file.read()
        total_bytes += len(data)
        source_hash = hashlib.sha256(data).hexdigest()
        failure = ''
        if Path(filename).suffix.lower() not in ('.html', '.htm'):
            failure = 'HTML 파일만 Batch Import할 수 있습니다.'
        elif not data:
            failure = '빈 HTML 파일입니다.'
        elif len(data) > 10 * 1024 * 1024:
            failure = 'HTML은 파일당 10MB 이하여야 합니다.'
        elif total_bytes > 30 * 1024 * 1024:
            failure = 'Batch HTML 전체 크기는 30MB 이하여야 합니다.'
        if failure:
            previews.append({'source_id': None, 'source_hash': source_hash, 'parser': 'editable-html-v1',
                'raw_text': '', 'metadata': metadata, 'source_filename': filename, 'original_stored': False,
                'owner_scope': 'shared', 'questions': [], 'failures': [{'index': 1, 'reason': failure}],
                'requires_review': False, 'status': 'FAILED', 'duplicate_source_id': None})
            continue
        try:
            raw_html = data.decode('utf-8-sig', errors='strict')
        except UnicodeDecodeError:
            previews.append({'source_id': None, 'source_hash': source_hash, 'parser': 'editable-html-v1',
                'raw_text': '', 'metadata': metadata, 'source_filename': filename, 'original_stored': False,
                'owner_scope': 'shared', 'questions': [], 'failures': [{'index': 1, 'reason': 'UTF-8 HTML이 아닙니다.'}],
                'requires_review': False, 'status': 'FAILED', 'duplicate_source_id': None})
            continue
        questions = split_csat_html(raw_html)
        with get_db() as conn:
            duplicate = conn.execute('SELECT id FROM csat_question_sources WHERE source_hash=? AND exam_kind=?',
                                     (source_hash, storage_kind)).fetchone()
        review = any(question['classification_status'] == 'review' for question in questions)
        status = 'DUPLICATE' if duplicate else 'FAILED' if not questions else 'REVIEW' if review else 'READY'
        preview_questions = [{**question, 'exam_kind': storage_kind, 'source_kind': selected_source_kind} for question in questions]
        previews.append({
            'source_id': None, 'source_hash': source_hash, 'parser': 'editable-html-v1',
            'raw_text': raw_html, 'metadata': metadata, 'source_filename': filename, 'original_stored': False,
            'owner_scope': 'shared', 'questions': preview_questions,
            'failures': [] if questions else [{'index': 1, 'reason': '문항 container를 찾지 못했습니다.'}],
            'requires_review': review, 'status': status,
            'duplicate_source_id': duplicate['id'] if duplicate else None,
        })
    return {'files': previews, 'file_count': len(previews),
            'question_count': sum(len(item['questions']) for item in previews),
            'review_count': sum(1 for item in previews for question in item['questions'] if question['classification_status'] == 'review'),
            'failed_count': sum(1 for item in previews if item['status'] == 'FAILED'),
            'duplicate_count': sum(1 for item in previews if item['status'] == 'DUPLICATE')}


@app.post('/api/csat/imports', status_code=201)
def commit_csat_import(payload: CsatImportCommit):
    now = datetime.now().isoformat()
    source_kind = payload.source_kind or payload.metadata.get('source_kind') or payload.exam_kind
    storage_kind = _source_storage_kind(source_kind)
    metadata = {**payload.metadata, 'source_kind': source_kind}
    if payload.parser == 'csat-json-v1':
        invalid = [{'source_question_no': raw.get('source_question_no'), 'reason': _csat_json_review_reason(raw)}
                   for raw in payload.questions if _csat_json_review_reason(raw)]
        if invalid:
            raise HTTPException(status_code=422, detail={'message': 'READY 문항만 저장할 수 있습니다.', 'questions': invalid})
    canonical = [_canonical_question(raw, storage_kind, metadata, payload.source_filename, payload.raw_text, now) for raw in payload.questions]
    canonical = [item for item in canonical if 1 <= item['question_number'] <= 99]
    if not canonical:
        raise HTTPException(status_code=400, detail='검수 후 저장할 문항이 없습니다.')
    saved = []
    with get_db() as conn:
        duplicate = conn.execute('SELECT id FROM csat_question_sources WHERE source_hash=? AND exam_kind=?', (payload.source_hash, storage_kind)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail=f'같은 원본 파일이 이미 저장되어 있습니다. (source_id={duplicate["id"]})')
        source = conn.execute(
            'INSERT INTO csat_question_sources (exam_kind, source_filename, exam_metadata_json, parser, raw_text, created_at, source_hash, original_stored, owner_scope) VALUES (?,?,?,?,?,?,?,?,?)',
            (storage_kind, payload.source_filename, json.dumps(metadata, ensure_ascii=False), payload.parser, payload.raw_text, now, payload.source_hash, 0, 'shared'),
        )
        source_id = source.lastrowid
        for raw in canonical:
            number, choices = raw['question_number'], raw['choices']
            cursor = conn.execute('''INSERT INTO csat_questions
                (source_id, exam_kind, question_no, csat_type_id, csat_type_name, passage, prompt, choices_json,
                 answer, solution, footnote, group_label, source_reference, type_mismatch, mismatch_reason, raw_json, created_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
                (source_id, storage_kind, number, raw['type_id'], raw['type_name'], raw['passage'], raw['stem'],
                 json.dumps(choices, ensure_ascii=False), raw['answer'], raw['explanation'], raw['footnote'], raw['group_label'],
                 raw['source_reference'], int(raw['type_mismatch']), raw['mismatch_reason'], json.dumps(raw, ensure_ascii=False), now))
            saved.append(cursor.lastrowid)
        if not saved:
            raise HTTPException(status_code=400, detail='18~45번 범위의 저장 가능한 문항이 없습니다.')
        rows = conn.execute(f'''SELECT q.*, s.source_filename, s.exam_metadata_json FROM csat_questions q
            JOIN csat_question_sources s ON s.id=q.source_id WHERE q.id IN ({','.join('?' * len(saved))}) ORDER BY q.question_no''', saved).fetchall()
    return {'source_id': source_id, 'parser': payload.parser, 'original_stored': False, 'owner_scope': 'shared', 'questions': [_csat_question_response(row) for row in rows]}


@app.get('/api/csat/questions')
def list_csat_questions(exam_kind: Optional[Literal['half', 'full']] = None, question_no: Optional[int] = None,
                        type_id: Optional[str] = None, mismatch: Optional[bool] = None,
                        exclude_used: bool = False, used_in: Optional[Literal['half', 'full', 'wrong', 'daily']] = None,
                        source_id: Optional[int] = None, source_filename: Optional[str] = None,
                        source_round: Optional[str] = None, has_answer: Optional[bool] = None,
                        has_explanation: Optional[bool] = None,
                        review_status: Optional[Literal['classified', 'review']] = None,
                        source_kind: Optional[CsatSourceKind] = None, source_title: Optional[str] = None,
                        source_year: Optional[str] = None, used: Optional[bool] = None):
    filters, values = [], []
    for clause, value in (('q.exam_kind=?', exam_kind), ('q.question_no=?', question_no), ('q.csat_type_id=?', type_id)):
        if value is not None: filters.append(clause); values.append(value)
    if source_id is not None: filters.append('q.source_id=?'); values.append(source_id)
    if source_filename: filters.append('s.source_filename=?'); values.append(source_filename)
    if mismatch is not None: filters.append('q.type_mismatch=?'); values.append(int(mismatch))
    if exclude_used:
        if used_in:
            filters.append('NOT EXISTS (SELECT 1 FROM csat_question_usage u WHERE u.question_id=q.id AND u.assessment_type=?)'); values.append(used_in)
        else:
            filters.append('NOT EXISTS (SELECT 1 FROM csat_question_usage u WHERE u.question_id=q.id)')
    if used is not None:
        filters.append(('EXISTS' if used else 'NOT EXISTS') + ' (SELECT 1 FROM csat_question_usage u WHERE u.question_id=q.id)')
    where = f"WHERE {' AND '.join(filters)}" if filters else ''
    with get_db() as conn:
        rows = conn.execute(f'''SELECT q.*, s.source_filename, s.exam_metadata_json,
            (SELECT COUNT(*) FROM csat_question_usage u WHERE u.question_id=q.id) usage_count
            FROM csat_questions q
            JOIN csat_question_sources s ON s.id=q.source_id {where} ORDER BY q.created_at DESC, q.question_no''', values).fetchall()
    result = [_csat_question_response(row) for row in rows]
    if source_round:
        result = [item for item in result if item['source_round'] == source_round]
    if source_kind:
        result = [item for item in result if item['source_kind'] == source_kind]
    if source_title:
        result = [item for item in result if item['source_title'] == source_title]
    if source_year:
        result = [item for item in result if item['source_year'] == source_year]
    if has_answer is not None:
        result = [item for item in result if item['has_answer'] is has_answer]
    if has_explanation is not None:
        result = [item for item in result if item['has_explanation'] is has_explanation]
    if review_status:
        result = [item for item in result if item['review_status'] == review_status]
    return result


AssessmentType = Literal['half', 'full', 'wrong', 'daily']


def _csat_delete_protection(conn: sqlite3.Connection, question_ids: list[int]) -> list[str]:
    if not question_ids:
        return []
    placeholders = ','.join('?' * len(question_ids))
    reasons = []
    if conn.execute(f'SELECT 1 FROM csat_assessment_items WHERE question_id IN ({placeholders}) LIMIT 1', question_ids).fetchone():
        reasons.append('Assessment 사용 이력')
    elif conn.execute(f'SELECT 1 FROM csat_question_usage WHERE question_id IN ({placeholders}) LIMIT 1', question_ids).fetchone():
        reasons.append('Assessment 사용 이력')
    if conn.execute(f'SELECT 1 FROM csat_wrong_answers WHERE question_id IN ({placeholders}) LIMIT 1', question_ids).fetchone():
        reasons.append('학생 오답 연결')
    return reasons


def _raise_csat_delete_conflict(reasons: list[str]):
    if reasons:
        raise HTTPException(status_code=409, detail=f"사용 중인 문항은 삭제할 수 없습니다. ({', '.join(reasons)})")


@app.delete('/api/csat/questions/{question_id}')
def delete_csat_question(question_id: int):
    with get_db() as conn:
        question = conn.execute('SELECT id, source_id FROM csat_questions WHERE id=?', (question_id,)).fetchone()
        if not question:
            raise HTTPException(status_code=404, detail='수능 문항을 찾을 수 없습니다.')
        _raise_csat_delete_conflict(_csat_delete_protection(conn, [question_id]))
        conn.execute('DELETE FROM csat_questions WHERE id=?', (question_id,))
    return {'deleted_question_id': question_id, 'source_id': question['source_id']}


@app.delete('/api/csat/question-sources/{source_id}')
def delete_csat_question_source(source_id: int):
    with get_db() as conn:
        source = conn.execute('SELECT id FROM csat_question_sources WHERE id=?', (source_id,)).fetchone()
        if not source:
            raise HTTPException(status_code=404, detail='수능 회차 원본을 찾을 수 없습니다.')
        question_ids = [row['id'] for row in conn.execute(
            'SELECT id FROM csat_questions WHERE source_id=? ORDER BY id', (source_id,)
        ).fetchall()]
        _raise_csat_delete_conflict(_csat_delete_protection(conn, question_ids))
        conn.execute('DELETE FROM csat_questions WHERE source_id=?', (source_id,))
        conn.execute('DELETE FROM csat_question_sources WHERE id=?', (source_id,))
    return {'deleted_source_id': source_id, 'deleted_question_ids': question_ids, 'deleted_count': len(question_ids)}


class CsatAssessmentCreate(BaseModel):
    assessment_type: AssessmentType
    title: str = ''
    template_id: str = ''
    question_ids: list[int] = Field(default_factory=list)
    question_no: Optional[int] = Field(default=None, ge=18, le=45)
    type_id: str = ''
    count: int = Field(default=4, ge=1, le=45)
    days: int = Field(default=1, ge=1, le=30)
    exclude_used: bool = False


def _assessment_detail(conn: sqlite3.Connection, assessment_id: int) -> dict:
    assessment = conn.execute('SELECT * FROM csat_assessments WHERE id=?', (assessment_id,)).fetchone()
    if not assessment:
        raise HTTPException(status_code=404, detail='수능 Assessment를 찾을 수 없습니다.')
    items = conn.execute('''SELECT i.position, i.day_no, q.*, s.source_filename, s.exam_metadata_json
        FROM csat_assessment_items i JOIN csat_questions q ON q.id=i.question_id
        JOIN csat_question_sources s ON s.id=q.source_id
        WHERE i.assessment_id=? ORDER BY i.position''', (assessment_id,)).fetchall()
    result = dict(assessment)
    result['request'] = json.loads(result.pop('request_json'))
    result['items'] = [{**_csat_question_response(row), 'position': row['position'], 'day_no': row['day_no']} for row in items]
    result['question_ids'] = [item['id'] for item in result['items']]
    result['problem_html_url'] = f'/problem-generator/wiki/api/csat/assessments/{assessment_id}/problem.html'
    result['explanation_html_url'] = f'/problem-generator/wiki/api/csat/assessments/{assessment_id}/explanation.html'
    return result


def compose_csat_assessment(payload: CsatAssessmentCreate) -> dict:
    """Select and persist atomically; only this saved Assessment path creates usage rows."""
    target_count = 28 if payload.assessment_type == 'full' else payload.days * 4 if payload.assessment_type == 'daily' else payload.count
    requested_ids = list(dict.fromkeys(payload.question_ids))
    if requested_ids and len(requested_ids) != target_count:
        raise HTTPException(status_code=400, detail=f'저장할 Assessment에는 정확히 {target_count}개 Question ID가 필요합니다.')
    if payload.assessment_type == 'full' and (payload.question_no is not None or payload.type_id):
        raise HTTPException(status_code=400, detail='FULL은 특정 번호/유형 필터가 아니라 18~45번을 각각 한 문항씩 구성합니다.')
    with get_db() as conn:
        if payload.assessment_type == 'full':
            if requested_ids:
                rows = conn.execute(f'''SELECT q.id, q.question_no FROM csat_questions q
                    WHERE q.id IN ({','.join('?' * len(requested_ids))})
                    {'AND NOT EXISTS (SELECT 1 FROM csat_question_usage u WHERE u.question_id=q.id)' if payload.exclude_used else ''}
                    ORDER BY q.question_no''', requested_ids).fetchall()
                if [row['question_no'] for row in rows] != list(range(18, 46)):
                    raise HTTPException(status_code=409, detail='FULL은 18~45번 Question이 번호별로 정확히 하나씩 필요합니다.')
                selected = [row['id'] for row in rows]
            else:
                selected = []
                for question_no in range(18, 46):
                    row = conn.execute(f'''SELECT q.id FROM csat_questions q WHERE q.question_no=?
                        {'AND NOT EXISTS (SELECT 1 FROM csat_question_usage u WHERE u.question_id=q.id)' if payload.exclude_used else ''}
                        ORDER BY q.created_at, q.id LIMIT 1''', (question_no,)).fetchone()
                    if not row:
                        raise HTTPException(status_code=409, detail=f'FULL 구성에 필요한 {question_no}번 미사용 문항이 없습니다.')
                    selected.append(row['id'])
        else:
            filters, values = [], []
            if requested_ids:
                filters.append(f"q.id IN ({','.join('?' * len(requested_ids))})"); values.extend(requested_ids)
            if payload.question_no is not None:
                filters.append('q.question_no=?'); values.append(payload.question_no)
            if payload.type_id:
                filters.append('q.csat_type_id=?'); values.append(payload.type_id)
            if payload.exclude_used:
                filters.append('NOT EXISTS (SELECT 1 FROM csat_question_usage u WHERE u.question_id=q.id)')
            where = f"WHERE {' AND '.join(filters)}" if filters else ''
            rows = conn.execute(f'''SELECT q.id FROM csat_questions q {where}
                ORDER BY q.created_at, q.id LIMIT ?''', (*values, target_count)).fetchall()
            selected = [row['id'] for row in rows]
            if requested_ids:
                # SQL order is deterministic, while explicit editing order must be preserved.
                selected_set = set(selected)
                selected = [question_id for question_id in requested_ids if question_id in selected_set]
        if len(selected) < target_count:
            raise HTTPException(status_code=409, detail=f'조건에 맞는 문항이 {len(selected)}개뿐입니다. {target_count}개가 필요합니다.')
        now = datetime.now().isoformat()
        title = payload.title.strip() or f'BuildIt {payload.assessment_type.upper()}'
        template_id = payload.template_id.strip() or f'csat-{payload.assessment_type}-v1'
        cursor = conn.execute('''INSERT INTO csat_assessments
            (assessment_type,title,template_id,request_json,created_at,updated_at) VALUES(?,?,?,?,?,?)''',
            (payload.assessment_type, title, template_id, payload.model_dump_json(), now, now))
        assessment_id = cursor.lastrowid
        for position, question_id in enumerate(selected, start=1):
            day_no = ((position - 1) // 4) + 1 if payload.assessment_type == 'daily' else None
            conn.execute('''INSERT INTO csat_assessment_items
                (assessment_id,question_id,position,day_no,created_at) VALUES(?,?,?,?,?)''',
                (assessment_id, question_id, position, day_no, now))
            conn.execute('''INSERT INTO csat_question_usage
                (question_id,assessment_id,assessment_type,used_at) VALUES(?,?,?,?)''',
                (question_id, assessment_id, payload.assessment_type, now))
        return _assessment_detail(conn, assessment_id)


@app.post('/api/csat/assessments', status_code=201)
def create_csat_assessment(payload: CsatAssessmentCreate):
    return compose_csat_assessment(payload)


@app.get('/api/csat/assessments')
def list_csat_assessments(assessment_type: Optional[AssessmentType] = None):
    with get_db() as conn:
        where, values = ('WHERE a.assessment_type=?', [assessment_type]) if assessment_type else ('', [])
        return [dict(row) for row in conn.execute(f'''SELECT a.*,
            (SELECT COUNT(*) FROM csat_assessment_items i WHERE i.assessment_id=a.id) question_count
            FROM csat_assessments a {where} ORDER BY a.id DESC''', values).fetchall()]


@app.get('/api/csat/assessments/{assessment_id}')
def get_csat_assessment(assessment_id: int):
    with get_db() as conn:
        return _assessment_detail(conn, assessment_id)


class CsatAssessmentItemReplace(BaseModel):
    question_id: int


@app.patch('/api/csat/assessments/{assessment_id}/items/{position}')
def replace_csat_assessment_item(assessment_id: int, position: int, payload: CsatAssessmentItemReplace):
    """Replace one saved item; both problem and explanation renderers follow this single row."""
    with get_db() as conn:
        assessment = conn.execute('SELECT * FROM csat_assessments WHERE id=?', (assessment_id,)).fetchone()
        current = conn.execute('SELECT * FROM csat_assessment_items WHERE assessment_id=? AND position=?', (assessment_id, position)).fetchone()
        question = conn.execute('SELECT id, question_no FROM csat_questions WHERE id=?', (payload.question_id,)).fetchone()
        if not assessment or not current or not question:
            raise HTTPException(status_code=404, detail='Assessment item 또는 Question을 찾을 수 없습니다.')
        if assessment['assessment_type'] == 'full':
            current_question = conn.execute('SELECT question_no FROM csat_questions WHERE id=?', (current['question_id'],)).fetchone()
            if question['question_no'] != current_question['question_no']:
                raise HTTPException(status_code=400, detail='FULL 문항 교체는 같은 수능 번호의 Question으로만 가능합니다.')
        duplicate = conn.execute('SELECT 1 FROM csat_assessment_items WHERE assessment_id=? AND question_id=? AND position<>?',
                                 (assessment_id, payload.question_id, position)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail='같은 Assessment에 동일 Question을 중복 배치할 수 없습니다.')
        now = datetime.now().isoformat()
        conn.execute('UPDATE csat_assessment_items SET question_id=?, created_at=? WHERE id=?', (payload.question_id, now, current['id']))
        conn.execute('DELETE FROM csat_question_usage WHERE assessment_id=? AND question_id=?', (assessment_id, current['question_id']))
        conn.execute('''INSERT INTO csat_question_usage(question_id,assessment_id,assessment_type,used_at)
            VALUES(?,?,?,?)''', (payload.question_id, assessment_id, assessment['assessment_type'], now))
        conn.execute('UPDATE csat_assessments SET updated_at=? WHERE id=?', (now, assessment_id))
        return _assessment_detail(conn, assessment_id)


@app.get('/api/csat/question-usage')
def list_csat_question_usage(question_id: Optional[int] = None, assessment_type: Optional[AssessmentType] = None):
    filters, values = [], []
    if question_id is not None: filters.append('u.question_id=?'); values.append(question_id)
    if assessment_type: filters.append('u.assessment_type=?'); values.append(assessment_type)
    where = f"WHERE {' AND '.join(filters)}" if filters else ''
    with get_db() as conn:
        return [dict(row) for row in conn.execute(f'''SELECT u.*, a.title FROM csat_question_usage u
            JOIN csat_assessments a ON a.id=u.assessment_id {where} ORDER BY u.id DESC''', values).fetchall()]


class CsatWrongAnswerCreate(BaseModel):
    question_id: Optional[int] = None
    student_name: str
    exam_name: str = ''
    question_no: int = Field(ge=18, le=45)
    wrong_answer: str = ''
    correct_answer: str = ''
    memo: str = ''
    source_filename: str = ''


@app.post('/api/csat/wrong-answers', status_code=201)
def create_csat_wrong_answer(payload: CsatWrongAnswerCreate):
    if not payload.student_name.strip():
        raise HTTPException(status_code=400, detail='학생 이름을 입력해 주세요.')
    csat_type = csat_type_for_number(payload.question_no)
    now = datetime.now().isoformat()
    with get_db() as conn:
        if payload.question_id is not None:
            question = conn.execute('SELECT id, question_no FROM csat_questions WHERE id=?', (payload.question_id,)).fetchone()
            if not question:
                raise HTTPException(status_code=400, detail='연결할 Question ID를 찾을 수 없습니다.')
            if question['question_no'] != payload.question_no:
                raise HTTPException(status_code=400, detail='오답 번호와 연결할 Question의 수능 번호가 다릅니다.')
        cursor = conn.execute('''INSERT INTO csat_wrong_answers
            (question_id, student_name, exam_name, question_no, csat_type_id, csat_type_name, wrong_answer, correct_answer, memo, source_filename, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?)''', (payload.question_id, payload.student_name.strip(), payload.exam_name.strip(), payload.question_no, csat_type['id'], csat_type['name'],
            payload.wrong_answer.strip(), payload.correct_answer.strip(), payload.memo.strip(), payload.source_filename.strip(), now))
        return dict(conn.execute('SELECT * FROM csat_wrong_answers WHERE id=?', (cursor.lastrowid,)).fetchone())


@app.get('/api/csat/wrong-answers')
def list_csat_wrong_answers(student: Optional[str] = None, exam: Optional[str] = None, type_id: Optional[str] = None,
                            question_no: Optional[int] = None, linked: Optional[bool] = None):
    filters, values = [], []
    for clause, value in (('w.student_name=?', student), ('w.exam_name=?', exam), ('w.csat_type_id=?', type_id), ('w.question_no=?', question_no)):
        if value: filters.append(clause); values.append(value)
    if linked is not None: filters.append('w.question_id IS NOT NULL' if linked else 'w.question_id IS NULL')
    where = f"WHERE {' AND '.join(filters)}" if filters else ''
    with get_db() as conn:
        rows = conn.execute(f'''SELECT w.*, w.id wrong_answer_id,
            q.source_id question_source_id, s.source_filename question_source_filename,
            q.answer question_answer, q.solution question_solution, q.raw_json question_raw_json
            FROM csat_wrong_answers w
            LEFT JOIN csat_questions q ON q.id=w.question_id
            LEFT JOIN csat_question_sources s ON s.id=q.source_id
            {where} ORDER BY w.id DESC''', values).fetchall()
    result = []
    for row in rows:
        item = dict(row)
        raw = json.loads(item.pop('question_raw_json') or '{}')
        item['question_linked'] = item['question_id'] is not None
        item['has_answer'] = bool(str(item.pop('question_answer') or '').strip())
        item['has_explanation'] = bool(str(item.pop('question_solution') or '').strip() or str(raw.get('explanation_html') or '').strip())
        result.append(item)
    return result


class CsatWrongLink(BaseModel):
    question_id: int


@app.patch('/api/csat/wrong-answers/{wrong_answer_id}/question')
def link_csat_wrong_question(wrong_answer_id: int, payload: CsatWrongLink):
    with get_db() as conn:
        wrong = conn.execute('SELECT * FROM csat_wrong_answers WHERE id=?', (wrong_answer_id,)).fetchone()
        question = conn.execute('SELECT * FROM csat_questions WHERE id=?', (payload.question_id,)).fetchone()
        if not wrong or not question:
            raise HTTPException(status_code=404, detail='오답 또는 Question을 찾을 수 없습니다.')
        if wrong['question_no'] != question['question_no']:
            raise HTTPException(status_code=400, detail='오답 번호와 Question의 수능 번호가 다릅니다.')
        conn.execute('UPDATE csat_wrong_answers SET question_id=? WHERE id=?', (payload.question_id, wrong_answer_id))
        return dict(conn.execute('SELECT * FROM csat_wrong_answers WHERE id=?', (wrong_answer_id,)).fetchone())


class CsatWrongAssessmentCreate(BaseModel):
    title: str = ''
    wrong_answer_ids: list[int] = Field(min_length=1, max_length=45)
    exclude_used: bool = False


@app.post('/api/csat/wrong-assessments', status_code=201)
def create_csat_wrong_assessment(payload: CsatWrongAssessmentCreate):
    unique_wrong_ids = list(dict.fromkeys(payload.wrong_answer_ids))
    with get_db() as conn:
        rows = conn.execute(f'''SELECT id, question_id FROM csat_wrong_answers
            WHERE id IN ({','.join('?' * len(unique_wrong_ids))})''', unique_wrong_ids).fetchall()
    by_id = {row['id']: row['question_id'] for row in rows}
    if len(by_id) != len(unique_wrong_ids):
        raise HTTPException(status_code=404, detail='선택한 오답 중 존재하지 않는 항목이 있습니다.')
    if any(by_id[wrong_id] is None for wrong_id in unique_wrong_ids):
        raise HTTPException(status_code=409, detail='Question ID가 연결되지 않은 오답이 있습니다.')
    question_ids = [by_id[wrong_id] for wrong_id in unique_wrong_ids]
    if len(set(question_ids)) != len(question_ids):
        raise HTTPException(status_code=409, detail='같은 Question이 중복 연결된 오답은 하나의 WRONG에 함께 넣을 수 없습니다.')
    return compose_csat_assessment(CsatAssessmentCreate(
        assessment_type='wrong', title=payload.title or 'BuildIt WRONG', question_ids=question_ids,
        count=len(question_ids), exclude_used=payload.exclude_used,
    ))


def render_csat_html(questions: list[dict], title: str = 'BuildIt 수능 영어', preserve_order: bool = False) -> str:
    def esc(value):
        import html
        return html.escape(str(value or ''))
    blocks = []
    ordered = questions if preserve_order else sorted(questions, key=lambda item: item['question_no'])
    for q in ordered:
        choices = ''.join(f'<li>{esc(choice)}</li>' for choice in q.get('choices', []))
        flag = '<span class="flag">유형 확인 필요</span>' if q.get('type_mismatch') else ''
        blocks.append(f'''<article class="question" data-question-id="{q.get('id', '')}" data-day-no="{q.get('day_no') or ''}"><nav class="question-tools"><button onclick="moveQuestion(this,-1)">↑</button><button onclick="moveQuestion(this,1)">↓</button><button onclick="this.closest('.question').remove()">삭제</button></nav><h2>{q['question_no']}. <span contenteditable="true">{esc(q.get('prompt'))}</span> {flag}</h2>
            <div class="passage" contenteditable="true">{esc(q.get('passage')).replace(chr(10), '<br>')}</div>
            <ol class="choices" contenteditable="true">{choices}</ol><small contenteditable="true">{esc(q.get('footnote'))}</small></article>''')
    return f'''<!doctype html><html lang="ko"><meta charset="utf-8"><title>{esc(title)}</title><style>
        @page{{size:A4;margin:12mm}}*{{box-sizing:border-box}}body{{font-family:"Noto Serif KR","Malgun Gothic",serif;margin:0;color:#111}}
        header{{display:flex;justify-content:space-between;border-bottom:2px solid #111;margin-bottom:12px}}header b{{font-size:22px}}
        .toolbar{{position:sticky;top:0;background:#fff4cf;padding:8px;text-align:center;z-index:2}}.paper{{column-count:2;column-gap:28px;column-rule:1px solid #222}}
        .question{{break-inside:avoid;page-break-inside:avoid;margin:0 0 18px;font-size:11.5px;line-height:1.55;position:relative}}.question-tools{{display:none;position:absolute;right:0;top:-5px}}.question:hover .question-tools{{display:block}}h2{{font-size:12px;margin:0 0 7px}}.passage{{text-align:justify;margin-left:14px}}
        .choices{{list-style:none;padding:0 0 0 14px;margin:8px 0;counter-reset:item}}.choices li{{counter-increment:item}}.choices li:before{{content:counter(item, circle) " ";}}
        .flag{{font:10px sans-serif;color:#a33;border:1px solid #a33;padding:1px 4px}}[contenteditable=true]:focus{{outline:2px solid #e5b94f;background:#fff9e8}}
        @media print{{.toolbar,.question-tools{{display:none!important}}.paper{{column-fill:auto}}.question:nth-of-type(4n+1):not(:first-child){{break-before:page}}}}@media(max-width:800px){{.paper{{column-count:1;column-rule:0}}}}
    </style><body><div class="toolbar">문구를 클릭해 수정할 수 있습니다. <button onclick="print()">인쇄</button> <button onclick="saveEdited()">편집 HTML 저장</button></div>
    <header><b contenteditable="true">{esc(title)}</b><span>BuildIt 자체 제작 시험지 · A4 2단 · 페이지당 4문항 목표</span></header><main class="paper">{''.join(blocks)}</main><script>function moveQuestion(button,direction){{const item=button.closest('.question'),parent=item.parentElement,sibling=direction<0?item.previousElementSibling:item.nextElementSibling;if(!sibling)return;direction<0?parent.insertBefore(item,sibling):parent.insertBefore(sibling,item)}}function saveEdited(){{const blob=new Blob(['<!doctype html>'+document.documentElement.outerHTML],{{type:'text/html;charset=utf-8'}});const a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download='buildit-csat-edited.html';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),500)}}</script></body></html>'''


def render_csat_explanation_html(questions: list[dict], title: str) -> str:
    import html
    blocks = []
    for item in questions:
        raw = json.loads(item.get('raw_json') or '{}')
        explanation = raw.get('explanation_html') or html.escape(item.get('solution') or '해설 없음').replace('\n', '<br>')
        blocks.append(f'''<article class="explanation" data-question-id="{item['id']}" data-day-no="{item.get('day_no') or ''}">
            <h2>{item['question_no']}번 · {html.escape(item.get('csat_type_name') or '')}</h2>
            <p><b>정답</b> {html.escape(item.get('answer') or '')}</p><div contenteditable="true">{explanation}</div></article>''')
    return f'''<!doctype html><html lang="ko"><meta charset="utf-8"><title>{html.escape(title)} 해설</title><style>
        @page{{size:A4;margin:14mm}}body{{font-family:"Noto Serif KR","Malgun Gothic",serif;color:#211b13;background:#fffaf0}}
        main{{columns:2;column-gap:28px}}article{{break-inside:avoid;border-top:2px solid #d58a1f;padding:8px 4px 18px;line-height:1.6}}
        h1{{color:#c66f12}}h2{{font-size:14px}}[contenteditable=true]:focus{{outline:2px solid #e5b94f;background:#fff}}
        @media(max-width:800px){{main{{columns:1}}}}</style><body><h1 contenteditable="true">{html.escape(title)} 해설</h1><main>{''.join(blocks)}</main></body></html>'''


def _safe_csat_fragment(value: str) -> str:
    fragment = re.sub(r'(?is)<(?:script|iframe|object|embed|form)\b.*?</(?:script|iframe|object|embed|form)>', '', value or '')
    fragment = re.sub(r'''(?is)\s+on[a-z]+\s*=\s*(?:"[^"]*"|'[^']*')''', '', fragment)
    return re.sub(r'(?i)javascript\s*:', '', fragment)


def _daily_question_content(item: dict) -> str:
    import html
    raw = json.loads(item.get('raw_json') or '{}')
    if raw.get('question_html'):
        return _safe_csat_fragment(raw['question_html'])
    choices = ''.join(f'<li>{html.escape(str(choice))}</li>' for choice in item.get('choices', []))
    return f'''<h2>{item['question_no']}. {html.escape(item.get('prompt') or '')}</h2>
        <div class="passage">{html.escape(item.get('passage') or '').replace(chr(10), '<br>')}</div><ol>{choices}</ol>'''


def render_daily_problem_html(questions: list[dict], title: str) -> str:
    import html
    pages = []
    days = sorted({int(item['day_no']) for item in questions})
    for day_no in days:
        day_items = [item for item in questions if item['day_no'] == day_no]
        for page_index in range(0, len(day_items), 2):
            blocks = ''.join(f'''<article class="daily-question" data-question-id="{item['id']}" data-day-no="{day_no}">
                <div class="daily-question-content" contenteditable="true">{_daily_question_content(item)}</div></article>'''
                for item in day_items[page_index:page_index + 2])
            pages.append(f'''<section class="daily-page" data-day-no="{day_no}"><header><strong>Day {day_no}</strong>
                <span>{html.escape(title)} · 수능 번호 유형 파악 훈련</span></header><main>{blocks}</main><footer>BuildIt DAILY · {day_no}</footer></section>''')
    return f'''<!doctype html><html lang="ko"><meta charset="utf-8"><title>{html.escape(title)}</title><style>
        @page{{size:A4;margin:0}}*{{box-sizing:border-box}}body{{margin:0;background:#ddd;color:#17120d;font-family:"Noto Serif KR","Malgun Gothic",serif}}
        .daily-page{{width:210mm;min-height:297mm;margin:0 auto 8mm;background:white;padding:20mm 20mm 14mm;break-after:page;position:relative}}
        header{{display:flex;align-items:flex-end;border-bottom:3px double #ad6708;margin-bottom:10mm;color:#a95f04}}
        header strong{{display:grid;place-items:end start;width:35mm;height:28mm;padding:0 3mm 2mm;background:#b66b08;color:white;font:900 27px Arial}}
        header span{{margin-left:auto;padding:0 0 3mm;font:800 14px "Malgun Gothic"}}main{{display:grid;gap:15mm}}
        .daily-question{{break-inside:avoid;min-height:105mm;font-size:11.5px;line-height:1.55}}.daily-question :is(article,section){{margin:0}}
        .daily-question h2{{font-size:12.5px}}.daily-question .passage{{text-align:justify}}.daily-question ol{{padding-left:22px}}
        footer{{position:absolute;left:20mm;bottom:10mm;color:#b66b08;font:700 10px Arial}}[contenteditable=true]:focus{{outline:2px solid #df9b34;background:#fff8e9}}
        @media(max-width:800px){{.daily-page{{width:100%;min-height:auto;margin:0;padding:24px}}}}@media print{{body{{background:white}}.daily-page{{margin:0}}}}</style>
        <body>{''.join(pages)}</body></html>'''


def render_daily_explanation_html(questions: list[dict], title: str) -> str:
    import html
    pages = []
    for day_no in sorted({int(item['day_no']) for item in questions}):
        blocks = []
        for item in [question for question in questions if question['day_no'] == day_no]:
            raw = json.loads(item.get('raw_json') or '{}')
            explanation = _safe_csat_fragment(raw.get('explanation_html') or '')
            if not explanation:
                explanation = html.escape(item.get('solution') or '해설 없음').replace('\n', '<br>')
            blocks.append(f'''<article class="daily-explanation" data-question-id="{item['id']}" data-day-no="{day_no}">
                <h2>{item['question_no']}번 <span>정답 {html.escape(item.get('answer') or '')}</span></h2>
                <div contenteditable="true">{explanation}</div></article>''')
        pages.append(f'''<section class="daily-answer-page" data-day-no="{day_no}"><header><b>Day {day_no}</b><strong>정답과 해설</strong></header>
            <main>{''.join(blocks)}</main><footer>{html.escape(title)} · {day_no}</footer></section>''')
    return f'''<!doctype html><html lang="ko"><meta charset="utf-8"><title>{html.escape(title)} 정답과 해설</title><style>
        @page{{size:A4;margin:0}}*{{box-sizing:border-box}}body{{margin:0;background:#d9d2c4;color:#271f15;font-family:"Noto Sans KR","Malgun Gothic",sans-serif}}
        .daily-answer-page{{width:210mm;min-height:297mm;margin:0 auto 8mm;padding:18mm;background:#fff9e9;break-after:page;position:relative}}
        header{{border-top:2px solid #b76b08;padding:7mm 0 5mm;color:#b76b08;display:flex;gap:8px;align-items:baseline}}header b{{font-size:18px}}header strong{{font-size:13px}}
        main{{column-count:2;column-gap:10mm;column-rule:1px solid #ead5ad}}.daily-explanation{{break-inside:avoid;border-top:1px solid #d18a24;padding:5mm 0 7mm;font-size:10.5px;line-height:1.62}}
        h2{{font-size:13px;margin:0 0 3mm;color:#2d251b}}h2 span{{color:#b76b08;margin-left:8px}}footer{{position:absolute;right:18mm;bottom:9mm;color:#9b6b2d;font-size:9px}}
        [contenteditable=true]:focus{{outline:2px solid #df9b34;background:white}}@media(max-width:800px){{.daily-answer-page{{width:100%;min-height:auto;margin:0;padding:24px}}main{{column-count:1}}}}
        @media print{{body{{background:white}}.daily-answer-page{{margin:0}}}}</style><body>{''.join(pages)}</body></html>'''


def _structured_csat_text(value: str, markup: list, field: str) -> str:
    """Render JSON V1 text without treating model-provided strings as HTML."""
    import html
    rendered = html.escape(str(value or '')).replace('\n', '<br>')
    for mark in markup if isinstance(markup, list) else []:
        if not isinstance(mark, dict) or str(mark.get('field') or 'passage') != field:
            continue
        target = html.escape(str(mark.get('text') or mark.get('target') or ''))
        if not target or target not in rendered:
            continue
        kind = str(mark.get('type') or '').lower()
        replacement = (f'<u>{target}</u>' if kind == 'underline' else
                       f'<strong>{target}</strong>' if kind in ('bold', 'emphasis') else
                       f'<span class="blank">{target}</span>' if kind == 'blank' else target)
        if kind in ('box', 'given_sentence'):
            replacement = f'<span class="given-sentence">{target}</span>'
        rendered = rendered.replace(target, replacement, 1)
    return rendered


def _structured_csat_question(item: dict, include_passage: bool = True) -> str:
    import html
    raw = json.loads(item.get('raw_json') or '{}')
    if raw.get('question_html'):
        return _safe_csat_fragment(raw['question_html'])
    problem = raw.get('problem') if isinstance(raw.get('problem'), dict) else {}
    markup = raw.get('markup') or problem.get('markup') or []
    instruction = problem.get('instruction', item.get('prompt') or '')
    passage = problem.get('passage', item.get('passage') or '')
    choices = problem.get('choices') if isinstance(problem.get('choices'), list) else item.get('choices', [])
    choice_html = ''.join(f'<li>{_structured_csat_text(str(choice), markup, "choices")}</li>' for choice in choices)
    passage_html = f'<div class="passage" contenteditable="true">{_structured_csat_text(passage, markup, "passage")}</div>' if include_passage else ''
    return f'''<h2><span contenteditable="true">{_structured_csat_text(instruction, markup, 'instruction')}</span></h2>
        {passage_html}<ol class="choices" contenteditable="true">{choice_html}</ol>'''


def render_csat_problem_document(questions: list[dict], title: str, renderer: Literal['compact', 'full']) -> str:
    """Editable A4 two-column output. CSS flows content; it never hard-codes questions per page."""
    import html
    ordered = questions if renderer == 'compact' else sorted(questions, key=lambda item: item['question_no'])
    blocks, seen_common = [], set()
    for item in ordered:
        raw = json.loads(item.get('raw_json') or '{}')
        common_id = str(raw.get('common_passage_id') or '')
        include_passage = not common_id or common_id not in seen_common
        if common_id:
            seen_common.add(common_id)
        group = f' data-common-passage-id="{html.escape(common_id)}"' if common_id else ''
        day = f' data-day-no="{item.get("day_no") or ""}"'
        blocks.append(f'''<article class="question" data-question-id="{item.get('id', '')}"{day}{group}>
            <nav class="question-tools"><button onclick="moveQuestion(this,-1)">↑</button><button onclick="moveQuestion(this,1)">↓</button><button onclick="this.closest('.question').remove()">삭제</button></nav>
            <div class="question-number">{item['question_no']}.</div><div class="question-content">{_structured_csat_question(item, include_passage)}</div></article>''')
    density = 'full-reading' if renderer == 'full' else 'compact'
    subtitle = '18–45 수능 독해형 · 문항 길이에 따른 자동 흐름' if renderer == 'full' else 'HALF · WRONG · DAILY Compact'
    return f'''<!doctype html><html lang="ko"><meta charset="utf-8"><title>{html.escape(title)}</title><style>
        @page{{size:A4;margin:11mm}}*{{box-sizing:border-box}}body{{font-family:"Noto Serif KR","Malgun Gothic",serif;margin:0;color:#111}}
        .toolbar{{position:sticky;top:0;background:#fff4cf;padding:7px;text-align:center;z-index:3}}header{{display:flex;justify-content:space-between;align-items:end;border-bottom:2px solid #111;margin-bottom:8px}}header b{{font-size:19px}}
        .paper{{column-count:2;column-gap:8mm;column-rule:1px solid #333;column-fill:auto}}.question{{display:grid;grid-template-columns:20px 1fr;break-inside:avoid;page-break-inside:avoid;margin:0 0 11px;font-size:10.5px;line-height:1.44;position:relative}}
        .full-reading .question{{font-size:9.5pt;line-height:1.38;margin-bottom:9px}}.question-number{{font-weight:800}}.question-content h2{{font:inherit;font-weight:600;margin:0 0 4px}}.passage{{text-align:justify;white-space:normal}}.choices{{list-style:none;padding:0;margin:5px 0;counter-reset:item}}.choices li{{counter-increment:item}}.choices li:before{{content:counter(item, circle) " ";}}
        .blank{{display:inline-block;min-width:42px;border-bottom:1px solid #111;color:transparent}}.given-sentence{{display:block;border:1px solid #333;padding:5px 7px;margin:5px 0}}.question-tools{{display:none;position:absolute;right:0;top:-6px;background:white}}.question:hover .question-tools{{display:block}}[contenteditable=true]:focus{{outline:2px solid #e5b94f;background:#fff9e8}}
        @media(max-width:800px){{.paper{{column-count:1;column-rule:0}}}}@media print{{.toolbar,.question-tools{{display:none!important}}}}
    </style><body class="{density}"><div class="toolbar">문구를 클릭해 수정할 수 있습니다. <button onclick="print()">인쇄</button> <button onclick="saveEdited()">편집 HTML 저장</button></div>
    <header><b contenteditable="true">{html.escape(title)}</b><span>{subtitle}</span></header><main class="paper">{''.join(blocks)}</main>
    <script>function moveQuestion(button,direction){{const item=button.closest('.question'),parent=item.parentElement,sibling=direction<0?item.previousElementSibling:item.nextElementSibling;if(!sibling)return;direction<0?parent.insertBefore(item,sibling):parent.insertBefore(sibling,item)}}function saveEdited(){{const blob=new Blob(['<!doctype html>'+document.documentElement.outerHTML],{{type:'text/html;charset=utf-8'}});const a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download='buildit-csat-edited.html';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),500)}}</script></body></html>'''


def render_assessment_problem_html(assessment: dict) -> str:
    if assessment['assessment_type'] == 'daily':
        return render_daily_problem_html(assessment['items'], assessment['title']).replace(
            '<body>', f'<body data-template-id="{assessment["template_id"]}" data-assessment-type="daily">', 1)
    renderer = 'full' if assessment['assessment_type'] == 'full' else 'compact'
    document = render_csat_problem_document(assessment['items'], assessment['title'], renderer)
    return document.replace('<body ', f'<body data-template-id="{assessment["template_id"]}" data-assessment-type="{assessment["assessment_type"]}" ', 1)


def render_assessment_explanation_html(assessment: dict) -> str:
    if assessment['assessment_type'] == 'daily':
        return render_daily_explanation_html(assessment['items'], assessment['title'])
    document = render_csat_explanation_html(assessment['items'], assessment['title'])
    return document.replace('<body>', f'<body data-template-id="{assessment["template_id"]}" data-assessment-type="{assessment["assessment_type"]}">', 1)


@app.get('/api/csat/assessments/{assessment_id}/problem.html', response_class=HTMLResponse)
def render_saved_assessment_problem(assessment_id: int):
    with get_db() as conn:
        assessment = _assessment_detail(conn, assessment_id)
    return render_assessment_problem_html(assessment)


@app.get('/api/csat/assessments/{assessment_id}/explanation.html', response_class=HTMLResponse)
def render_saved_assessment_explanation(assessment_id: int):
    with get_db() as conn:
        assessment = _assessment_detail(conn, assessment_id)
    return render_assessment_explanation_html(assessment)


@app.get('/api/csat/exam.html', response_class=HTMLResponse)
def export_csat_exam_html(ids: str = '', exam_kind: Optional[Literal['half', 'full']] = None, title: str = 'BuildIt 수능 영어'):
    selected = [int(value) for value in ids.split(',') if value.strip().isdigit()]
    filters, values = [], []
    if selected: filters.append(f"q.id IN ({','.join('?' * len(selected))})"); values.extend(selected)
    if exam_kind: filters.append('q.exam_kind=?'); values.append(exam_kind)
    where = f"WHERE {' AND '.join(filters)}" if filters else ''
    with get_db() as conn:
        rows = conn.execute(f'SELECT q.* FROM csat_questions q {where} ORDER BY q.question_no', values).fetchall()
    items = []
    for row in rows:
        item = dict(row); item['choices'] = json.loads(item['choices_json']); item['type_mismatch'] = bool(item['type_mismatch']); items.append(item)
    return render_csat_problem_document(items, title, 'full' if exam_kind == 'full' else 'compact')


# ==================================================================================
# 수능영어 Wiki — 평가원 기출(csat_exams)과 출제 DNA
# 내신Wiki의 학교 digital_twin DNA와 저장소를 분리한다. DNA는 항상 CLAIM+EVIDENCE이고,
# provenance로 ACTUAL_EXAM(실제 문항 근거) / OFFICIAL_SOURCE(평가원 공식 해설) /
# EXPERT_ANALYSIS(강사 공개 분석) / WIKI_SYNTHESIS(위키 종합)를 구분한다 (§14: 단정 금지).
# 쓰기 경로는 서명 identity의 ADMIN 역할만 허용한다 (?role=ADMIN 표시값이 아니라 JWT 역할).
# ==================================================================================

CSAT_EXAM_TYPES = {'CSAT', 'JUNE_MOCK', 'SEPTEMBER_MOCK'}
CSAT_RESOURCE_TYPES = {'QUESTION_PAPER', 'ANSWER', 'ANALYSIS', 'TEACHER_NOTE'}
CSAT_DNA_DIMENSIONS = {
    'MAIN_IDEA', 'DETAIL', 'VOCABULARY', 'SYNTAX', 'REFERENCE', 'COHESION', 'LOGIC', 'INFERENCE',
    'PARAGRAPH_STRUCTURE', 'DISCOURSE_MARKER', 'CAUSE_EFFECT', 'CONTRAST', 'EXAMPLE_GENERALIZATION',
    'ABSTRACT_CONCEPT', 'DISTRACTOR_TRAP', 'TIME_PRESSURE',
}
CSAT_TRAP_TAGS = {
    'WORD_ECHO', 'PARTIAL_TRUE', 'TRUE_NOT_ANSWER', 'SCOPE_EXPANSION', 'CAUSAL_REVERSAL',
    'SUBJECT_SHIFT', 'EXTREME_GENERALIZATION', 'OPPOSITE_MEANING', 'DETAIL_AS_MAIN', 'NO_SUPPORT',
}
CSAT_DNA_PROVENANCE = {'ACTUAL_EXAM', 'OFFICIAL_SOURCE', 'EXPERT_ANALYSIS', 'WIKI_SYNTHESIS'}
CSAT_DNA_STATUSES = {'AI_PROPOSED', 'TEACHER_CONFIRMED', 'TEACHER_EDITED', 'REJECTED'}
CSAT_DNA_CLAIM_TYPES = {'CORE_TRAIT', 'REPEATED_SKILL', 'MAJOR_TRAP', 'HIGH_DIFFICULTY', 'SKILL_DEMAND'}
CSAT_COMPARISON_VERDICTS = {'REPEATED', 'STRENGTHENED', 'REDUCED', 'NEW', 'CHANGED'}
# 강사 분석과 기존 근거의 관계 4분류. 우열이 아니라 관점 차이를 보존하기 위한 값이다.
CSAT_AGREEMENT_KINDS = {'AGREEMENT', 'DIFFERENT_EMPHASIS', 'EXPERT_ONLY', 'UNKNOWN'}


class CsatExamCreate(BaseModel):
    exam_year: int
    exam_type: str
    subject: str = 'ENGLISH'
    exam_date: str = ''
    label: str = ''


class CsatExamQuestionIn(BaseModel):
    question_no: int
    csat_type_id: str = ''
    csat_type_name: str = ''
    passage: str = ''
    prompt: str = ''
    choices: list[str] = []
    answer: str = ''
    solution: str = ''
    footnote: str = ''
    group_label: str = ''
    source_reference: str = ''


class CsatExamQuestionsImport(BaseModel):
    questions: list[CsatExamQuestionIn]
    source_filename: str = 'csat-exam-questions'


class CsatDnaWrite(BaseModel):
    entry_type: str
    tag: str
    choice_no: Optional[int] = None
    note: str = ''
    evidence: list[dict] = []
    importance: int = 2
    provenance: str = 'ACTUAL_EXAM'
    expert: str = ''
    agreement: bool = False
    expert_source_id: Optional[int] = None
    timestamp_start: Optional[int] = None
    timestamp_end: Optional[int] = None
    agreement_kind: str = ''


class CsatDnaUpdate(BaseModel):
    tag: Optional[str] = None
    choice_no: Optional[int] = None
    note: Optional[str] = None
    evidence: Optional[list[dict]] = None
    importance: Optional[int] = Field(default=None, ge=1, le=3)
    provenance: Optional[str] = None
    expert: Optional[str] = None
    agreement: Optional[bool] = None
    expert_source_id: Optional[int] = None
    timestamp_start: Optional[int] = None
    timestamp_end: Optional[int] = None
    agreement_kind: Optional[str] = None
    status: Optional[str] = None


class CsatExpertSourceCreate(BaseModel):
    expert: str
    target_exam_id: int
    video_url: str
    video_title: str = ''
    published_at: str = ''
    source_type: str = 'EXPERT_ANALYSIS'
    verified_note: str = ''


class CsatDnaClaimWrite(BaseModel):
    claim_type: str
    tag: str = ''
    claim_text: str
    evidence: list[dict] = []
    importance: int = Field(default=2, ge=1, le=3)
    provenance: str = 'WIKI_SYNTHESIS'
    expert: str = ''
    agreement: bool = False
    expert_source_id: Optional[int] = None
    timestamp_start: Optional[int] = None
    timestamp_end: Optional[int] = None
    agreement_kind: str = ''


class CsatDnaClaimUpdate(BaseModel):
    claim_type: Optional[str] = None
    tag: Optional[str] = None
    claim_text: Optional[str] = None
    evidence: Optional[list[dict]] = None
    importance: Optional[int] = Field(default=None, ge=1, le=3)
    provenance: Optional[str] = None
    expert: Optional[str] = None
    agreement: Optional[bool] = None
    expert_source_id: Optional[int] = None
    timestamp_start: Optional[int] = None
    timestamp_end: Optional[int] = None
    agreement_kind: Optional[str] = None
    status: Optional[str] = None


class CsatDnaComparisonWrite(BaseModel):
    exam_a_id: int
    exam_b_id: int
    tag: str
    verdict: str
    claim_text: str
    evidence: list[dict] = []
    provenance: str = 'WIKI_SYNTHESIS'
    expert: str = ''
    agreement: bool = False
    expert_source_id: Optional[int] = None
    timestamp_start: Optional[int] = None
    timestamp_end: Optional[int] = None
    agreement_kind: str = ''


class CsatDnaComparisonUpdate(BaseModel):
    tag: Optional[str] = None
    verdict: Optional[str] = None
    claim_text: Optional[str] = None
    evidence: Optional[list[dict]] = None
    provenance: Optional[str] = None
    expert: Optional[str] = None
    agreement: Optional[bool] = None
    expert_source_id: Optional[int] = None
    timestamp_start: Optional[int] = None
    timestamp_end: Optional[int] = None
    agreement_kind: Optional[str] = None
    status: Optional[str] = None


def _require_csat_admin(request: Request):
    identity = getattr(request.state, 'wiki_identity', None)
    if identity is None or not wiki_workspace.is_workspace_admin(identity):
        raise HTTPException(status_code=403, detail='평가원 DNA 등록·관리는 ADMIN만 가능합니다.')
    return identity


def _csat_evidence_issues(evidence: list[dict]) -> list[str]:
    issues = []
    for index, item in enumerate(evidence):
        if not isinstance(item, dict):
            issues.append(f'evidence[{index}]는 객체여야 합니다.')
            continue
        number = item.get('question_no')
        if not isinstance(number, int) or not 1 <= number <= 99:
            issues.append(f'evidence[{index}].question_no가 유효하지 않습니다.')
        if not item.get('exam_id') and not (item.get('exam_year') and item.get('exam_type')):
            issues.append(f'evidence[{index}]에는 exam_id 또는 exam_year+exam_type이 필요합니다.')
    return issues


def _csat_expert_issues(conn, provenance: str, expert: str, evidence: list[dict], source_id, ts_start, ts_end,
                        agreement_kind: str) -> list[str]:
    """EXPERT_ANALYSIS는 출처(영상)·구간(초)·근거 문항·합의 분류를 모두 갖춰야 한다.

    근거 없는 강사 인용을 DNA로 등록하지 못하게 하는 게이트다 (§14: 단정 금지)."""
    if provenance != 'EXPERT_ANALYSIS':
        return [] if not (agreement_kind or '').strip() else ['agreement_kind는 EXPERT_ANALYSIS에서만 사용한다.']
    issues = []
    if not (expert or '').strip():
        issues.append('강사 분석에는 expert(예: 이명학)를 기록해야 합니다.')
    if not evidence:
        issues.append('EXPERT_ANALYSIS도 CLAIM+EVIDENCE — 근거 문항(evidence)이 필요합니다.')
    issues.extend(_csat_evidence_issues(evidence))
    if not source_id:
        issues.append('EXPERT_ANALYSIS에는 expert_source_id(출처 영상)가 필요합니다.')
    elif not conn.execute('SELECT id FROM csat_expert_sources WHERE id=?', (source_id,)).fetchone():
        issues.append(f'존재하지 않는 expert_source_id입니다: {source_id}')
    if not isinstance(ts_start, int) or not isinstance(ts_end, int) or ts_start < 0 or ts_end <= ts_start:
        issues.append('EXPERT_ANALYSIS에는 유효한 timestamp_start/timestamp_end(초)가 필요합니다.')
    if agreement_kind not in CSAT_AGREEMENT_KINDS:
        issues.append(f'EXPERT_ANALYSIS에는 agreement_kind({"/".join(sorted(CSAT_AGREEMENT_KINDS))})가 필요합니다.')
    return issues


def _csat_dna_validate(entry: CsatDnaWrite, entry_type: str, tag: str, choice_no, provenance: str, expert: str):
    if entry_type not in {'DNA', 'TRAP'}:
        raise HTTPException(status_code=400, detail='entry_type은 DNA 또는 TRAP이어야 합니다.')
    allowed = CSAT_DNA_DIMENSIONS if entry_type == 'DNA' else CSAT_TRAP_TAGS
    if tag not in allowed:
        raise HTTPException(status_code=400, detail=f'{entry_type} 태그가 분류 체계에 없습니다: {tag}')
    if entry_type == 'TRAP' and not (isinstance(choice_no, int) and 1 <= choice_no <= 7):
        raise HTTPException(status_code=400, detail='TRAP은 오답 선지 번호(choice_no 1~7)가 필요합니다.')
    if provenance not in CSAT_DNA_PROVENANCE:
        raise HTTPException(status_code=400, detail=f'알 수 없는 provenance입니다: {provenance}')
    if provenance == 'EXPERT_ANALYSIS' and not expert.strip():
        raise HTTPException(status_code=400, detail='강사 분석에는 expert(예: 조정식, 이명학)을 기록해야 합니다.')
    if provenance == 'ACTUAL_EXAM' and not entry.evidence:
        raise HTTPException(status_code=400, detail='ACTUAL_EXAM 근거 문항(evidence)이 필요합니다.')


def _csat_dna_response(row: sqlite3.Row, sources: dict | None = None) -> dict:
    item = dict(row)
    item['evidence'] = json.loads(item.pop('evidence_json') or '[]')
    item['agreement'] = bool(item['agreement'])
    source = (sources or {}).get(item.get('expert_source_id'))
    if source:
        item['expert_video_url'] = source['video_url']
        item['expert_video_title'] = source['video_title']
        item['expert_published_at'] = source['published_at']
    return item


def _csat_expert_source_map(conn) -> dict:
    return {row['id']: dict(row) for row in conn.execute('SELECT * FROM csat_expert_sources').fetchall()}


def _csat_exam_row(conn, exam_id: int):
    row = conn.execute('SELECT * FROM csat_exams WHERE id=?', (exam_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='평가를 찾을 수 없습니다.')
    return row


def _csat_exam_response(conn, row) -> dict:
    item = dict(row)
    item['question_count'] = conn.execute('SELECT COUNT(*) c FROM csat_questions WHERE exam_id=?', (row['id'],)).fetchone()['c']
    item['resource_count'] = conn.execute('SELECT COUNT(*) c FROM csat_exam_resources WHERE exam_id=?', (row['id'],)).fetchone()['c']
    item['dna_count'] = conn.execute("SELECT COUNT(*) c FROM csat_question_dna WHERE exam_id=? AND status<>'REJECTED'", (row['id'],)).fetchone()['c']
    item['claim_count'] = conn.execute("SELECT COUNT(*) c FROM csat_dna_claims WHERE exam_id=? AND status<>'REJECTED'", (row['id'],)).fetchone()['c']
    item['expert_count'] = conn.execute('''SELECT COUNT(*) c FROM (
        SELECT id FROM csat_question_dna WHERE exam_id=? AND provenance='EXPERT_ANALYSIS' AND status<>'REJECTED'
        UNION ALL SELECT id FROM csat_dna_claims WHERE exam_id=? AND provenance='EXPERT_ANALYSIS' AND status<>'REJECTED')''',
        (row['id'], row['id'])).fetchone()['c']
    return item


@app.get('/api/csat/dna/taxonomy')
def csat_dna_taxonomy():
    return {'dimensions': sorted(CSAT_DNA_DIMENSIONS), 'traps': sorted(CSAT_TRAP_TAGS),
            'provenance': sorted(CSAT_DNA_PROVENANCE), 'statuses': sorted(CSAT_DNA_STATUSES),
            'verdicts': sorted(CSAT_COMPARISON_VERDICTS), 'claim_types': sorted(CSAT_DNA_CLAIM_TYPES),
            'agreement_kinds': sorted(CSAT_AGREEMENT_KINDS),
            'exam_types': sorted(CSAT_EXAM_TYPES), 'resource_types': sorted(CSAT_RESOURCE_TYPES)}


@app.post('/api/csat/exams', status_code=201)
def create_csat_exam(payload: CsatExamCreate, request: Request):
    _require_csat_admin(request)
    if payload.exam_type not in CSAT_EXAM_TYPES:
        raise HTTPException(status_code=400, detail=f'알 수 없는 시험 유형입니다: {payload.exam_type}')
    if not 2000 <= payload.exam_year <= 2100:
        raise HTTPException(status_code=400, detail='exam_year(학년도)를 확인해 주세요.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        duplicate = conn.execute('SELECT id FROM csat_exams WHERE exam_year=? AND exam_type=? AND subject=?',
                                 (payload.exam_year, payload.exam_type, payload.subject)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail=f'이미 등록된 시험입니다. (exam_id={duplicate["id"]})')
        cursor = conn.execute('INSERT INTO csat_exams(exam_year,exam_type,subject,exam_date,label,created_at) VALUES(?,?,?,?,?,?)',
                              (payload.exam_year, payload.exam_type, payload.subject, payload.exam_date, payload.label, now))
        row = conn.execute('SELECT * FROM csat_exams WHERE id=?', (cursor.lastrowid,)).fetchone()
        return _csat_exam_response(conn, row)


@app.get('/api/csat/exams')
def list_csat_exams():
    with get_db() as conn:
        rows = conn.execute('SELECT * FROM csat_exams ORDER BY exam_year DESC, exam_type').fetchall()
        return [_csat_exam_response(conn, row) for row in rows]


@app.get('/api/csat/exams/{exam_id}')
def get_csat_exam(exam_id: int):
    with get_db() as conn:
        row = _csat_exam_row(conn, exam_id)
        item = _csat_exam_response(conn, row)
        item['resources'] = [dict(r) for r in conn.execute(
            'SELECT id,resource_type,original_name,original_type,created_at FROM csat_exam_resources WHERE exam_id=? ORDER BY resource_type,id', (exam_id,)).fetchall()]
        return item


@app.post('/api/csat/exams/{exam_id}/resources', status_code=201)
async def upload_csat_exam_resource(exam_id: int, request: Request, resource_type: str = Form(...), file: UploadFile = File(...)):
    _require_csat_admin(request)
    if resource_type not in CSAT_RESOURCE_TYPES:
        raise HTTPException(status_code=400, detail=f'알 수 없는 자료 종류입니다: {resource_type}')
    data = await file.read()
    if not data:
        raise HTTPException(status_code=400, detail='빈 파일은 업로드할 수 없습니다.')
    if len(data) > 30 * 1024 * 1024:
        raise HTTPException(status_code=413, detail='평가 자료는 30MB 이하여야 합니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        _csat_exam_row(conn, exam_id)
        cursor = conn.execute('INSERT INTO csat_exam_resources(exam_id,resource_type,original_name,original_type,original_blob,created_at) VALUES(?,?,?,?,?,?)',
                              (exam_id, resource_type, file.filename or 'original', file.content_type or 'application/octet-stream', data, now))
    return {'id': cursor.lastrowid, 'exam_id': exam_id, 'resource_type': resource_type,
            'original_name': file.filename or 'original', 'size': len(data)}


@app.get('/api/csat/exam-resources/{resource_id}/original')
def open_csat_exam_resource(resource_id: int):
    with get_db() as conn:
        row = conn.execute('SELECT original_blob,original_type,original_name FROM csat_exam_resources WHERE id=?', (resource_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        safe_name = re.sub(r'[^0-9A-Za-z._-]', '_', row['original_name'])
        return Response(row['original_blob'], media_type=row['original_type'], headers={'Content-Disposition': f'inline; filename="{safe_name}"'})


@app.delete('/api/csat/exam-resources/{resource_id}')
def delete_csat_exam_resource(resource_id: int, request: Request):
    _require_csat_admin(request)
    with get_db() as conn:
        row = conn.execute('SELECT id FROM csat_exam_resources WHERE id=?', (resource_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='자료를 찾지 못했습니다.')
        conn.execute('DELETE FROM csat_exam_resources WHERE id=?', (resource_id,))
    return {'deleted_resource_id': resource_id}


@app.post('/api/csat/exams/{exam_id}/questions', status_code=201)
def import_csat_exam_questions(exam_id: int, payload: CsatExamQuestionsImport, request: Request):
    """평가 단위로 구조화된 문항(문제+정답 연결)을 등록한다. 원본 회차 source를 만들고 csat_questions에 exam_id로 연결한다."""
    _require_csat_admin(request)
    if not payload.questions:
        raise HTTPException(status_code=400, detail='등록할 문항이 없습니다.')
    numbers = [question.question_no for question in payload.questions]
    if len(set(numbers)) != len(numbers):
        raise HTTPException(status_code=400, detail='문항번호가 중복되었습니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        exam = _csat_exam_row(conn, exam_id)
        existing = [row['question_no'] for row in conn.execute('SELECT question_no FROM csat_questions WHERE exam_id=?', (exam_id,)).fetchall()]
        if existing:
            raise HTTPException(status_code=409, detail=f'이 시험에는 이미 문항이 등록되어 있습니다. (question_no: {sorted(existing)[:5]}...)')
        source = conn.execute('INSERT INTO csat_question_sources(exam_kind,source_filename,exam_metadata_json,parser,raw_text,created_at,source_hash,original_stored,owner_scope) VALUES(?,?,?,?,?,?,?,?,?)',
                              ('full', payload.source_filename,
                               json.dumps({'source_kind': 'full', 'source_title': exam['label'] or f"{exam['exam_year']} {exam['exam_type']}",
                                           'source_year': str(exam['exam_year']), 'exam_id': exam_id}, ensure_ascii=False),
                               'csat-exam-v1', '', now, '', 0, 'shared'))
        saved = []
        for question in payload.questions:
            type_id, type_name = question.csat_type_id, question.csat_type_name
            if not type_id:
                detected = csat_type_for_number(question.question_no)
                type_id, type_name = detected['id'], detected['name']
            cursor = conn.execute('''INSERT INTO csat_questions
                (source_id, exam_kind, question_no, csat_type_id, csat_type_name, passage, prompt, choices_json,
                 answer, solution, footnote, group_label, source_reference, type_mismatch, mismatch_reason, raw_json, created_at, exam_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,0,'',?,?)''',
                (source.lastrowid, 'full', question.question_no, type_id, type_name, question.passage, question.prompt,
                 json.dumps(question.choices, ensure_ascii=False), question.answer, question.solution, question.footnote,
                 question.group_label, question.source_reference,
                 json.dumps(question.model_dump(), ensure_ascii=False), now, exam_id))
            saved.append(cursor.lastrowid)
    return {'exam_id': exam_id, 'source_id': source.lastrowid, 'question_ids': saved}


@app.get('/api/csat/exams/{exam_id}/questions')
def list_csat_exam_questions(exam_id: int, from_no: Optional[int] = None, to_no: Optional[int] = None):
    with get_db() as conn:
        _csat_exam_row(conn, exam_id)
        filters, values = ['q.exam_id=?'], [exam_id]
        if from_no is not None:
            filters.append('q.question_no>=?'); values.append(from_no)
        if to_no is not None:
            filters.append('q.question_no<=?'); values.append(to_no)
        rows = conn.execute(f'''SELECT q.* FROM csat_questions q WHERE {' AND '.join(filters)} ORDER BY q.question_no''', values).fetchall()
        sources = _csat_expert_source_map(conn)
        result = []
        for row in rows:
            item = _csat_question_response(row)
            item['dna'] = [_csat_dna_response(d, sources) for d in conn.execute(
                "SELECT * FROM csat_question_dna WHERE question_id=? AND status<>'REJECTED' ORDER BY entry_type, importance DESC, id", (row['id'],)).fetchall()]
            result.append(item)
        return result


@app.post('/api/csat/questions/{question_id}/dna', status_code=201)
def create_csat_question_dna(question_id: int, payload: CsatDnaWrite, request: Request):
    identity = _require_csat_admin(request)
    _csat_dna_validate(payload, payload.entry_type, payload.tag, payload.choice_no, payload.provenance, payload.expert)
    issues = _csat_evidence_issues(payload.evidence)
    if issues:
        raise HTTPException(status_code=400, detail='; '.join(issues))
    now = datetime.now().isoformat()
    with get_db() as conn:
        issues = _csat_expert_issues(conn, payload.provenance, payload.expert, payload.evidence,
                                     payload.expert_source_id, payload.timestamp_start, payload.timestamp_end,
                                     payload.agreement_kind)
        if issues:
            raise HTTPException(status_code=400, detail='; '.join(issues))
        question = conn.execute('SELECT id, exam_id, question_no FROM csat_questions WHERE id=?', (question_id,)).fetchone()
        if not question:
            raise HTTPException(status_code=404, detail='수능 문항을 찾을 수 없습니다.')
        duplicate = conn.execute('SELECT id FROM csat_question_dna WHERE question_id=? AND entry_type=? AND tag=? AND IFNULL(choice_no,0)=IFNULL(?,0) AND provenance=?',
                                 (question_id, payload.entry_type, payload.tag, payload.choice_no, payload.provenance)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail=f'같은 태그·근거 유형의 DNA 기록이 이미 있습니다. (dna_id={duplicate["id"]})')
        cursor = conn.execute('''INSERT INTO csat_question_dna
            (question_id, exam_id, entry_type, tag, choice_no, note, evidence_json, importance, provenance, expert, agreement,
             expert_source_id, timestamp_start, timestamp_end, agreement_kind, status, updated_by, created_at, updated_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (question_id, question['exam_id'], payload.entry_type, payload.tag, payload.choice_no, payload.note,
             json.dumps(payload.evidence, ensure_ascii=False), payload.importance, payload.provenance, payload.expert,
             int(payload.agreement), payload.expert_source_id, payload.timestamp_start, payload.timestamp_end,
             payload.agreement_kind, 'AI_PROPOSED', identity.login_id, now, now))
        row = conn.execute('SELECT * FROM csat_question_dna WHERE id=?', (cursor.lastrowid,)).fetchone()
        sources = _csat_expert_source_map(conn)
    return _csat_dna_response(row, sources)


@app.get('/api/csat/questions/{question_id}/dna')
def list_csat_question_dna(question_id: int):
    with get_db() as conn:
        rows = conn.execute("SELECT * FROM csat_question_dna WHERE question_id=? AND status<>'REJECTED' ORDER BY entry_type, importance DESC, id", (question_id,)).fetchall()
        sources = _csat_expert_source_map(conn)
    return [_csat_dna_response(row, sources) for row in rows]


def _apply_dna_update(conn, table: str, record_id: int, payload, identity, validate_tag):
    row = conn.execute(f'SELECT * FROM {table} WHERE id=?', (record_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail='DNA 기록을 찾을 수 없습니다.')
    columns = {column[1] for column in conn.execute(f'PRAGMA table_info({table})').fetchall()}
    data = {}
    for key, value in payload.model_dump().items():
        if value is None:
            continue
        if key == 'evidence':
            issues = _csat_evidence_issues(value)
            if issues:
                raise HTTPException(status_code=400, detail='; '.join(issues))
            data['evidence_json'] = json.dumps(value, ensure_ascii=False)
        elif key == 'agreement':
            data['agreement'] = int(value)
        elif key in columns:
            data[key] = value
    if 'status' in data and data['status'] not in CSAT_DNA_STATUSES:
        raise HTTPException(status_code=400, detail=f'알 수 없는 상태입니다: {data["status"]}')
    if 'provenance' in data and data['provenance'] not in CSAT_DNA_PROVENANCE:
        raise HTTPException(status_code=400, detail=f'알 수 없는 provenance입니다: {data["provenance"]}')
    if 'tag' in data:
        validate_tag(data['tag'], row)
    if 'verdict' in data and data['verdict'] not in CSAT_COMPARISON_VERDICTS:
        raise HTTPException(status_code=400, detail=f'알 수 없는 비교 판정입니다: {data["verdict"]}')
    if 'importance' in data and not 1 <= int(data['importance']) <= 3:
        raise HTTPException(status_code=400, detail='importance는 1~3이어야 합니다.')
    if 'agreement_kind' in data and (data['agreement_kind'] or '') not in CSAT_AGREEMENT_KINDS | {''}:
        raise HTTPException(status_code=400, detail=f'알 수 없는 agreement_kind입니다: {data["agreement_kind"]}')
    merged = {column: (data[column] if column in data else row[column]) for column in row.keys()}
    issues = _csat_expert_issues(conn, merged['provenance'], merged['expert'],
                                 json.loads(merged['evidence_json'] or '[]'), merged['expert_source_id'],
                                 merged['timestamp_start'], merged['timestamp_end'], merged['agreement_kind'])
    if issues:
        raise HTTPException(status_code=400, detail='; '.join(issues))
    data['updated_by'] = identity.login_id
    data['updated_at'] = datetime.now().isoformat()
    conn.execute(f'UPDATE {table} SET {", ".join(f"{key}=?" for key in data)} WHERE id=?', [*data.values(), record_id])
    return conn.execute(f'SELECT * FROM {table} WHERE id=?', (record_id,)).fetchone()


@app.put('/api/csat/dna/{dna_id}')
def update_csat_question_dna(dna_id: int, payload: CsatDnaUpdate, request: Request):
    identity = _require_csat_admin(request)
    def validate_tag(tag, row):
        allowed = CSAT_DNA_DIMENSIONS if row['entry_type'] == 'DNA' else CSAT_TRAP_TAGS
        if tag not in allowed:
            raise HTTPException(status_code=400, detail=f'{row["entry_type"]} 태그가 분류 체계에 없습니다: {tag}')
    with get_db() as conn:
        row = _apply_dna_update(conn, 'csat_question_dna', dna_id, payload, identity, validate_tag)
        sources = _csat_expert_source_map(conn)
    return _csat_dna_response(row, sources)


@app.delete('/api/csat/dna/{dna_id}')
def delete_csat_question_dna(dna_id: int, request: Request):
    _require_csat_admin(request)
    with get_db() as conn:
        if not conn.execute('SELECT id FROM csat_question_dna WHERE id=?', (dna_id,)).fetchone():
            raise HTTPException(status_code=404, detail='DNA 기록을 찾을 수 없습니다.')
        conn.execute('DELETE FROM csat_question_dna WHERE id=?', (dna_id,))
    return {'deleted_dna_id': dna_id}


@app.get('/api/csat/exams/{exam_id}/dna')
def get_csat_exam_dna(exam_id: int):
    """시험별 DNA 집계: 태그 → 근거 문항(CLAIM+EVIDENCE), 문항별 태그, 함정. REJECTED는 제외."""
    with get_db() as conn:
        exam = _csat_exam_row(conn, exam_id)
        dna_rows = conn.execute('''SELECT d.*, q.question_no FROM csat_question_dna d
            JOIN csat_questions q ON q.id=d.question_id
            WHERE d.exam_id=? AND d.status<>'REJECTED' ORDER BY q.question_no, d.entry_type, d.importance DESC''', (exam_id,)).fetchall()
        claim_rows = conn.execute("SELECT * FROM csat_dna_claims WHERE exam_id=? AND status<>'REJECTED' ORDER BY claim_type, importance DESC, id", (exam_id,)).fetchall()
        sources = _csat_expert_source_map(conn)
    by_tag: dict = {}
    per_question: dict = {}
    for row in dna_rows:
        item = _csat_dna_response(row, sources)
        bucket = by_tag.setdefault((row['entry_type'], row['tag']), {'entry_type': row['entry_type'], 'tag': row['tag'], 'question_nos': [], 'notes': []})
        bucket['question_nos'].append(row['question_no'])
        if row['note']:
            bucket['notes'].append({'question_no': row['question_no'], 'note': row['note'], 'provenance': row['provenance'],
                                    'expert': row['expert'], 'agreement_kind': item.get('agreement_kind', ''),
                                    'timestamp_start': item.get('timestamp_start'), 'timestamp_end': item.get('timestamp_end'),
                                    'video_url': item.get('expert_video_url', '')})
        per_question.setdefault(row['question_no'], []).append(item)
    return {'exam': dict(exam),
            'tags': sorted(by_tag.values(), key=lambda t: (t['entry_type'], -len(set(t['question_nos'])))),
            'traps': sorted([t for t in by_tag.values() if t['entry_type'] == 'TRAP'], key=lambda t: -len(set(t['question_nos']))),
            'per_question': [{'question_no': number, 'entries': entries} for number, entries in sorted(per_question.items())],
            'claims': [_csat_dna_response(row, sources) for row in claim_rows]}


@app.post('/api/csat/expert-sources', status_code=201)
def create_csat_expert_source(payload: CsatExpertSourceCreate, request: Request):
    """강사 공개 분석의 출처(영상)를 등록한다. 자막 전문은 저장하지 않고 URL·메타데이터만 남긴다."""
    identity = _require_csat_admin(request)
    if not payload.expert.strip():
        raise HTTPException(status_code=400, detail='expert는 필수입니다.')
    if payload.source_type != 'EXPERT_ANALYSIS':
        raise HTTPException(status_code=400, detail=f'알 수 없는 source_type입니다: {payload.source_type}')
    if not re.match(r'^https://(www\.)?youtube\.com/watch\?v=[0-9A-Za-z_-]{6,}', payload.video_url):
        raise HTTPException(status_code=400, detail='video_url은 YouTube watch 링크여야 합니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        _csat_exam_row(conn, payload.target_exam_id)
        duplicate = conn.execute('SELECT id FROM csat_expert_sources WHERE expert=? AND video_url=?',
                                 (payload.expert, payload.video_url)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail=f'이미 등록된 강사 출처입니다. (source_id={duplicate["id"]})')
        cursor = conn.execute('''INSERT INTO csat_expert_sources
            (expert, target_exam_id, source_type, video_url, video_title, published_at, verified_note, created_at)
            VALUES (?,?,?,?,?,?,?,?)''',
            (payload.expert, payload.target_exam_id, payload.source_type, payload.video_url, payload.video_title,
             payload.published_at, payload.verified_note, now))
        row = conn.execute('SELECT * FROM csat_expert_sources WHERE id=?', (cursor.lastrowid,)).fetchone()
        item = dict(row)
        item['target_exam'] = dict(_csat_exam_row(conn, row['target_exam_id']))
    return item


@app.get('/api/csat/expert-sources')
def list_csat_expert_sources():
    with get_db() as conn:
        rows = conn.execute('SELECT * FROM csat_expert_sources ORDER BY expert, published_at, id').fetchall()
        items = []
        for row in rows:
            item = dict(row)
            item['claim_count'] = conn.execute(
                "SELECT COUNT(*) c FROM csat_dna_claims WHERE expert_source_id=? AND status<>'REJECTED'", (row['id'],)).fetchone()['c']
            item['dna_count'] = conn.execute(
                "SELECT COUNT(*) c FROM csat_question_dna WHERE expert_source_id=? AND status<>'REJECTED'", (row['id'],)).fetchone()['c']
            item['comparison_count'] = conn.execute(
                "SELECT COUNT(*) c FROM csat_dna_comparisons WHERE expert_source_id=? AND status<>'REJECTED'", (row['id'],)).fetchone()['c']
            items.append(item)
        return items


@app.post('/api/csat/exams/{exam_id}/dna-claims', status_code=201)
def create_csat_dna_claim(exam_id: int, payload: CsatDnaClaimWrite, request: Request):
    identity = _require_csat_admin(request)
    if payload.claim_type not in CSAT_DNA_CLAIM_TYPES:
        raise HTTPException(status_code=400, detail=f'알 수 없는 claim 종류입니다: {payload.claim_type}')
    if not payload.claim_text.strip():
        raise HTTPException(status_code=400, detail='claim_text는 필수입니다.')
    if payload.tag and payload.tag not in CSAT_DNA_DIMENSIONS | CSAT_TRAP_TAGS:
        raise HTTPException(status_code=400, detail=f'claim 태그가 분류 체계에 없습니다: {payload.tag}')
    if payload.provenance not in CSAT_DNA_PROVENANCE:
        raise HTTPException(status_code=400, detail=f'알 수 없는 provenance입니다: {payload.provenance}')
    if payload.provenance in {'ACTUAL_EXAM', 'WIKI_SYNTHESIS'}:
        issues = _csat_evidence_issues(payload.evidence)
        if not payload.evidence or issues:
            raise HTTPException(status_code=400, detail='DNA는 CLAIM+EVIDENCE 구조여야 합니다. 근거 문항(evidence)이 필요합니다. ' + '; '.join(issues))
    if payload.provenance == 'EXPERT_ANALYSIS' and not payload.expert.strip():
        raise HTTPException(status_code=400, detail='강사 분석에는 expert(예: 조정식, 이명학)을 기록해야 합니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        _csat_exam_row(conn, exam_id)
        issues = _csat_expert_issues(conn, payload.provenance, payload.expert, payload.evidence,
                                     payload.expert_source_id, payload.timestamp_start, payload.timestamp_end,
                                     payload.agreement_kind)
        if issues:
            raise HTTPException(status_code=400, detail='; '.join(issues))
        cursor = conn.execute('''INSERT INTO csat_dna_claims
            (exam_id, claim_type, tag, claim_text, evidence_json, importance, provenance, expert, agreement,
             expert_source_id, timestamp_start, timestamp_end, agreement_kind, status, updated_by, created_at, updated_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (exam_id, payload.claim_type, payload.tag, payload.claim_text, json.dumps(payload.evidence, ensure_ascii=False),
             payload.importance, payload.provenance, payload.expert, int(payload.agreement), payload.expert_source_id,
             payload.timestamp_start, payload.timestamp_end, payload.agreement_kind, 'AI_PROPOSED', identity.login_id, now, now))
        row = conn.execute('SELECT * FROM csat_dna_claims WHERE id=?', (cursor.lastrowid,)).fetchone()
        sources = _csat_expert_source_map(conn)
    return _csat_dna_response(row, sources)


@app.put('/api/csat/dna-claims/{claim_id}')
def update_csat_dna_claim(claim_id: int, payload: CsatDnaClaimUpdate, request: Request):
    identity = _require_csat_admin(request)
    def validate_tag(tag, row):
        if tag and tag not in CSAT_DNA_DIMENSIONS | CSAT_TRAP_TAGS:
            raise HTTPException(status_code=400, detail=f'claim 태그가 분류 체계에 없습니다: {tag}')
    with get_db() as conn:
        row = _apply_dna_update(conn, 'csat_dna_claims', claim_id, payload, identity, validate_tag)
        sources = _csat_expert_source_map(conn)
    return _csat_dna_response(row, sources)


@app.delete('/api/csat/dna-claims/{claim_id}')
def delete_csat_dna_claim(claim_id: int, request: Request):
    _require_csat_admin(request)
    with get_db() as conn:
        if not conn.execute('SELECT id FROM csat_dna_claims WHERE id=?', (claim_id,)).fetchone():
            raise HTTPException(status_code=404, detail='DNA claim을 찾을 수 없습니다.')
        conn.execute('DELETE FROM csat_dna_claims WHERE id=?', (claim_id,))
    return {'deleted_claim_id': claim_id}


@app.post('/api/csat/dna-comparisons', status_code=201)
def create_csat_dna_comparison(payload: CsatDnaComparisonWrite, request: Request):
    identity = _require_csat_admin(request)
    if payload.exam_a_id == payload.exam_b_id:
        raise HTTPException(status_code=400, detail='서로 다른 두 시험을 비교해야 합니다.')
    if payload.verdict not in CSAT_COMPARISON_VERDICTS:
        raise HTTPException(status_code=400, detail=f'알 수 없는 비교 판정입니다: {payload.verdict}')
    if not payload.claim_text.strip():
        raise HTTPException(status_code=400, detail='claim_text는 필수입니다.')
    if payload.tag and payload.tag not in CSAT_DNA_DIMENSIONS | CSAT_TRAP_TAGS:
        raise HTTPException(status_code=400, detail=f'비교 태그가 분류 체계에 없습니다: {payload.tag}')
    issues = _csat_evidence_issues(payload.evidence)
    if not payload.evidence or issues:
        raise HTTPException(status_code=400, detail='비교도 CLAIM+EVIDENCE — 근거 문항이 필요합니다. ' + '; '.join(issues))
    if payload.provenance == 'EXPERT_ANALYSIS' and not payload.expert.strip():
        raise HTTPException(status_code=400, detail='강사 분석에는 expert(예: 조정식, 이명학)을 기록해야 합니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        _csat_exam_row(conn, payload.exam_a_id)
        _csat_exam_row(conn, payload.exam_b_id)
        duplicate = conn.execute('SELECT id FROM csat_dna_comparisons WHERE exam_a_id=? AND exam_b_id=? AND tag=? AND verdict=?',
                                 (payload.exam_a_id, payload.exam_b_id, payload.tag, payload.verdict)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail=f'같은 조건의 비교 기록이 있습니다. (comparison_id={duplicate["id"]})')
        issues = _csat_expert_issues(conn, payload.provenance, payload.expert, payload.evidence,
                                     payload.expert_source_id, payload.timestamp_start, payload.timestamp_end,
                                     payload.agreement_kind)
        if issues:
            raise HTTPException(status_code=400, detail='; '.join(issues))
        cursor = conn.execute('''INSERT INTO csat_dna_comparisons
            (exam_a_id, exam_b_id, tag, verdict, claim_text, evidence_json, provenance, expert, agreement,
             expert_source_id, timestamp_start, timestamp_end, agreement_kind, status, updated_by, created_at, updated_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)''',
            (payload.exam_a_id, payload.exam_b_id, payload.tag, payload.verdict, payload.claim_text,
             json.dumps(payload.evidence, ensure_ascii=False), payload.provenance, payload.expert, int(payload.agreement),
             payload.expert_source_id, payload.timestamp_start, payload.timestamp_end, payload.agreement_kind,
             'AI_PROPOSED', identity.login_id, now, now))
        row = conn.execute('SELECT * FROM csat_dna_comparisons WHERE id=?', (cursor.lastrowid,)).fetchone()
        sources = _csat_expert_source_map(conn)
    return _csat_dna_response(row, sources)


@app.get('/api/csat/dna-comparisons')
def list_csat_dna_comparisons(exam_a_id: int, exam_b_id: int):
    with get_db() as conn:
        _csat_exam_row(conn, exam_a_id)
        _csat_exam_row(conn, exam_b_id)
        rows = conn.execute('''SELECT * FROM csat_dna_comparisons WHERE exam_a_id=? AND exam_b_id=? AND status<>'REJECTED'
            ORDER BY verdict, tag, id''', (exam_a_id, exam_b_id)).fetchall()
        sources = _csat_expert_source_map(conn)
    return [_csat_dna_response(row, sources) for row in rows]


@app.put('/api/csat/dna-comparisons/{comparison_id}')
def update_csat_dna_comparison(comparison_id: int, payload: CsatDnaComparisonUpdate, request: Request):
    identity = _require_csat_admin(request)
    def validate_tag(tag, row):
        if tag and tag not in CSAT_DNA_DIMENSIONS | CSAT_TRAP_TAGS:
            raise HTTPException(status_code=400, detail=f'비교 태그가 분류 체계에 없습니다: {tag}')
    with get_db() as conn:
        row = _apply_dna_update(conn, 'csat_dna_comparisons', comparison_id, payload, identity, validate_tag)
        sources = _csat_expert_source_map(conn)
    return _csat_dna_response(row, sources)


PASSAGE_MEMORY_SCHEMA = {
    'type': 'object', 'properties': {
        'title': {'type': 'string'},
        'sentences': {'type': 'array', 'items': {'type': 'object', 'properties': {
            'english': {'type': 'string'}, 'korean': {'type': 'string'},
        }, 'required': ['english', 'korean']}},
    }, 'required': ['title', 'sentences'],
}

PASSAGE_ANALYSIS_SCHEMA = {
    'type': 'object', 'properties': {
        'title': {'type': 'string'},
        'topic': {'type': 'string'}, 'mainIdea': {'type': 'string'}, 'summary': {'type': 'string'},
        'sentences': {'type': 'array', 'items': {'type': 'object', 'properties': {
            'slashed': {'type': 'string'}, 'directTranslation': {'type': 'string'},
            'translation': {'type': 'string'}, 'grammarGuide': {'type': 'string'},
        }, 'required': ['slashed', 'directTranslation', 'translation', 'grammarGuide']}},
        'tfQuestions': {'type': 'array', 'items': {'type': 'object', 'properties': {
            'language': {'type': 'string', 'enum': ['KO', 'EN']}, 'statement': {'type': 'string'},
            'answer': {'type': 'string', 'enum': ['T', 'F']},
        }, 'required': ['language', 'statement', 'answer']}},
    }, 'required': ['title', 'topic', 'mainIdea', 'summary', 'sentences', 'tfQuestions'],
}


# ---- WIKI ③ 학생 오답 RAW HTML (ADMIN 업로드, 원문 보존만 — 파싱·분류·연결·AI 분석 없음) --


@app.post('/api/csat/wrong-html', status_code=201)
def create_csat_wrong_html(request: Request, student_id: int = Form(...), title: str = Form(''),
                           file: UploadFile = File(...)):
    _require_csat_admin(request)
    raw_title = title if isinstance(title, str) else ''
    if Path(file.filename or '').suffix.lower() not in ('.html', '.htm'):
        raise HTTPException(status_code=400, detail='.html/.htm 파일만 등록할 수 있습니다.')
    data = file.file.read()
    if not data:
        raise HTTPException(status_code=400, detail='파일이 비어 있습니다.')
    if len(data) > 30 * 1024 * 1024:
        raise HTTPException(status_code=400, detail='원본은 30MB 이하의 파일이어야 합니다.')
    now = datetime.now().isoformat()
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM students WHERE id=?', (student_id,)).fetchone():
            raise HTTPException(status_code=404, detail='학생을 찾을 수 없습니다. 기존 학생을 선택해 주세요.')
        cursor = conn.execute('''INSERT INTO csat_wrong_html(student_id,title,original_name,original_type,original_blob,created_at)
            VALUES (?,?,?,?,?,?)''',
            (student_id, raw_title.strip()[:150], (file.filename or '')[:255],
             file.content_type or 'text/html', data, now))
        row = conn.execute('''SELECT w.*, s.name student_name FROM csat_wrong_html w JOIN students s ON s.id=w.student_id WHERE w.id=?''',
                           (cursor.lastrowid,)).fetchone()
        item = dict(row)
        item.pop('original_blob')
        return item


@app.get('/api/csat/wrong-html')
def list_csat_wrong_html():
    with get_db() as conn:
        rows = conn.execute('''SELECT w.id,w.student_id,s.name student_name,w.title,w.original_name,
            w.original_type,w.created_at FROM csat_wrong_html w JOIN students s ON s.id=w.student_id
            ORDER BY w.id DESC''').fetchall()
        return [dict(row) for row in rows]


@app.get('/api/csat/wrong-html/{html_id}/raw')
def open_csat_wrong_html_raw(html_id: int):
    """보기 = 원문 그대로. 같은 origin에서 HTML로 실행되지 않도록 text/plain으로만 전달한다."""
    with get_db() as conn:
        row = conn.execute('SELECT original_blob,original_name FROM csat_wrong_html WHERE id=?', (html_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail='오답 HTML 자료를 찾지 못했습니다.')
        safe_name = re.sub(r'[^0-9A-Za-z._-]', '_', row['original_name'])
        return Response(row['original_blob'], media_type='text/plain; charset=utf-8',
                        headers={'Content-Disposition': f'inline; filename="{safe_name}.txt"'})


@app.delete('/api/csat/wrong-html/{html_id}', status_code=204)
def delete_csat_wrong_html(html_id: int, request: Request):
    _require_csat_admin(request)
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM csat_wrong_html WHERE id=?', (html_id,)).fetchone():
            raise HTTPException(status_code=404, detail='오답 HTML 자료를 찾지 못했습니다.')
        conn.execute('DELETE FROM csat_wrong_html WHERE id=?', (html_id,))
    return Response(status_code=204)


# ---- WIKI ④ 학생 약점 DNA (③ 오답 원문 + ①② 평가원 DNA만으로 분석, ⑤용 구조로 저장) ----


def _csat_weakness_analysis_response(conn, student_id: int) -> Optional[dict]:
    row = conn.execute('SELECT * FROM csat_weakness_analysis WHERE student_id=?', (student_id,)).fetchone()
    if not row:
        return None
    payload = json.loads(row['payload_json'] or '{}')
    student = conn.execute('SELECT id,name FROM students WHERE id=?', (student_id,)).fetchone()
    source = conn.execute('SELECT original_name FROM csat_wrong_html WHERE id=?', (row['wrong_html_id'],)).fetchone() if row['wrong_html_id'] else None
    return {
        'student': {'id': student_id, 'name': student['name'] if student else ''},
        'wrong_html_id': row['wrong_html_id'],
        'original_name': source['original_name'] if source else '',
        'wrong_total': row['wrong_total'],
        'dna_count': row['dna_count'],
        'observation_count': row['observation_count'],
        'student_answer_known': bool(row['student_answer_known']),
        'analyzed_at': row['updated_at'] or row['created_at'],
        'prescription': payload.get('prescription', []),
        'observations': payload.get('observations', []),
    }


def _csat_weakness_response(conn, student_id: int) -> dict:
    return {
        'analysis': _csat_weakness_analysis_response(conn, student_id),
        'dna': [csat_weakness.row_to_card(row) for row in conn.execute(
            'SELECT * FROM csat_weakness_dna WHERE student_id=? ORDER BY wrong_count DESC, dna_key',
            (student_id,)).fetchall()],
    }


@app.get('/api/csat/students/{student_id}/weakness-dna')
def get_student_weakness_dna(student_id: int):
    """저장된 ④ 약점 DNA를 읽는다. 분석 전에는 analysis=null (가짜 데이터 금지)."""
    with get_db() as conn:
        if not conn.execute('SELECT 1 FROM students WHERE id=?', (student_id,)).fetchone():
            raise HTTPException(status_code=404, detail='학생을 찾을 수 없습니다.')
        return _csat_weakness_response(conn, student_id)


@app.post('/api/csat/students/{student_id}/weakness-dna/analyze', status_code=201)
def analyze_student_weakness_dna(student_id: int, request: Request):
    """③에 등록된 오답 원문과 ①②의 평가원 출제 DNA만으로 약점 DNA를 만든다.

    원문에 없는 정보(학생이 고른 선지 등)는 만들지 않고, 반복 규칙(서로 다른 시험 2개 이상 ×
    문항 2개 이상)을 통과한 유형만 약점으로 확정한다. 결과는 ⑤ 개인별 대비가 그대로
    소비할 수 있도록 csat_weakness_analysis / csat_weakness_dna에 저장한다.
    """
    _require_csat_admin(request)
    with get_db() as conn:
        student = conn.execute('SELECT id,name FROM students WHERE id=?', (student_id,)).fetchone()
        if not student:
            raise HTTPException(status_code=404, detail='학생을 찾을 수 없습니다.')
        wrong = conn.execute('SELECT id,original_blob,original_name FROM csat_wrong_html WHERE student_id=? ORDER BY id DESC LIMIT 1',
                             (student_id,)).fetchone()
        if not wrong:
            raise HTTPException(status_code=404, detail='등록된 학생 오답 원문이 없습니다. ③에서 오답 HTML을 먼저 등록해 주세요.')
        items = csat_weakness.parse_wrong_items(wrong['original_blob'])
        if not items:
            raise HTTPException(status_code=400, detail='오답 원문에서 분석할 문항을 찾지 못했습니다.')
        exams = {row['id']: (row['label'] or f"{row['exam_year']} {row['exam_type']}")
                 for row in conn.execute('SELECT id,label,exam_year,exam_type FROM csat_exams').fetchall()}
        questions = [{'id': row['id'], 'exam_id': row['exam_id'], 'question_no': row['question_no'],
                      'csat_type_id': row['csat_type_id'], 'exam_label': exams.get(row['exam_id'], '')}
                     for row in conn.execute('SELECT id,exam_id,question_no,csat_type_id FROM csat_questions WHERE exam_id IS NOT NULL').fetchall()]
        sources_map = _csat_expert_source_map(conn)
        entries = []
        for row in conn.execute("""SELECT d.*, q.question_no, q.csat_type_id FROM csat_question_dna d
                JOIN csat_questions q ON q.id=d.question_id
                WHERE d.status<>'REJECTED' ORDER BY d.id""").fetchall():
            entry = _csat_dna_response(row, sources_map)
            entry['exam_label'] = exams.get(row['exam_id'], '')
            entries.append(entry)
        claims = []
        for row in conn.execute("SELECT * FROM csat_dna_claims WHERE status<>'REJECTED' ORDER BY id").fetchall():
            claim = _csat_dna_response(row, sources_map)
            claim['exam_label'] = exams.get(row['exam_id'], '')
            claims.append(claim)
        analysis = csat_weakness.analyze(
            items, csat_weakness.collect_exam_links(questions, entries, claims),
            student['name'], wrong['id'])
        now = datetime.now().isoformat()
        summary = {'prescription': analysis['prescription'], 'observations': analysis['observations']}
        existing = conn.execute('SELECT id FROM csat_weakness_analysis WHERE student_id=?', (student_id,)).fetchone()
        if existing:
            analysis_id = existing['id']
            conn.execute('''UPDATE csat_weakness_analysis SET wrong_html_id=?, wrong_total=?, dna_count=?,
                    observation_count=?, student_answer_known=?, payload_json=?, updated_at=? WHERE id=?''',
                (wrong['id'], analysis['wrong_total'], analysis['dna_count'], analysis['observation_count'],
                 int(analysis['student_answer_known']), json.dumps(summary, ensure_ascii=False), now, analysis_id))
        else:
            cursor = conn.execute('''INSERT INTO csat_weakness_analysis
                    (student_id,wrong_html_id,wrong_total,dna_count,observation_count,student_answer_known,payload_json,created_at,updated_at)
                    VALUES (?,?,?,?,?,?,?,?,?)''',
                (student_id, wrong['id'], analysis['wrong_total'], analysis['dna_count'], analysis['observation_count'],
                 int(analysis['student_answer_known']), json.dumps(summary, ensure_ascii=False), now, now))
            analysis_id = cursor.lastrowid
        conn.execute('DELETE FROM csat_weakness_dna WHERE analysis_id=?', (analysis_id,))
        for card in analysis['dna']:
            conn.execute('''INSERT INTO csat_weakness_dna
                    (analysis_id,student_id,dna_key,category,title,wrong_count,source_count,payload_json,created_at)
                    VALUES (?,?,?,?,?,?,?,?,?)''',
                (analysis_id, student_id, card['key'], card['category'], card['title'],
                 card['wrong_count'], card['source_count'], json.dumps(card, ensure_ascii=False), now))
        return _csat_weakness_response(conn, student_id)


def _passage_source(payload: PassageRequest) -> str:
    source = payload.source_text.strip()
    if not source:
        raise HTTPException(status_code=400, detail='분석할 영어 지문이 없습니다.')
    return source[:30000]


@app.post('/api/passages/memory')
def create_passage_memory(payload: PassageRequest):
    source = _passage_source(payload)
    rules = ('영어 학습용 영한 대조 자료를 만든다. 원문을 빠짐없이 자연스러운 문장 단위로 나누고, '
             '각 문장에 정확하고 자연스러운 한국어 번역을 붙인다. 영어 원문의 의미나 순서를 바꾸지 않는다.')
    try:
        ai = ai_router.generate('auto', rules, source, schema=PASSAGE_MEMORY_SCHEMA, temperature=0.15)
        result = json.loads(re.sub(r'```json|```', '', ai.text).strip())
        return {**result, 'provider': ai.provider, 'model': ai.model}
    except Exception as exc:
        _handle_gemini_error(exc)


@app.post('/api/passages/analysis')
def create_passage_analysis(payload: PassageRequest):
    source = _passage_source(payload)
    rules = ('외부 영어 지문을 밀도 높은 학습 자료로 정리한다. 영어 원문 전체를 별도 반복하지 않는다. '
             '모든 문장을 원래 순서대로 정확히 한 번만 sentences에 넣는다. slashed는 영어 문장 자체에 의미 단위 / 를 넣은 문자열이고, '
             '바로 이어 directTranslation은 슬래시 단위의 직독직해, translation은 자연스러운 정식 해석, grammarGuide는 핵심 문법과 구문 설명이다. '
             '내용일치 T/F는 정확히 10문항으로 앞 5개 한국어(KO), 뒤 5개 영어(EN), T/F를 모두 포함하고 지문만으로 판정 가능하게 한다.')
    try:
        ai = ai_router.generate('auto', rules, source, schema=PASSAGE_ANALYSIS_SCHEMA, temperature=0.2)
        result = json.loads(re.sub(r'```json|```', '', ai.text).strip())
        if len(result.get('tfQuestions', [])) != 10:
            raise HTTPException(status_code=502, detail='T/F 문항이 10개로 생성되지 않았습니다. 다시 시도해 주세요.')
        return {**result, 'provider': ai.provider, 'model': ai.model}
    except HTTPException:
        raise
    except Exception as exc:
        _handle_gemini_error(exc)


@app.post('/api/ocr/clean-text')
def clean_ocr_text(payload: OcrCleanRequest):
    raw_text = payload.raw_text.strip()
    if not raw_text:
        raise HTTPException(status_code=400, detail='정리할 추출 텍스트가 없습니다.')
    rules = pl.build_ocr_clean_rules()
    try:
        ai = ai_router.generate('auto', rules, raw_text[:20000], temperature=0.1, allow_noncritical_fallback=True)
        text = ai.text
    except Exception as exc:
        _handle_gemini_error(exc)
        return
    return {'cleanedText': text.strip(), 'provider': ai.provider, 'model': ai.model}


# ==================================================================================
# 학교 프린트 사진 → 구조화 JSON + 편집 가능 HTML
# ==================================================================================
class SchoolPrintPage(BaseModel):
    page: int
    name: str
    ocr_text: str = ''
    image_data_url: str = ''

class SchoolPrintReconstructRequest(BaseModel):
    model: str = ai_router.QWEN_MODEL
    metadata: dict = Field(default_factory=dict)
    pages: list[SchoolPrintPage]

class SchoolPrintPatchRequest(BaseModel):
    model: str = ai_router.QWEN_MODEL
    instruction: str
    html: str
    canonical_json: Optional[dict] = None

def _school_print_json(text: str) -> dict:
    try:return json.loads(re.sub(r'^\s*```(?:json)?|```\s*$', '', text.strip(), flags=re.I))
    except (json.JSONDecodeError, TypeError):raise HTTPException(status_code=502, detail='AI 응답을 구조화 JSON으로 해석하지 못했습니다.')

@app.post('/api/school-prints/reconstruct')
def reconstruct_school_print(payload: SchoolPrintReconstructRequest):
    if not payload.pages:raise HTTPException(status_code=400, detail='복원할 페이지가 없습니다.')
    system='''학교 영어 프린트 2단계 복원기의 2차 HTML 복원 단계다. 각 PAGE의 OCR TEXT는 이미 브라우저 Tesseract/PDF 텍스트 레이어로 확보한 원문 내용의 기준(source of truth)이고, 함께 제공된 원본 이미지는 배치와 시각 구조의 기준이다. OCR TEXT의 문제·문장·보기·정답을 창작·요약·변형·누락하지 않는다. 이미지에서 제목, A/B/C 섹션, 문항번호, 국가/국적 4열 표, 영영풀이 박스, 밑줄, 빈칸, 답안선, 보기와 강조를 확인해 실제 편집 가능한 semantic HTML(table, thead, tbody, section, u, span.blank, div.answer-line, div.definition-box)로 재구성한다. background-image, 원본 이미지 삽입, 캔버스 기반 가짜 복원은 금지한다. 판독 불가능한 곳은 원문을 유지하고 class="review-required"로 표시한다. {"html":string,"canonicalJson":object} JSON만 반환한다. canonicalJson은 source/pages/sections/blocks(type,order,content,page,reviewRequired)/sourceLinkage/restorationStatus/restorationVersion/version/editedHtml/model을 포함한다.'''
    content=[{'type':'text','text':'metadata: '+json.dumps(payload.metadata,ensure_ascii=False)}]
    for page in payload.pages:
        content.append({'type':'text','text':f'PAGE {page.page} / {page.name}\nOCR TEXT (CONTENT SOURCE OF TRUTH):\n{page.ocr_text}'})
        if page.image_data_url.startswith('data:image/'):content.append({'type':'image_url','image_url':{'url':page.image_data_url}})
    try:ai=ai_router.generate_multimodal(payload.model,system,content)
    except Exception as exc:_handle_gemini_error(exc)
    result=_school_print_json(ai.text);html=str(result.get('html') or '').strip()
    if not html:raise HTTPException(status_code=502,detail='선택한 모델이 HTML을 반환하지 않았습니다.')
    canonical=result.get('canonicalJson') if isinstance(result.get('canonicalJson'),dict) else {}
    extracted_text=[{'page':p.page,'sourceName':p.name,'text':p.ocr_text} for p in payload.pages]
    source={**payload.metadata,'fileNames':[p.name for p in payload.pages]}
    source.update(canonical.get('source') if isinstance(canonical.get('source'),dict) else {})
    canonical_pages=canonical.get('pages') if isinstance(canonical.get('pages'),list) else []
    by_page={item.get('page'):item for item in canonical_pages if isinstance(item,dict)}
    canonical_pages=[{**by_page.get(p.page,{}),'page':p.page,'sourceName':p.name,'extractedText':p.ocr_text,'sections':by_page.get(p.page,{}).get('sections',[])} for p in payload.pages]
    canonical.update({'source':source,'pages':canonical_pages,'extractedText':extracted_text,'sourceLinkage':canonical.get('sourceLinkage') or {'pageCount':len(payload.pages),'uploadedAt':datetime.now().isoformat()},'restorationStatus':'structured','restorationVersion':2,'version':int(canonical.get('version') or 1),'editedHtml':html,'model':ai.model})
    return {'html':html,'canonicalJson':canonical,'provider':ai.provider,'model':ai.model}

@app.post('/api/school-prints/patch-html')
def patch_school_print_html(payload: SchoolPrintPatchRequest):
    if not payload.instruction.strip() or not payload.html.strip():raise HTTPException(status_code=400,detail='현재 HTML과 수정 지시가 필요합니다.')
    system='''학교 프린트 HTML 부분 수정기다. 사용자가 지적한 부분만 고치고 다른 문구·순서·표·스타일은 바꾸지 않는다. 전체 재작성과 내용 창작, background-image를 금지한다. {"html":string,"canonicalJson":object} JSON만 반환하고 blocks/version/editedHtml을 동기화한다.'''
    request=json.dumps({'instruction':payload.instruction,'currentHtml':payload.html,'canonicalJson':payload.canonical_json or {}},ensure_ascii=False)
    try:ai=ai_router.generate('qwen',system,request,temperature=.1)
    except Exception as exc:_handle_gemini_error(exc)
    result=_school_print_json(ai.text);html=str(result.get('html') or '').strip()
    if not html:raise HTTPException(status_code=502,detail='수정된 HTML이 비어 있습니다.')
    canonical=result.get('canonicalJson') if isinstance(result.get('canonicalJson'),dict) else (payload.canonical_json or {})
    canonical.update({'version':int(canonical.get('version') or 1)+1,'editedHtml':html,'model':ai.model})
    return {'html':html,'canonicalJson':canonical,'provider':ai.provider,'model':ai.model}


# ==================================================================================
# 학생 오답 사진 → AI 복원 문제지(HTML) 1차 구현.
# 학교 프린트 2단계 복원기(school-prints/reconstruct)와 동일한 자산을 재사용한다:
# ai_router.generate_multimodal(OpenRouter image_url), _school_print_json, _sanitize_exam_html,
# _handle_gemini_error. 차이는 목적 하나다 — 새 문제를 만드는 게 아니라 사진 속 "원래 시험 문제"의
# 지문·발문·보기·선택지·밑줄·빈칸 구조를 최대한 그대로 복원한다. OCR이 불확실한 곳은 임의 확정하지
# 않고 <mark>판독 필요: ...</mark> 텍스트로 남겨 사용자 검토를 유도한다.
# 여기서는 DB에 아무것도 저장하지 않는다. 승인 저장은 기존 계약(create_wrong_note,
# create_exam_material core_type=student_wrong_note)로만 한다 — "자동 생성 직후 바로 확정 저장
# 금지" 원칙과, 저장 시점에 AI를 재호출하지 않는 기존 학생 오답 규칙(문제2, 6차)를 모두 유지한다.
# ==================================================================================
_WRONG_RESTORE_REVIEW_MARK = '판독 필요'
_WRONG_RESTORE_SYSTEM = (
    '학생 오답 사진 복원기다. 입력은 브라우저 OCR로 확보한 PAGE별 OCR TEXT(원문 기준 source of truth)와 '
    '원본 이미지(배치·시각 구조 기준)다. 사진에 보이는 원래 시험 문제를 새 문제로 바꾸거나 창작·요약·변형·누락하지 '
    '않고 문항별로 semantic HTML로 그대로 복원한다. 문항 번호, 발문, 지문, 선택지(①②③④⑤), 보기 박스, '
    '(A)/(B)/(C), 빈칸(____ 또는 [빈칸] 텍스트), 밑줄(<u> 태그), 표, 서답형 작성요령과 배점을 빠짐없이 보존한다. '
    '여러 문항이 한 페이지에 있으면 문항별 <section><h2>문항 N</h2>...</section>으로 분리한다. '
    'OCR이 불확실하거나 이미지에서 판돕이 불가능한 곳은 임의로 확정하지 말고 원문 후보를 유지한 채 '
    '<mark>판독 필요: 해당 부분</mark> 텍스트로 표시해 사람이 검토하게 남긴다. '
    'script/style/이미지 삽입/background는 금지한다. semantic HTML 본문만 담은 {"html":string,"canonicalJson":object} JSON만 반환한다. '
    'canonicalJson은 source/pages/sections/blocks(type,order,content,page,reviewRequired)/sourceLinkage/restorationStatus/restorationVersion/version/editedHtml/model을 포함한다.'
)


class WrongRestorePage(BaseModel):
    page: int
    name: str
    ocr_text: str = ''
    image_data_url: str = ''


class WrongRestoreRequest(BaseModel):
    model: str = ai_router.QWEN_MODEL
    metadata: dict = Field(default_factory=dict)
    pages: list[WrongRestorePage]


def _wrong_restore_review_marks(html_text: str) -> int:
    return len(re.findall(r'<mark\b[^>]*>' + re.escape(_WRONG_RESTORE_REVIEW_MARK), html_text or ''))


@app.post('/api/students/wrong-restore')
def restore_student_wrong_photo(payload: WrongRestoreRequest):
    if not payload.pages:
        raise HTTPException(status_code=400, detail='복원할 오답 페이지가 없습니다.')
    if not any(page.ocr_text.strip() for page in payload.pages):
        raise HTTPException(status_code=400, detail='추출된 OCR 텍스트가 없어 복원을 진행할 수 없습니다. 사진이 선명한지 확인해 주세요.')
    content = [{'type': 'text', 'text': 'metadata: ' + json.dumps(payload.metadata, ensure_ascii=False)}]
    for page in payload.pages:
        content.append({'type': 'text', 'text': f'PAGE {page.page} / {page.name}\nOCR TEXT (CONTENT SOURCE OF TRUTH):\n{page.ocr_text}'})
        if page.image_data_url.startswith('data:image/'):
            content.append({'type': 'image_url', 'image_url': {'url': page.image_data_url}})
    try:
        ai = ai_router.generate_multimodal(payload.model, _WRONG_RESTORE_SYSTEM, content)
    except Exception as exc:
        _handle_gemini_error(exc)
    result = _school_print_json(ai.text)
    html_text = str(result.get('html') or '').strip()
    if not html_text:
        raise HTTPException(status_code=502, detail='선택한 모델이 복원 HTML을 반환하지 않았습니다.')
    cleaned = _sanitize_exam_html(html_text)
    if not cleaned.strip():
        raise HTTPException(status_code=400, detail='오답 사진에서 문제 본문을 찾지 못했습니다.')
    canonical = result.get('canonicalJson') if isinstance(result.get('canonicalJson'), dict) else {}
    extracted_text = [{'page': page.page, 'sourceName': page.name, 'text': page.ocr_text} for page in payload.pages]
    source = {**payload.metadata, 'fileNames': [page.name for page in payload.pages]}
    source.update(canonical.get('source') if isinstance(canonical.get('source'), dict) else {})
    canonical_pages = canonical.get('pages') if isinstance(canonical.get('pages'), list) else []
    by_page = {item.get('page'): item for item in canonical_pages if isinstance(item, dict)}
    canonical_pages = [{**by_page.get(page.page, {}), 'page': page.page, 'sourceName': page.name, 'extractedText': page.ocr_text, 'sections': by_page.get(page.page, {}).get('sections', [])} for page in payload.pages]
    canonical.update({'source': source, 'pages': canonical_pages, 'extractedText': extracted_text,
                      'sourceLinkage': canonical.get('sourceLinkage') or {'pageCount': len(payload.pages), 'uploadedAt': datetime.now().isoformat()},
                      'restorationStatus': 'structured', 'restorationVersion': 2,
                      'version': int(canonical.get('version') or 1), 'editedHtml': cleaned, 'model': ai.model})
    return {'html': cleaned, 'canonicalJson': canonical, 'reviewMarkCount': _wrong_restore_review_marks(cleaned),
            'reviewMarkText': _WRONG_RESTORE_REVIEW_MARK, 'provider': ai.provider, 'model': ai.model}


# ==================================================================================
# 학생 오답 관리 — 사진/PDF에서 브라우저 OCR + Gemini로 정리한 "최종 추출 텍스트"를
# 사용자가 화면에서 확인·수정한 뒤 저장한다. 이 저장 단계에서는 더 이상 AI를 호출하지
# 않는다(문제2, 6차): 예전에는 저장 버튼을 누르면 서버가 다시 한 번 Gemini를 호출해
# "틀린 문제만" 요약 추출했는데, 이 재처리 과정에서 사용자가 이미 확인한 내용의 일부가
# 잘려나가는 문제가 있었다. 이제 저장 버튼은 사용자가 화면에서 편집한 텍스트를 그대로,
# 손실 없이 DB에 넣는다. 각 저장은 독립된 record이며(덮어쓰지 않고 계속 누적),
# student_id로 학생과 연결된다 — 학교/학년 등은 note에 복사해 두지 않고, 조회 시
# students 테이블을 다시 조인해 항상 최신 정보를 보여준다(문제7).
# ==================================================================================

class WrongNoteCreate(BaseModel):
    exam_label: str = ''
    title: str = ''
    question_type: str = ''
    question_text: str
    answer_text: str = ''
    source_text: str = ''


def _wrong_note_response(row: dict, student: dict) -> dict:
    return {
        'id': row['id'], 'student_id': row['student_id'],
        'student_name': student['name'], 'student_school': student['school'], 'student_grade': student['grade'],
        'exam_label': row['exam_label'], 'title': row['title'], 'question_type': row['question_type'],
        'wrong_text': row['wrong_text'], 'answer_text': row['answer_text'], 'source_text': row['source_text'],
        'created_at': row['created_at'],
    }


@app.post('/api/students/{student_id}/wrong-notes')
def create_wrong_note(student_id: int, payload: WrongNoteCreate):
    if not payload.question_text.strip():
        raise HTTPException(status_code=400, detail='저장할 오답 문제 텍스트가 없습니다. 오답 사진을 업로드해 추출한 뒤 저장해 주세요.')
    with get_db() as conn:
        student = conn.execute('SELECT * FROM students WHERE id = ?', (student_id,)).fetchone()
        if not student:
            raise HTTPException(status_code=404, detail='학생 프로필을 찾지 못했습니다. 먼저 학생을 등록해 주세요.')
        now = datetime.now().isoformat()
        cursor = conn.execute(
            '''INSERT INTO student_wrong_notes
               (student_id, exam_label, title, question_type, wrong_text, answer_text, source_text, created_at)
               VALUES (?,?,?,?,?,?,?,?)''',
            (
                student_id, payload.exam_label.strip(), payload.title.strip(), payload.question_type.strip(),
                payload.question_text.strip()[:20000], payload.answer_text.strip()[:2000],
                payload.source_text.strip()[:20000], now,
            ),
        )
        row = conn.execute('SELECT * FROM student_wrong_notes WHERE id = ?', (cursor.lastrowid,)).fetchone()
        return _wrong_note_response(dict(row), dict(student))


@app.get('/api/students/{student_id}/wrong-notes')
def list_wrong_notes(student_id: int):
    with get_db() as conn:
        student = conn.execute('SELECT * FROM students WHERE id = ?', (student_id,)).fetchone()
        if not student:
            raise HTTPException(status_code=404, detail='학생 프로필을 찾지 못했습니다.')
        rows = conn.execute('SELECT * FROM student_wrong_notes WHERE student_id = ? ORDER BY id DESC', (student_id,)).fetchall()
        return [_wrong_note_response(dict(row), dict(student)) for row in rows]

@app.get('/api/students/{student_id}/wrong-materials')
def list_student_wrong_materials(student_id: int):
    """학생별 보관 원본 조회(읽기 전용, 신규 DDL 없음). 오답 사진 AI 복원 승인 저장 시
    exam_material_sets(core_type=student_wrong_note)에 사진별로 보관된 원본 메타데이터를 반환한다.
    blob은 응답에 담지 않고, 원본 열기는 기존 GET /exam-materials/{id}/original 계약을 그대로 쓴다."""
    with get_db() as conn:
        student = conn.execute('SELECT * FROM students WHERE id = ?', (student_id,)).fetchone()
        if not student:
            raise HTTPException(status_code=404, detail='학생 프로필을 찾지 못했습니다.')
        rows = conn.execute('''SELECT id, title, original_name, original_type, created_at FROM exam_material_sets
            WHERE student_id = ? AND core_type = 'student_wrong_note' ORDER BY id DESC''', (student_id,)).fetchall()
        return [dict(row) for row in rows]



class WrongNoteUpdate(BaseModel):
    exam_label: Optional[str] = None
    title: Optional[str] = None
    question_type: Optional[str] = None
    question_text: Optional[str] = None
    answer_text: Optional[str] = None


@app.patch('/api/students/{student_id}/wrong-notes/{note_id}')
def update_wrong_note(student_id: int, note_id: int, payload: WrongNoteUpdate):
    """문제6(6차): "전체보기"에서 수정한 뒤 다시 저장할 수 있도록 부분 수정을 지원한다."""
    with get_db() as conn:
        student = conn.execute('SELECT * FROM students WHERE id = ?', (student_id,)).fetchone()
        existing = conn.execute('SELECT * FROM student_wrong_notes WHERE id = ? AND student_id = ?', (note_id, student_id)).fetchone()
        if not student or not existing:
            raise HTTPException(status_code=404, detail='수정할 오답 자료를 찾지 못했습니다.')
        fields = {
            'exam_label': payload.exam_label, 'title': payload.title, 'question_type': payload.question_type,
            'wrong_text': payload.question_text, 'answer_text': payload.answer_text,
        }
        updates = {k: v.strip() for k, v in fields.items() if v is not None}
        if updates:
            set_clause = ', '.join(f'{k} = ?' for k in updates)
            conn.execute(f'UPDATE student_wrong_notes SET {set_clause} WHERE id = ?', (*updates.values(), note_id))
        row = conn.execute('SELECT * FROM student_wrong_notes WHERE id = ?', (note_id,)).fetchone()
        return _wrong_note_response(dict(row), dict(student))


@app.delete('/api/students/{student_id}/wrong-notes/{note_id}')
def delete_wrong_note(student_id: int, note_id: int):
    with get_db() as conn:
        conn.execute('DELETE FROM student_wrong_notes WHERE id = ? AND student_id = ?', (note_id, student_id))
    return {'ok': True}


class WrongNoteExportRequest(BaseModel):
    note_ids: list[int] = []
    title: str = ''


@app.post('/api/students/{student_id}/wrong-notes/export-docx')
def export_wrong_notes_docx(student_id: int, payload: WrongNoteExportRequest):
    """문제9~11(6차): 선택한 오답 문제들을 순서대로 하나의 통합 문제지(.docx)로 내보낸다.
    내신 실전 제작과 동일한 A4/2단/맑은 고딕 10pt/페이지 나누기 스타일을 재사용한다."""
    if not payload.note_ids:
        raise HTTPException(status_code=400, detail='통합할 오답 문항을 먼저 선택해 주세요.')
    with get_db() as conn:
        student = conn.execute('SELECT * FROM students WHERE id = ?', (student_id,)).fetchone()
        if not student:
            raise HTTPException(status_code=404, detail='학생 프로필을 찾지 못했습니다.')
        rows = conn.execute(
            f"SELECT * FROM student_wrong_notes WHERE student_id = ? AND id IN ({','.join('?' * len(payload.note_ids))})",
            (student_id, *payload.note_ids),
        ).fetchall()
    by_id = {row['id']: dict(row) for row in rows}
    ordered = [by_id[nid] for nid in payload.note_ids if nid in by_id]
    if not ordered:
        raise HTTPException(status_code=400, detail='선택한 오답 문항을 찾지 못했습니다.')

    title = payload.title.strip() or f"{student['name']} 오답 복습 문제"
    subtitle = ' · '.join(filter(None, [student['school'], student['grade'], student['name']]))
    doc = _build_wrong_note_combined_document(title, subtitle, ordered)

    export_dir = WORKSPACE / 'data' / 'exports'
    export_dir.mkdir(parents=True, exist_ok=True)
    safe_title = re.sub(r'[\\/:*?"<>|]', '_', title) or '오답_복습_문제'
    doc_path = export_dir / 'wrong-notes-combined.docx'
    doc.save(doc_path)
    return FileResponse(
        doc_path,
        media_type='application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        filename=f'{safe_title}.docx',
    )


class ExamMaterialWrongNoteExportRequest(BaseModel):
    material_ids: list[int] = []
    title: str = ''


def _exam_material_json_to_text(json_text: str, original_name: str) -> str:
    """exam_material_sets.json_text는 사용자가 자유롭게 올린 JSON이라 고정된 스키마가 없다
    (BUILDIT_CLAUDE_HANDOFF.md 5번: "세부 정보는 JSON 내부에서 확장 가능"). 어떤 형태든
    한 문단짜리 요약 텍스트로 풀어내며, docx 헬퍼는 줄바꿈을 별도 처리하지 않으므로
    개행 없이 ' / '로만 이어 붙인다."""
    try:
        data = json.loads(json_text) if json_text else None
    except (ValueError, TypeError):
        data = None
    if isinstance(data, dict):
        parts = [f'{k}: {v}' for k, v in data.items() if v not in (None, '', [], {})]
        text = ' / '.join(parts) if parts else json.dumps(data, ensure_ascii=False)
    elif isinstance(data, list):
        parts = []
        for i, item in enumerate(data, start=1):
            item_text = ' / '.join(f'{k}: {v}' for k, v in item.items()) if isinstance(item, dict) else str(item)
            parts.append(f'{i}) {item_text}')
        text = '  '.join(parts) if parts else '[]'
    else:
        text = (json_text or '').strip()
    return f'{text} (원본 파일: {original_name})' if original_name else text


@app.post('/api/exam-materials/wrong-notes/export-docx')
def export_exam_material_wrong_notes_docx(payload: ExamMaterialWrongNoteExportRequest):
    """NaesinWikiV1(원본+JSON 통합 저장)에서 모은 학생 오답 exam_material_sets 행을 선택해
    통합 복습 문제지로 내보낸다. student_wrong_notes 테이블의 export_wrong_notes_docx와 동일한
    _build_wrong_note_combined_document를 그대로 재사용한다 — 새 스타일을 만들지 않는다."""
    if not payload.material_ids:
        raise HTTPException(status_code=400, detail='내보낼 학생 오답 자료를 먼저 선택해 주세요.')
    with get_db() as conn:
        rows = conn.execute(
            f"""SELECT m.*, s.name student_name FROM exam_material_sets m
                LEFT JOIN students s ON s.id = m.student_id
                WHERE m.core_type='student_wrong_note' AND m.id IN ({','.join('?' * len(payload.material_ids))})""",
            payload.material_ids,
        ).fetchall()
    by_id = {row['id']: dict(row) for row in rows}
    ordered = [by_id[mid] for mid in payload.material_ids if mid in by_id]
    if not ordered:
        raise HTTPException(status_code=400, detail='선택한 학생 오답 자료를 찾지 못했습니다.')

    notes = [{
        'title': ' · '.join(filter(None, [row.get('student_name'), row.get('title') or row.get('original_name')])),
        'wrong_text': _exam_material_json_to_text(row.get('json_text') or '', row.get('original_name') or ''),
        'answer_text': '',
        'question_type': '',
    } for row in ordered]
    first = ordered[0]
    title = payload.title.strip() or f"{first.get('school', '')} {first.get('exam', '')} 학생 오답 복습 문제".strip()
    subtitle = ' · '.join(filter(None, [first.get('school'), first.get('grade'), f"{first.get('year')}년 {first.get('semester')}" if first.get('year') else '']))
    doc = _build_wrong_note_combined_document(title, subtitle, notes, '학생 오답 복습 문제')

    export_dir = WORKSPACE / 'data' / 'exports'
    export_dir.mkdir(parents=True, exist_ok=True)
    safe_title = re.sub(r'[\\/:*?"<>|]', '_', title) or '학생_오답_복습_문제'
    doc_path = export_dir / 'exam-material-wrong-notes-combined.docx'
    doc.save(doc_path)
    return FileResponse(
        doc_path,
        media_type='application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        filename=f'{safe_title}.docx',
    )


@app.get('/api/export/project')
def export_project():
    files = ['backend/main.py', 'backend/prompt_logic.py', 'src', 'package.json', 'package-lock.json', 'vite.config.ts', 'tsconfig.json', 'index.html', 'requirements.txt', 'data/app.db']
    try:
        if EXPORT_PATH.exists():
            EXPORT_PATH.unlink()
        with zipfile.ZipFile(EXPORT_PATH, 'w', zipfile.ZIP_DEFLATED) as archive:
            for relative in files:
                target = WORKSPACE / relative
                if target.is_file():
                    archive.write(target, target.relative_to(WORKSPACE))
                elif target.is_dir():
                    for item in target.rglob('*'):
                        if item.is_file() and '.DS_Store' not in item.name and not item.name.endswith('.map'):
                            archive.write(item, item.relative_to(WORKSPACE))
    except OSError as error_message:
        raise HTTPException(status_code=500, detail='압축파일을 준비하지 못했습니다.') from error_message
    return FileResponse(EXPORT_PATH, media_type='application/zip', filename='feel-to-real-project-export.zip')

class SchoolPrintExportItem(BaseModel):
    title: str = ''
    text: str = ''
    answer: str = ''

class SchoolPrintExportRequest(BaseModel):
    title: str = ''
    subtitle: str = ''
    items: list[SchoolPrintExportItem] = []

@app.post('/api/school-prints/export-docx')
def export_school_prints_docx(payload: SchoolPrintExportRequest):
    if not payload.items:
        raise HTTPException(status_code=400, detail='내보낼 학교 프린트를 선택해 주세요.')
    notes = [{'title': x.title, 'wrong_text': x.text, 'answer_text': x.answer, 'question_type': ''} for x in payload.items]
    title = payload.title.strip() or '학교 프린트'
    doc = _build_wrong_note_combined_document(title, payload.subtitle.strip(), notes, '학교 프린트')
    export_dir = WORKSPACE / 'data' / 'exports'; export_dir.mkdir(parents=True, exist_ok=True)
    path = export_dir / 'school-prints-combined.docx'; doc.save(path)
    safe = re.sub(r'[\\/:*?"<>|]', '_', title) or '학교_프린트'
    return FileResponse(path, media_type='application/vnd.openxmlformats-officedocument.wordprocessingml.document', filename=f'{safe}.docx')


# ==================================================================================
# MCP Server — 위 Workspace Context API(get_final_workspace_context /
# get_jikbo_workspace_context / create_final_deliverable) 위의 얇은 adapter를
# /api/mcp 와 /api/mcp/에 redirect 없이 연결한다. 실제 Context 조립·저장 로직은
# 전부 이 파일에 그대로 있고,
# mcp_server.py는 그 함수들을 호출만 한다(자세한 설계는 mcp_server.py 모듈 docstring).
# ==================================================================================
weekly_exam.configure(get_db, get_final_workspace_context, _sanitize_exam_html)

from mcp_server import McpEndpointMiddleware, build_mcp_asgi_app  # noqa: E402
app.add_middleware(
    McpEndpointMiddleware,
    mcp_app=build_mcp_asgi_app(),
    workspace=wiki_workspace.legacy_workspace(DB_PATH),
)

