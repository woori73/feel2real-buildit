# 클라우드 작업자 바로 깨우기 r1 — 맡기면 서버가 Claude 작업 세션을 바로 시작

> 원장 결정 2026-12-11. 원장이 코디에게 문제제작(`f2r_pc_task_request`)·인강(`f2r_lecture_order` 승인)을 맡기면 대기열에 올리는 것은 그대로 두고,
> F2R 서버가 원장의 **비공개 작업자 저장소**에 GitHub `repository_dispatch`를 보내 Claude 작업 세션을 **바로** 시작한다.
> 사람이 세션을 열 필요도, 매시간 확인할 필요도 없다. 세션은 **원장 본인의 Claude 요금제**(`CLAUDE_CODE_OAUTH_TOKEN`)로 돈다 — F2R API 키를 쓰지 않는다.

## 1. 흐름

```
원장 「신사중 3학년 예상문제 만들어줘」
 → 코디 f2r_pc_task_request (대기열 queued, 기본 worker=CLOUD)
 → 커밋 직후 서버가 POST api.github.com/repos/<작업자 저장소>/dispatches
     {"event_type":"f2r-work","client_payload":{"jobId":"…","kind":"PC_TASK"}}   ← 작업 id·종류만
 → 코디·제작 현황판에 「제작 시작됨」
 → GitHub Actions f2r-worker.yml: Claude Code(원장 요금제) + F2R MCP(작업자 열쇠) + 내신 Wiki MCP
 → 제작 세션: f2r_pc_task_list → claim → 서버 workInstructions 그대로
     → 검수는 하위 에이전트 1개(다른 세션 이름 AUTO-REVIEW-1)로 한 번 → f2r_pc_task_finish
 → 완료 메일·코디 알림 (지금과 같음)
```

- 검수는 **1곳**이다(`CoordPcTaskService.REQUIRED_REVIEWS = 1`, 원장 지시 2026-12-09). 같은 실행 안에서 제작 세션이 띄우는 하위 에이전트 1개가
  다른 세션 이름(`AUTO-REVIEW-1`)으로 `f2r_pc_task_review`를 남기면 서버가 다른 세션으로 센다. 추가 검수 실행은 없다(토큰 절약).
- 기출 기준: 작업이 가리키는 기출을 따른다. 학교 내신이 아닌 작업(방학 중 원장이 올린 다른 시험 기출 등)은 서버 지시서의 「기출 자료 위치」를 읽는다.
  워크플로 지시문은 내신·학교를 전제하지 않는다.
- 인강(`kind=LECTURE`)은 원장이 콘티를 승인(`approved`)한 순간 호출된다. 세션은 `f2r_lecture_claim`부터 서버 안내대로 처리한다.

## 2. 서버 동작 (CodiWorkerDispatch)

| 항목 | 내용 |
|---|---|
| 설정 | 서버 환경변수만: `F2R_WORKER_REPO`(owner/name), `F2R_WORKER_DISPATCH_TOKEN`(fine-grained PAT). yaml·저장소에 넣지 않는다 |
| 미설정 | 둘 중 하나라도 없으면 아무것도 하지 않는다(지금 동작 그대로: 원장이 세션을 열거나 매시간 확인) |
| 보내는 것 | 작업 id·종류(`PC_TASK`·`LECTURE`)뿐. 시험 내용·학교·이름 없음 |
| 대상 | 제작: 대기(`queued`) + 처리 기기 `CLOUD`·`ANY` · 인강: 승인(`approved`) |
| 중복 방지 | 작업마다 호출은 한 번에 하나. 성공하면 작업 기록(`coord_job_events.actor = DISPATCH`)을 남기고 다시 부르지 않는다. 작업자가 이미 돌고 있으면 GitHub concurrency group이 다음 실행 하나로 모으고, 그 실행이 남은 작업을 모두 가져간다 |
| 실패 | 작업은 대기열에 그대로, 원장은 막히지 않는다. 5분마다 성공 기록이 없는 작업을 다시 부른다 |
| 기록 | 로그 한 줄 `codi-metric worker_dispatch kind=PC_TASK ok=true status=204` (토큰·저장소 이름 없음) |
| 화면 | 성공 기록이 있는 대기 작업은 `progress: "제작 시작됨"`, 제작 현황판 「제작 시작됨 — 클라우드 작업 세션을 불렀습니다」 |

## 3. 작업자 열쇠 (F2R MCP)

- 원장(관리자 계정)이 **/mcp/connections → 「클라우드 작업자 열쇠」 → 새 열쇠 만들기**로 만든다. 열쇠(`f2rw_…`)는 **그때 한 번만** 보인다. 서버에는 SHA-256만 남는다.
- 쓸 수 있는 도구는 제작 대기열 도구뿐: `f2r_pc_task_list·claim·brief·stage·upload_begin·exam_submit·exam_read·review·finish·publish`,
  `f2r_lecture_status·conti_read·claim·progress·upload_begin·finish`. 출결·수납·학생·장부 등 다른 도구는 목록에도 없고 호출도 거절된다.
- 「폐기」를 누르면 즉시 무효. 계정 역할이나 비밀번호가 바뀌어도 무효(다시 만든다). 최대 5개.
- 내신 Wiki는 이 열쇠로 열지 않는다. 지금 클라우드 세션이 쓰는 **Wiki 전용 API 키**([WIKI_MCP_CONNECTION](../operations/WIKI_MCP_CONNECTION.md))를 그대로 쓴다.
- `f2r_pc_task_publish`(학생 풀이 페이지 게시)는 원장 지시 목록에 있어 포함했다. 첫 호출은 summary·confirm_token만 주고, 원장 동의 없이 다시 부르지 않는 규칙은 그대로다.

## 4. 원장 설정 순서 (한 번만)

1. **비공개 저장소**: `woori73/f2r-worker`(Private, 원장 생성 완료 2026-12-11). 공개 저장소에 만들지 않는다.
2. **작업 폴더 파일 넣기**: F2R 저장소의 `tools/f2r-pc/CLAUDE.md`를 저장소 루트에 `CLAUDE.md`로 복사하고, `worker.txt` 파일 첫 줄에 `CLOUD`를 적는다.
3. **워크플로 넣기**: 아래 5절의 내용을 `.github/workflows/f2r-worker.yml`로 저장한다.
4. **secret 3개** (저장소 Settings → Secrets and variables → Actions → New repository secret):
   - `CLAUDE_CODE_OAUTH_TOKEN`: 원장 컴퓨터 터미널에서 `claude setup-token`을 실행해 나온 값(원장 Claude 요금제).
   - `F2R_WORKER_TOKEN`: 3절의 작업자 열쇠(`f2rw_…`).
   - `BUILDIT_WIKI_MCP_KEY`: 지금 Claude 앱 「BuildIt Wiki」 커넥터에 넣은 Wiki API 키와 같은 값.
5. **호출용 PAT 만들기**: GitHub → Settings → Developer settings → Fine-grained tokens → 새 토큰.
   Repository access = **작업자 저장소 하나만**, Permissions = **Contents: Read and write**(repository_dispatch에 필요, 그 밖에는 없음). 만료일을 정한다.
6. **서버 환경변수 2개** (`/etc/f2r/env`, `ANTHROPIC_API_KEY`·`JWT_SECRET`과 같은 방식) 뒤 서비스 재시작:
   ```
   F2R_WORKER_REPO=woori73/f2r-worker
   F2R_WORKER_DISPATCH_TOKEN=<5번 PAT>
   ```
7. **시험**: 저장소 Actions → F2R worker → Run workflow(수동)로 한 번 돌려 F2R·Wiki 연결을 확인한 뒤, 코디에게 작은 학습지 하나를 맡겨 「제작 시작됨」→ 완료 메일까지 본다.
8. 잘 되면 예전 「매시간 대기열 확인」 예약 세션은 꺼도 된다(남겨 두면 이미 가져간 작업은 건너뛴다).

## 5. `.github/workflows/f2r-worker.yml` (작업자 저장소에 그대로)

```yaml
name: F2R worker

on:
  repository_dispatch:
    types: [f2r-work]
  workflow_dispatch: {}

# 한 번에 하나만 돈다. 돌고 있는 동안 들어온 호출은 다음 실행 하나로 모이고, 그 실행이 남은 작업을 모두 가져간다.
concurrency:
  group: f2r-worker
  cancel-in-progress: false

permissions:
  contents: read
  id-token: write

jobs:
  work:
    runs-on: ubuntu-latest
    timeout-minutes: 120
    steps:
      - uses: actions/checkout@v4

      - name: Job hint (id·kind only)
        id: hint
        env:
          JOB_ID: ${{ github.event.client_payload.jobId }}
          KIND: ${{ github.event.client_payload.kind }}
        run: |
          hint=""
          if [[ "$JOB_ID" =~ ^[0-9a-f-]{36}$ && "$KIND" =~ ^(PC_TASK|LECTURE)$ ]]; then
            hint="jobId=$JOB_ID, kind=$KIND"
          fi
          echo "hint=$hint" >> "$GITHUB_OUTPUT"
          if [[ "$KIND" == "LECTURE" ]]; then echo "lecture=true" >> "$GITHUB_OUTPUT"; fi

      - name: MCP config
        env:
          F2R_WORKER_TOKEN: ${{ secrets.F2R_WORKER_TOKEN }}
          BUILDIT_WIKI_MCP_KEY: ${{ secrets.BUILDIT_WIKI_MCP_KEY }}
        run: |
          umask 077
          jq -n --arg f2r "Bearer $F2R_WORKER_TOKEN" --arg wiki "$BUILDIT_WIKI_MCP_KEY" '{
            mcpServers: {
              "f2r": {type: "http", url: "https://feel2real.co.kr/mcp", headers: {Authorization: $f2r}},
              "buildit-wiki": {type: "http", url: "https://feel2real.co.kr/problem-generator/wiki/api/mcp", headers: {"X-Api-Key": $wiki}}
            }
          }' > "$RUNNER_TEMP/mcp.json"

      - name: Claude worker
        uses: anthropics/claude-code-action@v1
        with:
          claude_code_oauth_token: ${{ secrets.CLAUDE_CODE_OAUTH_TOKEN }}
          github_token: ${{ secrets.GITHUB_TOKEN }}
          prompt: |
            ${{ steps.hint.outputs.lecture == 'true' && 'F2R 인강 렌더 작업 처리해줘(worker=CLOUD).' || 'F2R 대기 작업 처리해줘(worker=CLOUD).' }} ${{ steps.hint.outputs.hint }}
            - 이 폴더의 CLAUDE.md와 F2R 서버가 돌려주는 workInstructions·reviewInstructions를 그대로 따른다. 서버 지시가 이 글보다 우선한다.
            - 제작은 f2r_pc_task_list(worker=CLOUD)에서 claimable=true인 작업을 오래된 것부터 하나씩, 남은 작업이 없을 때까지 처리한다.
              인강은 f2r_lecture_status(jobId)로 확인하고 approved면 f2r_lecture_claim(jobId, worker=CLOUD)부터 서버 안내대로 처리한다.
            - 기출은 작업이 가리키는 자료를 따른다. 학교 내신이 아닌 작업(원장님이 올린 다른 시험 기출 등)은 지시서의 「기출 자료 위치」를 읽고, 내신·학교를 전제하지 않는다.
            - 검수는 서버 지시대로 하위 에이전트 1개(reviewer=AUTO-REVIEW-1, 제작 세션과 다른 이름)로 한 번만 한다. 추가 검수 실행을 만들지 않는다.
            - 원장님이 이 세션에 없으므로 원장님 동의가 필요한 단계(게시 승인 등)는 하지 않고 완료 보고에 남긴다.
          claude_args: >-
            --mcp-config ${{ runner.temp }}/mcp.json
            --allowedTools "mcp__f2r__*,mcp__buildit-wiki__*,Bash,Read,Write,Edit,Glob,Grep,Agent,WebFetch"
            --max-turns 300
```

- 주소는 이미 공개 문서에 있는 운영 주소만 쓴다(`/mcp`, `/problem-generator/wiki/api/mcp`).
- 비밀값은 GitHub secret에만 있고, MCP 설정 파일은 실행기 임시 폴더(`RUNNER_TEMP`, 권한 600)에만 만든다. 저장소에 커밋하지 않는다.
- 결과 파일은 서버 지시대로 `f2r_pc_task_upload_begin`/`f2r_lecture_upload_begin`으로 F2R에 올린다. 실행기 파일은 실행이 끝나면 사라진다.

## 6. 관련
- 코드: `CodiWorkerDispatch`(호출·재시도), `McpWorkerCredentials`(작업자 열쇠), `V1209__mcp_worker_credentials.sql`
- API: [API.md](../API.md) 「클라우드 작업자 열쇠·바로 깨우기」 · 스키마: [DOMAIN.md](../DOMAIN.md) `mcp_worker_credentials`
- [lesson-prep/FACTORY.md](../lesson-prep/FACTORY.md) · `tools/f2r-pc/CLAUDE.md`
