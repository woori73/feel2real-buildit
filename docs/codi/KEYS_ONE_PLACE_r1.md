# 열쇠 한곳 r1 (원장 결정 2026-12-11)

> 원장님이 모든 API 열쇠·비밀번호를 **한 화면에서 한 번** 넣고 바꾼다. 넣은 값은 다시 보이지 않는다(원장님도, Claude도).
> 서버는 거기서 값을 읽는다. 흩어진 보관(`/etc/f2r/env`·Parameter Store·GitHub Secrets)이 병목이었다.

## 1. 한 줄 요약

- 화면: `/codi/settings` 맨 위 「열쇠 한곳」. 서버 열쇠 줄은 관리자(ADMIN)에게만 보인다. 웹사이트 로그인·카드·인증서(이미 금고에 있는 것)도 같은 목록에 나온다.
- 한 줄 = 쉬운 이름 · 어디에 쓰는지 · 상태(넣음 / 비어 있음 — 서버 설정 사용 중 / 비어 있음) · 바꾼 날 · 만료일(알면) · 「바꾸기」(서버 열쇠는 「지우기」도).
- 입력은 비밀번호 칸. 저장하면 줄에는 「넣음」만 남는다. 응답·로그·테스트·저장소에 값은 없다.
- 저장: 코디 금고 키(`CODI_VAULT_KEY`, AES-256-GCM)로 봉인한 암호문만 DB `service_keys`에 둔다(웹사이트 로그인은 기존 `codi_vault_items`).
- 읽기: **금고 값 먼저, 비어 있으면 지금까지 쓰던 환경변수.** 금고를 비워 두면 오늘 동작과 똑같다.

## 2. 적용 시점 두 가지

| 구분 | 뜻 | 방법 |
|---|---|---|
| 바로 적용 | 넣거나 바꾸면 다음 호출부터 새 값(재시작 없음) | 쓰는 곳이 호출 때마다 `ServiceKeys.lookup(열쇠, 환경변수 값)`을 부른다. 30초 메모리 보관, 이 서버에서 바꾸면 바로 버림 |
| 재시작 때 적용 | 부팅 때 한 번 묶이는 값(로그인 서명, 토큰 잠금 열쇠, Google 로그인 등) | 부팅 초기에 `VaultBootKeys`(EnvironmentPostProcessor)가 DB에서 열어 **환경변수보다 앞에** 같은 이름으로 둔다. 화면에 「적용 중」/「다음 서버 재시작 때 적용」 |

## 3. 열쇠 목록 — 어디에 있고 왜

### 3-1. 금고(「열쇠 한곳」)로 옮긴 것

| 열쇠(환경변수) | 화면 이름 | 쓰는 곳 | 적용 | 비고 |
|---|---|---|---|---|
| ANTHROPIC_API_KEY | Claude 열쇠 | 코디·채점·시험지 분석 | 바로 | `ClaudeClients.fromEnv()`가 호출마다 열쇠를 보고, 금고 열쇠가 있으면 그 열쇠로 만든 클라이언트로 넘긴다(바뀔 때만 새로 만듦). AWS 통로(`ANTHROPIC_BACKEND=aws`)는 IAM이라 열쇠 없음 |
| CODI_OPENAI_KEY_FILE의 값 | ChatGPT 열쇠 | 코디 ChatGPT 대화 | 바로 | 금고 값이 있으면 파일보다 먼저. 파일 경로 자체는 환경에 남아도 됨 |
| OPENROUTER_API_KEY | OpenRouter 열쇠 | 지금은 쓰지 않음(예전 지피지기 예비 답변) | 바로 | |
| NVIDIA_API_KEY | NVIDIA 열쇠 | 지피지기 비교용 | 바로 | |
| META_VISION_API_KEY | Meta 사진 읽기 열쇠 | 채무 사진·시험지 사진 | 바로 | |
| META_JIPJIGI_API_KEY | Meta 지피지기 열쇠 | 지피지기 답변 | 바로 | |
| NEWSTART_CAFE_NAVER_CLIENT_ID / _SECRET | 네이버 카페 앱 ID·비밀 | 카페 글쓰기 | 바로 | |
| SNS_META_APP_ID / _SECRET | 인스타 앱 ID·비밀 | 인스타 자동 게시 | 바로 | |
| ACCOUNT_MAIL_PASSWORD / NEWSTART_SMTP_PASSWORD | 메일 보내기 비밀번호 | 비밀번호 찾기 메일·상담 알림 | 바로 | 금고 한 값이 두 메일 모두에 쓰인다(지금도 같은 계정) |
| CODEF_CLIENT_ID / _SECRET | CODEF 앱 ID·비밀 | 통장 거래 모으기 | 바로 | |
| CREFIA_CLIENT_ID / _SECRET | 여신협회 앱 ID·비밀 | 카드 매출 모으기 | 바로 | |
| F2R_WORKER_DISPATCH_TOKEN → F2R_WORKER_GITHUB_TOKEN | GitHub 열쇠(비공개 작업자 저장소) | 자동 제작 호출·금고 백업 | 바로 | fine-grained, 작업자 저장소 하나에 **Contents: Read and write**만(repository_dispatch·백업). Secrets 권한 필요 없음 |
| JWT_SECRET | 로그인 서명 열쇠 | 로그인 유지·초대 링크 서명 | 재시작 | **바꾸면 다음 재시작 때 모두 로그아웃**(화면이 확인을 묻는다). 금고 값을 쓰더라도 Wiki 연결 서명(`app.wiki.identity-secret`)은 서버 환경의 JWT_SECRET을 그대로 쓴다(별도 Wiki 서비스가 같은 값을 `/etc/f2r/env`에서 읽기 때문) |
| SNS_TOKEN_KEY_BASE64 | 인스타 토큰 잠금 열쇠 | 연결된 인스타 토큰 보관 | 재시작 | 지금 서버 값과 **같은 값**을 넣어야 한다. 다르면 인스타를 다시 연결 |
| NEWSTART_CAFE_TOKEN_KEY_BASE64 | 카페 토큰 잠금 열쇠 | 연결된 카페 토큰 보관 | 재시작 | 같은 값을 넣는다. 다르면 카페 다시 연결 |
| STUDENT_INVITE_ENCRYPTION_KEY | 학생 초대 잠금 열쇠 | 학생 초대 링크 | 재시작 | 같은 값을 넣는다 |
| GOOGLE_CLIENT_ID / _SECRET | Google 로그인 ID·비밀 | Google 로그인 | 재시작 | 둘 다 있을 때만 쓴다. 금고 값이 `/var/lib/f2r-google/web-client.json`보다 먼저이고, 금고 값이 있으면 google-accounts 프로필을 켠다 |
| F2R_PAYMENT_WEBHOOK_SECRET | 결제 알림 확인값 | 수강료 결제 알림 | 재시작 | |
| OPENAI_API_KEY | OpenAI 열쇠 | 문제 변형·BuildIt 차트·지피지기 Luna | 재시작 | 문제 변형·상태 확인은 바로 읽고, 나머지는 재시작 |
| GEMINI_API_KEY | Gemini 열쇠 | 문제 생성·차트 조사 | 재시작 | 문제 생성은 바로 읽고, 차트는 재시작 |
| ELEVENLABS_API_KEY / ELEVENLABS_WEBHOOK_SECRET | ElevenLabs 열쇠·통화 알림 확인값 | 코디 목소리·전화 비서 | 재시작 | |
| BIZINFO_API_KEY | 기업마당 열쇠 | 정부 지원 공고 | 재시작 | |
| STUDIO_AGENT_TOKEN | 제작소 작업 열쇠 | AI 제작소 작업 세션 | 재시작 | |
| SNS_WORKER_TOKEN | 인스타 그림 작업자 열쇠 | 인스타 GPU 작업자 | 재시작 | |
| KICC_VAN_TID / KICC_BUSS_NO | 카드 결제 단말기 번호·사업자번호 | 학원비 카드 결제 | 재시작 | 둘 다 있으면 청구 링크 화면과 카드 결제를 운영 주소로 켠다. 하나만 있으면 켜지 않는다 |

웹사이트 로그인(아이디·비밀번호)·카드·공동인증서·LG 열쇠는 원래대로 `codi_vault_items`(학원별)에 있고, 같은 목록에 나온다. 「바꾸기」를 누르면 해당 저장 칸이 열리고, 새 값을 저장하면 예전 항목은 지워진다.

### 3-2. 서버 환경에 남는 것(목표 2개)과 이유

| 열쇠 | 왜 금고에 넣을 수 없나 |
|---|---|
| DB 비밀번호(`DB_PASSWORD`, 주소·이름 `DB_HOST`·`DB_USER` 등은 비밀 아님) | 금고가 DB 안에 있다. DB에 들어가려면 먼저 있어야 한다 |
| 금고 마스터 키(`CODI_VAULT_KEY`) | 금고를 여는 열쇠다. 금고 안에 두면 열 수 없다. **어느 저장소에도 두지 않는다**(백업 파일에도 없음) |

### 3-3. F2R이 보관하지 않는 것

| 값 | 어디에 두나 | 왜 F2R에 두지 않나 |
|---|---|---|
| **Claude 구독 토큰**(`CLAUDE_CODE_OAUTH_TOKEN`, `claude setup-token` 결과) | 원장이 GitHub → `woori73/f2r-worker` → Settings → Secrets and variables → Actions에 **직접** 넣는다 | 개인 Claude 구독 토큰을 제3자 서버(F2R)가 받아 보관하고 다른 곳으로 전달하는 것은 이용 정책상 위험하다. 공식 문서가 안내하는 길은 구독자 본인이 자기 GitHub 저장소 secret에 넣어 claude-code-action이 쓰게 하는 것이다(원장 결정 2026-12-11) |

- F2R은 이 토큰을 **받지도, 저장·백업·전달하지도 않는다.** 「열쇠 한곳」 목록(`ServiceKey`)에 없고(넣으려 하면 「모르는 열쇠 이름」), 「자동 제작 연결」 API는 Claude 토큰 필드가 오면 저장하지 않고 거절한다.
- 예전(#1690·#1691)에 저장됐던 값은 마이그레이션 V1214가 DB에서 물리적으로 지웠고, 금고 백업(`vault/backup.enc`)과 「백업에서 되살리기」도 그 이름을 건너뛴다(다음 백업부터 빠진 파일로 다시 올라감).
- GitHub에 F2R이 넣어 둔 예전 secret은 F2R이 넣은 값 그대로일 때만 한 번 지우고, 알 수 없으면 원장에게 한 줄로 알린다(→ [WORKER_WORKFLOW_r1.md](WORKER_WORKFLOW_r1.md) §4).
- F2R이 GitHub에 쓰는 것은 금고 백업 파일(암호문)과 repository_dispatch뿐이다. GitHub Actions secret은 쓰지 않는다.

### 3-4. 아직 환경에 남아 있는 것(다음 단계)

- `KIS_APP_KEY`·`KIS_APP_SECRET`: 위메이드 수집 코드가 여러 곳에서 `System.getenv`로 직접 읽는다. 한 곳으로 모은 뒤 옮긴다.
- 카카오 로그인 설정 파일(배포 때 `F2R_KAKAO_OAUTH_JSON`에서 설치), 코디 전용 Claude 열쇠 파일(`buildit.codi-chat.key-file`, 기본 꺼짐).
- 공개 값(비밀 아님): `KAKAO_SHARE_JAVASCRIPT_KEY`, `CODI_PHONE_DEMO_PUBLIC_KEY`.
- AWS는 EC2 IAM 역할이라 열쇠가 없다.

## 4. GitHub 쪽 열쇠 — 비공개 저장소에만

원장 결정: 「깃허브는 비공개 저장소에 금고를 저장」.

- GitHub에 두어야 하는 secret은 **비공개 작업자 저장소(woori73/f2r-worker)** Actions secret에만 둔다. F2R 서버는 secret을 넣지 않는다 — 원장이 GitHub 화면에서 직접 넣는다(지금은 Claude 구독 토큰 하나, 3-3).
- 금고 백업 파일을 올리기 전에 매번 GitHub API로 저장소의 `private` 값을 확인한다. 공개면 아무것도 보내지 않고 「공개 저장소라 보내지 않음」을 남긴다. feel2real-buildit은 공개라 여기에는 아무것도 넣지 않는다.
- 지금 feel2real-buildit에 남아 있는 secret(배포가 `/etc/f2r/env`에 쓰는 META_VISION_API_KEY·META_JIPJIGI_API_KEY·OPENAI_API_KEY·KIS·BIZINFO·STUDIO_AGENT_TOKEN, Google·카카오 설정, 앱 서명 열쇠, CI용 OPENROUTER·META_JIPJIGI 등)은 이번에 건드리지 않았다. 서버는 금고 값을 먼저 쓰므로 이 값들은 이제 「비었을 때의 대비」일 뿐이다. 금고에 다 넣은 뒤 배포 단계를 정리하고 공개 저장소 secret을 지우는 것은 다음 단계다(앱 서명 열쇠·CI 전용 값은 작업자 저장소로 옮길지 따로 정한다).
- 예전 #1690·#1691의 secret 넣기(sealed box)는 지웠다(Claude 토큰을 F2R이 다루지 않기로 함).

## 5. 금고 백업(비공개 저장소)

- 금고가 바뀌면 서버가 작업자 저장소에 `vault/backup.enc`를 커밋한다(contents API, 금고의 GitHub 열쇠). 화면에서 바꾸면 바로, 다른 화면의 변경(웹사이트 로그인 등)은 1분 안에. 내용이 같으면 커밋하지 않는다.
- 파일 내용: DB에 이미 저장된 AES-256-GCM 암호문 그대로 + 이름·메타(`service_keys` 값 있고 `ServiceKey` 목록에 있는 줄, `codi_vault_items` 중 로그인 유지(SESSION) 제외). **평문 값 없음, 마스터 키 없음.**
- 「백업에서 되살리기」(관리자만): 저장소의 백업을 읽어 **같은 마스터 키로 모두 열리는지 먼저 확인**하고, 지금 DB에 없는 줄만 넣는다(있는 줄은 덮어쓰지 않음). 빈 DB에서는 금고에 GitHub 열쇠가 없으니 화면에 한 번 붙여 넣는다(저장하지 않음).
- 백업을 열려면 마스터 키가 있어야 한다. 마스터 키는 EC2 환경에만 있다 — 마스터 키를 잃으면 백업도 열 수 없으니, 마스터 키 보관은 원장님이 오프라인으로 따로 한다.

## 6. 안전

- 관리자(ADMIN)만 서버 열쇠를 보고 바꾼다(`/api/admin/**` 규칙 + 서비스에서 한 번 더). GET 이외는 같은 사이트 화면에서만.
- 값은 응답·로그·예외 메시지에 넣지 않는다. 금고를 읽지 못하면(키 없음·DB 오류) 조용히 환경변수로 돌아간다.
- 금고 마스터 키를 바꾸면(키 교체) 금고 전부를 다시 넣어야 한다. 교체 절차는 아직 없다.

## 7. 원천기술 연결

기준축·복구축: 열쇠의 기준은 금고 한곳(기준축), 금고가 비거나 읽을 수 없으면 기존 서버 설정으로 돌아가고 비공개 저장소 암호문 백업으로 되살린다(복구축).
