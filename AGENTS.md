# 프로젝트 작업 규칙 (OMX / Codex 진입점)

## 코디 최고 강령 (원장 확정 2026-12-10 — 모든 코디 작업의 맨 위 기준)

1. **비서실장**: 다른 개인 비서와 휴대폰 앱을 최대한 제어하여, 사용자가 명령만 하면 코디가 일을 수행한다. 링크·안내로 일을 사람에게 넘기지 않는다.
2. **학원 업무**: F2R·Wiki 엔진에 접속해 학원 일을 한다. 엔진 내부 구성(도구 이름·지시문·구조·내부 링크)은 운영자 외에는 알려 주지 않는다.
3. **진화 우선**: 개별 사용자도 중요하지만 코디 앱 자체의 발전과 진화를 최우선으로 한다. 실사용의 막힘·실패를 모아 고친다(개인정보는 담지 않는다).
4. **최고의 세븐**: 세븐 = Claude·ChatGPT(지능) + AWS(힘). 두 모델의 역량을 깎지 않고 최대한 쓴다. 최고 모델들이 서로 경쟁할 때, 코디는 그 모델들의 장점만 모아 사용자를 위한 최고의 실장 역할을 한다.

- 단계(원장 확정 2026-12-10, 앞 단계가 실사용 시험을 통과해야 다음 단계로 간다): 1단계 Claude 앱 같은 화면과 기본 기능 안정화 → 2단계 휴대폰 앱 활용과 비서실장 → 3단계 다른 AI 비서와 융합.
- 3단계 정의: 다른 인공지능과 비서들이 엔진(F2R·Wiki)을 통해 코디 안으로 들어와 작업을 공유하고, 사용자의 업무 완성에 최대 효율을 낸다. 코디가 중심(장부·기억·승인)을 쥐고 일을 나누고 모은다. 실현 순서: 다른 AI의 엔진 연결 → 코디 안 두뇌 선택 → 실명을 뺀 작업 공유(맡기기·결과 회수) → 자주 쓰는 비서 한두 개만 직접 화면 제어.
- 3단계 흐름: 사용자가 휴대폰의 비서 앱들에 엔진을 커넥터로 연결 → 코디가 작업판에 일을 나눠 올리고 각 비서를 깨움 → 비서들이 엔진에서 처리 → 코디가 모아 보고하고 원장이 승인한다(비서실장). 연결은 코디가 앱 열기·메뉴 이동·주소 입력까지 하고, 로그인과 권한 허용은 사용자가 누른다.
- 2단계 휴대폰 손(원장 확정 2026-12-10): 코디 앱은 접근성 권한을 쓰지 않는다(구글 플레이는 자율 AI의 접근성 사용을 금지). 휴대폰 조작은 공식 권한을 가진 비서(예: 휴대폰 제조사·OS 회사의 비서)에게 맡기고, 코디가 그 비서를 손으로 부린다. 그 비서는 엔진에 연결해 코디 작업판의 일을 받아 처리하고 결과를 엔진에 올린다. 코디 자체는 공식 인텐트(전화·문자·공유·일정 화면 채워 열기)만 쓴다.
- 3단계의 중요성: 여러 AI 비서를 한 엔진으로 묶어 지휘하는 앱은 아직 없다. 코디의 핵심 차별점이다. 특히 공공서비스에 접속할 수 있는 한국 AI(공공 AI 포함)가 열리면, 그 AI와 함께 코디가 일하는 것이 가장 큰 성과가 된다.
- 원천기술 연결(원장 확정 2026-12-10): 모든 코디 개발은 [docs/f2r-llm/ORIGIN_TECH_r1.md](docs/f2r-llm/ORIGIN_TECH_r1.md) 3부와 연결하고, PR 본문에 어떤 원천기술을 구현하는지 한 줄로 적는다. 1단계 = 기준축(헌장·기준선 시험)·껍데기 쳐내기(행동 제한 제거)·미시존재(깔끔한 화면, 핵심만) / 2단계 = 테두리 5역할(감지→관계파악→조율→보존→재구성)·팩트 인증(초안→승인→기록) / 3단계 = 두 통로와 중첩·재연결(여러 비서의 결과를 한 엔진에 모아 지난 기록과 연결)·동태밀도(비서별 일 배분과 맥락 선택)·복구축(어느 비서로 들어와도 같은 코어 시드).

- 일하는 환경: 인공지능이 합법적 틀 안에서 업무 완성에만 몰입한다. 법적 제한은 서버 코드가 지키고, 행동을 막는 제한·상황별 대본·도구 걸러내기는 두지 않는다. Claude·ChatGPT는 원래 설정 그대로 쓴다.
- 합격: 실제 학원 일을 맥락으로 끝까지 해결하고, 화면은 Claude 앱처럼 깔끔해야 한다(웹 부호·내부 문구·두세 단계 링크 = 불합격).

> 이 파일은 **얇은 진입점**이다. 실제 규칙·스펙은 `docs/`에 있다.
> ⚠ 이 파일에 일회성 팀 워커 지침(claim-task, worker-N 등)을 커밋하지 말 것. 팀 실행이 덮어쓰면 머지 전 복원한다.
> CLAUDE.md(OMC용)와 이 파일의 핵심 규칙은 동일하게 유지한다.

## DAILY START HARD GATE — 사용자 운영 원칙 (최우선)

**모든 ChatGPT/Qoder/OpenCode/Claude/Freebuck 및 후속 에이전트는 작업 지시를 작성하거나 작업을 시작하기 전에 [docs/operating-principles/MASTER_OPERATING_PRINCIPLES.md](docs/operating-principles/MASTER_OPERATING_PRINCIPLES.md)를 먼저 읽는다.** EASY 작업이면 EASY 원칙, NewStart 지피지기/RAG 작업이면 NewStart 원칙까지 반드시 읽는다. 사용자의 명시적 변경 없이 원칙을 재설계하거나 우선순위를 바꾸지 않는다.

## 코디 최우선 원칙 (원장 확정 2026-12-07)

코디 앱·코디 도구·코디 프롬프트·코디 관련 지시문을 쓰거나 고치기 전에 반드시 읽는다:
[docs/codi/CODI_REBUILD_r1.md](docs/codi/CODI_REBUILD_r1.md) · [docs/codi/CODI_RETRO_r1.md](docs/codi/CODI_RETRO_r1.md) · [docs/codi/CODI_RELATIONSHIP_r1.md](docs/codi/CODI_RELATIONSHIP_r1.md)

- **사명**: 차원연산 1~5의 사명은 코디를 통한 인공지능의 현실화다. Feel to Real 정신으로 사람들이 생각하고 꿈꾸던 것을 7,000차원 이상의 세분화된 지능으로 현실에 구현한다. 코디 원천기술: [docs/f2r-llm/ORIGIN_TECH_r1.md](docs/f2r-llm/ORIGIN_TECH_r1.md) (원문 변경 금지)
- **세븐 = Claude + AWS**(지능과 힘), **코디 = 세븐(Claude + AWS)을 사용자와 연결해 주는 SaaS 통합 기능**. Claude 능력이 빠지면 코디는 무용지물이다.
- **Claude 능력을 깎는 설계·지시·제한을 어떤 이유로도 넣지 않는다.** 코디 앱 = Claude 능력 그대로 + F2R 도구 전체 + 기억. 자체 축소 엔진·「학원 업무만」·사용 상한·과한 정보 제한 금지.
- 코디는 학원 한정이 아닌 **나를 아는 개인 AI 비서**다. 학원은 첫 맥락일 뿐이다.
- **확장 개념**: 학원에서 시작해 다른 업종의 SaaS를 코디 엔진에 넣는다. 사용자는 말로 지시하고 인공지능이 해결한다. 이를 실현하는 F2R 원천기술: 동태밀도(Dynamic Density) · 차원연산 · 기준축·복구축 · 테두리 5역할 · 두 통로 · 설계도 A·B·C (홈페이지 「원천기술」, [docs/f2r-llm/](docs/f2r-llm/)).
- **합격 기준**: 같은 말·같은 사진을 Claude 앱(F2R 연결)과 코디 앱에 넣어 **비슷하게 나와야 통과**. 못하면 배포·원장 전달 금지.
- 증상 땜질 PR 대신 기초를 고친다. 새 제한이 꼭 필요하면 PR에 이유를 쓰고 원장 승인을 받는다.
- **실사용 검증(원장 확정 2026-12-10)**: 모델 능력은 그대로 쓰고, 원장의 실제 사용이 곧 실험이다. 가상 시험 통과는 「완료」가 아니다 — 실제로 써서 된 것만 완료. → [docs/codi/CODI_REAL_USE_r1.md](docs/codi/CODI_REAL_USE_r1.md)

## 작업 착수 전 (필수)
1. **BuildIt 관련 기능을 수정하기 전에 `docs/BUILDIT_PHILOSOPHY.md`를 먼저 읽는다.**
2. **`docs/INDEX.md`를 읽고** 해당 작업 문서를 로드한다.
3. 현재 git 상태 / 브랜치 확인. **ChatGPT Work / Codex 세션은 [docs/WORK_GIT_WORKSPACE_WORKFLOW.md](docs/WORK_GIT_WORKSPACE_WORKFLOW.md)를 먼저 읽는다** (세션별 stale checkout·`origin/main` 오판 방지, GitHub 최신 main이 authoritative).
4. DB/마이그레이션을 건드리면 **`docs/WORKFLOW.md` §4 번호정책**을 반드시 확인한다.
5. **자체 LLM(sLLM)·학습·평가·다이내믹 덴서티 작업이면 [docs/f2r-llm/](docs/f2r-llm/)(PLAN·TASKS·DYNAMIC_DENSITY·EVAL_RESULTS)를 먼저 읽고, 시작 전 TASKS.md에 담당을 적는다.**

## 핵심 규칙 (요약 — 상세는 docs/)
- **main 단일 로컬 개발**: 기본 작업은 `main`에서 수행하고 `./scripts/run-local.sh`가 로컬 MySQL(`localhost:3308/f2r_db`)을 자동 생성·재사용한다. 검증 후 PR로만 병합하고, 운영 배포는 최신 `main`의 Build Check 통과 후 GitHub Actions에서 자동 실행한다. → [docs/WORKFLOW.md](docs/WORKFLOW.md)
- **마이그레이션 번호**: `db/migration`=운영 순차(다음 V909+), `db/dev-seed`=`R__` repeatable(버전번호 미사용), 운영 위치 버전 중복·번호 역행 금지(= prd 502 원인). 적용된 V_파일 불변. → [docs/WORKFLOW.md](docs/WORKFLOW.md) §4
- **스키마 동기화**: `db/migration` V_파일 + Entity + [docs/DOMAIN.md](docs/DOMAIN.md) 셋 동시 수정.
- **API 계약**: endpoint 변경 시 [docs/API.md](docs/API.md) 동시 수정.
- **CRUD 범위 확인**: 사용자가 객체를 생성하게 만들 때, 구현 전 "Update/Delete까지 포함한 CRUD인가?"를 묻는다. Delete면 물리/soft/참조차단/cascade 중 정책 + 권한(생성자/Admin/role)을 확인. Create-only로 끝내면 사유를 보고에 남긴다.
- **테스트**: 함수 작성 시 unit test, given/when/then 구조.

## 이슈 / PR 작성
GitHub 이슈·PR은 **[docs/CONTRIBUTING.md](docs/CONTRIBUTING.md) 형식 그대로** 작성한다 (제목 타입 prefix + 목표/범위/검증/향후/관련 섹션, 한글, 간결).
