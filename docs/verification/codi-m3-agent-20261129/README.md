# M3-a 학원 업무 에이전트 구현·검증

2026-11-29 · 구현 Codex · 독립 검수 연산4 대기 · 기준 main `aa63651f` · dev `claude/happy-maxwell-3a487n`.

「민수 결석」이나 「금요일 휴원 안내문 써줘」를 채팅으로 받아 Claude가 F2R 도구를 선택한다. 이름 필드·드롭다운·찾기/초안 버튼과 M2 앱 폼 스크립트를 제거했다. 동명이인 선택·승인·취소는 말풍선의 버튼이다. [사용자 스펙](../../codi/M3_CODI_AGENT_REBUILD_r1.md), [API 계약](../../API.md#코디-android-m3-a--claude-업무-에이전트-2026-11-29).

## 구현

- `CodiWorkAgent`는 업무 전용 메모리·사용자/역할/학원 범위에서 최대 4회 Claude tool-use 루프를 수행한다. 자유대화 서비스에는 업무 이력/도구를 전달하지 않는다.
- 도구 5개: 가린 학생 검색, 출결 초안, 안내문 메모리 초안, 승인 확정, 출결 취소. 모델의 학생 ID/confirm 호출만으로는 사람 선택·승인 권한이 생기지 않는다. 버튼이 가리키는 서버 후보/카드만 허용한다. 서버 보관 studentRef·jobId·planHash·안내문 내용은 클라이언트가 덮어쓸 수 없다.
- 출결은 기존 DashboardAttendanceService와 P1-A·멱등·당일 중복·10분 undo를 그대로 호출한다. 안내문은 원장 승인 뒤 기존 ParentNoticeService의 DASHBOARD 저장과 Phase 1 계량을 사용한다. 미승인 안내문은 DB에 쓰지 않는다. 스키마 변경 없음.
- Prompt Caching: 고정 도구 끝, 시스템, 직전 완료 이력 끝의 3개 ephemeral 경계. SDK가 실제 전송한 JSON으로 확인했다. 실제 공급자 cache hit·토큰 비용 실측은 아직 하지 않았다.
- 모델 응답 중 기본 학원이 바뀌어도 다른 학원에 안내문을 저장/계량하지 않도록 saveForAcademy·monthlyConfirmedForAcademy에서 같은 트랜잭션의 소유 컨텍스트를 대조한다. 기존 save·월 조회 계약은 유지한다.
- 이력은 최근 3개 완결된 사용자 턴(tool_use/result 포함), 컨텍스트 30분/256개·컨텍스트당 64개 요청 결과/32개 초안으로 제한한다. 재시작/만료는 410, 자동 재기록 없음. 응답 유실은 같은 UUID와 승인 카드로 재확인한다. 저장 성공 후 사용량 읽기 실패는 저장 실패로 바꾸지 않는다. 외부 5xx는 동일 승인으로 재시도할 수 있다.
- 기존 단발 안내문 preview API/Composer는 사용처 확인 후 폐기했다(404 회귀 검사). 기존 저장 목록·수동 저장·사용량 API와 출결 REST는 다른 화면 호환을 위해 보존했다. 공용 대시보드·운영 설정·APK는 변경하지 않았다.

## 실행 근거

| 검사 | 실행 결과 | 확인 범위 |
|---|---|---|
| 관련 Java 단위·컨트롤러·실제 SDK 로컬 HTTP | 48건 통과 | 동명이인 강제 선택, 임의/변조/병렬 confirm 차단, 계정/학원/대화 토큰 격리, 멱등·동시 승인, 캐시 경계·도구 JSON |
| CoordinatorMySqlTest | 16건 통과, 생략 0 | 새 에이전트→실제 F2R 서비스·MySQL: 사람 후보 선택→초안 0행→승인 1행/다른 학생 0행→재시도 1행→undo 후 원본 1행·superseded. 기존 출결/채점/수강료 회귀 포함 |
| ParentNoticeMeteringMySqlTest | 12건 통과, 생략 0 | 새 에이전트 승인 전 초안/ledger/counter 0→승인 뒤 각각 1→같은 승인 재시도 증가 0. 기존 MCP/원자성/월 경계/동시성 유지 |
| Chromium 앱/업무 화면 | 최초 36건 통과, 사용량 조회·카드 자세 변경 후 업무 15건 재검증 통과 | 폼 0, 가린 후보·승인·undo, 응답 유실 UUID 유지, 업무/일반 대화 분리, 한글 조합·44px·360px, 새싹 7몸짓·콘솔/자산 오류 0 |
| JS | 9건 통과 | 기존 자유대화 payload/출처/오류와 새 업무 행동 payload 분리 |
| 실제 로컬 Spring Boot·격리 MySQL 부팅 | health UP·미인증 업무 POST 401·로그인 화면 Chromium 2건 통과 | 새 빈 구성·보안 필터·좁은 화면 로그인. 별도 127.0.0.1:18083 사용, 기존 8080 프로세스 무접촉 |
| bootJar·diff 검사 | 성공 | 서버 패키징, 공백 오류 0 |

MySQL은 로컬 Docker의 매 실행 전용 스키마를 생성·삭제했다. 실제 외부 Claude/API 키를 사용하지 않았으며, SDK 시험은 로컬 HTTP 응답으로 tool_use 직렬화·캐시 지시를 확인했다. 업무 화면 시험은 모의 HTTP, 로그인 화면은 실제 로컬 서버다. 이를 Fold6·실제 Claude 통과로 간주하지 않는다.

재현: `./gradlew test --tests '*Codi*Test' --tests '*DashboardAttendance*Test' --tests '*ParentNoticeOwnershipTest' --tests '*ParentNoticePreviewTest' bootJar`; 기존 격리 MySQL 작업에서 `CoordinatorMySqlTest`, `CODI_NOTICE_TEST_*`를 빈 일회용 스키마로 지정한 `ParentNoticeMeteringMySqlTest`; `node --test src/test/js/codi_chat.test.js src/test/js/codi_work_agent.test.js`; `e2e/unified-assistant`의 codi-attendance/codi-notices/codi-mobile 및 실제 로컬 서버의 codi-login-layout.

![M3 안내문 승인 전 화면 — 모의 HTTP, 실기기 아님](notice-chat-mock.png)

## 연산4 독립 검수·현장 게이트

검수 대상은 이 PR의 고정 SHA다. §4의 동명이인·승인 전 미기록·중복/멱등·undo·권한/계정·격리·가명 데이터/실제 계정·화면 8항목과 M3 스펙을 대조해 PASS/NEEDS_CHANGES를 남긴다. Codex 자체 시험은 독립 검수가 아니다.

PASS 뒤 별도 시험 서버에 해당 SHA의 JAR/정적 자산을 배포하고, 원장 권한·사업체·가명 동명이인 2명이 준비된 Fold6에서 실제 Claude로 다음을 녹화·DB 전후 대조한다.

1. 앱 아이콘→로그인→학원 업무에서 「코디시험민수 결석」 → 가린 학년·반 후보 → 승인 전 출결 0 → 선택 대상 1건/다른 학생 0 → 재시도 추가 0 → 10분 취소 시 원본 보존.
2. 「금요일 휴원 안내문 써줘」 → 초안 → 승인 전 저장/계량 0 → 승인 후 초안/사용량 +1 → 재시도 추가 0.
3. 학원 업무 입력/이력이 자유대화 요청에 포함되지 않음, 폼 0, 임의 confirm은 서버 거절. 공급자 usage의 cache read/creation도 별도 확인.

main 병합·시험 서버 배포·AWS 변경·실제 Claude·Fold6 시험은 이번 구현 세션에서 수행하지 않았다. Android 1차 전체 완료와 시험 준비 알림은 계속 보류한다. 채점·장부 도구는 M3-b 후속이다.
