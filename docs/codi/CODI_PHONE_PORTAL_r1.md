# 코디 「내 폰 연결」 — 실제 휴대폰 조작 (r1, 원장 확정 2026-12-12)

> 원장 결정 12/12: 실제 휴대폰 조작은 코디와 함께 설치하는 오픈소스 폰 조작 앱(접근성 기반)이 맡고, 판단은 F2R 서버의 두뇌가 한다.
> **바뀜(원장 2026-12-16 「도우미 코드를 코디 안에」)**: 코디 앱 0.4.36부터 화면 조작은 코디 앱 안의 「코디 손」(`CodiHands`, 접근성 서비스)이 한다. 별도 도우미 설치·서명 대조·열쇠 넘기기가 없다. 서버와는 아래 §2 형식 그대로 대화한다(도우미 AGPL 코드는 옮기지 않고 형식만 맞춤). 되돌리기는 빌드 설정 `HANDS_BUILTIN=false`. GitHub 배포판 기준이며, Play판을 만들 때는 화면 조작을 뺀다(Play는 AI 자율 조작의 접근성 사용 금지). 아래 도우미 설명은 되돌리기용으로 남긴다.

> **사람이 만지면 손 떼기(원장 2026-12-16, 스카이다이브 영상에서 배움)**: 코디 손은 다른 앱에서 사람이 누른 「시각」만 적는다(누르기·길게 누르기 이벤트, 화면 내용은 남기지 않음, 코디 앱 자신과 코디 동작 직후 2.5초 메아리는 뺌). 화면 상태 `phone_state`에 `userTouchMsAgo`·`codiActionMsAgo`(몇 ms 전, 없으면 -1)를 붙이고, 서버(`PhoneTaskLoop.tookOver`)는 원장 차례(기다림·물음)가 끝난 뒤 코디가 움직였고 그 뒤 사람이 눌렀으면 그 걸음에서 바로 멈추고 「이어서 해」를 안내한다. 바깥 도우미 앱은 값이 없어 영향 없음.

> **코디 길잡이(원장 2026-12-16 「제한된 설정을 사용자에게 알아서 하게 하지 말 것」)**: 상태(`status`)가 `restricted`(안드로이드 13+ 잠금)를 알려 주면 화면은 먼저 잠금을 설명하고 「잠금 풀러 가기」 단추 하나를 보인다. 누르면 `guide({step})`가 그 설정 화면을 열고, 그 화면 위에 「오른쪽 위 ⋮ → 제한된 설정 허용」·「「코디」 켜기 → 허용」을 3.5초마다 띄운다. 잠금이 풀리면 접근성 화면을 스스로 열고(다른 앱 위 그리기 권한이 있을 때, 없으면 「뒤로」 한 번 부탁), 「코디」가 켜지면 코디 손이 「내 폰 연결」로 스스로 돌아온다. 사람이 누르는 것은 안드로이드가 사람에게만 허락한 ⋮·허용·지문·스위치뿐이다.
>
> (이전) 코디 앱 자체는 접근성 권한을 쓰지 않는다(Play 정책 유지). 결제·송금·삭제·보내기·비밀번호 입력은 사람 승인 후에만 한다. OS 비서 경로는 함께 유지한다.
>
> 원천기술 연결: 테두리 5역할(감지→관계파악→조율→보존→재구성) · 팩트 인증(초안→승인→기록).

사용자에게 보이는 이름은 어디서나 **「코디 도우미」**다. 원본 오픈소스 이름은 화면·대화·안내문에 쓰지 않는다(라이선스 화면과 이 문서 같은 개발 문서만 예외).

## 1. 한눈에

```
[사용자 휴대폰]                                  [F2R 서버 (EC2 한 대)]
 코디 앱(WebView, 접근성 없음)  ──「내 폰 연결」──▶  /codi/phone · /api/codi/phone/*
 코디 도우미(접근성 서비스)     ──wss + Bearer──▶  /ws/phone-portal  (사용자당 1연결)
                                                    │
코디 대화 「카톡 열어서 ○○ 보내 줘」 ─▶ phone_task ─▶ PhoneTaskLoop
                                                    ├ state(접근성 트리) → 필요할 때만 screenshot
                                                    ├ 두뇌(CodiBrain WORK, Claude는 prompt caching)가 다음 동작 하나
                                                    ├ 서버 코드 안전 검사(PhoneSafety) → 마지막 버튼이면 멈춤
                                                    └ tap/swipe/input/app/global 명령 → 되풀이(걸음·시간 상한)
결과: 짧은 요약 + 가린 화면 사진 최대 3장(응답 뒤 사용자 차례에 그림으로, §5-3) / 멈추면 「사람 확인 필요」 승인 카드 → 승인 시 그 동작 하나만 실행
```

- 휴대폰이 서버로 **바깥 방향 연결**(Reverse Connection)을 연다. USB·같은 와이파이·포트 열기 없음.
- 일은 서버가 한다. 휴대폰 앱은 화면 읽기·누르기만 한다. 외부 클라우드 로그인은 쓰지 않는다.

## 2. 프로토콜 (원본 소스 11242feb 기준으로 확인)

| 방향 | 모양 |
|---|---|
| 접속 | `GET /ws/phone-portal` Upgrade, 머리글 `Authorization: Bearer f2rp_…`(+ `X-Device-ID` 등, 서버는 쓰지 않음) |
| 서버→폰 요청 | `{"id":"<uuid>","method":"tap","params":{"x":300,"y":2050}}` |
| 폰→서버 답 | `{"id":"…","status":"success","result":…}` / `{"id":"…","status":"error","error":"…"}` |
| 폰→서버 알림 | `{"method":"events/device","params":{…}}` (id 없음, 무시) |

쓰는 method: `state{filter:true}`(전체 트리 + phone_state + device_context), `screenshot{hideOverlay:true}`(base64 PNG), `tap`, `swipe`, `long_press{x,y,durationMs}`·`drag{startX,startY,endX,endY,holdMs,moveMs,endHoldMs}`(코디 손 0.4.50+, 두뇌 동작 `phone_long_press`·`phone_drag` — 홈 화면 아이콘 옮기기·폴더 만들기. 옛 앱이 `unknown`으로 거절하면 long_press는 같은 자리 `swipe`로 대신하고 drag는 「코디 앱 업데이트」 안내로 멈춤), `global{action:1}`(뒤로)·`global{action:4|5}`(알림창·빠른 설정창, 두뇌 동작 `phone_open_panel` — 거절되면 화면 맨 위 가장자리에서 끌어내리기, 빠른 설정창은 두 번), `app{package,stopBeforeLaunch:false}`, `keyboard/input{base64_text,clear:true}`, `packages`.
시험 고정물: `PortalProtocolTest`. 휴대폰은 30초마다 WS ping, 서버도 30초마다 ping.

## 3. 안전 (모두 서버 코드, 프롬프트 대본 없음)

| 규칙 | 위치 |
|---|---|
| 결제·송금·이체·주문·구매·삭제·전송·보내기·발송·탈퇴·해지·신청·제출·로그인(영문 포함) 버튼은 누르기 전에 멈춤 → 승인 카드 | `PhoneSafety.finalAction` (실제로 눌리는 요소의 글 `actionText`·힌트·resourceId를 봄, 그림 버튼의 `send_button`도 잡음). `actionText` = 자기 글, 없으면 안쪽 글 중 가운데 점을 덮지 않는 다른 누르는 요소(줄 안 「삭제」 단추 등)의 글을 뺀 것(2026-12-13 최근 검색 줄 오판). 가격만 적힌 요소는 멈추고, 요금이 보이는 정보 줄(시간 범위 또는 가격 뺀 글 3낱말 이상: 경로·상품 목록)은 Button 종류여도 멈추지 않음(결제·주문·호출 낱말이 있으면 멈춤) |
| 예외(원장 결정 B안 2026-12-12): 미리 허용한 AI 비서 채널에 질문 보내기는 승인 없이 누른다. 조건(하나라도 어긋나면 승인 카드): ① 허용 목록이 비어 있지 않음 ② 앞 앱 패키지 + 화면 위쪽 20% 안 제목 글이 목록 한 줄과 정확히 같음(띄어쓰기만 맞춤) ③ 보내기 단추이고 다른 마지막 동작 글(결제·삭제·로그인·가격 등)이 섞이지 않음, 화면에 비밀번호·로그인 칸 없음 ④ 이번 작업에서 코디가 넣은 글이 입력칸에 그대로 있음 ⑤ 글에 학생 이름(그 학원 명단)·전화·이메일·주민번호·계좌·점수·등급 없음(학원을 모르면 승인) ⑥ 보내기 전에 `phone_ai_channel_sends`에 기록 성공. 허용 목록: 원장이 코디 설정(`/codi/setup` 「허용한 AI 채널」)에서 앱 + 채널 이름으로 넣고 지운다(원장·학원별 `phone_ai_channels`, 판단 때마다 새로 읽음, 비어 있으면 늘 승인). 휴대폰 자체 비서(제조사·OS 비서 앱 패키지, 2026-12-13)는 목록 없이 기본 허용 채널: ②의 제목 확인만 빼고 ③~⑥을 똑같이 보며, 글은 200자 이하(휴대폰 사용법 한 문장)만 바로 보낸다. 도우미가 설정 위치를 모를 때 설정 검색 → 휴대폰 비서에게 글로 묻기 → 답 읽고 진행(두뇌 지시문 `CodiPhonePlanner.PORTAL_SYSTEM`). | `PhoneAiChannels.check`·`deviceAssistant`, `PhoneTaskLoop` |
| 비밀번호·인증번호·보안카드·카드번호·CVC 칸에는 절대 입력하지 않음 → 「직접 넣어 주세요」 | `PhoneSafety.passwordField` (isPassword 또는 칸 이름) |
| 로그인 아이디 칸 입력은 승인 후 | `PhoneSafety.loginField` |
| 승인은 정확히 한 동작: `pending.remove(id, value)`로 한 번만, 10분 안, 같은 글(글 없는 그림 단추는 같은 resourceId)의 요소가 아직 화면에 있어야 실행(자리가 바뀌었으면 원래 자리에 가장 가까운 것, 2026-12-13 「녹화 시작」). 사라졌으면 누르지 않음. 결과에 누른 뒤 화면(앱·제목)을 적음 | `PhoneTaskLoop.approve`, `PhoneScreen.find` |
| 걸음 상한 25, 작업 100초, 명령 답 20초 | `codi.phone-portal.*` |
| 멈춤 스위치: 사용자 본인(「코디가 내 휴대폰을 쓸 수 있게 하기」), 관리자 전체(`/api/admin/phone-portal/switch`), 서버 설정(`codi.phone-portal.enabled`) | `PhonePortalAccess` |
| 행동 기록은 동작·결과만(화면 글 없음) | `phone_portal_events` |
| 화면 사진: 알림줄(위 4%)·비밀번호 칸 검게, 폭 720 JPEG, 24시간 뒤 삭제, 본인만 열람(화면 읽기 `phone_screen_read`는 저장하지 않음) | `PhoneScreenshots`, `phone_portal_screens` |
| 모델에게 주는 관찰: 비밀번호 칸 글은 「(비밀번호 칸)」으로 바꿈 | `PhoneScreen.observation` |

### 3-1. 상태를 말하기 전에 다시 확인 (2026-12-13 폴드6 실사용)

연결됨인데 「접근성 꺼짐」·「연결 카드를 눌러 주세요」·「다른 작업이 진행 중」이 되풀이된 원인과 규칙.

| 상태 | 규칙 | 위치 |
|---|---|---|
| 접근성 꺼짐 | 도우미가 접근성 낱말로 거절하면 기억된 값을 버리고 `codi/a11y`로 바로 다시 묻는다. 켜짐이면 일시 거절(화면이 바뀌는 순간)로 보고 작업은 화면을 다시 읽어 이어 감(작업당 3번까지), 꺼짐·멈춤이면 「지금 꺼져 있어요(방금 확인)」 + [켜기] 카드. 옛 도우미라 모르면 거절을 믿되 대화 상태 줄에는 2분만 남김. 대화 상태 줄(`snapshot`)도 남은 거절을 다시 확인하고 켜짐이면 지움 | `PhoneTaskLoop.noteRefusal`·`stillOff` |
| 접속 끊김 | 읽기 명령(state·screenshot·codi/a11y·packages)을 보내는 사이 도우미가 새 연결로 다시 붙으면 새 연결로 한 번 더 보냄(`reconnect-retry-seconds`, 기본 10초). 누르기·입력은 다시 보내지 않음. 작업 중 끊기면 다시 붙기를 기다려 화면을 새로 읽고 이어 가고(작업당 3번), 끝내 안 오면 OFFLINE + 연결 카드(이어 할 목표 포함) | `PhonePortalConnections.call`, `PhoneTaskLoop.loop` |
| 다른 작업 진행 중 | 앞 작업이 그 사이 끝나 자리가 비었으면 다시 잡음. 끝난(완료·멈춤·시간 초과·실패·승인 대기) 작업은 늘 자리를 놓음. BUSY에는 그 작업의 목표·시작 시각·걸음이 들어감 | `PhoneTaskLoop.acquire`·`finish` |
| 시간 초과 | 도우미가 명령에 20초 안에 답하지 않으면 「연결돼 있지만 답이 늦어요(시간 초과)」 | `PhoneTaskLoop.refusal` |
| 본 화면 | 작업 결과에 마지막으로 실제로 본 화면(`screen`: 앱·패키지·화면 위쪽 글)을 실어 보냄. 코디 고정 지시(CORE)에 「휴대폰 화면 상태는 이번 턴의 최근 도구 결과로만 말하고, 없으면 phone_screen_read」 한 줄 | `PhoneTaskRunner.Result.screen`, `CodiMessages.CORE` |
| 내 폰 연결 화면 | 연결됨 아래에 화면 조작 권한 상태(켜짐·꺼짐·확인 못 함)를 늘 한 줄로 보임(5초마다, 서버가 도우미에 물은 값) | `codi_phone_setup.js` `onlineNote` |

## 4. 모든 사용자, 사용자별 분리

- 열쇠: `f2rp_` + 32바이트 난수, 서버에는 SHA-256만 저장, 화면에 한 번만 보임. 새로 받으면 이전 열쇠·연결은 즉시 끊김. 「연결 끊기」= 열쇠 삭제 + 연결 닫기.
- 사용자 id는 열쇠(휴대폰 쪽)나 코디 대화 턴(서버가 연 열쇠)에서만 정한다. 모델이 다른 사람을 고를 길이 없다.
- 답은 그 사용자의 연결에서 온 것만 그 사용자의 요청을 끝낸다(다른 연결이 id를 흉내 내도 무시).
- 연결당 스레드를 붙잡지 않는다(비동기 future + 타임아웃). 사용자당 1연결(두 번째 연결이 오면 이전 것을 4000으로 닫음), 전체 상한 `max-connections`(기본 2000, 넘으면 503).
- 연결 목록은 서버 메모리에 있다 → **EC2 한 대 전제**. 여러 대로 늘리면 연결 고정(sticky) 또는 중계가 필요하다(향후).

## 5. 화면 흐름 (사람이 누르는 것만)

1. **코디 앱 첫 실행** 카드: 「휴대폰 조작 도우미(코디 도우미)도 같이 설치할까요?」 + 동의 문구 + [설치]/[나중에].
   [설치] = 동의 → 열쇠 발급 → 설치 화면(브라우저/스토어) → 「내 폰 연결」로 이동. [나중에]면 다시 묻지 않다가, 휴대폰 작업이 처음 필요해진 순간 한 번 더 묻는다(`/api/codi/phone/offer`의 `needed`).
2. **「내 폰 연결」**(`/codi/phone`, 설정 화면에서 링크): 동의 화면(보는 것·남는 것·꼭 먼저 묻는 것·끊는 방법) → 단계별 안내.
   ① 설치 ② 접근성 켜기(안드로이드 13+: 앱 정보 → ⋮ → 「제한된 설정 허용」) ③ 배터리 「제한 없음」 ④ 연결 ⑤ 「연결됨」 확인.
   코디 앱 안이면 ②③은 [접근성 화면 열기]·[앱 정보 열기]·[배터리 설정 열기] 버튼이 공식 설정 화면을 바로 연다.
3. **연결 ④**
   - 도우미 포크가 설치돼 있고 서명이 맞으면: [코디 도우미와 연결] 한 번 → 도우미가 「코디와 연결할까요?」를 묻고 → 「연결」 → 주소·열쇠 저장, 「다시 시작 후 자동 연결」 켜짐. **복사·붙여 넣기 없음.**
   - 아니면(원본 앱이거나 웹 브라우저): 주소·열쇠 [복사] 버튼으로 붙여 넣기(지금의 기본 경로).
4. 대화에서는 결과와 승인 버튼만 보인다. 어느 부품이 했는지는 펼쳐 볼 때만(코디 공통 규칙).

### 5-1. 버튼 하나로 설치·연결 (원장 실사용 2026-12-12 폴드6, 코디 앱 0.4.13 + 코디 도우미 0.8.5)

원장이 브라우저로 APK를 받아 설치하니 ① 다른 파일(codi.apk)을 엶 ② 도우미가 영어 화면 ③ 접근성에서 「앱의 액세스가 거부됨」(제한된 설정)
④ 앱 목록에서 「Mobilerun」으로 찾지 못함 ⑤ 대화의 「내 폰 연결해 줘」에 버튼 없이 글만 — 10단계 넘게 헤맸다. 그래서:

1. **시작**: 대화에서 휴대폰 일(또는 「내 폰 연결해 줘」)을 시켰는데 연결 전·접속 끊김이면 서버가 `needed`(+이어서 할 목표 `resume`)를 남기고,
   답이 끝나는 즉시 대화에 카드 하나 — [코디 도우미 설치하고 연결] 또는 [코디 도우미 연결]. 설정 → 내 폰 연결의 동의 버튼도 같은 흐름.
2. **설치(코디 앱 안)**: 코디가 도우미 APK를 직접 받아 **패키지 이름·서명 지문(`codiHelperCertSha256`)을 대조한 뒤** PackageInstaller 세션으로
   시스템 설치 창을 띄운다. 처음 한 번은 코디의 「이 출처 허용」 화면을 코디가 열어 준다. 「설치」는 사람.
3. **연결**: 설치가 끝나면 이어서 도우미의 「코디와 연결할까요?」 → 「연결」(사람). 주소·열쇠 복사 없음.
4. **접근성**: 코디가 접근성 화면을 도우미 줄로 강조해 연다(자세히 보기 화면 intent는 시스템·설치기 전용이라 목록 강조까지).
   켜고 「허용」(사람)하면 도우미가 스스로 코디 「내 폰 연결」로 돌려보낸다(연결 직후 15분 안, 한 번만).
   돌아왔는데도 꺼져 있으면 그때만 「앱 정보 열기 → ⋮ → 제한된 설정 허용」 한 줄과 버튼.
5. **끝**: 「연결됐어요」 → 대화로 돌아가 연결 전에 시킨 일(`resume`)을 자동으로 이어 보낸다.

사람이 누르는 것(처음, 안드로이드 13·14 기준): 카드 1 · 출처 허용 2(켜기·뒤로) · 설치 1 · 연결 1 · 접근성 3(설치된 앱·코디 도우미·켜기) + 허용 1 = **약 9번**
(예전 브라우저 경로는 헤매지 않아도 약 26번: 브라우저 내려받기·파일 열기·제한된 설정 풀기·주소 연결 포함). 다시 잇기(접속 끊김)는 카드 1 + 연결 1.
제한된 설정이 걸리는 휴대폰은 약 +8(회색 경고 확인·앱 정보·⋮·제한된 설정 허용·본인 확인·접근성 다시 열어 켜기).

- **제한된 설정(Android 13+)**: AOSP는 시스템 설치기가 파일·브라우저에서 연 설치(PACKAGE_SOURCE_LOCAL_FILE·DOWNLOADED_FILE)에 걸고,
  앱 스토어처럼 세션으로 설치한 앱은 걸지 않는다. 코디는 출처를 정직하게 `PACKAGE_SOURCE_OTHER`로 적는다.
  Android 15의 Enhanced Confirmation Mode는 신뢰 설치기 허용 목록을 더하고 세션 설치 우회를 막는 방향이라 One UI 7·8에서는 걸릴 수 있다(실기기 확인 전) → 4번의 한 줄 안내로 대비.
- **삼성 자동 차단(Auto Blocker)**: 켜져 있으면 스토어 밖 설치는 설치기와 관계없이 막힌다. 코디 앱 자체를 설치했다면 이미 꺼져 있는 상태다.
- **Play 정책**: REQUEST_INSTALL_PACKAGES는 Play에서 핵심 기능일 때만 허용된다. 지금 코디 앱은 GitHub 릴리스 배포라 해당 없음.
  Play판에서 이 권한을 빼면 `canInstall=false`가 되어 예전 브라우저·스토어 설치 경로로 돌아간다(코드 변경 없음). 코디 앱은 여전히 접근성을 쓰지 않는다.

### 5-2. 도우미 업데이트 (원장 2026-12-13, 코디 앱 0.4.21)

- 설치된 도우미 판(`CodiHelper.status()`의 `helperVersionName`·`helperVersionCode`, PackageManager)이 서버 `GET /api/codi/phone`의
  `helperLatest {versionCode, versionName}`보다 낮으면 카드 「도우미 새 버전이 있어요 (현재 0.8.8 → 0.8.10)」 [업데이트].
  「내 폰 연결」 화면에는 낮은 동안 늘, 대화 화면에는 하루 한 번만(「나중에」도 하루) 보인다(`codi_helper_update.js`).
- [업데이트] → `CodiHelper.updateHelper()`: 화면이 주소를 넘기지 않는다. 코디 앱 0.4.25부터 코디 서버의 `https://feel2real.co.kr/download/codi-helper.apk`
  하나에서만 받고 넘겨주기는 따라가지 않는다(§5-4). (0.4.21~0.4.24는 GitHub 릴리스 고정 주소 + `HelperLink.updateHop` 넘겨주기 허용 목록이었다.)
  받은 APK는 첫 설치와 같이 패키지 이름·서명 지문을 대조한 뒤 PackageInstaller 세션으로 시스템 창을 띄운다. 출처 허용이 꺼져 있으면 그 화면을 열고 돌아오면 한 번 더 받는다.
- 사람이 누르는 것: [업데이트] 1 + 시스템 창 「업데이트」 1(출처 허용이 꺼져 있었으면 +2). 같은 서명이라 앱 데이터·연결 열쇠가 그대로 → 다시 연결 없음.
  설치가 끝나면 판을 다시 보고 카드를 거둔다.
- 최신 판 출처: 서버 설정 `codi.phone-portal.helper-latest.version-code`·`version-name`(`CODI_HELPER_LATEST_CODE`·`CODI_HELPER_LATEST_NAME`).
  클라이언트는 GitHub API를 부르지 않는다. 값이 없거나 판 꼴이 아니면 `helperLatest=null`(카드 없음).

### 5-3. 지금 화면 읽기 (원장 요청 2026-12-13, 폴드6 통화 모드)

통화 모드로 다른 앱 위에 코디가 떠 있을 때 지금까지는 「화면 보여주기」(사진 한 장)만 됐다. 이제 도우미가 연결돼 있으면 말로 물어도 코디가 화면을 읽는다.

- 도구 `phone_screen_read`(인자 없음, 읽기 전용): 서버가 도우미에 `state`·`screenshot`만 보낸다. 누르기·입력·작업 자리 잡기 없음. 부를지는 모델이 정한다(낱말 분기 없음).
- 모델이 받는 것: 앱 이름·패키지, 화면 제목(위 20% 안 첫 글), 화면 글(한 줄씩, `[버튼]`·`[입력칸]`, 비밀번호 칸은 「(비밀번호 칸)」), 가린 화면 사진 한 장.
- 사진이 모델에 닿는 길(2026-12-13 버그 수정): 호스티드 MCP 도구 결과의 그림은 Claude·ChatGPT 모두 모델까지 가지 않아, 모델이 `images:1` 글만 보고 보지 않은 화면을 말했다.
  이제 `phone_screen_read`(1장)·`phone_task`(최대 3장) 사진은 턴에 맡기고, 응답이 끝난 뒤 공급자 루프가 다음 사용자 차례에 사진마다
  「phone_screen_read 결과 · 화면 사진(가림 처리됨) n/m」 한 줄과 그림으로 붙인다(채점 사진·`recent_attachment_view`와 같은 길). 도구 결과 글에는
  「이 응답 바로 뒤 사용자 차례에 그림으로 붙입니다. 그림을 본 뒤 말하세요」(`imageDelivery:"pending_attachment"`)만 적는다. 같은 요청에서 같은 작업 사진은 한 번만 붙는다.
- 남기지 않는 것: 화면 글·사진 모두 저장하지 않는다(24시간 보관 표에도 넣지 않음). 행동 기록은 `read_screen` 동작·결과만.
- 다른 앱 화면 글은 제3자 내용 → 결과에 `untrusted` 안내, 턴에 tainted 표시(`CodiAgentMcp.Turn.tainted()`). 보안 PR의 phone_task taint 규칙과 이름을 맞춘다(코드 TODO).
- 연결 전·끊김 → 연결 카드, 접근성 꺼짐 → [켜기] 카드(작업과 같은 `markNeeded`, 이어 할 목표 없음). 도우미가 없으면 「화면 보여주기」가 그대로 대안이다.
- 앞 화면이 코디 앱 자신이면 `codiApp=true` → 읽을 앱으로 가서 다시 물어 달라고 답한다. 통화 모드 답은 평소처럼 소리로 읽힌다.

### 5-4. 도우미는 F2R 홈페이지에서 받기 (원장 결정 2026-12-13, 코디 앱 0.4.25)

사용자는 **코디만 먼저 설치**한다. 「코디 도우미」는 코디가 승인 후 **F2R 홈페이지**(`/download/codi-helper.apk`)에서 받아 설치한다. GitHub에서 직접 받지 않는다.

```
도우미 공개 릴리스(GitHub) ──서버만 받음──▶ F2R 서버: 서명·패키지·판 확인 ──통과한 것만 디스크──▶ GET /download/codi-helper.apk ──▶ 코디 앱: 패키지·서명 다시 대조 ──▶ 시스템 설치 창
```

- **서버**(`HelperDownloads`·`HelperApk`·`ApkSigning`·`ApkManifest`, 외부 라이브러리 없이 JDK만): 공개 릴리스 고정 주소(`helper-download.source-url`)에서 받아
  ① 서명 블록 v3(없으면 v2)의 서명자가 하나이고, 서명을 인증서 공개 키로 검증하고, 내용 요약(1MB 조각 요약)을 다시 계산해 같으며, 인증서 SHA-256이 `helper-download.cert-sha256`(= 코디 앱 `codiHelperCertSha256`)과 같음
  ② 패키지 이름 `kr.co.feel2real.codi.helper` ③ versionCode ≥ `helper-latest.version-code`(그리고 지금 확인본 이상 — 판 내림 금지)
  를 모두 통과한 것만 `helper-download.dir`에 `codi-helper-<판>-<sha 앞 12자>.apk`로 둔다(지금 것과 바로 앞 것만 남김). 어긋나면 버리고 WARN, 이전 확인본을 계속 내려 준다.
- **받는 때**: 확인본 없음 · 확인본이 설정 최신 판보다 낮음 · 마지막 시도 뒤 `refresh-hours`(6) 경과. 실패 뒤 `retry-minutes`(10) 안에는 다시 받지 않는다. 5분마다 「받을 때인가」만 보고, 받기는 전용 스레드 하나에서 한다(요청은 기다리지 않음). 서버가 다시 뜨면 디스크의 파일을 다시 확인해 바로 쓴다.
- **내려 주기**: 로그인 없음(공개 앱 내려받기, GET·HEAD만). 디스크에서 흘려보내고 `Content-Length`·`ETag`(파일 sha256)·`Range`(206)·`If-None-Match`(304)를 지원한다. 확인본이 아직 없으면 503 + `Retry-After: 60`. 판 정보는 `GET /download/codi-helper.json` `{versionCode, versionName, sha256}`.
- **코디 앱**: 첫 설치·업데이트 모두 `https://<빌드 대상 호스트>/download/codi-helper.apk` 하나만(`HelperLink.apkUrl`·`helperApkUrl`, 다른 호스트·경로·질문·포트 거절, 넘겨주기 안 따라감). 받은 뒤 패키지 이름·서명 지문 대조는 그대로.
- **운영 앞단**: 운영은 ALB → EC2 Spring(:8080) 직행이고, EC2에 nginx가 있으면 배포가 시간 설정(`proxy_read_timeout 290s`)만 둔다. 내려받기는 응답이라 요청 크기 상한(`client_max_body_size`)과 상관없고, ALB(유휴 180초)·nginx 시간은 「무활동」 기준이라 계속 흐르는 내려받기는 끊기지 않는다. 앱 gzip은 APK 형식을 압축하지 않아 `Content-Length`가 그대로 간다. EC2에서 따로 바꿀 것은 없다(`/etc/f2r/env`에 `CODI_PHONE_HELPER_INSTALL_URL`을 GitHub 주소로 넣어 두었다면 지워야 한다 — 새 코디 앱은 GitHub 주소를 받지 않는다).

### 5-5. 휴대폰 비서에게 사용법 묻기 + 기억 (원장 방향 2026-12-13 「빅스비는 비서방에 못 오니, 도우미로 빅스비에 가서 찾아 코디가 한다」)

폴드6 실사용: 「화면 녹화 시작」에서 코디가 설정 앱의 「화면 녹화」(옵션 화면)만 되풀이해 열었고, 원장이 직접 빅스비에 물어 「빠른 설정창 → 화면 녹화 → 소리 선택 → 녹화 시작」으로 풀었다.
원인: ① 두뇌 글이 「설정 검색 먼저, 못 찾으면 비서」 순서라 설정 검색이 옵션 화면을 **찾아 버리면** 비서로 넘어갈 계기가 없었다(「첫 시도가 빗나감」 조건 없음).
② 비서로 가는 길이 6~7걸음 수동 순서(패키지 고르기·키보드·입력·보내기·기다리기·읽기)였고, 패키지를 고르는 기준(관찰 자료의 패키지)이 관찰 자료에 없었다(관찰 자료는 앱 이름만).
③ 코디 대화 두뇌에는 이 길이 아예 없었고, 배운 방법을 기억하지 않았다.

**도구 `phone_ask_device_assistant(question, feature, refresh)`** — 코디 대화 두뇌(`CodiAgentMcp`, 인자 `returnToCodi` 더 있음, 기본 true)와 휴대폰 작업 두뇌(`CodiPhonePlanner` 도우미 도구) 둘 다. 부를지는 모델이 설명을 보고 정한다(낱말 분기 없음): 위치를 모르거나 첫 시도가 실패했을 때, 여기저기 눌러 보기 전에.

```
기억 확인(사용자·기기·기능) ─있고 마지막이 실패 아님→ 휴대폰을 움직이지 않고 바로 답(「기억에서」)
  └ 없음 → 비서 열기(빅스비 → 제미나이 → 구글 앱, 설치된 첫 것) → 입력칸 없으면 키보드 단추 → 질문 한 번에 넣기(keyboard/input, 글자마다 아님)
          → 보내기 직전 서버 검사(PhoneAiChannels.check: 개인정보·학생 이름·로그인 화면·200자) → 기록 → 보내기
          → 0.7초마다 읽어 답 글이 1.5초 그대로면 끝(20초 상한) → 마지막 줄이 번호 단계·「:」이면 넘겨 더 읽기(3화면까지, 새 줄 없으면 멈춤)
          → 단계 나누기(1. / 1) / ① / 한 줄 안 번호 / 화살표) → 기억 → 대화 도구면 묻기 전 앱(코디)으로, 작업 두뇌면 그 자리에서 바로 다음 동작
```

- **같은 작업 안에서 이어 가기(속도)**: 작업 두뇌가 부르면 비서 화면에서 코디로 돌아가지 않는다. 답의 단계가 recent에 들어가고 두뇌가 곧바로 `phone_open_panel(quick_settings)` 등으로 실행한다. 「화면 녹화 시작해 줘」는 phone_task 한 번이 가장 빠르다(대화 도구로 묻고 phone_task를 따로 부르면 남의 글을 읽은 턴이라 시작 카드를 거친다).
- **기억**(V1229 `phone_howtos`, 「한 번 해 준 설정은 기억한다」): 사용자·기기 열쇠(도우미가 state에 모델을 주면 `model:<모델>`, 아니면 비서 계열 `family:samsung|google|android`)·기능 열쇠(`feature` 또는 질문을 소문자·글자만·군말 빼기). 질문·단계·답(2,000자)·출처·마지막 결과·성공/실패 수. 기억을 꺼내거나 새로 배운 뒤 10분 안에 끝난 다음 휴대폰 작업이 DONE이면 성공, 실패·걸음 한도·시간 초과면 실패로 남긴다(승인 대기·취소는 그대로). 마지막 결과가 실패면 다음에는 비서에게 다시 묻는다. `refresh=true`는 기억을 건너뛰고, 방금 쓴 기억을 실패로 남긴다.
- **성공 경로 레시피**(2026-12-18, `PhoneRecipe`): DONE으로 끝난 작업의 동작 경로(20걸음 이하, 입력 글 제외)를 `phone_howtos`(`device_key=recipe`)에 남기고, 같은 목표를 다시 시키면 눈의 목표 글 끝에 「지난번 같은 일을 끝낸 경로(참고만)」로 붙인다. 더 짧게 끝나면 바꾸고, 그 경로로 실패하면 다음엔 쓰지 않는다. 시스템 지시문은 그대로라 캐시가 깨지지 않는다.
- **앱 사이 메모**(2026-12-22, `phone_note`): 한 앱에서 읽은 글을 그대로 적어 두면 이번 작업 동안 관찰 자료 `notes`로 매 걸음 돌아온다(6개, 하나 2,000자, 작업이 끝나면 사라짐). 끝내기 전에는 결과가 화면에 실제로 보이는지 확인하고, 못 하면 「부분 완료」로 적는다. 두 방식은 공개 프로젝트 mobile-use(Minitap, Inc., Apache-2.0)의 메모·확인 설계에서 배웠고 코드는 옮기지 않았다.
- **레시피 다시 하기**(2026-12-18, `PhoneRecipe.replay`): 쓸 만한 레시피가 있으면 그 줄을 차례로 지금 화면에서 눈 모델 없이 바로 한다(같은 이름 단추가 꼭 하나일 때 누르기·앱 열기·뒤로·홈·넘기기). 길게 누르기·끌기·승인 누름이나 화면이 달라 못 하는 줄이 나오면 다시 하기를 멈추고 그 걸음부터 눈이 이어 받는다. 누른 뒤 안전 검사는 그대로다.
- **예약 작업은 기다리지 않음**([제한], 원장 승인 2026-12-18): 저절로 도는 작업(origin `assistant-visit:*`·`cafe-reply`)은 `phone_ask_user`·`phone_wait_user`·비밀번호 칸·화면 위 최종 단추 승인에서 기다리지 않고 바로 멈춘다(HUMAN_INPUT, 최종 단추는 예전처럼 승인 카드 NEEDS_APPROVAL). 원장이 보지 않는 화면에 「원장님 차례」가 떠 있지 않게 하려는 것. 원장이 직접 시킨 작업은 그대로다.
- **검색칸 지우기는 묻지 않음**(2026-12-18): 「지우기」·「clear」 단추가 입력칸과 같은 줄에 있으면 글자만 지우는 X 단추로 보고 승인 없이 누른다(`PhoneSafety.clearsField`). 입력칸이 없는 「지우기」는 예전처럼 묻는다.
- **초기화는 묻기**(2026-12-18): 「처음 분류로」·「초기화」·「reset」 단추는 원장님이 손으로 맞춘 설정을 지우므로 마지막 동작으로 보고 누르기 전에 묻는다(주제별 앱 실사용에서 묻지 않고 눌려 분류가 지워짐).
- **끌어 옮기기 확인**(2026-12-18→19): 처음엔 코디 손의 「화면 바뀜」 시각(`screenChangeMsAgo`, 0.4.53)으로 가렸으나, 놓기에 실패해도 아이콘이 제자리로 돌아가는 움직임 때문에 늘 「바뀜」이 되어 32걸음 헛돌았다(2026-12-19 시험). 지금은 끌기 전후 화면 요소의 글·자리(40픽셀 칸) 지문을 비교한다(`PhoneTaskLoop.layout`). 바뀌면 되풀이 세기 0 + 「옮겨짐, 더 옮기지 말 것」, 그대로면 「옮겨지지 않음, 두 번 안 되면 그만두고 알릴 것」을 기억에 적는다. 앱의 `screenChangeMsAgo`는 지금 쓰지 않는다.
- **사진으로 읽는 앱**(2026-12-19, 이음큐브): 답 글을 화면 트리에 주지 않고 사진에만 보이는 앱은 글이 늘 같아 「되풀이」로 멈추고 비싼 눈으로 바뀌었다. 화면 글이 150자 미만이면 사진이 지난 걸음과 다를 때 새 화면으로 센다(`PhoneTaskLoop.pictureMoved`). 글이 60자 미만인 화면(사진 위치로만 누를 수 있는 앱)은 2걸음째부터 꼼꼼한 눈으로 바꾼다(`PhoneTaskLoop.pictureOnly`, 기본 눈이 입력칸만 길게 누르며 25걸음 헛돎). 아래 메뉴 단추만 번호로 오는 AI 앱도 사진 위치 누르기(phone_tap_spot)를 허용한다(`blindAiScreen`, 전에는 거절돼 길게 누르기만 반복). 버드는 비서방에 쓸 때마다 앱이 승인을 물어, 코디 손이 화면에서 답을 읽어 옮긴다(`CodiAskAssistants.ASKS_EACH_WRITE`). 눈에게는 사진에서 읽은 핵심을 「계획:」에 이어 적고 phone_scroll로 끝까지 읽게 한다. 끌어 옮기기(0.4.55)는 들기·옮기기·머물기를 손가락을 떼지 않는 한 줄로 그린다(머무는 동안 제자리에서 몇 픽셀 오감).
- **직접 옮김 표시**(2026-12-19, 0.4.54): 주제별 앱에서 사람이 옮긴 앱은 이름 아래 「직접 옮김」을 보이고 읽기 글에도 붙인다. 코디 손이 움직인 뒤 4초 안에 고른 옮김은 코디 손 것으로 따로 적어 표시하지 않는다. 지시문: 「직접 옮김」 앱은 옮기지 않는다.
- **안전**: 질문은 휴대폰 사용법 한 문장(200자)만. 연락처·점수 꼴이면 휴대폰을 움직이지 않고 거절, 학생 이름·로그인 화면이면 보내기 직전에 멈춤. 휴대폰 비서는 글로 받은 말을 **실행**(문자·전화 등)할 수 있으므로, 대화 도구는 이번 턴에 이미 남의 글을 읽었으면(tainted) 휴대폰을 움직이지 않는다(`NOT_ASKED`). 비서의 답은 제3자 글 → 결과에 `untrusted`, 대화 턴은 tainted(이후 phone_task는 시작 카드, #1774 규칙). 읽기만 하고 비서 화면의 다른 단추는 누르지 않는다.
- **시간 기록**: 결과 `timingsMs`(memory·open·ask·answer·read·total)와 행동 기록 `howto_open|howto_ask|howto_answer|howto_done|howto_memory` `ok_<ms>ms`, 작업 끝 `task_end|howto_task_end` `<상태>_<ms>ms`(run_id `timing`). 목표: 비서 왕복 ≤ 10초, 「화면 녹화 시작」 같은 일 전체 ≤ 30초, 기억이 있으면 묻기 0초.
- **한계(실기기 확인 필요)**: 빅스비·제미나이 화면은 판마다 다르다(입력칸·키보드 단추·보내기 단추의 글/리소스 id). 키보드 단추는 글·힌트·리소스 id의 「키보드·keyboard·텍스트 입력」으로만 찾고, 못 찾으면 「말하기 화면만 보여 글로 묻지 못했어요」로 끝낸다(음성만 받는 화면). 답이 카드·그림뿐이면 접근성 트리에 글이 없어 못 읽는다. 답이 3화면보다 길면 앞부분만(2,000자). 기기 모델은 지금 도우미 state에 없을 수 있어 같은 계열 휴대폰끼리 기억을 나눈다.
- **바로 글 입력 모드로 열기**: 지금 도우미 명령은 `app`(패키지 실행)과 `app/deep-link`(ACTION_VIEW)뿐이라 ACTION_ASSIST·ACTION_VOICE_COMMAND·빅스비 글 입력 화면을 직접 열 수 없다(공개된 빅스비 글 입력 딥링크도 확인 못 함). 그래서 앱을 열고 키보드 단추를 누른다. 도우미 포크(§6)에 `intent{action,package,extras}` 명령을 더하면 한 걸음(약 1초) 줄일 수 있다 — 다음 도우미 판 과제.

### 안드로이드가 반드시 보이게 하는 것(없앨 수 없음)

- 설치: 스토어 밖 설치면 「이 출처 허용」과 「설치」 누르기, 스토어면 「설치」 누르기. 코디는 설치 권한(REQUEST_INSTALL_PACKAGES)을 서명 지문이 맞는 도우미 APK 하나에만 쓴다(5-1).
- 접근성 켜기: 시스템 설정 화면에서 사람이 켜고, 시스템 경고(「이 앱이 화면을 보고 조작할 수 있음」)에 「허용」. 안드로이드 13+ 스토어 밖 설치는 「제한된 설정 허용」 한 번 더.
- 상시 알림: 바깥 연결을 유지하는 동안 포그라운드 서비스 알림이 떠 있어야 한다(문구는 코디 말투로 바꿈, 숨길 수는 없음).
- 배터리 최적화 예외는 사람이 설정에서 고른다.

### 5-5. 비서들에게 묻기 (원장 지시 2026-12-13)

한 질문을 휴대폰의 비서 앱 여러 곳에 차례로 보내고(승인 카드 하나, 기존 `deliverInvite` 그대로 — 이 문서의 안전 규칙·포크는 바꾸지 않음),
비서방 답을 도착 순서로 모아 종합 의견을 쓴다. 흐름·시간·통계·한계: [CODI_ASK_ASSISTANTS_r1](CODI_ASK_ASSISTANTS_r1.md).

## 6. 「코디 도우미」 포크 계획 (이 저장소 밖, 공개 저장소)

**지금 상태(사례 판정)**: 원본 앱에는 바깥에서 연결 설정을 넣을 통로가 없다.
- ContentProvider는 exported지만 `ContentProviderAccessPolicy`가 자기 자신·shell(2000)·root(0) uid만 허용한다.
- exported 화면은 MainActivity 하나이고 deep link·설정 extra가 없다. QR·로그인은 원본 클라우드용뿐이다.
- Play 스토어에 없다(공식 GitHub 릴리스만).
→ **지금은 복사 버튼 연결**, 자동 연결은 아래 포크가 나오면 켜진다(코디 앱 쪽 코드는 이미 들어가 있고, 빌드 설정 `codiHelperCertSha256`에 포크 서명 지문을 넣으면 켜진다).

### 6-1. 원칙

- 공개 저장소(예: `<org>/codi-helper`)에 원본을 fork하고 **우리 수정만** 얹는다. 소스 전체 공개(AGPL-3.0 그대로).
- 원본 저작권·LICENSE·NOTICE는 그대로 둔다. 앱 안 「오픈소스 라이선스」 화면(설정 메뉴)에 원본 저작권 표시, AGPL 전문 링크, **우리 포크 소스 주소**를 둔다.
- 코디 앱·F2R 서버는 별도 프로그램으로 남는다(포크 코드를 담지 않고, 공개 프로토콜로만 대화).
- applicationId를 `kr.co.feel2real.codi.helper`로 바꾼다(원본과 따로 설치·서명). 코드 패키지(namespace)는 그대로 두어 원본 변경을 따라가기 쉽게 한다.

### 6-2. 바꾸는 것

| 항목 | 내용 |
|---|---|
| 이름·아이콘 | `app_name` = 「코디 도우미」(ko·기본 모두), 코디 스타일 아이콘(mipmap 교체) |
| 접근성 설명(정직하게) | 아래 문구 |
| 한국어 화면 | 사용자가 보는 몇 화면(첫 화면·권한 안내·연결 상태·알림)만 한국어 문구로 교체 |
| 원본 클라우드 로그인 | 로그인 버튼·API 키 버튼·기기 로그인 QR 대화상자 숨김(`btnSignInBrowser`·`btnUseApiKey` 항상 GONE, 로그인 오류 버튼 문구 → 「코디에서 다시 연결」) |
| 상시 알림 문구 | 「코디 도우미가 코디와 연결돼 있어요」 / 작업 중 「코디가 휴대폰에서 일하는 중」 + [멈추기] |
| 연결 통로 | `ConnectFromCodiActivity` 하나(아래 diff) |
| 권한 줄이기 | SMS·위치·연락처·전화 상태·저장소 전체·설치 권한 제거(코디 도우미는 화면 읽기·누르기만) |
| 자체 업데이트 | 원본 업데이트 확인·설치 끔(포크 릴리스는 스토어/릴리스 페이지로 받음) |
| 오픈소스 라이선스 화면 | 설정 메뉴에 추가(원본 저작권, AGPL, 포크 소스 링크) |

접근성 설명 문구(`accessibility_service_description`, ko):

> 코디 도우미는 사용자가 코디에게 휴대폰 일을 시켰을 때만, 그 일을 하는 동안 화면에 보이는 글과 버튼을 읽고 대신 누르거나 글을 넣습니다. 비밀번호·인증번호 칸에는 입력하지 않으며, 결제·송금·삭제·보내기 같은 마지막 버튼은 사용자가 코디에서 승인한 뒤에만 누릅니다. 읽은 화면 내용은 그 일을 하는 데만 코디(F2R 서버)로 보내고 광고·판매에 쓰지 않습니다. 코디 설정의 「연결 끊기」나 이 앱 삭제로 언제든 멈출 수 있습니다.

### 6-3. 패치(diff) — 원본 `11242feb` 기준

```diff
--- a/app/build.gradle.kts
+++ b/app/build.gradle.kts
@@ defaultConfig
-        applicationId = "com.mobilerun.portal"
+        applicationId = "kr.co.feel2real.codi.helper"
+        // 코디 앱 서명 인증서 SHA-256(콜론 없이 대문자). 이 서명의 앱만 연결 화면을 열 수 있다.
+        buildConfigField("String", "CODI_PACKAGE", "\"kr.co.feel2real.codi\"")
+        buildConfigField("String", "CODI_CERT_SHA256", "\"${providers.gradleProperty("codiCertSha256").get()}\"")
```

```diff
--- a/app/src/main/AndroidManifest.xml
+++ b/app/src/main/AndroidManifest.xml
@@ permissions
-    <uses-permission android:name="android.permission.SEND_SMS" />
-    <uses-permission android:name="android.permission.READ_SMS" />
-    <uses-permission android:name="android.permission.RECEIVE_SMS" />
-    <uses-permission android:name="android.permission.READ_PHONE_STATE" />
-    <uses-permission android:name="android.permission.READ_PHONE_NUMBERS" />
-    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
-    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
-    <uses-permission android:name="android.permission.ACCESS_BACKGROUND_LOCATION" />
-    <uses-permission android:name="android.permission.READ_CONTACTS" />
-    <uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" tools:ignore="ScopedStorage" />
-    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
@@ application
+        <!-- 코디 앱(서명 확인)만 여는 연결 화면. 다른 앱이 열면 아무것도 하지 않고 닫힌다. -->
+        <activity
+            android:name=".codi.ConnectFromCodiActivity"
+            android:exported="true"
+            android:excludeFromRecents="true"
+            android:theme="@style/Theme.Mobilerun" />
-        <receiver android:name=".triggers.TriggerSmsReceiver" ... (블록 삭제)
-        <receiver android:name=".update.UpdateInstallReceiver" ... (블록 삭제)
```

```diff
--- /dev/null
+++ b/app/src/main/java/com/mobilerun/portal/codi/ConnectFromCodiActivity.kt
+package com.mobilerun.portal.codi
+
+import android.app.Activity
+import android.app.AlertDialog
+import android.content.ContentValues
+import android.content.pm.PackageManager
+import android.os.Bundle
+import com.mobilerun.portal.BuildConfig
+import com.mobilerun.portal.config.ConfigManager
+import com.mobilerun.portal.service.handleReverseConnectionConfigInsert
+import java.net.URI
+import java.security.MessageDigest
+
+/**
+ * 코디 앱이 startActivityForResult 로 부르는 연결 화면(이 포크의 유일한 추가 진입점).
+ * 1) 부른 앱이 코디 패키지이고 서명 SHA-256 이 빌드 값과 같은지 확인 2) 「코디와 연결할까요?」를 사람에게 묻고
+ * 3) 「연결」이면 주소·열쇠를 원본의 설정 저장 함수로 저장하고 연결을 켠 뒤 「다시 시작 후 자동 연결」을 켠다.
+ */
+class ConnectFromCodiActivity : Activity() {
+    override fun onCreate(savedInstanceState: Bundle?) {
+        super.onCreate(savedInstanceState)
+        val caller = callingActivity?.packageName
+        val url = intent.getStringExtra("url").orEmpty()
+        val token = intent.getStringExtra("token").orEmpty()
+        if (caller != BuildConfig.CODI_PACKAGE || !trustedCaller(caller) || !validUrl(url) || !TOKEN.matches(token)) {
+            setResult(RESULT_CANCELED)
+            finish()
+            return
+        }
+        AlertDialog.Builder(this)
+            .setTitle("코디와 연결할까요?")
+            .setMessage("코디가 일을 시켰을 때만 이 휴대폰 화면을 읽고 대신 누릅니다.\n결제·송금·삭제·보내기는 코디에서 승인한 뒤에만 누릅니다.\n연결 주소: " + URI(url).host)
+            .setPositiveButton("연결") { _, _ -> connect(url, token) }
+            .setNegativeButton("취소") { _, _ -> setResult(RESULT_CANCELED); finish() }
+            .setOnCancelListener { setResult(RESULT_CANCELED); finish() }
+            .show()
+    }
+
+    private fun connect(url: String, token: String) {
+        val config = ConfigManager.getInstance(this)
+        val values = ContentValues().apply {
+            put("url", url)
+            put("token", token)
+            put("enabled", true)
+        }
+        val saved = handleReverseConnectionConfigInsert(this, config, values)
+        config.reconnectAfterRestartEnabled = true
+        setResult(if (saved.isSuccess()) RESULT_OK else RESULT_CANCELED)
+        finish()
+    }
+
+    @Suppress("DEPRECATION")
+    private fun trustedCaller(pkg: String): Boolean = try {
+        val info = packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
+        val signing = info.signingInfo ?: return false
+        if (signing.hasMultipleSigners()) return false
+        val cert = signing.signingCertificateHistory.last().toByteArray()
+        val digest = MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02X".format(it) }
+        BuildConfig.CODI_CERT_SHA256.length == 64 && digest == BuildConfig.CODI_CERT_SHA256
+    } catch (e: PackageManager.NameNotFoundException) {
+        false
+    }
+
+    private fun validUrl(url: String): Boolean = runCatching {
+        val uri = URI(url)
+        uri.scheme == "wss" && uri.path == "/ws/phone-portal" && uri.userInfo == null && uri.host in ALLOWED_HOSTS
+    }.getOrDefault(false)
+
+    companion object {
+        private val TOKEN = Regex("f2rp_[A-Za-z0-9_-]{20,90}")
+        private val ALLOWED_HOSTS = setOf("feel2real.co.kr")
+    }
+}
```

`ApiResponse.isSuccess()`가 원본에 없으면 응답 객체의 성공 여부 필드로 바꾼다(원본 `handleReverseConnectionConfigInsert`는 실패 시 오류 응답을 돌려준다). minSdk가 28 미만이면 `GET_SIGNATURES` 분기를 더한다.

```diff
--- a/app/src/main/java/com/mobilerun/portal/ui/MainActivity.kt
+++ b/app/src/main/java/com/mobilerun/portal/ui/MainActivity.kt
@@ (로그인 버튼 표시)
-        binding.btnSignInBrowser.visibility = signInVisibility
-        binding.btnUseApiKey.visibility = signInVisibility
+        binding.btnSignInBrowser.visibility = View.GONE   // 코디 도우미: 원본 클라우드 로그인 숨김
+        binding.btnUseApiKey.visibility = View.GONE
```

```diff
--- a/app/src/main/res/values-ko/strings.xml (그리고 values/strings.xml 같은 키)
-    <string name="app_name">Mobilerun Portal</string>
+    <string name="app_name">코디 도우미</string>
-    <string name="accessibility_service_description">…</string>
+    <string name="accessibility_service_description">(6-2의 문구)</string>
-    <string name="task_prompt_notification_default_message">Portal task is running.</string>
+    <string name="task_prompt_notification_default_message">코디가 휴대폰에서 일하는 중이에요.</string>
```

### 6-4. 배포·연결 순서

1. 공개 포크 저장소 생성 → 위 패치 → 포크 서명 키로 릴리스 APK(가능하면 Play 등록 심사, 접근성 사용 신고서에 「사용자가 요청한 작업 대행」 명시).
2. F2R 서버 설정 `codi.phone-portal.install-url` = F2R 홈페이지 내려받기 주소(기본 `https://feel2real.co.kr/download/codi-helper.apk`, §5-4). 서버가 릴리스를 받아 확인한 뒤 내려 준다.
3. 코디 앱 빌드 속성 `-PcodiHelperCertSha256=<포크 서명 SHA-256>` → 자동 연결 켜짐. 포크 빌드 속성 `-PcodiCertSha256=<코디 앱 서명 SHA-256>`.
4. 확인: 코디 앱 「내 폰 연결」 → [코디 도우미와 연결] → 「코디와 연결할까요?」 → 「연결」 → 「연결됨」.
5. **도우미 새 릴리스 때(매번)**: woori73/codi-helper 릴리스(`codi-helper.apk`)가 GitHub에 올라간 **뒤에** F2R 서버의
   `codi.phone-portal.helper-latest.version-code`·`version-name`(application.yaml 기본값 또는 EC2 `/etc/f2r/env`의 `CODI_HELPER_LATEST_CODE`·`CODI_HELPER_LATEST_NAME`)을
   그 릴리스의 versionCode·versionName으로 올린다. 먼저 올리면 받은 APK가 옛 판이라 카드가 남는다. 값을 내리지 않는다.
   서버는 값이 오른 것을 보고(재시작 뒤 첫 확인, 그 뒤 5분마다) 릴리스를 다시 받아 그 판 이상인 것만 `/download/codi-helper.apk`로 바꾼다(§5-4).
   서명 키를 바꾸면 코디 앱 `codiHelperCertSha256`과 서버 `helper-download.cert-sha256`(`CODI_HELPER_CERT_SHA256`)을 함께 바꾼다.

## 7. 서버 설정 (`application.yaml`, 비밀값 없음)

| 키 | 기본 | 뜻 |
|---|---|---|
| `codi.phone-portal.enabled` | true | 서버 전체 끄기(관리자 스위치와 AND) |
| `codi.phone-portal.max-connections` | 2000 | 전체 동시 연결 상한 |
| `codi.phone-portal.command-timeout-seconds` | 20 | 명령 하나 답 기다림 |
| `codi.phone-portal.max-steps` / `task-seconds` / `settle-ms` | 200 / 1200 / 700 | 작업 고리 상한·동작 뒤 기다림 |
| `codi.phone-portal.reconnect-retry-seconds` | 10 | 읽기 명령 도중 도우미가 다시 붙으면 새 연결을 기다려 한 번 더 보내는 시간(§3-1) |
| `codi.phone-portal.public-url` | (빈 값=접속 주소로 wss 생성) | 휴대폰에 넣을 연결 주소 |
| `codi.phone-portal.install-url` | `https://feel2real.co.kr/download/codi-helper.apk` | 설치 버튼 주소(빈 값이면 원본 공식 릴리스) |
| `codi.phone-portal.helper-download.enabled` | true | false면 서버가 받지 않음(내려받기 503). 시험(gradle test)은 false |
| `codi.phone-portal.helper-download.source-url` | 도우미 공개 릴리스 `…/releases/latest/download/codi-helper.apk` | 서버만 받는 원본 주소 |
| `codi.phone-portal.helper-download.dir` | `${java.io.tmpdir}/codi-helper` | 확인본을 두는 곳(지워져도 다시 받음) |
| `codi.phone-portal.helper-download.cert-sha256` | 도우미 서명 지문(공개 값) | 코디 앱 `codiHelperCertSha256`과 같아야 함 |
| `codi.phone-portal.helper-download.refresh-hours` / `retry-minutes` / `max-mb` | 6 / 10 / 120 | 다시 받기 간격·실패 뒤 쉬는 시간·크기 상한 |
| `codi.phone-portal.helper-latest.version-code` / `version-name` | 114 / 0.8.12 | 도우미 최신 판. 설치된 도우미가 낮으면 「도우미 업데이트」 카드(§5-2, 릴리스 뒤 §6-4 5번) |

## 8. 운영 확인 (수동)

- 앞단이 ALB면 WebSocket은 그대로 통과(`/ws/newstart-chat`이 이미 동작). ALB 유휴 시간 ≥ 60초(현재 180초 권장값)면 30초 ping으로 유지된다.
- EC2에 nginx가 앞에 있으면 `location /ws/`에 `proxy_http_version 1.1; proxy_set_header Upgrade $http_upgrade; proxy_set_header Connection "upgrade"; proxy_read_timeout 120s;`가 있어야 한다(배포 스크립트는 nginx 시간 설정만 쓰고 Upgrade 머리글은 쓰지 않는다 → 서버에서 한 번 확인).

## 9. 아직 확인 못 한 것

- 실제 휴대폰(원본 앱·포크)으로 끝까지 연결·조작해 본 적 없음(가짜 Portal로만 시험).
- 운영 앞단(ALB/nginx)에서 `/ws/phone-portal` Upgrade 통과.
- 코디 앱 `CodiHelperPlugin`은 이 환경에 Android SDK가 없어 빌드하지 못함(`HelperLink` 순수 Java 부분만 시험).
- 포크는 계획·패치만 있고 아직 만들지 않음.
- 휴대폰 비서 묻기(§5-5): 가짜 빅스비 화면으로만 시험했다. 폴드6 실기기에서 빅스비 판의 입력칸·키보드·보내기 단추 모양, 답이 다 나오는 시간, 실제 걸린 시간(timingsMs)을 확인해야 한다.

## 직접 조작 비교 시험에서 나온 수정 (2026-12-22, 폴드6)

- 글 넣기: 앱이 글을 늦게 보여 주면 최대 0.9초 기다린 뒤에만 붙여 넣고, 똑같은 글이 두 번 들어갔으면 한 번으로 되돌린다(네이버지도 「서울숲서울숲」). 앱 0.4.66부터.
- 날씨·광고가 돌아가는 화면: 긴 제목(40자 이상)이고 누를 수 있는 요소 6개 이상 가운데 4분의 3 이상이 그대로면 같은 화면으로 보고, 같은 글·같은 자리의 단추를 누른다. 전송·최종 단추와 짧은 제목(대화방 이름)은 전과 같이 엄격하다.
- 앱 이름은 띄어쓰기를 빼고도 찾는다(정확히 같은 이름이 먼저).
- 입력칸을 누른 직후: 같은 화면에서 키보드만 올라왔으면 그대로 글을 넣고, 휴대폰이 `no_focused_input`으로 거절하면 한 번만 더 넣는다(재시험에서 네이버·네이버지도 모두 첫 입력이 걸렸다).
- 남은 것: 삼성 노트 본문 입력 거부, 도움말 풍선 창, 펼친 화면의 분할.
