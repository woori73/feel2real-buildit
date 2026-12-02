# F2R 코디 앱 → Claude 앱 열기·설치 + 커넥터 연결 안내 (Codex 작업 지시서 r1)

> 원장 질문 2026-12-02: 「F2R 다운을 받으면 클로드가 바로 실행되지 않나?」 → 차원연산4 설명(F2R 앱 안 AI는 F2R이 API 비용을 내야 하고 지금은 꺼져 있음, Claude 앱 + 커넥터는 학원 구독) → 원장 결정 「1번으로」: **F2R 앱이 Claude 앱을 대신 열어 주고 연결을 안내**한다. 앱 안 AI 채팅(API)은 켜지 않는다.
> 배경: 한국 사용자는 Claude를 잘 모른다(원장 추정 ChatGPT 1,200만 · Gemini 900만 · Claude 300만). 첫 연결이 가입 장벽이므로 **3분 안에 끝나는 안내**가 핵심이다.
> 작성: 차원연산4. 구현: Codex. 작업 순서: 학생 초대·장부 FIX 다음(앱 빌드가 필요해 서버 PR과 분리).

## 1. 완료 기준
1. F2R 코디 앱(`mobile/codi`, Capacitor WebView)을 열면 첫 화면에 **「F2R 코디 시작」** 큰 버튼이 있다.
2. 누르면 다음 순서로 동작한다.
   - Claude 앱이 **설치돼 있으면 Claude 앱을 연다.**
   - **없으면 스토어 설치 화면**을 연다. Android는 Play 스토어 `com.anthropic.claude`, iOS는 App Store의 Claude 앱이다.
3. Claude 앱으로 넘어가기 직전에 **연결 안내 카드**를 보여 준다. 그림 3장 이하이고 전체 3분 이내다.
   - ① Claude 앱 설정 → 커넥터 → 맞춤 커넥터 추가
   - ② 주소 붙여넣기: **「주소 복사」** 버튼으로 `https://feel2real.co.kr/mcp`를 클립보드에 넣어 둔다.
   - ③ F2R 계정으로 로그인·동의 → 대화에서 「오늘 출석 확인해 줘」로 시험
4. 이미 연결한 원장이면(서버가 MCP 연결 기록을 갖고 있음) 안내 카드 없이 바로 Claude 앱을 연다. 「연결 상태 확인」은 `/mcp/connections`로 이동한다.
5. 앱 안 AI 채팅(서버 Claude API)은 **켜지 않는다.** `anthropic.enabled=false`는 그대로 둔다. 기존 앱 내 업무 화면이 이 플래그로 503을 내는 동작도 바꾸지 않는다.

## 2. 범위
### 2-1. 앱(네이티브)
- 외부 앱 열기:
  - Android: `intent://#Intent;package=com.anthropic.claude;end`를 실행하고, 실패하면 `https://play.google.com/store/apps/details?id=com.anthropic.claude`
  - iOS: Claude 앱 URL scheme을 시도하고, 실패하면 App Store 링크
  - Capacitor `@capacitor/app-launcher`(또는 같은 기능)를 쓰고, 버전을 고정한다.
- WebView `allowNavigation`은 넓히지 않는다. 외부 앱·스토어는 **시스템으로 넘긴다.**
- 클립보드 복사(`@capacitor/clipboard`)를 쓰고, 복사 후 「주소를 복사했습니다」 토스트를 띄운다.
- 앱 버전을 올리고 APK를 서명한다(기존 키·절차 그대로). Android 11+ 패키지 가시성(`<queries>`)에 `com.anthropic.claude`를 추가한다.

### 2-2. 서버 화면(앱이 띄우는 웹)
- 앱 첫 화면(`/codi` 또는 앱 전용 시작 화면)에 「F2R 코디 시작」 버튼과 안내 카드를 둔다.
- 웹 브라우저(앱이 아닌 경우)에서는 같은 버튼이 Claude 다운로드 페이지와 연결 안내로 간다.
- 연결 여부 API: 로그인 사용자의 활성 MCP 연결이 있는지만 true/false로 돌려준다(`/api/mcp/connections` 재사용 가능). 토큰·범위 상세는 돌려주지 않는다.
- 문구는 F2R 코디가 주인공이다(원장 지적: 정체성). 「Claude」는 「연결할 앱」으로만 쓴다. 예: 「F2R 코디는 Claude 앱 안에서 일합니다」

### 2-3. 그림 안내
- 안내 그림은 F2R이 직접 캡처한 Claude 앱 설정 화면을 쓴다. 학생·원장 실명은 가린다. 다른 회사 홍보 이미지를 그대로 쓰지 않는다.
- Claude 앱 화면이 바뀌면 그림만 교체할 수 있게 정적 파일로 둔다.

## 3. 범위 밖
- 앱 안 AI 채팅 켜기(API 구매 후 별도 결정)
- ChatGPT 연결(별도 시험 후 결정)
- 커넥터 자동 추가(Claude가 외부 앱의 커넥터 자동 등록을 허용하지 않음, 사용자가 한 번 직접 추가)

## 4. 테스트
- 앱 단위(JS): Claude 설치·미설치 분기, 실패 시 스토어 fallback, 복사 버튼
- 서버: 연결 여부 API — 연결 있음 true, 없음 false, 비로그인 401, 응답에 토큰·범위 없음
- 실기기(폴드6): 미설치 → Play 스토어, 설치 → Claude 앱 열림, 주소 붙여넣기까지 녹화. 연결 후 앱 재실행 시 안내 카드 생략
- 기존 앱 테스트(음성 입력·출결 등)가 깨지지 않을 것

## 5. 문서
- `docs/codi/M1_APP_BUILD_SPEC_r1.md` 또는 앱 README에 외부 앱 열기와 버전 기록
- `docs/API.md`(연결 여부 API), `docs/FLOWS.md`(앱 → Claude 앱 → 커넥터 → 첫 업무)
