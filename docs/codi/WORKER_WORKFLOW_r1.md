# 클라우드 작업자 바로 깨우기 r1 — 맡기면 서버가 Claude 작업 세션을 바로 시작

> 원장 결정 2026-12-11. 원장이 코디에게 문제제작(`f2r_pc_task_request`)·인강(`f2r_lecture_order` 승인)을 맡기면 대기열에 올리는 것은 그대로 두고,
> F2R 서버가 원장의 **비공개 작업자 저장소**(`woori73/f2r-worker`)에 GitHub `repository_dispatch`를 보내 Claude 작업 세션을 **바로** 시작한다.
> 사람이 세션을 열 필요도, 매시간 확인할 필요도 없다. 세션은 **원장 본인의 Claude 요금제**(`CLAUDE_CODE_OAUTH_TOKEN`)로 돈다 — F2R API 키를 쓰지 않는다.
> **F2R은 Claude 구독 토큰을 받지도, 보관·백업·전달하지도 않는다**(원장 결정 2026-12-11, 정책 준수). 원장이 자기 GitHub 작업자 저장소 secret에 **직접** 넣는다 —
> 공식 문서가 안내하는 claude-code-action 방식 그대로다. F2R 화면(**/mcp/connections → 「자동 제작 연결」**)에는 GitHub 호출 토큰 하나만 붙여 넣는다.

## 1. 흐름

```
원장 「신사중 3학년 예상문제 만들어줘」
 → 코디 f2r_pc_task_request (대기열 queued, 기본 worker=CLOUD)
 → 커밋 직후 서버가 그 작업 하나에만 쓰는 작업 열쇠(f2rj_…, 약 3시간)를 만들고
   POST api.github.com/repos/woori73/f2r-worker/dispatches
     {"event_type":"f2r-work","client_payload":{"jobId":"…","kind":"PC_TASK","token":"f2rj_…"}}   ← 작업 id·종류·작업 열쇠만
 → 코디·제작 현황판에 「제작 시작됨」
 → GitHub Actions f2r-worker.yml: 작업 열쇠를 바로 가림(::add-mask::)
     → Claude Code(원장 요금제) + F2R MCP(작업 열쇠) + 내신 Wiki MCP(같은 작업 열쇠)
 → 제작 세션: 그 jobId를 claim → 서버 workInstructions 그대로
     → 검수는 하위 에이전트 1개(다른 세션 이름 AUTO-REVIEW-1)로 한 번 → f2r_pc_task_finish
 → 마지막 단계가 결과(success/failure)를 F2R에 알리고 작업 열쇠는 폐기
 → 완료 메일·코디 알림 (지금과 같음)
```

- 검수는 **1곳**이다(`CoordPcTaskService.REQUIRED_REVIEWS = 1`, 원장 지시 2026-12-09). 원장 확정 2026-12-15: 앞으로 모든 공정의 검수는 1번만 한다. 같은 실행 안에서 제작 세션이 띄우는 하위 에이전트 1개가
  다른 세션 이름(`AUTO-REVIEW-1`)으로 `f2r_pc_task_review`를 남기면 서버가 다른 세션으로 센다.
- 기출 기준: 작업이 가리키는 기출을 따른다. 학교 내신이 아닌 작업(방학 중 원장이 올린 다른 시험 기출 등)은 서버 지시서의 「기출 자료 위치」를 읽는다.
  워크플로 지시문은 내신·학교를 전제하지 않는다.
- 인강(`kind=LECTURE`)은 원장이 콘티를 승인(`approved`)한 순간 호출된다. 세션은 `f2r_lecture_claim`부터 서버 안내대로 처리한다.
- 작업마다 실행이 하나다(concurrency group = 작업 id). 여러 작업을 맡기면 실행이 나란히 돈다.

## 2. 「자동 제작 연결」 (CodiWorkerConnection)

| 항목 | 내용 |
|---|---|
| 붙여 넣는 값 | GitHub fine-grained 호출 토큰 **하나**(`woori73/f2r-worker` 하나만 · **Contents: Read and write**). Claude 토큰 칸은 없다 |
| Claude 토큰 | F2R에 넣지 않는다. 원장이 GitHub → `woori73/f2r-worker` → Settings → Secrets and variables → Actions → `CLAUDE_CODE_OAUTH_TOKEN`에 직접 넣는다. 화면에는 늘 「Claude 토큰은 GitHub에서 직접 관리합니다」가 보인다. API에 Claude 토큰 필드(`claudeToken` 등)가 값과 함께 오면 저장하지 않고 400 |
| 저장 | GitHub 토큰을 코디 금고 키(`CODI_VAULT_KEY`, AES-256-GCM)로 봉인해 `codi_worker_connections`에 저장. 화면·API에는 「연결됨」/「끊김」과 이유 한 줄만 보인다(값은 다시 보이지 않음) |
| 연결 확인 | 저장할 때 `GET /repos/{repo}`로 저장소를 볼 수 있는지만 확인한다. F2R은 GitHub secret을 쓰지 않는다 |
| 다시 연결 | 「다시 연결」을 눌러 새 토큰을 붙여 넣는다(빈 칸은 저장된 값을 그대로 쓰고 다시 확인만 함) |
| 시험 실행 | 해 없는 시험 작업(kind `TEST`)을 보낸다. 시험 세션이 F2R·Wiki 연결을 확인하고 성공을 알리면 「시험 실행 성공 …」이 보인다 |
| 저장소 | `codi.worker.repo`(base yaml 기본 `woori73/f2r-worker`). 환경변수 `F2R_WORKER_REPO`가 있으면 그 값 |
| 호출 토큰 | 금고의 GitHub 토큰. 환경변수 `F2R_WORKER_DISPATCH_TOKEN`이 있으면 그 값이 이긴다(선택) |
| 권한 | 관리자 계정만 저장·시험. 작업 열쇠는 연결 주인(그 관리자) 계정으로 동작 |

### 끊김과 자동 재시작

- GitHub가 401·403·404로 거절하면(토큰 만료·권한 부족·저장소 없음) 연결이 **끊김**이 되고 이유가 한 줄로 남는다. 작업은 **대기열에 그대로** 있다.
- 작업자 저장소에 Claude 토큰 secret이 비어 있으면 워크플로가 `claude_token_missing`을 알리고, 끊김 이유는 「GitHub 작업자 저장소에 Claude 토큰(CLAUDE_CODE_OAUTH_TOKEN)이 없음 — … GitHub에 직접 넣어 주세요」.
- 작업 세션의 Claude 단계가 실패했는데 작업이 아직 아무도 가져가지 않은 상태면(세션이 시작되지 못함) 「작업 세션이 Claude에 로그인하지 못함 — GitHub의 Claude 토큰이 만료되었거나 맞지 않을 수 있습니다. … GitHub에 직접 새로 넣어 주세요」로 끊김. 「시험 실행」 실패도 같은 이유를 그대로 보인다.
- 끊긴 동안 코디가 그 작업을 답할 때 한 줄을 붙인다: 「자동 시작이 끊겨 있습니다(이유). 작업은 대기열에 그대로 있고, /mcp/connections 「자동 제작 연결」에서 「다시 연결」하면 남은 작업을 바로 시작합니다.」(작업 보기의 `autoStart` 필드)
- **다시 연결**(저장 성공) 또는 **시험 실행 성공** 뒤 서버가 아직 대기 중인 작업(제작 `queued` CLOUD·ANY, 인강 `approved`)을 다시 부른다.
- 일시 오류(5xx·연결 끊김)는 끊김으로 바꾸지 않고 5분마다 다시 부른다.

## 3. 작업 열쇠 (McpWorkerJobTokens)

- 서버가 호출마다 만든다(`f2rj_…`). 원문은 `client_payload`로만 나가고 서버에는 SHA-256만 남는다(`codi_worker_job_tokens`).
- 유효: 약 3시간(시험 열쇠 45분), 그리고 그 작업이 열려 있는 동안(대기·승인·처리 중)만. 작업이 끝나거나(완료·실패·취소) 세션이 결과를 알리면 폐기.
- 도구·범위는 **연결 주인의 일반 /mcp OAuth 연결과 같다**(원장 결정 2026-12-11: 작업자만 따로 좁히지 않음).
  원장·학원 권한과 소유 확인, 게시·발송·결제·삭제의 기존 confirm_token·원장 승인 단계는 모든 연결과 똑같이 그대로다.
  작업 id를 받는 도구는 그 작업과 같은 학원의 작업만 다룬다.
- 연결 주인의 역할·비밀번호가 바뀌면 무효(관리자가 아니면 거절, 신원 stamp는 매번 새로 읽음).
- **내신 Wiki MCP**(`/problem-generator/wiki/api/mcp`)도 같은 열쇠를 받는다. F2R 프록시가 열쇠를 확인하고, Wiki에는 열쇠 대신 연결 주인 신원 서명 +
  작업자 서명(`X-BuildIt-Worker-*`, 5분)을 넘긴다. 그래서 `BUILDIT_WIKI_MCP_KEY`가 필요 없다.

## 4. 원장 설정 순서

**처음 한 번만 — 작업자 저장소에 파일 2개 넣기** (GitHub 웹 → `woori73/f2r-worker` → Add file → Create new file):
- `CLAUDE.md`: F2R 저장소의 `tools/f2r-pc/CLAUDE.md` 내용 그대로.
- `.github/workflows/f2r-worker.yml`: 아래 5절 내용 그대로.
- (`worker.txt` 첫 줄 `CLOUD`도 함께 넣어 두면 좋다.)

**그다음 4단계**
- (a) 원장 컴퓨터 터미널에서 `claude setup-token`을 실행하고 나온 값을 복사한다. **이 값은 F2R 어디에도 붙여 넣지 않는다.**
- (b) GitHub → `woori73/f2r-worker` → Settings → Secrets and variables → Actions → New repository secret →
  이름 `CLAUDE_CODE_OAUTH_TOKEN`, 값은 (a)에서 복사한 것을 **직접** 붙여 넣는다(이미 있으면 Update).
- (c) GitHub → Settings → Developer settings → Fine-grained tokens → 새 토큰:
  Repository access = **`woori73/f2r-worker` 하나만**, Repository permissions = **Contents: Read and write**(Metadata: Read는 자동으로 붙음). 만료일을 정한다.
  F2R **/mcp/connections → 「자동 제작 연결」**에 이 GitHub 토큰을 붙여 넣고 「저장하고 연결」. 「연결됨」이 보이면 된다.
- (d) 「시험 실행」을 누르고 1~3분 뒤 새로 고쳐 「시험 실행 성공」을 확인한다.

GitHub 호출 토큰 최소 권한(F2R 코드가 실제로 부르는 API 기준):

| F2R이 부르는 GitHub API | 필요한 fine-grained 권한 |
|---|---|
| `POST /repos/{repo}/dispatches`(작업 깨우기·시험 실행) | **Contents: Read and write**(GitHub 문서의 repository_dispatch 요구 권한) |
| `GET`·`PUT /repos/{repo}/contents/vault/backup.enc`(금고 백업·되살리기) | Contents: Read and write |
| `GET /repos/{repo}`(연결 확인·비공개 확인) | Metadata: Read(모든 fine-grained 토큰에 자동) |

- **Secrets 권한은 이제 필요 없다**(F2R은 secret을 넣지 않는다). **Actions: Read도 F2R 코드가 쓰지 않는다**(실행 기록을 읽지 않고, 결과는 워크플로가 `/api/codi-worker/report`로 알린다). 예전 토큰에 Secrets·Actions 권한이 있었으면 새 최소 토큰으로 바꾸는 것을 권한다.
- 예전 토큰(Secrets 읽기/쓰기)이 남아 있는 동안에는 부팅 뒤 정리기가 「예전에 F2R이 넣었던 `CLAUDE_CODE_OAUTH_TOKEN`」을 **F2R이 넣은 값 그대로일 때만** 지운다(아래). 그래서 (b)를 먼저 하거나, 지워졌다는 안내가 보이면 (b)를 다시 한다.
- Claude 토큰이 만료되면 「시험 실행」·작업이 「끊김 — GitHub의 Claude 토큰…」을 보인다. (a)·(b)를 다시 하고 「시험 실행」을 누르면 남은 작업이 바로 시작된다.
- GitHub 토큰이 만료되면 「끊김 — 이유」가 보인다. 새로 만들어 「다시 연결」에 붙여 넣으면 남은 작업이 바로 시작된다.
- 잘 되면 예전 「매시간 대기열 확인」 예약 세션은 꺼도 된다(남겨 두면 이미 가져간 작업은 건너뛴다).

### 예전에 F2R이 넣었던 Claude 토큰 정리(#1690·#1691 이후 한 번)

- 마이그레이션 V1214가 F2R DB의 Claude 토큰(`codi_worker_connections.claude_token_sealed`, `service_keys` 의 `CLAUDE_CODE_OAUTH_TOKEN` 줄)을 물리적으로 지우고,
  F2R이 마지막으로 그 secret을 넣은 시각만 `codi_worker_legacy_claude_secret`에 남긴다. 금고 백업(`vault/backup.enc`)은 다음 백업(부팅 2분 뒤)부터 그 줄이 빠진 내용으로 다시 올라간다.
- 부팅 1분 뒤 `CodiWorkerLegacySecretCleanup`이 GitHub secret의 변경 시각을 본다. F2R이 넣은 시각(+2분) 이하면 F2R이 넣은 값 그대로이므로 지우고
  「예전에 F2R이 GitHub에 넣었던 Claude 토큰을 지웠습니다. GitHub 작업자 저장소 secret에 직접 다시 넣어 주세요.」를 보인다(시험 실행이 성공하면 사라짐).
  그 뒤에 바뀌었으면 원장이 직접 넣은 값이라 건드리지 않는다. 확인할 수 없으면(GitHub 토큰 없음·Secrets 권한 없음·연결 실패) **자동으로 지우지 않고** 한 줄만 보인다:
  「예전에 F2R이 GitHub 작업자 저장소에 넣은 Claude 토큰이 남아 있을 수 있습니다. GitHub에서 직접 지우고 새로 넣어 주세요.」

## 5. `.github/workflows/f2r-worker.yml` (작업자 저장소에 그대로)

```yaml
name: F2R worker

on:
  repository_dispatch:
    types: [f2r-work]

# 작업마다 실행 하나. 같은 작업을 다시 부르면 앞 실행이 끝난 뒤 돈다.
concurrency:
  group: f2r-work-${{ github.event.client_payload.jobId }}
  cancel-in-progress: false

permissions:
  contents: read

jobs:
  work:
    runs-on: ubuntu-latest
    timeout-minutes: 170
    steps:
      - uses: actions/checkout@v4

      # 작업 열쇠는 ${{ }}로 꺼내지 않는다(단계 env는 로그에 찍힌다). 이벤트 파일에서 읽어 바로 가린다. payload는 출력하지 않는다.
      - name: Job
        id: job
        run: |
          JOB_TOKEN=$(jq -r '.client_payload.token // ""' "$GITHUB_EVENT_PATH")
          echo "::add-mask::$JOB_TOKEN"
          JOB_ID=$(jq -r '.client_payload.jobId // ""' "$GITHUB_EVENT_PATH")
          KIND=$(jq -r '.client_payload.kind // ""' "$GITHUB_EVENT_PATH")
          [[ "$JOB_TOKEN" =~ ^f2rj_[A-Za-z0-9_-]{20,190}$ ]] || { echo "job token missing"; exit 1; }
          [[ "$KIND" =~ ^(PC_TASK|LECTURE|TEST)$ && "$JOB_ID" =~ ^(TEST-)?[0-9a-f-]{36}$ ]] || { echo "bad job"; exit 1; }
          echo "id=$JOB_ID" >> "$GITHUB_OUTPUT"
          echo "kind=$KIND" >> "$GITHUB_OUTPUT"
          umask 077
          jq -n --arg auth "Bearer $JOB_TOKEN" '{
            mcpServers: {
              "f2r": {type: "http", url: "https://feel2real.co.kr/mcp", headers: {Authorization: $auth}},
              "buildit-wiki": {type: "http", url: "https://feel2real.co.kr/problem-generator/wiki/api/mcp", headers: {Authorization: $auth}}
            }
          }' > "$RUNNER_TEMP/mcp.json"

      - name: Claude worker
        id: claude
        uses: anthropics/claude-code-action@v1
        with:
          claude_code_oauth_token: ${{ secrets.CLAUDE_CODE_OAUTH_TOKEN }}
          github_token: ${{ secrets.GITHUB_TOKEN }}
          prompt: |
            ${{ steps.job.outputs.kind == 'TEST' && 'F2R 자동 제작 연결 시험이다. f2r 도구 f2r_pc_task_list(worker=CLOUD)와 buildit-wiki 도구 list_exam_contexts를 한 번씩 불러 연결만 확인하고, 아무것도 만들거나 저장하지 말고 결과를 한 줄로 말한다.' || steps.job.outputs.kind == 'LECTURE' && format('F2R 인강 렌더 작업 처리해줘(worker=CLOUD). jobId={0}', steps.job.outputs.id) || format('F2R 대기 작업 처리해줘(worker=CLOUD). jobId={0}', steps.job.outputs.id) }}
            - 이 폴더의 CLAUDE.md와 F2R 서버가 돌려주는 workInstructions·reviewInstructions를 그대로 따른다. 서버 지시가 이 글보다 우선한다.
            - 이 실행은 위 jobId 작업 하나를 맡는다. 제작은 f2r_pc_task_claim(jobId, worker=CLOUD)부터, 인강은 f2r_lecture_status(jobId)로 확인하고 approved면 f2r_lecture_claim(jobId, worker=CLOUD)부터 서버 안내대로 처리한다.
            - 기출은 작업이 가리키는 자료를 따른다. 학교 내신이 아닌 작업(원장님이 올린 다른 시험 기출 등)은 지시서의 「기출 자료 위치」를 읽고, 내신·학교를 전제하지 않는다.
            - 검수는 서버 지시대로 하위 에이전트 1개(reviewer=AUTO-REVIEW-1, 제작 세션과 다른 이름)로 한다.
          claude_args: >-
            --mcp-config ${{ runner.temp }}/mcp.json
            --allowedTools "mcp__f2r__*,mcp__buildit-wiki__*,Bash,Read,Write,Edit,Glob,Grep,Agent,WebFetch,WebSearch"
            --max-turns 300

      # 결과 알림(작업 열쇠로 인증). 서버가 그 열쇠를 폐기하고, 시험이면 연결 상태를 바꾼다.
      # Claude 토큰 secret이 비어 있으면 그 이유를 그대로 알린다(값은 꺼내지 않고 비었는지만 본다).
      - name: Report
        if: always()
        env:
          OUTCOME: ${{ steps.claude.outcome }}
          HAS_CLAUDE_TOKEN: ${{ secrets.CLAUDE_CODE_OAUTH_TOKEN != '' }}
        run: |
          [ "$HAS_CLAUDE_TOKEN" = "true" ] || OUTCOME=claude_token_missing
          JOB_TOKEN=$(jq -r '.client_payload.token // ""' "$GITHUB_EVENT_PATH")
          curl -sS -o /dev/null --max-time 20 -X POST "https://feel2real.co.kr/api/codi-worker/report" \
            -H "Authorization: Bearer $JOB_TOKEN" -H "Content-Type: application/json" \
            --data "{\"outcome\":\"$OUTCOME\"}" || true
```

- 주소는 이미 공개 문서에 있는 운영 주소만 쓴다(`/mcp`, `/problem-generator/wiki/api/mcp`, `/api/codi-worker/report`).
- 저장소 secret은 `CLAUDE_CODE_OAUTH_TOKEN` 하나(**원장이 직접 넣는다. F2R은 넣지도 읽지도 않는다**). 작업 열쇠는 payload로만 오고, 로그에서는 가려지며, MCP 설정 파일은 실행기 임시 폴더(`RUNNER_TEMP`, 권한 600)에만 만든다.
- 결과 파일은 서버 지시대로 `f2r_pc_task_upload_begin`/`f2r_lecture_upload_begin`으로 F2R에 올린다. 실행기 파일은 실행이 끝나면 사라진다.

## 6. 관련
- 코드: `CodiWorkerConnection`(GitHub 토큰 봉인·연결 확인·상태, Claude 토큰 거절), `CodiWorkerLegacySecretCleanup`(예전 secret 정리), `CodiWorkerDispatch`(호출·재시도·시험·결과 알림), `McpWorkerJobTokens`(작업 열쇠),
  `McpOAuth.authenticateWorker`(범위 = 주인 연결), `WikiIdentitySigner.signWorker` + `mcp_server.verify_worker_identity`(Wiki), `V1209__codi_worker_connection.sql`, `V1214__remove_claude_token_from_f2r.sql`
- API: [API.md](../API.md) 「자동 제작 연결·클라우드 작업자 바로 깨우기」 · 스키마: [DOMAIN.md](../DOMAIN.md) `codi_worker_connections`·`codi_worker_job_tokens`
- [lesson-prep/FACTORY.md](../lesson-prep/FACTORY.md) · `tools/f2r-pc/CLAUDE.md`
