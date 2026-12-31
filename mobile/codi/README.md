# F2R 코디 모바일

Android와 iOS는 같은 Capacitor 런처를 사용합니다. 앱은 설정된 F2R 서버의 `/codi`를 WebView에서 엽니다. 로그인과 학원 접근 권한은 해당 서버가 확인합니다. 서버 연결 실패 화면에서는 다시 연결할 수 있습니다.

## 휴대폰 알아보기 0.4.47(56)

코디 화면의 동의 카드 「코디가 이 휴대폰을 알아볼까요?」에서 **알아보기**를 누를 때만 `CodiPhoneSurveyPlugin.collect`가 기종·Android·One UI 판(삼성 `ro.build.version.oneui`)·홈 화면 앱 이름과 패키지·내장 앱 표시를 읽어 서버의 내 금고로 보낸다(`PUT /api/codi/phone-survey`). `info`는 앱 판·삼성 여부만 준다(판이 바뀌면 다시 권하기). 새 권한은 없다(앱 목록은 기존 런처 `<queries>`). 예전 APK에는 플러그인이 없어 카드가 보이지 않는다.

## 내려받기 0.4.29(38)

코디 화면의 「내려받기」(비서방 첨부·영상 조각 등)를 누르면 휴대폰 「다운로드」 폴더로 받는다(`CodiDownloads`, WebView `DownloadListener` → `DownloadManager`, 로그인 쿠키 함께). 우리 서버(https, 코디 출처)의 주소만 받는다. 예전 APK는 WebView가 내려받기를 하지 않아 단추를 눌러도 아무 일이 없었다(2026-12-15 원장 실사용).

## 통화 「말 보내기」 0.4.28(37)

코디 전화(음성 대화) 중 다른 앱으로 가면 **떠 있는 코디 얼굴을 한 번 누르면** 지금까지 한 말을 보내고 코디가 답한다(길게 누르면 코디 열기·화면 보여주기·끝내기 카드). 펼친 카드와 「코디 통화 중」 알림에 **말 보내기**가 생긴다. 누르면 코디 화면의 ↑ 와 같이 지금까지 한 말을 받아쓰고 코디에게 보낸다(말 끝을 저절로 알아채지 못할 때). 웹 화면은 `CodiCall`의 `send` 이벤트를 받는다. 예전 APK에는 이 이벤트가 없어 버튼만 없다.

## 거래내역 파일 공유 (다음 APK)

은행·카드 앱에서 받은 거래내역 파일(`.xlsx`·`.xls`·`.csv`·`.pdf`)을 Android 공유 메뉴에서 코디로 보내려면 새 APK가 필요하다(`AndroidManifest.xml` SEND 필터와 `CodiSharePlugin`의 파일 읽기, 파일당 10MB). 새 권한은 없다. 지금 설치된 앱에서도 코디 입력창의 파일 고르기로는 같은 파일을 바로 붙일 수 있다(서버 화면이 바뀌므로 APK 불필요).

## Android 앱 시작 0.4.10 (17)

첫 화면의 **F2R 코디 시작**은 이미 연결한 원장의 Claude 앱을 바로 연다. 처음 연결하는 원장은 안내에서 주소를 복사한 뒤 앱을 연다. Android는 Claude 패키지의 실행 액티비티, iOS는 `claude://`를 시도한다. 실패하면 시스템으로 스토어를 열고, 웹에서는 안내 후 다운로드 페이지로 이동한다.

`npm ci`는 음성 인식 패치와 AppLauncher 8.0.1의 Android 패치를 적용한다. 후자는 지정된 패키지 전용 intent URI를 Claude의 실행 액티비티로 해석한다. iOS에는 AppLauncher와 Clipboard만 동기화한다. 새 네이티브 플러그인을 쓰려면 이 버전의 앱과 서버 화면이 함께 필요하다.

안내 그림은 `src/main/resources/static/img/agents/codi/connect/`의 `settings.png`(맞춤 커넥터 추가), `address.png`(주소 입력), `consent.png`(F2R 연결 동의)를 교체한다. 현재 회색 틀이며, 실명을 가린 F2R 직접 캡처를 사용한다.

## 원장 배포용 정식 서명과 APK

최초 1회, 원장 Windows PC에 설치한 JDK 21의 PowerShell에서 다음 두 줄을 실행한다. 첫 줄은 사용자 폴더에 PKCS12 형식의 정식 키를 만들고 비밀번호를 화면에 표시하지 않고 입력받는다. 두 번째 줄은 키의 Base64를 클립보드에 복사한다. 키 파일과 비밀번호는 원장이 별도로 백업해 이후 업데이트에도 재사용한다.

```powershell
keytool -genkeypair -storetype PKCS12 -keystore "$env:USERPROFILE\codi-release.p12" -alias codi-release -keyalg RSA -keysize 3072 -validity 10000
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\codi-release.p12")) | Set-Clipboard
```

저장소의 **Settings → Secrets and variables → Actions → Secrets → New repository secret**에서 아래 세 항목을 각각 등록한다. Base64는 키 원본과 같은 비밀이다. 첫 번째 항목에 붙여넣은 뒤 PowerShell에서 `Set-Clipboard -Value ' '`로 클립보드를 지운다.

| Name | Secret에 입력할 값 |
| --- | --- |
| `CODI_KEYSTORE_BASE64` | 클립보드에 복사한 Base64 전체 |
| `CODI_KEYSTORE_PASSWORD` | 첫 줄에서 정한 PKCS12 비밀번호 |
| `CODI_KEY_ALIAS` | `codi-release` |

이 워크플로가 main에 머지되면 **Actions → Codi Android release APK → Run workflow → main → Run workflow**로 실행한다. 운영 주소를 기본값으로 빌드하고 APK 안의 시작 주소·허용 호스트·앱 이름·버전을 검사한 뒤 서명한다. 실행이 성공하면 **Artifacts → codi-0.4.67-76**을 다운로드해 ZIP 안의 `codi-0.4.67-76.apk` 한 개를 사용한다. 아티팩트는 GitHub 로그인 후 보관 기간 안에 받을 수 있다. APK와 keystore는 저장소에 커밋하지 않는다.

## 아이콘과 폴드6 검수

홈 화면 이름은 **코디**다. 아이콘은 `src/main/resources/static/img/agents/codi/result.webp`와 `src/main/resources/static/favicon.svg`를 사용한다. 스플래시는 같은 마스코트와 연녹색 배경을 사용한다. Android 5개 밀도와 iOS 에셋을 다시 만들려면 Pillow 12.3.0과 Inkscape 1.4 CLI가 설치된 환경에서 다음을 실행한다.

```sh
cd mobile/codi
python3 scripts/generate-assets.py
python3 test/test_assets.py
npm test
```

1. 폴드6에서 같은 정식 키로 서명된 0.4.26(35) APK를 열고 **업데이트**를 누른다. 시험판과 서명이 달라 업데이트가 거절될 때만 기존 앱 삭제 후 설치하고 다시 로그인한다.
2. 홈 화면을 캡처한다. 둥근 사각 아이콘의 연녹색 바탕, 오른쪽 아래 흰 F 심볼 배지, 새싹 잎과 양발 전체, 아이콘 아래 **코디** 이름이 보이는지 확인한다.
3. 앱을 새로 열어 스플래시에 배지 없는 코디가 보이는지 확인한다. **F2R 코디 시작**을 눌러 처음 연결 안내 또는 재연결 안내를 거친 뒤 Claude 설치 기기는 앱, 미설치 기기는 Play 스토어로 이동하는지 확인한다. 활성 연결 기기는 바로 이동한다.

## 개발 빌드

Node.js 22 이상으로 이 폴더에서 실행합니다.

```sh
npm ci
npm test
npm run sync
```

기본 빌드는 운영 `https://feel2real.co.kr`을 엽니다. **코디 스테이징(codi-staging)과 휴대폰 시연 앱(`kr.co.feel2real.codi.demo`)은 2026-12-10 원장 결정으로 폐지되었습니다.** 모든 빌드·검수는 운영 주소 기준입니다. 로컬 서버 등 다른 HTTPS 주소를 시험할 때만 `F2R_CODI_ORIGIN`을 지정합니다.

```sh
F2R_CODI_ORIGIN=https://pilot.example.org npm run sync
npm run open:ios
```

원장 배포용은 F2R_CODI_ORIGIN 지정 금지.

빌드가 대상 주소를 앱에 저장하며 동일한 호스트만 WebView 내부 탐색에 추가합니다. 테스트 계정으로 해당 호스트에 로그인하면 같은 WebView 세션으로 코디에 돌아옵니다. 브라우저에서 받은 로그인 상태는 기기의 앱 WebView와 별개입니다. 소셜 로그인 공급자별 복귀는 기기에서 별도 검증해야 합니다.

- Android는 JDK 21, Android SDK 36 및 Build Tools를 사용합니다. 기본 호스트의 디버그 APK는 `npm run build:android`로 만들며 결과는 `android/app/build/outputs/apk/debug/app-debug.apk`입니다. 앱 ID는 `kr.co.feel2real.codi`, 최소 Android는 7.0(API 24)입니다.
- iOS는 macOS에서 `npm run open:ios`로 Xcode 프로젝트를 엽니다. iOS 15 이상이 대상이며 기기 설치 시 팀 서명을 지정합니다.
- 촬영은 시스템 카메라, 기존 사진은 시스템 선택기를 사용합니다. 파일 요청과 채점은 F2R 화면에서 처리합니다. 파일 선택과 취소, 권한 거부, 키보드, 외부 로그인 제공자 복귀는 양쪽 실기기의 인수 시험 항목입니다.

Android는 기기의 글자 크기를 WebView의 절대 글자 배율과 맞추며 같은 배율을 두 번 적용하지 않습니다. iOS는 본문에 사용하는 시스템 글꼴 스타일(`-apple-system-body`)로 Dynamic Type을 따릅니다.


## Android 음성 입력 확인

허용 학원으로 로그인한 뒤 업무 화면의 🎤를 누른다. 처음에는 마이크를 허용하고, 말한 문장이 입력창에만 들어오는지 확인한다. 앱 정보에서 마이크를 거부하면 권한 설정 안내가 나타난다.

0.4.1의 Capacitor Android 패치는 로컬 시작 페이지와 허용된 정확한 HTTPS 출처에 웹뷰 시작 시 브리지를 넣는다. 운영 빌드의 원격 호스트는 feel2real.co.kr 하나다. 음성 서비스 조회와 녹음 권한 선언은 SpeechRecognition 라이브러리의 매니페스트에서 병합된다.

## 음성 입력 개발판 0.3.0(6)

두 대화 입력창의 마이크는 한국어 STT 결과를 입력창에만 넣습니다. 보내기와 학원 업무 승인은 사용자가 직접 눌러야 합니다. RECORD_AUDIO는 첫 마이크 탭 때 요청합니다. 거부·미지원이면 키보드 마이크 안내를 표시합니다. Android 12 이상은 지원되는 온디바이스 인식기를 우선 사용하며 시스템 폴백의 오프라인 선호는 제공자가 보장하지 않을 수 있습니다.

새 네이티브 플러그인이므로 구 APK에서는 앱 마이크가 동작하지 않습니다. 새 APK와 이 PR의 서버 UI를 함께 시험하세요. iOS는 이번 인수 범위가 아니며 플러그인을 sync/publish하지 않았습니다. 브라우저 Web Speech API나 외부 STT 업로드는 사용하지 않습니다.

`npm ci`는 고정된 speech-recognition 7.0.1에 `patch-package` 패치를 적용합니다. 패치는 온디바이스 우선·오프라인 선호, stop Promise 완료, 앱 pause/destroy 시 취소, 오래된 이벤트 무시 및 앱과 같은 AGP 8.13.0 사용을 보장합니다. 패키지 업그레이드 시 패치를 재검토해야 합니다. 패치 재생성은 `npx patch-package @capacitor-community/speech-recognition --exclude 'android/build/'`로 수행해 생성된 빌드 산출물이 들어가지 않게 합니다. `loggingBehavior: none`과 WebView debugging OFF는 전사 포함 브리지 payload의 debug 출력도 막습니다. 앱은 음성/전사 파일·로그를 만들지 않으며, 보내기 이후 텍스트는 기존 채팅 정책을 따릅니다.

```sh
npm ci
npm test
npm run build:android
```

원장 배포용은 F2R_CODI_ORIGIN 지정 금지.

실기기 검수: 마이크 허용/거부, 한국어 인식, 재탭 취소, 앱 전환 시 녹음 종료, 재로그인/탭 전환 시 늦은 결과 폐기, 입력 보존, 수동 보내기, 동명이인 선택·원장 승인·10분 취소를 확인합니다. 브라우저의 모의 플러그인 검사는 Android 마이크 인식 성공 증빙이 아닙니다.

0.4.2에는 카메라, 시스템 파일 선택기와 마이크가 함께 들어 있습니다. 대화의 사진 버튼에서 촬영한 뒤 같은 버튼으로 다음 장을 이어 찍습니다. 서버 엔진 전환과 대화 화면 업데이트는 앱 재설치 없이 적용됩니다.

## 홈 화면 코디 위젯 (시연 v1)

업무 화면 위쪽의 **코디 위젯 만들어 줘** 버튼이나 입력창에 「코디 위젯 만들어 줘」라고 보내면 `CodiWidget.requestPin()`이 `AppWidgetManager.requestPinAppWidget`으로 홈 화면에 위젯을 놓을지 묻는다(Android 8.0 이상, 런처가 지원할 때). 지원하지 않는 런처는 홈 화면을 길게 눌러 위젯 → 코디로 직접 놓는다.

- 위젯: 큰 코디 얼굴 + 오늘 할 일 최대 3줄(`GET /api/dashboard/codi-widget/today`, 앱 로그인 쿠키 사용). 30분마다, 그리고 앱에서 업무 화면을 열 때 새로 고친다. 로그아웃이면 「앱을 열어 로그인해 주세요.」, 연결 실패면 마지막 내용을 유지한다.
- 얼굴 교체: `android/app/src/main/res/drawable-nodpi/codi_widget_face.webp` 한 파일만 바꾼다(입체 새싹 코디 「대기」 표정, 384px). 앱 아이콘(`mipmap-*/ic_launcher*.png`)도 같은 코디를 크게 넣고 바탕은 민트 `#CFF1E4`(`values/ic_launcher_background.xml`, 위젯 바탕과 공용).
- 누르면 `codi://voice` 딥링크로 앱을 열고 빌드 대상 호스트의 `/codi?voice=1`로 이동해 음성 대화(전화 버튼)를 바로 시작한다. 음성 대화 버튼이 없으면 받아쓰기 마이크를 켠다.
- 검증: `npm test`(버튼·명령·딥링크 JS), `./gradlew :app:testDebugUnitTest`(문구·딥링크 규칙), PR의 **Codi Android home widget** 워크플로가 에뮬레이터에서 위젯을 실제로 그려 `codi-widget-render` 아티팩트로 남긴다. 실기기에서는 버튼 → 런처 확인창 → 홈 화면 위젯 → 탭 시 음성 대화 이동을 녹화한다.

업무 마이크와 전화 대화는 최종 인식 결과를 입력창에 표시한 뒤 전송한다. Android 네이티브에서 약 2.5초의 문장 끝 무음 힌트와 마지막 결과를 기다리는 finish 동작을 쓰려면 이 브리지 패치를 포함해 APK를 다시 빌드한다. 전화 대화는 최종 문장을 1.5초 동안 보여 준다. 네·아니요·취소 같은 짧은 대답, 직전 질문이나 승인 카드에 대한 답은 일반 메시지로 전송한다. 그 밖의 한두 어절 조각이나 네트워크 오류 때는 입력창에 남긴다. 실제 무음 감지는 휴대폰의 인식 서비스에 따라 다를 수 있다.

## 받아쓰기·전화 통째로 녹음 0.4.26(35)

마이크·전화(음성 대화)는 ChatGPT 앱처럼 말 전체를 녹음해 서버 받아쓰기(`POST /api/codi/dictation`)에 한 번 보낸다(2026-12-14). 코디 화면은 브라우저 녹음(`getUserMedia` + `MediaRecorder`)을 쓰며, Capacitor WebView가 마이크를 열 때 `RECORD_AUDIO`와 함께 요구하는 `MODIFY_AUDIO_SETTINGS`를 이 버전에서 매니페스트에 넣었다. 그 권한이 없는 0.4.25 이하 앱에서는 화면이 기존 네이티브 받아쓰기 녹음(`DictationRecorder`, WAV)으로 같은 일을 한다(인식기 글은 쓰지 않음, 네이티브 녹음은 한 번에 3분까지).

## 도우미는 F2R 홈페이지에서 받기 0.4.25(32)

- 원장 결정 2026-12-13: 사용자는 코디만 먼저 설치하고, 「코디 도우미」는 코디가 승인 후 **F2R 홈페이지**에서 받아 설치한다(GitHub 아님).
- 첫 설치(`CodiHelper.install({url})`)·업데이트(`CodiHelper.updateHelper()`) 모두 코디 서버의 `https://<빌드 대상 호스트>/download/codi-helper.apk` 하나에서만 받는다(`HelperLink.apkUrl`·`helperApkUrl`, 호스트는 빌드 설정의 시작 주소에서 정해진다). 다른 호스트·경로·질문(?)·포트는 거절하고, 넘겨주기(redirect)는 따라가지 않는다. 브라우저로 여는 설치 주소(`installUrl`)도 Play 스토어·코디 서버만 허용한다.
- 받은 APK의 패키지 이름(`kr.co.feel2real.codi.helper`)·서명 지문(`codiHelperCertSha256`) 대조는 그대로다. 서버도 내려 주기 전에 같은 두 가지와 판을 확인한다(`docs/codi/CODI_PHONE_PORTAL_r1.md` §5-4).
- 검증: `./gradlew :app:testDebugUnitTest`(`HelperLinkTest.givenDownloadUrls_*`, `givenOrigin_whenBuildingHelperApkUrl_*`). 실기기에서 도우미 없는 휴대폰 → [코디 도우미 설치하고 연결] → 시스템 설치 창, 0.8.x 도우미 → [업데이트] → 「업데이트」를 확인한다.

## 보여 주며 묻기 0.4.24(31)

- 원장 요청(2026-12-13): 카메라를 켜고 전자기기·물건을 보여 주며 사용법을 물으면, 코디가 실시간으로 찾아 알려 준다.
- 입력창 ＋ → **보여주며 묻기**를 누르면 코디 화면 안(입력창 위)에 뒷카메라 화면이 켜진다(WebView `getUserMedia`, `codi_show_ask.js`). 켜 둔 채 적거나 마이크·전화 버튼으로 말하면, 보낼 때마다 지금 장면 한 장이 일반 사진 첨부와 같은 길(크기 맞춤·최근 사진 보관 규칙)로 질문과 함께 간다. 무엇인지 알아보고 웹 검색으로 공식 설명서를 찾을지는 모델이 정한다.
- 이를 위해 `android.permission.CAMERA`와 `android.hardware.camera`(required=false)를 넣었다. 처음 누를 때 안드로이드 카메라 권한 창이 한 번 뜬다(Capacitor `BridgeWebChromeClient`가 요청). 이 권한이 생기면 기존 「사진 찍기」도 첫 사용 때 같은 권한을 묻는다.
- 다른 앱으로 가거나 화면을 떠나면 카메라는 꺼진다. 다시 켜는 것은 사람이 누른다.
- 검증: `npm test`(`test/camera.test.mjs`), `node --test src/test/js/codi_show_ask.test.js`, `e2e/unified-assistant/codi-show-ask.spec.js`(가짜 카메라). 실기기: 처음 누를 때 권한 창 → 허용 → 화면 → 「이거 어떻게 써?」 → 답에 모델명·짧은 단계·출처.

## 떠 있는 코디를 접어 두기 0.4.23(30)

- 폴드6 실기기(2026-12-13): 코디 도우미가 카카오톡을 조작하는 동안 코디 통화의 큰 카드(「화면 보여주기」·「끝내기」)와 도우미의 작은 동그라미 코디가 함께 떠서 목록 오른쪽 위를 가렸다.
- 이제 코디 자신의 떠 있는 코디는 처음에 **오른쪽 가장자리(화면 높이 55% 지점)에 작은 얼굴 하나(44dp)만** 접혀 있다. 얼굴을 누르면 펼쳐져 「코디 열기」·「화면 보여주기」·「끝내기」가 보이고, 다시 누르면 접힌다. 끌면 옮긴다(`CodiCall.expandedAfterTap`·`edgeY`).
- 코디 자신의 떠 있는 코디가 뜨는 휴대폰(「다른 앱 위에 표시」 허용)에서는 도우미에게 띄우라고 하지 않고, 남아 있을 수 있는 도우미의 동그라미는 거둔다(`codi_voice_talk.js` `bubbleStep` → `hide`). 그래서 한 번에 하나만 보인다.
- 검증: `./gradlew :app:testDebugUnitTest`(`CodiCallTest.givenFoldedBubble_*`, `givenScreenHeight_*`), `node --test src/test/js/codi_voice_talk.test.js`. 실기기에서 통화 → 카카오톡 → 얼굴만 가장자리에 보이는지, 얼굴 누르면 카드가 펼쳐지는지 녹화한다.

## 화면 열기 실패 안내 0.4.22(29)

코디 카드 「열기」 등으로 연 F2R 화면이 실패하면(네트워크 오류, 빈 본문·HTML 아닌 오류 응답) 안드로이드 기본 「웹페이지를 사용할 수 없음」 대신 앱 안 안내(`www/load-error.html`)가 열린다. 「다시 시도」는 실패한 F2R 주소만 다시 열고, 「코디로 돌아가기」와 안드로이드 뒤로 가기는 코디 대화(`/codi`)로 간다. 502·503·504는 기존 연결 안내(`offline.html`), 서버가 준 HTML 오류 화면은 그대로 보인다. 0.4.21(28)은 다른 작업(도우미 업데이트 카드)이 쓰므로 이 변경은 0.4.22(29)다.

검수: 폴드6에서 코디에 「재원생 가입 승인 어디서 해?」라고 묻고 카드 「열기」 → 권한이 없으면 서버의 한국어 안내(「코디로 돌아가기」), 비행기 모드에서 「열기」 → 앱 안내 → 뒤로 가기로 코디 대화.

## 도우미 업데이트 카드 0.4.21(28)

- 원장 2026-12-13: 설치된 「코디 도우미」(`kr.co.feel2real.codi.helper`)가 최신보다 낮으면 코디가 「도우미 새 버전이 있어요 (현재 0.8.8 → 0.8.10)」 카드를 띄운다. [업데이트] 한 번 → 코디가 APK를 받아 시스템 설치 창을 연다. 사람은 「업데이트」만 누른다(안드로이드 규칙). 같은 서명이라 연결은 그대로이고, 설치가 끝나면 카드가 사라진다.
- `CodiHelper.status()`에 `helperVersionName`·`helperVersionCode`(PackageManager, `<queries>`에 도우미 패키지 있음)를 더했다. 최신 판은 서버 `GET /api/codi/phone`의 `helperLatest`(서버 설정, 도우미 릴리스 뒤 올림 — `docs/codi/CODI_PHONE_PORTAL_r1.md` §6-4 5번).
- `CodiHelper.updateHelper()` → `{installed}`: (0.4.25부터 F2R 홈페이지 `/download/codi-helper.apk`에서 받음, 위 절) 고정 주소 `https://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk`에서만 받고, 넘겨주기는 github.com 도우미 릴리스 경로와 GitHub 릴리스 파일 저장소(`objects.githubusercontent.com`·`release-assets.githubusercontent.com`)만 따라간다(`HelperLink.updateHop`). 받은 뒤 패키지 이름·서명 지문을 첫 설치와 똑같이 대조하고 PackageInstaller 세션으로 연다. 출처 허용이 꺼져 있으면 `needs_source_permission` → 화면이 「이 출처 허용」을 열고 돌아오면 한 번 더 받는다. 예전 APK는 `updateHelper`가 없어 카드가 뜨지 않는다.
- 대화 화면에는 하루 한 번만(「나중에」도 하루), 「내 폰 연결」 화면에는 낮은 동안 늘 보인다(`codi_helper_update.js`).
- 검증: `./gradlew :app:testDebugUnitTest`(`HelperLinkTest.givenUpdateAddress_*`, `givenRedirectHops_*`, `givenRedirectLocation_*`), `node --test src/test/js/codi_helper_update.test.js`. 실기기에서 0.8.8 도우미 → 카드 → [업데이트] → 「업데이트」 → 카드 사라짐·「연결됨」 유지를 확인한다.

## 받아쓰기 정확도 0.4.20(27)

- 폴드6 실기기(2026-12-12): 「퍼플렉시티와 연결이 되었다. 퍼플렉시티가 비서방에 글을 올리고 있다. 자네가 비서방에 가서 전체에게 알려 다오」가 「풀 플렉시티와 연결이 되었다 티가 비서방에 글을 올리고 있다 자네가 비서방에 가서 전에게 알려 다오」로 들어갔다. ① 인식기가 쉼에서 끝나고 다시 듣기까지 사이의 말이 빠졌고, ② 휴대폰 인식기는 이름(퍼플렉시티 등)을 잘 못 알아들었다.
- 이제 Android 13+에서 코디 앱이 받아쓰기 한 번(마이크 탭~끝)을 직접 녹음하고(`DictationRecorder`, 16kHz·모노, 메모리에만 최대 3분), 같은 소리를 파이프로 인식기에 넣는다(`RecognizerIntent.EXTRA_AUDIO_SOURCE`). 인식기가 다시 시작하는 틈의 소리(최대 1.5초)는 다음 인식기에 먼저 넣는다. 화면의 실시간 글은 지금처럼 인식기가 바로 보여 준다.
- 받아쓰기를 마치면(마이크 다시 누름 또는 ↑) 웹이 `SpeechRecognition.takeRecording()`으로 녹음(WAV)을 한 번 꺼내 `POST /api/codi/dictation`에 보내고, 서버가 OpenAI 받아쓰기 모델(기본 `gpt-transcribe`)에 코디 용어·비서 이름 힌트와 함께 다시 받아쓴다. 입력창이 받아쓰기가 남긴 그대로일 때만 그 부분을 서버 글로 바꾼다(사용자가 고쳤으면 그대로 둔다). ↑로 보낼 때는 서버 글을 최대 8초 기다렸다 보내고, 늦으면 실시간 글을 보낸다. 삐 소리·화면 튐·키보드는 지금과 같다.
- 인식기가 파이프를 읽지 않고 자기 마이크를 여는 휴대폰: 코디 녹음이 막히거나(`isClientSilenced`), 인식기가 「말 없음」인데 코디 녹음에는 말소리가 있으면 그 앱 실행 동안 녹음을 끄고 예전처럼 인식기만 쓴다(그때는 서버 다듬기 없음). 앱을 떠나면 녹음은 버린다.
- 플러그인(패치): `start({record:true})`, `takeRecording()` → `{audio: base64 WAV, mime}` 또는 `{}`, `available().recording`. 예전 APK는 `record`를 무시하고 `takeRecording`이 없어 실시간 글만 쓴다.
- 검증: `./gradlew :app:testDebugUnitTest`(`DictationAudioTest` — WAV 머리, 3분 제한, 재시작 틈 소리, 인식기 못 들음 판정). 실기기에서 위 문장을 말해 실시간 글 → 마친 뒤 서버 글로 바뀌는지, 쉼 뒤 첫 말이 빠지지 않는지, 받아쓰기 중 고친 글은 그대로인지 확인한다.

## 통화 중 다른 앱에서 도우미의 떠 있는 코디 0.4.19(26)

- 원장 2026-12-12: 코디와 전화(음성 대화) 중 다른 앱으로 가면 「코디 도우미」가 떠 있는 코디를 띄우고, 통화가 끝나면 거둔다. 코디로 돌아오면 도우미가 스스로 숨긴다.
- `CodiHelper.showBubble({reason:'call'})`·`hideBubble()`: 도우미의 ContentProvider(`content://kr.co.feel2real.codi.helper.bubble`)에 `call("SHOW_CODI_BUBBLE"|"HIDE_CODI_BUBBLE", reason=call)`(woori73/codi-helper #7). 결과 Bundle `result=ok|error`, `error=untrusted_caller|bad_request|accessibility_off|not_ready`를 `{sent, error}`로 돌려준다. 주소의 주인이 도우미 포크가 아니거나(서명 지문이 빌드에 있으면 그것도 대조) provider 가 없으면(도우미 없음·오래됨) `{sent:false}`로 아무 일도 하지 않는다.
- 코디 자신의 떠 있는 코디(「다른 앱 위에 표시」 허용)가 이미 뜨면 도우미에게는 부탁하지 않는다(두 개가 겹치지 않게).
- 검증: `./gradlew :app:testDebugUnitTest`(`HelperLinkTest.givenReasonsFromPage_*`, `givenProviderOwner_*`, `givenHelperProviderContract_*`, `givenHelperAnswers_*`).

## 비서 설치·초대 실기기 보정 0.4.18(25)

- 폴드6 실기기(2026-12-12): 메뉴에서 퍼플렉시티를 누르면 Play가 검색 모양 화면(검색창에 패키지 이름, 위에 광고 앱)으로 열리고 아무것도 설치되지 않았다. 원인은 서버의 코디 도우미 작업이 모델에게 「Play에서 그 앱을 열라」고 맡겨, 모델이 Play를 직접 열어 패키지 이름으로 검색한 것(휴대폰 손에는 주소를 여는 명령이 없다). 광고가 위에 뜬 화면에서 승인 대기로 멈췄고, 그 결과는 서버 기록에만 남았다(운영 로그 `status=FAILED`, `status=NEEDS_APPROVAL`).
- 이제 `CodiAssistants.openStore`가 Play 앱(`com.android.vending`)에 상세 주소를 바로 넘기고(`setPackage`, 없으면 웹 Play), 서버는 모델 없이 그 상세 화면을 기다려 그 앱 이름 아래 무료 「설치」 하나만 누른다. 광고 줄의 「설치」는 코드로 막는다(`PhoneSafety.installButton`·`sponsoredInstall`). 설치가 끝나면 코디로 돌아와 비서방 초대가 이어진다.
- 초대 뒤 그 앱의 첫 화면(구독 권유·기본 비서 고르기)이 지시문을 지우면, 코디 도우미가 닫기·나중에만 눌러 넘기고(구독·결제·기본 비서 바꾸기는 누르지 않음) 입력칸에 지시문을 넣어 보내기까지 누른다. 도우미가 없으면 지시문은 복사돼 있고, 코디로 돌아오면 [다시 보내기]가 보인다.
- 퍼플렉시티 앱은 비서방 링크를 읽기만 하고 글을 쓰지 못한다(링크 화면 폼을 보낼 수 없음). 목록 `join`을 `READ`로 바꾸고, 돌아오면 [답 가져오기]로 그 답을 붙여 넣어 비서방에 「퍼플렉시티 · 코디 전달」로 옮긴다.
- 검증: `./gradlew :app:testDebugUnitTest`(`AssistantInviteTest.givenKnownAssistant_whenStoreTargets_*`).

## 받아쓰기 알림음 끄기·끊김 줄이기 0.4.17(24)

- 받아쓰기(입력창 마이크)를 누르면 「삐」 소리가 나고, 쉼·긴 침묵·인식기 오류로 다시 시작할 때마다 또 났다. 웹이 연속 받아쓰기에 `quiet:true`를 보내면 음성 플러그인이 받아쓰기 동안 `SpeechRecognition.sessionAudio`(앱의 `SpeechEarcons`)로 미디어·시스템·알림 소리 줄기를 음소거하고, 세션이 끝나고 1.5초 뒤(다음 세션이 바로 시작하면 계속 유지) 코디가 끈 줄기만 되돌린다. 사용자가 원래 꺼 둔 줄기와 벨소리 모드(진동·무음)는 바꾸지 않는다. 화면이 없어지면(onDestroy) 바로 되돌린다.
- 인식기 바쁨(8)·클라이언트(5)·서비스 끊김(11) 오류는 그 인식기를 버리고 다음 시작에 새로 만든다. 이미 받아쓴 구간이 있으면 실패가 아니라 세션 끝으로 돌려 웹이 조용히 다시 듣는다.
- 웹(배포만으로 적용): 들리는 말이 입력창에 바로 들어가고, 받아쓰는 동안 키보드를 띄우지 않으며(화면 튐 원인), ↑ 한 번으로 받아쓰기를 멈추고 보낸다.
- 검증: `./gradlew :app:testDebugUnitTest`(`SpeechEarconsTest`), 실기기에서 마이크 탭·쉼·재시작 때 소리가 나지 않는지, 받아쓰기 뒤 음악·알림 소리가 원래대로인지 확인한다.

## 사이드 메뉴 권장 비서 0.4.15(22)

- 메뉴의 「비서방」 아래 권장 비서 줄에서 설치 안 된 비서를 누르면 `CodiAssistants.openStore({pkg})`가 그 앱의 Play 스토어 화면(`market://details?id=…`, 없으면 웹 Play)을 연다. 매니페스트 `<queries>`에 적은 비서 앱만 연다.
- 코디 도우미(내 폰 연결)가 연결돼 있으면 서버가 휴대폰 작업으로 무료 「설치」 단추만 누르게 하고, 가격 단추·결제·계정 고르기·비밀번호·로그인 화면 앞에서 멈춘다. 연결이 없으면 사용자가 「설치」 한 번만 누른다.
- 코디로 돌아오면(화면이 다시 보이면) `status({packages})`로 다시 확인해 설치된 비서는 「사용」으로 바뀌고 비서방 초대가 자동으로 이어진다.
- 검증: `./gradlew :app:testDebugUnitTest`(`AssistantInviteTest.givenKnownOrUnknownPackage_whenStoreUri_*`).

## 강제 종료 막기·연결 이유 안내 0.4.14(21)

- 폴드6에서 「코디 도우미 설치」를 누르면 「코디이(가) 계속 중단됨」: `CodiHelperPlugin`이 플러그인 스레드에서 웹뷰 주소(`WebView.getUrl`)를 읽어 예외가 났고, Capacitor는 플러그인 메서드의 예외를 앱 전체 종료로 다시 던진다. 이제 웹뷰는 메인 스레드에서만 읽고(`onUi`), 어떤 실행 오류도 짧은 한국어 안내로 거절한다.
- 「코디 도우미와 연결」: 넘기지 못하면 `{connected:false, reason}`으로 이유(설치 없음·원본 앱·서명 다름·지문 없음·도우미가 받지 않음)를 화면에 준다. 화면은 누른 버튼 바로 밑에 안내하고, 열쇠가 없으면 새로 받아 한 번에 넘기며, 실패하면 주소·열쇠 복사 줄을 앱 안에서도 보인다.
- 코디 통화: 포그라운드 종류를 모두 거절당하면 Android 14+는 `shortService`로 잠깐 띄웠다 내린다(startForeground 없이 멈추면 시스템이 앱을 강제 종료).
- 검증: `./gradlew :app:testDebugUnitTest`(`HelperLinkTest`·`CodiCallTest`), 서버 `node --test src/test/js/codi_phone_setup.test.js`. 실기기: 폴드6에서 도우미 설치·연결 버튼이 앱을 멈추지 않는지.

## 코디 도우미 설치하고 연결 0.4.13(20)

- 대화의 카드나 설정 → 내 폰 연결에서 버튼 하나 → 코디가 도우미 APK를 받아 서명 지문을 대조하고 시스템 설치 창을 띄운다(`CodiHelperPlugin.install`, PackageInstaller 세션, `REQUEST_INSTALL_PACKAGES`). 처음 한 번은 「이 출처 허용」 화면을 연다.
- 설치 뒤 자동으로 도우미 연결 화면 → 접근성 화면(도우미 줄 강조). 도우미 0.8.5+는 접근성을 켜면 `codi://phone`으로 코디에 돌아온다. 꺼진 채 돌아오면 「제한된 설정 허용」 안내 + 앱 정보 버튼.
- 순서 규칙: `src/main/resources/static/js/codi_phone_setup.js`(서버 저장소). 근거·탭 수: `docs/codi/CODI_PHONE_PORTAL_r1.md` 5-1.
- 검증: `./gradlew :app:testDebugUnitTest`(`HelperLinkTest`), 서버 `node --test src/test/js/codi_phone_setup.test.js`. 실기기: 폴드6에서 도우미를 지운 뒤 대화에 「카톡 열어 줘」 → 카드 → 끝까지 누른 횟수를 센다.

## 뒤로 가기 0.4.12(19)

- 안드로이드 뒤로 가기는 먼저 앱 안의 앞 화면으로 돌아간다(예: 코디 카드 「열기」 → 승인함 → 학원 관리 홈에서 뒤로 가기 → 코디 대화). 앞 화면이 없을 때만 앱을 뒤로 보낸다(종료하지 않아 다시 열면 하던 대화 그대로).
- 구현: `MainActivity`의 `OnBackPressedCallback` → `BackNavigation.onBack(webView.canGoBack())`. 검증: `npm test`(`test/back.test.mjs`), `./gradlew :app:testDebugUnitTest`(`BackNavigationTest`).

받아쓰기(업무 마이크)는 Android 13+에서 한 번 누르면 한 세션으로 쉼을 지나 계속 듣는다(segmented session, 5초 침묵·3분 상한). 인식기가 이 세션을 무시하고 짧은 쉼에서 확정 한 번으로 끝내거나 세션을 일찍 닫으면, 패치된 플러그인이 그 말을 구간(`segmentResults`)으로 보내고 같은 인식기로 바로 다시 듣는다(같은 `start` 호출 유지, `finish`·3분 상한·취소 때만 끝남). 페이지(`codi_voice_input.js`)는 휴대폰 안 인식기가 연속 세션을 거부하거나 쉼에서 끝내면 표준 인식기로 연속 세션을 다시 연다. 다시 듣기 때 인식기 시작음이 나는지는 휴대폰 인식 서비스에 따라 다르다.

## 다른 앱에서도 이어지는 코디 통화 0.4.11(18)

원장 결정(2026-12-11): 전화 버튼으로 켠 음성 대화는 다른 앱(예: Claude 앱)으로 넘어가도 끊기지 않는다. 코디가 계속 듣고, 보내고, 소리로 답하며, 대화 글은 평소처럼 코디 대화에 남는다.

- **어떻게**: 대화 루프는 지금처럼 웹 화면(`codi_voice_talk.js`) 한 곳에서만 돈다. 앱은 통화 중에만 `CodiCallService`(포그라운드 서비스, 종류 `microphone|mediaPlayback`)와 「코디 통화 중」 알림(「끝내기」)을 띄운다. Android 11+는 다른 앱 위에서 마이크를 쓰려면 이 서비스가 앱이 보일 때 시작돼 있어야 한다(Android 14 `FOREGROUND_SERVICE_MICROPHONE`). 웹뷰는 `CodiWebView`(Capacitor 기본 레이아웃 `capacitor_bridge_layout_main`을 같은 이름으로 덮음)가 통화 중에는 페이지에 「보임」으로 알려 `visibilitychange`로 멈추지 않고 타이머·소리 제한도 받지 않는다. 받아쓰기 플러그인은 통화 중 앱 pause 때 인식을 취소하지 않는다(`SpeechRecognition.keepListeningInBackground`, `patches/`). 통화가 끝나면 실제 보임 상태를 다시 알려 예전처럼 세션을 내린다.
- **떠 있는 코디**: 처음 통화 때 한 번 설명하고 「다른 앱 위에 표시」 설정을 연다(켠 뒤 돌아와 전화 버튼을 다시 누름). 거절해도 통화는 알림으로 이어진다. 코디 앱이 화면에 없을 때만 보인다. 얼굴을 누르면 코디로 돌아가고(끌면 옮김), 「끝내기」는 통화를 끝내고, 「화면 보여주기」는 지금 화면을 **한 장만** 가져와 입력창 첨부로 붙인다(다음에 말하는 턴과 함께 전송, 「화면 1장을 코디에게 보냈어요」 안내). 처음 누를 때 Android 화면 공유 동의창이 뜨며(통화마다 한 번), 그 뒤에는 누를 때만 잠깐 표면을 붙여 한 장을 받고 바로 뗀다(계속 찍지 않음). 통화가 끝나거나 사용자가 상태 표시줄에서 공유를 끝내면 놓는다. 접근성 서비스는 쓰지 않는다.
- **끝내기**: 앱의 전화 버튼, 알림의 「끝내기」, 떠 있는 코디의 「끝내기」, 최근 앱에서 코디 지우기 중 어느 것이든 알림·떠 있는 코디·화면 공유·마이크를 모두 거둔다.
- **휴대폰이 묻는 것**: 알림 허용(Android 13+, 처음 통화 때 한 번), 마이크(이미 허용했으면 묻지 않음), 「다른 앱 위에 표시」(설정 화면, 선택), 화면 공유 동의(「화면 보여주기」를 통화 중 처음 누를 때).
- **검증**: `node --test src/test/js/codi_voice_talk.test.js src/test/js/codi_chat.test.js`, `./gradlew :app:testDebugUnitTest`(`CodiCallTest`). 실기기(폴드): 통화 → Claude 앱으로 전환 → 말하기 → 답 소리·코디 대화 기록, 알림 「끝내기」, 떠 있는 코디 누르기·끝내기·화면 보여주기를 녹화한다.
