# 내신 Wiki 확장 — 전 학교·전 과목 (Codex 작업 지시서 r1)

> 원장 지시 2026-12-02: 「내신위키가 영어 중심이고 학교가 제한적이다. 다른 학교와 전과목이 들어갈 수 있게.」
> 작성: 차원연산4. 구현: Codex. 조사 근거는 아래 파일:줄(2026-12-02 main 기준).

## 0. 왜 급한가
- Wiki 어디에도 **과목(subject) 열이 없다.** 같은 학교·학년·연도·학기·시험이면 국어·수학 FINAL이 영어 FINAL과 같은 줄로 섞인다.
- Spring 쪽 `FactoryPlan.SCHOOL_TRACKS`는 이미 NAESIN·KOREAN·MATH·SOCIAL·SCIENCE를 받는다(`FactoryPlan.java:22-27`). 그런데 `CoordPcTaskService.examContext`(:716-733)·`ctxArgs`(:752)는 5개 키만 보낸다. 그래서 **수학 작업이 `get_final_context`로 영어 기출·완성본을 받는다.**
- 학교는 자유 텍스트지만, Wiki 화면(`NaesinWikiV1.tsx:357`)은 `/api/schools` 목록 `<select>`뿐이라 새 학교를 넣을 수 없다. `/api/schools`(main.py:2194-2223)는 `digital_twin_profiles`·`generated_questions`·`students`만 읽는다.

## 1. 목표 (검증 가능한 완료 기준)
1. 어떤 학교 이름이든 Wiki 화면에서 직접 추가할 수 있다. 추가하면 `/api/schools`에 바로 보인다.
2. 과목 = 국어·영어·수학·사회·과학(+기타 자유 텍스트). 시험 Context 키는 (school, grade, year, semester, exam, **subject**)다.
3. 같은 학교·시험의 영어 FINAL과 수학 FINAL이 서로 섞이지 않는다(테스트로 증명).
4. 기존 자료는 모두 `subject='영어'`로 남고, 과목을 안 보내는 옛 MCP 호출은 지금처럼 영어로 동작한다.
5. 코디 문제제작에서 KOREAN·MATH·SOCIAL·SCIENCE 작업은 해당 과목 Context를 읽고, 그 과목으로 저장한다.

## 2. 범위
### 2-1. Wiki 백엔드 (FastAPI SQLite, `problem-generator/wiki-backend-src/backend/`)
- `subject TEXT NOT NULL DEFAULT '영어'`를 기존 ALTER 패턴(main.py:650 부근)으로 추가한다. 대상:
  - `exam_material_sets`, `final_deliverables`, `digital_twin_profiles`, `generated_questions`
  - `generated_tests`, `source_materials`, `educator_insights`
  - `weekly_exam_sets`(weekly_exam.py), `wrong_mock_rounds`(wrong_mock.py)
- 유니크 키 3개를 subject 포함으로 다시 만든다. SQLite는 drop하고 다시 만들어야 하며, weekly_exam의 legacy 복사 패턴을 따른다.
  - `uk_source_material_ident`(main.py:463)
  - `uk_weekly_exam_version`(weekly_exam.py:110, :137)
  - `uk_wrong_mock_round`(wrong_mock.py:104)
- Context SQL(main.py:1919, :3293, :3449, :3533, :3564)에 subject 조건을 넣는다. Digital Twin 조회(:3293)·`school_layout`에도 넣어 영어 Twin을 재사용하지 않게 한다.
- `/api/schools`: `exam_material_sets`·`final_deliverables`도 읽고, 과목별 목록을 돌려준다. **학교 추가 API**(`POST /api/schools`, 이름만, 중복이면 기존 것 반환)를 새로 만든다.
- 영어 전용 프롬프트를 과목에 따라 바꾼다: `prompt_logic.py`(:27-47, :124, :170, :506, :530), main.py(:1513, :2653, :2738, :6368). 영어 외 과목에서는 `target_vocabulary`·`target_grammar`를 선택 항목으로 둔다.

### 2-2. Wiki MCP (`backend/mcp_server.py`)
- get_final_context·get_jikbo_context·save_final·save_jikbo·save_generated_test·register_weekly_exam_draft에 선택 인자 `subject`(기본 '영어')를 넣는다.
- confirm_token payload(:280)에도 subject를 넣는다. 과목이 다르면 다른 토큰이어야 한다.
- version을 '10'에서 '11'로 올린다.

### 2-3. Wiki 화면 (`NaesinWikiV1.tsx` 등)
- 과목 선택을 추가한다(학교 선택 옆).
- 학교 선택에 「새 학교 추가」 입력을 넣는다.
- 출판사 목록(`TextbookDatabase.tsx:49`, 영어 교과서 10개)은 과목별로 나누거나 직접 입력할 수 있게 한다.
- `SchoolDatabase.tsx:12`의 localStorage 고정 목록을 `/api/schools`로 바꾼다.
- 상단 문구 「영어 내신」(`App.tsx:96-97`)을 「내신 Wiki」로 바꾼다.

### 2-4. Spring 코디
- track에서 subject로 바꾸는 표를 만든다: NAESIN→영어, KOREAN→국어, MATH→수학, SOCIAL→사회, SCIENCE→과학.
- `examContext`·`ctxArgs`가 subject를 넣게 한다.
- `FactoryPlan` 라벨 「내신(영어)」은 그대로 두고, 작업 지시문의 get_final_context·save_final 인자에 subject가 들어가게 한다.
- `McpGateway.java:672`의 「NAESIN 내신 영어」 설명을 과목 중립으로 바꾼다.

## 3. 범위 밖
- 기존 영어 자료의 과목 재분류: 전부 영어로 둔다. 원장님이 확인한 뒤 필요하면 따로 한다.
- 과목별 학교 레이아웃(`school_layout.PROFILES`) 새로 만들기: 기출을 올리면 그때 만든다.

## 4. 검증 (given/when/then 테스트 필수)
- 같은 5개 키에 영어·수학 FINAL을 각각 저장한 뒤 get_final_context(subject=수학)을 부르면 수학만 나온다.
- subject 없이 부른 옛 호출은 영어만 돌려준다(하위 호환).
- 새 학교 추가 → /api/schools에 보임 → 그 학교로 FINAL 저장·조회가 된다.
- weekly·wrong_mock: 같은 회차 번호라도 과목이 다르면 충돌하지 않는다.
- 유니크 키 재생성 마이그레이션은 기존 DB 사본에서 행 수가 그대로인지 확인한다.
- Spring: MATH 작업 claim 시 workInstructions의 get_final_context 인자에 subject='수학'이 들어간다.

## 5. 문서 동기화
- `docs/DOMAIN.md`: Wiki workspace isolation(:1538 부근), exam_material_sets(:1546), weekly_exam_sets(:1555), wrong_mock(:1570), source_materials(:137)
- `docs/API.md`: Wiki API(:425-463), material-contexts(:4341), final context(:4006), MCP 도구 목록(:4557)과 서버 버전

## 6. 위험
- 기존 행이 전부 '영어'가 된다. 이미 국어·수학 자료가 들어 있다면 잘못 분류된다. 착수 전 운영 Wiki에서 제목에 국어·수학·사회·과학이 들어간 행을 세어 보고한다.
- subject를 빠뜨리는 옛 클라이언트는 조용히 영어를 받는다. 하위 호환을 위해 일부러 이렇게 둔다.
- 운영 SQLite 파일을 반드시 백업한 뒤 마이그레이션한다.

## 7. r1 보완 — 시험 구분(track)과 기출 원칙 (원장 지시 2026-12-02)

> 원장: 「과목 확장은 타 과목과 iBT·SAT를 동시에?」 → 차원연산4 제안 「설계는 함께, 구현은 두 단계」 → 원장 「반영」.
> 원장: 「수능·iBT·SAT·TOEIC은 하나의 기출 문제를 보고 그것과 유사하게 만듦. 학교 내신은 학교마다 기출이 달라서 의뢰가 오면 거기에 맞춰 만들어야 함.」

### 7-1. DB 변경은 한 번에
- §2-1의 `subject`와 함께 **`track TEXT NOT NULL DEFAULT 'SCHOOL'`**을 같은 마이그레이션에 넣는다. 값은 SCHOOL | CSAT | IBT | SAT | TOEIC로, `FactoryPlan.TRACK_LABEL`과 같은 이름을 쓴다.
- track이 SCHOOL이 아니면 `school`·`grade`·`semester`·`exam`은 빈 값('')을 허용한다. 공인시험 키는 `(track, section, item_type, edition)`이다. 예: SAT / Reading and Writing / Words in Context / 2025-official.
- 유니크 키 재생성(§2-1)도 track을 포함해서 한 번에 한다. 운영 SQLite 백업과 마이그레이션이 두 번 일어나지 않게 하기 위해서다.

### 7-2. 1단계 PR — 학교 내신 전 과목 (§1~§6 범위 + 아래 게이트)
- **기출 없으면 만들지 않음(게이트)**:
  - 제작 공장이 SCHOOL 트랙 요청을 받으면, 대기열에 올리기 전에 Wiki에서 `(school, grade, subject)`의 기출(`past_exams`)이 1건 이상 있는지 확인한다.
  - 없으면 `f2r_pc_task_request`가 작업을 만들지 않고 `needsPastExam:true`와 안내를 돌려준다. 안내: 「○○중 2학년 국어 지난 시험지(중간·기말)를 먼저 올려 주세요」.
  - 코디는 원장에게 기출 업로드를 요청한다.
- 올린 기출은 Wiki에 그 학교 자료로 저장한다. 같은 학교·학년·과목의 다음 의뢰부터는 다시 묻지 않는다.
- 원장이 「기출 없이 그냥 만들어」라고 분명히 지시하면 `allowWithoutPastExam:true`로 만들 수 있다. 이때 작업 지시서와 완료 보고에 「학교 기출 없음 — 일반 형식」을 표시한다.

### 7-3. 2단계 PR — 공인시험 공용 기준 기출 라이브러리
- 수능·iBT·SAT·TOEIC은 **F2R 공용 기준 기출**을 한 번 등록하고, 모든 학원 의뢰에 재사용한다. 학교를 묻지 않는다.
- 새 MCP 도구 `get_test_context(track, section?, item_type?)`:
  - 대표 기출의 형식(발문 틀·선지 수·지문 길이·평가 요소)과 F2R 완성본 예시를 돌려준다.
  - `save_test_reference`(관리자, confirm_token 2단계)로 등록·수정한다.
- 제작 공장은 track이 SCHOOL이 아니면 `get_final_context` 대신 `get_test_context`를 읽도록 workInstructions를 분기한다.
- 원칙은 그대로다: 기출에서는 형식과 평가 요소만 따르고, 지문·선지·해설은 새로 쓴다. 다른 회사 문항은 싣지 않는다.
- 대표 기출 원문 저장은 공식 공개 샘플(College Board·ETS·평가원 공개 문항 등)만 한다. 유료 교재 문항은 저장하지 않는다.

### 7-4. 테스트 추가
- track 기본값: 기존 행은 SCHOOL·영어, 옛 MCP 호출은 그대로 동작한다.
- SCHOOL 게이트: 기출이 없으면 작업 0건과 needsPastExam, 있으면 작업이 생성된다. `allowWithoutPastExam`이면 생성되고 표시도 붙는다.
- 2단계: SAT 요청 claim 시 workInstructions에 `get_test_context`가 있고 `get_final_context`가 없다.

## 2026-12-06 제작 공장의 과목 연결

`OTHER`는 학교 시험이다. 과목 이름은 자유 입력하며 예를 들어 한국사와 일본어가 같은 학교의 같은 기말고사라도 별도 Context로 저장된다. 과목을 보내지 않은 이전 자료와 호출은 영어로 읽는다. 기출·범위 자료는 수업 준비 자료실에서 과목을 지정해 올린다. FINAL·직보·생성 시험·주간 시험의 조회와 저장에 같은 과목을 전달한다.
