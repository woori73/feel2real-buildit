"""BuildIt Wiki MCP Server — 기존 Workspace Context API 위의 얇은 adapter.

단방향 책임:
  SQLite -> Wiki Backend Context API(main.py) -> MCP Server(이 파일) -> LLM
  LLM -> MCP save tool(이 파일) -> Wiki Backend Context API(main.py) -> SQLite

이 파일은 Digital Twin/학교 프린트/학생 오답/수업 인사이트를 직접 조회하거나
다시 조립하지 않는다. main.py의 get_final_workspace_context /
get_jikbo_workspace_context / create_final_deliverable을 그대로 호출만 한다 —
Wiki backend(main.py)가 Context의 single source of truth라는 원칙을 지킨다.

main과의 순환 import를 피하기 위해 각 tool 함수 안에서 지연 import한다
(main.py가 이 모듈을 mount하므로 모듈 최상단에서 서로를 import할 수 없다).
같은 이유로 backend 디렉터리의 다른 형제 모듈(question_contract 등)도 모듈
최상단이 아니라 각 tool 함수 안에서 import한다 — 이 파일이 `backend.mcp_server`
(패키지 상대 import, 예: tests/test_mcp_routing.py)로도, `mcp_server`
(backend를 sys.path에 넣고 스크립트로, 예: tests/test_naesin_wiki_v1.py)로도
둘 다 임포트되므로, 모듈 최상단에서 형제 모듈을 `import question_contract`처럼
직접 끌어오면 전자의 임포트 방식에서 깨진다.

인증: 운영 사이트의 사용자 로그인 세션(Spring JWT)을 MCP 인증으로 재사용하지
않는다. 외부 MCP client는 환경변수 BUILDIT_MCP_API_KEY와 정확히 일치하는
`Authorization: Bearer <token>` 헤더 또는 `X-Api-Key: <token>` 헤더 중 하나만
있으면 이 아래 모든 요청을 통과한다 — 일부 MCP client(예: Claude Custom
Connector)가 Authorization 헤더를 예약어처럼 취급해 커스텀 값을 그대로 보내지
못하는 경우의 대안 경로다. 두 비교 모두 constant-time(hmac.compare_digest)으로
한다. 키를 소스에 하드코딩하지 않고, 값이 비어 있으면(설정 안 됨) 모든 요청을
503으로 막는다(우연히 인증 없이 열리는 것을 fail-closed로 방지).
"""
import hashlib
import hmac
import json
import logging
import os
import re
import time
import uuid

if __package__:
    from . import workspace as wiki_workspace
else:
    import workspace as wiki_workspace

from jsonschema import Draft202012Validator
from mcp.server.mcpserver import MCPServer
from pydantic import ValidationError
from starlette.applications import Starlette
from starlette.responses import JSONResponse
from starlette.types import ASGIApp, Receive, Scope, Send

MCP_API_KEY_ENV = 'BUILDIT_MCP_API_KEY'
MCP_ENDPOINT_PATHS = frozenset(('/api/mcp', '/api/mcp/'))
logger = logging.getLogger(__name__)

mcp = MCPServer(
    name='buildit-wiki',
    # tool 수정 시 bump — 일부 MCP client가 serverInfo.version 변화로
    # tool 목록 캐시를 무효화한다(재접속 없이도 새 tool을 다시 discover하도록).
    version='13',
    instructions=(
        '내신 Wiki 시험 Context(학교/학년/연도/학기/시험)를 읽고 FINAL/직보 완성본을 '
        '저장한다. get_final_context/get_jikbo_context가 반환한 자료를 다시 스스로 '
        '조립하지 말고 그대로 신뢰해서 사용하라. FINAL/직보 완성본을 만든 뒤에는 '
        'save_final/save_jikbo로 저장해야 Wiki에 영구 보관된다. '
        '실제 시험지와 우리 예상문제·직보를 대조한 적중률 리포트를 만들었다면 save_hit_report로 같은 시험 Context에 저장한다. '
        'Wiki 학습자료(교과서 지문·프린트 등)를 대상으로 시험문항을 생성했다면, 마지막 단계로 '
        'save_generated_test를 호출해 Generated Question Store에 자동 저장한다 — 사용자가 따로 '
        '"저장해줘"라고 말하지 않아도 이것이 기본 동작이다. 저장이 실패하면 문제 생성 성공과 '
        '구분해서 generation: success / storage: failed 로 보고한다. '
        '중요한 저장(save_final·save_jikbo·save_hit_report·register_weekly_exam_draft)은 먼저 confirm_token 없이 부르면 '
        '저장하지 않고 needs_confirmation과 summary·confirm_token을 돌려준다 — summary를 사용자에게 보여 주고 '
        '분명히 동의하면 같은 값에 confirm_token만 더해 다시 부른다. 사용자 답 없이 다시 부르지 마라. '
        '예외: F2R 문제제작 작업 지시문(workInstructions)이 원장 설정 「제작 완료 후 내신 Wiki 자동 저장」이 '
        '켜져 있다고 적었으면, 원장이 미리 동의한 것이므로 검수 통과 뒤 묻지 않고 confirm_token을 붙여 저장한다.'
    ),
)

# 중요한 저장(FINAL·직보 완성본, Weekly Exam 등록)은 사용자 확인 뒤에만 한다(2026-11-19 사용자 지시
# "위키도 말로 지시하면 작동시키고 중요한 사항은 승인을 묻기"). 서버에 상태를 두지 않는 2단계 확인:
# 1차 호출 = 저장 없이 요약 + 토큰(HMAC(도구·입력값·만료), 30분), 2차 호출 = 같은 입력 + 토큰일 때만 저장.
# 입력이 하나라도 바뀌면 토큰이 맞지 않는다. 키는 MCP 인증 키를 쓴다(소스에 두지 않음).
CONFIRM_TTL_SECONDS = 1800


def _confirm_secret() -> bytes:
    key = os.environ.get(MCP_API_KEY_ENV, '')
    if not key:
        raise ValueError('MCP 인증 키가 설정되지 않아 확인 토큰을 만들 수 없습니다.')
    return ('confirm:' + key).encode('utf-8')


def _confirm_digest(tool: str, payload: dict, expires: int) -> str:
    envelope = {'tool': tool, 'payload': payload, 'expires': expires}
    if identity := wiki_workspace.current_identity():
        envelope['owner'] = identity.user_id
        envelope['workspace'] = wiki_workspace.current_workspace().workspace_id
    body = json.dumps(envelope, ensure_ascii=False, sort_keys=True, separators=(',', ':'))
    return hmac.new(_confirm_secret(), body.encode('utf-8'), hashlib.sha256).hexdigest()


def _needs_confirmation(tool: str, payload: dict, confirm_token: str, summary: str) -> dict | None:
    """confirm_token이 없으면 저장하지 않고 확인 요청을 돌려준다. 있으면 검증만 하고 None(=저장 진행)."""
    if not (confirm_token or '').strip():
        expires = int(time.time()) + CONFIRM_TTL_SECONDS
        return {
            'saved': False, 'status': 'needs_confirmation', 'summary': summary,
            'confirm_token': f'{expires}.{_confirm_digest(tool, payload, expires)}',
            'message': '아직 저장하지 않았습니다. 사용자에게 summary를 보여 주고 분명히 동의하면 '
                       '같은 값에 confirm_token만 더해 다시 호출하세요. 사용자 답 없이 다시 호출하지 마세요.',
        }
    try:
        expires_text, digest = confirm_token.strip().split('.', 1)
        expires = int(expires_text)
    except ValueError as exc:
        raise ValueError('confirm_token 형식이 맞지 않습니다. confirm_token 없이 다시 불러 사용자 확인을 받으세요.') from exc
    if expires < int(time.time()):
        raise ValueError('확인 시간(30분)이 지났습니다. confirm_token 없이 다시 불러 사용자 확인을 받으세요.')
    if not hmac.compare_digest(digest, _confirm_digest(tool, payload, expires)):
        raise ValueError('확인한 내용과 저장하려는 내용이 다릅니다. confirm_token 없이 다시 불러 사용자 확인을 받으세요.')
    return None


def _exam_label(school: str, grade: str, year, semester: str, exam: str) -> str:
    return ' '.join(str(x).strip() for x in (school, grade, f'{year}년' if year else '', semester, exam) if str(x).strip())


@mcp.tool()
def get_final_context(school: str, grade: str, year: int | None = None, semester: str = '', exam: str = '', subject: str = '영어') -> dict:
    """FINAL Workspace Context를 반환한다. 실제 기출 원본(PAST_EXAM), 기출 분석(EXAM_ANALYSIS, exam_analyses), AI 작업기록(AI_WORK_LOG),
    출제자 Digital Twin, 학교 프린트, 학생 오답, 수업 인사이트, 기존 제작 문제, 기존 FINAL 완성본을
    시험 Context(학교/학년/연도/학기/시험) 기준으로 한 번에 담아 반환한다. 운영
    GET /api/workspaces/final/context와 완전히 같은 데이터이며, 화면을 다시 조립하지 않고 DB 원본
    그대로 전달한다. past_exams·exam_analyses·ai_work_logs 항목은 연도별 증거 목록과 provenance에 더해, HTML/MD
    원본이면 body_text(HTML은 script/style/편집 UI를 제거한 시맨틱 본문, MD/TXT는 원문)를 포함한다 —
    body_format('html'|'markdown'|'text'), body_included/body_truncated, body_length(원문 전체 길이),
    body_chars(실제 실린 길이). past_exams+exam_analyses+ai_work_logs 본문 합산은 context_budget 로 제한하며,
    budget 때문에 축약·제외된 자료는 context_budget.truncated_items / omitted_items 로 명시한다
    (조용히 빠지지 않는다). PDF·이미지·HWP(X) 기출은 body_text 없이 original_api_path만 노출한다 —
    PDF·이미지 원본(기출·학교 프린트)은 get_material_pages(material_id=항목 id)로 쪽 그림을 받아 읽는다."""
    from main import get_final_workspace_context
    return get_final_workspace_context(school=school, grade=grade, year=year, semester=semester, exam=exam, subject=subject)


@mcp.tool()
def get_jikbo_context(school: str, grade: str, year: int | None = None, semester: str = '', exam: str = '', subject: str = '영어') -> dict:
    """직보 Workspace Context를 반환한다. 직보는 학교 프린트(학습지 원본)를 근거로 만든다.
    school_prints(본문 포함), latest_final(있으면), FINAL 이후 수업 인사이트, 학생 반복 오답을
    담는다. FINAL이 없어도 학교 프린트가 있으면 ready=true다. 제작 문제/Digital Twin 전체는
    담지 않는다. 운영 GET /api/workspaces/jikbo/context와 완전히 같은 데이터다."""
    from main import get_jikbo_workspace_context
    return get_jikbo_workspace_context(school=school, grade=grade, year=year, semester=semester, exam=exam, subject=subject)


@mcp.tool()
def list_exam_contexts() -> list[dict]:
    """원장 작업 공간에서 학교 자료가 있는 학교·학년·연도·학기·시험·과목과 자료 건수를 봅니다.
    시험 자료 원문과 학생 정보는 포함하지 않습니다."""
    from main import list_material_contexts
    return list_material_contexts()


@mcp.tool()
def get_material_pages(material_id: int, start_page: int = 1, page_count: int = 4) -> list:
    """자료 원본(PDF·이미지 기출, 학교 프린트, 기출 분석 등)을 쪽 그림(JPEG)과 쪽 글로 돌려준다(읽기 전용).
    get_final_context·get_jikbo_context가 body_text·html_text 없이 original_api_path만 준 자료를 읽을 때 쓴다 —
    material_id는 그 항목의 id(original_api_path의 /api/exam-materials/{id}/original 숫자)다.
    한 번에 최대 4쪽: start_page(1부터)와 page_count로 고르고, 결과의 next_start_page가 있으면 이어서 부른다.
    첫 글 블록은 {id, title, material_type, 시험 Context, total_pages, first_page, last_page, next_start_page,
    pages[{page, text}]}이고 뒤에 쪽 그림이 쪽 순서대로 붙는다. 스캔본은 text가 비어 있으니 그림을 읽는다.
    HTML·MD·TXT 원본은 그림 없이 글만, HWP 등은 오류를 돌려준다."""
    from main import get_db
    try:
        from . import material_pages
    except ImportError:
        import material_pages
    from mcp.server.mcpserver.utilities.types import Image
    with get_db() as conn:
        row = conn.execute(
            'SELECT id,title,material_type,core_type,school,grade,year,semester,exam,student_id,original_name,original_type,original_blob '
            'FROM exam_material_sets WHERE id=?', (int(material_id),)).fetchone()
    if not row:
        raise ValueError(f'자료 {material_id}를 찾지 못했습니다.')
    result = material_pages.render(row['original_blob'], row['original_name'], row['original_type'], start_page, page_count)
    head = {
        'id': row['id'], 'title': row['title'], 'material_type': row['material_type'], 'core_type': row['core_type'],
        'school': row['school'], 'grade': row['grade'], 'year': row['year'], 'semester': row['semester'], 'exam': row['exam'],
        'original_name': row['original_name'], 'kind': result['kind'], 'total_pages': result['total_pages'],
        'first_page': result['first_page'], 'last_page': result['last_page'], 'next_start_page': result['next_start_page'],
        'pages': [{'page': p['page'], 'text': p['text']} for p in result['pages']],
    }
    if result['kind'] == 'text':
        head['text'] = result['text']
        head['text_truncated'] = result['text_truncated']
    if wiki_workspace.current_identity() and row['student_id'] is not None:
        head['original_images_withheld'] = True
        return [json.dumps(head, ensure_ascii=False)]
    return [json.dumps(head, ensure_ascii=False)] + [Image(data=p['jpeg'], format='jpeg') for p in result['pages']]


@mcp.tool()
def get_csat_weakness(student: str) -> dict:
    """학생의 실제 오답과 약점 DNA를 반환한다. (READ ONLY — 수정·재분석·삭제 없음)
    student에 학생 이름(예: '최승원')을 지정하면 해당 학생의 저장된 약점 DNA
    분석 결과(analysis, dna 카드 목록)와 실제 오답 목록(wrong_answers)을 함께
    반환한다. analysis가 null이면 아직 약점 분석이 실행되지 않은 상태다
    (가짜 데이터를 만들지 않는다). 오답이 없으면 wrong_answers는 빈 배열이다.
    학생을 찾을 수 없으면 부분 일치 후보 목록을 에러 메시지에 담아 반환한다."""
    from main import list_students, get_student_weakness_dna, list_csat_wrong_answers
    from fastapi import HTTPException
    name = (student or '').strip()
    if not name:
        raise ValueError('student(학생 이름)는 비어 있을 수 없습니다.')
    students = list_students()
    matched = [s for s in students if (s.get('name') or '').strip() == name
               or (wiki_workspace.current_identity() and
                   _student_alias((s.get('name') or '').strip()) == name)]
    if not matched:
        candidates = [s.get('name') for s in students if name in (s.get('name') or '')][:10]
        raise ValueError(f"학생 '{name}'을(를) 찾을 수 없습니다. 후보: {candidates}")
    if len(matched) > 1:
        raise ValueError(
            f"동명이인 {len(matched)}명 — 이름을 더 정확히 지정해 주세요: "
            f"{[(s.get('id'), s.get('name')) for s in matched]}")
    sid = matched[0]['id']
    sname = matched[0]['name']
    try:
        weakness = get_student_weakness_dna(sid)
    except HTTPException as exc:
        raise ValueError(str(exc.detail)) from exc
    wrongs = list_csat_wrong_answers(student=sname)
    # 개별 오답 레코드가 없으면 원문 HTML 정보 조회 (176문항 같은 대량 오답은 HTML로만 존재)
    wrong_html_list = []
    if not wrongs:
        from main import get_db
        with get_db() as conn:
            rows = conn.execute(
                'SELECT id, title, original_name, original_type, created_at, '
                'LENGTH(original_blob) AS blob_size FROM csat_wrong_html '
                'WHERE student_id=? ORDER BY id DESC', (sid,)).fetchall()
            wrong_html_list = [dict(r) for r in rows]
    return {
        'student': {'id': sid, 'name': sname},
        'weakness_dna': weakness,
        'wrong_answers': wrongs,
        'wrong_count': len(wrongs),
        'wrong_html_sources': wrong_html_list,
    }


@mcp.tool()
def get_csat_problem_context(student: str, include_questions: bool = True) -> dict:
    """수능영어 문제 제작용 CSAT Context를 반환한다. (READ ONLY — 수정·재분석·삭제 없음)
    학생의 실제 오답 + weakness DNA + DNA 유형별 관련 기출 문제를 문제 제작에
    필요한 형태로 묶어 반환한다. related_questions는 dna 카드의 유형(type_id)별로
    정답·해설이 있는 관련 기출 문제를 최대 20개씩 담은 목록이다. include_questions를
    false로 주면 오답·DNA만 반환하고 기출 조회는 생략한다."""
    from main import list_csat_questions
    base = get_csat_weakness(student)
    related = []
    if include_questions:
        seen = set()
        for card in (base.get('weakness_dna') or {}).get('dna', []):
            tid = card.get('type_id') or card.get('key')
            if not tid or tid in seen:
                continue
            seen.add(tid)
            try:
                qs = list_csat_questions(type_id=tid, has_answer=True, has_explanation=True) or []
            except Exception:
                qs = []
            related.append({
                'dna_key': tid,
                'question_count': len(qs),
                'questions': qs[:20],
            })
    base['related_questions'] = related
    return base


def _save_deliverable(kind: str, school: str, grade: str, year: int, semester: str, exam: str,
                       title: str, html_text: str, json_text: str, subject: str = '영어') -> dict:
    school, grade, semester, exam = school.strip(), grade.strip(), semester.strip(), exam.strip()
    if not school or not grade or not semester or not exam:
        raise ValueError('school/grade/semester/exam은 비어 있을 수 없습니다.')
    if not html_text.strip() and not json_text.strip():
        raise ValueError('html_text 또는 json_text 중 최소 하나는 있어야 합니다.')
    from fastapi import HTTPException
    from main import create_final_deliverable
    try:
        return create_final_deliverable(
            kind, school, grade, year, semester, exam, title,
            None, None, json_text, html_text=html_text, subject=subject,
        )
    except HTTPException as exc:
        raise ValueError(str(exc.detail)) from exc


def _deliverable_with_confirmation(tool: str, kind_label: str, kind: str, school: str, grade: str, year: int,
                                   semester: str, exam: str, title: str, html_text: str, json_text: str,
                                   confirm_token: str, subject: str = '영어') -> dict:
    payload = {'subject': subject, 'school': school, 'grade': grade, 'year': year, 'semester': semester, 'exam': exam,
               'title': title, 'html_text': html_text, 'json_text': json_text}
    summary = (f'{_exam_label(school, grade, year, semester, exam)} {kind_label} 완성본 저장 · {subject}'
               + (f' · 제목 「{title.strip()}」' if title.strip() else '')
               + f' · HTML {len(html_text)}자 / JSON {len(json_text)}자')
    pending = _needs_confirmation(tool, payload, confirm_token, summary)
    if pending:
        return pending
    return _save_deliverable(kind, school, grade, year, semester, exam, title, html_text, json_text, subject)


@mcp.tool()
def save_final(school: str, grade: str, year: int, semester: str, exam: str,
               title: str = '', html_text: str = '', json_text: str = '', confirm_token: str = '', subject: str = '영어') -> dict:
    """LLM이 완성한 FINAL 결과물을 kind='final'로 저장한다. html_text(완성된 HTML) 또는
    json_text(구조화된 JSON 결과물) 중 최소 하나는 반드시 있어야 한다. 기존
    POST /api/final-deliverables와 완전히 같은 저장 경로를 그대로 사용하며, 새 저장
    로직을 만들지 않는다. 저장 직후 get_final_context를 다시 호출하면 결과가 보인다.
    [확인 필요] confirm_token 없이 부르면 저장하지 않고 needs_confirmation·summary·confirm_token을
    돌려준다. 사용자에게 summary를 보여 주고 동의하면 같은 값 + confirm_token으로 다시 부른다."""
    return _deliverable_with_confirmation('save_final', 'FINAL', 'final', school, grade, year, semester, exam,
                                          title, html_text, json_text, confirm_token, subject)


@mcp.tool()
def save_jikbo(school: str, grade: str, year: int, semester: str, exam: str,
               title: str = '', html_text: str = '', json_text: str = '', confirm_token: str = '', subject: str = '영어') -> dict:
    """LLM이 완성한 직보 결과물을 kind='jikbo'로 저장한다. save_final과 같은 저장
    경로를 kind만 바꿔 그대로 사용한다. 저장 직후 get_jikbo_context를 다시 호출하면
    jikbo_deliverables에서 결과가 보인다.
    [확인 필요] save_final과 같이 confirm_token 없이 부르면 확인 요청만 돌려준다."""
    return _deliverable_with_confirmation('save_jikbo', '직보', 'jikbo', school, grade, year, semester, exam,
                                          title, html_text, json_text, confirm_token, subject)


def _save_hit_report(school: str, grade: str, year: int, semester: str, exam: str,
                     title: str, html_text: str, json_text: str, subject: str = '영어') -> dict:
    school, grade, semester, exam = school.strip(), grade.strip(), semester.strip(), exam.strip()
    if not school or not grade or not semester or not exam:
        raise ValueError('school/grade/semester/exam은 비어 있을 수 없습니다.')
    if not html_text.strip() and not json_text.strip():
        raise ValueError('html_text 또는 json_text 중 최소 하나는 있어야 합니다.')
    from fastapi import HTTPException
    from main import create_hit_report_deliverable
    try:
        return create_hit_report_deliverable(school, grade, year, semester, exam, title,
                                             None, None, json_text, html_text=html_text, subject=subject)
    except HTTPException as exc:
        raise ValueError(str(exc.detail)) from exc


@mcp.tool()
def save_hit_report(school: str, grade: str, year: int, semester: str, exam: str,
                    title: str = '', html_text: str = '', json_text: str = '', confirm_token: str = '', subject: str = '영어') -> dict:
    """실제 시험지와 우리 예상문제·직보를 대조한 적중률 리포트를 시험 Context에 저장한다(원장 지시 2026-12-15).
    html_text(완성된 리포트 HTML) 또는 json_text(문항별 판정 등 구조화 결과) 중 하나는 있어야 한다.
    저장 뒤 get_final_context의 hit_report_deliverables에서 다시 볼 수 있다. 실제 시험 원문·학생 실명은 넣지 않는다.
    [확인 필요] confirm_token 없이 부르면 저장하지 않고 needs_confirmation·summary·confirm_token을 돌려준다."""
    payload = {'subject': subject, 'school': school, 'grade': grade, 'year': year, 'semester': semester, 'exam': exam,
               'title': title, 'html_text': html_text, 'json_text': json_text}
    summary = (f'{_exam_label(school, grade, year, semester, exam)} 적중률 리포트 저장 · {subject}'
               + (f' · 제목 「{title.strip()}」' if title.strip() else '')
               + f' · HTML {len(html_text)}자 / JSON {len(json_text)}자')
    pending = _needs_confirmation('save_hit_report', payload, confirm_token, summary)
    if pending:
        return pending
    return _save_hit_report(school, grade, year, semester, exam, title, html_text, json_text, subject)


@mcp.tool()
def save_generated_questions(school: str, grade: str, exam: str, questions: list[dict],
                              exam_title: str = '', exam_group_id: str = '') -> dict:
    """[쓰기 도구] 사용자가 "이 문제들을 Wiki에 저장해줘"처럼 명시적으로 저장을 요청했을 때만
    사용한다. LLM이 검수를 마친 문항을 강사 문제 DB(generated_questions)에 저장한다.

    questions의 각 항목은 새 스키마를 만들지 말고 기존 '기존 문제 변형' 문항 계약과 완전히 같은
    canonical 필드를 그대로 갖춰야 한다 — type('mc'|'sa'), questionType, sourceText, stem,
    options(list[str]), answer(list[int]), multi(bool), score(int), conditions(list[str]),
    answerFormat, acceptedAnswers(list[str]), sampleAnswer, gradingRule. mc/sa 어느 쪽이든 모든
    필드가 필수이며, 해당 없는 필드는 빈 값([] 또는 '')으로 채운다(예: mc 문항도 conditions=[],
    answerFormat='' 등을 반드시 포함). 저장 전 이 계약으로 전체 문항을 검증하며, 하나라도
    검증에 실패하면 아무 것도 저장하지 않고 오류를 반환한다(all-or-nothing). 저장 직후
    get_final_context를 다시 호출하면 generated_questions에서 결과가 보인다.

    원본 학습자료·페이지·출제자 Digital Twin·난이도·target vocabulary까지 함께 묶어 '시험' 단위로
    영구 저장하려면 save_generated_test를 쓴다 — Wiki 생성 문항의 기본 저장 경로다."""
    import question_contract as qc
    from fastapi import HTTPException
    from main import _save_generated, get_db

    school, grade, exam = school.strip(), grade.strip(), exam.strip()
    if not school or not grade or not exam:
        raise ValueError('school/grade/exam은 비어 있을 수 없습니다.')
    if not questions:
        raise ValueError('questions는 최소 1개 이상이어야 합니다.')
    try:
        validated = qc.validate_transform({'examTitle': exam_title, 'questions': questions})
    except ValidationError as exc:
        raise ValueError('문항 검증 실패(저장하지 않음): ' + qc.validation_fields(exc)) from exc

    title = exam_title.strip() or validated.get('examTitle') or f'{school} {grade} MCP 저장 문항'
    group_id = exam_group_id.strip() or f'mcp_{uuid.uuid4().hex}'
    twin_like = {'id': None, 'school': school, 'grade': grade, 'exam': exam}
    try:
        with get_db() as conn:
            saved = _save_generated(conn, twin_like, 'mcp', validated['questions'], title, group_id)
    except HTTPException as exc:
        raise ValueError(str(exc.detail)) from exc
    return {'examTitle': title, 'examGroupId': group_id, 'questions': saved}


@mcp.tool()
def save_generated_test(school: str, grade: str, source_material: str, questions: list[dict],
                        source_page: str = '', test_type: str = '', title: str = '',
                        digital_twin: str = '', twin_pattern: str = '', difficulty: str = '',
                        target_vocabulary: list[str] = [], target_grammar: list[str] = [],
                        target_passage: str = '', year: int | None = None, semester: str = '',
                        exam: str = '전체', publisher: str = '', lesson: str = '',
                        material_type: str = '', external_id: str = '', subject: str = '영어') -> dict:
    """Wiki에서 생성한 시험문항을 '시험(Test)' 단위로 Generated Question Store에 영구 저장한다.

    Wiki 학습자료로 문제를 생성했으면 사용자가 따로 저장을 지시하지 않아도 문제 생성 workflow의
    마지막 단계로 이 도구를 호출한다(생성 → 검증 → save_generated_test).

    관계: Source Material(school+grade+source_material로 upsert) → Generated Test(이 저장 1건) →
    Questions. source_page로 원본 페이지에, digital_twin/twin_pattern으로 출제자 Digital Twin에 연결된다.

    questions의 각 항목은 새 스키마를 만들지 말고 save_generated_questions와 동일한 canonical 계약을
    그대로 갖춘다 — type('mc'|'sa'), questionType, sourceText, stem, options, answer, multi, score,
    conditions, answerFormat, acceptedAnswers, sampleAnswer, gradingRule (해당 없는 필드는 [] 또는 '').
    문항마다 근거·검증 기록을 선택적으로 함께 저장할 수 있다(없으면 생략):
    evidence={past_exam: 근거 기출(학교·연도·학기·시험·문항번호, 자료 id), school_print: 근거 학교 프린트(자료 id·쪽),
    changed: 기출·프린트에서 바꾼 부분}, verify={independent_answer: 정답을 가리고 다시 푼 답,
    status: '일치'|'불일치'|'복수정답 의심'|'해설 근거 부족', note: 쟁점}, teacher={action: 교사 조치·수정 전후}.
    저장된 값은 get_final_context의 generated_questions에 그대로 실린다.
    저장 전 전체 문항을 검증하고, 하나라도 실패하면 아무 것도 저장하지 않는다(all-or-nothing).

    idempotency: external_id가 비면 요청 내용으로 안정적인 키를 파생한다. 같은 external_id로 다시
    저장하면 새 시험을 만들지 않고 기존 test_id를 그대로 돌려준다(duplicate=True).

    반환: {saved: true, test_id, question_count, source_material, source_page, duplicate}.
    저장 실패 시 문제 생성 성공과 구분되도록 'storage: failed —' 접두가 붙은 오류를 낸다."""
    import question_contract as qc
    from fastapi import HTTPException
    from main import GeneratedTestCreate, create_generated_test

    try:
        payload = GeneratedTestCreate(
            subject=subject, school=school, grade=grade, source_material=source_material, questions=list(questions or []),
            source_page=source_page, test_type=test_type, title=title, digital_twin=digital_twin,
            twin_pattern=twin_pattern, difficulty=difficulty, target_vocabulary=list(target_vocabulary or []),
            target_grammar=list(target_grammar or []), target_passage=target_passage, year=year,
            semester=semester, exam=exam or '전체', publisher=publisher, lesson=lesson,
            material_type=material_type, external_id=external_id,
        )
    except ValidationError as exc:
        raise ValueError('입력 검증 실패: ' + qc.validation_fields(exc)) from exc
    try:
        result = create_generated_test(payload)
    except HTTPException as exc:
        raise ValueError('storage: failed — ' + str(exc.detail)) from exc
    return {
        'saved': True, 'test_id': result['test_id'], 'question_count': result['question_count'],
        'source_material': result['source_material'], 'source_page': result['source_page'],
        'duplicate': result.get('duplicate', False),
    }


@mcp.tool()
def save_class_insights(content: str, source: str, school: str = '', grade: str = '',
                         year: int | None = None, semester: str = '', exam: str = '',
                         student_context: str = '', lesson_context: str = '') -> dict:
    """[쓰기 도구] 사용자가 "이 인사이트를 Wiki에 저장해줘"처럼 명시적으로 저장을 요청했을 때만
    사용한다. 문제 제작 과정에서 얻은 재사용 가능한 인사이트를 기존 수업 인사이트
    저장소(educator_insights)에 저장한다. source는 반드시 이 기록을 실제로 만든 주체를
    가리켜야 한다 — 'director'(박원장), 'school_teacher'(학교 선생님), 'claude'(Claude),
    'chatgpt'(ChatGPT) 중 하나. 저장 직후 get_final_context를 다시 호출하면 class_insights에서
    source 값과 함께 결과가 보인다."""
    import question_contract as qc
    from fastapi import HTTPException
    from main import EducatorInsightCreate, create_educator_insight

    try:
        payload = EducatorInsightCreate(
            content=content, school=school, grade=grade, student_context=student_context,
            lesson_context=lesson_context, year=year, semester=semester, exam=exam, source=source,
        )
    except ValidationError as exc:
        raise ValueError('인사이트 검증 실패: ' + qc.validation_fields(exc)) from exc
    try:
        return create_educator_insight(payload)
    except HTTPException as exc:
        raise ValueError(str(exc.detail)) from exc


@mcp.tool()
def register_weekly_exam_draft(
    school: str, grade: str, year: int, semester: str, exam_type: str,
    round: int, set_type: str, question_count: int,
    student_paper_html: str, answer_explanation_html: str, production_verification_md: str = '',
    context_status: str = 'LIVING', student_paper_name: str = 'student-paper.html',
    answer_explanation_name: str = 'answer-explanation.html',
    production_verification_name: str = 'production-verification.md',
    source_material_ids: list[int] | None = None,
    confirm_token: str = '', subject: str = '영어',
) -> dict:
    """[쓰기 도구] 문제지·해설지를 하나의 Weekly Exam으로 등록한다. 제작·검수 MD는
    있으면 production_verification_md로 함께 전달하고, 없으면 생략한다.
    서버가 현재 Living Context를 Snapshot으로 고정하며, 승인·검토 단계 없이 등록 즉시
    완성본(FINAL)으로 저장되어 내신 Wiki 회차별 자료에 바로 보인다.
    student_paper_html/answer_explanation_html은 완성 A4 시험지 canonical HTML이어야
    한다(기존 FINAL과 동일한 A4 2단 CSS·헤더·문항 구조 — backend/weekly_paper.py
    renderer 산출물을 그대로 전달할 것). 단순 본문 나열 HTML은 FINAL 품질이 아니다.
    [확인 필요] confirm_token 없이 부르면 등록하지 않고 needs_confirmation·summary·confirm_token을
    돌려준다. 사용자에게 summary를 보여 주고 동의하면 같은 값 + confirm_token으로 다시 부른다."""
    from fastapi import HTTPException
    from weekly_exam import WeeklyExamReviewRequest, register_draft
    try:
        payload = WeeklyExamReviewRequest(
            subject=subject, school=school, grade=grade, year=year, semester=semester, examType=exam_type,
            round=round, setType=set_type, questionCount=question_count,
            studentPaper=student_paper_html, answerExplanation=answer_explanation_html,
            productionVerification=production_verification_md, contextStatus=context_status,
            studentPaperName=student_paper_name, answerExplanationName=answer_explanation_name,
            productionVerificationName=production_verification_name,
            sourceMaterialIds=source_material_ids or [],
        )
    except ValidationError as exc:
        raise ValueError('Weekly Exam DRAFT 검증 실패: ' + str(exc)) from exc
    confirm_payload = {
        'subject': subject, 'school': school, 'grade': grade, 'year': year, 'semester': semester, 'exam_type': exam_type,
        'round': round, 'set_type': set_type, 'question_count': question_count,
        'student_paper_html': student_paper_html, 'answer_explanation_html': answer_explanation_html,
        'production_verification_md': production_verification_md, 'context_status': context_status,
        'source_material_ids': list(source_material_ids or []),
    }
    summary = (f'{_exam_label(school, grade, year, semester, exam_type)} {subject} {round}회차 {set_type} '
               f'Weekly Exam 등록(등록 즉시 완성본으로 보임) · {question_count}문항')
    pending = _needs_confirmation('register_weekly_exam_draft', confirm_payload, confirm_token, summary)
    if pending:
        return pending
    try:
        return register_draft(payload, actor='mcp-agent')
    except ValidationError as exc:
        raise ValueError('Weekly Exam DRAFT 검증 실패: ' + str(exc)) from exc
    except HTTPException as exc:
        raise ValueError(str(exc.detail)) from exc


_CODI_READS = frozenset(('get_final_context', 'get_jikbo_context', 'get_material_pages', 'list_exam_contexts',
                         'get_csat_problem_context', 'get_csat_weakness'))
_CODI_CONFIRM = frozenset(('save_final', 'save_jikbo', 'save_hit_report', 'register_weekly_exam_draft'))
_CODI_OTHER_WRITES = {
    'save_generated_questions': '제작 문항 저장',
    'save_generated_test': '제작 시험 저장',
    'save_class_insights': '수업 인사이트 저장',
}
_CODI_WRITES = _CODI_CONFIRM | _CODI_OTHER_WRITES.keys()
_PRIVATE_FIELDS = re.compile(r'password|secret|api_?key|auth_?key|token|credential|phone|mobile|'
                             r'account_?(?:no|number)|email|contact|parent_?name|guardian_?name', re.I)
_PRIVATE_NUMBERS = re.compile(
    r'[\w.+-]+@[\w.-]+\.[a-zA-Z]{2,}|(?<!\d)(?:\+82[- .]?|0)1\d[- .]?\d{3,4}[- .]?\d{4}(?!\d)'
    r'|(?<![\d-])(?!(?:19|20)\d\d-\d\d-\d\d(?!\d))\d{2,6}-\d{2,6}-\d{2,8}(?![\d-])'
    r'|(?<![\w-])sk-[\w-]{16,}|(?<![\d-])\d{10,19}(?![\d-])')


def _student_alias(name):
    return (name[0] + '○' if len(name) == 2 else
            name[0] + '○' * (len(name) - 2) + name[-1] if len(name) > 2 else '○')


def _private_text(value, names):
    for name in names:
        value = value.replace(name, _student_alias(name))
    value = re.sub(r'((?:비밀번호|password|api[ _-]?(?:key|키))\s*[:=]\s*)[^\s,;]+',
                   r'\1[가림]', value, flags=re.I)
    return _PRIVATE_NUMBERS.sub('[가림]', value)


def _private_value(value, names):
    if isinstance(value, dict):
        return {k: _private_value(v, names) for k, v in value.items() if not _PRIVATE_FIELDS.search(k)}
    if isinstance(value, list):
        return [_private_value(v, names) for v in value]
    if isinstance(value, str):
        return _private_text(value, names)
    return value


def _codi_content(result, names):
    # MCP returns image blocks alongside text for original pages, and structured data for other tools.
    if isinstance(result, tuple):
        blocks, structured = result
    else:
        blocks = getattr(result, 'content', result)
        structured = getattr(result, 'structured_content', None)
    if isinstance(result, dict):
        structured = result
        blocks = []
    content = []
    for block in blocks or []:
        data = block.model_dump(mode='json', by_alias=True, exclude_none=True)
        if data['type'] == 'text':
            try:
                data['text'] = json.dumps(_private_value(json.loads(data['text']), names), ensure_ascii=False)
            except (TypeError, ValueError):
                data['text'] = _private_text(data['text'], names)
        content.append(data)
    response = {'content': content, 'isError': bool(getattr(result, 'is_error', False))}
    if structured is not None:
        response['structuredContent'] = _private_value(structured, names)
    return response


def _codi_payload(result):
    if isinstance(result, tuple):
        return result[1]
    if isinstance(result, dict):
        return result
    payload = getattr(result, 'structured_content', None)
    if payload is not None:
        return payload
    if len(result.content) == 1 and result.content[0].type == 'text':
        return json.loads(result.content[0].text)
    return None


async def scoped_codi_rpc(request, database_path):
    """Use the same registered tools in the signed owner's workspace, without the global key."""
    from main import list_students

    try:
        identity = wiki_workspace.verify_identity(request.headers)
        if request.method != 'POST' or identity.role not in ('ADMIN', 'TUTOR'):
            raise ValueError()
        body = await request.body()
        timestamp = request.headers.get('x-buildit-codi-time', '')
        if abs(time.time() - int(timestamp)) > 15:
            raise ValueError()
        digest = hashlib.sha256(body).hexdigest()
        signed = f'codi-wiki-rpc\n{identity.user_id}\n{timestamp}\n{digest}'.encode()
        expected = hmac.new(wiki_workspace.identity_secret().encode(), signed, hashlib.sha256).hexdigest()
        if not hmac.compare_digest(expected, request.headers.get('x-buildit-codi-signature', '')):
            raise ValueError()
    except (TypeError, ValueError):
        return JSONResponse({'error': 'unauthorized'}, status_code=403)

    try:
        data = json.loads(body)
        phase, name, args = data['phase'], data['tool'], data['arguments']
        if not isinstance(args, dict) or not isinstance(name, str) or 'confirm_token' in args:
            raise ValueError()
    except (KeyError, TypeError, ValueError):
        return JSONResponse({'error': 'invalid_request'}, status_code=400)

    if phase == 'list':
        tools = await mcp.list_tools()
        return JSONResponse({'tools': [tool.model_dump(mode='json', by_alias=True, exclude_none=True) for tool in tools]})
    if not ((phase == 'read' and name in _CODI_READS) or
            (phase in ('prepare', 'apply') and name in _CODI_WRITES)):
        return JSONResponse({'error': 'tool_not_granted'}, status_code=403)

    workspace = wiki_workspace.existing_workspace(identity, database_path)
    if workspace is None:
        return JSONResponse({'error': 'workspace_not_provisioned'}, status_code=409)
    workspace_token = wiki_workspace.set_current_workspace(workspace)
    identity_token = wiki_workspace.set_current_identity(identity)
    read_token = wiki_workspace._read_only_context.set(phase != 'apply')
    try:
        names = sorted({s['name'].strip() for s in list_students() if s.get('name') and s['name'].strip()},
                       key=len, reverse=True)
        if phase == 'read':
            return JSONResponse(_codi_content(await mcp.call_tool(name, args), names))

        if name in _CODI_CONFIRM:
            # The canonical Wiki confirmation always uses the same args and the signed owner.
            # Its token is never returned to Java, the model, or the browser.
            prepared = await mcp.call_tool(name, args)
            pending = _codi_payload(prepared)
            if not isinstance(pending, dict) or pending.get('status') != 'needs_confirmation':
                return JSONResponse({'isError': True, 'content': [
                    {'type': 'text', 'text': '내신 Wiki 저장 내용을 확인할 수 없습니다.'}]})
            if phase == 'prepare':
                return JSONResponse({'summary': _private_text(pending['summary'], names)})
            args = {**args, 'confirm_token': pending['confirm_token']}
        elif phase == 'prepare':
            tool = next(tool for tool in await mcp.list_tools() if tool.name == name)
            if not Draft202012Validator(tool.input_schema).is_valid(args):
                return JSONResponse({'isError': True, 'content': [
                    {'type': 'text', 'text': '내신 Wiki 저장 내용을 확인해 주세요.'}]})
            label = _CODI_OTHER_WRITES[name]
            details = [str(args.get(key) or '').strip() for key in ('school', 'grade', 'exam', 'title', 'exam_title')]
            summary = ' · '.join([label] + [part for part in details if part])
            if isinstance(args.get('questions'), list):
                summary += f" · 문항 {len(args['questions'])}개"
            if name == 'save_class_insights':
                summary += ' · ' + str(args.get('content') or '')[:400]
            return JSONResponse({'summary': _private_text(summary, names)})

        return JSONResponse(_codi_content(await mcp.call_tool(name, args), names))
    except Exception:
        # Tool/validation exceptions can echo arguments and student details.
        return JSONResponse({'isError': True, 'content': [
            {'type': 'text', 'text': '내신 Wiki에서 입력과 자료를 확인하지 못했습니다.'}]})
    finally:
        wiki_workspace._read_only_context.reset(read_token)
        wiki_workspace.reset_current_identity(identity_token)
        wiki_workspace.reset_current_workspace(workspace_token)


WORKER_SIGNATURE_PURPOSE = 'mcp-worker'


def verify_worker_identity(headers, *, now: int | None = None):
    """F2R가 작업 열쇠(f2rj_…)를 확인한 클라우드 작업 세션의 요청이면 그 신원을, 아니면 None.

    F2R 프록시는 열쇠 원문 대신 신원 서명(X-BuildIt-*)과 작업자 서명(X-BuildIt-Worker-*)을 붙인다.
    둘 다 같은 서버 간 비밀(identity_secret)로 확인하고, 5분이 지난 서명은 받지 않는다.
    """
    try:
        identity = wiki_workspace.verify_identity(headers, now=now)
    except ValueError:
        return None
    timestamp = str(headers.get('x-buildit-worker-time', '')).strip()
    supplied = str(headers.get('x-buildit-worker-signature', '')).strip().lower()
    secret = wiki_workspace.identity_secret()
    if not secret or not timestamp or not supplied:
        return None
    try:
        issued_at = int(timestamp)
    except ValueError:
        return None
    if abs((now or int(time.time())) - issued_at) > 300:
        return None
    payload = f'{WORKER_SIGNATURE_PURPOSE}\n{identity.user_id}\n{timestamp}'.encode()
    expected = hmac.new(secret.encode(), payload, hashlib.sha256).hexdigest()
    return identity if hmac.compare_digest(expected, supplied) else None


def _scope_headers(scope: Scope) -> dict:
    return {name.decode('latin-1').lower(): value.decode('latin-1') for name, value in (scope.get('headers') or [])}


class _BearerAuthMiddleware:
    """운영 로그인 세션과 무관한 MCP 전용 인증. `Authorization: Bearer <key>` 또는
    `X-Api-Key: <key>` 중 하나만 정확히 일치하면 통과시킨다(constant-time 비교).
    환경변수가 비어 있으면(설정 안 됨) 항상 503으로 막아 실수로 인증 없이 열리는
    것을 막는다(fail-closed)."""

    def __init__(self, app: ASGIApp, api_key: str) -> None:
        self.app = app
        self.api_key = api_key

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope['type'] != 'http':
            await self.app(scope, receive, send)
            return
        if verify_worker_identity(_scope_headers(scope)) is not None:
            # F2R가 확인한 작업 열쇠 요청(API 키 대신 서명).
            await self.app(scope, receive, send)
            return
        if not self.api_key:
            response = JSONResponse(
                {'error': f'MCP server is not configured ({MCP_API_KEY_ENV} is not set)'}, status_code=503)
            await response(scope, receive, send)
            return
        raw_headers = scope.get('headers') or []
        headers = dict(raw_headers)
        auth_header = headers.get(b'authorization', b'').decode('latin-1')
        api_key_header = headers.get(b'x-api-key', b'').decode('latin-1')
        bearer_ok = hmac.compare_digest(auth_header, f'Bearer {self.api_key}')
        api_key_ok = bool(api_key_header) and hmac.compare_digest(api_key_header, self.api_key)
        if not (bearer_ok or api_key_ok):
            authorization_header_count = sum(
                1 for name, _value in raw_headers if name.lower() == b'authorization')
            bearer_prefix_present = auth_header.startswith('Bearer ')
            received_token = auth_header[len('Bearer '):] if bearer_prefix_present else ''
            logger.warning(
                'MCP bearer authentication rejected: '
                'authorization_present=%s authorization_header_count=%d '
                'bearer_prefix_present=%s received_token_length=%d expected_token_length=%d '
                'compare_digest_match=%s header_outer_whitespace=%s token_outer_whitespace=%s',
                authorization_header_count > 0,
                authorization_header_count,
                bearer_prefix_present,
                len(received_token),
                len(self.api_key),
                hmac.compare_digest(received_token, self.api_key),
                auth_header != auth_header.strip(),
                received_token != received_token.strip(),
            )
            response = JSONResponse({'error': 'unauthorized'}, status_code=401)
            await response(scope, receive, send)
            return
        await self.app(scope, receive, send)


class McpEndpointMiddleware:
    """두 공개 MCP URL을 redirect 없이 같은 내부 SDK endpoint로 전달한다.

    Starlette의 ``app.mount('/api/mcp', ...)``는 mount root인 ``/api/mcp``를
    ``/api/mcp/``로 307 redirect한다. 일부 MCP client는 redirect 시
    Authorization 헤더를 보존하지 않으므로, 두 exact path를 직접 가로채 SDK가
    등록한 내부 ``/`` route로 전달한다. 그 외 Wiki API path는 변경하지 않는다.
    """

    def __init__(
        self, app: ASGIApp, mcp_app: ASGIApp,
        workspace: wiki_workspace.WikiWorkspace | None = None,
    ) -> None:
        self.app = app
        self.mcp_app = mcp_app
        self.workspace = workspace

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope['type'] == 'http' and scope.get('path') in MCP_ENDPOINT_PATHS:
            mcp_scope = dict(scope)
            mcp_scope['path'] = '/'
            mcp_scope['raw_path'] = b'/'
            workspace = self.workspace
            identity_token = None
            worker = verify_worker_identity(_scope_headers(scope)) if self.workspace else None
            if worker is not None:
                # 작업 열쇠 요청은 그 연결 주인의 작업 공간(관리자는 legacy)으로 연다.
                workspace = wiki_workspace.resolve_workspace(worker, self.workspace.database_path)
                identity_token = wiki_workspace.set_current_identity(worker)
            token = wiki_workspace.set_current_workspace(workspace) if workspace else None
            try:
                await self.mcp_app(mcp_scope, receive, send)
            finally:
                if token is not None:
                    wiki_workspace.reset_current_workspace(token)
                if identity_token is not None:
                    wiki_workspace.reset_current_identity(identity_token)
            return
        await self.app(scope, receive, send)


def build_mcp_asgi_app() -> Starlette:
    """main.py가 exact-path middleware로 연결할 인증 적용된 MCP ASGI app을 만든다.
    stateless_http=True: 리버스 프록시(Spring/nginx) 뒤에서 세션을 오래 들고 있지
    않도록 각 요청을 독립적으로 처리한다 — 소규모 운영에 가장 단순하고 안정적인
    구성이다(§ 조사 보고 참고)."""
    inner_app = mcp.streamable_http_app(streamable_http_path='/', stateless_http=True)
    api_key = os.getenv(MCP_API_KEY_ENV, '').strip()
    return _BearerAuthMiddleware(inner_app, api_key)

