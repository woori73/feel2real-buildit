## 코디 — 내 비서방과 비서 모으기 (2026-12-12)

1. 사용자가 ☰ 「비서방」을 열거나, 코디가 바깥 비서에게 일을 넘기려 할 때 서버가 사용자의 기본 방 「내 비서방」을 저절로 만든다(설정 없음, 사용자마다 하나).
2. 코디는 지금 일이 다른 비서로 더 빨리 끝날 때만 `assistant_catalog`를 보고 「이 일은 더 빨리 끝낼 수 있어요.」 한 줄과 [준비하기] 단추(화면 키 `gather`)를 보인다. 비서 이름을 앞세우지 않고 결과·승인 단추가 먼저다. 직접 보려면 설정 → 고급 → 「비서 모으기」.
3. 「비서 모으기」: 비서마다 잘하는 일 한 줄 + 상태(설치됨·설치 안 됨·곧 나와요). 안드로이드 코디 앱은 매니페스트에 적은 비서 앱만 설치 여부를 확인하고, 아이폰·웹은 묻는다.
   - [설치] → 그 기기 스토어 화면.
   - [방에 초대] → 서버가 기본 방 + (링크로 들어오는 비서면) 그 방 전용 링크를 만들고 한 줄 지시문을 준다 → 코디 앱이 지시문을 복사해 두고 그 비서 앱 공유 화면을 채워 연다 → 사용자는 보내기만 누른다. 아이폰·웹은 공유창 또는 복사.
   - [로그인 돕기] → 코디 도우미가 있으면 앱을 열고 소셜 로그인 단추까지만 누른 뒤 계정 고르기·생체 인증·비밀번호 앞에서 멈춘다. 없으면 앱 첫 화면만 연다.
4. 로그인: 사용자가 그 앱에서 「Google·카카오·네이버로 계속하기」 또는 휴대폰 자동 채우기·패스키로 한다. 코디·F2R은 비밀번호를 묻거나 받거나 저장하거나 입력하지 않는다.
5. 들어온 비서는 방에 의견·결과를 올리고(링크 또는 F2R 연결), 코디가 모아 보고하며 기록·보내기는 사용자 승인 뒤에만 한다.

## 원장이 학생을 시험 앱에 초대

원장 코디 배정 또는 별도 초대 → 가린 대상과 발급 건수 확인 → 대화 동의 → 학생 안내 카드. 카드는 원장이 학생 또는 학부모 개인 카톡으로 보내거나 링크를 복사한다. 학생은 한 달 동안 같은 링크로 여러 번 들어와 시험 목록을 열고, 그 기기의 첫 사용 때 홈 화면 추가 안내를 본다. 입장해도 링크는 한 달까지 쓸 수 있고, 다시 만들면 이전 링크는 막힌다. 앱을 사용 중인 학생은 기존 앱에서 새 시험을 확인한다. 필요할 때 코디에게 다시 만들기를 요청하고 동의하면 이전 링크가 만료된다. 학생은 기존 앱 아이콘으로도 계속 접속할 수 있다.

## 홈페이지에서 코디와 학생 풀이로 이동 (2026-12-02)

- 비로그인 방문자는 코디 소개 → F2R 서비스 → 학생 풀이 → 가입·연결 → 자료와 문의 순으로 본다. 학생은 로그인 전에 내신 디지털 시험, 학생 앱 코드 입장, 테스트프렙 입구를 열 수 있다.
- 공개 학습관·입시 글·학원 블로그 하단의 코디 안내 → `/codi/consult` → Claude 앱에서 F2R 코디 연결. 블로그에는 학교별 기출 맞춤 예상문제 의뢰 안내를 함께 표시한다.
- 보호 화면 링크 → 홈페이지 로그인 창 → 같은 내부 주소로 복귀. 로그인하면 계정 메뉴에 역할별 대시보드와 엔진 링크가 나타난다.
- 배포 전 사이트맵 전체와 랜딩·푸터·계정 메뉴·코디 링크를 격리 환경에서 확인한다. 배포 후 관리자는 `/admin/home-access`에서 최근 7일 익명 로그인 안내의 경로별 건수를 확인한다. 공개 대상 누락은 허용 목록만 바로잡는 후속 PR로 처리한다.

## 홈페이지 Google 간편 로그인

로그인 창에서 Google 간편 로그인 → Google 계정 선택 → 처음이면 일반 회원으로 가입, 기존에 연결한 계정이면 로그인 → 홈페이지. 신규 가입의 연령 및 정보 이용 안내는 버튼 옆에 표시한다. 강사·학생 전용 가입 및 만 14세 미만 재원생 승인 코드 입력은 별도 링크로 연다. 기존 아이디·네이버 계정과 이메일이 겹치면 기존 계정으로 로그인한 뒤 계정 메뉴에서 Google 계정 연결을 확인한다.

## 개인워크아웃 카페 이미지 첨부 (2026-11-12)

카페 글쓰기 동의와 연결 확인 → 작성할 본문과 PNG/JPEG 파일 1~5장 선택 → 파일 호스트·형식·크기·화소 검증 → 본문과 이미지의 내용·순서를 함께 중복 확인 → PENDING 이력 저장 → 공식 multipart 새 글 등록 → articleId 확인 후 POSTED. 결과 불명은 UNKNOWN으로 보존하고 자동 재전송하지 않는다. 기존 글의 이미지 수정·잡지식 중간 배치는 카페 편집 화면에서 한다. [연결·인자·운영 방법](newstart/CAFE_MCP.md).

## 홈페이지 정책 안내 (2026-10-29)

공통 푸터 개인정보/이용약관/환불·청약철회/사업자 정보 → 각각 `/policies/privacy`, `/policies/terms`, `/policies/refunds`, `/policies/business` 독립 문서 → 적용 범위·검토 상태 확인 → 필요한 경우 신청 서비스 검토안(`/exam-service/privacy`, `/exam-service/terms`) 또는 기존 확장 전용 `/privacy`. 전체 안내는 `/policies`. 신청·계좌 공개·판매자 확인 여부에 따라 링크가 사라지지 않는다. 홈페이지 공통 정책 승인 원문과 최신 사업자 증빙은 확인 중이며 미승인 정책을 시행 중인 것으로 표시하지 않는다. 신규 신청 활성화·계좌 공개·운영 변경 없음. [조사 및 후속 승인](home-exam/PUBLIC-POLICY-REVIEW-20261029.md).

## 내신 제작과 Wiki 게시 (2026-10-26)

운영자 대시보드 → 내신 문제 제작소 → 중등부 또는 고등부 → 학교/중1~중3·고1~고3·학교급 공통/시험 범위 프로젝트 → 제작 자료에서 출처·권한과 원본 등록 → SHA·리비전 재조회 → 필요한 본문 추출(기존 성공 재사용) → Claude/ChatGPT 작업 목표·프롬프트·모델·도구·원재료·오류·다음 지시를 새 리비전으로 저장 → 두 AI가 같은 프로젝트 최신 이력/승인 포인터를 확인하고 인계. 오래된 부모는409이며 원본/실패 버전은 보존한다.

검수·승인 → 대상 리비전의 문항·해설·서식·권한 검수 → 최종 승인 포인터 → 관리자 게시 승인 → 내신Wiki의 학교급별 승인 완성본 목록/다운로드. 중간 결과는 Wiki에 자동 게시하지 않는다. 게시 이벤트가 가리키는 리비전/파일은 고정이며 제작소 새 버전은 기존 게시본에 영향을 주지 않는다. 프로젝트 제목 수정·보관·재개는 기존 Studio 기능을 재사용하고 삭제는 제공하지 않는다. 운영 배포는 별도 승인.

### 라이브러리 원본 이관

`scripts/naesin/library_inventory.py`는 전체 목록·원본 SHA·학교급·학교·학년·시험 범위를 조사하고 관계는 검수 전 제안으로 남긴다. 본문 일부/ZIP 파일명에서만 판독한 학교급·학교급 미확인·지원하지 않는 형식·무결성 오류는 보류한다. `import_library.py`는 기본 dry-run이며 실행 시 개설 멱등 키·학교별 SHA 중복 재사용·매 파일 재다운로드 SHA 대조·원본 연결 인계 리비전·재시도 기록을 사용한다. 권한 미확인은 검수 상태로 저장하며 승인/게시 API를 호출하지 않는다. 운영은 별도 배포 승인을 받은 뒤 실제 배포 SHA를 확인하고 명시 실행해야 하며 배포 전 운영 DB 적재는 금지한다. Claude/Work 실앱 인계 검증은 배포 후 따로 수행하고 격리 테스트를 운영 실증으로 간주하지 않는다.

## Wiki 회원 전용 열람 흐름 (2026-09)

- `/wiki` 랜딩은 관리자 메뉴에서 연다. Wiki 자료 화면과 API는 기존 회원 권한을 적용한다.
- `/wiki/**` 자료 화면 직접 접근은 로그인 안내 랜딩으로 이동한다. `returnUrl`은 내부 Wiki 경로만 복원하며 로그인/회원가입 뒤 원래 자료로 돌아간다.
- 원본·분석·학습·문항·Thread·변형문제·파일·AI API는 서버 인가에서 인증을 요구하며, 익명 API 호출은 401이다.
- 관리자/TUTOR 기능과 기존 다운로드 기록/방문 Analytics 흐름은 유지한다.

# 기능별 플로우 (Feature Flows)

## NewStart Credit4U 채무자료 정리

`JPG·PNG·PDF 선택 → 브라우저 자체 호스팅 OCR/PDF 텍스트 추출 → 개인정보 패턴 제거 → 채권기관·채무종류·잔액·연체/장기연체·채권자 변동 초안 표시 → 사용자 수정 → [내 채무상황 저장]` 순서다. 원본 파일과 OCR 원문은 서버로 전송하거나 영구 보관하지 않는다. 분석만으로 기존 메모·체크리스트·진행단계는 바뀌지 않으며, 기존 `PUT /api/newstart/debt-status` 저장 동작에서만 수정된 분석 결과를 기존 메모 뒤에 합쳐 저장한다. 지피지기 Agent/RAG 로직은 이 흐름에서 변경하지 않는다.

## BuildIt 내신 Wiki V1

첫 화면에서 `학교 → 학년 → 연도 → 학기 → 시험` Context를 선택한다. 같은 화면의 4 CORE는
`제작 문제(generated_questions)`, `학교 프린트(exam_material_sets)`, `학생 오답(exam_material_sets + student_id)`,
`수업 인사이트(educator_insights)`만 표시한다. 학교 프린트와 학생 오답은 원본 파일과 canonical JSON을
한 요청으로 저장하며 Context 값은 화면 선택값을 자동 사용한다. Admin/Final 보기는 현재 Context의 자료만
목록화하고 개별 원본·JSON 열기와 항목 선택만 제공한다. FINAL/직보 파일 생성은 V1 범위 밖이다.

> 화면·API·상태 흐름. 도메인 스키마: [DOMAIN.md](DOMAIN.md) · API 계약: [API.md](API.md)

## BuildIt Wiki 학교 프린트 복원

### PDF 자료 등록 (2026-11-11)

제작·검수 MD는 선택 자료다. 문제지·해설지만 선택해도 등록할 수 있고, MD는 있을 때만 함께 저장한다. 잘못 선택한 MD는 등록 전 선택 취소할 수 있다. MD가 없는 세트에는 가짜 검수 파일이나 빈 다운로드 링크를 만들지 않는다.

문제지·해설지의 신규 등록/교체 파일 선택에서 HTML·PDF를 함께 허용한다. PDF는 텍스트로 읽거나 HTML로 변환하지 않고 원본 바이너리를 보존한다. 서버는 형식·30MB 제한을 검사하며, 보기/다운로드 시 원본 PDF를 반환한다. 기존 HTML 인쇄 레이아웃과 제작·검수 MD는 유지한다.

학교 프린트는 PDF 원본만 선택해 저장할 수 있다. HTML 붙여넣기와 JSON은 선택이며, 선택 안내와 빈 입력 오류에서도 PDF 지원을 명시한다. PDF의 브라우저 MIME이 비어 있어도 원본 응답은 `application/pdf`다. 학교·학년·연도·학기·시험 연결과 기존 원본 보관 정책은 유지한다.

`사진/PDF 업로드 → 브라우저 Tesseract 또는 PDF 텍스트 레이어로 페이지별 원문 추출 → 추출 텍스트를 즉시 큰 contentEditable HTML로 표시 → Gemini Flash(google/gemini-3.7-flash, 실패 시 OpenAI Luna)에 원본 이미지와 추출 텍스트를 함께 전달 → semantic HTML 복원 → 편집/patch/Undo/HTML+canonical JSON 저장/파이널 연결` 순서다. AI 복원이 실패해도 1차 추출 텍스트와 페이지 linkage를 유지해 편집과 부분 patch를 계속할 수 있다.

## 5. 기능별 플로우

> **§5.0** 은 1차 작업의 핵심 플로우. **§5.1 ~ §5.5**는 현재 구현된 SSR/API 흐름과 후속 확장 포인트를 함께 기록한다.

### 5.0 ⭐ [1차 작업] 자료 업로드 + LLM 분석 + 저장 플로우

학생은 한 번에 **시험지 + 일반 자료**를 섞어서 올릴 수 있다.
일반 자료는 즉시 처리해서 "저장 완료"를 알리고, 시험지는 **백그라운드 분석 → 학생 검증 페이지(메타+채점 한 화면)** 순으로 진행한다.

> **📍 현재 구현 상태**
>
> | 단계 | 구현 상태 |
> |---|:-:|
> | 1단계 (업로드 + 폼 입력 + 묶음 비동기 트리거) | ✅ 구현됨 |
> | 2단계 (학생 폼 기반 contentKind 분류 — LLM 0회) | ✅ 구현됨 |
> | 3단계 (GENERAL 즉시 완료) | ✅ 구현됨 |
> | 4단계 메타 합성 (학생 폼 + LLM 유추) + exams dedup/INSERT | ✅ 구현됨 |
> | 4단계 questions 추출 + 채점 흔적 판별 → EXAM_GRADED promote (`analysis_result` 저장) | ✅ 구현됨 |
> | 4단계 questions.category_id + passage_id 자동 분류/저장 (passages 마스터 INSERT 포함) | ✅ 구현됨 |
> | 4단계 questions.point 자동 추출 ("(3점)" 표기 → 0 default) | ✅ 구현됨 |
> | 5단계 학생 검증 페이지 (메타 + 채점 + 배점 수정 한 화면) | ✅ 구현됨 |
> | 6단계 학생 확정 → 메타 update + `student_answers` / `student_scores`(점수 합산 포함) INSERT | ✅ 구현됨 |
> | 7단계 대화 metadata 동기화 (`exam_score` propagate, 점수+정답률 형식) | ✅ 구현됨 |

**완료된 플로우 요약** (상세 구현 노트: [`docs/archive/phase1-flow-detail.md`](archive/phase1-flow-detail.md))

| 단계 | 핵심 동작 | 담당 서비스 |
|------|----------|------------|
| 1단계 | `POST /api/sources` multipart → sources INSERT → `analyzeBatchAsync` 트리거 | `SourceService.saveBatch` |
| 2단계 | 학생 폼 라디오(GENERAL/EXAM_BLANK) 선택 — LLM 0회 | 폼 입력 |
| 3단계 | GENERAL → 즉시 COMPLETED | `SourceAnalysisService` |
| 4단계 | EXAM_BLANK → LLM 2회(메타 + questions 추출) → exams dedup → PENDING_REVIEW or COMPLETED | `ExamMetaInferenceService` + `ExamExtractionService` |
| 5단계 | EXAM_GRADED + PENDING_REVIEW → `GET /api/sources/{id}/exam-review` 검증 UI | `ExamReviewService.review` |
| 6단계 | `POST /api/sources/{id}/exam-confirm` → exams 메타 update + student_answers + student_scores INSERT | `ExamReviewService.confirm` |
| 7단계 | 6단계 완료 후 conversations.metadata에 exam_score 부착 | `ExamReviewService.propagateExamScoreToConversations` |

---

### 5.1 회원 가입 / 로그인 + 인증·인가

> **🔐 인증 정책 (구현 완료)**
>
> JWT(HS256) HTTP-only Cookie 기반. 모든 보호 API는 쿠키 + service-layer ownership 가드의 2중 방어로 닫힘.
>
> **1. 토큰 발급 & 전송**
> - `POST /api/auth/login` → 비번 검증 후 JWT를 발급하여 `Set-Cookie: ACCESS_TOKEN=...; HttpOnly; SameSite=Lax; Secure(prd)` 로 응답. 클라이언트는 sessionStorage에 사용자 정보(UI용)만 저장하며 토큰은 JS에서 읽을 수 없다 (XSS 방어).
> - `POST /api/auth/logout` → 동일 쿠키를 `Max-Age=0`으로 덮어 즉시 무효화.
> - `GET /api/auth/me` → 쿠키 기반 세션 복원용. 새 탭/새로고침에서 sessionStorage가 비어있어도 본인 정보 재조회 가능.
> - `POST /api/auth/login-id/find` → 이메일로 아이디 목록 조회. `POST /api/auth/password-reset/request` / `confirm` → 비밀번호 재설정. SMTP 실제 발송은 현재 제품 우선순위에서 제외하고, 운영 포함 임시 모드에서는 아이디+이메일 확인 후 비밀번호를 회원마다 다른 무작위 임시 비밀번호(72시간, 로그인 후 변경 강제)로 직접 변경한다(V1118, 이전 고정값 `reset1234` 폐지).
> - 토큰 claim: `sub=userId`, `loginId`, `role`. 만료 24h (`app.jwt.expiration-seconds`).
> - secret은 로컬은 yaml의 default, 운영은 `JWT_SECRET` 환경변수 (EC2의 `/etc/f2r/env`).
>
> **2. 필터 흐름**
> 1. `JwtAuthenticationFilter`(OncePerRequestFilter)가 모든 요청에서 쿠키 파싱 → 검증 → `SecurityContext`에 `AuthenticatedPrincipal(userId, loginId, role)` 설정 + `AuditorContextHolder.set(loginId)`.
> 2. `SecurityConfig`가 정적 리소스/대부분의 SSR 뷰/로그인·회원가입/공개 Academy 조회는 permitAll, `/conversation/chat`·`/conversation/chat.html`은 `ADMIN`/`TUTOR`만 허용, `/api/admin/**`는 `hasRole("ADMIN")`, `/api/tutor/**`는 `hasRole("TUTOR")`, 그 외 `/api/**`는 인증 필요. 인증 실패 시 401 (redirect 없이 `HttpStatusEntryPoint`), 인증된 학생이 AI Chat 화면에 직접 접근하면 `/stdt_dashboard`로 리다이렉트.
> 3. 컨트롤러는 `@AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal`로 받음. 쿼리·바디에 `userId`/`studentId`를 받지 않는다 (IDOR 방지).
>
> **3. IDOR 차단 (2중 방어)**
> - **컨트롤러 단**: `AuthenticatedUserResolver.resolveUserId/resolveStudentId(principal, targetOverride)` — 학생은 본인만, ADMIN은 `?targetUserId=` / `?targetStudentId=` 임퍼소네이트 허용, TUTOR는 APPROVED 담당 학생만 target 허용. 학생이 다른 ID를 query에 넣으면 `AccessDeniedException(403)`.
> - **서비스 단**: path-id 기반 호출(`GET /api/conversations/{id}` 등)은 컨트롤러 가드를 지나가도 owner를 못 막으므로, 각 service 진입부에서 `authResolver.requireStudentOwnedConversationAccess/Manage`, `requireTutorOwnedConversationAccess/Manage`, `verifyOwnsSource`를 호출한다.
>
> **4. 프론트 인증 UX / redirect 정책 (`/static/js/api.js`, `/static/js/account_menu.js`)**
> - 일반 로그인은 standalone `/login` 페이지가 아니라 공통 로그인 모달에서 처리한다. `/login`과 `/login.html` 직접 접근은 `/home`으로 302 redirect한다.
> - 로그인 모달의 `계정 찾기` 링크는 `/signin/reset/password`로 이동한다. 이 페이지는 이메일로 아이디를 찾고(`아이디 (학생/강사)` 목록), 아이디+이메일로 비밀번호를 무작위 임시 비밀번호로 재설정한다.
> - **네이버 로그인(메인 사이트, 2026-11-17 — 네이버 애플리케이션 검수 승인 후)**: 공용 로그인 창(`fragments/_account_menu :: loginModal`, 첫 화면·시험 화면)의 「간편 로그인」 빈 자리를 「네이버 로그인」 버튼으로 바꿨다. 누르면 `naver_login.js`가 보던 화면(첫 화면에 `?returnUrl=`이 있으면 그 주소, 관리자·가입·계정 화면이면 `/`)을 복귀 주소로 붙여 `/auth/naver/start`로 보내고, 기존 NewStart 네이버 로그인(`/oauth2/authorization/naver` → `NaverOAuth2LoginSuccessHandler`)이 로그인 쿠키를 심고 그 화면으로 돌려보낸다. 네이버로 처음 로그인하면 새 회원(STUDENT, 이메일 자동 병합 없음)이 생기므로(회원가입 화면 `/register`에서 「강사」 탭을 고르고 「네이버로 강사 간편 가입」을 누르면 `role=tutor`로 시작해 **TUTOR**로 가입된다 — 2026-11-17), 창에 "이미 아이디로 가입하셨다면 아이디로 로그인" 안내를 둔다. 기존 아이디 회원 계정에 네이버를 연결하는 기능은 아직 없다.
> - **임시 비밀번호 이메일 자동 발송(2026-11-30)**: 일반 학생·강사 가입 시 이메일 필수(서버 검증·소문자 정규화). `/admin/members` → 회원 확인 → 발급 → 가입 이메일로 무작위 임시 비밀번호 발송. 또는 회원이 `/signin/reset/password`에서 아이디+가입 이메일로 직접 요청한다. 비밀번호는 이메일에만 전달하고 API·관리자 화면·로그·클립보드에는 표시하지 않는다. SMTP 미설정/실패는 503이며 기존 비밀번호·발급 기록은 보존한다. 이메일 없는 기존 회원은 프로필에 등록해야 한다. 임시 비밀번호의 기간 제한은 없고, 로그인 후 새 비밀번호 설정 전까지는 다른 화면·API를 차단한다. V1148이 기존 임시 상태의 72시간 만료값도 제거한다. 재발급·새 비밀번호 설정 시 이전 임시 비밀번호는 무효. 메일 접수 후 DB 커밋 실패·메일 반송까지 원자적으로 보장하지는 않으며 재요청이 필요할 수 있다.
> - `/home`은 로그인 여부와 무관하게 접근 가능한 최종 landing이다. 로그인 사용자가 `/home`에 진입해도 role dashboard로 자동 이동하지 않는다. role dashboard 이동은 account menu의 `홈` 항목으로만 제공한다.
> - 로그인 성공 시 `sessionStorage.currentUser`를 UI 캐시로 갱신하고 현재 URL에 머문다. 토큰은 계속 HTTP-only Cookie로만 보관한다.
> - 회원가입 버튼은 기존 `/register` 페이지로 이동하되 내부 path만 허용하는 `returnUrl`을 전달한다. 가입/자동 로그인 후 안전한 `returnUrl`로 복귀하고, 외부 URL·scheme-relative·backslash·인코딩 우회 값은 `/home`으로 fallback한다.
> - 미로그인 상태의 public account area는 `.account-menu`를 숨기고 `[로그인, 회원가입]`을 노출한다. 로그인 후 account menu는 `[홈, 프로필, 로그아웃]`만 노출한다.
> - account menu 홈: STUDENT `/stdt_dashboard`, TUTOR `/tutor/academy`, ADMIN `/admin/students`. ADMIN 표시 label은 `어드민 홈`.
> - 보호 API의 401 → sessionStorage 비우고 `/home`으로, 403 → "접근 권한이 없습니다" alert 후 role별 fallback으로 이동한다. public 로그인 필요 액션은 alert와 모달 유도만 하고 `/login`으로 이동하지 않는다.
> - 단, public 작성/업로드처럼 현재 입력을 보존해야 하는 액션은 `fetchAuth(..., { redirectOnAuthError: false })`로 401/403을 호출부에서 직접 처리해 alert + 로그인 모달만 띄운다.
> - `fetchAuth` / `fetchJsonAuth` 헬퍼와 account modal/menu helper를 공통으로 로드한다.
>
> **5. ADMIN 임퍼소네이트 (학생 본인과 동일 권한)**
> - `/admin/students.html` → 학생 카드 클릭 → `sessionStorage.impersonatedStudent` 저장 + `/stdt_dashboard?asAdmin=1&studentId=...` 이동.
> - 빨간 배너 노출. **권한은 학생 본인과 동일** — 새 대화, 자료 업로드, 자료 삭제, 채팅 전송 모두 가능 (프론트가 `?targetUserId=` / `?targetStudentId=` 자동 부착, 백엔드가 ADMIN role 확인 후 통과).
> - 미래 보강: 학생 검색 기능 + 별도 ADMIN-only 엔드포인트로 임퍼소네이트 흐름 정리 예정.


> **닉네임 표시 정책**: `users.nickname`은 필수 표시명이며 중복을 허용한다. 기존 사용자는 마이그레이션에서 `login_id`로 초기화한다. 사용자에게 보이는 이름은 기본적으로 `displayName`/`nickname`을 사용하고, ADMIN은 `관리자`로 표시한다. `loginId`는 인증/JWT/audit 내부 식별자로 유지한다.

#### 구현된 인증 엔드포인트
```
POST /api/users/students          → 회원가입 (loginId/password/name/nickname/email/phone/schoolName/grade/parentName/parentPhone)
                                    (인증 불필요)
POST /api/auth/login              → 로그인. body { loginId, password } → Set-Cookie + LoginResponse(userId, loginId, name, nickname, displayName, role)
POST /api/auth/logout             → 쿠키 무효화 (204)
GET  /api/auth/me                 → 현재 세션 사용자 정보 (인증 필요)
POST /api/auth/login-id/find        → 아이디 찾기. body { email } → 200 { email, accounts: [{ loginId, role, roleLabel }] }
POST /api/auth/password-reset/request → 비밀번호 재설정 요청. body { loginId, email } → 200 { email, temporaryPassword } (운영 포함 임시 모드)
POST /api/auth/password-reset/confirm → 토큰 검증 후 비밀번호 변경. body { token, newPassword } → 204
POST /api/auth/admin/password-change → 운영 ADMIN(admin-f2r) 전용 변경. body { loginId, currentPassword, newPassword, confirmPassword } → 204 (403 비대상/401 현재비번 오류/400 검증/429 반복차단)
POST /api/users/tutors            → 강사 회원가입 (인증 불필요)
GET  /api/users/students/me       → 학생 본인 프로필 (인증 필요). ADMIN은 ?targetUserId= 로 임퍼소네이트.
```

#### 시드 계정

**운영용 (`db/migration/V2__add_admin_account.sql` — 운영/로컬 양쪽 모두 적용)**

| login_id | password | role | 비고 |
|---|---|---|---|
| `admin-f2r` (최초 ID) | (평문은 문서에 두지 않는다 — BCrypt 해시만 DB에 저장) | ADMIN | EC2 첫 배포 시 자동 INSERT. ID·비밀번호 교체는 로그인한 ADMIN이 `/admin/account`에서 직접 수행 → [docs/operations/ADMIN_CREDENTIAL_ROTATION.md](operations/ADMIN_CREDENTIAL_ROTATION.md). 교체 후에는 이 행의 ID가 더 이상 유효하지 않다. |

**로컬 dev-seed (`db/dev-seed/V900__dev_seed.sql` — 로컬 profile만 적용)**

| login_id | password | role | 학교 / 학년 |
|---|---|---|---|
| `admin` | `admin1234` (BCrypt) | ADMIN | — |
| `student` | `admin1234` (BCrypt) | STUDENT | 현대고등학교 / 2학년 + 더미 시험 4건/대화 1건 |

회원가입 없이 바로 로그인해서 테스트할 수 있다. 운영(prd) profile은 `admin-f2r` 한 계정만 존재.

---

### 5.2 학생 대시보드
```
GET /stdt_dashboard   → 학생 대시보드
  - 내 대화 목록 (conversations)
  - 검증 대기 시험지 (PENDING_REVIEW + EXAM_GRADED인 sources)
```
대시보드의 **[+] 새 대화** 클릭 → `POST /api/conversations`로 새 대화 세션 생성 후 `GET /conversation_dashboard.html?id={conversationId}`로 이동한다.
기존 대화 목록 클릭 → `GET /conversation_dashboard.html?id={conversationId}`로 이동한다.

> `/api/conversations`는 학생형 대화 생성 API다. TUTOR는 생성 403이며, 강사 개인 기록은 `/api/tutor/conversations`를 사용한다.

---

### 5.3 자료 업로드 + LLM 대화

> 모든 API는 JWT 쿠키 인증 필요. **userId/studentId는 쿼리·바디에 받지 않는다** — principal에서 자동 결정. ADMIN은 `?targetUserId=` / `?targetStudentId=`, TUTOR는 APPROVED 담당 학생 target만 허용한다 (§5.1).

```
POST /api/conversations[?targetStudentId=]   → 새 대화 세션 생성
POST /api/conversations/{id}/sources         → 묶음 파일 첨부 + sources INSERT (multipart, contentKind/메타 동봉)
                                                 form: targetUserId(ADMIN 임퍼소네이트 전용)

GET  /api/conversations[?targetStudentId=]   → 내 대화 목록
GET  /api/conversations/{id}                  → 학생형 대화 상세 (메시지 + 첨부 파일). 학생 소유 id만 허용.
POST /api/conversations/{id}/messages[?targetUserId=]  → 학생형 메시지 전송 → Claude API → 응답 저장
GET  /api/conversations/{id}/weakness         → radar용 카테고리별 정답률 (service에서 ownership 가드)

GET  /api/sources/pending-review[?targetUserId=]    → 학생 대시보드 "검증 대기" 카드 목록
GET  /api/sources/{sourceId}/exam-review            → 검증 페이지 데이터 (service에서 ownership 가드)
POST /api/sources/{sourceId}/exam-confirm[?targetUserId=] → 학생 확정 (service에서 ownership 가드)
GET  /api/sources/{sourceId}/file?page=N            → 라이트박스 미리보기 이미지 (controller에서 ownership 가드)
DELETE /api/sources/{sourceId}                       → 자료 영구 삭제 (§5.3.1 참고)

GET  /api/students/{studentId}/score-timeline       → 성적 시계열. 학생이 {studentId}≠본인이면 403.
GET  /api/users/students/me[?targetUserId=]         → 본인 프로필 조회

GET  /api/admin/students                             → ADMIN 전용: 학생 목록 + 활동 요약
```

학생형 legacy `/conversation/*` 화면과 `/api/conversations/{id}/...` API는 tutor-owned id를 403으로 닫는다. TUTOR는 APPROVED 담당 학생의 student-owned 대화를 `targetStudentId`/read guard로 읽을 수 있지만, `POST /api/conversations` 생성과 PATCH/DELETE 관리는 금지된다.

#### 5.3.0 강사 개인 대화 기록

```
GET    /tutor/conversation_dashboard       → tutor/tutor_conversation_dashboard 렌더
GET    /tutor/conversations/{id}           → /tutor/conversation_dashboard?id={id} redirect

POST   /api/tutor/conversations            → 강사 소유 기록 생성
GET    /api/tutor/conversations            → 내 강사 기록 목록
GET    /api/tutor/conversations/{id}        → 상세(student=null, sources=[], lesson fields null)
PATCH  /api/tutor/conversations/{id}        → 기록명 변경
DELETE /api/tutor/conversations/{id}        → 기록 삭제
POST   /api/tutor/conversations/{id}/messages → 메시지 전송 → Claude API → 응답 저장
```

소유권은 `conversations.tutor_user_id`로 판단한다. `TutorConversationController`가 CRUD/message API를, `TutorConversationPageController`가 화면/redirect를 담당한다. 학생 소유 id, 다른 강사의 id, ADMIN은 `/api/tutor/conversations/**`에서 모두 403이다. 화면은 목록 불러오기, 새 기록 생성, 열기, 이름 변경, 삭제, 메시지 전송을 제공한다.

#### 5.3.1 자료 삭제 (cascade)

`DELETE /api/sources/{sourceId}` — 본인 또는 ADMIN 임퍼소네이트만 허용 (`SourceService.delete`).

cascade 순서:
1. `conversation_sources` 매핑 제거 — 이 source가 첨부됐던 모든 대화에서 해제
2. 시험지(`source.exam ≠ null`)인 경우만:
   - `student_scores` (source_id 기반 정확) 제거
   - `student_answers` ((student_id, exam_id) 기반) 제거
3. `sources` row 삭제
4. storage 파일 제거 (`FileStorage.delete` — local/S3 양쪽 구현, best-effort)

`exams` 마스터 / `questions` / `passages`는 다른 학생이 공유할 수 있으므로 **보존**. 프론트는 묶음 카드의 ✕ 버튼 → confirm dialog → 묶음의 각 source_id에 DELETE 발사 → radar/timeline 자동 갱신.

**화면 엔드포인트:**
```
GET /conversation_chat?id={conversationId}       → AI Chat 화면
GET /conversation_dashboard.html?id={conversationId}  → 대화별 대시보드
GET /conversation_materials.html?id={conversationId}  → 첨부 자료 화면
GET /conversation_report.html?id={conversationId}     → 리포트 화면 (placeholder)
```
화면 HTML은 모두 Thymeleaf template으로 렌더링한다. 기존 `.html` URL도 `WebMvcConfig`에서 view name으로 매핑해 직접 정적 파일 서빙에 의존하지 않는다.
AI Chat 화면(`/conversation/chat`, `/conversation/chat.html`)과 대시보드 사이드바의 "AI Chat" 메뉴는 ADMIN/TUTOR 전용이다. 학생은 자료 업로드·리포트·오답노트 화면은 계속 사용할 수 있지만, 직접 AI Chat URL로 접근하면 `/stdt_dashboard`로 리다이렉트된다.

**LLM 컨텍스트 구성:**
```
Claude API 호출 시 전달하는 내용:
  1. conversation_sources에 연결된 파일들 (이미지: base64, PDF: 텍스트 추출)
  2. conversation_messages 전체 (대화 히스토리)
  3. 새 메시지

→ 해당 대화에 첨부된 파일 스코프 안에서만 LLM이 답변
→ 기존 대화 재입장 시 히스토리 + 파일 그대로 이어서 사용
```

---

### 5.4 ⭐ 오답노트 (Conversation Review) — `/conversation/review`

대화별 오답노트 페이지. 그 대화에 첨부된 시험지(들)에서 학생이 틀린 문제를 시험 단위로 묶어 보여준다.
[radar(§5.3 weakness)](#53-자료-업로드--llm-대화)와 짝을 이룬다 — radar는 "어느 카테고리가 약점인지" 한눈에, 본 페이지는 "어떤 문제를 어떻게 틀렸는지" 깊게.

> **📍 현재 구현 상태**
>
> | 단계 | 구현 상태 |
> |---|:-:|
> | 백엔드 — `WrongAnswerService` + `GET /api/conversations/{id}/wrong-answers` + verifyOwnsConversation | ✅ |
> | 프론트 — `/conversation/review` 페이지 + 시험별 그룹 + 카테고리 필터 | ✅ |
> | 사이드바 메뉴 통합 — 기존 4개 conversation_* 페이지에 "오답노트" 메뉴 추가 | ✅ |
> | Admin 임퍼소네이트 — `?asAdmin=1` query 전파 + service-layer ADMIN bypass | ✅ |

**진입점**
- 학생 본인: `/conversation/dashboard?id=...` 등 conversation 내부 페이지 사이드바의 "오답노트" 클릭
- ADMIN 임퍼소네이트: `/conversation/review?id=...&asAdmin=1` (학생 대화에 진입한 상태로 같은 메뉴 사용)

**데이터 흐름**
```
1) URL ?id={conversationId} → ConversationController.detail로 사이드바/학생 정보 채움
2) GET /api/conversations/{id}/wrong-answers
   - service: verifyOwnsConversation → conversation_sources에서 exam 연결된 source의 exam_ids 추림
   - student_answers JOIN questions(JOIN category) WHERE student_id=, exam_id IN (...), is_correct=false ORDER BY exam_id, order_num
   - 시험별 그룹핑 + (exam.display_name / 시험별 총 답안 수 countByStudentAndExams) 매핑
3) 응답: { exams: [{ examId, examDisplayName, wrongCount, totalCount, questions: [{...}] }] }
4) 프론트: 카테고리 칩 필터 — 클릭 시 해당 카테고리 문제만 노출 (서버 재호출 없이 캐시된 결과 필터링)
```

**LLM 호출 없음.** 기존 `student_answers` / `questions` / `question_categories` JOIN만으로 충분 (신규 마이그레이션 X).

**후속 단계 연결**
- Admin/TUTOR가 오답을 보고 학생에게 학습자료(PDF)를 부여하는 흐름은 §5.7에서 처리한다.
- docx 업로드 → 서비스 내 자동 문제 출제/풀이는 §7(확장 계획) 참고.

---

> 진단 / 이메일 / 숙제 풀이는 **후속 단계로 미룸**. 현재는 §5.0 시험지 업로드/분석/검증, §5.4 오답노트, §5.5 Tutor Academy/Lesson Builder, §5.6 학생 수업 검색·자동 신청, §5.7 학습자료 부여·풀이 재업로드를 구현한다. 결제/구독은 §5.6의 후속 범위다.

---


### 5.5 ✅ Tutor Academy + Lesson Builder — `/tutor/*`, `/academies`, `/academies/{slug}`

강사는 학생 영역과 분리된 화면에서 회원가입하고, 본인 Academy를 만든 뒤 수업 상품을 등록한다.

> **📍 현재 구현 상태**
>
> | 단계 | 구현 상태 |
> |---|:-:|
> | 강사 회원가입 (`POST /api/users/tutors`) | ✅ 구현됨 |
> | TUTOR 로그인 후 `/tutor/academy` 이동 | ✅ 구현됨 |
> | Academy 생성/수정/삭제 — 공개주소(handle) 설정/수정, 로고 선택(미입력 시 기본 로고), 커버 선택, 과목/대상/지역 드롭다운/소개 입력. 삭제는 수강생 없을 때만 가능 | ✅ 구현됨 |
> | 공개 Academy 목록(`/academies`) — 과목/대상/지역 필터 + 카드 목록 | ✅ 구현됨 |
> | 공개 Academy 페이지(`/academies/{slug}`) | ✅ 구현됨 |
> | 수업 상품 전용 편집기 — 다중 탭 draft/명시적 미리보기/학교·학년·가격 입력/원자적 일괄 저장 | ✅ 구현됨 |
> | LMS 강좌관리 — owner handle 기준 실제 LessonProduct 목록·soft-delete(Stage 2a) | ✅ 구현됨 |
> | 공개 Academy에 PUBLISHED 수업 카드 노출 | ✅ 구현됨 |
> | 학생 수업 검색/자동 신청/취소 | ✅ 구현됨 |
> | 결제/구독 | 🚧 후속 단계 |

**강사 가입/진입 흐름**

1. `/register?role=tutor`에서 강사 탭이 선택된 상태로 가입한다.
2. 프론트는 가입 성공 후 `/api/auth/login`을 호출해 자동 로그인한다.
3. `Role.TUTOR`는 `/tutor/academy`로 이동한다. 아이디로 강사 가입 시 학원 이름을 함께 제출하면 비공개 학원과 장부 사업체가 만들어지고, 화면은 `/mcp/connections`에서 Claude 연결을 안내한다. **운영(google-accounts 프로필)은 아이디 가입이 막혀 Google 가입만 쓰므로**, Google 가입에서 「원장(teacher)」으로 학원 이름과 **의뢰 자료 저장·이용 동의(이용약관 제8조의2, 필수, notice_version 2026-12-02)**를 내면 같은 방식으로 비공개 학원·장부 사업체를 만들고 `/mcp/connections`로 보낸다(2026-12-01).
4. Academy가 없으면 생성 CTA를 보여주고, `/builder`에서 생성한다. 기존 Academy가 있으면 `/tutor/academy`의 `Academy 수정`은 `/builder`로 이동한다. `/builder` 진입 시 서버가 JWT principal과 `TUTOR` role을 확인하며, 비로그인 또는 비강사 사용자는 Builder를 렌더하지 않고 랜딩(`/`)으로 리다이렉트한다. 정상 TUTOR의 `/builder`는 기존 Academy 이름/slug/handle/공개 경로를 Thymeleaf SSR 모델로 채우고 canvas에 iframe 없이 공개 페이지 모양 DOM을 직접 렌더한다(주소바 표시는 실제 `{handle|slug}.feel2real.co.kr`). Builder의 섹션 표시 토글은 hero를 항상 ON으로 고정한다. 기존 Academy의 데이터 섹션(`sec-intro`, `sec-principal`, `sec-lessons`, `sec-social`)은 `PUT /api/tutor/academy/page-settings`로 `pageSettings.sectionVisibility`만 갱신한 뒤 Builder preview DOM을 즉시 재렌더하고 클릭한 섹션 위치로 스크롤한다. `sec-reviews`, `sec-curriculum`, `sec-effect`, `sec-digitaltwin`, `sec-market`, `sec-payment`는 저장된 legacy 값과 무관하게 항상 OFF이며 클릭/토글·Builder/public 렌더·레이아웃 목록에서 제외한다. Builder 진입만으로 write하지 않고 다음 정상 저장/발행 payload에서 6개 값을 명시적 `false`로 정규화한다. 신규 발행 전 Academy는 같은 토글 값을 sessionStorage pending payload에 반영하고 최초 발행 POST에 포함한다. 레이아웃 탭은 블록 탭에서 ON인 섹션만 보여주고, hero LOCK/index 0을 제외한 섹션을 up/down 버튼으로 재정렬해 `pageSettings.sectionOrder` full order로 저장한다. OFF 섹션은 화면에서 제외되지만 기존 full order slot은 유지해 다시 ON이 되면 같은 위치로 복귀한다. Builder의 텍스트 편집은 section-scoped UX다. 텍스트 target은 최초 `contenteditable="false"`이며, 섹션/field 클릭 시 해당 섹션만 편집 모드가 되고 `block-controls` 형태의 top-right 컨트롤(`적용`, `삭제`)이 섹션 outline 우측 상단에 표시된다. `적용`은 `applySectionTextChanges`로 text-only 변경을 반영하며, `삭제`는 좌측 섹션 토글과 동일하게 sectionVisibility를 OFF로 저장한다(hero 제외). blur는 더 이상 저장/커밋하지 않는다. Enter는 단일행 field에서 suppress되고, multiline field는 `intro`, `introMotto`, `introBodySecondary`만 허용한다. 공개/Builder multiline 렌더는 `academy-multiline-text`/`builder-multiline-text` taxonomy를 사용한다. 신규 발행 전에는 pending payload/sessionStorage에 반영해 최초 POST에 포함하고, 랜딩 월 수강료는 `pageSettings.builderDraft.monthlyTuition`으로 넘겨 히어로 월 수강료 지표에 표시한다. 히어로는 학원명 → 대표 수업 → 대표 교재 → 소개/대상·과목/지표 순으로 렌더하며 지역 eyebrow와 `00 전문` 강조 줄은 표시하지 않는다. 대표 수업은 등록 목록과 자동 동기화하지 않고 Builder에서 고른 최대 4개의 lesson ID만 `builderDraft.featuredLessonIds`에 저장해 공개한다. 히어로 지표 3개(`monthlyTuition`, `scoreImprovement`, `operationYears`)는 Builder에서 클릭 편집해 `builderDraft`로 저장한다. 공개 주소(handle)는 브라우저 URL 영역 클릭으로 수정하고 기존 handle 검증/중복 확인을 거쳐 저장한다. Footer는 `sectionOrder`/`sectionVisibility` 밖 fixed page chrome이다. Footer 또는 특정 값 텍스트를 클릭하면 raw 7개 값만 다른 섹션과 같은 field-scoped `contenteditable` 상태가 되고 footer/값에 노란색 outline, 우상단 Apply 컨트롤이 표시된다. 별도 form/modal은 열지 않는다. 단일행 값은 Enter를 막고 주소만 줄바꿈을 허용하며 Escape는 현재 값만 snapshot raw로 되돌린다. Apply 성공 뒤에만 preview를 갱신하며 validation/PUT/storage 실패 시 draft를 유지한다. Dirty footer에서 section/GNB/canvas 밖을 클릭하면 저장을 즉시 시작하면서 원래 클릭 흐름은 계속하고, saving 중 추가 interaction만 막는다. 신규 Academy는 `pendingAcademyPublish.pageSettings.businessInfo`를 권위 snapshot으로 저장하고 preview cache는 이 값을 우선 merge한다. FTC link는 사업자등록번호 숫자 10자리에서 자동 파생한다. 공개 홈과 해당 Academy 블로그 목록/상세가 같은 footer 값을 사용하며 blank는 숨기지 않고 masked fallback한다. 기존 Academy는 텍스트 적용 후 dirty 상태로 표시한 뒤 상단 `발행`으로 기존 subjectIds/targetGroups/regions/pageSettings와 `pageSettings.builderDraft`를 보존한 `PUT /api/tutor/academy` JSON 저장을 수행한다. 이 UX 변경으로 새 API endpoint/request/response는 추가하지 않는다. 랜딩의 주력 과목은 복수 선택 가능하며 복수 `subjectIds`로 최초 발행 payload에 들어간다. 분류/지역·이미지 등 상세 편집은 builder 상단 `데이터 편집(임시)`를 통해 `/tutor/academy/setup`으로 진입한다. 외부 연동(`sec-social`)은 네이버 블로그 URL과 네이버 지도 URL을 각각 하나씩 Builder 내부 모달에서 등록한다. 저장 성공 후 `/tutor/academy`로 돌아와 수업 상품 생성 버튼을 노출한다. 공개/Builder 페이지의 `sec-lessons`는 등록 수업상품을 편집기와 동일한 색상·타이포의 둥근 연결형 탭으로 노출한다. 초기에는 탭만 보이고, 선택하면 편집기 프리뷰 본문이 즉시 열린다. 열린 상태에서 다른 탭은 내용만 교체하며 같은 탭을 다시 선택하면 즉시 닫힌다. 이 프리뷰에는 신청 CTA를 포함하지 않는다. 수업 상품은 Academy 대상학생과 동일한 `TargetGroup` enum 단일값을 갖고, 기존 수업은 V927에서 `HIGH`로 backfill한다. 커리큘럼은 추후 curriculum 테이블과 academy/lesson 연결 모델이 확정되면 재도입한다.
5. Academy 화면의 수업 상품 생성 버튼과 Builder의 수업 관리 버튼은 모두 `/tutor/academy/lessons/editor`로 이동하며 기존 목록에 신규 draft를 자동 추가하지 않는다. 수업 상세의 수정은 `/tutor/academy/lessons/editor?lessonId={id}`로 이동한다. 편집기 진입 시 서버가 JWT principal과 `TUTOR` role을 확인하며, 비로그인·학생·ADMIN은 편집기를 렌더하지 않고 랜딩(`/`)으로 리다이렉트한다(`/builder`와 동일 규칙). 기존 Academy/수업 상세의 카드 이동, 삭제, 신청/수강생, 커뮤니티 진입은 유지하며 인라인 수업 편집 modal은 사용하지 않는다.
6. 랜딩에서 `/builder`로 이월된 발행 폼은 Builder "발행" 시 `POST /api/tutor/academy`를 **multipart**로 호출한다. `academy` part에는 JSON payload를 담고, 발행 전 업로드한 로고가 있으면 `logo` part에 함께 보낸다. 로고 없는 JSON 생성도 같은 경로/서비스에서 계속 지원한다. 동일 필수값을 보내며 로고는 서버 기본 로고로 채운다. 랜딩은 handle을 받지 않으므로 서버가 `academy-{userId 해시}` 임시 공개주소를 자동 부여하고, 강사는 `/tutor/academy/setup`에서 이후 수정한다.

7. 발행된 공개 페이지(`/academies/{slug}`) 우상단 `상담 신청`은 방문자에게만 보이며(소유 강사에게는 `학원 설정으로`), 클릭하면 랜딩 `문의하기`와 같은 형태의 연락 모달을 연다. 옵션은 해당 학원의 `pageSettings.businessInfo` 중 **강사가 실제로 입력한** `phone`/`email`만이며 각각 `tel:`/`mailto:` 링크가 된다(전화 먼저). footer의 마스킹 dummy(`000-0000-0000`, `academy@example.com`)는 링크로 쓰지 않는다. 둘 다 blank면 모달 대신 기존 데모 안내(`상담 신청 기능은 준비 중입니다.`)를 유지한다 — 상담 접수 저장 백엔드는 아직 없다. 별도 입력 필드/API를 추가하지 않고 Builder footer 사업자 정보 편집을 그대로 재사용한다.

8. 강사는 이 연락처를 `/builder` preview의 `상담 신청` 버튼을 눌러 편집한다. Builder에서 이 버튼은 방문자 모달 대신 `상담 연락처 수정` 모달(전화 1개 + 이메일 local·도메인 select, 마지막 항목 `직접입력`)을 열고, 저장은 footer 사업자 정보와 같은 `pageSettings.businessInfo`(기존 Academy=`PUT /api/tutor/academy/page-settings`, 발행 전=`pendingAcademyPublish`)로 나가므로 **편집 결과가 footer에도 그대로 반영된다**. 전화는 입력 중 자동 포맷하고(서울 `02`=2-3-4/2-4-4, 그 외=3-3-4/3-4-4) 저장 시 `0` 시작 9~11자리만 통과하며, 같은 검증을 footer 인라인 편집도 공유한다. → [academy-builder-page.md](academy-builder-page.md)

**수업상품 전용 편집기 흐름**

1. 편집기는 `GET /api/tutor/academy/me`로 `HIDDEN`을 제외한 모든 수업을 불러온다. Academy가 없어서 `204`이면 `/builder`로 이동한다.
2. `?new=true`는 신규 draft를 마지막 탭으로 추가해 활성화하고, `?lessonId={id}`는 해당 기존 수업을 활성화한다. 선택 ID가 없으면 오류를 표시하며, 수업이 하나도 없으면 신규 draft 하나를 만든다.
3. 편집기는 기존 공개 문구 입력에 학교·학년 자유문구와 가격 amount/unit을 추가한다. 학교·학년은 blank→null이다. 가격 UI의 유효 조합은 `null/null`, `positive/MONTH|COURSE`, `null/NEGOTIABLE`이며 신규 또는 가격을 바꾼 기존 수업은 그 밖의 조합을 네트워크 호출 전에 막는다. 다만 서버에 이미 저장된 `positive/null` 레거시는 로드만으로 dirty가 되지 않고 학교·학년 또는 비가격 필드만 바꿀 때 그대로 round-trip한다. 수업 유형·수강 대상·공개 상태·정원·일정은 폼에 없으며 `status`만 서버가 `PUBLISHED`로 정규화한다.
4. 각 탭은 `serverSnapshot`, 입력 중인 `draft`, 화면에 그려지는 `appliedPreview`를 따로 보관한다. 탭 전환 전에 현재 form을 draft에 캡처하므로 한 화면의 form만 사용해도 탭별 입력이 유지된다.
5. 입력은 즉시 미리보기에 반영된다. 타이핑할 때마다 `draft`를 `appliedPreview`로 옮겨 우측 미리보기와 탭 문구가 함께 갱신되며, 별도의 `미리보기 반영` 단계는 없다. 배경 스타일은 학원 공통이라 한 번 바꾸면 모든 수업의 draft와 미리보기에 같은 값이 적용된다.
6. 마지막 저장은 적용 여부와 무관하게 draft를 기준으로 `PUT /api/tutor/academy/lessons/collection`을 한 번 호출한다. 모든 신규 draft와 서버 snapshot이 달라진 기존 수업만 보내며, 빠진 기존 수업은 변경하지 않는다.
7. 성공하면 반환된 ID/revision/작성 상태로 `serverSnapshot`만 갱신한다. 미리보기는 이미 입력과 같은 상태이므로 별도 갱신이 필요 없다.
8. `LESSON_AUTHORING_STALE`이면 최신 Academy를 다시 읽어 기존 수업의 server snapshot/revision만 rebase한다. 로컬 draft와 applied preview는 유지되며 사용자가 탭별 차이를 검토한 뒤 재저장한다. 숨김/삭제된 대상 또는 최신 조회 실패도 로컬 입력을 지우지 않는다. 다른 검증/409/네트워크 실패도 전체 편집 상태를 유지한다.
9. 탭은 native button으로 렌더하고 활성 탭에 `aria-current`를 둔다. 추가 버튼은 항상 마지막이며 개수 제한은 없다. 추가 버튼도 다른 탭과 같은 `small`(안내) + `strong`(제목) 2줄 구조를 쓴다(`새 수업` / `+ 추가하기`). AI 작성 도움은 실제 `disabled`/`aria-disabled` 상태이고, 샘플·미디어·JSON 편집 기능은 제공하지 않는다.
10. `수업 삭제`는 현재 선택한 수업을 지운다. 확인창을 거친 뒤, 기존 수업은 `DELETE /api/tutor/academy/lessons/{lessonId}`로 숨김 처리하고 저장 전 신규 draft는 탭만 없앤다. 승인된 신청/수강생이 있어 서버가 `409`를 주면 삭제하지 않고 안내만 표시한다. 마지막 하나를 지우면 빈 신규 draft를 자동으로 만든다.
11. 단일행 입력에서 Enter는 폼을 암묵적으로 제출하지 않는다. `textarea`는 줄바꿈을 유지하고, 버튼은 사용자가 의도적으로 활성화한 경우이므로 그대로 통과한다. 저장은 항상 명시적인 `수업상품 저장` 활성화로만 일어난다.

**LMS 강좌관리 Stage 2a 흐름**

1. owner TUTOR가 `/lms/{handle}/manage`에 진입하면 SSR owner guard 이후 `GET /api/tutor/lms/{handle}/lessons`를 호출한다. API도 handle owner를 다시 검증한다.
2. 강좌관리 탭은 DRAFT/PUBLISHED 실제 row를 생성시각/ID 순으로 표시한다. 컬럼은 `학교·학년·강좌명·가격·소개·관리`이며 null 학교·학년/가격은 안전한 `-`로 표시한다. contentEditable과 인라인 저장은 없다.
3. `+ 강좌 등록`은 기존 `/tutor/academy/lessons/editor`로 이동한다. 수정도 전용 편집기에서만 수행한다.
4. 삭제는 기존 hide API를 호출한다. `204`일 때만 row/count를 갱신하고 `409` 또는 다른 실패는 현재 row/count를 유지한다.
5. 이 live read/delete 흐름은 `LmsState`, cart count, review state, sessionStorage, `LMS_MOCK.courses`를 읽거나 변경하지 않는다. 후기 탭과 다른 LMS 화면은 기존 `LmsData.listCourses()` MOCK semantics를 유지한다.

**Academy 생성 필수값**

- 로고 이미지: 선택. 업로드하면 서버에서 안전하게 JPEG로 재인코딩 후 저장하고, 미입력/null이면 서버가 기본 JPEG 로고를 기존 FileStorage 경로로 저장한다.
- 커버 이미지: 선택.
- 공개주소(handle): setup에서는 필수. 3~30자 소문자/숫자/하이픈, 예약어/중복 차단. 랜딩 JSON 생성처럼 비워진 생성 요청은 서버가 임시 handle을 자동 부여한다.
- 이름, 소개(1000자 이하), 과목 1개 이상, 대상 1개 이상, 지역 1~3개.
- 지역은 SSR에서 시/구 드롭다운으로 입력한다. 구/군을 선택하지 않으면 `ALL`로 저장해 “전 지역”을 표현한다.

**수업 상품 생성 필수값**

- 수업명, 구독형/단기형, 가격 단위/표시 문구, 정원, 일정 유형/표시 문구.
- `price_unit=NEGOTIABLE`이면 `price_amount` 생략 가능. 그 외에는 1원 이상 필요.
- `schedule_type=WEEKLY`이면 `weekly_count`와 요일 1개 이상 필요.
- `schedule_type=PERIOD`이면 날짜 범위 또는 기간(주/개월) 중 하나가 필요.

**보안/노출 정책**

- `GET /api/academies`, `GET /api/academies/**`, `/academies`, `/academies/{slug}`는 public. 단 `PUBLISHED` Academy만 조회된다.
- `/api/tutor/**`는 `ROLE_TUTOR` 필요. 서비스에서 `verifyOwnsAcademy`로 소유자도 확인한다.
- public DTO는 `logoUrl`/`coverUrl`만 제공하고 storage key는 노출하지 않는다.
- TUTOR 본인 Academy 삭제는 승인된 신청/수강생이 없는 경우에만 허용한다. 삭제 성공 시 같은 강사는 새 Academy를 다시 만들 수 있다.

**서브도메인 스코핑 (`{handle}.feel2real.co.kr`)**

서브도메인은 **그 학원의 홈페이지 하나만** 담당한다. 공통 경로 앞에 학원 식별자가 붙어서는 안 된다.

| 요청 | 처리 |
|---|---|
| `{handle}.base/` (root) | 학원 공개 페이지 렌더 (`/subdomain-home` forward) |
| `{handle}.base/home`, `/academies`, `/community` 등 공통 경로 | apex 동일 path로 **301** (query 보존) |
| `{handle}.base/api/**`, `/css/**`, `/js/**`, `/img/**`, `/favicon.*`, `/robots.txt` | **통과** — 학원 페이지가 같은 호스트에서 로드하므로 리다이렉트하면 깨진다 |
| apex(`feel2real.co.kr`) 모든 경로 | 필터 미관여 — 기존 랜딩/홈 그대로 |

- 진입 경로는 `/academies`(학원찾기)에서 학원 클릭 → `AcademyPathRedirectInterceptor`가 `{handle}.base/`로 301.
- base-domain 미설정(local/test)이면 위 전부 **no-op**.
- 구현: `SubdomainAcademyFilter`.

**공개 Academy 목록 흐름**

1. 학생 또는 비로그인 사용자가 `/academies`에 진입한다.
2. 프론트는 `GET /api/academies`를 호출해 공개 Academy 카드 목록을 표시한다.
3. 사용자는 `subjectId`, `targetGroup`, `city`, `district`로 필터링할 수 있다.
4. 카드의 "Academy 보기"를 누르면 `/academies/{slug}` 상세 페이지로 이동한다.

**학원 홈페이지 방문 통계 흐름**

1. 공개 Academy 렌더 후 비소유자·비Admin 브라우저는 `POST /api/academies/{slug}/visits`를 호출한다.
2. 서버는 `Asia/Seoul` 날짜와 HTTP 세션을 기준으로 같은 학원의 당일 첫 호출만 일별 counter에 반영한다.
3. 공개 페이지는 응답의 오늘·누적 횟수와 최근 7일(0건 날짜 포함)을 본문 흐름과 분리된 좌측 플로팅 카운터·선형 그래프로 표시한다. 화면이 좁으면 본문을 가리지 않도록 하단 축약형 카운터로 전환한다.
4. 소유 강사와 Admin은 `GET`으로 조회만 해 운영 확인이 방문 수를 부풀리지 않는다.
5. `/admin/academies`는 숨김을 포함한 모든 Academy의 동일 통계를 카드별로 표시한다.

표시 숫자는 영구 고유 사람 수가 아니라 **세션 기준 방문 횟수**다. 원시 IP나 브라우저 식별자는 저장하지
않으며 GA4는 별도로 유입 채널·행동 퍼널 분석을 담당한다.


**Academy 블로그 포스트 모아보기 흐름 (`/academy-posts`)**

1. 비로그인/로그인 사용자가 `/academy-posts`에 진입한다.
2. 프론트는 `GET /api/academy-posts?keyword=&sort=latest|recommended`를 호출한다.
3. 서버는 `PUBLISHED && is_visible=true` 글 중 Academy도 `PUBLISHED && visible=true`인 글만 반환한다.
4. 최신순은 `published_at DESC`, 추천순은 최근 `app.academy-blog.recommendation-window-days`일 좋아요 수 DESC 후 최신순으로 정렬한다.
5. 글 카드를 누르면 기존 상세 URL `/academies/{academySlug}/posts/{postSlug}`로 이동한다.
6. 로그인 사용자는 목록/상세에서 `POST /api/academy-posts/{postId}/like`로 추천을 토글한다. 비로그인 사용자는 추천 클릭 시 로그인으로 유도한다.
7. 추천은 `academy_blog_post_likes`에 사용자별 1회 저장하고 다시 누르면 row를 삭제한다. 추천 가능 기간은 글 발행 후 `app.academy-blog.like-allowed-days`일(기본 30일)이며 운영 환경 설정으로 변경 가능하다.


### 5.6 ✅ 학생 수업 검색 + 자동 신청 — `/lessons`, `/api/lesson-applications`

학생이 공개 Academy의 수업 상품을 검색하고 신청한다. 신청은 강사 승인 없이 정원 검증 후 즉시 승인되며, 신청 시 학습 대화(conversation)가 연결된다 (기존 대화 선택 or 자동 생성). TUTOR의 학생 자료 접근 권한은 `lesson_applications.status=APPROVED` 기반으로 판정한다 (V9 이후).

> **📍 현재 구현 상태**
>
> | 영역 | 구현 상태 |
> |---|:-:|
> | 학생용 수업 검색 페이지(`/lessons`) | ✅ |
> | 공개 검색 API(`/api/lessons/search`) | ✅ |
> | Academy 공개 페이지 수업 신청 CTA | ✅ |
> | 학생 신청 생성 — 정원 여유 시 즉시 APPROVED | ✅ |
> | 신청 시 conversation 연결 (기존 선택 or 자동 생성) | ✅ |
> | 중복 신청 방지 | ✅ |
> | 학생 신청 목록/취소 | ✅ |
> | 취소 시 정원 반환 (conversation 연결 이력 유지) | ✅ |
> | TUTOR 권한 가드 — lesson_applications APPROVED 기반 (tutor_student_map 제거) | ✅ |
> | 강사용 수업별 신청자 목록 (`GET /api/tutor/lessons/{lessonId}/applications`) | ✅ |
> | 결제/구독/강사 승인/거절/채팅/알림/리뷰 | 🚧 후속 또는 제외 |

**신청 상태 머신**
```
CANCELED ─(재신청 + 정원 여유)─▶ APPROVED
APPROVED ─(학생 취소)──────────▶ CANCELED
```

**정원 정책**
- 검색/상세 UI는 `current_count >= max_capacity`이면 신청 버튼을 비활성화한다.
- 서버는 신청 요청 시 `lesson_products` row를 pessimistic lock으로 다시 검증한다.
- 정원이 가득 찬 직접 API 요청은 실패한다.

**권한 정책**
- `GET /api/lessons/search`는 public. 단 `PUBLISHED` Academy + `PUBLISHED` Lesson만 노출한다.
- `POST /api/lesson-applications`, `GET /api/lesson-applications/me`, `DELETE /api/lesson-applications/{id}`는 STUDENT만 사용한다.
- `GET /api/tutor/lesson-applications`는 TUTOR 본인 Academy/Lesson 신청만 조회한다.
- 강사가 전체 학생을 검색하거나 신청 전 학생 성적/오답/학습자료를 보는 기능은 없다.

**API 요약** (자세한 계약은 `docs/API.md` §11 참고)
```
GET    /api/lessons/search                                  공개 수업 검색
POST   /api/lesson-applications                             학생 수업 신청(즉시 승인 + conversation 연결)
GET    /api/lesson-applications/me                          내 신청 목록
DELETE /api/lesson-applications/{id}                        신청 취소
GET    /api/tutor/lesson-applications                       강사 본인 전체 신청/수강생 목록
GET    /api/tutor/lessons/{lessonId}/applications           강사용 수업별 신청자 목록
```

### 5.7 ⭐ 학습자료 부여 + 풀이 재업로드 (Phase 2)

Admin 또는 TUTOR가 학생에게 PDF 학습자료를 부여하고, 학생이 PDF를 다운받아 종이로 풀이한 결과를 사진/PDF로 재업로드하는 흐름.
오답노트(§5.4)에서 약점을 확인한 강사가 곧바로 보충 자료를 학생에게 줄 수 있게 한다.

> **📍 현재 구현 상태**
>
> | 영역 | 구현 상태 |
> |---|:-:|
> | DB 스키마 (V4 tutor_student_map / V5 learning_materials + answers) | ✅ |
> | DB 스키마 (V11 learning_material_feedbacks + HOMEWORK_FEEDBACK source_type) | ✅ |
> | LearningMaterialService (assign/list/download/complete/getAnswerFile/delete) + 10 unit tests | ✅ |
> | LearningMaterialService (addFeedback/getFeedbackFile/deleteFeedback) + 재제출 시 피드백 삭제 | ✅ PR2 |
> | LearningMaterialController 7개 endpoint (PR1) | ✅ |
> | LearningMaterialController 피드백 3개 endpoint (PR2) | ✅ PR2 |
> | UI — 학생: stdt_dashboard "받은 학습자료" 카드 + 풀이 업로드 모달 | ✅ |
> | UI — 강사/Admin: conversation_review에 [+ 학습자료 부여] 버튼 + 모달 + 부여 목록 | ✅ |
> | AuthenticatedUserResolver — verifyAdminOrTutor / verifyOwnsLearningMaterial / verifyOwnsConversation TUTOR 분기 | ✅ |
> | dev-seed V901 — 테스트 TUTOR 계정(`tutor`/`admin1234`) + 학생 매핑 | ✅ |
> | docx 업로드 → 자동 문제 출제 | 🚧 §7 후속 |

**권한 정책**
- **부여(assign)**: ADMIN 또는 TUTOR (TUTOR는 `lesson_applications.status=APPROVED` 담당 학생만 — V9 이후)
- **목록 조회**: 학생 본인 + ADMIN(임퍼소네이트) + TUTOR(APPROVED 담당 학생)
- **다운로드/미리보기**: 학생 본인 + ADMIN + APPROVED 담당 TUTOR
- **풀이 업로드(complete)**: 본인 학생 + ADMIN + APPROVED 담당 TUTOR (실용상 학생만 쓰지만 가드는 동일)
- **삭제**: ADMIN 또는 부여자 본인 (다른 TUTOR가 부여한 자료는 못 지움)

**파일 저장 방침**
- 문제 PDF: `FileStorage.saveRaw`로 raw 보관 → 학생이 그대로 PDF 다운로드 가능 (`file_type=UNKNOWN`).
- 학생 풀이 파일(이미지/PDF): 마찬가지로 raw 보관. 미리보기 Content-Type은 원본 확장자로 추론(PDF → `application/pdf`, JPG → `image/jpeg` 등).
- 둘 다 `content_kind=GENERAL`, `processing_status=COMPLETED`로 INSERT — LLM 분석 워크플로 우회 (분석 대상 아님).

**상태 머신** (`learning_materials.status`)
```
ASSIGNED ─(학생 complete 업로드)─▶ COMPLETED
            ▲
            └─(재업로드)── 같은 row 유지, learning_material_answers만 대치
```

**API 요약** (자세한 계약은 `docs/API.md` §12 참고)
```
POST   /api/conversations/{id}/learning-materials           부여 (multipart: file/title/description)
GET    /api/learning-materials                              내 학습자료 (?targetStudentId 임퍼소네이트)
GET    /api/conversations/{id}/learning-materials           대화별 부여 목록
GET    /api/learning-materials/{id}/download                문제 PDF 다운로드 (attachment)
GET    /api/learning-materials/{id}/view                    문제 PDF inline 미리보기
POST   /api/learning-materials/{id}/complete                풀이 결과 업로드 (multipart files[])
GET    /api/learning-materials/{id}/answers/{aid}/file      풀이 파일 미리보기 (inline)
PATCH  /api/learning-materials/{id}/reviewed                강사/Admin 확인 토글
POST   /api/learning-materials/{id}/feedback                피드백 PDF 업로드 (multipart files[], PDF만) ← PR2
GET    /api/learning-materials/{id}/feedback/{fid}/file     피드백 PDF inline 미리보기 ← PR2
DELETE /api/learning-materials/{id}/feedback/{fid}          피드백 1건 삭제 ← PR2
DELETE /api/learning-materials/{id}                         영구 삭제 (cascade: answers + feedbacks + problem source)
```

**테스트 강사 계정** (`db/dev-seed/V901`)
- `login_id = tutor` / `password = admin1234` (V900 student와 동일 BCrypt 해시)
- 시드 학생(`login_id=student`)과 자동 매핑되어 conversation/자료 접근 가능

### 5.8 ✅ 랜딩 고정 영상 관리 — `/admin/landing`, `/`

관리 대상은 임의 영상 목록이 아니라 의미와 표시 순서가 고정된 3슬롯이다.

1. `HERO_BACKGROUND` — 히어로 배경
2. `ACADEMY_SHORTS_DEMO` — 학원 홍보 쇼츠
3. `PARENT_REPORT_DEMO` — 학부모 리포트

**권한/화면**

- `/admin/landing`과 `/api/admin/landing/videos/**`는 `ROLE_ADMIN`만 접근한다.
- 관리자 화면은 각 슬롯의 상태, 미리보기, 권장 비율, 파일 메타데이터, 교체 버튼, 공개 토글을 제공한다.
- 삭제 버튼과 `DELETE` API는 없다. 운영은 **교체·숨김·복원**만 지원한다.
- 공개 `/`와 visible managed stream의 GET은 비로그인도 접근할 수 있다.

**SSR 상태 해석**

| DB 상태 | `/` 렌더 |
|---|---|
| row 없음 | 방어적으로 기존 번들 mp4 |
| `visible=true`, managed asset 없음 | 기존 번들 mp4 |
| `visible=true`, managed asset 있음 | `/api/landing/videos/{slot}/stream` |
| `visible=false` | asset 유무와 무관하게 `<video>/<source>` 미렌더, 레이아웃용 placeholder/overlay 유지 |

`LandingPageController`가 한 번의 SSR 요청에서 세 상태를 해석해
`heroVideo`, `academyShortsVideo`, `parentReportVideo` 모델을 `public/landing`에 주입한다.
row 없음만 번들 fallback이며 실제 DB 장애는 숨기지 않는다.

**영상 교체**

```text
ADMIN 파일 선택
  → PUT multipart(video)
  → 서버 원본 크기/ffprobe 길이·codec 검증
  → ffmpeg H.264/AAC MP4 정규화 + poster 생성
  → 정규화 MP4 재-probe + 실제 길이 hard gate/메타데이터 확정
  → 새 mp4/thumbnail FileStorage 저장
  → 해당 슬롯 PESSIMISTIC_WRITE lock + REQUIRES_NEW DB asset 원자 교환
  → commit 성공
  → 이전 mp4/thumbnail best-effort 정리
  → LandingVideoAdminResponse 반환
```

- 제한 기본값: 업로드 100MiB 초과 거부, 길이 `N/A`/non-finite/0초 이하/60초 이상 거부,
  정규화 MP4 실제 길이도 같은 규칙으로 재검증, 변환 mp4 30MiB 초과 거부, thumbnail 2MiB 초과 거부.
- 변환/저장/DB 교환이 실패하면 새 파일만 보상 삭제하고 기존 row/공개본을 유지한다.
- 교체 transaction은 최신 `visible` 값을 보존하므로 숨김 슬롯을 교체해도 자동 공개하지 않는다.
- 교체 뒤 URL은 고정이고 응답은 `Cache-Control: no-store`라 다음 `/` 요청부터 빌드 없이 새 영상이 보인다.

**숨김/복원**

```text
PATCH {"visible": false}
  → asset은 보존
  → 다음 / SSR에서 media element 미렌더
  → public managed stream 직접 접근도 404

PATCH {"visible": true}
  → managed asset이 있으면 기존 업로드 영상 복원
  → asset이 없으면 번들 mp4 복원
```

**전송/실패 경계**

- public/admin managed 영상과 ADMIN thumbnail은 `FileStorage.readSingleLimited`만 사용한다.
- 영상은 저장된 `size_bytes`와 실제 바이트가 같아야 한다. 초과·불일치·저장소 IO 실패는 `503`이며 key/절대경로를 응답·로그에 노출하지 않는다.
- 교체 cleanup과 읽기가 경합해 기존 key 읽기가 실패하면 최신 row의 key가 바뀐 경우에만 한 번 재시도한다. public은 최신 visible도 다시 검사한다.
- 기본 동시 전송 permit은 3개다. permit은 전체 바이트 읽기부터 response body 쓰기 완료까지 유지하며 추가 요청은 `503`.
- 1차 구현은 full-buffer `200` 응답이다. HTTP Range(`206`, `Content-Range`), progressive streaming/CDN, 변경 이력, orphan reconciliation은 후속 범위다.

**API 요약** (상세 계약은 `docs/API.md` §16)

```text
GET    /api/admin/landing/videos                    고정 3슬롯 목록
PUT    /api/admin/landing/videos/{slot}             영상 교체 (multipart: video)
PATCH  /api/admin/landing/videos/{slot}/visibility  공개/숨김 ({visible:boolean})
GET    /api/admin/landing/videos/{slot}/stream      ADMIN managed mp4 미리보기
GET    /api/admin/landing/videos/{slot}/thumbnail   ADMIN managed poster 미리보기
GET    /api/landing/videos/{slot}/stream            visible managed mp4 공개 전송
```

**V932 → V933 병합/배포 gate**

`landing_video_slots`는 V933이다. 선점된
`V932__relax_lesson_product_required_columns.sql`이 아래 동일 blob/checksum으로 `origin/main`에 먼저 병합돼야 한다.

```bash
git fetch origin
git cat-file -e origin/main:src/main/resources/db/migration/V932__relax_lesson_product_required_columns.sql
test "$(git rev-parse origin/main:src/main/resources/db/migration/V932__relax_lesson_product_required_columns.sql)" = "3c34eea5654ba3b9233ab4f85a317c9ee6bff8ec"
test "$(git show origin/main:src/main/resources/db/migration/V932__relax_lesson_product_required_columns.sql | shasum -a 256 | awk '{print $1}')" = "a2a699e872a802041b1881a996e08a216a90526576cec7b2b1f5179be0a27a5e"
```

하나라도 실패하면 V933 PR 병합·운영 배포를 중단한다. 공유 DB에 적용된 V932는 재번호하거나 수정하지 않는다.

---

> 기존 PRD의 이메일 / 숙제 제작 / 숙제 풀이 / Admin 대시보드 — **후속 단계로 미룸**. 진단은 §7 후속 단계에서 별도 다룸.

---


## 12. Lesson Community / Q&A MVP

Lesson community는 자유 커뮤니티가 아니라 lesson 운영과 Q&A 처리를 위한 수업 단위 공간이다.

- 공간: `lesson_products.lesson_id` 단위.
- 참여자: lesson 소유 TUTOR, 해당 lesson APPROVED STUDENT, ADMIN.
- 글 유형: `GENERAL`, `QNA`, `NOTICE`.
- Q&A 기본값은 비공개이며, 작성 학생이 `qnaPublic=true`로 수업 참여자 공개 전환 가능.
- 공지와 커스텀 탭 생성/수정/삭제는 lesson 소유 TUTOR/ADMIN만 가능하다. 기본 탭은 `전체글`, `일반글`, `Q&A`, `공지`이며 최신 공지 1건은 공지 탭을 제외한 모든 탭 상단에 고정된다. 커스텀 탭 삭제는 탭 하드 삭제 후 기존 글을 일반글로 이동한다.
- 글/댓글 수정은 작성자만 가능하다.
- 글/댓글 삭제는 물리 삭제가 아니라 `is_visible=false` 숨김 처리이며 작성자/lesson 소유 TUTOR/ADMIN이 가능하다.
- 첨부는 community 전용 첨부 테이블에 저장하며 conversation source/homework로 자동 편입하지 않는다. 숨김 댓글의 첨부는 직접 URL 접근도 차단한다.
- lesson 삭제 시 community 데이터는 보존하는 방향이며, 실제 물리 삭제 정책과 충돌하는 경우 삭제 차단 후 Admin 관리 페이지에서 후속 처리한다.
- Admin은 `/admin/lesson-communities`에서 lesson community 단위로 검색하고, 결과에서 해당 커뮤니티 상세로 이동해 운영 상태를 확인한다.


### Academy Builder 히어로 영상 편집 메모

- `/builder` 히어로/원장 영상 박스 클릭 → 학원 영상 보관함의 업로드 영상 또는 YouTube 링크 선택. 업로드 영상 ID는 `pageSettings.builderDraft.heroVideoId`/`principalVideoId`, YouTube는 기존 `heroYoutubeUrl`/`principalYoutubeUrl`에 저장하며 슬롯별로 한 소스만 활성화한다. 기존 Academy는 상단 발행의 Full `PUT /api/tutor/academy`, 신규 발행 전 Academy는 pending `POST /api/tutor/academy` payload에 포함한다. 공개/빌더 렌더는 업로드 ID를 공개 영상 목록의 stream URL로 해석해 `<video>`로, YouTube URL은 embed iframe으로 표시한다.
- `/builder`의 `sec-videos` 영상 관리 버튼은 발행된 Academy에서만 `/tutor/academy/videos`로 이동한다. 발행 전 client-only Academy에서는 `학원 홈페이지를 먼저 발행한 후 영상을 등록할 수 있습니다.` 안내를 표시하고 이동을 막는다.

### Academy 영상 서버 multipart 업로드 → 동기 정규화 → 공개

```text
TUTOR click
  → POST /api/tutor/academy/videos multipart(video)
  → Spring multipart가 원본을 디스크에 spool
  → 서버 ffprobe로 120초/코덱을 재검증
  → 요청 스레드에서 H.264/AAC MP4 + poster 생성
  → private S3에 정규화 영상/thumbnail 저장
  → READY + NORMALIZED video row 저장
  → UI 목록 새로고침 및 즉시 공개
```

- 브라우저는 S3 presigned URL을 받거나 S3에 직접 PUT하지 않는다. 업로드 CORS가 사용자 경로의
  선행 조건이 되지 않도록 same-origin application endpoint로 복원했다.
- 원본/변환 산출물은 각각 200MiB 이하, 길이는 120초 이하, 학원당 최대 30개다(직접 업로드 + 외부 링크 합산).
- 외부 링크 영상(`POST /api/tutor/academy/videos/link`)은 네이버·YouTube 등 URL 만 저장하고 파일을 서버로 복제하지 않는다. `academy_videos.source_kind='EXTERNAL_LINK'`, `external_url`/`external_provider`/`external_embed_url`. 삭제는 tombstone 없이 행 직접 삭제(자산 0). 내신 LIVE 연결은 직접 업로드와 동일 경로.
- 변환과 S3 저장은 DB 트랜잭션 밖에서 수행하고 마지막 READY row insert만 저장한다. DB 저장 실패 시
  이미 저장한 영상/thumbnail을 보상 삭제한다.
- 공개 stable GET/HEAD는 published Academy + READY만 허용한다. local은 bounded Range stream,
  production은 1시간 이하(기본 15분) signed S3 redirect다. 정규화본은 불변이라 응답/서명 모두
  `private, max-age`로 캐시 가능 — preload로 받은 앞부분을 첫 클릭 재생이 재사용한다.
- 삭제는 DELETING tombstone + cleanup outbox이며, 수업상품이 참조 중인 video는 먼저 참조를 해제한다.

운영·배포 gate는 [AWS_DEPLOYMENT.md](AWS_DEPLOYMENT.md), HTTP 상세 계약은 [API.md](API.md)를 따른다.
- `/builder` 브라우저 URL 영역 클릭 → 공개주소(handle) 입력 모달 → `중복확인` 버튼 및 적용 시 `GET /api/tutor/academy/handle-available`로 unique 여부 확인 → 기존 `POST/PUT /api/tutor/academy`의 `handle` 필드로 저장한다.
- `/builder` 외부 연동 섹션 → 네이버 블로그/네이버 지도 URL 입력 모달 → `pageSettings.blogUrl`/`pageSettings.naverMapUrl` 저장. 기존 Academy는 `PUT /api/tutor/academy/page-settings`, 신규 발행 전 Academy는 pending payload에 포함한다. 저장된 URL은 Builder preview와 공개 페이지에서 버튼만 노출하지 않고 블로그/지도 썸네일형 카드로 렌더한다. Builder preview의 카드/썸네일/하단 버튼 클릭은 실제 외부 이동이 아니라 URL 수정 모달을 연다.
- `/builder` 레이아웃 탭 → ON section list(hero 포함) → hero LOCK/index 0, 나머지는 up/down 버튼만 제공한다. 공개/Builder 렌더는 `pageSettings.sectionOrder` 순서로 섹션 stack을 만들고, null/missing legacy rows는 canonical default full order로 fallback한다. `sectionVisibility`는 렌더/레이아웃 탭 표시 여부만 결정하며 full order slot은 유지한다.


### Academy Builder 수업대상/지역 편집 메모

- `/builder` preview 안의 수업대상/과목 뱃지 row를 클릭하면 모달을 열어 기존 Academy 기본 데이터를 수정한다. 지역 텍스트는 히어로에서 표시하지 않는다. 기존 Academy는 `PUT /api/tutor/academy` JSON 저장을 재사용하고, 신규 발행 전 Academy는 sessionStorage pending payload의 `subjectIds`/`targetGroups`/`regions`에 반영해 최초 발행 요청에 포함한다. 상단 `미리보기`, 실행취소, 다시실행, 일반 저장은 실제 기능이 아니므로 노출하지 않는다. desktop/tablet/mobile canvas 폭 전환은 실제 동작으로 유지한다.

### Academy Builder 텍스트 편집 메모

- `/builder` preview 텍스트는 `contenteditable="false"`로 렌더한 뒤, 사용자가 섹션 또는 field를 클릭하면 해당 섹션만 편집 가능하게 전환한다. 섹션 우상단 컨트롤(`.block-controls.builder-section-controls`)은 `적용`/`삭제` 버튼만 제공한다. 우측 스타일 컨트롤러는 노출하지 않으며, `적용`은 섹션 내 text-only target만 저장 흐름에 반영하며, `삭제`는 좌측 섹션 토글과 동일한 sectionVisibility OFF 동작을 수행한다(hero 제외). blur/Enter-to-blur 저장은 사용하지 않는다.
- 단일행 field는 Enter를 막고, multiline field는 `intro`, `introBodySecondary`만 줄바꿈을 허용한다(`introMotto`는 sec-intro 재구성으로 렌더에서 빠졌다. → [academy-builder-page.md](academy-builder-page.md) §9). 줄바꿈 표시 class는 Builder `builder-multiline-text`, 공개 페이지 `academy-multiline-text`를 사용한다.
- 기존 Academy는 섹션 적용 후 상단 `발행` 버튼으로 기존 `PUT /api/tutor/academy` 저장을 수행하고, 신규 Academy는 pending/sessionStorage에 누적했다가 최초 `POST /api/tutor/academy`에 포함한다. endpoint/request/response 계약 변경은 없다.

## 12-1. 공개 BuildIt Wiki (`/wiki`)

누구나 들어오는 공개 위키/커뮤니티. `/problem-generator/wiki/`(로그인 전용 내신 제작 엔진)를 대체하지 않고 역할이 다르다. 2026년 9월 모의고사 중심으로 시작한다.

- **허브 `/wiki`**: 상단 학년 탭 `고3`/`고2`/`고1`(grade 3/2/1). 탭을 바꾸면 (a) 모의고사 원본(`GET /api/wiki/originals?grade=`), (b) 분석 자료(`GET /api/wiki/analysis-materials?grade=`), (c) 커뮤니티 3게시판 최신글 미리보기(`GET /api/open-community/posts?scope=wiki&boardType=`)를 다시 로드한다. SSR 모델 없이 JS로 구동, `${role=='ADMIN'}`이면 자료별 "관리자 업로드" 링크. 하단에 눈에 띄지 않게 `내신 Wiki 보기 → /problem-generator` 링크.
- **자료실 2종 — `analyzes` 절대 재사용 안 함**:
  - **모의고사 원본**(`wiki_exam_originals` V956, `domain/wikioriginal`) — PDF 문제지/정답지. 전체 목록 `/wiki/originals`.
  - **분석 자료**(`wiki_analysis_materials` V957, `domain/wikianalysis`) — 실제 업로드 문서(PDF/HWP/HWPX/DOC/DOCX/XLS/XLSX/PPT/PPTX/ZIP). 전체 목록 `/wiki/analysis`.
  - 업로드는 ADMIN이 `/admin/wiki-originals` · `/admin/wiki-analysis`에서(권한은 `/api/admin/**`→ROLE_ADMIN). 파일 검증은 공용 `DocumentUploadValidator`(확장자 화이트리스트 + 매직바이트 교차검증 + 실행파일 차단 + 20MB). 저장 `FileStorage.saveRaw`(원본 UUID key), 목록·내용·실제 파일 다운로드는 모두 로그인 회원만 가능하며 저장된 `content_type` + `attachment` + `nosniff`를 사용한다. path traversal은 구조상 불가(다운로드는 resource id → DB의 서버 생성 storage_key 조회, URL에 경로 없음).
- **게시판 `/wiki/board/{key}`**: `review`(시험 후기) / `variant`(변형문제) / `share`(자료 공유·요청). 목록은 `scope=wiki` 로 F2R 커뮤니티(`/community`) 전체 탭과 분리된다.
- **글쓰기·상세 — `/wiki` 전용 화면(스펙 §11~13)**: `/wiki/board/{key}/new`(작성/`?edit=`), `/wiki/posts/{id}`(상세). open-community API(`/api/open-community/*`)를 재사용하되 모든 호출 `redirectOnAuthError:false` — 401/403이면 로그인 모달, **`/home`·`/community`로 절대 이동하지 않는다.** 화면마다 "← BuildIt Wiki로 돌아가기"(→ `/wiki` 또는 `/wiki/board/{key}`)를 제공하며 `history.back()`에 의존하지 않는다. 저장 후 `/wiki/posts/{id}`, 수정 `/wiki/board/{key}/new?edit=`, 삭제 `/wiki/board/{key}`.
- **게시글 문서 첨부**: `variant`/`share` 글에 PDF/HWP/HWPX/DOCX 등 첨부(작성 시 또는 상세에서 추가). `community_post_attachments`(V958), 게시글당 최대 10개·파일당 20MB. `POST /api/open-community/posts/{id}/attachments`(작성자), `DELETE /api/open-community/attachments/{id}`(작성자/ADMIN, storage 정리), `GET /api/open-community/attachments/{id}/file`(로그인 회원). `EXAM_REVIEW`(시험 후기)는 텍스트 전용.
- **자료 요청 → 제작**: 사용자가 `share` 게시판에 요청 → 운영자가 기존 Chrome 문제 변형 Workbench로 제작 → 검수 후 무료 공개 → 요청글에 답변으로 연결. **이 과정은 이번 범위에서 자동화하지 않는다.**

계약 변경: SSR view 신규(`/wiki/originals`, `/wiki/analysis`, `/wiki/board/{key}/new`, `/wiki/posts/{id}`, `/admin/wiki-analysis`) + `/api/wiki/analysis-materials*`·`/api/open-community/posts/{id}/attachments`·`/attachments/{id}`·`/attachments/{id}/file`(신규) + `CommunityPostDetailResponse`에 `attachments[]` 추가. 기존 `/problem-generator/**` · `/analyzes`(ExamAnalysis) · `/community` 사용자 플로우는 불변. 마이그레이션 **V957·V958**(신규 테이블).

### 12-1-1. 문항별 Question Wiki + THREAD (`/wiki/questions`, V959)

허브 `/wiki` 의 "문항별로 참여하기" 진입점 → `/wiki/questions`(학년 탭 고2/고1, `GET /api/wiki/questions?grade=`) → 문항 카드 → `/wiki/questions/{id}`.

- **문항 = Knowledge Unit**: `question_wikis`(V959). seed = 2026년 9월 전국연합학력평가 고1·고2 영어, 문항 20~24 / 29~42. 41-42는 `passage_group_key` 로 공동지문 한 세트. 문항 번호·범위는 사용자 지정값 그대로 — 임의 확장 안 함.
- **문항 상세 화면(단순화, 후속 UX PR)**: 사람이 보는 순간 이해할 수 있게 **두 영역만** 명확히 보인다 — ① 학습자료 ② 이 문항에 대한 의견. 내부 개념(`data_kind`/enum/DB id)은 노출하지 않는다.
  - **학습자료**: 카드(자료 종류 라벨 · 제목 · 설명 · `[보기]`). 없으면 빈 상태. ADMIN 은 `[Wiki 자료에서 찾기]`(`GET .../materials/search` → 검색 → 선택 → `POST .../material-links`) 또는 `[직접 올리기]`(`POST .../materials/upload`, 기존 `WikiAnalysisMaterialService` 저장/검증 재사용) 로 등록. 자료 복제·전용 파일시스템 없음.
    - **HTML 지원**: `[직접 올리기]` 는 문서 + `.html`/`.htm` 을 받는다(이 경로 전용 화이트리스트 `DOCUMENT_WITH_HTML_EXTENSIONS` — 전역 자료실 정책은 불변). 업로드한 HTML 은 현재 문항에만 연결(자동 매핑 없음). 카드에 `[HTML]` 배지가 붙고 `[보기]` 는 다운로드 대신 **격리 미리보기**(`GET .../materials/{linkId}/preview`, `text/html`+CSP `sandbox`+`frame-ancestors 'self'`)를 `<iframe sandbox>` 로 연다 — 부모 DOM 삽입 없음, 스크립트 차단, 기존 CSS/디자인 유지.
  - **이 문항에 대한 의견**(= THREAD, 명칭은 작은 보조 표시): 기본 화면에 작성폼 없음. `[+ 의견 남기기]` 버튼 → 모달(내용 + 파일 첨부만). 분류(질문/해설/변형문제/기출 …)를 사용자에게 요구하지 않는다 — `{content}` 만 보내면 서버가 `category=ETC`+`dataKind=DISCUSSION` 으로 저장하고 향후 Browser AI 가 자동 분류. 의견 카드 = 역할(학생/교육자/운영자) · 시간 / 내용 / (분류되면 `#태그`) / 답글 N. 분류 필터는 `<details>` 안 보조 UI.
- **참여 권한(교육자·학생 공통)**: 읽기 공개. 로그인(STUDENT/TUTOR/ADMIN)하면 의견 작성, 1단계 답글. 작성자만 수정, 작성자·ADMIN soft-hide. write 는 `@AuthenticationPrincipal` 기준, `redirectOnAuthError:false`(로그인 모달, `/home` 이동 안 함). GENERATED_PRACTICE/EXAM_EVIDENCE 구조화 필드는 스키마·API 로 유지(향후 AI 자동분류가 채움) — `PUT` 은 요청에 실제로 들어온 경우에만 상세를 손댄다.
- **AI Context(스펙 §8)**: `GET /api/wiki/questions/{id}/context` 가 문항 전체 맥락(문항정보·자료·THREAD·변형문제·기출·이전 AI 요약)을 안정적 `questionWikiId` 로 한 번에 반환. 데이터 성격이 `dataKind` 로 분리되어 있어 AI 가 예상과 실제 기출을 혼동하지 않는다. `question_ai_summaries` 는 버전형 + `DRAFT/APPROVED` — 이번 범위엔 write 없음(AI Suggestion → Human Approval → New Version 만 확보).

계약 변경: SSR view 신규(`/wiki/questions`, `/wiki/questions/{id}`, `Cache-Control: no-store`) + `/api/wiki/questions/**`(read permitAll) + write/admin API(`domain/questionwiki`). 후속 UX PR 에서 상세 화면을 2영역으로 단순화하고 학습자료 검색/직접 업로드(`GET .../materials/search`, `POST .../materials/upload`) 를 추가. 기존 `/wiki` 커뮤니티·자료실·`/problem-generator/**` 불변. 마이그레이션 **V959**(신규 테이블 7 + 문항 seed 38).

## 13. BUILD IT CHART — Google Educator Discovery V2

1차 범위는 BuildIt 홈페이지 연결, `/admin/chart`, 압구정·신사 V2 실제 검색, 승인/제외, 공개 Chart 반영까지다.

```text
BuildIt 공개 nav
  → /chart
  → GET /api/chart/educators
  → chart_educators(승인 row)만 TOP 100으로 렌더

ADMIN 로그인
  → /admin/chart
  → 검색 설정 조회/수정/기본값 복원
  → POST /api/admin/chart/discovery/run
  → Gemini + Google Search Grounding 또는 ChatGPT(OpenAI) + web_search (server only, timeout 120s)
  → CONTENT 검색 → 작성자/출연자 발견 → 후보 병합 → 후보별 Deep Search
  → chart_candidates DISCOVERED + VERIFIED/REVIEW_REQUIRED 저장
  → 관리자 [원문 확인] 후 [교육자로 승인] 또는 [제외]
  → 승인 시 chart_educators upsert
  → 공개 /chart 반영
```

### 범위 제한

- 현재 실제 실행 허용 권역은 `apgujeong-sinsa`(압구정·신사)뿐이다.
- 다른 생활권은 zone 목록에는 보이지만 확장 전 상태이며, 검색 실행은 차단한다.
- 대형학원·프랜차이즈·인강 중심 강사는 프롬프트와 서버 분류에서 제외/검토 대상으로 처리한다. 애매하면 `REVIEW_REQUIRED`로 남겨 관리자가 원문을 확인한다.
- AI가 자동으로 TOP 100에 등록하는 경로는 없다.

### ChatGPT Site tool 1차 검증 흐름

Site tools는 `/admin/chart`의 JavaScript가 WebMCP `document.modelContext.registerTool()`로 등록한다. ChatGPT 데스크톱 내장 브라우저에서 이 ADMIN 페이지를 열어 둔 동안만 발견되며, 기존 로그인 세션·Spring Security·서버 validation을 그대로 통과한다. 별도 MCP/FastAPI/SQLite 서비스는 두지 않는다.

```text
선정 기준/다음 미조사 지역 조회
  → ChatGPT가 공개 웹 조사(서버의 이중 AI 호출 없음)
  → 기존 후보·교육자 중복 조회
  → 최소 게이트(개인 식별 · 현장 영어교육 범위 · 공개 근거 URL) / 평가 게이트(오프라인·최근 근거·교육철학·커리큘럼)
  → 실제 URL/활동일/evidence가 있는 draft 저장(평가 게이트 미달 시 RESEARCH_PENDING)
  → 서버 결정론적 Score preview
  → Potential Signals는 Score와 별도 표시
  → ranking review batch 제출
  → PENDING_ADMIN_REVIEW에서 중지
```

### 전국 Living Archive 자동발행 (V951/V952, PR-A)

`chart_regions`는 대한민국 전국 시·군·구가 seed되어 있고(V952, 서울 25구+부산 해운대구+분당구 27개는 조사 완료 승계), 초기 전국 구축 단계에서는 관리자 사전 승인 없이 정상 조사 파이프라인 완료 시 서버가 자동 발행한다.

```text
get_next_regions (RESEARCHED 제외, DUE 포함)
  → claim_region (IN_PROGRESS)
  → 공개 웹 조사 → 중복 확인
  → save_research_drafts (정보 구조화 = 저장. 최소 게이트[개인 식별 · 현재 초·중·고 현장 영어교육 범위 · 공개 근거 URL]
                          실패만 422. 평가 게이트[현재 오프라인 활동 · 최근 연도 근거 · 교육철학 2~3문장 · 커리큘럼 2~3문장
                          · 비광고 교육 근거] 실패는 RESEARCH_PENDING 으로 저장 = 검색 노출, 점수 제외, 보강 대상. 저장 = 선정 아님)
  → 평가 가능 여부 판단: eligibilityStatus = EVALUATABLE | RESEARCH_PENDING
  → preview_buildit_scores (EVALUATABLE 만, RESEARCH_PENDING 은 422)
  → (submit_chart_review_batch = audit record)
  → complete_region(selectedCandidateIds=[...]) ── 서버 단일 트랜잭션 ──▶
        · selectedCandidateIds 로 넘긴 후보만 이 지역 선정자로 인정(이 지역 소속·EVALUATABLE(또는 Legacy)·미제외 검증, 아니면 422)
        · 선정자 → audit batch + 결정론 Score snapshot(evidence_json)
        · 전국 누적 publication 재생성: (직전 PUBLISHED snapshot 교육자 ∪ 이번 선정자, 제외자 제거)
          를 total_score DESC 재정렬, 상위 최대 100 = RANKED, 나머지 = DISCOVERED, previous_rank 승계
        · 직전 PUBLISHED → SUPERSEDED (삭제 없음)
        · region RESEARCHED (+ chart.re-research-days 기본 90일 뒤 DUE)
        · publication 실패 시 전체 롤백 → region 완료 취소
  → selectedCandidateIds 빈 배열 = 0명 정상 완료 (RESEARCHED_ZERO audit batch만, current publication 무변경)
  → get_next_regions → 다음 신규 지역

사후 복구(관리자 WebMCP): inspect_chart_review_batch(reviewBatchId) 로 batch 의 candidate·zoneId·
activityRegion·snapshot·entry 를 확인한 뒤 revert_chart_review_batch(reviewBatchId) 실행.
  · 해당 batch 의 publication entry·score snapshot 만 제거, batch → REVERTED
  · 서버가 직전 정상 명단으로 전국 publication 자동 재생성(별도 rebuild 불필요)
  · 다른 정상 batch snapshot 이 남은 educator 는 유지, 이 batch 로만 유입된 educator 만 제거
  · candidate·activity·Legacy·Score·region 상태(RESEARCHED)는 불변
  · 이미 REVERTED 면 무변경(idempotent)
```

publication은 AI/WebMCP 직접 명령으로 만들 수 없다(`POST /publications` = 409, publish tool 없음). `/chart`와 홈 TOP5는 `GET /api/chart/publication/current` 하나만 읽는다(홈은 `rankedTop100[0:5]`). 관리자는 사후에 공개 제외·재조사 지정·근거/Score 확인을 한다(PR-D).

### Legacy V3 → 현행 공개 연결 (PR-B) · 재검증 (PR-C 이후)

우선순위: 전수 재검증을 먼저 하지 않는다. 현재까지 선정된 교육자(Legacy 43 + 신규)를 초기 공개 데이터로 연결하고, 나머지 전국 지역 조사를 계속한다.

**PR-B 연결**: `V953`가 Legacy 43명을 `chart_candidates`(`legacy_source`, PII 제외, placeholder Score 미저장)로 import → 앱 시작 시 `ChartInitialPublicationRunner`가 `PUBLISHED` 0건이면 `rebuildNationwidePublication` 1회 호출(현행 Score 재계산 + 전국 snapshot). `/chart` = Billboard TOP100 + `BUILD IT DISCOVERED`(순위 밖), 홈 = `rankedTop100[0:5]` + `전국 TOP100 전체보기`. 상세는 기존 `.profile-sheet` 재사용, 확보된 데이터만 표시하고 없으면 "확인된 공개 기록이 아직 없습니다".

```text
현재 선정 교육자 = Legacy 43(서울 auto 37 + 강남 수동 4 + 부산 수동 2) + 신규 조사 선정자
  → 이름/학원 매칭 오류·공개 불가 개인정보만 제외
  → 순위 산정용 현행 Score 를 서버에서 재계산(placeholder 2.0 그대로 공개 금지)
  → 기존 조사에서 확보한 교육철학/커리큘럼/강점/최근활동/근거 URL 이 있으면 그대로 상세카드에 사용
  → 없는 내용은 AI 가 만들지 않고 확보된 범위까지만 표시
분당 Review Batch 1(5명)도 기존 Draft/Score 그대로 finalizeReviewBatch(1) 로 공개
앞으로 신규 조사 교육자부터는 교육철학·커리큘럼을 공개 근거로 설명 가능해야 최종 선정(강화 기준).
```

Legacy Score(대부분 placeholder 2.0)는 현행 Score/순위 입력으로 절대 사용하지 않는다. 기존 Batch/Draft/Score는 삭제하지 않고 audit history로 보존한다. (전수 재검증·Admin 사후관리는 이후 병행.)

### 운영 보안

- `GEMINI_API_KEY` / `GEMINI_MODEL` 또는 `OPENAI_API_KEY` / `OPENAI_MODEL`은 서버 환경변수로만 사용한다.
- `/admin/chart`의 임시 LLM 키 입력은 서버 메모리에만 보관하고 DB/Git/프론트 저장소에 남기지 않는다.
- 복구본의 `.env`나 테스트 키는 repo에 추가하지 않는다.
- DB는 Flyway V947로 운영 스키마에 추가되며 재배포 시 초기화하지 않는다.
# BuildIt Wiki 단계형 작업 흐름

```text
Wiki 홈
  → 만들기 / 학생 / 지능 카테고리 선택
  → 카테고리별 2~5개 핵심 행동 선택
  → 선택한 전문 화면만 표시
  → 최소 내비게이션의 ← 카테고리 또는 BuildIt Wiki로 복귀
```

- `지능 → 수업 인사이트 기록`은 자유 텍스트와 선택 맥락을 `/problem-generator/wiki/api/educator-insights`로 저장하고 최근 5개를 다시 조회한다. 학교는 `/problem-generator/wiki/api/schools`의 기존 학교 DB를 자동완성으로 재사용한다.
- 문제 생성기의 학교 계층은 active Digital Twin뿐 아니라 기존 문제·학생 기록을 합쳐 표시한다. Twin이 연결된 시험만 해당 `twinId`로 생성 요청을 보내며, 기록만 있는 항목은 Twin 미등록 상태를 명시한다.
- 학교·학년을 선택하면 첫 시험과 해당 Digital Twin 버전을 자동 연결하고, Twin의 유형명을 문제 유형 카탈로그 ID로 역매핑해 기본 선택한다. 생성 요청에는 ID 리터럴이 아니라 유형 한글명과 세부 출제 지침을 전달한다.
- 신규 문제 화면의 `시험 범위 주요 문법 사항`은 문제 유형과 분리해 입력한다. 해당 값은 문법·서답형에 우선 반영하고 생성 문항 원본 컨텍스트에도 `grammarFocus`로 남긴다.
- 생성 문항은 저장 전에 서버 품질 게이트를 거친다. 일반 객관식/순서형은 선택지 5개, 밑줄 번호형은 정확히 5개의 1~6단어 밑줄, 순서형은 줄 단위 `(A)·(B)·(C)` 문단을 강제한다. 서답형은 완전한 답, 생략부호·후행 접속사 금지, 제시 단어 수 충족을 검사한다. 실패하면 오류 내용을 포함해 한 번 자동 재생성하고, 재실패 결과는 DB에 저장하지 않는다.
- Assistant 첨부는 새 파일 저장소를 만들지 않는다. 이미지/PDF·학교 자료는 기존 `SchoolDatabase` OCR 흐름, 학생/오답 요청은 `StudentWrongNoteDashboard` OCR 흐름, HTML/JSON/TXT는 `DigitalTwinImport` 흐름으로 안내한다.
- Assistant는 user/assistant history와 `goal/school/grade/exam/selected_twin_id/needed_materials/recent_request/current_page` 세션 상태를 유지한다. `압구정중3`처럼 붙여 쓴 학교·학년도 파싱하며, 연결된 Twin의 시험·유형과 문제·학생·인사이트 개수만 조회해 실제 부족 항목만 질문한다. 생성기 이동 시 이 상태로 학교·학년·시험을 채운다. 서버 `OPENROUTER_API_KEY`로 Qwen3.7 Flash 응답을 우선하고, 비핵심 보조 응답에 한해 Ox Alpha와 OpenRouter 무료 모델을 백업으로 사용한 뒤 호출 실패 시 규칙 기반으로 안내한다. 브라우저 키는 사용하거나 저장하지 않는다.
- 문제 생성·기존문제 변형·기출/자료 분석·JSON 구조화·Digital Twin 분석은 기본 체인(Gemini Flash → OpenAI Luna)을 쓰며 무료 모델로 품질을 낮춰 저장하지 않는다. 2026-12-17부터 중국 모델은 쓰지 않는다(원장 2026-12-28: 정보가 중국 서버로 가지 않는 오픈소스·자료는 쓸 수 있다). 실제 OpenRouter 응답의 provider/model metadata를 API 응답에 포함한다. GPT-5.6 Luna는 향후 중요 변형·검수 확장 지점으로만 남긴다.
- 모든 Wiki API는 `/problem-generator/wiki/api/** → Spring Proxy → FastAPI`를 유지한다.
- `학생` 허브는 `오답 기록·추출`, `학생별 오답노트`에 집중한다. 외부지문의 `지문 암기`, `지문 정리 + 내용일치 문제`는 `만들기` 허브에서 연다. 오답 기록 화면은 학생 선택·OCR·저장에 집중하고, 오답노트 화면은 누적 기록 조회·수정·선택 통합·DOCX 내보내기에 집중한다.
- 지문 암기는 붙여넣기 또는 PDF·이미지·TXT의 브라우저 추출 결과를 받아 문장별 영어/자연스러운 한국어 쌍을 만든다. 지문 분석은 원문·해석·제목·주제·요지·요약, 모든 문장의 구조·해석·가이드·핵심 문법, 도입-전개-마무리, 한국어 5개+영어 5개의 T/F 문제와 정답을 생성한다. 두 결과는 인쇄와 HTML 다운로드를 지원하며 DB에는 자동 저장하지 않는다.
# 문법 문제은행(내신위키 SPA `문법 문제은행` 탭)

```text
내신위키(/problem-generator) → 문법 문제은행 → 문제 검색/검수 → 선택함 → 문제집(BOOK)
  → POST /collections/{id}/designcraft(기존 /api/publishing/jobs 재사용) → DesignCraft 편집기(/designcraft/editor)
```

- 화면은 내신위키 React SPA의 `grammabank` 라우트이며, 데이터는 Spring MySQL `/api/problem-generator/grammar-bank/**`를 직접 호출한다(FastAPI 경유 안 함). 기존 `questions`·`problem_generator_materials`를 재사용하고 프로필/태그/컬렉션만 신규 테이블(V1090~V1092).
- 수입은 2,824개 파일 추출 결과(JSON/CSV)를 그대로 받는다: 본문 해시·(material, external_ref)·(material, source_position) 3중 중복 건너뜀, 신뢰도 0.60 미만·용어 무매칭은 NEEDS_REVIEW 보류함. REJECTED는 기본 검색에서 제외.
- `POST /ai/find`는 AI(Wiki Router) 필터 추출 실패 시 결정적 키워드 매핑으로 대체하며, 응답 문항은 항상 실제 DB 조회 결과만 포함한다. AI 수정본은 variant로 원본과 분리 저장하고 승인 전 문제집에 자동 반영하지 않는다.

# Wiki 외부지문·고3 수능 영어

- `만들기`의 외부지문은 `지문 암기`와 `지문 정리 + 내용일치 문제`로 제한한다. 지문 정리는 문장별 슬래시 영어 원문 1회, 직독직해, 정식 해석, 문법/구문 가이드 순으로 출력한다. 다운로드 HTML은 브라우저에서 편집·인쇄·재저장할 수 있다.
- `고3 수능 영어`는 하프/정식 모의고사 업로드를 분리 저장한다. HWP 5.x OLE BodyText(`olefile`, 압축 레코드 해제)와 HWPX XML 추출 어댑터 뒤에 공통 canonical JSON 정규화 경계를 둔다. 암호화·배포용·구형 HWP 3.x·손상 파일은 명시적으로 거부한다. 추출 결과를 검수·수정한 뒤에만 SQLite에 저장하며 원본 파일은 보관하지 않는다. 현재 Wiki SQLite는 인증 사용자/Academy tenant로 분리되지 않은 공용 저장소다.
- 번호별 표준 유형과 발문·보기 구조를 함께 검사한다. 불일치는 저장을 막지 않고 검토 플래그로 남긴다. 하프는 21, 24, 29, 30, 31~34, 36~42를 강조하지만 나머지 번호도 저장한다.
- 수능 오답은 기존 학생 오답 테이블을 재사용하거나 덮어쓰지 않는다. 새 화면의 작업 종류와 선택 문항은 `buildit_page_context`를 통해 하단 Assistant에 전달한다.

## 수능 HTML Batch Import 검수 흐름

1. 인증 사용자가 HALF/FULL과 시험 메타데이터를 선택하고 여러 HTML 파일을 업로드한다.
2. Python API가 파일 크기·확장자·UTF-8을 검증한 뒤 명시적 question container별로 문항을 분리한다.
3. 발문 규칙으로 수능 유형과 가능한 번호 후보를 제안한다. 하나의 발문이 여러 공식 번호에 해당하거나 규칙이 없으면 번호를 만들지 않고 `REVIEW`로 남긴다.
4. React 검수 화면에서 파일을 앞뒤로 이동하며 번호·발문·지문을 수정한다. 파일 이동 후에도 수정값을 유지한다.
5. 모든 문항 번호가 확정된 파일만 기존 commit API로 저장한다. 원본 파일 자체는 저장하지 않고 추출 HTML fragment를 `raw_json`에 보존한다.
6. 저장 완료 후 기존 번호·유형 필터와 시험지 조합 흐름에서 즉시 조회한다.

## 수능 Assessment 저장과 사용 이력 흐름

1. Wiki 또는 WebMCP가 수능 번호/유형, 제작 형태, 수량, `exclude_used` 조건을 동일 CSAT Service에 전달한다.
2. Service는 기존 `csat_questions`만 검색하며 `exclude_used=true`이면 `csat_question_usage`가 존재하는 Question ID를 제외한다.
3. 필요한 수량이 부족하면 `409`로 종료하고 Assessment/item/usage를 하나도 저장하지 않는다.
4. 충분하면 `csat_assessments` → 순서 정본 `csat_assessment_items` → `csat_question_usage`를 하나의 transaction으로 저장한다.
5. DAILY item은 네 문항마다 같은 `day_no`를 갖는다. 문제 HTML과 해설 HTML은 별도 문항 배열을 만들지 않고 같은 item 순서를 렌더한다.
6. 저장된 Assessment는 Wiki와 WebMCP가 같은 ID로 다시 열 수 있다. 조회·preview·HTML render는 사용 이력을 변경하지 않는다.

## 수능 Wiki 제작 Workspace

1. 수능 화면 상단의 `[문제 DB] [HALF] [FULL] [WRONG] [DAILY]`가 수집과 제작 흐름을 분리한다.
2. 문제 DB에서 기존 HWP/HWPX/JSON/TXT와 HTML Batch Import를 유지한다.
3. HALF/FULL/DAILY에서 번호·유형 또는 직접 선택한 Question ID, 문항 수, `이전 Assessment 사용 문항 제외`를 지정한다.
4. 저장 버튼은 공통 `POST /api/csat/assessments`만 호출한다. UI가 별도 조합/usage 로직을 갖지 않는다.
5. 저장 목록에서 같은 Assessment ID의 문제 HTML과 해설 HTML을 다시 연다.
6. WRONG 탭은 기존 수능 오답 저장 흐름을 유지하며, 실제 오답과 Question ID 연결은 별도 WRONG composer 단계에서 확장한다.

## 수능영어 Wiki ④ 학생 약점 DNA 흐름

1. ③ 학생 오답(업로드한 오답 원문 HTML)이 SOURCE OF TRUTH다. ④ 화면에서 학생을 선택하면 `GET /api/csat/students/{id}/weakness-dna`로 저장 결과를 읽고, `POST .../analyze`(ADMIN)가 원문 전체를 재분석해 저장한다.
2. 분석은 오답 원문 + ① 평가원 기출 + ② 평가원 출제 DNA만 사용한다. 원문에 없는 정보(학생이 고른 선지 등)는 만들지 않으며, 원문 미표기 정보는 "추정하지 않음"으로 표시한다.
3. 약점 확정은 반복 규칙(서로 다른 시험 2회차 이상 × 문항 2개 이상)을 통과한 유형만이고, 미달 건은 "관찰"로 남긴다. 각 DNA 카드는 근거 문항 원문 링크(`csat/wrong-html/{id}/raw`)와 평가원 DNA 연결을 함께 보여준다.
4. 저장 결과는 「최승원의 수능영어 풀이 처방」(행동 단위 steps)과 함께 ⑤ 개인별 대비(맞춤 복습 문제지) 데이터 구조로 그대로 재사용한다. 상세 계약은 [MONDAY_DAY2_HANDOFF.md](MONDAY_DAY2_HANDOFF.md), API는 [API.md](API.md) §weakness-dna 참조.

## WRONG Composer

1. 기존 `csat_wrong_answers`에 학생 오답을 계속 누적하되, 선택한 `csat_questions.id`를 nullable 연결값으로 함께 저장한다.
2. Question 번호가 오답 번호와 같은지 서버가 검증한다. 기존 연결 없는 record도 그대로 조회된다.
3. WRONG 탭에서 Question이 연결된 오답만 선택할 수 있다.
4. 공통 Assessment에 연결된 Question ID 순서를 저장하고, 성공한 transaction에서만 usage를 기록한다.
5. WRONG 문제/해설 HTML은 Question 원문·정답·해설을 공통 renderer로 복원한다. 학생 식별정보는 HTML 콘텐츠에 넣지 않는다.

## DAILY 전용 문제·해설 흐름

1. 하루당 같은 수능 번호 유형의 Question 4개를 선택하며 여러 날이면 `4 × days`개를 하나의 Assessment에 저장한다.
2. `exclude_used`는 저장된 모든 Assessment usage에 이미 존재하는 Question을 제외한다.
3. Problem Renderer는 공식 Reference의 금색 Day 헤더와 흰 문제 페이지를, Explanation Renderer는 크림색 2단 해설 페이지를 적용한다.
4. 두 renderer는 같은 Assessment item 배열을 position 순으로 읽는다. 별도 explanation Question 목록을 만들지 않는다.
5. item 교체 API는 한 position의 Question ID만 바꾸고 `day_no`를 유지한다. 따라서 문제와 대응 해설이 동시에 같은 ID로 변경된다.

## Work → WebMCP → CSAT Service

1. 사용자가 ChatGPT Work의 built-in browser에서 로그인된 Production Wiki top-level page를 연다.
2. 브라우저가 `document.modelContext.registerTool()`로 등록된 최소 CSAT 도구를 발견한다.
3. read tool은 Question/Assessment를 조회만 하며 usage를 변경하지 않는다.
4. write tool은 브라우저의 안전 검토 후 현재 session으로 기존 CSAT API를 호출한다. frontend DOM 위치나 버튼에 의존하지 않는다.
5. 저장 결과는 Assessment ID, ordered Question IDs, 문제/해설 URL의 기반 정보를 반환한다.
6. Wiki의 HALF/FULL/WRONG/DAILY 탭이 같은 Assessment ID를 조회하므로 Work에서 만든 결과를 다시 열 수 있다.
## Wiki login to workspace flow

1. Spring Security validates the JWT HttpOnly cookie and creates an authenticated principal.
2. `BuildItWikiProxyController` ignores URL role parameters, signs the principal identity, and forwards the request only to the loopback FastAPI service.
3. FastAPI verifies the HMAC and timestamp, resolves `admin`/`modu` to `legacy`, or creates/resolves the user's private workspace.
4. The request opens only that workspace database. All existing Wiki CRUD code therefore operates inside the authenticated workspace boundary.
5. The frontend calls `workspace/me` before rendering. Legacy users retain the original four localStorage keys; other users use a server-derived namespace and never read or overwrite legacy keys.
6. External MCP clients without a Spring principal continue through Bearer/X-Api-Key authentication and are explicitly scoped to the legacy workspace. Browser API requests remain HMAC-only.
7. Signed `admin` starts in `legacy` and can list the catalog, then explicitly select a target workspace. The frontend sends only the selected workspace ID; FastAPI re-checks the signed principal before binding the request context. Clearing the selection removes the override and returns to `legacy`.
8. `modu` and ordinary users cannot override workspace context, even with `?role=ADMIN`, client state, request-body identity fields, or a directly supplied workspace header.

## Wiki 학교별 기출시험지 원본 + AI 작업기록

학교 → 학년 → 학기 → 시험을 선택한 TUTOR는 STEP 1의 기출시험지 영역에서 시험연도와 함께 PDF/HWP/HWPX/HTML/HTM/MD/MARKDOWN/JPG/JPEG/PNG 원본을 등록한다. 자료는 기존 workspace별 `exam_material_sets` 저장소를 사용하되 `material_type=PAST_EXAM`으로 학교 프린트(`SCHOOL_PRINT`)와 분리된다. 같은 Context의 여러 연도 파일은 행 단위로 누적되며 덮어쓰지 않는다. HTML 원본은 script/style/편집기 toolbar를 제거하고 시험 본문(제목·문항·지문·선택지·표·보기·밑줄·서답형 작성요령)만 남긴 정제본을, MD는 원문을 `body_text`로 저장해 FINAL Context/MCP `past_exams[].body_text`로 실제 1번·10번 발문과 작성요령까지 전달한다(원본 파일은 `/original`로 그대로 보존). 항목당 200,000자·`past_exams`+`ai_work_logs` 합산 600,000자를 넘으면 저장 순서대로 deterministic 하게 배분하고, 축약·제외분은 응답 `context_budget.truncated_items`/`omitted_items`로 명시한다. PDF·이미지·HWP(X)는 연도별 provenance와 원본 접근 식별자만 전달한다.

STEP 1의 기출 분석 영역에서는 중간·기말 기출을 분석한 자료(HTML/PDF/HWPX/DOCX, 150MB)를 선택한 시험에 등록한다. `material_type=EXAM_ANALYSIS`로 분리 저장되고, HTML 본문은 FINAL Context의 `exam_analyses[].body_text`로 MCP에 전달된다(PDF/HWPX/DOCX는 원본만 보관).

STEP 1의 AI 작업기록 영역에서는 Claude/ChatGPT가 남긴 작업 로그(MD/MARKDOWN/TXT/HTML, 10MB)를 등록한다. `material_type=AI_WORK_LOG`로 분리 저장되고 본문이 FINAL Context의 `ai_work_logs[].body_text`로 실려, 다음 세션에서 MCP가 이전 작업을 이어서 읽는다. 자동 기출 분석이나 Digital Twin 갱신은 이 흐름에 포함하지 않는다.


## 학교별 내신 주간 실전 모의고사 승인 흐름

**2026-12-02 자료 삭제 추가**: 운영자는 회차/전체 모음/완성본 파일을 개별 삭제하거나 체크박스로 선택해 일괄 삭제한다. 회차별 전체 선택은 전체 모음을 포함하지 않는다. 확인창에 학교·학년·시험과 대상 목록, 영구 삭제·복구 불가를 표시한다. 한 회차는 모든 세트 버전의 문제지·정답해설·검수 자료를 함께 삭제한다. 기존 API의 확정 자료 삭제 제한은 유지하며 일부 실패는 남은 자료와 오류로 표시한다. Context/Workspace가 바뀌면 후속 삭제를 중단한다. 성공한 항목은 즉시 목록에서 제거하고 상위 완성본 목록도 다시 불러온다.

**2026-12-02 전체 모음 추가**: 학교·학년·연도·학기·시험 선택 → 「시험 자료 등록」(회차별) 또는 「전체 모음 등록」 → 전체 문제지·전체 정답해설 두 파일 / 문제·정답 합본 한 파일 중 선택 → HTML·PDF·HWP·HWPX·DOC·DOCX(파일당 30MB) 선택 → 등록 즉시 해당 묶음에 표시 → 원본 보기·다운로드·교체. 한글·워드는 내려받아 해당 프로그램에서 연다. 전체 모음은 회차 번호를 소비하지 않으며 다음 회차 Context와 공개 회차 목록에서 제외한다. 기존 자료별 교체·권한 정책을 유지한다.

> **2026-11-22 변경 — 승인 단계 없음.** 원장 지시("승인 관련 삭제하고 그냥 올리게 하기")에 따라 아래 승인 흐름은 더 이상 쓰지 않는다. 지금 흐름: 운영자 화면 "시험 자료 등록" 또는 MCP `register_weekly_exam_draft`(사용자 확인 `confirm_token`은 유지) → 등록 즉시 회차별 자료·다음 회차 Context·공개 metadata에 보임. 승인·반려·수정요청·게시 버튼과 "검토 중/DRAFT/FINAL" 표시는 화면에서 없앴다. 상태 값과 테이블은 남아 있고, 예전에 REVIEW로 남은 자료도 목록에 보인다(예전에 반려된 REJECTED만 공개 metadata·Context에서 제외). 같은 칸에 FINAL 완성본 파일(`final_deliverables`, kind=final)도 제목과 열기 링크로 함께 보인다. 아래 두 문단과 "Weekly Exam Phase 3"은 과거 기록이다.

`exam_material_sets`와 Digital Twin은 계속 변하는 Living Context의 source of truth다. Work/Claude 또는 관리자 UI는 문제지 HTML·정답해설 HTML·제작검수 MD를 동일 `register_review` service에 전달한다. 서버는 현재 Context reference/hash를 Snapshot으로 고정하고 `REVIEW`로만 등록한다. 동일 학교·학년·연도·학기·시험·회차·setType에 REJECTED가 아닌 세트가 있으면 409로 막아 FINAL/PUBLISHED를 조용히 덮어쓰지 않는다.

관리자만 `REVIEW → APPROVED → FINAL → PUBLISHED` 순서로 전이할 수 있다. 수정 요청과 반려도 audit에 기록한다. 학생용 조회는 frontend hide가 아니라 `status='PUBLISHED'` backend query를 사용한다. 세 산출물은 다운로드 없이 CSP sandbox View로 열며 저장 전 기존 기출 HTML allowlist sanitizer를 재사용한다.


## Weekly Exam Phase 3
Agent/운영자 등록 → DRAFT → 운영자 FINAL 확정 → 필요 시 DRAFT 재개. FINAL은 외부 공개가 아니라 운영자용 제작 완료 상태다. Current Context는 Living Context이고 Weekly Exam은 제작 당시 snapshot/hash를 보존한다. 이전 FINAL metadata와 검수 MD는 다음 회차 Context에 포함된다. 공개 LIVE에는 FINAL 및 학습자료의 안전한 metadata만 투영한다.

## Easy Workspace 2A·2B 관리자 파일럿

금융자료 수집 작업 B의 로컬 프로토타입은 별도 [계약](easy/financial-collector/API_AND_PROTOTYPE.md)을 따른다.
`사용자 직접 다운로드·업로드 승인 → 암호화 원본/preview → 검토 → BANK_ACCOUNT staging → 현재 batch 검토 해시와 명시 승인 → 기존 approval/confirm/journal → 실제 저장 수·실패 상태 조회` 흐름이다.
카드 구매·매출·정산·세무 증빙은 각각 전용 이벤트/대사 경로를 안내하며 일반 수입·지출 반영을 막는다.
브라우저는 loopback mock만 활성화하며, 새 visible context에서 사람의 인증과 별도 수집 동의를 거친다.
이번 작업은 실제 기관 수집·운영 저장을 하지 않고, 기본 OFF 및 `local & !prd` 조건으로 격리한다.

`사업체 선택 → 월 상태/금액 조회 → 수입·비용 거래 확인·수정 → 유형별 검토 승인 또는 보류 → POSTED 분개 시산표·균형 확인` 순서다. 모든 단계는 `businessId`를 서버에서 다시 검증한다.

- 상태는 `COLLECTED → IMPORT STAGED → LEDGER SAVED → JOURNAL POSTED`를 서로 다른 데이터 원천으로 표시한다. IMPORT STAGED는 아직 장부 행이 아니며, 장부 거래 행의 `IMPORTED_TO_LEDGER`와 혼동하지 않는다.
- 승인 시 검토 행을 잠그고 하나의 트랜잭션 안에서 원·대상 회계기간 마감, 거래 수정, 정정 로그, 기존 `postLegs` 기반 재분개, 검토 종료를 처리한다.
- 이미 처리된 검토는 동일 요청임을 증명할 키가 없으므로 재승인하지 않고 `409`다.
- 보류는 OPEN 항목을 그대로 유지하며 거래·분개를 변경하지 않는다.
- 이 파일럿 화면은 물리 삭제를 노출하지 않는다. DB 스키마, Flyway, 기존 DELETE 정책, 신규 VOID 기능은 변경하지 않는다.

### F2R 장부 월별 현황

`/ledger`에서 사업체·월 선택 → 월 수입·지출·장부 손익과 거래 구성 조회 → 금액 또는 구성 항목 선택 → 같은 사업체·월의 거래 목록 → 거래 상세와 원본 정보 확인. 미수 수강료와 검토 대기는 선택한 사업체의 현재 상태를 보여 준다. 장부 도우미는 화면에서 열고, 거래 변경 제안은 기존 승인 절차를 따른다.


### DesignCraft 승인 편집 (0.8.0 통합)
원고 반입 → 문서 조회(읽기 전용) → AI 계획 생성 → 원문/수정안 확인 → 사용자 승인 → 한 script로 적용 → 미리보기 갱신. 수정 전 스냅샷은 고유 파일명으로 보존하며 실행 취소는 이전 파일 버전 복원으로 처리한다. AI 계획만 생성하거나 거절하면 문서는 변경하지 않는다.

## DesignCraft operation drain

Spring 시작 → CLOSED → ADMIN resume → OPEN. 신규 출판 API 요청은 부작용 전 operation을 확보하고 서비스/트랜잭션/연속 CLI 호출 종료까지 유지한다. Worker도 query/claim 전에 같은 admission을 받는다.

ADMIN drain과 admission은 같은 모니터에서 처리한다. drain 뒤 신규 요청은 503, Worker는 저장소 조회 없이 skip한다. 기존 lease는 DRAINING에서도 하위 CLI를 마치며 예외/취소/비동기 실제 완료와 실제 CLI 종료 후 회수된다. active/추적 CLI=0이면 CLOSED. 자동 재개하지 않는다.

Servlet Callable/AsyncContext.start 및 CompletionStage 서비스 결과를 지원한다. 새 비동기 background 실행은 `PublishingMaintenanceGate.submit`으로 operation을 명시 전달해야 한다. 임의 commonPool/raw thread로 업무를 보내는 코드는 지원 범위 밖이며 도입 전 통제 확장이 필요하다. CLI stdout 수집 CompletableFuture는 업무를 시작하지 않으며 부모 CLI 실제 종료를 별도 추적한다.

단일 JVM drain은 여러 Spring 인스턴스/별도 Worker/직접 OS 실행을 증명하지 않는다. 외부 실행 주체를 확인하지 못하면 운영 CLI 교체 불가다.


## 입시상담 회원 대시보드 흐름 (2026-10-19)
기존 ADMIN·TUTOR 로그인 → `/dashboard` 또는 ADMIN `/admin/hub`의 입시상담 AI → `/admissions/workspace` → 학년도·대학·학과·전형 입력 → 회원 전용 상담 API → 기존 공식자료 검색·Muse Spark·근거 검증 → 답변·출처·현재 회원/학원 이력. 같은 학년도 직전 질문과 선택 조건만 후속 검색 문맥으로 사용하며 과거 답변은 근거로 사용하지 않는다.
ADMIN은 같은 화면에서 공식 원문과 근거 지식의 DRAFT→REVIEW→APPROVED(내부 ACTIVE)를 검수한다. TUTOR에게는 검수 메뉴/API를 허용하지 않는다. 다른 사용자·학원의 이력은 ADMIN에게도 자동 공개하지 않는다.

## 입시상담 대학 찾기·입결 비교 (2026-11-04)

`/admissions/guide`(공개 스위치 준수)·`/admissions/workspace`(기존 회원 권한) → 상담 홈 → 「내 성적으로 대학 찾기」 상담 준비(학년도·학년·전형·관심 분야·성적 종류) 또는 성적 없이 대학 찾기/바로 AI 상담 → 학년도·대학·모집단위 검색 → 승인된 공식 모집요강·지난해 입결 상세 → 최대 3개 모집단위 임시 비교 → 선택 대학 AI 상담(기존 chat API). 하단 고정 메뉴는 홈/대학 찾기/AI 상담/내 상담이며, 상단 도구로 입결 비교/내 성적을 유지한다. 내 상담은 현재 탭의 후보 및 현재 화면 대화로 복귀하고, 회원의 기존 이력은 상단 내 상담 이력에서 조회한다(회원 역할·소유 학원 제한 유지). 일반 학생 계정의 성적·후보 영속 저장을 새로 제공하지 않는다. 내신 선택 시 내신 입력만 보여 주고 나머지 성적 필드는 비활성화한다. 성적 적용 뒤 대학 찾기/AI 상담 버튼을 제공하며, 성적 수정·종류 변경 시 기존 요약을 무효화해 재적용하도록 한다. 비교 후보 AI 상담은 동일 학년도 최대 3개 대학·학과를 기존 상담 API의 질문·학생 문맥으로 보낸다. 서로 다른 학년도 후보는 혼합 상담을 차단한다. AI 답변에는 대학 찾기/입결 비교/성적 수정 버튼을 붙이고 화면을 오가도 현재 대화를 유지한다. 비교 후보는 현재 탭 sessionStorage에 대학·모집단위 ID/명·학년도만 추가/조회/삭제/전체 비우기하며 계정 DB 저장은 없다. 성적은 화면 메모리에만 있고 적용 버튼으로 기존 상담용 academicSummary에 반영한다. 성적 초기화는 입력과 요약을 모두 지운다. 학생은 AI 상담을 전송할 때만 요약을 서버로 보낸다. 수시·정시/결과학년도/원문 지표를 구분한다. 2027 확정 수능 성적 입력 후 모집단위의 환산점수 계산 → 기존 공식 계산 엔진 → 전형별 점수/입력 필요/공식표 필요/검토 보류를 표시한다. 모의고사·가채점을 확정 성적 계산에 쓰지 않는다. 2028은 체계가 달라 해당 성적 입력표를 숨기고 기존 상담 성적 요약으로 안내한다. 학년도 변경 시 성적 입력과 요약을 초기화한다. 대학 전체 전형·일정의 모집단위별 적용은 원문 확인 대상으로 남긴다.

### AcademyCraft 기존 회원 연결
`/dashboard` → `/academycraft` → 기존 BuildIt 인증 검증 → 로컬 전용 서명 게이트웨이 → AcademyCraft 명시적 소속 연결·기존 역할·학원 격리 검사 → 기존 업무 화면/API. 미연결·비활성·타 학원·변경된 역할은 차단. 기존 서비스 세션·DB·권한은 보존.
AI 비서 경로(P1-b): `/academycraft/api/rea/{id}/agent/{tools|execute|plans/{uuid}[/approve|/cancel]}` 5개 정확 경로만 중계한다. 쓰기 도구는 요청만으로 실행되지 않고 AcademyCraft 가 서버에 보관한 계획(변경 미리보기 포함)을 돌려주며, 원장 권한 회원이 계획 해시로 승인해야 단 한 번 실행된다(강사는 초안만, 10분 만료, `writeApproved` 불리언은 400). 서명된 신원의 `agentProtocol` 이 다르면 에이전트 경로만 403 이다.
AcademyCraft 공통 진입은 ADMIN·TUTOR 전용이다. ADMIN은 보호된 승인 소속 목록에서 학원 선택 후 학생·반·출결·상담·공지의 기존 화면을 이용한다. 미연결 TUTOR 자동 가입·학원 생성은 수행하지 않는다. 운영 DB 무변경 조건으로 신규 TUTOR 소속 준비는 운영 적용 전 별도 확정이 필요하다.

## AI AGENT 제작·MCP 읽기 연결 (미배포)

ADMIN이 `/ai-agent-studio`에서 프로젝트 개설 → 기존 회원에게 제작 권한 부여 → 원본 업로드(SHA-256 중복 확인) → 각본/컷/캐릭터/영상/작업/검수 자료에 연결 → 새 버전 추가 → 다 만든 버전(REVIEW·READY)이면 사람·AI 구분 없이 바로 승인본 → 버전 비교 → 문제가 있으면 승인 해제 또는 앞 버전으로 되돌리기. 원작 정본 출처와 승인 상태는 별개다. 승인본을 읽는 곳(학생 앱 단계별 힌트 등)은 등록 즉시 새 버전을 쓴다. 실제 EP01 파일은 제공되지 않아 업로드 대기로 남긴다.

AI 클라이언트가 `/mcp` resource metadata 확인 → public client 등록(허용 callback만) → 기존 Feel2Real 사용자 로그인 → 서비스별 읽기 범위 동의 → S256 PKCE code 교환 → 사용자 권한 재검증 → 서비스 API의 동일 사용자 GET 조회. 페이지 shell과 실제 동적 데이터 API는 별도로 반환한다. `/mcp/connections`에서 폐기하면 access·refresh token 모두 즉시 무효화된다. 연결·검수 인계 절차는 [보고서](ai-agent-studio/REPORT.md).

## 통합 대시보드·AI 업무 비서 (작업 A)

공통 로그인 후 안내 미완료 ADMIN/TUTOR에게 환영 링크를 보여주고, `/dashboard`에서 사용자별 6단계 메뉴 안내를 재개한다. 기존 ADMIN/TUTOR 화면에도 연결 링크가 있다. 로그인한 현재 서비스와 기존 홈 이동 정책은 유지한다.

`허용 학원/사업체 선택 → 현황 조회 → 하나의 비서 대화에서 자연어 또는 학생·거래 CSV/업무 TXT 분석 → 부족한 입력 보완 또는 서버 초안 저장 → 미리보기 검토 → 명시적 승인 → 현재 권한·해시·만료·대상 재검사 → DB 조건부 선점 → 기존 업무 API → 저장 결과 재조회 → 결과·감사로그` 순서다. 안내 진행과 초안/결과는 서버에 저장한다. 승인 전 도메인 쓰기는 실행하지 않고, CSV의 원본 행은 기존 import 초안으로 보관한다. 결과 불명·실행 중 상태에서는 자동 재실행하지 않는다.

기존 AcademyCraft AI 승인 프로토콜과 Easy 대화 세션은 유지하며 새 통합 계획은 별도다. 삭제, 영수증 OCR, 금융기관 접속·Playwright 수집은 포함하지 않는다. 자세한 범위·권한·제약은 [분석 보고서](unified-ai-assistant/README.md).

학원 업무와 장부 업무는 같은 대화 로그에 초안·개별 승인·재조회 결과를 표시한다. 명확한 원격 저장 거부는 FAILED, 저장 후 재조회 불일치는 REVIEW_REQUIRED, 시간 초과·재조회 실패로 저장 여부를 확정할 수 없으면 UNKNOWN으로 구분하며 자동 재실행하지 않는다. 자료의 일부 행이 잘못되면 해당 행의 확인 사항과 생성된 초안 수를 함께 보고한다.

장부 승인 결과를 받은 뒤에는 기존 공용 위젯도 `refresh=true`로 재조회한다. 사업체 권한 검사는 캐시 조회/우회 전에 수행하며, 통합 요약과 기존 재무 카드의 금액이 함께 갱신된다.

### 제작 복원·일괄 등록 및 MCP 검수 보강

이전 버전 선택 → 복원 초안 → current head CAS 검사 → 기존 원문/원본 참조의 새 USER_EDIT 버전 → 별도 사용자 검수/승인. 기존 원본·버전·승인 이력은 남는다. EP01 JSON/ZIP 보관 → fileId 지정 → 1~68컷 전체·파일·크기·경로 검증 → 68개 새 버전을 한 DB 트랜잭션으로 등록 → 컷 head 전용 조회. 파일 객체와 DB 간 분산 원자성은 제공하지 않으며 DB 실패 시 저장소 고아 객체 위험은 후속 정리 대상이다.

MCP는 제품 관리 화면 callback 정확 등록 → 본인 로그인 → 최소 scope·관리자 민감 범위 별도 확인 → PKCE/token → 사용자당 한도·JVM 전체 동시 제한 → 정확한 GET allowlist → 기존 tenant 권한·읽기 전용 검증으로 처리한다. 금융은 명시 사업체의 월 합계만 반환하며 #853 원문/확정·#854 승인 호출은 제공하지 않는다. 실제 ChatGPT/Claude 연결과 제품 계정 시험은 미완료다.

첫 방문 안내 보강: 시작 단계에서 '무엇을 하고 싶으세요?'(학생·반 / 출결 / 상담 / 장부)를 고르면 해당 메뉴 단계로 이동해 그 메뉴를 강조한다. 강조된 메뉴 링크를 누르면 서버에 다음 단계를 먼저 저장한 뒤 화면으로 이동하므로, 대시보드로 돌아오면 이어서 안내한다(저장 실패 시에도 이동은 막지 않는다). 새 탭·수정키 클릭은 가로채지 않는다.

조회형 지시("학생 ID 5 출결 조회해줘")는 읽기 전용으로 응답하고 초안·승인 단계를 만들지 않는다. 공지 작성은 문안 초안만 화면에 보여 주며 저장·발송하지 않는다. 출결 정정은 기존 출결 화면 안내로 대신한다.

### 수집 배치 승인 우회 방지 (#854 → #853 → #855)

- 일반 import는 기존 CSV 업로드 → 검토 → 사용자 확정을 유지한다.
- 수집 실행과 연결된 배치는 일반 확정·계정 변경·prepare/reclassify/discard를 거부한다. AI 비서·감사 검토 화면도 공통 서비스의 동일한 가드를 거친다.
- 수집 승인 서비스는 권한 확인 → 승인 행 잠금 → APPROVED/COMMIT_FAILED 및 연결된 사업체·배치 검증 → 장부 저장과 COMMITTED 기록을 한 트랜잭션으로 수행한다. 실패 시 장부를 롤백하고 별도 트랜잭션에 COMMIT_FAILED를 남긴다. 일반 확정은 이미 승인된 수집 배치도 거부한다.

### 스튜디오 저장 실패와 외부 AI 원본 열람

신규 UUID 객체 저장 → 즉시 롤백 정리 hook 등록 → DB 파일·감사 행 저장 순서다. 외부 일괄 등록 트랜잭션에서 30번째 컷이 실패해도 해당 트랜잭션이 만든 신규 객체만 정리한다. SHA 중복으로 재사용한 기존 객체는 hook에 넣지 않는다. 커밋 또는 결과 불명에서는 지우지 않는다. 파일 저장소와 DB의 분산 트랜잭션은 아니며 강제 종료·삭제 실패에는 별도 대조가 필요하다.

MCP의 원본 바이너리는 서비스 scope + 기존 사용자 권한 + 별도 originals:read 사용자 동의가 모두 필요하다. 기본은 원본 제공 해제이고 사용자 승인 없는 권한 확장은 없다. 텍스트 조회는 마스킹을 적용하며 금융은 사업체 월 합계만 제공한다. 운영 MCP는 실제 ChatGPT·Claude 연결 검증과 별도 운영 승인 전까지 비활성 상태를 유지한다.

### 제작 협업실 1단계 — 다운로드 없는 열람

기존 제작실 권한 → 회차별 전체 최신 컷 조회 → 등록 이미지·설명·대사·연출 카드 → 확대/이전·다음(방향키) → 상세에서 승인본·수정 후보 이미지 비교. 캐릭터는 전체 버전을 페이지 조회한 뒤 최신 head만 갤러리 표시한다. 파일 미등록은 업로드 대기이며 대체 이미지를 생성하지 않는다. PDF는 브라우저 뷰어, HTML/Markdown은 비활성 sandbox 문서, ZIP은 목록에서 지원 항목을 선택한다. 열람은 원본·승인 포인터·이력을 변경하지 않는다. AI 파일 판독·제안·작업 기억은 후속 별도 PR이다.

### 실제 작품 원본 적재와 출처 보존

고정 #863 Git 커밋에서 원본 536개 확보 → 전체 경로/크기/SHA dry-run → 기존 파일 업로드 API에 316고유 파일 보관 → 실제 저장 결과 재조회 SHA 대조 → ADMIN 등록 API가 원본 경로 536개와 r14/r5 68컷·승인 캐릭터 5종·인계 기억을 한 트랜잭션으로 연결 → 컷 보드에서 러프 r1과 r14/r5 텍스트의 출처를 구분해 열람. 원작 대조 0/68·PASS 확정 0·대표 10컷 이미지 미생성을 표시하고 기존 자료를 수정·생성·승격하지 않는다. 미확보 문서는 MISSING_FILES.md 그대로 보존한다. 실패한 등록은 모든 새 버전/승인/이력 변경을 롤백하며 선행 원본 업로드는 보관함에 유지해 재시도한다.

### AI가 같은 제작 원본을 읽기 위한 전달

기존 사용자 OAuth 읽기 동의 → 파일 메타데이터/원본 SHA 확인 → studio_document로 문서 본문 페이지(마스킹) → 이미지가 필요하면 별도 originals:read 경고·동의 → studio_image가 원본을 보존한 JPEG 파생본+SHA를 MCP image 블록으로 전달. 저장소 키/임의 URL/쓰기 경로는 제공하지 않는다. SDK 파싱 성공과 실제 ChatGPT·Claude 시각 판독은 서로 다른 검증이며 실제 제품 시험은 격리 HTTPS 준비 후 수행한다.

### 새 작업 세션에서 공동 기억 복원

프로젝트 권한 확인 → memory GET → 마지막 결정·담당 AI/사람·최신 PR/SHA·미해결/다음 작업·같은 프로젝트 인계 파일을 표시 → 다른 사용자/새 브라우저/MCP 세션에서도 같은 revisionId로 복원. 새 결정은 expectedRevisionId를 확인한 새 버전으로 저장 후 실제 재조회하며 stale409는 자동 덮어쓰지 않는다. 컷 상세에서 전 버전 댓글·사람이 공유한 AI 근거·검수 이력을 함께 보고, 승인 대기함은 최신 후보만 페이지 조회한다. 수정 요청은 기존 승인본 유지이며 자동 승인/모델 실행/배포를 하지 않는다. AI 직접 쓰기 연결은 별도 설계 단계다.

제작 프로젝트 흐름: 로그인 → 프로젝트 목록(작업 중/보관/나에게 온 초대) → 권한 있는 작품 선택 → 모든 파일·기억·MCP 조회에 같은 projectId 적용. ADMIN은 빈 프로젝트 생성/제목 수정/보관/재개 가능, 영구 삭제 불가. 보관 시 정본·536 출처 경로·SHA·버전·승인·기억 전체 유지, 자료 수정만 재개 전 차단한다. 사용자 이름/닉네임 검색 → ADMIN 초대 기록 → 상대방이 프로젝트 목록에서 수락 → 역할 적용. 초대 대기는 프로젝트 내용을 볼 수 없다. 다른 팀원의 댓글/검수/승인 → 프로젝트 내 알림 → 관련 자료 확인 → 명시적 읽음 저장 및 재조회. GET/MCP는 읽음 표시나 승인·보관을 실행하지 않는다.

승인 보호: 새 버전은 등록 즉시 자동 승인. 미승인 자료(승인 해제·제작 중·예전 자료) → 일반 반려 → 기존 승인본 유지. 승인본 → 일반 반려 요청은409 → 수정 요청 또는 별도 승인 해제 선택. 해제 대화상자의 버전/원본 SHA 확인 → 사유와 확인 체크 → 서버가 현재 승인 ID·역할·프로젝트/보관 상태 재검사 → 포인터 해제와 WITHDRAW_APPROVAL 감사 append → 실제 GET 재조회. 취소/확인 누락/다른 승인본으로 변경/권한 없는 요청은 기존 승인 유지. 모든 파일·SHA·기존 revision/승인 이력 보존. 콘티는 더 보기로 설명·대사·연출 끝까지 읽고 다시 접을 수 있다.
# 신청·법정대리인·계좌 흐름 보완 (2026-10-29)

ADMIN 계좌 사전 등록은 고객 신청 및 계좌 공개와 별도 설정이다. 저장→미승인→별도 승인 후에도 고객 신청·공개 설정이 모두 켜져야 노출한다.

연령 선택 → 만14세 이상은 개인정보/선택정보/이용·환불 동의 → 신청. 만14세 미만은 성인 법정대리인 전자동의 → 관리자 전화 확인(신원/권한/내용 설명 및 동의) → 동일 계정 한 건 신청. 대기·거절·확인 불가·만료·타인·재사용은 차단하며 철회 후 추가 아동 자료 제출을 차단한다.

종료/취소 → 개인정보 요청/최대30일 보존 검토 → ADMIN 정책 승인·목적 달성·법적 유보 없음 확인 → 파일 비공개 → 파일 삭제(실패 시재시도) → 학습 개인정보 정리·감사 증빙 보존. 자동 금융 확정/환불 송금 없음. [운영 전 승인 조건](home-exam/ACTIVATION-GATES-20261029.md).

## 홈페이지 승인 홍보 영상과 세븐 사진 (2026-10-29)

본문 첫 콘텐츠는 사용자 제공 20초 홍보 영상이다. `app.home.exam-promo-path`의 기본값은 2026-11-20부터 반 모집 광고 `/video/landing/f2r-class-ad-20261120.mp4`이며(이전 기본값 `/video/landing/f2r-exam-remotion-v3-20261029.mp4`는 파일만 보존) 빈 값으로 명시하면 슬롯을 표시하지 않는다. 원격·경로 이탈 URL은 거부한다. 기존 서수니 등장 후 재생 방식은 사용자 지시에 따라 첫 화면 재생으로 대체했다.

무음·인라인으로 한 번 재생하며 기본 영상 제어와 소리 버튼을 제공한다. 동작 줄이기 설정이면 자동재생하지 않고, 자동재생 차단 시 수동 재생을 안내한다. 오류 시 원본 영상 19초 프레임과 문의 링크를 유지한다. 화면 밖 이동·탭 숨김·캐릭터 선택 시 홍보 영상을 일시정지한다. 신청 및 계좌 공개 활성화와 무관하다.

세븐 선택 사진과 영상 포스터는 사용자 제공 PNG 원본을 사용한다. 캐릭터 MP4·서수니·6개 메뉴·인사 및 안내 흐름은 유지한다. 배포·기존 미디어 덮어쓰기를 수행하지 않는다.

## 사이트 신청 응답 복구 (2026-10-31)

### 접수 알림에서 관리자 처리 화면으로 이동 (2026-11-11)

새 접수 저장 → 기존 outbox → 설정된 관리자 이메일·문자 수신처로 최소 안내와 접수별 링크 발송 → 링크 열기 → ADMIN 로그인 → 해당 접수 상세 자동 표시. 비로그인 상태에서는 로그인 후 원래 접수 경로로 복귀하고, 일반 회원은 관리자 화면에 접근할 수 없다. 무료 클라우드리뷰 신청과 정식 신청·문의에 같은 연결을 적용한다.

관리자 접수 관리의 `접수 알림 설정`에서 수신처와 네이버 메일·SOLAPI 인증정보를 비공개 저장한다. 수신처만 저장한 상태는 `발송 서비스 연결 필요`이며 발송 성공으로 표시하지 않는다. 연결 후 새 접수부터 60초 주기 worker가 처리하며, 연결 전 과거 내역을 일괄 발송하지 않는다. 네이버 앱 비밀번호·SOLAPI 등록 발신번호·API 인증정보가 필요하다. `저장된 수신처로 테스트 알림 보내기`는 실제 발송을 요청하며 공급자 접수와 실제 수신을 구별한다. 문자 결과 불확실 시 서비스 발송 내역을 확인한 뒤 관리자 재시도한다.

(2026-11-23부터 홈에는 맞춤문제 신청 버튼이 없다. 신청 화면은 `/exam-service` 주소로 직접 연다 — 아래 「공개 홈 서비스 도입 문의」.) 홈페이지 맞춤문제 CTA → 기존 로그인 후 `/exam-service` → 연령/보호자 확인 → 필수 정보·선택 자료·개별 동의 → 기존 접수/알림 outbox 원자 저장 → 접수번호 보존 → 같은 신청에 선택 자료 업로드. 자료 실패 시 실패 자료만 재시도한다. 네트워크 응답 유실은 동일 멱등키로 본인 접수를 복구하고, 보조 조회 실패로 새 신청을 만들지 않는다. 접수 저장/자료 검사/SMTP 수락/담당자 수신 확인은 독립적으로 표시한다. 기존 수정·취소·수동 입금·4회 전달 흐름 유지. [증거와 운영 미검증 범위](operations/exam-intake-20261031/README.md).


### Wiki 사이드 메뉴와 복습 과제 (2026-10-31)

`/wiki`는 왼쪽 메뉴와 오른쪽 콘텐츠 패널로 나눈다. 홈/복습/이번 회차 해설/원본/분석/학습 자료/Wiki Thread/한 줄 인사를 hash 메뉴로 선택하며, 모바일에서는 메뉴를 접는다. 학년 탭은 자료 목록에 공통 적용한다. 복습 과제는 기존 분석 자료 목록에서 제목에 `복습` 또는 `자습`이 있는 자료를 찾아 검색·열람한다. 로그인한 회원만 기존 다운로드 API로 HTML을 받아 sandbox iframe에서 열고, 메뉴·학년 변경/닫기 시 파일 URL과 진행 중 열람을 정리한다. 업로드·수정·삭제는 기존 ADMIN API를 재사용한다. 자료 관리 UI는 `수정`과 `삭제` 두 버튼이며 삭제는 기존 soft-delete를 사용한다. 완전 삭제 API는 이 공개 위키 카드에서 노출하지 않는다.


커뮤니티 메뉴와 3개 게시판 미리보기는 사용자 요청으로 허브에서 제거한다. 기존 게시판 경로와 저장된 글은 삭제하지 않는다. 관리자 업로드 모달에서는 파일 선택 대신 전체 HTML 직접 입력을 사용할 수 있으며, 동일한 multipart 문서 업로드 API·검증·권한을 그대로 적용한다.

## 모의고사 Wiki 복습 과제 열람 (2026-11-01)

`복습 과제 → 학년 선택 → 2026년 10모 문항 번호(20~24, 29~40, 41~42) → 사이트 내 HTML 문제·정답·해설` 순서다. 자료 검색을 요구하지 않으며, 문항 번호는 오름차순으로 표시한다. `← 2026년 9모` 버튼은 같은 학년의 9모 자료로 전환하고 `2026년 10모 →`로 돌아온다. 이전 검토본/편집 시안은 학습 목록에서 제외한다.

복습 HTML은 인증된 기존 파일 API 응답을 sandbox iframe에서 열며 다운로드 링크로 이동하지 않는다. 분석 목록에서 복습 HTML을 눌러도 `/wiki?grade={학년}&month={9|10}&question={번호}#review`로 이동한다. `question`이 없는 월별 통합 자료는 해당 월 목록에서 선택한다. API 실패 시 번호를 유지하고 재시도를 제공한다. 기존 서버 인가와 관리자 수정·숨김 삭제 정책을 유지하며 API·DB 계약 변경은 없다.



### 문의·신청 간소화 (2026-11-01)
- 새 신청은 APPLICATION으로 접수하며 접수 종류 선택을 제거한다. 학교 → 학교/학원, 추가 요구사항 → 출제시 요구사항.
- 시험일·기출 보유·문제 유형·난이도·시험 범위는 새 신청에서 입력하지 않으며 서버 필수 검사에서도 제외한다. 기존 접수의 해당 값과 문의 API는 보존한다.
- 기출 시험자료 업로드는 출제시 요구사항 바로 위에 배치한다. 파일당 10MiB, 접수당 최대 20개·200MiB. 동의와 관리자 열람 권한은 유지한다.
- 사용자 요청에 따라 연령 선택과 입력 잠금을 제거한다. 연령을 임의로 성인으로 지정하지 않으며 기존 UNDER14 접수의 보호자 검증은 유지한다.

- 2026-11-01 추가 간소화: 시험지 형식 입력을 제거하고 선택 JPEG/PNG 로고 첨부로 교체한다. 서버는 format을 필수로 요구하지 않는다. 로고는 기존 비공개 자료 제출·동의·검사 경로를 재사용하며 파일명 시험지로고-로 식별하고, 로고 포함 총20개·파일당10MiB 제한을 적용한다.


### 홈페이지 메뉴형 작업 공간 (2026-11-01)
- 왼쪽 메뉴 순서: 홈 → 맞춤문제 신청 → 모의고사 위키 → 영어 복습 게임 → AI AGENT → 대시보드 → 빌드잇 차트 → 이용 안내. 오른쪽에는 선택한 메뉴의 기존 콘텐츠만 표시한다. 기존 서비스와 로그인·권한 경로는 그대로 유지한다.
- PC 사이드바, 900px 이하 접이식 메뉴. hash deep link·뒤로/앞으로·현재 메뉴 표시·Escape 닫기·본문 포커스를 지원한다. 기존 #exam-contact 등 내부 앵커도 해당 패널을 연다. JS 실패 시 기존 콘텐츠와 링크를 모두 읽을 수 있다.
- 패널 이동 시 영상 일시정지 및 게임 iframe 정리. 신청은 기존 /exam-service, 대시보드와 차트 등 실제 화면 진입은 기존 경로로 이동한다.
- 홈 상단 작은 공지 띠: 10월31일 압구정중3 기출문제 적중률 분석 리포트(#hitCase), 11월1일 모의고사 위키 지문 복습 문제 업로드(/wiki#review). 연속 가로 이동, hover·포커스·버튼으로 정지, reduced-motion에서는 정지된 전체 문구를 표시한다.

### 홈페이지 순환 배너 (2026-11-01)

홈 상단은 맞춤문제·모의고사 위키·영어 복습 게임·AI AGENT 4개 배너를 6.5초마다 순환한다. 이전/다음·직접 선택·재생/일시정지를 제공한다. 마우스·키보드 접근과 비활성 탭에서는 전환을 멈추며, 동작 줄이기 환경은 수동 전환으로 시작한다. 기존 왼쪽 메뉴와 신청 활성화 조건·영상·적중 사례·권한은 유지한다. 외부 사이트의 이미지/문구/코드는 복제하지 않는다.

### 클라우드리뷰 무료신청 (2026-11-11 명칭 변경)
홈 첫 배너와 무료 신청 버튼은 클라우드리뷰 무료신청 → `/exam-service?sample=1`로 연결한다. 기출·수업자료를 접수하면 운영자가 첫 페이지 또는 1장을 직접 제작해 제공한다. 자동 생성이나 무료 2주 상품이 아니다. 기존 INQUIRY 접수의 `inquiryType=FREE_SAMPLE`으로 저장하고 가격0원·1회 스냅샷을 사용한다. 유료 이용·환불 약관 동의와 입금을 요구하지 않으며 정식 상품은 별도 신청(2주·주2회·총4회·160문항·2만원)이다. 자료 업로드·개인정보 동의·관리자 확인·기존 이메일 outbox를 재사용한다. 샘플/정식 중복 방지 키는 분리한다. 신규 객체 CRUD나 DB 변경 없이 기존 접수 관리 기능을 재사용한다.

## 내신위키 통합 작업실 (2026-11-04)

`/problem-generator/wiki/index.html` 상단에서 문제·자료 업로드, MCP 문제 만들기, 문법문제은행, 영어 수학 교과서를 전환한다. `?section=mcp|grammar|originals`로 바로 연다. 방문한 패널은 마운트를 유지하여 미저장 입력을 보존한다. 별도 제작소는 `/naesin-production-studio`에서 열 수 있다.

### 영어 수학 교과서 원문 자료실

내신위키 상단의 **영어 수학 교과서**(`?section=originals`)에서 영어·수학과 중1~고3을 고른다. 교과서 원문은 교과서·출판사·저자별 페이지에서 단원순으로, 모의고사 원본은 시험별 페이지에서 시행 연도·월순으로 찾는다. 수학 단원별 문제도 교과서와 단원으로 찾을 수 있다. 각 페이지에서 여러 원본 파일을 한 단원이나 한 회차에 등록할 수 있다.

고1~고3 영어 모의고사는 2018~2026년 시행연도를 고른 뒤 전국연합학력평가 또는 고3 수능 모의평가를 연다. 회차별 문제지와 듣기 MP3를 함께 등록할 수 있고 EBSi 기출문제로 이동할 수 있다. 기존 회차는 전체 연도에서 찾을 수 있다.

기존 인증된 Workspace의 교과서 DB와 원본 다운로드를 사용한다. 새 자료는 과목·종류를 지정해 원본 바이트로 저장한다. 같은 칸의 동일 파일을 다시 보내면 저장된 자료를 재사용한다. 제목이나 파일명에서 본문임을 확인할 수 있는 기존 영어 파일도 표시한다.

### 내신위키 개요 간소화 (2026-11-04)
내신위키 홈의 오답 복습 카드·오답 등록/사진복원 버튼·오답 건수·FINAL/직보 오답 목록을 제거한다. 오답 API·기존 데이터·별도 학생 기능은 변경하지 않는다. 주간 회차 자료와 수업 인사이트는 접기/펼치기로 제공하고, 자료 모으기·수업 기록·문제 준비·시험 준비를 우선 배치한다.

사용자 첨부 기준 추가 간소화: 시험 Context 요약 카드와 문제 준비(STEP 3)·시험 준비(STEP 4) 영역 전체도 홈에서 제거한다. 학교/시험 선택, 자료 모으기, 수업 기록 및 상단 문법문제은행·내신제작소는 유지한다. 데이터와 기존 제작 API는 변경하지 않는다.

학습자료 및 기출 업로드 파일 선택은 HTML·PDF·HWPX·DOCX로 통일한다. 학교 프린트는 HTML 붙여넣기 외에 원본 업로드만으로도 저장할 수 있다. DOCX는 OOXML 컨테이너를 검증한다. AI 작업기록의 MD/TXT 경로는 작업 로그 용도로 유지한다.

### 내신위키 하단 AI 입력창 제거 (2026-11-04)

Wiki 공통 하단의 BuildIt Assistant 입력창·첨부·대화 패널을 제거했다. 화면별 문제 제작·자료 업로드·AI 설정과 외부 MCP 연결은 기존 경로로 이용한다.

## 학원이사와 메뉴 중심 대시보드 (2026-11-04)

대시보드는 메뉴 화면을 기본으로 열며 `#ai` 또는 AI 대화 펼치기로 작은 서수니·세븐 콘솔을 연다. 관리자 메뉴 맨 위와 대시보드 우선 업무 카드에서 학원이사로 이동한다. 자료를 일정/문서/공간/견적/로고/홍보로 등록하면 사진과 설명이 바로 보이며 수정·보관·보관 해제·이력 열람이 가능하다. 대화는 접힌 확장 영역에서 시작하고 최근 상담을 새 세션에 복원한다. 상담 결과는 초안이며 계약·명칭 신고·로고 확정·안내 발송을 실행하지 않는다.

학원이사 간소화: 이슈 선택 → 글 붙여넣기 또는 MCP 등록 → 원문 보존 + AI 핵심/미확정/다음 행동 → 같은 이슈에서 후속 대화. 긴 원문·수정 이력·예전 대화·조사 링크는 필요할 때 펼친다. `중요`로 시작하는 자료 제목을 해당 이슈 상단에 표시하며 실제 일정과 합의 여부는 운영자 입력을 따른다. 강남서초교육지원청/강남세무서 공식 링크는 항상 보인다. 조회 화면은 30초마다 새 MCP 글과 답변을 갱신하되 입력/편집 중에는 갱신하지 않는다.

### 모두의창업2기 문서 정리
관리자 메뉴 `학원이사 / 모두의창업2기` → 모두의창업2기 → 사업계획서 또는 활동보고서 → 받은 자료 목록/작성 초안 선택 → 오른쪽 본문 읽기 → 내용 수정·작성 → 서버 이력 보존. 수정과 보관·복원은 기존 ADMIN 정책을 사용한다. 원본 자료는 링크로 연결하며 작성본과 구분한다. 계획은 실적과 구분하고 확인되지 않은 금액·성과는 보완 항목으로 남긴다. 최종 공식 양식 편집과 외부 제출은 별도 작업이다. 학원이사 자료와 창업 문서는 섹션별로 분리해 표시한다.

## 학원 홈 운영 동선 (2026-11-11)

```
로그인(ADMIN·TUTOR) → /dashboard 학원 홈

- **코디로 바로 하기(2026-12-01)**: `/dashboard`의 "학부모 카카오톡" 아래 버튼 줄. 출결·채점·수강료·장부 수집·학부모 공지·문제 제작은 `https://claude.ai/new?q=<시작 문구>`로 클로드를 열고 같은 문구를 클립보드에 복사한다(처리·승인은 클로드 + F2R 커넥터). 입시상담은 `/admissions/workspace`, 결제선생은 외부 링크. 화면 자체는 업무를 처리하지 않는다.
  ├ 재원생 n명 → AcademyCraft MBR-01 (같은 기준 전체 명단)
  ├ 다음 수업 배너 「출결부 열기」 → ATT-03?classId=&date=오늘 → 행에서 출석·지각·결석 저장 → 새로고침 유지
  ├ 오늘 수업(시간순) → 각 반 출결부
  ├ 학생 챙기기 → 미기록 반 출결부 / 답변 대기 문의 CNS-05?id=
  ├ 이번 주 중점 업무(ADMIN, 학원이사 노트 '중요' 과제) → /admin/academy-move · 관련 자료 원본
  └ 보조: 정보(/dashboard/info) · 재무(/ledger) · AI 업무 비서(/dashboard/assistant)
정보(/dashboard/info) → 자료 카드(제목·연관 업무) → 본문 읽기(원문) → 원본 파일
  └ 학생명단: 명단 반영 확인 → 보류 연결/제외(원장) · 추가 후보 → 학생 등록 초안 → 원장 승인 → 그 레코드로 연결
```

- **ADMIN(압구정에듀홀릭)은 학생 기준이 F2R 장부다**(사용자 결정 2026-11-11, 2026 진행표 학생·등원이 F2R에 있음): 재원생 수 = F2R 학생 원장 재원생(`/easy/students`), 오늘 수업·출결 미기록 = F2R 출결부 반·그날 명단, 「출결부 열기」 = `/easy/attendance?businessId=&classId=&date=`(출결부가 이 주소로 반·날짜를 바로 연다). 반에 시간이 없어도 최근 4주 등원 요일 기준 「오늘 오는 학생 n명」을 보여 준다. 상담은 F2R에 없어 AcademyCraft 그대로이며, AcademyCraft 학원 연결이 없어도 홈은 F2R 기준으로 열린다. TUTOR는 위 AcademyCraft 동선 그대로.
- 예전 `/dashboard#ai`·`?ask=`는 `/dashboard/assistant`로 옮긴다. AI 업무 비서의 초안·승인 절차는 바뀌지 않았다.
- 계약 상세: [API.md](API.md) 「학원 홈 · 정보 화면」, 스키마: [DOMAIN.md](DOMAIN.md) `academy_roster_student_links`.

### 대시보드 기능 복구 (2026-11-12)

`/dashboard` → 학생·반/수업·출결·상담·자료·장부·접수관리 직접 진입 + 기존 전체 업무 도구(`/dashboard/assistant#all`). ADMIN 공통 전체 메뉴로 기존 관리 화면을 유지한다. 장부 사업체를 고르면 기존 위젯 API의 실제 수납·지출·미수금/목록을 읽는다. 재원생 수는 기존 학생 원장 기준이다. 반/수업 링크는 F2R 출결 화면의 `tab=classes`로 반 관리를 즉시 열고, 일반 출결 링크는 기본 출결부를 연다. 기존 상세 업무의 권한·승인 절차는 유지한다. 요일별 학생 명단은 기존 진행표·출결 요약으로 채우며, 월~일 탭 → 학생 검색/반 선택 → 기록 보기 또는 수정 → 요일 저장 → 재조회 순으로 작업한다. 직접 고친 요일은 별도 사업체·학생 수정값으로 보존하고 새로고침·기존 자료 재조회 뒤에도 우선한다. 기존 자료 기준으로 되돌릴 수 있으며 원본 출결은 유지한다.

### 제공 자료의 주간 계획 적용

ADMIN 대시보드 → 기존 학생 요약 + `/weekly-plan` 병렬 조회 → 제공 진행표의 이번 주(월~일) 예정 일정으로 요일별 명단 구성 → 직접 수정한 학생은 저장된 수정값 유지. 이번 주 자료가 없거나 읽기 실패하면 최근 등원/반 요일로 표시하고 출처를 알린다. 원본의 미래 예정은 출결로 저장하지 않는다. 같은 이름이 여러 명이면 자동 연결하지 않는다.

## 맞춤문제 접수 관리자 업무 흐름 (2026-11-11)

`홈페이지 무료/정식 신청 → 기존 접수 저장 → 이메일 알림 → 네이버 메일 앱의 휴대폰 수신 알림 → 관리자 링크(?request=ID) → 신청·자료 확인 → 실제 입금 확인 → 제작 시작 → 계약 회차 순서대로 검수·전달 기록 → 처리 완료`.

접수 목록과 작업 상세를 나란히 배치하고 모바일에서는 세로로 전환한다. 무료신청·문의는 입금 및 유료 4회 제공과 구분한다. 접수 자료의 본문·신청 요구사항을 화면에서 읽으며, 발송을 마친 문제지·해설지의 전달 채널·내역을 기록한다. 계좌·이메일 연결·개인정보 정리는 일상 접수 목록 뒤의 설정 영역에서 관리한다. 운영 알림 설정이나 실제 고객 자료를 화면 개편 과정에서 변경하지 않는다.

## 바뀌는 입시 글 (2026-11-13)

```
입시상담 AI 첫 화면(/admissions/guide, 회원 /admissions/workspace) → 시작 버튼 아래 「바뀌는 입시」 카드(최신 3편)
  └ 글 카드 → /admissions/articles/{id} 본문(비로그인 가능, 공유 주소) · 「전체 글 보기」 → /admissions/articles
관리자 → /admin/admissions/articles → 새 글 추가(시리즈·회차·제목·요약·게시일·순서·공개·본문 HTML) / 수정 / 숨기기·다시 공개
```

- 위치: 첫 화면의 시작 버튼(성적으로 찾기·대학 알아보기·AI에게 묻기) **아래**에만 둔다. 상담 입력·대화 화면에는 넣지 않아 상담 이용을 가리지 않는다. 글이 없거나 조회 실패면 카드가 보이지 않는다.
- 상담 연결(2026-12-19): 입시상담 AI가 질문마다 공개된 글을 STEP6 「F2R 해설 글」로 찾아(최대 2편) 공식 근거와 나눈 참고 블록으로 쓰고, 출처에 글 주소를 단다. 공식 근거가 없으면 안내 뒤에 맞는 글 제목을 참고로 준다. 새 글은 게시일 0시(KST)부터 따로 색인 없이 반영된다. 상담 쪽에서 글을 읽는 곳은 조사 사다리(AdmissionsResearchService) 하나뿐이다(계약 테스트로 고정).

## 학부모 카카오톡

학원 대시보드 → 학부모 카카오톡 → 공지·홍보 작성 또는 AI 요청문 복사 → 연결된 ChatGPT·Claude에서 초안 저장 → 대시보드 목록 새로고침 → 문구 확인·수정 → 카카오톡 친구나 대화방 선택 → 카카오톡에서 공유. 홍보는 원장이 수신동의, 발신 학원과 수신거부 안내를 확인한다. 수신자 명단과 발송 이력은 F2R에 저장하지 않는다.

## 학원 업무 MCP 시험 원장 (2026-12-01)

(스테이징은 2026-12-10 폐지 — 운영 MCP에서만) MCP 별도 활성화 → 서버에 명시한 시험 원장 ID로 OAuth 로그인 → 현재 소유 학원·사업체 연결 확인 → `coord:draft` 및 `parent-notice:draft`에 별도 동의 → 자기 사업체의 가린 학생 후보 조회 → 동명이인은 사용자가 선택 → 출결/채점/수납 초안과 금액·대상 요약 표시 → 사용자 동의 → `f2r_confirm`에서 본인 작업·현재 소유권·학생 귀속·planHash·만료 재검사 → 기록. 동의 없는 연결·허용되지 않은 원장·타 학원 대상·타인 작업은 실행하지 않는다. 안내문은 초안만 저장하고 사용자가 직접 공유한다. 운영 개방은 보안 승인 후 별도 진행한다.

## AI 코디네이터 출결 (2026-11-19, 1단계)

휴대폰 Claude·ChatGPT 앱(F2R 커넥터, `coord:draft` 동의) → "김민수 학생 등원했어" → AI가 `f2r_student_search`(가린 이름·학년·반, 동명이인이면 사용자에게 고르게 함) → `f2r_attendance_mark`(초안, 그날 같은 기록이 있으면 ALREADY_RECORDED) → **AI가 대화에서 "김○수(중2) 등원 16:05, 기록할까요?"라고 묻고 사용자가 "응"이라고 하면 `f2r_confirm`으로 바로 기록**(화면 이동 없음, 2026-11-19 추가). 기록 뒤 10분 안에 "취소해줘"라고 하면 `f2r_undo`(출결 행은 superseded로 남음). 아래는 승인 화면을 쓰는 경우: AI가 승인 링크를 알려 줌 → `/admin/coord/approvals?id=…`(로그인 안 돼 있으면 로그인 후 복귀) → 실명·반·시각 확인 → [승인하고 기록] → 서버가 중복 재확인 후 출결부 기록·다시 읽어 확인 → 완료 표시(AI는 `f2r_job_status`로 확인). 30분 안에 승인하지 않으면 시간 초과로 기록하지 않는다. 거절하면 기록하지 않는다.

### 학생·반 말 명령 (2026-11-19)

"김민수 화목반으로 옮겨줘" → AI가 `f2r_student_search`·`f2r_class_list`로 학생·반 확인 → `f2r_class_change {action:MOVE}` 초안 → 대화에서 "김○수 · 월수 중2 → 화목 중2 반 이동, 이대로 할까요?" → "응" → `f2r_confirm` → 출결부 반 배정 변경 → 10분 안 "되돌려줘" → `f2r_undo`. 학생 등록·수정·퇴원(`f2r_student_change`), 반 만들기·배정·빼기·수업 요일(`f2r_class_change`)도 같은 흐름. 연락처·반 종료·삭제는 말 명령에 없다.

### 수강료 말 명령 (2026-11-19)

"이번 달 미납자 누구야" → `f2r_tuition_status {status:UNPAID}`(가린 이름·잔액) → "김민수 30만원 냈어" → `f2r_tuition_change {action:PAY, studentId, amount:300000}` → 대화에서 "김○수 · 2026-11 수강료 납부 300,000원 (누적 300,000원 / 청구 300,000원 → 완납), 기록할까요?" → "응" → `f2r_confirm` → 수납 원장 갱신 → 10분 안 "되돌려줘" → `f2r_undo`(이전 납부액). 청구 등록은 `action:BILL`. 실제 결제·송금·수납 삭제는 하지 않는다. 손익은 `f2r_ledger_summary`.

### 학부모 안내 말 명령 (2026-11-19)

"이번 주 결석한 학생 학부모님께 보충 안내 써줘" → AI가 출결·수납 사실을 조회(`f2r_attendance_check`·`f2r_tuition_status`, 가린 이름) → 문구 작성(학생 실명·연락처 없음) → `save_parent_notice_draft`(초안만) → AI가 `shareUrl`을 줌 → 사용자가 누르면 `/dashboard/parent-notices?draft=…`에서 그 초안이 바로 편집·공유 칸에 뜸 → 문구 확인 → **사용자가 카카오톡 공유 버튼을 눌러 받는 학부모를 직접 고름**. 자동 발송 없음. 지난 초안은 `list_parent_notice_drafts`.

### 학생부 말 명령 — 수업 기록·채점·오답 (2026-11-19)

1. "오늘 김민수 능률 3과 40~45쪽 했고 숙제는 반만 해 왔어, 다음 숙제 46~47쪽" → `f2r_student_search` → `f2r_record_change {action:LESSON}` → "김○수 · 2026-11-20 수업 기록 · 수업 범위: … / 숙제: 일부 해 옴 / 낸 숙제: …, 이대로 할까요?" → "응" → `f2r_confirm` → `easy_lesson_records`.
2. 채점된 답지 사진을 대화에 올림 → Claude가 틀린 번호(빨간 표시)를 읽고 유형·이유·피드백 정리(읽기 어려운 번호는 묻는다) → `f2r_record_change {action:GRADING}` → 확인 → `f2r_confirm` → `easy_grading_records` → `result.linkUrl`을 누르면 `/easy/records`에서 그 채점 기록이 열리고 「채점된 답지 사진 올리기」로 사진 저장.
2-1. **채점 전 업로드 → Claude 채점 (권장)**: 원장이 학생부 화면 「채점 준비」에서 날짜·분야·교재를 적고 만든 뒤 문제지·정답지·학생 답안 사진을 종류별로 올림(PENDING) → 휴대폰 Claude에게 "김민수 채점해줘" → `f2r_grading_pending` → `f2r_grading_photos`(사진을 이미지로 받음) → Claude가 정답지와 대조(없으면 직접 풀고 불확실한 문항은 '확인 필요')해 **틀린 문항·이유·피드백을 대화에 바로 알려 줌** → `f2r_grading_save`가 표시한 가린 이름·학년·반·과목·날짜를 원장이 확인 → `f2r_confirm`으로 기존 학생부 행에 저장(GRADED). 이미 동일한 결과이면 추가 저장 없이 학생부 링크 반환 → `f2r_student_book`을 근거로 `f2r_weakness_save`(약점 정리 갱신).
2-2. **등록된 교재 답안지로 바로 채점 (2026-12-25)**: 답안지 사진을 한 번 등록(`f2r_textbook_save`, 번호와 정답만) → 이후 학생 문제지 사진만 보내면 `f2r_student_search` → `f2r_textbook_find`(교재·단원) → `f2r_textbook_grade`가 승인 없이 학생부에 올림 → 점수·틀린 번호·확인 필요한 번호를 알려 줌 → 잘못 올렸으면 10분 안에 「취소」(`f2r_undo`). 교재나 단원이 확실하지 않으면 올리지 않고 묻는다. 책의 정답 칸과 해설이 서로 다른 문항은 정답을 「⑤ 또는 ③ (문제를 보고 확정)」처럼 등록해 두고, 문제지가 들어오면 Claude가 풀어 정답을 하나로 고친 뒤 채점한다. 코디 앱의 「○○ 채점」 사진 카드(`CodiWorkAgent`)는 아직 등록된 답안지를 쓰지 않고 승인 카드를 거친다.
3. 학생부 화면·`f2r_student_book`: 최근 출결 + 약점 정리 + 수업 기록 + 채점 기록 + 오답 유형별 횟수. 원장이 "김민수 그동안 기록 보여줘"라고 하면 Claude가 요약하고 `bookUrl`(학생부 화면 링크)을 준다. 출결부 학생 이름을 누르면 학생부로 간다. 수정·삭제는 관리자 화면에서(말 명령은 10분 안 되돌리기).

### 학원 PC 작업 — 휴대폰으로 맡기고 PC의 Claude Code가 처리 (2026-11-19)

1. 휴대폰 Claude: "신구중2 2학기 기말 예상문제 40문항 맡겨줘" → `f2r_pc_task_request {type:EXPECTED, …}` → 대기(`queued`, 기본 preferredWorker=CLOUD).
2. **기본(클라우드)**: 원장이 휴대폰 Claude 앱 → Code → 새 세션에서 "F2R 대기 작업 처리해줘(worker=CLOUD)" → `f2r_pc_task_list(worker=CLOUD)` → `f2r_pc_task_claim`(`running`). 설치 없음.
3. **학원 PC 선택**: "학원 PC에 맡겨줘" → preferredWorker=ACADEMY_PC. 학원 PC 세션(`tools/f2r-pc/start-f2r-pc.bat`로 켠 `claude remote-control`)에서 처리. 30분 안에 가져가지 않으면 다른 기기가 가져갈 수 있다.
4. 제작: 내신 Wiki `get_final_context` → 그 학교 최근 기출의 발문·선택지·편집·부호를 그대로, 기존 학습지 HTML을 모델로, 첫 페이지 F2R 로고 → `outputs/<jobId>/`.
5. 검수: 만든 세션이 아닌 새 세션 1곳(2026-12-09 원장 지시로 3곳 → 1곳. 2026-11-22~12-09는 3곳, 그 전 2곳)이 먼저 `f2r_pc_task_brief`로 **제작 지시서(md)**를 끝까지 읽고(briefHash 필수),(`claude -p "F2R 검수 jobId=… reviewer=REVIEW-1"`, `REVIEW-2`, `REVIEW-3`)이 기출 대조·모델 반영·원장 요구·로고를 확인하고 `f2r_pc_task_review`. FIX면 고친 뒤 다시 3곳.
6. 검수 통과 → 원장님께 알림 → 동의 → 내신 Wiki 저장(confirm_token) → 원장 지시(publishDigital)가 있으면 디지털 모의고사 탑재 자료 준비(실제 탑재는 개발 PR + 배포 승인) → `f2r_pc_task_finish`(DONE은 검수 PASS 3곳이 없으면 거절).

### 제작 공장 — Claude와 함께 문제 제작 (2026-11-22, `/dashboard/factory`)

공정(모든 자료 공통): ① 기출 분석 → ② 시험범위 자료(공인시험은 기출 업데이트) → ③ 변형·유사 문제 제작 → ④ 검수(만든 세션이 아닌 세션 3곳) → ⑤ 검수 후 수정 → ⑥ 게시(학생 풀이 페이지). 위 「학원 PC 작업」 대기열을 그대로 쓰고 화면을 얹었다.

1. 원장이 `/dashboard/factory` → 「제작 요청」: 과목·시험 구분(9종), 학교·학년·시험, 시험 범위 쪽수 구간(여러 줄), 기출·시험범위 자료 위치, 자료 종류·문항 수, 문항 표시, 지시 → 대기열(`queued`). Claude 대화에서 `f2r_pc_task_request`로 맡긴 작업도 같은 판에 보인다.
2. 화면이 건네는 문장을 Claude 세션에 붙여 넣는다 → 세션이 `f2r_pc_task_claim`(① 시작) → `f2r_pc_task_stage` SCOPE(②) → DRAFT(③) → REVIEW(④).
3. ④ 검수: 화면이 남은 검수 수만큼 검수 세션용 문장(REVIEW-n)을 건넨다. 통과 수 n/3과 검수 의견이 화면에 쌓인다. FIX가 나오면 ⑤(검수 후 수정), 제작 세션이 고치고 다시 REVIEW를 남기면 ④ 0/3부터.
4. 3곳 통과 → ⑥ 「원장 확인·저장 대기」 → 세션이 원장 동의를 받아 저장하고 `f2r_pc_task_finish` → 「게시 대기」.
5. 원장이 화면에서 「게시 승인」 → 「탑재 대기」 → 탑재는 둘 중 하나: ① 게시용 파일을 골라 「학생 페이지에 올리기」(내신 영어 글 문항, 바로 게시됨) ② 개발 PR로 올린 뒤 「게시됨으로 표시」(그림 문항·다른 구분, [lesson-prep/FACTORY.md](lesson-prep/FACTORY.md) §5). 잘못 눌렀으면 「게시 내림」(화면에서 올린 회차는 학생 페이지에서도 내려감).
6. 단계 판정은 작업 상태와 기록(`coord_job_events`)만으로 한다(`FactoryStage`). 취소·실패는 공정 밖.

### 원장 계정 말 명령 — LMS·홈페이지 (academy:manage, 2026-11-19)

- "중2 문법 3과 강의 공개해줘" → `academy_lms_overview`로 콘텐츠 확인 → `academy_lms_change {action:PUBLISH, contentId}`(1차: 실행 안 함, summary·confirm_token) → "「3과 관계대명사」(중2 문법) 공개, 할까요?" → "응" → 같은 값 + `confirm_token` → 공개. 수강 허용·회수도 같은 흐름(`academy_lms_enrollments`로 학생 확인, 이름은 가림).
- "홈페이지 상담 안내 문구를 겨울특강으로 바꿔줘" → `academy_homepage_read`(작업본·revision) → `academy_homepage_draft {revision, texts:{ctaTitle:…}}` → **작업본에만 저장** → AI가 미리보기·편집기 링크를 줌 → 원장이 편집기에서 직접 「게시」해야 공개.


## 2027 수능 영어 모션 해설 (2026-11-19)

1. 홈 첫 화면 오른쪽(홍보 영상 아래) 「2027 수능 영어 해설」 카드: 문제 → 노란 근거(형광이 그어짐) → 정답 카드가 뒤집히고 해설이 올라옴 → 다음 문항(자동). 멈춤·이전·다음 버튼. 이 카드의 맞춤문제(2주 4회 160문항) 안내·신청 버튼은 2026-11-19 사용자 지시로 삭제(맞춤문제 신청은 대표 배너·메뉴·신청 구역에 남음).
2. 「45문항 모션 해설」 → `/csat/2027-english`: 번호판에서 문항을 고르고 「근거 보기 → 정답 보기 → 해설 보기 → 다음 문항」 버튼(또는 Space)으로 한 단계씩. 자동 넘김 선택 가능. 맨 아래 빠른 정답(눌러서 보기).
3. 「PDF 무료 다운로드」: 로그인했으면 바로 내려받고, 안 했으면 네이버 로그인 → 해설 화면으로 돌아와 자동으로 내려받는다.
4. 확정 정답 발표 뒤 바뀐 문항이 있으면 새 PDF로 `scripts/csat/build_csat_2027_english.py`를 다시 돌려 자료와 PDF를 바꾼다.

## F2R 웹앱(PWA) — 휴대폰 홈 화면 아이콘 (2026-11-19)

안드로이드 앱 대신 웹앱으로 시작한다(사용자 결정). 관리자 휴대폰에서 `https://feel2real.co.kr/easy/app` → 「홈 화면에 추가」(안드로이드 크롬은 「지금 홈 화면에 추가」 버튼, 아이폰 사파리는 공유 → 홈 화면에 추가) → 홈 화면의 F2R 아이콘으로 바로가기 화면이 앱처럼 열린다.

- 바로가기(`/easy/app`, ADMIN, 비로그인은 로그인 후 복귀): 학생부 · 채점 준비(`/easy/records#prep`) · 출결부 · AI 요청 확인 · 수강료 · 학부모 안내 · 렌즈 찾기(`/easy/exam-security/lens`) · Claude로 말하기(claude.ai).
- PC에서는 업무 대시보드(`/dashboard`) 「장부·운영」 묶음의 「원장 휴대폰 앱(이지 앱)」 링크로 들어간다(ADMIN에게만 보임).
- 학생부 채점 기록의 「📷 찍어 올리기」는 카메라를 바로 연다(`capture=environment`), 「사진 고르기」는 앨범에서 여러 장.
- `manifest.json`(이름 F2R 학원 관리, 시작 `/easy/app`, 아이콘 192·512) · `sw.js`(범위 `/`) · `offline.html`은 로그인 없이 받는다(개인 자료 없음).
- service worker는 **학생 기록·장부를 휴대폰에 저장하지 않는다**: 모든 요청을 네트워크로 보내고, 화면 이동이 인터넷 끊김으로 실패하거나 앞단이 502·504(배포 중 재시작)를 줄 때만 `offline.html`을 보여 준다. 이 안내는 5초마다 같은 주소를 스스로 다시 연다(2026-12-12, 코디 앱도 같은 service worker를 쓰므로 날 것의 502 화면이 남지 않게).

- 코디 앱(휴대폰 앱) 안에서 F2R 화면(학원 관리 홈·승인함·학생부·출결부 등)을 열면 맨 위에 「‹ 코디로 돌아가기」(`/js/codi_way_back.js`, `/codi`)가 붙는다. 코디 앱은 안드로이드 뒤로 가기로 앞 화면에 돌아가지 못하므로 이 줄이 유일한 복귀 길이다. 학원 관리 홈 머리말은 「말로 시키는 일은 코디에게 하세요」이고 첫 칸이 「코디와 대화」(`/codi`)다.
- 화면 이동 중 서버 오류(400·401·403·500 등, `Accept: text/html`인 GET)는 빈 본문 대신 같은 상태 코드의 한국어 안내 화면(`error/page`, text/html)으로 답한다. 안내와 404 화면에는 「코디로 돌아가기」(`/codi`)가 있다. API(`/api/**`)·정적 파일·fetch는 지금처럼 빈 본문 상태 코드만 준다(2026-12-13: 빈 403이 코디 앱 WebView에서 「웹페이지를 사용할 수 없음 · net::ERR_INVALID_RESPONSE」로 남아 앱을 껐다 켜야 했다).
- 코디 Android 앱 0.4.22(29)부터: 우리 서버 화면(메인 프레임) 열기가 네트워크 오류이거나 그릴 수 없는 오류 응답(HTML 아님)이면 앱 안의 「화면을 열 수 없습니다」(`load-error.html`, 「다시 시도」·「코디로 돌아가기」)를 연다. 502·503·504는 기존 연결 안내(`offline.html`, 자동 다시 연결), 서버가 준 HTML 오류 화면은 그대로 둔다. 이 안내에서 안드로이드 뒤로 가기는 실패한 화면이 아니라 코디 대화(`/codi`)로 간다.
- 알림(푸시)은 없다 — 필요해지면 안드로이드 앱(2단계)에서 검토.

## F2R 시험 보안 검사대 — 렌즈 반사 찾기 시연 (`/easy/exam-security/lens`, 설계 단계)

- ADMIN 전용(`/easy/**`). 원장 휴대폰 앱 첫 화면(`/easy/app`) 「렌즈 찾기」 타일 → 안드로이드 크롬에서 [카메라 켜기] → [렌즈 찾기].
- 플래시를 끔·켬 3번 바꿔 찍어, 켰을 때만 작게 빛나는 점 중 2번 이상 같은 자리에 나온 것에 원을 그린다. 결과는 '의심 없음 / 확인 필요'만 표시한다(판정 아님).
- 플래시 조절을 못 하는 브라우저(아이폰 사파리 등)는 안내만 하고 [렌즈 찾기]를 막는다.
- **서버 호출·저장 없음**: API를 부르지 않고 사진·영상을 저장하지 않는다(`src/test/js/exam_security_lens.test.js`가 확인). 시험 기록 API·표는 [exam-security/DESIGN.md](exam-security/DESIGN.md) 8장의 설계만 있고 아직 구현하지 않았다.

## 예비고1 디지털 영어 모의고사

홈페이지의 모의고사 표와 공개 시험 선택 화면에서 1·2·3부를 고른다. 1부는 독해·어휘 회차, 2부는 실전 독해 22회, 3부는 어법 단원과 마무리 종합 모의고사로 연결된다.

6부(고2 실전 독해 모의고사)는 2부와 같은 흐름이다. 구성 목록에서 6부를 열어 회차를 고르고, 로그인한 뒤 독해 18~45번 28문항을 45분 안에 풀어 제출하면 어휘 50문항(문항당 5초)이 이어진다. 채점 화면은 전체 문항을 보여 주며 문항마다 문제지 그림 위에 정답 근거(노랑)와 정답(파란 테두리)을 표시하고 해설을 붙인다. 전체 문제지 PDF는 관리자에게만 보인다.

3부에서는 CH 1~10의 단원별 시험 두 세트 또는 마무리 종합 10회에서 시험을 선택한다. 로그인한 뒤 시험 시작을 누르면 서버가 현재 문항과 남은 시간을 반환한다. 문항마다 20초 안에 답을 선택하면 다음 문항이 바로 시작된다. 시간이 지나면 해당 문항을 미응답으로 확정한다. 같은 브라우저 세션에서 이어 풀 수 있다. 20문항이 끝나면 정답·미응답과 문항별 해설을 확인하고, 전체 문항을 다시 보거나 같은 시험에 다시 응시할 수 있다.

관리자는 각 회차·단원의 응시 화면에서 문항별 PDF 다운로드를 열 수 있다. 독해, 어휘, 어법 문항을 개별 문제지로 받으며 공통 지문이 있는 독해 문항은 지문을 함께 받는다.

## 수업 준비 › 학습지 (2026-11-22)

업무 대시보드(`/dashboard`) 「자료·문제 제작 › 학습지」에서 들어간다.

1. **목록** `/dashboard/worksheets`: 사업체를 고르고 우리 학원 / 내 학습지 / 즐겨찾기 / F2R 기본 자료 / 휴지통을 오간다. 줄마다 보기·인쇄, 배정, 즐겨찾기, (만든 사람·관리자) 고치기·휴지통으로.
2. **만들기** `/dashboard/worksheets/edit`: ① 범위 고르기(출처 → 학교·학년 → 회차·단원 → 유형 → 난이도 → 문항 수. 고를 때마다 남은 문항 수 표시, 여러 범위에서 나눠 뽑기) → ② 문항 편집(순서·바꾸기·빼기·문항 펼쳐 보기) → ③ 저장(이름·설명·자료 상태). 저장하면 보기 화면으로 간다. 「F2R 기본 자료」의 「이 범위로 만들기」는 그 범위가 골라진 채로 ①을 연다.
3. **보기·인쇄·배정** `/dashboard/worksheets/view`: 2단 문제지와 정답(선택)을 인쇄하거나 PDF로 저장한다. 관리자는 아래에서 반 또는 학생을 골라 배정하고, 학생마다 시작 전 → 진행 중 → 완료를 바꾸거나 뺀다. 원장 계정에는 배정 영역 대신 안내 문장이 보인다.
4. **휴지통**: 지운 학습지를 복구하거나 영구 삭제한다. 배정된 학생이 있으면 영구 삭제가 거절된다.
5. **자료실** `/dashboard/worksheets/library` (2026-11-23): 탭 내신 대비·수능 영어·iBT·SAT·TOEIC·예비고1 어법에서 묶음을 미리 보고 「이 자료로 학습지 만들기」. 「내신위키 자료」 탭(`?tab=wiki`)은 시험(학교·학년·연도·학기·시험)을 골라 내신위키에 올린 기출·학교 프린트·기출 분석·완성본을 열고, 「기출·시험범위 자료 올리기」로 같은 시험 Context에 바로 올린다.
6. **제작 공장 자료 고르기**: `/dashboard/factory` 제작 요청에서 학교 시험 구분이면 「내신위키에서 고르기」로 같은 시험의 자료를 「기출 자료」·「시험범위 자료」 칸에 채운다.

## 제작 공장 → 학생 풀이 페이지 게시 (2026-11-22)

제작 세션이 디지털 모의고사 시험 묶음을 내고(`f2r_pc_task_exam_submit`) → 검수 세션 1곳이 같은 묶음으로 검수 → 작업 완료 → 원장이 `/dashboard/factory` 자세히 창에서 「게시 승인」 → 학생 풀이 페이지(내신 `/naesintest`, 국어·수학·사회·과학 `/learn?tab=…`)에 바로 올라간다. 「게시 내림」은 학생 페이지에서 내린다(기록은 남음). 수능·iBT·SAT·TOEIC 세트는 탑재 PR 절차 그대로.

## 코디 인강 제작 (2026-12-02, `kind=LECTURE`)

1. 원장(또는 학원 원장)이 클로드 앱 코디에서 "덕명중 L5 관계대명사 20초 인강 만들어줘" → `f2r_lecture_request`(상태 `conti`).
2. 코디와 장면별 콘티(시간·화면·내레이션)를 정하며 `f2r_lecture_conti_save`로 버전을 쌓는다(합계 시간 ±30% 검사).
3. `f2r_lecture_order`(토큰 없이) → 예상 분량·요금(인강 분) + 이번 달 한도 현황(`quota`) 고지 + confirm_token → 원장 동의 → 같은 토큰으로 다시 승인. 이때 **학원별 월 한도**를 검사해(이번 달 확정+예약 + 이번 예상 길이 ≤ 한도) 통과하면 예상 길이를 예약하고 `approved`(렌더 대기)로, 넘으면 승인을 거절(상태 `conti` 유지). 한도는 `academies.lecture_minute_limit`(미설정 시 설정 기본 60분, 0 이하·내부 계정은 무제한). 승인 전에는 GPU·요금·예약 없음. 승인 뒤 콘티를 고치면 승인 무효(재승인)이며 예약도 환원.
4. F2R 렌더 작업자(관리자)가 `f2r_lecture_claim`(→`running`) → 콘티대로 렌더((가) 칠판형: 칠판·분필·내레이션·마스코트) → `f2r_lecture_finish`(DONE, `https://feel2real.co.kr/` 링크 + 실제 길이).
5. 완료 시 요청자 이메일·앱으로 링크가 가고(문제제작과 같은 전달), 실제 길이가 사용량(인강 분)으로 확정되고 승인 때 잡아둔 예약은 환원된다. 실패는 요금 차감 없이 사유만(예약 환원). 콘티·승인 상태는 `f2r_lecture_cancel`로 취소(승인 상태면 예약 환원).

전용 도구 전(`f2r_lecture_*` 배포 전)에는 문제제작 대기열(`f2r_pc_task_request type=OTHER`)로 대신 돌렸다(2026-12-02 시연).

## 학생이 문제 푸는 페이지 (`/learn`, 2026-11-22)

홈 상단 「학습 콘텐츠 › 문제 풀기」 또는 전체 메뉴 「③ 학습 콘텐츠」에서 들어간다. 위쪽 탭(내신 · 수능 · iBT · SAT · TOEIC · 국어 · 수학 · 사회 · 과학)을 고르면 그 안의 시험·세트가 표로 나오고, 「풀기」를 누르면 응시가 만들어져 기존 풀이 화면으로 바로 간다(내신·타과목 = 디지털 모의고사, iBT·TOEIC = 공통 시험 화면, SAT = 전용 화면, 수능 탭의 예비고1 모의고사 = 회차를 고르면 그 회차 화면). 비회원이 누르면 로그인 안내가 뜨고 로그인 뒤 보던 탭으로 돌아온다. 학년·학교 거르기는 내신 탭 안에 있다. TOEIC 탭은 많이 틀리는 Part 5·6 어휘·어법과 Part 7 끝부분(176~200번)을 맨 위에 두고 파트·유형만 골라 풀 수 있다(읽기 문항당 45초). 국어·수학·사회·과학은 게시된 시험이 생기면 나오고(로그인한 회원 누구나 전 회차) 지금은 「준비 중」이다. 일반 회원은 영어 내신 1회와 iBT·어휘·SAT·TOEIC의 첫 세트만 풀고, 나머지는 재원생·관리자에게 열린다(타과목은 회원 누구나 전 회차). 상세·게시 계약: [learn-hub/README.md](learn-hub/README.md).

## 공개 홈 서비스 도입 문의 (2026-11-23)

대표 지시 「홈페이지에 맞춤문제 관련 내용은 모두 삭제. 맞춤문제 신청은 「서비스 도입 문의」로 바꾸고 누르면 전화·이메일로 연결」.

- 지운 것(홈 `public/landing.html`만): 상단 「맞춤문제」 펼침 메뉴, 바로가기 줄 「맞춤문제 2주 4회 · 2만원」, 전체 메뉴의 맞춤문제 칸·「맞춤문제·이용 안내」 묶음, 배너 「맞춤문제」 장과 배너 타일, 「맞춤문제·이용 안내」 영역 전체(신청·제작 과정·이용료와 무통장입금·문의·이용 방법, 그 안의 내신 제작소 링크), 홈 제목·검색 설명의 「맞춤 문제」.
- 바꾼 것: 상단 버튼·따라오는 버튼·바로가기 줄·전체 메뉴의 신청 버튼 → 「서비스 도입 문의」(`#contact`). `#contact` 칸은 전화(`tel:02-6324-1453`)·이메일 보내기(`mailto:`)·이메일 주소 복사·약관 링크. 부정행위 방지의 「학교·학원 시연 문의」와 서비스 지도의 「시연 문의」도 `#contact`로 잇는다(지도 점 「맞춤문제」는 「문제 풀기」 `#learn`로).
- 그대로 둔 것: 적중 사례·적중률 블로그(디지털 기말고사 근거), 배너 아래 「학원·강사 도입 신청」 칸, `/exam-service` 신청 화면과 관리자 접수 기능(홈에서 가는 링크만 없음), 다른 페이지(`/exam`, `/faq`)의 이용권 안내. 홈 컨트롤러가 넘기는 `examOffer`·`homeBankTransfer` 값은 홈 템플릿이 더 쓰지 않는다.
- 계약: `LandingEdunovaTemplateContractTest`, `src/test/js/f2r_home_agent.test.js`·`home_workspace.test.js`, 브라우저 `e2e/unified-assistant/home-*.spec.js`, `e2e/exam-intake/recovery.spec.cjs`(신청 화면을 주소로 직접 연다).

### 홈 밖 맞춤문제 화면 내림 (2026-11-23, 대표 선택 「새 신청만 막기」·「맞춤문제 질문만 삭제」)

- `/exam-service`: 새 신청만 막는다(`app.exam-intake.new-requests-enabled` 기본 false → 신청 API 410, 화면은 마감 안내+`/#contact`). 기존 신청자는 접수 확인·자료 제출을 계속한다. 관리자 접수 관리·약관 문서는 그대로. CI 신청 회귀(`exam-intake-regression.yml`)는 이 스위치를 켜고 돌린다.
- `/exam`: 홈 「서비스 도입 문의」(`/#contact`)로 보낸다. 템플릿 삭제, 사이트맵·MCP 화면 목록에서 제외.
- `/faq`: 예상문제 의뢰 질문과 「영어 기말고사 서비스 이용·환불 안내」를 지우고, 문의 답에 「서비스 도입 문의」 링크. 출판사 사업자 정보(판매자 표시)와 `/policies/refunds`는 그대로.

### 카카오 간편 로그인
만 14세 이상 이용자는 로그인 창에서 카카오 인증을 마치면 홈으로 돌아온다. 첫 이용은 일반 회원(STUDENT)으로 생성하고, 재방문은 같은 카카오 서비스 회원번호에 연결된 계정을 사용한다. 이메일·프로필 동의를 요구하거나 다른 로그인 수단의 계정과 자동 병합하지 않는다.

### F2R 코디 모바일 앱 첫 개발판

코디 본문과 입력 글자는 기본 글꼴 설정에서 약 16~17px이며 시스템 글꼴 크기에 맞춰 조정한다. 모바일 메뉴·전송·탭·출처 링크의 터치 영역은 가로·세로 최소 44px다.

Android·iPhone 앱은 실행할 때 지정된 F2R 서버의 `/dashboard/assistant`를 연다. 비회원과 세션 만료 사용자는 F2R 공용 로그인에 원래 화면을 전달한다. 학원관리 메뉴는 `/dashboard`로, 학원 홈의 「F2R 코디」는 대화로 돌아간다. 두 화면은 같은 서버의 웹 세션과 권한을 사용한다.

| 모바일 동작 | 사용하는 웹 경로 또는 데이터 | 이 단계의 검증 범위 |
|---|---|---|
| 학원 업무로 질문하고 초안 확인 | 기존 대화 API와 승인 절차 | 기존 대화 및 승인 경로 유지 |
| 일반 대화에서 공개 질문 후 이어 묻기 | 대화 API의 `general` 모드, 현재 학원에 소속된 원장 권한, Claude 서버 호출 | 일반 대화 이력과 업무 이력 분리, 공개 검색 출처 표시 |
| 학생·반·출결·장부 열기 | TUTOR는 AcademyCraft 학생·반·출결과 `/ledger`, ADMIN은 연결된 사업체가 있으면 F2R 학생·반·출결, 장부는 `/easy` | 역할별로 데스크톱과 휴대폰 폭에서 업무 바로가기 비교 |
| 상담·학습지·문제 제작·시험 기록·학부모 안내문 등 열기 | 학원관리 웹 대시보드의 기존 메뉴와 계정 권한 | 메뉴 연결과 실제 데이터 저장은 따로 검수 |
| 키보드를 열고 한글 입력 | 대화 입력창, 화면 높이 변경, 조합 완료 후 전송 | Chromium 모바일 폭 시험. 양 OS 시스템 키보드는 실기기 인수 항목 |

전체 기능 검수에서는 역할별 실제 계정으로 같은 예시 업무를 웹·Android·iPhone에서 각각 완료하고, 저장 후 다시 연 결과와 실패 사유를 기록한다. 공용 로그인 복귀와 외부 소셜 로그인 복귀, 파일 선택과 촬영도 기기별로 구분해 확인한다.

### 코디 Android M3-a — 학원 업무 채팅

코디 업무·일반 대화에서 입력하거나 받아쓴 휴대폰 번호는 전송 전에 안내를 띄운다. 직접 API를 호출해도 서버에서 차단하고 해당 메시지는 기록하지 않는다. 학부모 안내는 원장이 안내문 초안을 만든 뒤 「카톡으로 보내기」에서 직접 공유한다.

앱 `/codi` → 「학원 업무」 → 자유 문장(키보드 음성 입력 사용 가능) → Claude tool-use 루프 → F2R 도구. 이름 필드·구분 드롭다운·찾기/초안 버튼과 업무별 하위 폼은 사용하지 않는다. 자유대화와 같은 말풍선·입력창을 사용하되 토큰·대화·요청 경로·입력은 분리한다.

"민수 결석" → 도구 검색 → 사업체/동명이인은 가린 후보·학년·반의 버튼으로 사람이 선택 → 서버가 선택한 signed studentRef로 기존 P1-A 초안 → 말풍선에 가린 신원·출결·시각과 **승인 전·미기록** 표시 → **승인하고 기록** → 승인 카드와 일치하는 confirm만 허용 → 기존 planHash·멱등·중복 잠금 검증 후 서버 결과 표시 → **10분 내 출결 취소** → 기존 행을 superseded로 보존한다. 모델의 임의 선택·승인은 쓰기 권한을 만들지 않는다.

"금요일 휴원 안내문 써줘" → Claude가 공지 초안 도구 호출 → 메모리 초안 말풍선 → 수정 요청은 새 문장으로 → 새 초안만 승인 가능 → **승인하고 저장** → 기존 ParentNoticeService DASHBOARD 저장과 같은 트랜잭션의 계량 → **이번 달 안내문 n건**. 승인 전·초안 취소는 저장·계량·발송이 없다. 안내문은 저장 후에도 자동 발송하지 않는다.

응답 유실은 같은 요청 ID·서버 카드로 재확인한다. 계정 변경·세션 확인 시 업무 화면을 지우고 늦게 도착한 응답을 무시한다. 일반 대화로 업무 이력·후보·입력을 옮기지 않는다. 메모리 컨텍스트 만료/서버 재시작은 410이며 자동 재기록하지 않는다. 실제 서버·Claude·Fold6 통과 전 Android 전체 완료로 판단하지 않는다. M2 업무 서비스·권한 규칙은 유지하고 폼 진입만 폐기한다.

### F2R 코디 시작과 첫 연결

로그인한 원장이 `/codi`에서 **F2R 코디 시작**을 누른다. 앱은 활성 MCP 연결이 있으면 바로 Claude 앱을 열고, 연결 기록이 없으면 첫 연결 안내를 표시한다. 조회에 실패해도 Claude 앱을 연다. 원장은 주소를 복사한 뒤 Claude 앱을 연다. 미설치 시 Android는 Play 스토어, iOS는 App Store로 이동한다. 웹에서는 같은 안내에서 Claude 다운로드 페이지로 이동한다.

Claude 설정 → 커넥터 → 맞춤 커넥터 추가에서 복사한 주소를 붙여넣고 F2R 계정으로 로그인·동의한다. 대화에서 “오늘 출석 확인해 줘”로 시험한다. 다음 시작 때 연결 상태를 다시 조회하며 **연결 상태 확인**은 `/mcp/connections`를 연다.

예전 연결이 모두 만료·해제됐거나 비밀번호·권한이 바뀌면 앱에서 “연결이 끊겼어요”와 같은 ①②③을 먼저 보여 준다. 동의 화면에서 `offline_access`를 체크하면 쓰는 동안 연결을 연장한다(#1403). 30일 미사용 또는 최초 연결 후 180일이 지나면 다시 연결한다. 하단 **연결 상태 확인**에서 각 연결의 유지 날짜, 180일 만료 7일 이내의 남은 일수, 끊김 여부를 본다. 곧 만료되거나 끊긴 연결에는 다시 연결 방법을 펼쳐 둔다.

### 코디 앱 캐릭터

앱 /codi와 기존 모바일 코디 화면은 새싹 코디를 고정 표시한다. 이전 캐릭터 선택 저장값을 읽지 않으며, 선택 메뉴 없이 새싹 코디의 일곱 몸짓으로 상태를 전달한다. 코디 앱 전용 이미지 참조는 /img/agents/codi/만 사용한다.


### 코디 학생 명단 일괄 등록

원장이 명단을 주면 코디가 읽은 행으로 `f2r_student_import` 초안을 만든다. 이름을 읽을 수 없는 행은 빈 이름으로 남겨 확인을 요청한다. 원장이 가린 이름·행별 상태·반 배정 및 기본 수강료 합계를 보고 동의하면 한 번의 확정으로 새 학생만 등록한다. 10분 이내 취소하면 이번에 만든 학생·반 배정·신설 반을 함께 되돌린다. 수납·출결 등 후속 기록이 있으면 전체를 보존한다.

### 코디 학원 업무 사진 채점

학원 업무 탭에서 채점 사진을 한 번에 여러 장(최대 20장) 첨부하고 ‘민수 채점’을 보낸다(「민수 답안이다 채점해 줘」처럼 문장으로 말해도 첫 단어를 이름으로 본다). 답안·문제·정답은 코디(Claude Vision)가 알아서 구분하므로 종류를 나눠 올릴 필요가 없다. 여러 사업체·학생이 검색되면 원장이 버튼으로 고른다. Claude Vision이 판독한 뒤 정답 근거, 오답의 번호·유형·이유, 확인이 필요한 문항을 보여 준다. 사진 속 정답지, 같은 시험·문항의 디지털 내신 Wiki, 직접 풀이 순으로 대조한다. 사진은 학생 답안 대조에만 쓴다. 전송 시 원본 파일명은 일반 이름으로 바꾸고, 원본이나 사진 내용은 로그에 남기지 않는다.

원장 승인으로 학생부 채점과 약점을 한 번 저장한다. 승인 전에는 가린 이름·학년·반·과목·날짜를 표시하고 쓰지 않는다. 번호가 읽히지 않으면 추측하지 않고 확인이 필요하다고 표시한다. 사진과 업무 결과는 자유대화로 전달하지 않는다.

### 코디 첫 세팅에서 퇴원생 묶음 정리

`/codi/setup` 학생 명단에서 「퇴원생 정리」를 누르면 자기 사업체의 배정이 남은 퇴원생과 묶음 이름을 미리 본다. 「묶음에서 제외」를 누르면 표시된 배정을 한 번에 해제한다. 대상이 바뀌면 미리보기를 다시 확인한다. 학생 원장과 기존 출결·수납 내역은 계속 조회할 수 있다. 반 인원·반 학생 목록·출석 검색·새 월 청구 대상에는 퇴원생을 포함하지 않는다.

### 코디 월 청구와 입금 확인

원장은 학생별 기본 수강료를 설정한 뒤 “이번 달 청구해 줘”라고 요청한다. 코디는 사업체의 최근 수납 계좌를 찾고, 첫 청구면 계좌를 묻는다. 원장이 신규 청구 합계·기존 청구·수강료 미설정 학생을 확인하고 승인하면 청구와 링크가 함께 저장된다. 받는 사람은 원장이 24시간 보내기 화면에서 학생별로 카카오톡을 열어 직접 선택한다.

통장 거래를 저장하면 코디가 “입금 확인도 할까요?”라고 묻는다. 원장이 요청하면 기존 수납 대조가 유일한 번호·금액 또는 이름·금액 일치를 자동 기록한다. 코디는 가린 이름, 확인이 필요한 사유, 미납 학생 수를 보여 준다. 확인 필요 건은 원장의 결정과 확정을 거쳐 납부 또는 제외로 기록한다.

### 코디 학원 업무 수납·장부

‘이번 달 수납과 손익 보여 줘’를 보내면 학원 사업체 범위의 수납률·미완납 건수와 장부 손익을 대화 카드에서 본다. ‘민수 12월 수강료 납부’를 보내면 가린 학생 후보를 필요할 때 선택하고, 대상 월·금액·납부일이 표시된 초안을 확인한다. 원장이 승인 버튼을 눌러야 기존 수납 원장에 기록하며, 같은 기록의 재시도에는 기존 기록이 있다고 안내한다. 새 청구 등록에도 같은 승인 버튼을 쓴다.


### 코디에 거래내역 파일 올려 장부에 넣기 (2026-12-12)

은행·카드사 웹 로그인은 보안 프로그램 때문에 자동으로 할 수 없는 곳이 많다. 그래서 원장이 은행·카드 앱이나 사이트에서 거래내역 파일(엑셀·CSV)을 직접 내려받거나 여신금융협회 카드매출 엑셀을 받아 코디에 넘긴다.

1. 원장이 코디 입력창 「파일」에서 파일을 고르거나(웹, 지금 앱에서 바로), Android 공유 메뉴에서 「코디」를 고른다(새 APK 필요). 비서방에 다른 비서가 올린 파일을 이번 턴 첨부로 넘겨도 같은 길이다.
2. 서버는 파일을 올린 원장 앞으로 30분 맡겨 두고, 코디는 `f2r_ledger_file_prepare`로 머리글을 보고 형식(은행 거래내역 / 카드매출)을 알아본다. 은행 파일은 어느 은행인지 대화에서 확인한다. 머리글을 모르면 「파일 맨 위 열 이름 줄을 그대로 보내 달라」고 한다.
3. 코디가 「출처 · 기관 · 기간 · N건 · 입금 합계 · 출금 합계 · 새로 넣을 N건 · 합계 / 이미 장부에 있어 제외 M건 · 합계」를 보여 주고 「장부에 넣을까요?」라고 묻는다. 이미 장부에 있는 거래(승인번호 없이 다시 받은 카드 행은 카드사 표기가 달라도 같은 날·금액이면 같은 거래로 본다)는 넣지 않는다(원장 확정 2026-12-12). 원장이 은행 화면의 건수·합계를 말하면 파일과 대조하고, 다르면 초안을 만들지 않는다.
4. 원장이 승인하면 기존 사이트 수집 저장 경로로 들어간다(건수·합계 재검증 → 원본 보존 → 중복 제외 → 장부 저장 → 자동분류 → 예외 검토). 같은 파일을 두 번 올려도 한 번만 들어간다. 계좌번호·카드번호·비밀번호는 어디에도 받지 않는다.

### 코디 앱에서 여러 학생 출결 기록

원장이 「민수 지우 출석하고 하늘은 결석」이라고 입력하거나 받아쓰면 이름별로 검색한다. 「3반 전원 출석, 하늘만 결석」은 현재 반 명단에서 예외 학생의 구분을 바꾼다. 동명이인은 그 이름만 선택하면 나머지 학생과 한 카드에 모인다. 못 찾은 이름은 가려서 표시하고, 기존 기록은 ‘이미 기록됨’으로 표시한다.

원장이 표에서 이름·학년·구분·시각을 확인하고 학생별 체크를 뺀 뒤 **모두 기록 승인**을 한 번 누른다. 승인할 때 누군가 먼저 같은 기록을 남겼거나 재원 상태·권한이 바뀌면 전체를 기록하지 않고 사유를 보여 준다. 결과 카드의 **모두 취소**는 10분 안에 이번에 만든 행만 정정 처리하고 원본은 보존한다. 결과 카드에서 취소 대상을 한 학생으로 바꾸면 그 학생만 취소하고 남은 기록을 확인할 수 있다.

### 코디 Android 음성 입력 — STT 입력 보조

자유대화·학원 업무 composer의 마이크를 누르면 `@capacitor-community/speech-recognition`으로 한국어를 인식한다. 결과는 **현재 탭 입력창에만** 채우고 사용자가 수정·보내기를 누르기 전에는 일반/업무 API를 호출하지 않는다. 학원 업무 전송 이후 기존 동명이인 후보 선택·원장 승인·멱등·10분 undo·안내문 계량은 동일하다. 키보드 입력과 같은 경로이며 음성에서 승인 액션을 만들지 않는다.

듣는 중은 입력 포즈, 변환 중은 읽기 포즈로 표시한다. 권한 거부·미지원·구 APK·시간 초과·인식 실패는 키보드 마이크/직접 입력 안내로 돌아가며 원래 입력을 지우지 않는다. 기존 입력/선택 영역에 결과를 넣고 길이 제한을 넘으면 원문을 보존한다. 탭 전환·세션 재확인·앱 이탈 시 인식을 취소하고 늦은 전사를 폐기한다. 자유대화의 개인정보 입력 금지 안내 및 입력/이력 격리는 유지한다.

Android 12 이상에서 지원되면 온디바이스 인식기를 우선 사용하고, 아니면 시스템 인식기에 오프라인 선호를 전달한다. 시스템 제공자가 이 선호를 보장하지 않을 수 있어 완전 오프라인을 약속하지 않는다. 앱/F2R 서버에 오디오 파일·전사 로그를 저장/전송하지 않는다. 전사는 보내기 전까지 현재 입력창과 일시 메모리에만 있으며, 보내기 이후에는 기존 텍스트 대화 처리 정책을 따른다. Capacitor native/JS 브리지 로깅은 debug APK도 끄고 WebView 원격 디버깅도 끈다. OS·시스템 STT 제공자의 처리 정책은 별도다.

플러그인의 온디바이스 우선·stop 완료·백그라운드 해제·늦은 이벤트 폐기는 `mobile/codi/patches/`의 고정 패치로 재현한다. 설치 `npm ci`가 패치를 적용한다. 새 네이티브 플러그인이 필요하므로 Android 0.3.0(6) 업데이트와 동일 서버 UI 배포가 모두 필요하다. 구 APK·웹·iOS는 키보드 마이크 안내로 폴백한다. TTS·실시간 음성대화는 이번 범위가 아니다.

### 수집부터 월말 장부 정리까지

1. 수집 원본을 보존하고 장부 거래를 저장한다. 직접 입력과 파일 가져오기도 같은 자동 정리 정책을 적용한다. 사업체 잠금 안에서 수집 원본과 거래의 재저장을 차단한다.
2. 명시 선택은 계정대로 반영한다. 학원 규칙이나 같은 거래처에서 원장이 같은 계정을 고른 2건 이상이 있으면 자동 반영한다. 직접 입력해 이미 반영한 거래와 겹치면 수집본은 보존하고 확인할 때까지 이중 집계를 피한다.
3. 코디는 월 전체·자동 정리·확인 필요 건수와 거래별 추천 근거를 보여 준다. 원장이 한 마디로 설명하거나 카드에서 여러 답을 고르면 거래 답과 거래처·이체 상대·요일 규칙을 같은 승인 건에 묶는다. 승인 후 사업체 잠금 안에서 분개와 규칙을 함께 적용한다. 같은 승인을 다시 확인해도 다시 기록하지 않는다. 원장은 코디 카드에서 쉬운 답을 고른다. 코디가 변경 초안을 보여 주고 동의를 받으면 `f2r_confirm`으로 기록한다. 원장이 선택한 경우 다음 거래에도 쓸 학원 규칙을 기억한다.
4. KST의 지난달에 확인할 거래가 남아 있으면 코디 요약에서 먼저 안내한다. 원장 화면의 수입·지출은 같은 사업체와 기간의 활성 분개로 합산한다. 세무사용 보기와 내보내기에서 회계 원장을 확인한다.
5. 직전 연도 화면 수입으로 세무 등급을 판정하고 올해 수입이 다음 기준의 80%에 이르면 알려 준다. 참고 자료는 원장 또는 세무사가 확인한다. 원장이 홈택스에서 직접 제출한다.

## 코디 학교별 적중 리포트

1. 원장이 시험지 사진을 MCP 대화에 제공한다. 대화에서 같은 학교·시험의 내신 Wiki 완성본과 제작 공장 결과를 찾아 대조하고, 요약과 문항별 제안을 전달해 초안을 만든다.
2. 원장이 목록에서 초안을 열거나 대화에서 실제 시험과 대조한 판정을 기록한다. 범위 기준을 쓰면 화면에서 제외 문항 및 사유를 지정한다. 초안에는 남은 확인 중 문항 수를 표시한다.
3. 확인 중 문항이 모두 해소되면 원장이 화면에서 확정하거나, 대화의 승인 요약에 동의해 `f2r_confirm`으로 확정한다. 원장이 공유 링크를 카카오톡으로 직접 보내거나 PDF를 내려받는다.
4. 확정 이후 판정이나 기준을 수정하면 초안으로 돌아가고 기존 공유 링크가 끊긴다. 링크만 회수하거나 리포트 전체를 소프트 삭제할 수 있다.
5. 공유 링크만 회수하면 확정 상태와 기존 PDF 이용 권한이 유지된다. 회수한 주소는 영구 만료된다. 다시 공유하려면 원장이 문항 판정이나 기준을 저장해 초안으로 돌린 뒤 재확정한다. 재확정하면 새 주소가 발급된다.

### 코디 긴 대화·첨부·학부모 공지
원장은 사진이나 PDF만 올린 뒤 설명·요약을 요청할 수 있다. 학생부에 채점을 남길 때는 학생을 찾고 초안을 확인한 뒤 승인한다. 대화 기억은 24시간, 승인 카드는 30분이다. 공지를 저장하면 원장 전용 초안으로 남는다. 공유 버튼을 누르면 학부모용 읽기 주소를 발급하고 원장이 카톡 수신자를 고른다. 짧은 카드에서 전문을 열 수 있고 원장은 공지 편집 화면에서 공유 링크를 끊을 수 있다.

### 코디 에이전트 시범
원장이 처음 F2R 도구를 연결하면 기존 MCP 동의 화면에서 범위를 선택한다(화면에는 비서 앱이 요청한 범위가 아니라 이 계정이 허용할 수 있는 범위가 모두 나오고, 요청한 범위와 「30일 동안 연결 자동 갱신」이 미리 체크된다. 고른 범위 그대로 발급). 일반 문답은 연결 전에도 가능하다. 서버가 발급하는 한 요청 전용 자격으로 Claude가 기존 MCP 도구를 조회한다. 출결과 채점은 초안을 만들고, 기록 변경은 원장이 카드에서 승인할 때 서버가 실행한다. 원격 카메라·앨범에서 돌아온 뒤에는 같은 로그인 계정이 확인된 경우에 첨부를 복원한다.

### 홈택스 신고 준비 시연

원장이 코디에 「부가세 신고 준비해 줘」라고 말하고 승인 카드를 누르면 학원 PC 대기열에 입력 연습 작업이 생긴다. 시연 학원의 관리자 PC 작업자가 가명 장부의 매출·매입을 연습 화면에 채운 뒤 원장 확인 대기에서 멈춘다. 더 자세한 실행 방법은 [학원 PC 안내](../tools/f2r-pc/README.md)에 있다.

### 코디 시연 — 매일 결석 알림

원장이 “매일 9시 결석 알려 줘”라고 말한 뒤 예약을 승인한다. 서버는 앱이 닫혀 있어도 매분 도래한 예약을 확인하며, 실행 시 원장 권한과 소속 사업체를 다시 확인한다. 당일 실행 시각까지 정정되지 않은 결석 기록의 학생 수를 한 번 집계한다. 모바일 코디는 최근 결과의 실제 조회 시각과 다음 알림 시각을 보여 준다. 원장이 시간을 바꾸거나 예약을 끄는 요청도 승인을 거친다.

### 코디에서 학원 PC 작업 화면 보기

1. 원장이 코디에서 가명 학원의 홈택스 입력 연습을 승인하고 대화의 **작업 화면 보기**를 연다.
2. 해당 학원 PC가 대기열에서 작업을 가져간다. PC 연습 프로그램은 네트워크가 꺼진 별도 브라우저에 가명 양식을 열고 빈 화면, 네 칸의 입력 결과, 마지막 확인 화면을 시험 서버로 전송한다.
3. 휴대폰은 같은 작업의 최신 화면을 표시한다. 화면 복귀 시 원장 권한을 다시 확인한다. 세무 제출은 실행하지 않는다.

### 코디 내 폰 연결 — 말하면 내 휴대폰에서

1. 코디 앱 첫 실행 카드 「휴대폰 조작 도우미(코디 도우미)도 같이 설치할까요?」 → [설치](동의) → 설치 화면에서 사용자가 「설치」 → 「내 폰 연결」 화면.
2. 접근성 켜기(안드로이드 13+ 「제한된 설정 허용」)·배터리 「제한 없음」 — 코디 앱 버튼이 공식 설정 화면을 연다. 사람이 켠다.
3. 연결: 포크가 설치돼 있으면 [코디 도우미와 연결] → 「코디와 연결할까요?」 → 「연결」. 아니면 주소·열쇠 복사 버튼. 화면에 「연결됨」.
4. 사용자가 「카톡 열어서 ○○방에 사진 보내 줘」 → `phone_task` → 서버가 화면을 읽고 누르며 진행 → 「전송」 앞에서 멈춤 → 승인 카드 「「전송」 누를까요? 사람 확인이 필요해요」(가린 화면 사진) → 사용자가 승인 → 그 한 동작만 실행 → 결과와 사진.
5. 비밀번호·인증번호 칸이 나오면 멈추고 「직접 넣어 주세요」. 넣은 뒤 다시 말하면 이어 간다.
6. 언제든 「내 폰 연결」의 스위치·「연결 끊기」, 관리자 전체 스위치로 멈춘다.

### 사람별 기억

- “시연별 어머님은 전화 상담을 선호하셔, 기억해” → 기억 카드 초안 → 원장 **기억하기** → 학원·원장별 영구 보관. 새 대화에서는 가장 최근 승인한 학생·보호자 카드와 원장 습관을 먼저 참고하고, 대상이 언급되면 그 대상의 기억을 참고한다.
- “시연별 어머님 연락처 기억해” → **코디 기억 설정** → 원장이 해외 Claude API 전송 안내에 동의 → 직접 입력 → 끝 네 자리 확인. 연락처·계좌는 기본 꺼짐이다. 카드 본문을 일반 대화에 붙이지 않아도 다음 대화에서 해당 대상의 번호를 요청할 수 있다.
- 설정에서 항목별 끄기·보관 또는 지우기·JSON 내보내기가 가능하다. 일반 대화의 이전 메시지와 별도로 관리하는 기억 카드다. 금고 항목은 기존 금고가 담당한다.

코디에서 오늘 학원 할 일을 물으면 최초 한 번 원장이 도구 사용에 동의한 뒤 서버가 그 학원의 도구를 연결한다. 학원 자료를 정리하는 요청은 Sonnet으로 처리하며 각 조회의 시작·완료·실패가 답 위의 접힌 카드에 표시된다. 카드를 열면 조회 종류와 안전한 건수 또는 결과 수신 여부가 보인다. 기록을 변경하는 작업은 기존 승인 버튼으로 확정한다.

### 비서방 첨부로 사이트 자료 받기 (비서실장 4단계, V1219, 원장 결정 2026-12-12)
코디가 로그인하지 못하는 사이트(카드사·은행·여신협회)의 자료는 바깥 비서(지금 피클, 12/15부터 링크로 들어오는 한국 공공 AI 비서)가 가져온다. 로그인 정보는 원장과 그 비서 사이에만 있고 F2R·코디는 보지 않는다.
1. 원장이 「12월 카드 내역 받아 와」라고 하면 코디가 원장 승인 뒤 비서방에 「코디」 이름으로 일을 올린다(무엇을·어느 사이트·기간·파일 형식).
2. 바깥 비서는 비서방 링크 화면(`/r/{token}`)을 열어 글을 읽고, 자기가 직접 사이트에 로그인해 파일을 내려받는다.
3. 같은 화면의 「첨부 파일」 칸에서 파일(xlsx·xls·csv·pdf·jpg·png, 10MB·5개)을 고르고 「보내기」(본문은 비워도 됨). MCP로 연결한 비서는 `assistant_room_post` → `assistant_room_attach_begin` → `upload_url`에 바이트 POST.
4. 서버는 형식을 첫 바이트로 확인하고 비공개 저장소에 둔다. 비서방에는 「첨부 N개」만 보이고, 내려받기는 원장(코디 화면)과 코디 대화 턴만 한다.
5. 원장은 글 번호 없이 말한다: 「비서방에 피클이 올린 카드매출 파일 가져와서 장부에 넣어」 → 코디가 `assistant_room_attachment_fetch {author:"피클", fileType:"spreadsheet"}`로 그 비서의 가장 최근 맞는 첨부를 이번 턴에 받는다(한 글에 여럿이면 파일 이름·글 앞부분으로 가리고, 못 가릴 때만 묻는다). 거래내역 파일이면 같은 턴에 장부 파일 도구(#1720 `f2r_ledger_file_prepare`, 출처 「비서방 #글번호 · 비서 이름」)가 사업체·기관·기간·건수·합계 카드를 보여 주고, 원장이 승인하면 장부에 저장한다(초안 → 승인 → 기록). 계좌·카드 번호 가림은 그 파서가 맡는다.
   - 사업체가 여럿(교습소·출판사)이면 코디가 파일 이름·비서 글(「출판사 카드매출 11·12월」)로 `businessId`를 고른다. 못 가리면 서버가 `BUSINESS_REQUIRED`와 사업체 목록을 주고 코디가 원장에게 묻는다.
   - 「11·12월 둘 다 넣어」처럼 여러 파일이면 `all:true`로 후보를 받아 파일마다 받고, 파일마다 초안 카드가 하나씩 생겨 각각 승인한다.
6. 코디가 비서방에 남기는 답은 요약(파일 몇 개·건수 받음)만이며 파일 내용(행·번호)은 옮겨 쓰지 않는다. 파일은 30일 뒤 저장소에서 지워진다.

## 맡긴 일 카드와 비서방 맡기기 (2026-12-12)

1. 장부·Wiki 일: 사용자가 코디에게 말함 → 코디가 `f2r_task_request` 승인 카드 → 승인 → `coord_jobs(SERVER_TASK)` 대기 → 서버 작업자가 시작(단계마다 진행 줄) → 쓰기는 승인 카드로 코디 대화에 들어옴 → 사용자가 승인하면 서버가 기록. 상태 카드: 맡겼어요 → 하고 있어요 → 준비했어요(승인할 것 보기) / 끝내지 못했어요. 금액은 카드 「자세히」 안.
2. 제작·인강: 기존 `f2r_pc_task_request`·`f2r_lecture_request`(기본 CLOUD, 연결돼 있으면 바로 작업 세션 호출). 상태 카드: 맡겼어요 → 만들고 있어요(호출 기록) → 검토하고 있어요(검수 기록) → 끝냈어요(파일 열기 단추). 자동 시작 연결이 없으면 카드에 [연결].
3. 비서방 맡기기: 코디가 `assistant_task_assign` 승인 카드 → 승인 → 비서방에 맡긴 글 → 휴대폰 넘기기(`phone_action DELEGATE`, 지시문이 채워진 채 그 비서 앱이 열림, 사용자는 보내기만) → 비서가 답글 또는 `#작업-<code>` 글(또는 공유로 코디에 돌려줌 → 코디가 `RELAYED`로 올림) → DONE → 카드 「자료 수집 완료」(장부 파일이면 [장부에 넣기] → `f2r_ledger_file_prepare` 흐름). 기한이 지나면 「답이 아직 없어요」 카드(다시 부탁하기).


### 웹 브라우저 비서의 코디 손 연결
1. 원장이 비서방의 웹 코디 손에서 버드/피클과 허용 앱을 선택하고 직접 승인한다. 일회용 등록 링크는 해당 비서에게만 전달한다.
2. 비서 내장 브라우저가 등록 페이지에서 연결 버튼을 누르면 독립된 HttpOnly 세션이 발급된다. 이후 같은 브라우저의 고정 제어 페이지에서 화면 읽기 → 버튼 선택 → 실제 기기 응답 확인을 반복한다. 새 작업마다 링크를 발급하지 않는다. 쿠키 삭제/장기 미사용 시 원장 재승인.
3. 다른 앱의 정보는 보이지 않으며 허용 앱만 열 수 있다. 비서 대화창처럼 글이 계속 바뀌는 화면이 앞에 있어도 허용 앱을 열고, 그 앱이 앞에 뜰 때까지 몇 초 기다린다. 막히면 이유(승인 앱 밖·열지 못함·아직 안 뜸·로그인 화면)를 나눠 알린다. 오래된 화면, 동시 작업, 민감 화면은 안전하게 거절. 사용자가 화면 판단과 한 동작은 외부 비서에 맡기며 코디는 모델을 호출하지 않는다. 초기 범위는 계산기·시계와 접근성 텍스트이며 연속 영상은 제외. 실제 버드/피클 브라우저 동작은 실기 검증한다.
4. 원장의 링크 해제·방 닫기·전체 연결 끄기는 웹 제어도 끈다. 기존 MCP는 변경하지 않는다.


### 코디 손: 화면 공유 표시와 멈추기 (0.4.64)
1. 연결된 비서가 `codi_phone_step`·`codi_phone_screen`으로 화면을 읽으면 휴대폰에 「AI 비서가 화면을 보고 있어요」 알림이 뜬다. 60초 동안 읽지 않으면 사라진다.
2. [화면 공유 멈추기]를 누르면 화면 글·사진·조작을 모두 막는다(`SHARE_PAUSED`). 찍는 중이던 화면도 보내지 않으며, 휴대폰을 다시 켜도 멈춘 상태를 지킨다.
3. [다시 공유]를 누르면 이어진다. 안드로이드 12 이상은 잠금을 풀어야 다시 켤 수 있다. 기본값은 지금처럼 공유 상태다.

### 코디 손: 입력칸 및 전송 승인 (비서방 #2186)

외부 직접 조작: 화면 → editable/focused 대상 또는 사진 기반 입력 초점 확인 → type → 새 화면에서 글 확인. 전송은 별도 요청 → 원장님 승인 카드 → 같은 화면·대화·내용을 재확인 → 실제 노드 한 번 누름. 카드가 없거나 화면이 변했으면 멈춘다. [세부 계약](codi/CODI_HANDS_INPUT_APPROVAL.md).
