# 디자인 플러그인 설치 지시서 r1 — Claude 세션용

- 작성: 차원연산4 · 2026-12-03 · 원장 지시 「frontend-design과 Design을 설치하도록 클로드세션에게 지시서 작성」
- 목적: 홈페이지를 「F2R 코디」 느낌으로 바꾸는 작업 전에, 그 작업을 할 Claude Code 세션에 디자인 플러그인 두 개를 설치한다.
- 기준 디자인: F2R 코디 디자인 시스템(Claude 디자인 시스템 artifact, 원장 계정 비공개) — 밤 학원 테마, 컴포넌트 4개(상태창·코디 말풍선·휴대폰 카드·버튼).

## 1. 설치할 플러그인

| 플러그인 | 출처(마켓플레이스) | 하는 일 |
|---|---|---|
| `frontend-design` | `anthropics/claude-plugins-official` | 화면 코드를 만들 때 흔한 「AI 티」(보라 그라데이션, 똑같은 카드 줄)를 피하고 분명한 디자인 방향을 잡게 하는 스킬 |
| `design` | `anthropics/knowledge-work-plugins` | 디자인 검토·디자인 시스템 정리 같은 디자인 업무 스킬 묶음 |

둘 다 Anthropic 공식 디렉터리에 있는 플러그인이다. 다른 곳(개인 저장소, 이름만 비슷한 마켓플레이스)에서 받지 않는다.

## 2. 설치 순서 (Claude Code 터미널·데스크톱·웹 세션)

> 아래 명령은 Claude Code의 `/plugin` 명령 형식이다. 이름이 바뀌었을 수 있으니 **실행 전에 `/plugin`을 열어 Discover 목록에서 이름을 먼저 확인**한다. 목록 이름이 다르면 목록 이름을 따른다.

1. 공식 마켓플레이스 추가

   ```
   /plugin marketplace add anthropics/claude-plugins-official
   ```

2. frontend-design 설치

   ```
   /plugin install frontend-design@claude-plugins-official
   ```

3. 지식업무 마켓플레이스 추가

   ```
   /plugin marketplace add anthropics/knowledge-work-plugins
   ```

4. design 설치

   ```
   /plugin install design@knowledge-work-plugins
   ```

5. 세션을 다시 시작하거나 `/plugin`에서 두 플러그인이 「Installed / Enabled」인지 확인한다.

### 명령이 안 될 때

- `/plugin`이 없다고 나오면: Claude Code 버전이 오래된 것이다. 업데이트 후 다시 한다.
- 클라우드 세션에서 마켓플레이스 추가가 네트워크로 막히면: 원장에게 「claude.ai 설정 → 플러그인(디렉터리)」에서 두 플러그인을 켜 달라고 요청한다. Claude 앱 대화에 뜨는 플러그인 설치 카드로 켜도 된다.
- 설치 중 권한·토큰·비밀번호를 묻는 화면이 나오면 멈추고 원장에게 보고한다. 비밀값을 대화에 적지 않는다.

## 3. 설치 확인 (완료 기준)

- [ ] `/plugin` 목록에 `frontend-design`, `design` 두 개가 켜져 있다.
- [ ] 스킬 목록에 frontend-design 스킬과 design 묶음의 스킬이 보인다.
- [ ] 실패한 단계가 있으면 그 단계 번호와 화면에 나온 메시지를 그대로 보고한다.

## 4. 설치 뒤 할 일 (이번 지시 범위 밖 — 원장 지시 후 진행)

1. F2R 코디 디자인 시스템을 읽고 그 토큰(색·글꼴·간격)을 그대로 쓴다. 플러그인이 다른 색·글꼴을 제안해도 디자인 시스템이 우선이다.
2. 홈페이지 시안 2~3개 → 원장이 하나 고름 → `f2r_home.css`·Thymeleaf에 반영 → 320px 휴대폰과 데스크톱에서 확인.
3. 지켜야 할 것:
   - 홈페이지 숫자는 실제 기록만. 카드 8번의 350,000원과 각주 「「예시」 표시가 없는 숫자는 실제 기록입니다」는 그대로 둔다.
   - 경쟁사 이름, 실제 SaaS 제품 이름·로고를 넣지 않는다.
   - main 직접 push 금지, PR로만. 머지는 원장이 「머지」라고 한 PR만.

## 5. 보고 형식

```
설치 결과: frontend-design [성공/실패], design [성공/실패]
확인 방법: /plugin 목록 캡처 또는 목록 문구
실패 시: 단계 번호 · 메시지 원문
```
