# 문제제작 결과 파일 F2R 업로드 (Codex 작업 지시서 r1)

> 원장 지시 2026-12-02: 폰으로 맡긴 문제제작 결과를 「다운로드 또는 이메일」로 받는다.
> 작성: 차원연산4. 구현: Codex.

## 0. 문제
- 국어 시범 1호(jobId `b36bf3c3…`)는 검수를 통과하고 Wiki(id 85)에 저장됐다. 그러나 **PDF 다운로드 링크와 메일이 비어 있었다.**
- `f2r_pc_task_finish`의 `downloads`는 `https://feel2real.co.kr/` 주소만 받는다(`CoordPcTaskService.DOWNLOAD_HOSTS`, `downloads()`). 그런데 **클라우드 제작 세션은 파일을 F2R에 올릴 방법이 없다.** 그래서 세션이 끝나면 PDF가 사라진다.
- 비슷한 구조가 이미 있다. Studio 쪽 `begin_studio_upload` → `POST /mcp/studio/uploads`(1회용 티켓, 원본 bytes, `McpStudioUploadTickets`) 패턴이다. **이 패턴을 그대로 재사용한다.**

## 1. 완료 기준 (검증 가능)
1. 제작 세션이 `f2r_pc_task_upload_begin(jobId, filename, label)`으로 1회용 티켓을 받는다. 그다음 셸에서 `curl --data-binary @문제지.pdf`로 올리면 `{fileId, url}`을 돌려받는다.
2. 돌려받은 `url`(`https://feel2real.co.kr/factory/files/{fileId}`)을 `f2r_pc_task_finish`의 `downloads`에 그대로 넣으면 통과한다. 완료 메일(`FactoryResultMailer`)과 제작 현황판에 링크가 보인다.
3. 링크는 **로그인한 요청자 본인 또는 같은 학원 원장·F2R 관리자만** 열 수 있다. 다른 학원 계정이나 비로그인은 로그인 화면 또는 404로 막는다. 메일 링크를 눌러 로그인하면 바로 내려받아진다.
4. 파일은 작업이 끝난 뒤에도 남는다. 세션이 끝나도 사라지지 않는다.

## 2. 범위
### 2-1. MCP 도구 `f2r_pc_task_upload_begin`
- 이름에 approve·delete·send·execute를 쓰지 않는다(`McpCoordinatorToolsTest` 안전 규칙).
- 인자는 `jobId`(필수), `filename`(필수), `label`(선택, 예: 「문제지」·「정답·해설」)이다.
- 권한은 `f2r_pc_task_claim`·`stage`와 같다. 처리 중(RUNNING) 작업이고, **그 작업을 claim한 제작 세션 쪽**만 받는다. 기존 makerSession·권한 확인 방식을 그대로 따른다.
- 반환값: `{upload_url, ticket_header, ticket, max_bytes, expires_in_seconds, curl}`. 형식은 `begin_studio_upload`와 같다.
- 티켓은 10분 유효, 한 번만 쓸 수 있고, 서버에는 SHA-256만 보관한다. 작업당 쓰지 않은 티켓은 8개까지만 허용한다. `McpStudioUploadTickets`를 일반화하거나 같은 방식의 클래스를 새로 만든다.

### 2-2. 업로드 받기 `POST /mcp/factory/uploads`
- `application/octet-stream` 원본 bytes를 받고, 50 MiB 상한을 넘으면 읽기를 중단하고 413을 돌려준다.
- 허용 형식은 **PDF·HTML·HWPX·ZIP**뿐이다. 확장자와 파일 서명을 모두 검사한다. 기존 Studio 서명 검사를 재사용한다.
- 저장은 기존 파일 저장소(`infrastructure/storage` — 운영 S3, 로컬 LocalFileStorage)를 쓴다. 키는 `factory/{jobId}/{fileId}-{안전한 파일명}`이다.
- 새 테이블 `coord_job_files(file_id PK, job_id, label, filename, content_type, size_bytes, sha256, storage_key, created_at, deleted_at NULL)`를 만든다. 마이그레이션은 **main 최신 다음 번호**로 하고, 착수 시점에 `ls db/migration | sort -V | tail -1`로 확인한다(2026-12-02 기준 V1156). `DOMAIN.md`도 같이 고친다.
- `mcp_audit`에 `factory_ticket_upload`를 남긴다.

### 2-3. 내려받기 `GET /factory/files/{fileId}`
- 로그인 쿠키 세션으로 확인한다. 허용 대상은 작업 요청자 본인, 작업 plan의 `academyId`와 같은 학원의 원장, ADMIN이다.
- 그 밖의 계정에는 404를 돌려준다. 파일이 있다는 사실도 알려 주지 않는다. 비로그인이면 로그인 후 원래 주소로 돌아오게 한다(기존 `returnUrl` 패턴).
- 응답 헤더: `Content-Disposition: attachment; filename*=UTF-8''…`, `X-Content-Type-Options: nosniff`, `Cache-Control: private, no-store`. HTML 파일도 attachment로 보낸다. 같은 출처에서 렌더링하지 않는다(XSS 방지).

### 2-4. 완료 연결
- `f2r_pc_task_finish`의 `downloads` 검사는 지금처럼 F2R 주소만 받는다. `/factory/files/{id}`면 **그 파일이 이 jobId의 파일인지**도 확인한다. 다른 작업의 파일을 붙이는 것을 막기 위해서다.
- 제작 현황판(`/dashboard/factory`)의 작업 상세에 업로드된 파일 목록과 내려받기 링크를 보여 준다.

### 2-5. 제작 지시문
- `CoordPcTaskService.workInstructions`에 한 단계를 추가한다. 내용: 「완성 파일(문제지 PDF·정답 해설 PDF, 원하면 HTML·HWPX)을 `f2r_pc_task_upload_begin` → curl로 올리고, 받은 url을 finish의 downloads에 넣는다. 셸이 없는 환경이면 건너뛰고 완료 보고에 적는다.」
- 이 단계는 Wiki 저장 다음, finish 전에 넣는다.

## 3. 범위 밖
- 파일 삭제 화면: 지금은 만들지 않는다. `deleted_at` 열만 준비하고 soft-delete는 다음에 한다.
- 인강 결과 파일: 인강 2단계(#1302)는 자체 렌더 작업자 링크를 쓴다. 나중에 같은 저장소로 합칠 수 있게 테이블 이름을 일반적으로 지었다.
- 메일에 파일 첨부: 하지 않는다. 링크만 보낸다(크기·스팸 문제).

## 4. 테스트 (given/when/then 단위 + MySQL 통합)
- 티켓 발급: 남의 작업, 처리 중이 아닌 작업, 다른 세션의 요청은 거부한다. 쓰지 않은 티켓은 9번째에서 429.
- 업로드: 만료·재사용 티켓은 401, 형식 위반(예: exe 서명)은 415, 상한 초과는 413, 정상 PDF는 `{fileId, url}`.
- 내려받기: 요청자 200, 같은 학원 원장 200, 다른 학원 404, 비로그인은 로그인으로 이동. 응답 헤더 확인.
- finish: 다른 작업의 fileId URL은 거부하고, 자기 작업 파일은 통과한다. 메일 본문에 링크가 들어간다.
- 지시문: workInstructions에 `f2r_pc_task_upload_begin`이 Wiki 저장 뒤, finish 앞에 나온다.

## 5. 문서 동기화
- `docs/API.md`: 새 도구, `/mcp/factory/uploads`, `/factory/files/{id}`
- `docs/DOMAIN.md`: `coord_job_files`
- MCP 서버 안내문(McpGateway instructions): 「완성 파일은 f2r_pc_task_upload_begin으로 F2R에 올려 링크로 전달」 한 줄
