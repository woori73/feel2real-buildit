# 코디 전화 버튼 진단 (Fold6, 2026-12-09 원장 실기: 시연 APK에서 전화 버튼 동작 안 함)

12/14 촬영 전 1순위. 이 PC에는 adb·Fold6 연결이 없어, 아래 순서로 원장 PC(또는 기기가 연결된 PC)에서 재현하고 표를 채운다.

## 준비

1. Fold6 개발자 옵션 → USB 디버깅 켜기 → PC에 연결 → `adb devices`에 기기가 보이는지 확인.
2. 시연 APK(debug 빌드라 WebView 디버깅 가능)를 연다. PC Chrome에서 `chrome://inspect` → 코디 WebView → **inspect** → Console 탭.
3. 로그 켜기(PowerShell 창 하나에서 계속 띄워 둔다):

```powershell
adb logcat -c
```

```powershell
adb logcat -v time SpeechRecognizer:V RecognitionService:V GoogleRecognitionService:V MediaFocusControl:V AudioFocus:V AudioService:V MediaPlayer:V TextToSpeech:V Capacitor:V Capacitor/Console:V Capacitor/Plugin:V chromium:I *:S
```

4. 각 경우 직후 포커스 상태를 한 번 찍는다.

```powershell
adb shell dumpsys audio | Select-String -Pattern "focus" -Context 0,6
```

## 재현 세 가지

| 경우 | 순서 | 전화 버튼 반응(화면 문구) | logcat에서 본 것 | 웹 콘솔 | 결과 |
| --- | --- | --- | --- | --- | --- |
| (a) | 앱 새로 실행 → 바로 전화 버튼 | | | | |
| (b) | 아무 답의 「소리로 듣기」 재생 중 → 전화 버튼 | | | | |
| (c) | 「소리로 듣기」가 끝난 뒤 → 전화 버튼 | | | | |

## 원인 후보와 확인 방법

| 후보 | 이렇게 보이면 이 원인 | 이번 수정(#이 PR)으로 바뀌는 점 |
| --- | --- | --- |
| 1. 재생 중인 소리와 받아쓰기가 겹침 | (b)에서만 실패. logcat에 `ERROR_RECOGNIZER_BUSY`(8)·`ERROR_AUDIO`(3)·`ERROR_CLIENT`(5), 또는 받아쓰기가 코디 목소리를 듣고 「짧게 들렸어요」 | 전화 시작 때 재생을 멈추고 소스를 비워 WebView가 오디오 포커스를 놓게 한 뒤 0.4초 기다렸다가 듣기 시작 |
| 2. 재생이 끝나도 포커스가 남음 | (c)에서도 실패. `dumpsys audio` 포커스 목록에 코디(WebView) 항목이 남아 있음 | 멈출 때 `src` 제거·`load()`로 미디어 세션을 끝냄. 기기 목소리(speechSynthesis)도 `cancel()` |
| 3. 조용히 무시되는 조건 | 버튼을 눌러도 아무 문구도 안 나옴. 입력창에 글이 남아 있거나 받아쓰기(마이크 버튼)가 켜진 상태 | 이제 「입력창의 글을 보내거나 지운 뒤…」「받아쓰기를 끝낸 뒤…」 문구를 띄움 |
| 4. 로그인·세션 미확인 | 버튼이 회색(눌리지 않음). 콘솔에 세션 오류 | 변화 없음(원인이면 별도 수정) |
| 5. 마이크 권한·인식기 없음 | 「설정 → 앱 → 코디 → 권한에서 마이크를…」 또는 「음성 인식을 찾지 못했습니다」 | 변화 없음(권한 허용·Google 음성 인식 앱 확인) |
| 6. 네이티브 플러그인 오류 | logcat `Capacitor/Plugin`에 SpeechRecognition 예외 | 변화 없음(로그를 붙여 별도 수정) |

결과 표를 채워 이 문서 아래에 붙이면, 후보 1·2·3이 아닌 경우 원인별로 따로 고친다.
