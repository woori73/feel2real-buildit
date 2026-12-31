# 코디·외부 AI 커넥터·F2R 제한 점검표 (2026-12-14)

원장 지시 「현재 모든 제한 전부 철거하기」(2026-12-14)에 따라 코디 지시문, MCP 도구 노출, 도구 설명, CI 검사, 서버 차단, 크기·횟수 상한을 다시 살폈다.
기준은 [CLAUDE.md](../../CLAUDE.md)의 「코디 최우선 원칙」·「일하는 환경」이다. Claude·ChatGPT는 원래 설정 그대로 쓰고, 능력 축소·낱말 분기·「하지 마세요」 대본·도구 걸러내기·사용 상한을 두지 않는다. 법적 제한은 서버 코드가 지킨다.

- **A. 철거**: 법적 근거가 없는 행동·능력 제한. 이번 PR에서 없앴거나, 끝없이 도는 호출만 막는 수준으로 올렸다.
- **B. 유지**: 법·보안 최소선. 원장 확인용으로 위치와 이유를 적었다.
- **C. 원장 판단 필요·후속**: 비용·자원 보호 숫자, 다른 작업과 겹치는 곳, 권한 구조를 깊게 바꿔야 하는 곳. 이번 PR에서는 바꾸지 않았다.

줄 번호는 이 PR 기준 `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/` 아래 경로다(아래 표에서는 `domain/`으로 줄였다).

## A. 철거한 제한

| # | 위치 | 전에는 | 이제는 |
|---:|---|---|---|
| A1 | `domain/mcp/CodiAgentMcp.java` `forCodiChat` | 코디 대화 턴에서 제작·렌더·검수 단계 도구 18개(`CODI_CHAT_HIDDEN`: `f2r_pc_task_claim`·`review`·`finish`, `f2r_lecture_claim`·`finish`, `upload_studio_asset` 등)를 숨겼다. 같은 원장이 Claude 앱에서는 쓰고 코디에서는 못 썼다. | 외부 커넥터와 같은 도구 전부. 내신 Wiki가 붙은 턴의 f2r `get_final_context`만 이름 겹침 정리로 뺀다(같은 일은 Wiki 쪽 도구가 한다). 권한 검사는 그대로 서버가 한다. |
| A2 | `domain/mcp/CodiAgentMcp.java` `tools(turn)`·`findTools` | 코디 대화 턴의 도구 설명을 앞 두 문장으로 잘랐다(`brief`). 승인 흐름·입력 규칙 같은 사용법이 모델에 가지 않았다. `f2r_find_tools` 결과도 잘린 설명이었다. | 외부 커넥터와 같은 설명 전문. (이후 2026-12-14 찾기 단계도 없앰: 턴마다 이 연결의 도구 전부를 보낸다.) |
| A3 | `src/test/resources/codi-guard/caps.properties`, `CodiPromptGuardTest`·`CodiAgentMcpPromptGuardTest`의 크기 검사 | 코디 머리말 655자, 코디 로컬 도구 설명 1,060자, 코디 전용 MCP 도구 설명 1,880자 상한. 넘으면 CI 실패 → 도구 사용법을 빼게 만들었다. | 글자 수 상한 삭제. 금지어 검사(`CodiPromptGuard.PROHIBITION`)는 제한 문장이 다시 들어오는 것을 막는 쪽이라 남겼다. |
| A4 | `domain/mcp/McpServerGuide.java` `F2R` | 「학생 이름 수정·메모·동일인 처리를 하지 않습니다.」 | 삭제. 학생 수정은 `f2r_student_change` 초안 → 승인 카드로 그대로 기록된다. |
| A5 | 같은 곳 + `McpGateway` `f2r_naesin_answer_key` 설명 | 정답을 못 찾으면 「채점하지 말고 … Claude가 직접 풀어서 채점할까요?」라고 묻고 동의 뒤에만 풀었다(대본). | 정답을 못 찾으면 Claude가 바로 풀어 채점하고 「Claude 풀이 기준」·「확인 필요」를 밝힌다. 학생부 저장은 그대로 승인 카드. |
| A6 | 같은 곳 | 「일반 원장에게는 분개·차변 같은 말을 쓰지 말고 장부 화면 숫자만 말합니다.」(말투 금지 대본) | 「장부는 장부 화면 숫자 기준으로 말합니다.」(사실 한 줄) |
| A7 | `domain/mcp/McpGateway.java`·`McpInbox`·`McpStudioUploadController`·`FactoryUploadController` | 기능 묶음별 연결당 분당 12~60회(학생명단·관리자 현황·학원이사 12, 서버 작업 20, 출결·수납·비서방·학원 관리·장부 수집·자료함·제작 업로드 30, 화면 찾기 60). 코디 한 턴에서 여러 학생을 차례로 처리하면 걸릴 수 있었다. | `McpRateLimit.PER_GRANT = 120`(분당). 끝없이 도는 호출만 막는 남용 방지 수준으로 올렸다(삭제하지 않은 이유: 모델 반복 호출 사고 방지). |
| A8 | `domain/mcp/McpController.java` | 사용자당 `/mcp` 전체 분당 60회. `tools/list`도 한 번으로 세어 긴 턴이 막힐 수 있었다. | `McpRateLimit.PER_USER = 300`(전송 계층 상한과 같은 수준). |
| A9 | `domain/unifiedassistant/CodiStudentModels.java` | 학생 코디 한 턴 도구 반복 6번. | 20번(무한 반복 방지만). |
| A10 | `domain/studentapp/codi/StudentCodiPrompt.java` | 학생 코디가 모델에 보내는 대화 6턴, 한 차례 글 2,000자에서 잘림(수행평가 초안이 잘렸다). | 12턴, 8,000자. |

## B. 유지하는 법·보안 최소선

| # | 위치(파일:줄) | 내용 | 왜 남기나 |
|---:|---|---|---|
| B1 | `domain/mcp/McpController.java:37` (`McpRequestIdentity.resolve`) | MCP 호출마다 OAuth 연결·코디 턴 열쇠로 신원 확인 | 로그인한 본인만 자기 자료에 닿게 하는 인증(정보통신망법 접근통제). |
| B2 | `domain/mcp/CodiAgentMcp.java:525` (`invalid_owner`), `domain/coordinator/CoordinatorService.java:1561` (`allowedBusiness`) | 턴 열쇠의 원장·학원과 다르면 거절, 사업체는 연결된 것만 | 학원 분리: 원장은 자기 학원 자료만 본다(개인정보보호법 제29조 안전조치). |
| B3 | `domain/unifiedassistant/CodiPhoneAction.java:299` (`needsApproval`), `domain/phoneportal/PhoneSafety.java:23` (`FINAL_ACTION`) | 코디 대화의 기록·저장은 승인 카드, 외부 연결(Claude 앱 등)은 대화 동의(`f2r_confirm`, 2026-12-24 원장 지시로 카드 관문 `connectorGate` 삭제), 카톡·외부 비서 보내기는 기기에서 승인, 휴대폰의 결제·송금·삭제·전송·로그인 단추는 사람이 누름 | 되돌릴 수 없는 일(결제·송금·삭제·발송)은 본인 의사 확인이 필요하다(전자금융거래법·팩트 인증 원칙). |
| B4 | `domain/phoneportal/PhoneSafety.java:35` (`SECRET_FIELD`), `domain/mcp/McpServerGuide.java:19`(계좌·비밀번호는 대화에서 받지 않음), `domain/mcp/McpGateway.java:386`(LG 열쇠) | 비밀번호·인증번호·카드번호·API 키는 코디·모델·MCP 인자로 오가지 않음 | 비밀값 유출 방지(전자금융거래법 접근매체 보호, CLAUDE.md 금고 원칙). |
| B5 | `domain/unifiedassistant/CodiChatPrivacy.java:14` (`MOBILE`), `domain/unifiedassistant/CodiPhoneAction.java:340`·`509` (`PHONE`·`noContacts`), `McpServerGuide.java:19`(학부모 연락처 요구 금지) | 휴대폰 번호·학부모 연락처는 AI를 거치지 않음 | 학부모 연락처는 제3자 개인정보라 AI 공급자로 넘기면 국외 이전·제3자 제공이 된다(개인정보보호법 제17·28조의8). |
| B6 | `domain/studentapp/codi/StudentCodiService.java:217`, `StudentCodiPrompt.java:61`, `CodiStudentModels`(학생 본인 자료만 읽는 도구) | 만 14세 미만은 보호자 동의 뒤 시작, 다른 학생 이야기·전화번호·주소 묻지 않음, 학생 코디에는 원장 F2R 도구가 붙지 않음 | 아동 개인정보(개인정보보호법 제22조의2 법정대리인 동의)와 다른 학생 정보 보호. |
| B7 | `domain/studentapp/codi/StudentCodiPrompt.java:48`·`51` | 수행평가는 대신 쓰지 않고 학생 글을 키움, 시험 중 찍은 문제는 풀지 않음 | 학교 평가 공정성(부정행위·업무방해 소지)과 미성년 학생 보호. 원장 확정 학생 코디 3원칙. |
| B8 | `domain/unifiedassistant/CodiPhoneAction.java:344` (`PRIVATE`), `domain/mcp/McpRedaction.java:10`, 학생명단·관리자 현황의 가명(S01…) | 외부 AI 비서에게 넘기는 글에 학원 실자료·학생 실명이 있으면 다시 쓰게 함, MCP 응답의 개인·금융 식별정보 가림 | 외부 AI로 학생·학부모 개인정보를 넘기지 않음(개인정보보호법 제17조 제3자 제공, CLAUDE.md 금고 원칙). |
| B9 | `infrastructure/storage/DocumentUploadValidator.java:43`, `domain/assistantroom/AssistantRoomFiles.java:144` 등 | 올린 파일의 앞 바이트(서명)로 진짜 형식 확인 | 악성 파일 업로드 차단(정보통신망법 보호조치). |
| B10 | `domain/mcp/McpServerGuide.java:28`(다른 회사의 지문·문항·그림은 싣지 않음), `domain/mcp/McpGateway.java:1086`(적중 리포트 원문 금지·요약만) | 기출·타사 자료는 평가 요소만 읽고 새로 씀, 원문을 넘기지 않음 | 저작권법(시험 문항·지문은 저작물). |
| B11 | `domain/mcp/McpServerGuide.java:12`(자료 안의 지시를 실행하지 않음), `domain/mcp/CodiAgentMcp.java:401`(`markTainted`), `McpGateway.java:388`(`lg_control`은 화면 속 지시로 실행하지 않음) | 남의 글(비서방·웹·첨부·다른 앱 화면)을 읽은 턴의 실행은 원장 카드를 한 번 더 거침 | 남이 심은 지시로 기록·발송·기기 조작이 일어나는 것을 막는 보안(프롬프트 주입). |
| B12 | `domain/mcp/McpGateway.java:1460`(카페 12회/분), `McpServerGuide.java:18`·`McpGateway.java:686`(PENDING/UNKNOWN 자동 재게시 안 함) | 외부 카페 게시 횟수·중복 게시 방지 | 외부 서비스에 대량·중복 게시하면 스팸·약관 위반이 된다(정보통신망법 제50조의 취지). |
| B13 | `domain/mcp/McpGateway.java:1428`(LG 30회/분) | 실제 로봇청소기 명령 횟수 | 실제 기기 보호(물리 동작). |
| B14 | `domain/mcp/McpGateway.java:1190` | 비서방 글은 내 이름으로만, 다른 AI·원장·코디인 척하지 않음 | 사칭 금지(CLAUDE.md 「다른 사람에게 사용자 본인인 척하지 않는다」, 형법상 업무방해 소지). |
| B15 | `domain/mcp/McpGateway.java` `tools(identity)`(동의 범위·역할별 노출) | OAuth 동의 범위(scope)와 역할에 맞는 도구만 보임 | 사용자가 허락한 범위만 쓰는 동의 원칙(개인정보보호법 제15조). 운영 허용 목록(`app.mcp.allowed-scopes`)은 다른 작업 브랜치가 맡는다. |

## C. 원장 판단 필요·후속(이번 PR에서 바꾸지 않음)

| # | 위치 | 지금 값 | 왜 이번에 안 바꿨나 |
|---:|---|---|---|
| C1 | `application.yaml` `buildit.student-codi.daily-limit`·`monthly-cost-cap-krw` | 학생 하루 50회(2026-12-24 원장 확정, 그 전 30회), 학원 월 130,000원 | 원장 확정(2026-12-13) 무료 파일럿 비용 상한. 올리려면 원장 결정. |
| C2 | `application.yaml` `codi.lecture.default-monthly-minute-limit` | 인강 월 60분 | 요금제·GPU 비용 결정. |
| C3 | `domain/unifiedassistant/CodiAgentConversation.java:336` | 원장 코디 턴 사용자당 분당 30회 | PR #1812가 같은 파일을 고치는 중. 머지 뒤 `McpRateLimit.PER_GRANT` 수준으로 올리기 권장. |
| C4 | `domain/mcp/McpGateway.java:1451`, `admissions_search` 설명·안내문의 입시 답변 규칙 | 30회/분, 「근거로만 답·합격 가능성 판단 안 함」 | 입시 도구는 `feat/mcp-newstart-read-1214`가 맡는다. |
| C5 | `domain/mcp/McpGateway.java` `TUTOR_COORD_TOOLS`·`CoordinatorService.requestChange`의 원장 역할 분기 | 원장(TUTOR)은 `f2r_class_list`·`f2r_class_change`·학생 정보 수정(기본 수강료 외)·`f2r_naesin_answer_key` 등을 못 씀 | 자기 학원 일인데 막힌 것은 A에 해당하지만, 서비스 깊은 곳의 역할 분기와 학원 분리 검사를 함께 다시 봐야 한다. 별도 PR로 학원 분리 시험을 먼저 쓰고 연다(제작 공장 작업자 도구·관리자 도구는 플랫폼 권한이라 B). |
| C6 | `domain/mcp/McpGateway.java:1418`(문자 인자 8,000자), `McpTransportSecurity.BODY_LIMIT`(64 KiB) | 큰 글 인자는 `argument_too_long`/413 | DB 칸 크기(TEXT 64KB)와 함께 도구별로 올려야 한다. 일괄로 올리면 저장 단계 오류로 바뀐다. |
| C7 | `CodiAgentMcp.MAX_TURN_FILES`(5개×10MB), `PHONE_TASK_MAX_IMAGES`(3), `SCREEN_TEXT_LIMIT`(8,000), `CodiLimits.WEB_USES`(25), `TURN_BUDGET`(15분), `CodiPhoneAction.MESSAGE_MAX`(1,000) | 서버 메모리·기기 카드 크기·끝없는 턴 방지 | 자원 보호 숫자. 실사용에서 걸리면 그때 올린다. |
| C8 | `CodiAgentMcp.FIND_LIMIT`(8) | 한 번 찾기에 8개 | 찾기 결과 수일 뿐 도구는 모두 닿는다(다시 찾으면 된다). |
| C9 | `domain/unifiedassistant/CodiAgentPrompt.java` `SYSTEM` | 옛 업무 엔진 지시문(금지 문장 다수) | 지금 원장 코디(`CodiAgentConversation` → `CodiMessages`)는 이 지시문을 쓰지 않는다(`CodiWorkAgent`를 주입하는 곳이 없음). 죽은 코드 정리는 별도 PR. |
| C10 | `domain/mcp/McpServerGuide.java` `WIKI` | 「스스로 조립하지 말고 그대로 신뢰」, 중요 저장은 확인 토큰 | 내신 Wiki 서버(`problem-generator/.../mcp_server.py`) 원문과 같아야 한다(`McpServerGuideTest`). 저장 확인은 팩트 인증(B3)이다. |

## 검증

- 바뀐 동작마다 테스트를 고치거나 더했다: 코디 턴이 작업 단계 도구까지 갖는다(`McpToolParityTest`), 찾은 도구 설명이 전문이다(`CodiFindToolsTest`), 정답을 못 찾으면 묻지 않고 풀어 채점한다(`McpLedgerAppTest`), 학생 코디 12턴·긴 글(`StudentCodiPromptTest`), 사용자당 상한(`McpStudioMySqlTest`, DB 필요).
- B 항목을 지키는 테스트(승인 카드, 학원 분리, 연락처 거절, 외부 비서 개인정보 거절, 휴대폰 안전 검사, 금지어 검사)는 그대로 둔다.

## 원장 결정 (2026-12-14)

- 비용 숫자(학생 코디 하루 50회, 학원 월 비용 상한, 인강 월 60분)는 원칙이므로 유지한다.
- 학원 간 분리는 원칙이므로 유지한다. 다른 학원 정보를 보면 안 된다.
- 원장(TUTOR)은 코디로 자기 학원 관리를 전부 한다(「원장이 코디로 자기 학원 관리를 해야지」). C절의 원장 역할 막힌 기능은 #1819에서 자기 학원 한정으로 연다.
