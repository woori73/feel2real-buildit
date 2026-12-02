# 홈페이지 개편 — 소개·학생 풀이만 공개, 엔진은 로그인 뒤 (Codex 작업 지시서 r1)

> 원장 지시 2026-12-02: 「홈페이지를 코디와 다른 서비스 소개, 학생 풀이 접근 기능으로 제한. F2R 엔진만 관리자 로그인 후 기능으로 남김. 코디 클로드 상담이 중요.」
> 원장 결정: (1) 학원 원장(TUTOR) 웹 화면은 원장 로그인 뒤 그대로 둔다. (2) 검색 유입용 읽기 페이지는 남기고 「코디로 상담하기」로 연결하며, 웹 상담 챗봇 같은 기능 화면은 관리자 전용으로 바꾼다.
> 작성: 차원연산4(조사: 2026-12-02 main 기준 라우트 전수 조사). 구현: Codex.

## 0. 지금 구조의 문제
- `SecurityConfig.java:737`이 **`.anyRequest().permitAll()`**이다. 규칙에 이름이 없는 화면은 전부 공개된다. 그래서 관리자 콘솔 HTML 껍데기(`/admin/{login,dashboard,hub,students,...}` :495–521, `/admin/analytics`, `/admin/account`)와 옛 대시보드(`/tutor_dashboard`, `/stdt_dashboard`, `/conversation/*`, `/exam_review`)가 공개되어 있다. 데이터 API는 막혀 있지만 화면 구조는 그대로 노출된다.
- 랜딩 헤더·메뉴(`templates/public/landing.html` :95, :103, :158, :186)가 `/dashboard`·`/ledger`·`/ai-agent-studio`·`/builder`·`/wiki`·`/admissions/guide`·`/chart` 같은 엔진 화면으로 바로 연결된다.
- `/admissions/guide`는 누구나 쓰는 웹 입시상담 챗봇이다(`/api/admissions/chat`). 상담은 이제 코디(Claude 앱 + `admissions_search`)로 한다.
- **기존 버그(같이 고침)**: 코디 채점·학생부 결과 링크 `linkUrl`·`bookUrl` = `/easy/records?…`(`CoordRecordActions.java:82`)가 **ADMIN 전용**이다. 그래서 학원 원장(TUTOR)이 누르면 403이 난다.

## 1. 목표 (검증 가능한 완료 기준)
1. **기본값을 닫는다.** 마지막 규칙을 `anyRequest().authenticated()`로 바꾸고, 공개 화면은 아래 §2-1 허용 목록에 이름을 적은 것만 둔다. 익명 사용자가 목록 밖 화면을 열면 기존 `/?login=required&returnUrl=`로 보낸다.
2. 공개 홈페이지에서 보이는 것은 **코디·F2R 서비스 소개, 학생 풀이 입구, 검색 유입 읽기 페이지, 약관·로그인·가입, 학원 홈페이지**뿐이다.
3. 학원 원장이 오늘 쓰는 웹 화면(§2-2)은 원장 로그인 뒤 **그대로 동작**한다. 회귀 테스트로 확인한다.
4. 엔진 화면(§2-3)은 ADMIN만 열 수 있다. TUTOR·STUDENT·익명은 403 또는 로그인으로 보낸다.
5. 코디가 돌려주는 모든 링크(shareUrl·linkUrl·bookUrl·previewUrl·배정 linkUrl·`/pay/{token}`)는 받는 사람이 실제로 열 수 있다. 테스트로 확인한다.

## 2. 범위
### 2-1. 공개 허용 목록 (이것만 permitAll)
- **소개·약관·인증**: `/`, `/faq`, `/privacy`, `/policies/**`, `/register`, `/signin/reset/**`, `/auth/google/**`, `/auth/naver/start`, `/auth/kakao/retry`, 로그인 처리 경로, `/account/password-change`(기존 규칙 유지)
- **코디 연결**: `/mcp/**` 체인(`McpTransportSecurity`), `/.well-known/**`, `/mcp/oauth/**`. `/mcp/connections`는 지금처럼 컨트롤러가 로그인으로 보낸다.
- **학생 풀이**:
  - `/naesintest`, `/naesintest/school/**`, `/naesintest/pre-high`, `/naesintest/app/**`(데이터는 STUDENT_APP 코드)
  - `/testprep`(소개), `/learn`, `/csat/2027-english`
  - 풀이 화면(`/naesintest/run`·`/review`·`/testprep/**`)은 지금처럼 STUDENT/TUTOR/ADMIN 로그인
- **검색 유입 읽기 페이지**: `/study/**`(약 360쪽), `/admissions/articles/**`
  - 각 페이지 하단에 **「코디로 상담하기」 안내 블록**을 넣는다. 블록은 공통 조각 하나로 만들고, 내용은 Claude 앱에서 F2R 코디 연결하기와 `/mcp/connections` 안내다.
- **학원 공개**: `/academies/**`, `/subdomain-home`, `/academy-posts`, `/lms/*`·`/lms/*/courses/*`(구매·수강은 지금처럼 로그인)
- **결제 링크**: `/pay/{token}/**`(토큰 기반, 그대로)
- **정적·기타**: `/sitemap.xml`, `/robots.txt`, `/css/**`, `/js/**`, `/img/**`, `/fonts/**`, PWA 파일, 파비콘, 에러 페이지
- **별도 브랜드**: `/newstart`, `/wemade`, `/choonggi/**`는 **지금 상태 그대로** 둔다(원장 확정 2026-12-02: 별도 서비스는 그대로).

### 2-2. 원장(TUTOR) 로그인 뒤 유지 — 동작 변경 없음
- `/dashboard` 및 하위 화면: `assistant`, `info`, `parent-notices`, `exam-results`, `exam-assignments`, `worksheets/**`, `factory`
- `/codi`, `/ledger`, `/admissions/workspace`, `/academycraft/**`, `/help/academycraft/**`
- `/builder`, `/tutor/academy/**`, `/tutor/lesson(s)/**`, `/lms/*/{manage,contents,midterm-live}`
- `/designcraft/**`, `/tutor/conversation*`, `/conversation/chat`, `/academy/enrolled-approvals`
- `/problem-generator/**`, `/grammar-items`
- 지금 공개 HTML인 `/builder`, `/tutor/academy/**` 같은 껍데기는 **TUTOR/ADMIN 로그인 필요**로 바꾼다. 데이터는 이미 막혀 있으므로 화면도 같이 막는다.
- `templates/dashboard.html`이 TUTOR에게 ADMIN 전용 링크(`/easy/*`, `/admin/hub`, `/admin/student-roster`)를 보여 주고 있다. **역할에 따라 숨긴다.**

### 2-3. 관리자(ADMIN) 전용으로 바꿀 것
- `/admissions/guide`(웹 상담 챗봇): ADMIN 전용으로 바꾼다. 익명·TUTOR가 열면 **새 공개 소개 페이지 `/codi/consult`**(아래 2-4)로 보낸다(302).
- `/wiki`(랜딩), `/chart/**`, `/community/**`, `/analyzes/**`, `/lessons`
- `/exam`, `/exam-security`, `/exam-analysis`, `/exam-service/**`(접수 기능 포함): 지금 운영 중인 접수가 있으면 **착수 전에 원장께 보고**하고, 없으면 ADMIN으로 바꾼다.
- `/program/intro`, `/program/notice`
- 관리자 콘솔 껍데기 `/admin/**` 전체와 옛 껍데기 `/tutor_dashboard`, `/stdt_dashboard`, `/conversation/{dashboard,materials,…}`, `/exam_review`: 화면부터 ADMIN으로 막는다. `/admin/login`이 실제 로그인 경로라면 그것만 예외로 둔다.
- `/ai-agent-studio`, `/studio-projects`, `/naesin-production-studio`: 지금의 `StudioAccessGuard`를 유지한다.
- `/easy/**`: 지금처럼 ADMIN

### 2-4. 공개 홈페이지 새 구성
- **`/`(랜딩)를 다시 짠다.** 순서:
  1. 코디 소개: 「Claude 앱에서 말로 맡기는 학원 업무·문제제작·인강·입시상담」
  2. F2R 서비스 소개: 기출 맞춤 문제지·정답 해설, 인강, 학원 홈페이지, 장부
  3. **학생 풀이 입구**: 내신 디지털 시험, 학생 앱 코드 입장, 테스트프렙
  4. 가입·연결 방법(Google 가입 → Claude 앱에 F2R 코디 커넥터 추가)
  5. FAQ·약관
- 헤더·메뉴에서 엔진 링크를 빼고, **로그인 후 계정 메뉴**에서만 역할에 맞게 보여 준다(`fragments/_account_menu.html`, `static/js/account_menu.js`).
- **`/codi/consult`(새 공개 페이지)**: 「입시·학습 상담은 Claude 앱의 F2R 코디에게」 안내, 연결 방법, 예시 질문 3개, `/admissions/articles` 링크
- 문구와 디자인은 기존 랜딩 톤을 유지한다. 새 그림을 만들지 않는다. 경쟁사 화면·문구는 쓰지 않는다.

### 2-5. 사이트맵
- `SitemapController.java:29`에서 닫힌 URL(`/wiki` 등)을 빼고 `/codi/consult`를 넣는다. `/study/**`·학원·블로그는 유지한다.

### 2-6. 코디 링크 정리 (기존 버그 포함)
- `CoordRecordActions.java:82`의 `linkUrl`·`bookUrl`(`/easy/records`)은 **TUTOR가 열 수 있는 원장용 학생부 화면**을 가리키게 바꾼다. 원장용 화면이 없으면 `/easy/records`에 TUTOR 자기 사업체 조회를 허용한다. 지금 `EasyAccess`의 사업체 확인을 재사용한다.
- shareUrl(`/dashboard/parent-notices?draft=`), 배정 linkUrl(`/dashboard/exam-assignments`), 홈페이지 previewUrl이 TUTOR로 열리는지 테스트로 고정한다.

## 3. 범위 밖
- 원장 웹 화면을 코디 카드로 옮기는 일(원장 결정: 유지)
- 별도 브랜드(newstart·wemade·choonggi): 원장 확정으로 그대로 둔다. 접근 규칙·화면·사이트맵 모두 변경하지 않는다.
- `/study/**` 본문 수정(안내 블록 추가만 한다)

## 4. 테스트 (given/when/then)
- **SecurityConfig 매트릭스 테스트**(MockMvc): 익명·STUDENT·TUTOR·ADMIN × 대표 경로(§2-1 공개 10개, §2-2 원장 10개, §2-3 관리자 10개) → 기대 상태(200 / 로그인 302 / 403)
- **기본 닫힘 테스트**: 목록에 없는 임의 경로 `/zz-not-listed`는 익명이면 로그인으로 302
- **코디 링크 테스트**: TUTOR가 shareUrl·linkUrl·bookUrl·배정 linkUrl·previewUrl을 열면 200(자기 학원), 다른 학원이면 403/404
- **`/admissions/guide`**: 익명·TUTOR는 `/codi/consult`로 302, ADMIN은 200
- e2e(chromium): 320px에서 랜딩의 학생 풀이 입구 → `/naesintest`, 「코디로 상담하기」 → `/codi/consult`
- 기존 e2e 중 공개 경로를 전제한 테스트는 새 기대값으로 고친다. 테스트를 끄거나 건너뛰지 않는다.

## 5. 배포 주의
- 기본값을 닫는 변경이라 **빠진 공개 경로가 있으면 사용자가 로그인 화면으로 튕긴다.** 배포 전에 운영 접근 로그(최근 30일)에서 익명 200 응답 경로 상위 100개를 뽑아 §2-1과 대조하고, 결과를 PR에 첨부한다.
- 마이그레이션은 없을 것으로 예상한다. 필요하면 착수 시점 main 최신 다음 번호를 쓴다.
- `docs/API.md`(화면 접근 표)와 `docs/FLOWS.md`(공개 동선)를 동기화한다.
