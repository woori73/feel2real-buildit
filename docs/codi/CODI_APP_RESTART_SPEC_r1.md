# 코디 앱 재시작 스펙 r1 — 「코디 앱 = 학원운영 프로그램」

- 작성: 차원연산4 · 2026-12-05 · 원장 결정 반영 · 기준: [BUSINESS_MODEL_STAGES_r1](BUSINESS_MODEL_STAGES_r1.md) 2·3절
- 이전 작업: [M1_APP_BUILD_SPEC_r1](M1_APP_BUILD_SPEC_r1.md) · [M2B_ATTENDANCE_SPEC_r1](M2B_ATTENDANCE_SPEC_r1.md) · [M3B_GRADING_SPEC_r1](M3B_GRADING_SPEC_r1.md) (앱 안 비서 1차, 멈춤)
- 구현 담당: 원장 지정 대기

## 0. 목표 한 줄

원장이 **코디 앱 안에서 말하고 찍으면** F2R 서버가 학원 일을 처리한다. Claude 가입·Claude 앱 열기가 필요 없다. 지금의 「Claude 가입 앱」(`/codi` = Claude 열기 안내)을 끝낸다.

## 1. 원장 결정 (12.5)

| 결정 | 내용 |
|---|---|
| 올인 | 현재 학원운영 프로그램을 코디 앱으로 |
| AI 원칙 | 응대는 Muse Spark **Standard**(학습 미사용, 4절), 만들기는 Claude(원장 구독) |
| 문제제작 | Claude Opus, 대기열. **유료 160문항(4세트) 2만원** |
| 사업계획서 등 문서 쓰기 | Claude, 대기열 |
| 커넥터 | 남긴다(Claude 쓰는 원장용). 주력 아님 |
| 데스크톱 버튼 앱 | 하지 않음(「PC 입력」은 코디 개념과 맞지 않음) |
| **자유대화 없음** | 철저히 업무 AI 코디. 업무가 아닌 말에는 「학원 업무만 도와드려요」로 짧게 답하고 모델을 부르지 않는다 |

## 2. 지금 있는 부품 (코드로 확인, 2026-12-05 main)

| 부품 | 위치 | 상태 |
|---|---|---|
| 학원 업무 화면(말·사진·카드 승인) | `templates/codi_chat.html` + `static/js/codi_work_agent.js` | **연결된 주소 없음**(`/codi`가 `codi_start`로 바뀜) |
| 업무 도구 루프 | `CodiWorkAgent` (`POST /api/dashboard/codi-agent/conversation`, JSON·사진 multipart) | 있음. 도구: 학생 찾기, 출결 초안, 안내문 초안, 수납·손익 보기, 수납 초안, 확정·되돌리기, 사진 채점 |
| 모델 연결 자리 | `CodiAgentModel`(대화+도구), `CodiGradingVision.Model`(사진) | 구현은 Claude(`ClaudeCodiChatEngine`)뿐, 전역 OFF(`anthropic.enabled:false`) |
| Muse Spark 도구 호출 | `newstart/llm/MuseSparkToolsService` (OpenAI 호환 `tools`) | 운영 사용 중(지피지기). 코디 도구 목록과는 별개 |
| Muse Spark 사진 | `app.newstart.vision` (`META_VISION_*`) | 운영 사용 중(채무 이미지 추출, 12.2초) |
| 규칙 분석 | `AssistantCommandParser` (출결·안내문 등 문장 규칙) | 있음 |
| 호출 한도 | `AssistantModelBudget` (분당 6, 하루 60) | 있음 |
| 원장 범위 | `ParentNoticeService.ownerAcademyId` — 요청마다 원장의 학원을 다시 확인 | 있음 |
| 앱 껍데기 | `mobile/codi` (Capacitor, 시작 주소 `/codi`), Android 음성 입력(#1259) | 있음 |
| 맡기기 대기열 | `f2r_pc_task_request` 등 PC 작업 대기열, 제작 횟수 카운터 | 있음 |

→ **새로 만드는 것은 「Muse Spark 연결 2개 + 주소 전환 + 학원 단위 스위치 + 맡기기 버튼」이 거의 전부다.** 화면은 새로 만들지 않는다(멈춘 이유를 되풀이하지 않음).

## 3. 바꿀 것

### P1. 주소 전환과 학원 단위 스위치
- 설정 `buildit.codi-app.academy-ids`(쉼표 목록, 기본 빈 값). **목록에 있는 학원의 원장**이 `/codi`를 열면 학원 업무 화면(`codi_chat`)을, 그 밖은 지금 화면(`codi_start`)을 보여 준다.
- `POST /api/dashboard/codi-agent/conversation`도 같은 목록으로 막는다(목록 밖 403 + 「준비 중」 안내).
- 처음 목록: F2R 교습소 한 곳. 전역 스위치(`anthropic.enabled`)는 건드리지 않는다.

### P2. Muse Spark 대화 엔진 — `MuseSparkCodiAgentModel implements CodiAgentModel`
- `Part`(text·tool_use·tool_result) ↔ OpenAI 호환 `messages`·`tools`·`tool_calls` 변환.
- 도구 목록은 `CodiWorkAgent`가 쓰는 것과 같은 허용 목록만 보낸다. 모델이 목록 밖 함수를 부르면 버린다(`MuseSparkToolsService`와 같은 방식).
- 설정: `buildit.codi-app.engine=muse|claude`(기본 `muse`). Muse Spark는 reasoning 모델이라 `max-tokens` 8000 이상(낮으면 content null — 운영 기록).
- 주소·키는 기존 Meta 설정을 쓰되 **모델은 Standard**(`buildit.codi-app.muse-model`, 4절). Contributor 모델로 보내지 않는다.
- 실패·시간 초과·한도 초과: 규칙 분석으로 처리했다고 알린다(기존 `AssistantModelBudget` 원칙). 기록은 하지 않는다.

### P3. 규칙 먼저 — 출결은 AI 없이
- 「○○ 출석·등원·왔어·결석·지각」 문장은 모델을 부르지 않고 규칙으로 학생 찾기 → 출결 초안 카드까지 만든다(즉시, 비용 0). 같은 이름이 여럿이면 기존 선택 카드.
- 모델은 안내문처럼 글을 써야 하거나 규칙이 못 알아들을 때만 부른다.

### P4. Muse Spark 사진 채점 — `MuseSparkGradingVision implements CodiGradingVision.Model`
- 입력·출력 모양은 지금 Claude 구현과 같다(문항별 학생 답·정오·확인 필요).
- **5절 시험 세트를 통과하기 전에는 켜지 않는다.** 통과 전 사진 채점은 「채점은 준비 중」 안내.

### P5. 맡기기 — 문제제작·사업계획서
- 업무 화면에 「맡기기」 카드 2종: 문제제작(학교·학년·범위), 사업계획서(공고 양식 첨부).
- 기존 PC 작업 대기열로 올린다. 실제 작성은 Claude(원장 구독 세션).
- 문제제작 카드에는 「160문항(4세트) 2만원 · 결제 확인 후 제작」을 보여 준다. 결제 확인은 당분간 원장(관리자)이 수동으로 하고, 확인 전에는 제작을 시작하지 않는다.
  - 서버에 「결제 확인 전 대기」 상태가 없으면 이번 범위에서 상태 하나를 추가한다(마이그레이션이면 `docs/WORKFLOW.md` §4 번호 정책).
- 진행 상황·완성본은 업무 화면 카드로 받는다(기존 완성 파일 전달 재사용).

### P5-1. 자유대화 제거
- `codi_chat.html`의 「자유대화」 탭·인사말(「코디와 자유롭게 대화하세요」)·자유대화 음성 버튼을 없애고 학원 업무 화면 하나만 남긴다. 마이크는 업무 입력에 붙인다.
- 서버의 자유대화 경로(`CodiGeneralConversation`, `UnifiedAssistantController`의 일반 대화 연결)는 앱에서 부르지 않는다. 코드 삭제는 다른 사용처를 확인한 뒤 별도 PR로 한다.
- 업무 도구 루프(`CodiWorkAgent`)가 업무와 무관한 요청을 받으면 모델 호출 없이 거절 문구를 돌려준다.

### P6. 앱 껍데기 정리
- `mobile/codi` 시작 주소는 그대로 `/codi`(P1이 화면을 바꿈). Claude 열기 단계·복사 안내는 업무 화면 대상 학원에서 보이지 않는다.
- woori73/feel2real-buildit#1431(Claude 열기 개선)은 머지하지 않는다. 그 PR이 고치던 앱 시작 테스트 18번은 이 작업에서 업무 화면 기준으로 다시 쓴다.

## 4. 개인정보와 Muse Spark 요금제

| 요금제 | 모델 | 가격(100만 토큰, 입력/출력) | 학습 사용 | 속도 제한 |
|---|---|---|---|---|
| Standard | `muse-spark-1.3` | $1.25 / $4.25 | **쓰지 않음** | 3,000 RPM |
| Contributor | `muse-spark-1.3-contributor` | $0.10 / $0.20 | Meta가 학습에 씀 | 150 RPM |

(원장 전달 12.5. 가격·조건은 계약 화면 기준으로 다시 확인)

- **코디 앱(P2 업무 대화·P4 사진 채점)은 Standard로 보낸다.** 학원 고객 자료가 들어가는 상용 응대이기 때문이다. 같은 모델이라 코드는 같고 모델 이름만 다르다.
  - 설정을 따로 둔다: `buildit.codi-app.muse-model`(기본 `muse-spark-1.3`). 기존 `META_JIPJIGI_MODEL`(Contributor)을 재사용하지 않는다. 키는 같은 Meta 계정 키를 쓰되 환경변수로만 주입한다.
- 그래도 지킨다: 모델에는 학생 실명·연락처를 보내지 않고 가린 참조(`Student.ref`)만 보낸다. 채점 사진은 이름 없는 학습지만, 이름·수험번호가 보이면 채점을 멈추고 「이름이 보입니다」로 돌려준다.
- Contributor는 고객 자료가 없는 일(공개 홍보 문구 등)과 원장이 허용한 입시상담에만 쓴다.
- **품질은 시험으로 정한다**: 엔진은 설정(`buildit.codi-app.engine=muse|claude`)으로 바꿀 수 있게 만든다. Muse Spark가 5절 시험 세트를 통과하지 못하면 그 기능만 Claude(기존 `ClaudeCodiChatEngine`·Claude 채점 구현, 비용은 AWS 크레딧 또는 전용 키)로 돌린다.
- 원가 기록: 기능별 호출 수·입출력 토큰을 사용량에 남긴다(reasoning 모델이라 출력 토큰이 많다). 파일럿 원가표 검증에 쓴다.
- 학부모 연락처는 받지 않는다(기존 입력 검사 유지).

## 5. 시험 세트 (켜기 전 통과 기준)

| 기능 | 시험 자료 | 통과 기준(원장 확정 필요) |
|---|---|---|
| 출결(P3) | 교습소 학생 이름 받아쓰기 변형 30문장(띄어쓰기·비슷한 이름 포함) | 틀린 학생 초안 0건 |
| 안내문(P2) | 휴원·보강·시험 안내 10건 | 학생 실명·연락처 0건, 원장 수정 없이 쓸 수 있는 비율 기록 |
| 사진 채점(P4) | 교습소 지난 채점(11.19 40문항, 11.21 6장, 11.23 135문항) + 교사 채점 결과 | 교사 채점과 문항 일치율 **안**: 95% 이상, 틀린 「정답」 판정 0건(애매하면 「확인 필요」) |

- 시험 자료는 학원 실제 기록이라 저장소에 넣지 않는다. 결과 숫자만 [EVAL_RESULTS](../f2r-llm/EVAL_RESULTS.md) 형식으로 기록한다.

## 6. 일정 (1주, 발표 12.15 전)

| 날 | 할 일 | 확인 |
|---|---|---|
| 1 | P1 주소·스위치 | 목록 학원만 업무 화면, 나머지 그대로 |
| 2~3 | P2 Muse 엔진 + P3 규칙 출결 | 단위 테스트(given/when/then), 출결 시험 세트 |
| 4 | P5 맡기기 | 대기열에 올라가고 결제 확인 전 제작 안 됨 |
| 5 | P4 사진 채점 연결 + 시험 세트 실행 | 통과 시에만 켬 |
| 6~7 | 교습소 실제 사용, P6 앱 정리 | 하루 업무를 앱만으로 끝내는지 |

## 7. 검증
- 함수마다 단위 테스트(given/when/then). Muse Spark는 `HttpClient` 대역으로 시험하고, 실제 호출은 `*IntegrationTest`로 분리.
- 운영 배포 뒤 교습소에서 출결 1건·안내문 1건 실제 확인(테스트 쓰기는 studentId 46만).
- 문서 동기화: 엔드포인트 동작이 바뀌면 [API.md](../API.md), 상태 추가 시 [DOMAIN.md](../DOMAIN.md).

## 8. 하지 않는 것
- 기능마다 새 화면 만들기, 자유대화(일반 상담) — 원장 12.5 「자유대화 없애고 철저히 업무 AI 코디로」.
- 전역 Claude 스위치 켜기, 서버에서 Claude API로 응대.
- 앱 안 결제 버튼(결제는 앱 밖, 수동 확인).
- 시험 세트 통과 전 사진 채점 켜기.

## 9. 확장 순서 (원장 12.5)

앱은 **학원운영으로 시작해 다른 맥락으로 넓힌다.** 첫 확장은 정부지원코디와 사업계획서코디다. 같은 업무 화면에 코디를 더하는 방식이고, 새 앱·새 화면을 만들지 않는다.

| 순서 | 코디 | 앱에서 하는 일 | AI |
|---|---|---|---|
| 1 | 학원운영 | 출결·채점·수납·학생부·안내문 (3절 P1~P4) | 규칙 + Muse Spark |
| 2 | **정부지원코디** | 「우리 학원이 받을 수 있는 지원 찾아 줘」 → 기존 공고 목록(`f2r_gov_support_list`와 같은 서버 자료)을 마감 순 카드로 | 목록은 서버, 설명은 Muse Spark |
| 2 | **사업계획서코디** | 정부지원 카드에서 「이 공고 계획서 맡기기」 → 양식 첨부 → 대기열 → 완성본 카드 | Claude (대기열, 3절 P5) |
| 3 | 다음 업종 | 학원에서 쓴 같은 틀(맥락 기록 → 초안 → 확인 → 기록)로 | 같은 원칙 |

- 정부지원코디는 **알아보기**, 사업계획서코디는 **서류 쓰기**다(역할 구분, [CONTI_G_r1](shorts/CONTI_G_r1.md) 원장 12.5).
- 2단계는 1단계(학원운영)가 교습소에서 하루 업무를 앱만으로 끝낼 수 있을 때 시작한다. 계획서·제출은 원장이 직접 한다(코디는 제출하지 않음).
