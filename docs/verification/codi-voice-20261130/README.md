# 코디 Android 음성 입력 — 자체 검증 및 연산4 인계

기준 main: e1986e1bc562532d4a64a34439f32aeadeac15ff (#1257). 개발: claude/happy-maxwell-3a487n.
사용자 정본: [M3_VOICE_INPUT_SPEC_r1.md](../../codi/M3_VOICE_INPUT_SPEC_r1.md).

## 구현

두 composer에 44px 마이크 버튼. `ko-KR`, 최종결과 1개, popup/partialResults OFF. 텍스트는 현재 탭 입력창/선택영역에만 넣고 검토 후 사용자가 보내기를 누른다. STT 컨트롤러에는 fetch·업무 API·승인 기능이 없다. 기존 출결·안내문 도구·원장 승인·멱등·undo·사용량 계량은 미변경. 서버 API·스키마·운영 환경 변경 없음.

권한 거부/미지원/구 APK/인식 오류/30초 무응답이면 키보드 마이크/직접 입력 안내. 오류 원문은 화면/로그에 출력하지 않음. 기존 입력·길이 제한 보존. 재탭 취소·탭 전환·로그인 재확인·페이지 이탈 때 cancel+리스너 해제, 늦은 결과 무시. 자유대화와 학원 업무 입력·전송 경로 유지.

플러그인 7.0.1 고정 + patch-package 재현 패치: 지원되는 Android12+는 `createOnDeviceSpeechRecognizer`, 그 외 시스템 인식+`EXTRA_PREFER_OFFLINE`. 시스템 제공자는 오프라인 선호를 무시할 수 있으므로 완전 오프라인 보장 아님. 인식기는 마이크 탭 후 생성하며 pause/destroy/stop 때 해제. stop Promise 완료와 오래된 recognition 이벤트 차단, 앱 AGP8.13.0 정합도 패치에 포함.

앱은 오디오를 파일/네트워크로 저장·전송하지 않으며 전사 로그·localStorage를 만들지 않음. debug APK도 `loggingBehavior: none`, WebView debugging OFF. 인식 결과는 보내기 전까지 입력창과 일시 메모리에만 존재; 이후 기존 텍스트 대화 정책 적용. OS·시스템 STT 제공자 자체 정책과 실기기 logcat은 별도 확인 대상.

## 실제 실행한 검사

- `node --test src/test/js/codi_voice_input.test.js src/test/js/codi_chat.test.js src/test/js/codi_work_agent.test.js`: **20 PASS** (음성11 + 기존9). 입력/선택영역·길이 제한, 수동 입력 보호, 권한·미지원·취소·세션·타임아웃·오류 원문 미노출.
- `mobile/codi: npm test`: **3 PASS**. origin/allowlist·cleartext 거부·native logging/debugging OFF.
- Chromium 음성 모의 플러그인 **9 PASS**: STT→입력만·승인 후 출결1·undo, 안내문 승인 전0·승인 후+1, 일반 요청 격리, 권한 거부/미지원/구APK 폴백, 탭/세션 전환, 오류 원문 로그0, 360px/430px 높이·44px.
- 기존 코디 Chromium **36 PASS**: 출결10·안내문5·기존 모바일21. 승인/멱등/세션·첨부·UI 회귀. 모의 API이며 실제 Claude 호출 아님.
- `npm ci` 후 고정 패치 재적용 확인. `F2R_CODI_ORIGIN=https://codi-staging.feel2real.co.kr npm run build:android`: **BUILD SUCCESSFUL**. 플러그인 native Java 포함 compile/assemble.
- Android `:app:testDebugUnitTest`: **NO-SOURCE** (기기 음성 시험을 수행한 의미가 아님).
- aapt: 앱ID `kr.co.feel2real.codi`, **0.3.0(6)**, SDK24/target36, RECORD_AUDIO 포함, 마이크 하드웨어 optional.
- APK 내 capacitor.plugins.json에 SpeechRecognition 등록, 설정 logging none/debugging false, entry=`https://codi-staging.feel2real.co.kr/codi` 확인. apksigner verify 성공.
- 서명 SHA256: `e587dfe27d351f0d789c44d87e419249e06ec1465b8478496d9cbc9e2ed7ef62` (Android Debug).
- APK SHA256: `a740421a5c39082fae547b65bd720feed9b14a2d672c639bed3d9eb4a8b05eef`.

![모의 음성 입력 후 보내기 전 화면](work-voice-mock.png)

위 캡처는 Chromium에서 모의 native STT와 모의 API를 사용한 실제 UI 실행 결과다. 폴드6/실제 한국어 인식/실제 Claude 성공 증빙으로 사용하지 않는다.

## 연산4 독립 검수 / 실기기 남은 항목

1. 대상 PR 소스의 서버 UI를 시험 서버에 반영하고 새 **0.3.0(6) APK**를 설치해야 앱 마이크가 연결됨. 기존 0.2.1(5)·웹·iOS에서는 키보드 마이크 안내.
2. 폴드6에서 최초 권한 허용→"민수 결석했어"→입력창 검토→수동 보내기→가린 동명이인 선택→원장 승인→정확한 출결 및 10분 undo를 DB와 대조.
3. 안내문 음성→미기록 초안→승인 저장→이번 달 사용량 +1, 전송 전 API0·승인 전 기록0 검증.
4. 거부/영구거부/서비스·한국어 모델 미지원/오프라인/취소/백그라운드/재로그인/탭 전환의 실제 Android 동작과 마이크 해제·민감 logcat 없음 확인. 시스템 제공자 선택·온디바이스 모델 가용성도 기기에서 확인.
5. 자유대화의 업무정보 격리·텍스트만 수동 전송·기존 승인 보안 무손상 검수.

main 직접 push/merge·시험/운영 서버 배포·AWS 변경·실제 마이크/Claude/Fold6 검수는 이 작업에서 수행하지 않음. 이 자료는 자체 검사이며 독립 PASS를 대신하지 않는다. Android 1차 전체 완료/폴드6 준비 알림 조건은 미충족 상태로 유지. TTS/실시간 음성대화는 별도 P3.
