# 새 개발자 안내 (1쪽, r1 · 2026-12-10)

F2R은 지금까지 대표 1명이 여러 AI 개발 세션을 지휘해 만들었다. 새 개발자도 같은 방식으로 일한다: 사람은 방향·검토·승인을 맡고, AI 세션이 코드를 쓴다.

## 1. 첫날 읽는 순서
1. [operating-principles/MASTER_OPERATING_PRINCIPLES.md](operating-principles/MASTER_OPERATING_PRINCIPLES.md) — 운영 원칙(최우선)
2. [codi/CODI_REBUILD_r1.md](codi/CODI_REBUILD_r1.md) · [codi/CODI_REAL_USE_r1.md](codi/CODI_REAL_USE_r1.md) — 코디가 무엇이고 어떻게 검증하는가
3. [codi/BUSINESS_MODEL_STAGES_r1.md](codi/BUSINESS_MODEL_STAGES_r1.md) — 사업 단계, 맞춤 코디(4-4)
4. [BUILDIT_PHILOSOPHY.md](BUILDIT_PHILOSOPHY.md) · [INDEX.md](INDEX.md) — 작업별로 읽을 문서
5. [WORKFLOW.md](WORKFLOW.md) — 로컬 실행·PR·배포·마이그레이션 번호(§4)

## 2. 맡는 영역
| 역할 | 코드 위치 | 먼저 볼 문서 |
|---|---|---|
| 모바일 | `mobile/codi/` (Capacitor + Android 접근성 서비스) | [mobile/codi/README.md](../mobile/codi/README.md) |
| 서버·플랫폼 | `src/main/java` (Spring Boot, Thymeleaf), `db/migration` | [API.md](API.md) · [DOMAIN.md](DOMAIN.md) |
| 운영·품질 | 실사용 오류 수집, 학원 도입 지원 | [codi/CODI_REAL_USE_r1.md](codi/CODI_REAL_USE_r1.md) |

## 3. 실행
- 로컬: `./scripts/run-local.sh` (로컬 MySQL 자동 생성, `local` 프로필). Windows는 [LOCAL_SETUP_WINDOWS.md](LOCAL_SETUP_WINDOWS.md).
- Claude 연동은 기본 OFF다(`anthropic.enabled: false`). 키는 저장소에 넣지 않는다.

## 4. 꼭 지킬 규칙
- `main`에 직접 push 금지. 브랜치 → PR → 대표 승인 후 병합.
- 코드·스키마·문서를 같이 고친다(V 파일 + Entity + DOMAIN.md, endpoint + API.md).
- 적용된 마이그레이션 파일은 고치지 않는다. 번호는 순서대로, 중복 금지.
- 비밀번호·키·토큰·계좌·카드 번호를 대화·저장소·PR에 넣지 않는다. 키는 서버 환경변수·Parameter Store·GitHub Secrets에만 둔다.
- 학생 실명·연락처·성적은 외부 비서 앱이나 학습하는 무료 AI에 보내지 않는다. 시험은 가명으로.
- 공개 문서에는 다른 회사·제품 이름을 쓰지 않는다(A/B로 표시).
- 모든 Claude 호출에 Prompt Caching을 적용한다. 테스트는 given/when/then.
- 결제·송금·삭제·가입·본인 인증 같은 되돌릴 수 없는 마지막 버튼은 사람이 누른다.
- 완료 기준은 실제 사용에서 된 것이다. 시험 통과만으로 「완료」라 하지 않는다.
- PR 형식: [CONTRIBUTING.md](CONTRIBUTING.md) (목표/범위/검증/향후/관련).
