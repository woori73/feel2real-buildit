# 코디 전환 — 클로드 네이티브 UI + F2R MCP 도구 r1

2026-12-01 · 차원연산4 · **원장 승인("제안한 방법으로 승인")**. AWS/백엔드·sLLM 세션 공유용.

## 결정 (원장)
- **기능마다 커스텀 UI 제작·수정은 끝이 없어 출시 불가 → 전면 중단.**
- **클로드 네이티브 UI**(검증된 첨부·음성·상태 보존) + **F2R 백엔드 도구(MCP)**로 실험하며 개선. "처음부터 새로 만들어 고치면 끝이 없다."
- **코디 브랜드는 범용 셸에 입히는 스킨**(출시/피칭 시 1회) — **영구 소멸 아님.**

## 현재 인프라 (코드 확인됨)
- `feel2real-unified` MCP: **`POST https://feel2real.co.kr/mcp`** + OAuth(`/.well-known/oauth-protected-resource/mcp`, `/mcp/oauth/{register,token,revoke}`), 도구 21개. → 클로드 커스텀 커넥터로 연결 가능한 구조.
- **⚠️ 단, 운영 `APP_MCP_ALLOWED_SCOPES`는 제작소 협업 범위만 외부 개방**: `studio:read studio:propose originals:read offline_access academy-move:write student-roster:read easy-collect:write`. → **출결·안내문·채점·수납은 외부 연결에서 제외**(의도적 보안). `/ai-agent-studio`·`/api/studio/**`는 **ADMIN/modu 전용**.

## 백엔드 작업 (AWS/백엔드 담당) — **스테이징·시험학원 우선, 운영 신중**
1. **MCP 허용 scope 확장**: `APP_MCP_ALLOWED_SCOPES`에 **`coord:draft`(출결·수납·학생부/채점)·`parent-notice:draft`(안내문)** 추가(필요 scope는 MCP instructions 기준 재확인). → 동의 화면·tools/list에 학원 업무 도구가 뜨게.
2. **원장(TUTOR) 계정** 자기 **학원 범위**로 해당 도구 OAuth 동의·사용 허용. (현재 Studio 경로는 ADMIN/modu 전용 → 학원 업무 도구는 **owner 스코프**로 개방; 다른 학원 데이터 차단 유지.)
3. **보안 유지(필수)**: 각 도구 **draft→동의→confirm** 그대로, **학원 범위 스코프**, rate limit(사용자당 60/분·동시 8), 읽기전용/rollback. **운영 전면 개방은 별도 보안 승인** 후.
4. **먼저 codi-staging MCP + `codi-env-pilot` 시험학원**으로 열어 실험 → 검증되면 운영 검토.

## 원장 연결 절차 (scope 확장 후)
claude.ai → **설정 → 커넥터 → 커스텀 커넥터 추가** → MCP URL(스테이징 먼저) → **OAuth 로그인(F2R 계정)** → 동의(출결·채점·장부) → **클로드 네이티브 UI에서 말·사진으로 학원 업무 전부.** 커스텀 앱 불필요.

## 중단 (커스텀 UI 작업 전면)
- **채점 r3·r4(학생지연·사진유지), 문제제작 UI, 코디 웹뷰 손보기 — 전부 중단.**
- **보존·재활용**: F2R 백엔드 도구(이미 있음), `CodiWorkAgent`의 **서버 승인 게이트·동명이인·멱등** 로직은 자산. (MCP 도구가 외부 경로, CodiWorkAgent가 자체 앱 경로 — 둘 다 같은 백엔드 재사용.)

## 피칭 브랜드
- 피칭/출시 시 **범용 채팅 셸에 코디 스킨 1회**(마스코트·색·이름). 기능마다 UI 아님.

## 담당
- 백엔드 scope·보안·OAuth: **AWS/백엔드 세션**. 기획·조율·검수: 차원연산4. **보안 개방 승인**: 원장.
