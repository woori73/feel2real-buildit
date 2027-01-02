# 문서 인덱스 (작업 전 라우팅)

> **모든 에이전트(OMC/Claude, OMX/Codex)는 작업 착수 전 이 표에서 해당 문서를 로드한다.**
> 규칙·스펙의 단일 출처는 `docs/`다. CLAUDE.md / AGENTS.md는 이 인덱스로 가는 얇은 진입점일 뿐이다.

## 무슨 작업 → 어떤 문서

| 작업 | 먼저 읽을 문서 |
|---|---|
| **모든 BuildIt 제품·기능 설계 및 수정** | [BUILDIT_PHILOSOPHY.md](BUILDIT_PHILOSOPHY.md) |
| BuildIt 2-C 이후(S2 디자인 자산 조합 / S3 이미지 작업본) 준비 | [BUILDIT_S2_S3_PREPARATION.md](BUILDIT_S2_S3_PREPARATION.md) |
| **내신 예상문제 / 학교별 시험지 / 인쇄용 문제지 HTML 제작·수정** | **[exam/내신_시험지_제작원칙.md](exam/내신_시험지_제작원칙.md) — 작업 전 필독 + 완성 후 체크리스트 검수 필수** |
| **학교별 Wiki Context / Digital Twin / 기출·프린트 기반 내신 문제 제작** | **[exam/WIKI_TUTOR_BROWSER_CONTEXT.md](exam/WIKI_TUTOR_BROWSER_CONTEXT.md) + [exam/내신_시험지_제작원칙.md](exam/내신_시험지_제작원칙.md) — MCP empty 시 TUTOR 브라우저 확인, Context Pack·정답 독립검증 필수** |
| **Claude 코드 세션에서 내신·수능 한 줄 지시 / 출제 검수 스크립트** | [exam/NAESIN_CODE_SESSION.md](exam/NAESIN_CODE_SESSION.md) + `scripts/naesin/exam_check.py`·`exam_build.py` |
| **출제 기준(기출 형식·난이도·오답 선지·지문 변형·정답 유일성·검수·원장 반려 사유) / 수능 변형 수치 기준** | [exam/EXAM_CRITERIA_DETAIL.md](exam/EXAM_CRITERIA_DETAIL.md) |
| **DB 스키마 / 마이그레이션 / Entity** | [WORKFLOW.md](WORKFLOW.md) §4 번호정책 + [DOMAIN.md](DOMAIN.md) |
| **새로 합류한 개발자 첫날 (읽는 순서·실행·규칙)** | [ONBOARDING_DEVELOPER_r1.md](ONBOARDING_DEVELOPER_r1.md) |
| **로컬 실행 / DB 자동 생성 / PR / 배포** | [WORKFLOW.md](WORKFLOW.md) |
| **ChatGPT Work / Codex 세션에서 repo 열기 (stale checkout·`origin/main` 오판 방지)** | [WORK_GIT_WORKSPACE_WORKFLOW.md](WORK_GIT_WORKSPACE_WORKFLOW.md) |
| **Windows에서 처음 환경 세팅 (WSL2/Docker/JDK)** | [LOCAL_SETUP_WINDOWS.md](LOCAL_SETUP_WINDOWS.md) |
| **요구사항 변경으로 기능 숨김/보존(/archived)** | [ARCHIVED_FEATURES.md](ARCHIVED_FEATURES.md) + [API.md](API.md) |
| **기능 화면·API·상태 흐름 구현** | [FLOWS.md](FLOWS.md) + [API.md](API.md) |
| **수능영어 Wiki ③④⑤ 학생 오답 입력(DAY-2)·약점 DNA 도출 규칙** | [MONDAY_DAY2_HANDOFF.md](MONDAY_DAY2_HANDOFF.md) |
| **랜딩 통계 / 서비스 지표 / GA4 경계** | [service-statistics-design.md](service-statistics-design.md) |
| **신규 프로그램 공개 첫 화면 / 네이버 로그인 복귀 / 권한 안내(입시상담 AI 설계 포함)** | [design/program-public-entry.md](design/program-public-entry.md) + [API.md](API.md) |
| **TESTPREP(iBT · Digital SAT · TOEIC) 시험 화면·세트·채점** | [design/testprep-ibt.md](design/testprep-ibt.md) + [design/testprep-digital-sat.md](design/testprep-digital-sat.md) + [design/testprep-toeic.md](design/testprep-toeic.md) + [API.md](API.md) + [DOMAIN.md](DOMAIN.md) |
| **SAT·AP 학습 구성안·영상 대본·문항 제작 기준** | [design/sat-ap/SAT_AP_STUDY_PLAN_r1.md](design/sat-ap/SAT_AP_STUDY_PLAN_r1.md) + [design/sat-ap/SAT_START_STAGE1_r1.md](design/sat-ap/SAT_START_STAGE1_r1.md)(처음부터 화면·검수) + [design/sat-ap/SAT_AP_ROADMAP_FROM_MS_r1.md](design/sat-ap/SAT_AP_ROADMAP_FROM_MS_r1.md)(중1~중3 과정) + [design/sat-ap/SAT_AP_VIDEO_SCRIPTS_r1.md](design/sat-ap/SAT_AP_VIDEO_SCRIPTS_r1.md) + [design/sat-ap/SAT_AP_CURRICULUM_SCRIPT_r1.md](design/sat-ap/SAT_AP_CURRICULUM_SCRIPT_r1.md) + [../ops/testprep-sat/GUIDE_SAT.md](../ops/testprep-sat/GUIDE_SAT.md) |
| **입시상담 공개 API 제어(스위치 기본 OFF / 일일 상한 / 신뢰 프록시 / LLM 비용·이력 보존 설계)** | [design/admissions-public-api-controls.md](design/admissions-public-api-controls.md) + [API.md](API.md) |
| **입시상담 방향(2028학년도 중심) / 사설 서비스 로직 조사 / 학생부 이용 금지법 대응 / 블로그 글 계획** | [admissions/ADMISSIONS_2028_PLAN_AND_PRIVATE_LOGIC.md](admissions/ADMISSIONS_2028_PLAN_AND_PRIVATE_LOGIC.md) |
| **Controller endpoint 추가/변경** | [API.md](API.md) (계약 동기화 필수) |
| **Academy 발행 API / 미래 LLM 콘텐츠 생성** | [academy-publish-design.md](academy-publish-design.md) |
| **Academy Builder 페이지(`/builder`) / 랜딩 발행 배선** | [academy-builder-page.md](academy-builder-page.md) |
| **BuildIt 시각 편집기(`/tutor/academy/editor`) 계약 / E2E** | [API.md](API.md) "BuildIt 시각 편집기" + `e2e/visual-editor/README.md` |
| **시각 편집기 AI Agent 연결 설계(구현 전)** | [BUILDIT_VISUAL_EDITOR_AI_AGENT_DESIGN.md](BUILDIT_VISUAL_EDITOR_AI_AGENT_DESIGN.md) |
| **시각 편집기 AI Agent Proposal 연동 최종 설계(A안, 구현 전)** | [BUILDIT_AI_AGENT_PROPOSAL_FINAL_DESIGN.md](BUILDIT_AI_AGENT_PROPOSAL_FINAL_DESIGN.md) |
| **VisualEditorProposalPort 구현 계약(뮤즈 Proposal 구현체용)** | [BUILDIT_AI_AGENT_PROPOSAL_PORT_CONTRACT.md](BUILDIT_AI_AGENT_PROPOSAL_PORT_CONTRACT.md) |
| **BuildIt 통합 대화형 화면 설계(공통 UI 킷·장기 확장 조건 포함, 구현 전)** | [BUILDIT_UNIFIED_CHAT_UI_DESIGN.md](BUILDIT_UNIFIED_CHAT_UI_DESIGN.md) |
| **BuildIt 디자인 자산(buildit2) 연동 설계 + P0(강사진 1종 PoC) 범위(구현 전)** | [BUILDIT_DESIGN_ASSET_INTEGRATION_DESIGN.md](BUILDIT_DESIGN_ASSET_INTEGRATION_DESIGN.md) |
| **시각 편집기 현재 사양(저장 구조·projectData·게시 흐름) / AI Agent(뮤즈) GrapesJS 연동 지점** | [BUILDIT_VISUAL_EDITOR_INTEGRATION_GUIDE.md](BUILDIT_VISUAL_EDITOR_INTEGRATION_GUIDE.md) |
| **학원 온라인 LMS(`{handle}.../lms`) / 서브도메인 경로·권한** | [academy-lms-design.md](academy-lms-design.md) |
| **F2R 시험 보안 검사대(숨은 카메라·스마트안경·무선 기기 → 감독관 '확인 필요') 설계·시제품 / 시연 화면 `/easy/exam-security/lens`** | [exam-security/README.md](exam-security/README.md) |
| **제품 범위·사용자모델·기술스택** | [MVP.md](MVP.md) |
| **프로젝트 전체 인수인계 / 현재 상태 빠른 파악** | [PROJECT_HANDOFF.md](PROJECT_HANDOFF.md) |
| **Thymeleaf head / nav / blog 등 UI 컨벤션** | [CONVENTIONS.md](CONVENTIONS.md) |
| **다음 할 일 / 우선순위** | [ROADMAP.md](ROADMAP.md) |
| **인프라 / EC2 배포 상세** | [AWS_DEPLOYMENT.md](AWS_DEPLOYMENT.md) · 무중단 배포(A1) 설계: [operations/A1_BLUE_GREEN_DESIGN.md](operations/A1_BLUE_GREEN_DESIGN.md) |
| **현재 운영 배포 SHA / 롤백 기준** | [DEPLOYED_BASELINE.md](DEPLOYED_BASELINE.md) |
| **PR923 홈페이지 배포와 신청 활성화 조건 구분 / 읽기 전용 증거** | [조건별 검증](operations/homepage-gates-20261029/README.md) |
| **선택적 worktree / 과거 dev·stg 정책 확인** | [WORKFLOW.md](WORKFLOW.md) §6 |
| **내신 시험지 한글(hwp) 조판 / 기출 형식 자동 편집** | [tools/exam-hwp/README.md](../tools/exam-hwp/README.md) + [exam/내신_시험지_제작원칙.md](exam/내신_시험지_제작원칙.md) §10 |
| **GitHub 이슈 / PR 작성** | [CONTRIBUTING.md](CONTRIBUTING.md) |
| **F2R AI Coordinator(폴드6 음성·사진 → PC Claude Code·Codex → F2R 업무, 설계 단계)** | [f2r-coordinator/README.md](f2r-coordinator/README.md) — Audit 먼저 |
| **자체 LLM(sLLM) 파이프라인 / 학습·평가 / 다이내믹 덴서티 / 클로드·GPT 협업 분담** | [f2r-llm/PLAN.md](f2r-llm/PLAN.md) + [f2r-llm/TASKS.md](f2r-llm/TASKS.md) + [f2r-llm/DYNAMIC_DENSITY.md](f2r-llm/DYNAMIC_DENSITY.md) + [f2r-llm/EVAL_RESULTS.md](f2r-llm/EVAL_RESULTS.md) · 오픈소스 출제 모델 훈련: [f2r-llm/QGEN_TRAINING_PLAN.md](f2r-llm/QGEN_TRAINING_PLAN.md) · 코디 단계별 모델 나눔: [f2r-llm/CODI_TIERED_MODELS_PLAN.md](f2r-llm/CODI_TIERED_MODELS_PLAN.md) |

## 문서 동기화 규칙 (어느 하나만 수정 금지)

- 개인워크아웃 카페 글쓰기 MCP·네이버 인증·게시판 번호·운영 연결: [newstart/CAFE_MCP.md](newstart/CAFE_MCP.md)
- 스키마 변경 → `db/migration` V_파일 + Entity + [DOMAIN.md](DOMAIN.md) **셋 동시**
- 플로우/엔드포인트 변경 → 코드 + [FLOWS.md](FLOWS.md) / [API.md](API.md)
- 워크플로/마이그레이션 정책 변경 → [WORKFLOW.md](WORKFLOW.md) (CLAUDE.md·AGENTS.md는 포인터만)
- 내신 시험지 제작/조판 규칙 변경 → [exam/내신_시험지_제작원칙.md](exam/내신_시험지_제작원칙.md) 동시 갱신
- 학교별 Wiki Context 조회·문제제작 절차 변경 → [exam/WIKI_TUTOR_BROWSER_CONTEXT.md](exam/WIKI_TUTOR_BROWSER_CONTEXT.md) 동시 갱신

## 작업 전 필수 확인 (모든 에이전트)
1. BuildIt 관련 작업이면 [BUILDIT_PHILOSOPHY.md](BUILDIT_PHILOSOPHY.md)를 먼저 읽기
2. 이 인덱스에서 해당 작업 문서 로드
3. 내신 시험지 작업이면 [exam/내신_시험지_제작원칙.md](exam/내신_시험지_제작원칙.md)를 작업 전 읽고 완성 후 체크리스트 검수
4. 학교별 Wiki Context/Digital Twin/기출·프린트 기반 문제 제작이면 [exam/WIKI_TUTOR_BROWSER_CONTEXT.md](exam/WIKI_TUTOR_BROWSER_CONTEXT.md)를 추가로 읽고, MCP empty 시 TUTOR 브라우저 확인 후 실제 Context를 확보할 것
5. 현재 git 상태 / 브랜치 확인
6. DB/마이그레이션 건드리면 [WORKFLOW.md](WORKFLOW.md) §4 번호정책 **반드시** 확인

- AcademyCraft 사용 도움말·도움말 AI 비서(Draft, 검토 단계): [academycraft-help/README.md](academycraft-help/README.md)

- 통합 대시보드·AI 업무 비서(작업 A, 로컬 프로토타입): [분석·설계](unified-ai-assistant/README.md), [검증 결과](unified-ai-assistant/verification.md)

- 제작 협업실 단계별 확장·실제 자료 적재: [구현과 검증](studio-collaboration/README.md)
- PR #914 고정 UI 운영 자동화(CloudFormation/OIDC/백업·복구): [설치 및 검증 상태](operations/pr914/README.md).
- 인스타 자동 피드(관리자 /admin/sns, GPU 작업자): [운영 설정](sns/OPERATIONS.md), [GPU 작업자](../gpu-pipeline/sns_worker/README.md), 작업 지시서 `handoff/instagram-auto-feed/HANDOFF.md`(PR #970).
- 학생명단(시간표) 자료실(관리자 /admin/student-roster, MCP read_student_roster 이름 없는 집계): [API·정책](API.md) "학생명단(시간표) 자료실" 절.
- 학원 홈(`/dashboard`)·정보(`/dashboard/info`)·AI 업무 비서(`/dashboard/assistant`) 분리: [API.md](API.md) 「학원 홈 · 정보 화면」, [검증](verification/academy-home-20261111/README.md).
- 공개 홈(`/`) AI Coordinator 중심 개편(2026-11-21, 섹션 순서·메뉴 4묶음·부정행위 방지 소개): [검증](verification/home-coordinator-20261121/README.md).
- 공개 홈 맞춤문제 삭제·「서비스 도입 문의」(전화·이메일) 연결(2026-11-23): [FLOWS.md](FLOWS.md) 「공개 홈 서비스 도입 문의」.
- 수업 준비 › 학습지(`/dashboard/worksheets`, V1138) 현황 표·CRUD 범위·대표 결정 목록·2차 이후 순서: [lesson-prep/README.md](lesson-prep/README.md).
- F2R 학습 사이트 두 페이지 구조(학생 풀이 / Claude와 함께 제작): [lesson-prep/SITE_PLAN.md](lesson-prep/SITE_PLAN.md). 제작 공장(`/dashboard/factory`, 공정 6단계·검수 1곳·게시 절차·CRUD 범위): [lesson-prep/FACTORY.md](lesson-prep/FACTORY.md).
- 학생이 문제 푸는 페이지(`/learn`, 과목·시험 탭 → 풀기, TOEIC 파트·유형별, 타과목 게시 계약): [learn-hub/README.md](learn-hub/README.md).
- 수강료 청구 링크·입금 자동 대조·결제창 뼈대(시험 모드, 스위치 기본 OFF): [방식 비교](easy/payment/TUITION_PAYMENT_RESEARCH.md), [설계·대표 결정 목록](easy/payment/TUITION_PAYMENT_DESIGN.md), [화면](verification/tuition-payment-20261122/README.md).
- 매일 자료 수집(반자동, 2026-11-23): `/admin/hub` "오늘 자료 수집" 점검 칸·Claude 요청 문구 — [11_MCP_SITE_COLLECTION.md](easy/auto-collection/11_MCP_SITE_COLLECTION.md) 9절. 결제선생은 자동수집 목록에서 빼고 `/admin/hub` "자주 가는 곳" 바로가기로(같은 문서 8절).
- **학생 앱 개념(원장 지시 12.28, 콘텐츠 만들기 전에 읽기)**: [STUDENT_APP_GROWTH_LOOP_r1](codi/STUDENT_APP_GROWTH_LOOP_r1.md) — 기록 → 진단 → 등급 예측 → 처방. 문항에 붙일 꼬리표와 만드는 순서.
- **코디 설계 원칙(먼저 읽기, 원장 확정 12.7)**: [CODI_DESIGN_PRINCIPLE_r1](codi/CODI_DESIGN_PRINCIPLE_r1.md) — 코디 = Claude 같은 범용 비서 + 학원 업무 특화. 「학원 업무만」 제한 금지, 지킬 것은 승인 전 기록 금지·개인정보·발송은 원장·추측 금지·구독 한도 5가지뿐.
- **코디 원천기술(원장 제공 12.7)**: [f2r-llm/ORIGIN_TECH_r1](f2r-llm/ORIGIN_TECH_r1.md) — 사명, 기준축·복구축·단독 통제 모드·동태밀도·미시존재 원문(변경 금지)과 코디 헌장·코어 시드·주의 엔진 설계.
- **코디 실사용 검증 원칙(먼저 읽기, 원장 확정 12.10)**: [CODI_REAL_USE_r1](codi/CODI_REAL_USE_r1.md) — 모델 능력 그대로 + 실제 사용이 곧 실험. 가상 시험 통과는 완료가 아니고, 실제로 써서 된 것만 완료.
- **전체 기능·화면 목록·코디 화면 찾기(원장 요청 12.11)**: 「○○ 어디서 해?」 — 화면 목록 단일 출처 `src/main/resources/screens/screen-catalogue.json`, 화면 `/dashboard/features`, MCP `f2r_screen_find`, 새 화면 빠짐 방지 테스트 `ScreenCatalogueCoverageTest`. [API](API.md) 「전체 기능 화면 · 화면 목록 · 코디 화면 찾기」 절. **새 화면(@GetMapping 화면·뷰)을 만들면 목록에 함께 넣는다.**
- **코디 둘러보기(맡길 수 있는 일, 12.8)**: [CODI_TASK_CATALOG_r1](codi/CODI_TASK_CATALOG_r1.md) — 다른 원장들이 맡긴 일을 카드로. 숫자는 실제 집계만, 10 미만 숨김. 피클 화면 복제 금지.
- **코디 화면 카드(글 대신 화면, 12.8)**: [CODI_UI_CARDS_r1](codi/CODI_UI_CARDS_r1.md) — 서버가 도구 결과로 만드는 보기 카드 6종. AI가 화면 코드를 만들지 않음, 버튼은 입력창 채우기만.
- **열쇠 한곳(원장 결정 12.11)**: [KEYS_ONE_PLACE_r1](codi/KEYS_ONE_PLACE_r1.md) — 모든 API 열쇠·비밀값을 코디 금고 한 화면에서 넣고 바꾼다. 금고 값 먼저, 비면 환경변수. 서버 환경에는 DB 비밀번호·금고 마스터 키만. GitHub secret은 비공개 작업자 저장소에만, 금고 백업은 암호문만.
- **코디 로그인(넘겨받기·금고, 12.8)**: [CODI_LOGIN_HANDOFF_r1](codi/CODI_LOGIN_HANDOFF_r1.md) — 휴대폰으로 직접 로그인 또는 코디 금고(#1503). Claude는 비밀번호를 보지 않음, 인증·마지막 버튼은 사람.
- **자동 제작 연결·클라우드 작업자 바로 깨우기(12.11)**: [WORKER_WORKFLOW_r1](codi/WORKER_WORKFLOW_r1.md) — 문제제작·인강을 맡기면 서버가 원장 작업자 저장소에 repository_dispatch → 원장 Claude 요금제 세션이 바로 처리. 설정은 /mcp/connections 「자동 제작 연결」에 두 값(Claude 토큰·GitHub 토큰) 한 번. 작업마다 짧은 작업 열쇠(F2R·Wiki MCP 공통, 범위 = 원장 연결). 끊기면 한 줄로 알리고 다시 연결하면 남은 작업 재시작.
- **PC 코디 손 설계(12.24)**: [PC_CODI_HAND_r1](codi/PC_CODI_HAND_r1.md) — PC에서 말 한마디로 시키고 로그인만 하는 코디, 오픈소스 바탕
- **적중률 리포트 공정(12.15)**: [HIT_REPORT_PROCESS_r1](codi/HIT_REPORT_PROCESS_r1.md) — 시험지 사진 → 내신 Wiki 대조 → 판정 제안 → F2R 리포트 초안·블로그 카드. 기준은 [HIT_REPORT_SPEC_r1](codi/HIT_REPORT_SPEC_r1.md). 판정 확정은 원장. 끝에 PC 작업 유형 HIT_REPORT 지시문 초안.
- **코디 앞으로 할 일(12월 결선까지)**: [CODI_ROADMAP_r1](codi/CODI_ROADMAP_r1.md) — 순위·담당·마감·의존 관계 표, 경쟁 서비스 확인 기록, 5층 진행 상태.
- **코디 비전·사업 원칙(원장 확정 12.8)**: [CODI_VISION_BUSINESS_r1](codi/CODI_VISION_BUSINESS_r1.md) — 플랫폼이 아니라 엔진. 세븐 위에서 진화·훈련비 0, 업종 맥락 → 피지컬 AI. 요금제·1달 무료 초대·무료 요금제 광고·대외 표현·품질 잣대·투자 준비.
- **코디 비서들에게 묻기(원장 지시 12.13)**: [CODI_ASK_ASSISTANTS_r1](codi/CODI_ASK_ASSISTANTS_r1.md) — 한 질문을 휴대폰의 비서 앱 여러 곳에 보내고(승인 카드 하나), 비서방 답을 도착 순서로 모아 모두 답하면 종합 의견. 답 판정은 서버 표지만, 통계는 원장 본인만.
- **코디 휴대폰 앱 조작(원장 지시 12.8)**: [CODI_PHONE_AGENT_r1](codi/CODI_PHONE_AGENT_r1.md) — 세븐이 화면을 읽고 코디 앱이 대신 누른다. 마지막 버튼은 [승인], 비밀번호·인증·금융 이체는 사람, 카톡 답장은 알림 답장.
- **갤럭시 AI 기능과 여는 길(원장 지시 12.18)**: [GALAXY_AI_FEATURES_r1](codi/GALAXY_AI_FEATURES_r1.md) — 폴드6(One UI 8.x) Galaxy AI 기능별 하는 일·여는 길·이런 말이면·제한, 미확인 표시와 출처. 코디 휴대폰 두뇌의 짧은 요약은 `CodiPhonePlanner.GALAXY_AI_GUIDE`(1,200자 이하).
- **코디 회의·강의 기록(원장 결정 12.9)**: [CODI_MEETING_RECORD_r1](codi/CODI_MEETING_RECORD_r1.md) — 미트 녹화·휴대폰 녹음 파일 → AWS Transcribe → Claude 정리 → 내 사업계획서 HWPX 칸 반영 제안. 원본 즉시 삭제, 멘토·강사에게는 요약만.
- **코디 논문 도움(원장 결정 12.9)**: [CODI_PAPER_r1](codi/CODI_PAPER_r1.md) — 인용 검증 3단(존재·DOI·쪽, 못 찾으면 [unverified]·지어내지 않음), 내 자료만 근거, 투고 규격 맞춤(공고 프로필 재사용), 심사 대응표, 미공개 원고 보호.
- **코디 마케팅 키워드(원장 결정 12.9)**: [CODI_MARKETING_KEYWORD_r1](codi/CODI_MARKETING_KEYWORD_r1.md) — 공식 검색광고·데이터랩 API로 검색량·연관 키워드·경쟁·입찰가 표와 황금 키워드, 글 초안까지. 긁어 오기 금지, 게시·광고 집행은 사람.
- **제한 점검표(2026-12-14 「현재 모든 제한 전부 철거」)**: [RESTRICTIONS_INVENTORY_20261214](codi/RESTRICTIONS_INVENTORY_20261214.md) — A 철거(코디 턴 도구 숨김·설명 줄이기·지시문 글자 수 상한·대본 문장·낮은 분당 상한·학생 코디 6턴/2000자/도구 6번) · B 유지(인증·학원 분리·승인·비밀값·연락처·아동·외부 AI 가림·파일 서명·저작권·주입 방어) · C 원장 판단/후속.
- **코디 지시문 점검(원장 승인 12.9)**: [CODI_PROMPT_AUDIT_r1](codi/CODI_PROMPT_AUDIT_r1.md) — 「짧게 묻고 바로 해결, 막혔을 때만 한 줄로 한계」 방향. 지울 것·줄일 것·둘 것(안전 원칙)·더할 것과 #1516 원인 후보, 제안 diff H0~H13(미적용).
- **코디 비서실장(원장 결정 12.9)**: [CODI_CHIEF_OF_STAFF_r1](codi/CODI_CHIEF_OF_STAFF_r1.md) — 사용자는 코디 한 곳에 말하고, 코디가 휴대폰의 외부 AI 비서 앱에 일을 나눠 시켜 토큰을 아낀다. 통로 순서 MCP → 공유 → 화면 조작, 앱별 사용법 카드, 신뢰 등급, 학생·학부모·장부 정보 차단.
- **코디 긴급 도움(원장 결정 12.8)**: [CODI_EMERGENCY_r1](codi/CODI_EMERGENCY_r1.md) — 「코디야 도와줘」로 가족 알림(미리 동의·10초 취소·자동 발송 예외)과 112·119 연결 준비(통화는 사람). 출시 전 위치정보 법률 확인.
- **코디 돌봄 보조 로봇(원장 지시 12.9)**: [CODI_CARE_ROBOT_r1](codi/CODI_CARE_ROBOT_r1.md) — 일어서기 받쳐 주기·같이 걷기(실내 먼저)·옮기기는 로봇이 들지 않고 119·가족 연결. [멈춤] 세 곳, 손 놓으면 정지, 의료 판단 금지.
- **코디 학교 지킴이 아이디어(12.8)**: [CODI_SCHOOL_SECURITY_IDEA_r1](codi/CODI_SCHOOL_SECURITY_IDEA_r1.md) — 교내 서버 이상 접근 아침 브리핑·시험 기간 점검·의무 서류 초안 + 시험 부정 방지(렌즈 찾기·무선 기기 점검·시험지 기록). 나이스 제외, 차단·신고는 사람이.
- **코디 모델 정책(원장 확정 12.8)**: [CODI_MODEL_POLICY_r1](codi/CODI_MODEL_POLICY_r1.md) — 두뇌는 Claude 하나. 사용자 모델 선택 금지. 국가 제공 AI API는 공개 자료만, 관리자 스위치로 시험 연동.
- **코디 시연 기능 목록(12.7)**: [codi/DEMO_FEATURES_r1](codi/DEMO_FEATURES_r1.md) — 구현 우선 원칙, 결선 시연 기능 10개와 일정.
- **코디 다시 만들기(최우선, 원장 확정 12.7)**: [CODI_REBUILD_r1](codi/CODI_REBUILD_r1.md) — Claude 능력 전부 + F2R MCP 도구 전체 + 기억 + 위키. 학원 한정·제한 위주 설계 폐기. 합격 기준: Claude 앱보다 같거나 더 편함.
- **코디 회고(12.7)**: [CODI_RETRO_r1](codi/CODI_RETRO_r1.md) — 자체 엔진·제한 우선·땜질·검증 부재가 코디를 퇴보시킨 구조. 코디 작업 전에 읽기.
- **코디는 모두의 것(12.10)**: [CODI_FOR_EVERYONE_r1](codi/CODI_FOR_EVERYONE_r1.md) — 학원장 전용 가정 점검, 중립 호칭, 「뭘 할 수 있어?」·연락처·금고 설명, 원장 결정이 필요한 접근 막기 목록.
- **코디 관계 설계(먼저 읽기, 12.7)**: [CODI_RELATIONSHIP_r1](codi/CODI_RELATIONSHIP_r1.md) — 끝나지 않는 대화·원장 기억·함께한 역사·먼저 말 걸기·한결같은 성격. 먼저 해 주고 꼭 필요할 때만 한 줄로 묻는다.
- **코디 상용판 방향(검토안, 12.17)**: [CODI_COMMERCIAL_r1](codi/CODI_COMMERCIAL_r1.md) — 상용판은 코디가 비서실장으로 보이고 두뇌는 서버, 결과는 화면·본인 이메일 링크. 원장 확정 전.
- **코디 앱 재시작 스펙(원장 12.5)**: [CODI_APP_RESTART_SPEC_r1](codi/CODI_APP_RESTART_SPEC_r1.md) — 코디 앱 = 학원운영 프로그램(Claude 가입 앱 종료). 응대는 Muse Spark, 문제제작·사업계획서는 Claude 대기열. 첫 확장은 정부지원코디·사업계획서코디.
- 코디 M3-a 학원 업무 에이전트(폼 폐기·사람 선택·승인 게이트): [스펙](codi/M3_CODI_AGENT_REBUILD_r1.md), [구현·검증](verification/codi-m3-agent-20261129/README.md).

- 코디 Android 음성 입력(STT → 입력창 검토 → 수동 보내기): [스펙](codi/M3_VOICE_INPUT_SPEC_r1.md), [구현·검증](verification/codi-voice-20261130/README.md).
- **코디 사업 모델 단계별 운영 기준(먼저 읽기, 원장 확정 12.5)**: [BUSINESS_MODEL_STAGES_r1](codi/BUSINESS_MODEL_STAGES_r1.md) — 지금은 무료 커넥터 파일럿으로 사용자 수 우선(문제제작만 160문항 2만원) → 투자 후 휴대폰 F2R 코디 앱 월 구독 → 업종 확장. 1R 사업계획서 「엔진 + 작업실」 구조·8주 검증표 기준. Claude 가입 앱 버전업·커넥터 요금제·원장 전용 기능 개발 금지.
- **코디 운영 전제(먼저 읽기)**: [F2R_OPERATING_FACTS](codi/F2R_OPERATING_FACTS.md) — 1:1 수업·반 없음, 코디 = 클로드 앱 + F2R Studio 커넥터, 시험학생 46번, 장부 자료 역할.
- 코디 앱 시작·설치 및 커넥터 연결 안내 (#1335) [작업 지시서](codi/APP_OPEN_CLAUDE_r1.md).
- 첫날 세팅 코디 — 학생 명단 일괄 등록·학생별 기본 수강료·세팅 점검 [작업 지시서](codi/ONBOARDING_SETUP_CODI_r1.md).
- 학부모 번호 받기 — 암호화 저장·가린 표시·청구 알림톡 준비(2026-12-05 원장 결정) [작업 지시서 E](codi/PARENT_PHONE_CODI_r1.md).
- 코디 작업 큐·지시서: [CODEX_WORK_ORDER](codi/CODEX_WORK_ORDER_r1.md) · 클로드 앱 전환 [TRANSITION](codi/CODI_TO_CLAUDE_MCP_TRANSITION_r1.md) · 스킨(MCP Apps) [CODI_SKIN](codi/CODI_SKIN_MCP_APPS_r1.md) · 문제제작 [FACTORY](codi/M3B_PROBLEM_FACTORY_SPEC_r1.md) · 인강 [LECTURE r2](codi/LECTURE_VIDEO_SPEC_r2.md) · 주간지 QR(해설·인강) [WEEKLY_QR](codi/WEEKLY_QR.md) · 채점·확인 시험 [STUDY_SHEETS](codi/STUDY_SHEETS.md) · 판매 패키지 [SALES](codi/CODI_SALES_PACKAGE_r1.md) · 장부 수집 [AUTO_COLLECT](codi/F2R_AUTO_COLLECT_AWS_SPEC_r1.md) · 시험지 서버 조판 PDF·HWPX [TYPESET](codi/EXAM_TYPESET_r1.md) · 사업계획서 코디(말로 쓰고 HWPX 양식) [BIZPLAN_CODI](codi/BIZPLAN_CODI_r1.md) · 작성 노하우 [ADVICE](codi/BIZPLAN_ADVICE_r1.md).
- 정부지원코디(기업마당 공고 주 2회 수집 + `f2r_gov_support_list`): [지시서 r1](gov-support/GOV_SUPPORT_CODI_SPEC_r1.md).

- [재원생 앱 화면 공유 — 개통 전 조건](codi/STUDENT_SHARE_REVIEW.md)
- [회의·강의 기록과 공고 양식](codi/CODI_MEETING_RECORD_r1.md) · [문서 출력기 설정](../ops/codi/meeting-render.md)
- 학원 비서 플러그인(한국 학원용 업무 묶음, 서버와 별개): [설명](../plugins/hakwon-helper/README.md) · 점검 `node --test src/test/js/hakwon_helper_plugin.test.js`
