# 코디 채널 관리 r1 — 「유튜브·인스타를 인강 쇼츠로 꾸준히 채우고 관리」

- 2026-12-07 · 차원연산4 배정 · K-AI IR(12/18)·결선(12/22) 시연 기능
- 먼저 읽기: [CODI_REBUILD_r1](CODI_REBUILD_r1.md) · [DEMO_FEATURES_r1](DEMO_FEATURES_r1.md) · [인스타 자동 피드 HANDOFF](../handoff/instagram-auto-feed/HANDOFF.md) · [LECTURE_RENDER_WORKER](LECTURE_RENDER_WORKER.md)

## 1. 한 줄
원장이 「매주 월·목에 인강 쇼츠 올려 줘」라고 말하면, 코디가 회차마다 인강 쇼츠와 제목·설명·해시태그를 만들어 미리보기 카드로 보여 주고, 원장이 「올려」 하면 유튜브·인스타에 올린다. 매주 월요일 아침에는 조회수·좋아요·댓글을 보고하고 답글 초안을 내민다.

## 2. 흐름
| 단계 | 무엇이 | 결과 |
|---|---|---|
| 예약 | `f2r_channel_schedule` action=draft → 요약 확인 → 같은 값 + confirmToken으로 create | `codi_channel_schedules` (요일·시각·채널·주제·형식, 자동 발행 꺼짐) |
| 회차 실행 | 매분 스케줄러(서울 시간, 예약 시각부터 3시간 안, 하루 한 번) | Claude가 이번 회차 주제·제목·설명·해시태그·콘티 초안 → 기존 인강 작업(`coord_jobs` LECTURE) 요청·콘티 저장·승인 → 채널별 게시물 PREPARING |
| 인강 제작 | 렌더 작업자(LECTURE_RENDER_WORKER, 기존 그대로) | 완성 mp4(`/factory/files/…`) |
| 미리보기 | 인강 완성 감지 | 게시물 REVIEW = 미리보기 카드(영상·제목·설명·해시태그·confirmToken) |
| 발행 | 원장 「올려」 → `f2r_channel_publish`(카드의 confirmToken) | APPROVED → 유튜브 videos.insert / 인스타 릴스 컨테이너 → 처리 대기 → media_publish → PUBLISHED |
| 자동 발행 | 원장이 예약 설정에서 켤 때만(`autoPublish`, 기본 꺼짐) | 인강 완성 즉시 APPROVED |
| 관리 | 매주 월 08:43 | 채널별 통계 수집 → `codi_channel_reports` 보고 → 새 댓글 답글 초안(DRAFT) → 원장 승인 후 게시 |

## 3. 지킨 것
- **계정 연결은 계정 주인이 직접**: Google/Meta 공식 로그인 주소만 건넨다. 코디·Claude는 비밀번호를 묻거나 입력하지 않는다. OAuth state는 주인·채널로 서명(15분).
- **키·토큰**: Google 클라이언트 비밀은 환경변수, 채널 토큰은 인스타 자동 피드와 같은 `SnsTokenCipher`(AES-256-GCM, `SNS_TOKEN_KEY_BASE64`) 암호문만 DB에 저장. 화면·응답·로그에 토큰 없음.
- **기능 스위치**: base `application.yaml`의 `app.codi-channel.enabled: false`, `scheduler-enabled: false`. 꺼져 있으면 API 503, 스케줄러 정지, 공개 영상 주소 404.
- **Claude 호출**: 문구·콘티·답글 초안 모두 시스템 프롬프트에 `cacheControl(ephemeral)`. `anthropic.enabled=false`면 차분한 기본 문안(TEMPLATE)으로 대신하고 콘티는 코디 대화에서 채운다.
- **문구**: 과장·광고 표현(최강·무조건·100%·1등·역대급·대박·완벽·보장 등)과 근거 없는 수치(○% 상승 등)를 서버가 막는다. 학생 실명·얼굴 금지를 프롬프트에 넣고, 댓글 작성자 이름은 받지도 저장하지도 않는다. 댓글은 `<comment>` 자료로만 넣어 지시문을 따르지 않게 한다.
- **마지막 버튼은 사람**: 발행·답글 게시 모두 confirmToken 두 번 부르기. 카드를 본 뒤 문구·영상이 바뀌면 토큰이 달라진다.
- **실패**: 발행은 1회만 다시 시도, 그다음 FAILED + 사유. 인스타 영상 처리 30분 초과도 실패로 센다.
- **인강 비용**: 회차마다 인강 크레딧(예약 길이, 쇼츠 기본 50초)을 쓴다. 예약 초안 요약에 적어 원장 동의를 받고, 월 한도는 기존 인강 한도(`codi.lecture.default-monthly-minute-limit`)가 그대로 막는다.
- **코디 엔진(#1496) 파일은 건드리지 않음**: 도구 정의·실행은 `ChannelCodiTools`에 두었다. #1496 머지 뒤 MCP 게이트웨이 목록에 `definitions()`를 더하고 `NAMES`를 `call()`로 넘기면 연결된다.

## 4. 시연(테스트 채널, 가명)
1. 테스트용 유튜브 채널·인스타 프로페셔널 계정(가명)을 계정 주인이 직접 연결: 코디 「유튜브 연결해 줘」 → 로그인 주소 → 주인 로그인·동의.
2. 「매주 월·목에 인강 쇼츠 올려 줘」 → 요약 카드(월·목 18:00 · 유튜브·인스타 · 50초 · 검토 후 발행) → 「응」.
3. 시연 당일은 `run_now`로 오늘 회차를 바로 만들고, 렌더 대기 시간이 길면 이미 완성된 인강을 `lectureJobId`로 붙인다.
4. 미리보기 카드 → 「올려」 → 1~2분 뒤 링크.
5. 「채널 보고해 줘」 → 주간 보고 + 답글 초안 → 「이 답글 올려」.

## 5. 외부 등록이 필요한 것(원장·계정 주인)
- **Google Cloud**: 프로젝트 → YouTube Data API v3 사용 설정 → OAuth 동의 화면(외부, 테스트 사용자에 시연 계정 추가) → OAuth 클라이언트(웹) 리디렉션 URI `https://feel2real.co.kr/api/codi/channel/oauth/youtube/callback` → `CODI_CHANNEL_YOUTUBE_CLIENT_ID`·`CODI_CHANNEL_YOUTUBE_CLIENT_SECRET`.
  - 감사(audit) 전 프로젝트는 업로드 영상이 **비공개로 잠긴다**. 공개 업로드는 YouTube API 감사 신청 후. 기본 할당량 하루 10,000 units(업로드 1회 ≈ 1,600 units → 하루 약 6편).
- **Meta**: 기존 인스타 자동 피드 앱에 리디렉션 URI `https://feel2real.co.kr/api/codi/channel/oauth/instagram/callback` 추가, 권한 `instagram_business_manage_comments`·`instagram_business_manage_insights` 추가(앱 검수 전에는 앱 역할이 있는 테스트 계정만).
- 운영 환경변수: `CODI_CHANNEL_ENABLED=true`, `CODI_CHANNEL_SCHEDULER_ENABLED=true`, `CODI_CHANNEL_PUBLIC_BASE_URL=https://feel2real.co.kr`.

## 6. 추가 지시(차원연산4, 원장 결정 12.7)
- **홈페이지 동시 발행(세션 D) — 이번 PR에 연결부 구현**: 게시 화면 「인스타·유튜브에도 함께 올리기」(계정 연결 시 기본 켜짐) → 게시 1번 = 홈페이지 + SNS. 계약은 docs/API.md 「홈페이지 게시 이벤트」. 영상 게시물만 지원, 상품·공지(사진·카드) 게시는 다음 단계.
- **휴대폰 수업 영상 → 쇼츠 편집 — 설계만, 구현 전**: 코디 앱 카메라 업로드 → 원장 맥락(기억·학원·수업 범위)으로 자막·제목·하이라이트 자르기 → 미리보기 → 승인 후 업로드. 품질 두 단계: 기본(CPU, 요금 포함) / 「고품질(유료)」(기존 gpu-pipeline 연결, 시연은 기본). **학생 얼굴 자동 흐림(동의한 경우만 해제)·학생 실명 자막 금지**가 검증되기 전에는 수업 영상 업로드 경로를 열지 않는다. 들어갈 자리: `ChannelHomepageEvents.Kind.CLASS_VIDEO`와 같은 게시물 흐름(편집 결과 파일을 `coord_job_files`에 올린 뒤 같은 카드·승인 경로).

## 7. 남은 일
- 코디 엔진(#1496) 머지 뒤 MCP 게이트웨이에 `ChannelCodiTools` 연결(도구 7개).
- 쇼츠 세로 9:16 렌더: 인강 concept에 「세로 9:16 쇼츠」를 적어 넘긴다. 렌더 작업자 기본 해상도가 가로면 1080×1920으로 찍도록 런북 보강 필요.
- 코디 앱 화면의 미리보기 카드 UI(현재 REST·도구 응답의 카드 JSON까지).
- 휴대폰 수업 영상 편집(CPU/GPU 두 단계)·얼굴 자동 흐림 구현과 검증.
- 홈페이지 상품·공지(사진) 게시물의 인스타 피드 발행.
- 계정 연결은 일반 브라우저(코디 앱 웹뷰 아님)에서 F2R에 로그인한 채로 해야 한다(Google은 앱 내 웹뷰 로그인을 막는다).
