# 정부지원코디 지시서 r1 — 기업마당 API 수집(주 2회) + 코디 조회 도구

- 작성: 2026-12-04 차원연산4
- 원장 지시: 「코디가 정보를 수집하여 학원이나 사업자 관련 정부 지원 정보를 찾아다주기」, 「기업마당 api 사용하고 업데이트는 주 2회」
- 범위 밖: 신청 대행, 자동 제출, 학부모·학생 화면, K-Startup·소상공인24 크롤링(2단계)

## 0. 왜 서버에서 받나

- 기업마당(www.bizinfo.go.kr)과 중기부(www.mss.go.kr)는 해외 클라우드 접속을 끊는다.
  - 2026-12-04에 확인했다. 프록시는 터널을 열었지만 TLS 단계에서 connection reset이 났다.
  - 그래서 Claude 클라우드 세션은 기업마당을 직접 읽지 못한다.
- 서울 리전 EC2에 있는 F2R 서버가 공식 API를 받는다.
- 서버가 키워드로 먼저 거른다. 코디(Claude)는 걸러진 새 공고만 읽는다. 토큰은 새 공고가 있을 때만 쓴다.

## 1. 수집 (서버)

- API: `GET https://www.bizinfo.go.kr/uss/rss/bizinfoApi.do`
  - 파라미터: `crtfcKey`, `dataType=json`, `searchCnt=100`(최근 등록순)
  - 응답: `jsonArray[]`
    - 쓰는 필드: `pblancId`, `pblancNm`, `pblancUrl`, `jrsdInsttNm`, `excInsttNm`, `reqstBeginEndDe`, `trgetNm`, `bsnsSumryCn`, `pldirSportRealmLclasCodeNm`, `hashtags`, `creatPnttm`
    - 모르는 필드는 무시한다. 응답 모양이 다르면 실패로 기록하고 끝낸다(앱은 죽지 않는다).
- 키: 환경변수 `BIZINFO_API_KEY` 하나만 쓴다.
  - 운영 EC2의 `/etc/f2r/env`에 둔다(`ANTHROPIC_API_KEY`와 같은 방식).
  - YAML·코드·로그·응답에 키를 남기지 않는다. 요청 URL을 로그로 찍을 때는 `crtfcKey`를 가린다.
  - 키가 없으면 수집을 건너뛰고 `skipped: no key`로 기록한다. 부팅은 정상이어야 한다.
- 주기: 월·목 07:10, Asia/Seoul. `@Scheduled(cron = "0 10 7 * * MON,THU", zone = "Asia/Seoul")`
  - 관리자 수동 실행 엔드포인트는 만들지 않는다. 필요하면 MCP 도구의 `refresh`로 연다(§3).
- 저장: 새 테이블 `gov_support_announcements` (다음 V 번호, `docs/WORKFLOW.md` §4)
  - 컬럼: `id`, `source`(`BIZINFO`), `external_id`(pblancId, source와 함께 UNIQUE), `title`, `url`(절대 주소로 저장), `ministry`, `agency`, `apply_period_text`, `apply_end_date`(파싱되면), `target_text`, `summary_text`(HTML 제거, 2,000자 이하), `field`, `hashtags`, `posted_at`, `matched_profiles`(예: `ACADEMY,STARTUP`), `match_keywords`, `first_seen_at`, `last_seen_at`
  - 같은 공고가 다시 오면 `last_seen_at`과 바뀐 필드만 갱신한다(upsert).
  - 수집 실행 기록은 간단히 남긴다: 실행 시각, 받은 건수, 새 건수, 결과(`OK`/`FAILED`/`SKIPPED`), 실패 사유.
  - 기존 테이블을 재사용해도 되지만 NewStart 도메인과 섞지 않는다.
- 삭제 정책: 사용자가 만드는 객체가 아니다. 마감 후 180일이 지난 공고는 물리 삭제한다. 같은 스케줄에서 처리한다.

## 2. 프로필 매칭 (서버, 규칙 기반 — LLM 없음)

| 프로필 | 포함 키워드(제목·대상·요약·해시태그) | 제외 키워드 |
|---|---|---|
| `ACADEMY` (F2R 영어 교습소, 소상공인·교육서비스업, 서울) | 소상공인, 자영업, 교육서비스, 학원, 교습소, 경영안정, 바우처, 판로, 디지털 전환, 스마트상점, 고용(장려금), 서울, 혁신 소상공인, 스마트서비스 (2026-12-04 원장 추가) | 농업, 어업, 수출 전용, 제조(전용), 특정 시·도 한정(서울 외) |
| `STARTUP` (Feel2Real, AI 에듀테크) | 창업, 예비창업, 초기창업, 스타트업, AI, 인공지능, 에듀테크, SW, 데이터, 바우처, R&D, 클라우드, AI바우처, AI 바우처, 데이터바우처, 데이터 바우처, 클라우드 바우처, AI 통합 바우처, AX, 원스톱 바우처, 모두의 창업, 공급기업, 희망리턴, 재기사업화, 재창업, TIPS, POOL (2026-12-04 원장 추가 — 희망리턴 2027 대비. 「초기창업패키지」는 기존 「초기창업」으로 잡힘) | 위와 같음 |

- 키워드 목록은 상수 하나로 모으고 테스트로 고정한다. 설정 파일·관리 화면은 만들지 않는다.
- 띄어쓰기는 무시하고 찾는다(「AI 바우처」=「AI바우처」). 「AX」「AI」「SW」처럼 영문만인 키워드는 다른 영단어 안(예: TAX)에서 잡히지 않게 단어 단위로 찾는다.
- 지역 판정: `jrsdInsttNm`·제목에 서울 외 광역 시·도 이름만 있고 「전국」·「서울」이 없으면 지역 제외로 본다.
- 매칭은 「볼 만한 후보」를 고르는 것이다. 자격 판정이 아니다. 자격은 코디가 공고 원문으로 판단하고, 모르면 「확인 필요」로 둔다.

## 3. 코디 도구 (MCP, `McpGateway`)

- `f2r_gov_support_list` (읽기)
  - 인자
    - `profile`: `ACADEMY` / `STARTUP` / `ALL`. 기본값은 `ALL`.
    - `since`: ISO 날짜. 이 날짜 이후 `first_seen_at`인 공고만 준다. 없으면 최근 7일.
    - `includeClosed`: 기본값 false.
    - `limit`: 기본 30, 최대 100.
  - 응답
    - `items[]`: 공고 필드, `matched_profiles`, `match_keywords`, 마감까지 남은 일수 `dDay`
    - `lastRun`: 시각, 결과, 새 건수
    - `sourceNote`: "기업마당 공식 API, 서버 수집(월·목 07:10 KST)"
  - 권한
    - 관리자(F2R 원장 계정)만 쓴다. `COORD_TOOLS`에 넣는다.
    - `ONBOARDING_COORD_TOOLS`와 `TUTOR_COORD_TOOLS`에는 넣지 않는다. 다른 학원 원장 공개는 추후 결정한다.
- 도구 설명문에 아래 원칙을 적는다.
  - 「매칭은 후보일 뿐이고 자격은 공고 원문으로 확인한다.」
  - 「모르는 사업자 정보(개업일, 매출, 법인 여부)는 '확인 필요'로 적는다.」
- 서버 지시문(MCP Server Instructions)에도 한 문장을 추가한다.
  - 「정부 지원 공고는 f2r_gov_support_list로 보고, 마감 임박 순으로 표(사업명·대상·마감·지원 내용·확인 필요·링크)로 정리합니다.」

## 4. 원장님께 보고 (Claude 예약 작업 — 이 PR 머지 후 차원연산4가 만듦)

- 월·목 오전에 새 세션을 열어 `f2r_gov_support_list`를 부른다.
- 새 공고와 마감 D-14 이내 공고만 표로 정리하고, 휴대폰 알림을 보낸다.
- 해당 공고가 없으면 「새 공고 없음」 한 줄로 끝낸다.

## 5. 문서·테스트

- 같이 고칠 문서
  - `docs/DOMAIN.md`: 새 테이블
  - `docs/API.md`: MCP 도구 목록이 API.md에 있으면 그곳
  - `docs/INDEX.md`: 이 문서 링크
- 단위 테스트 (given/when/then)
  1. 응답 파서
     - 정상 JSON fixture → 필드 매핑, HTML 제거, 상대 URL을 절대 URL로 바꿈
     - 모르는 필드가 있으면 무시
     - 깨진 JSON → 실패 결과
  2. 마감일 파싱
     - `2026-12-01 ~ 2026-12-18`
     - `상시`, `예산 소진 시` → null
  3. 프로필 매칭
     - 교습소 경영안정바우처 → ACADEMY
     - AI 초기창업 → STARTUP
     - 부산 한정 → 제외
     - 농업 → 제외
  4. upsert: 같은 pblancId가 두 번 오면 1건이고 `last_seen_at`만 바뀜
  5. 키가 없으면 SKIPPED이고 HTTP를 호출하지 않음
  6. 로그 마스킹: 키 문자열이 로그 메시지에 없음
  7. MCP 도구
     - 권한: COORD만 노출
     - `since` 필터
     - `includeClosed`
     - `limit` 상한
- 실제 API 호출 테스트는 `*IntegrationTest`로 분리한다. 키가 없으면 건너뛴다.
- 클라우드 환경에서는 기업마당에 접속할 수 없다. 그래서 파서는 fixture로만 검증한다. PR에 「실 API 응답 확인은 운영 첫 수집 로그로」라고 적는다.

## 6. 원장님이 하실 일 (코드 밖)

1. 기업마당에서 「정책정보 개방 → API 활용 신청」으로 인증키를 받는다.
2. GitHub 저장소 Settings → Secrets and variables → Actions에 Repository secret `BIZINFO_API_KEY`로 키를 등록한다.
   - 주소: https://github.com/woori73/feel2real-buildit/settings/secrets/actions/new
   - 채팅·MCP·코드에 키를 붙여 넣지 않는다.
3. 다음 운영 배포(`Deploy to EC2`) 때 배포가 이 키를 EC2 `/etc/f2r/env`에 넣고 앱을 재시작한다(값은 로그에 남지 않음).
   - 바로 반영하려면 Actions → Deploy to EC2 → Run workflow(main)로 수동 실행한다.
   - 시크릿이 없으면 배포는 경고만 남기고 env를 건드리지 않는다(수집은 SKIPPED로 기록).

## 7. PR

- 제목: `feat(gov-support): 기업마당 공고 주 2회 수집과 코디 조회 도구`
- 형식은 `docs/CONTRIBUTING.md`를 따른다.
- 검수는 차원연산4가 한다. 머지는 원장님 「머지」 지시가 있을 때만 한다. 커밋·PR에 모델명을 적지 않는다.
