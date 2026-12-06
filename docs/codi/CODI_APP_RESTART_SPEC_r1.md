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
| AI 원칙 | 일상 업무와 사진 채점은 Muse Spark Contributor로 시작한다. AWS Bedrock이 열리면 일상 업무는 Claude Haiku로, 사진 채점은 Claude Sonnet으로 교체한다(원장 12.5). 교체 전 5절 시험 세트를 Sonnet으로 한 번 돌려 통과를 확인한다. 문제제작·사업계획서는 Claude 대기열(원장 구독)에 맡긴다. |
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

기존 화면과 도구를 학원 단위 스위치에 연결하고, 업무·채점 엔진과 맡기기 버튼을 추가한다.

## 3. 바꿀 것

### P1. 주소 전환과 학원 단위 스위치
- 설정 `buildit.codi-app.academy-ids`(쉼표 목록, 기본 빈 값). **목록에 있는 학원의 원장**이 `/codi`를 열면 학원 업무 화면(`codi_chat`)을, 그 밖은 지금 화면(`codi_start`)을 보여 준다.
- `POST /api/dashboard/codi-agent/conversation`도 같은 목록으로 막는다(목록 밖 403 + 「준비 중」 안내).
- 처음 목록: F2R 교습소 한 곳. 전역 스위치(`anthropic.enabled`)는 건드리지 않는다.

### P2. 일상 업무 엔진 — Muse Spark Contributor로 시작
- 먼저 `MuseSparkCodiAgentModel`을 연결하고 운영 설정을 `buildit.codi-app.engine=muse`로 둔다. AWS Bedrock Haiku 호출이 통과하면 Bedrock 연결을 추가하고 `bedrock`으로 전환한다.
- 기존 `ClaudeCodiChatEngine`(= `CodiAgentModel` 구현)을 그대로 쓰고, 연결만 **AWS Bedrock**으로 한다(Anthropic Java SDK의 Bedrock 백엔드. 정확한 의존성·클래스 이름은 SDK 공식 문서로 확인, 추측 금지).
- 인증은 EC2 인스턴스 역할(IAM, Bedrock 모델 호출 권한)로 한다. 키를 YAML·코드에 두지 않는다.
- 설정: `buildit.codi-app.engine=bedrock|muse`(당분간 운영값 `muse`), 모델 이름은 설정값(Haiku 최신). 전역 `anthropic.enabled`는 건드리지 않고 이 설정으로만 켠다.
- **Prompt Caching 필수**(CLAUDE.md): 시스템 프롬프트·도구 목록에 캐시를 건다. 기존 구현의 캐시 지점을 유지한다.
- 실패·시간 초과·한도 초과: 규칙 분석으로 처리했다고 알린다. 기록은 하지 않는다.
- Muse Spark Contributor는 기존 `META_JIPJIGI_*` 설정과 도구 호출 형식을 재사용한다. 응답 최대 토큰 수는 8000 이상으로 설정한다.

### P3. 규칙 먼저 — 출결은 AI 없이
- 「○○ 출석·등원·왔어·결석·지각」 문장은 모델을 부르지 않고 규칙으로 학생 찾기 → 출결 초안 카드까지 만든다(즉시, 비용 0). 같은 이름이 여럿이면 기존 선택 카드.
- 모델은 안내문처럼 글을 써야 하거나 규칙이 못 알아들을 때만 부른다.

### P4. 사진 채점 — Muse Spark Contributor로 시작
- `MuseSparkGradingVision`을 기존 `CodiGradingVision.Model`에 연결한다. 4절에 따라 식별정보가 없는 답안 사진만 전송한다.
- 입력·출력 모양은 지금과 같다(문항별 학생 답·정오·확인 필요). 사진 캐시 지점 유지.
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

## 4. 개인정보와 AI 요금 (원장 12.5)

| 일 | 엔진 | 학습 사용 | 비용 출처 |
|---|---|---|---|
| 일상 업무(출결 외 대화·안내문·수납 등) | Muse Spark Contributor → Bedrock Haiku 호출 검증 후 전환 | Contributor 학습 사용 / Bedrock 학습 미사용 | Meta 사용료 → AWS 크레딧 |
| 사진 채점 | 우선 Muse Spark Contributor(5절 시험 통과 후 앱에 공개) → Bedrock 열리면 **Claude Sonnet으로 교체**(5절 시험 세트 통과 확인 후) | Contributor 학습 사용 / Bedrock 학습 미사용 | Meta 사용료 → AWS 크레딧 |
| 입시상담(앱, 원장 업무) | 당분간 Muse Spark Contributor → Claude Haiku (Bedrock), 질이 낮으면 Sonnet. Haiku 조건 A 측정: 사실 정확도 1.0·지어낸 숫자 0(#1441) | Contributor 학습 사용 / Bedrock 학습 미사용 | Meta 사용료 → AWS 크레딧 |
| 출결·학생 찾기 | 서버 규칙 | — | 0 |
| 문제제작·사업계획서 | Claude 대기열 | — | 원장 구독 |
| 일상 업무 예비(Haiku로 옮긴 뒤) | Muse Spark Contributor | Contributor 학습 사용 | Meta 사용료 |

- 원장의 12월 5일 결정에 따라 P2 일상 업무와 P4 사진 채점에 Contributor를 사용한다. Meta가 입력을 학습에 사용할 수 있으므로 다음 전송 조건을 두 경로에 적용한다. Contributor 기간에는 허용 목록(`buildit.codi-app.academy-ids`)을 **F2R 교습소 한 곳**으로 유지하고, 다른 파일럿 학원은 Bedrock으로 옮긴 뒤 연다.
- 그래도 지킨다: 모델에는 학생 실명·연락처를 보내지 않고 가린 참조(`Student.ref`)만 보낸다. 채점 사진은 이름 없는 학습지만, 이름·수험번호가 보이면 채점을 멈추고 「이름이 보입니다」로 돌려준다. 업로드 안내에 「이름 부분은 빼고 찍어 주세요」.
- **AWS 확인 결과(12.5)**: Activate Founders 크레딧이 Bedrock의 Anthropic 모델 사용료에 적용(잔액 약 $897, 만료 2028-10-31). 운영 EC2는 서울 리전, 역할 `f2r-ec2-ssm-role`.
  - 서울에서 Haiku·Sonnet 최신은 **Global 추론 프로필**로만 호출된다(처리 위치가 해외 AWS 리전일 수 있음) → 개인정보처리방침에 「AWS(해외 리전 포함)에 처리 위탁」을 추가한다.
  - 켜기 전 남은 설정(원장 승인 후 AWS에서): EC2 역할에 두 프로필 대상 최소 호출 권한(`bedrock:InvokeModel`, `bedrock:InvokeModelWithResponseStream`) 추가, 서울 Service Quotas의 계정 적용 토큰 한도 0 해결, Marketplace 최초 활성화.
  - 모델 ID·프로필 ARN은 설정값으로만 두고 코드에 박지 않는다.
- **품질은 시험으로 정한다**: 5절 시험 세트를 통과한 기능만 켠다. 떨어지면 엔진 설정으로 바꿔 다시 시험한다.
- 원가 기록: 기능별 호출 수·입출력·캐시 토큰을 사용량에 남긴다. 파일럿 원가표 검증에 쓴다.
- 학부모 연락처는 받지 않는다(기존 입력 검사 유지).

## 5. 시험 세트 (켜기 전 통과 기준)

| 기능 | 시험 자료 | 통과 기준(원장 확정 필요) |
|---|---|---|
| 출결(P3) | 교습소 학생 이름 받아쓰기 변형 30문장(띄어쓰기·비슷한 이름 포함) | 틀린 학생 초안 0건 |
| 안내문(P2) | 휴원·보강·시험 안내 10건 | 학생 실명·연락처 0건, 원장 수정 없이 쓸 수 있는 비율 기록 |
| 사진 채점(P4) | 교습소 지난 채점(11.19 40문항, 11.21 6장, 11.23 135문항) + 교사 채점 결과 | 교사 채점과 문항 일치율 **안**: 95% 이상, 틀린 「정답」 판정 0건(애매하면 「확인 필요」) |
| 사진 채점 Haiku 비교(원장 12.5) | 위와 같은 세트를 Bedrock 열린 뒤 Sonnet 시험 때 **Haiku로도 한 번** 돌림(추가 비용 수십 원) | 문항 유형별(객관식·O/X·서술형) 일치율을 Sonnet과 나란히 기록. Sonnet과 비슷한 유형이 있으면 그 유형만 Haiku로 돌릴지 원장이 결정(기본은 Sonnet) |

- 시험 자료는 학원 실제 기록이라 저장소에 넣지 않는다. 결과 숫자만 [EVAL_RESULTS](../f2r-llm/EVAL_RESULTS.md) 형식으로 기록한다.

## 6. 일정 (1주, 발표 12.15 전)

| 날 | 할 일 | 확인 |
|---|---|---|
| 1 | P1 주소·스위치 | 목록 학원만 업무 화면, 나머지 그대로 |
| 2~3 | P2 Muse Spark 연결 + P3 규칙 출결 | 단위 테스트(given/when/then), 출결 시험 세트 |
| 4 | P5 맡기기 | 대기열에 올라가고 결제 확인 전 제작 안 됨 |
| 5 | P4 사진 채점 연결 + 시험 세트 실행 | 통과 시에만 켬 |
| 6~7 | 교습소 실제 사용, P6 앱 정리 | 하루 업무를 앱만으로 끝내는지 |

## 7. 검증
- 함수마다 단위 테스트(given/when/then). 모델은 `mock` 대역으로 시험하고, 실제 Muse Spark·Bedrock 호출은 `*IntegrationTest`로 분리.
- 운영 배포 뒤 교습소에서 출결 1건·안내문 1건 실제 확인(테스트 쓰기는 studentId 46만).
- 문서 동기화: 엔드포인트 동작이 바뀌면 [API.md](../API.md), 상태 추가 시 [DOMAIN.md](../DOMAIN.md).

## 8. 하지 않는 것
- 기능마다 새 화면 만들기, 자유대화(일반 상담) — 원장 12.5 「자유대화 없애고 철저히 업무 AI 코디로」.
- 전역 `anthropic.enabled` 켜기(코디 앱은 자기 설정으로만 켬).
- 앱 안 결제 버튼(결제는 앱 밖, 수동 확인).
- 시험 세트 통과 전 사진 채점 켜기.

## 9. 확장 순서 (원장 12.5)

앱은 **학원운영으로 시작해 다른 맥락으로 넓힌다.** 첫 확장은 정부지원코디와 사업계획서코디다. 같은 업무 화면에 코디를 더하는 방식이고, 새 앱·새 화면을 만들지 않는다.

| 순서 | 코디 | 앱에서 하는 일 | AI |
|---|---|---|---|
| 1 | 학원운영 | 출결·채점·수납·학생부·안내문 (3절 P1~P4) | 출결은 규칙, 일상 업무·채점은 우선 Muse Spark Contributor → Bedrock(업무 Haiku, 채점 Sonnet) |
| 2 | **정부지원코디** | 「우리 학원이 받을 수 있는 지원 찾아 줘」 → 기존 공고 목록(`f2r_gov_support_list`와 같은 서버 자료)을 마감 순 카드로 | 목록은 서버, 설명은 Haiku |
| 2 | **사업계획서코디** | 정부지원 카드에서 「이 공고 계획서 맡기기」 → 양식 첨부 → 대기열 → 완성본 카드 | Claude (대기열, 3절 P5) |
| 2 | **입시상담** (원장 12.5: 중요 기능) | 원장의 업무로: 「○○ 학생 2028 수시 상담 준비해 줘」 → 학생부 기록 + 입시 DB(기존 입시자료 검색과 같은 서버 자료) → 상담 준비 카드. 학생·학부모와의 자유대화는 하지 않는다 | 당분간 Muse Spark Contributor → **Claude Haiku**(Bedrock). 입시 평가 세트(171·2028 69문항) 결과가 낮으면 Sonnet으로 교체(설정만 변경) |
| 3 | 다음 업종 | 학원에서 쓴 같은 틀(맥락 기록 → 초안 → 확인 → 기록)로 | 같은 원칙 |

- 정부지원코디는 **알아보기**, 사업계획서코디는 **서류 쓰기**다(역할 구분, [CONTI_G_r1](shorts/CONTI_G_r1.md) 원장 12.5).
- 2단계는 1단계(학원운영)가 교습소에서 하루 업무를 앱만으로 끝낼 수 있을 때 시작한다. 계획서·제출은 원장이 직접 한다(코디는 제출하지 않음).

## 수업 기록

원장이 학생을 고르고 받은 녹음 동의를 등록한다. 만 14세 이상을 확인할 수 없는 학생은 보호자 동의가 필요하다. 시작할 때 참여자에게 녹음 사실을 알린다. 코디 화면을 열어 둔 동안 마이크 소리를 최대 두 시간 녹음한다. Android WebView MediaRecorder를 사용해 한 조각마다 새 WebM을 닫으므로 서버는 5분마다 받은 부분을 독립적으로 받아쓸 수 있다. 대면 수업이나 별도 기기의 화상 수업 소리를 담는다. 이어폰으로만 들리는 상대 음성은 폰 마이크에 들어오지 않는다.

앱을 벗어나거나 화면을 끄면 녹음을 종료한다. 마지막 조각 전송이 끊겨도 서버가 받은 부분은 보존하며, 돌아오면 최근 수업에서 처리 상태를 본다. 다시 녹음할 때는 원장이 시작을 누른다. 요약은 수업 범위·설명한 개념·막힌 곳·숙제·다음 수업 제안으로 나누며 발화에 근거가 없는 항목은 비운다. 원장이 고쳐 확인한 뒤 학생부에 저장하고, 이후에만 원장이 학부모에게 공유할 수 있다.

### AWS 담당 적용 목록

- 원장 승인 후 서울 리전에 수업 전용 비공개 S3 버킷을 만든다. 퍼블릭 액세스 차단, TLS 강제, 전용 KMS 키로 기본 암호화, 객체 버전 관리 해제. audio/ 및 text/에 1일 만료 수명 규칙을 추가한다. S3 수명 규칙만으로 정확한 24시간 삭제를 보장할 수 없어 서버도 생성 시각 기준 24시간이 지난 작업을 정리한다.
- 작업 역할에는 이 버킷의 audio/·text/에 필요한 S3 쓰기·읽기·삭제, 전용 키의 GenerateDataKey·Decrypt, 서울 리전 Transcribe의 codi-lesson-* 작업 시작·조회·삭제, 승인된 Sonnet 5.5 모델의 Bedrock InvokeModel만 허용한다. Transcribe가 요청 역할 권한으로 암호화된 입출력을 읽고 쓰도록 키 정책과 버킷 정책을 검증한다. 녹음·전사·모델 입출력 본문 로깅을 끈다.
- 서울 리전의 한국어 배치 받아쓰기(ko-KR)를 사용한다. 운영 역할로 가상 음성부터 검증하고, Bedrock 모델/리전과 학생 데이터 처리 승인을 확인한 뒤 buildit.lesson-summary.bucket, kms-key, sonnet-model-id 및 enabled를 적용한다. 기본값은 false다. 음성이나 받아쓰기를 다른 모델로 보내는 대체 경로는 없다.

[AWS Transcribe 리전](https://docs.aws.amazon.com/general/latest/gr/transcribe.html) · [한국어 지원](https://docs.aws.amazon.com/transcribe/latest/dg/supported-languages.html) · [S3 수명 규칙 시각](https://docs.aws.amazon.com/AmazonS3/latest/userguide/intro-lifecycle-rules.html)
