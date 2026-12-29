# A1 블루·그린 무중단 배포 설계 (설계·사전 점검 단계 — 적용 전 승인 필요)

> 상태: **설계 + 읽기 전용 사전 점검 도구만 포함.** 트래픽 전환·기존 앱 종료·운영 DB 변경·새 타깃 그룹·SG/IAM 변경은 별도 승인 전까지 하지 않는다.
> 배경: 2026-10-22 06:24:57~06:25:46 UTC 약 50초 502 — 같은 포트 중지→교체→재시작 구간(단일 앱, 같은 서버).

## 1. 방식 (기존 EC2·ALB 재사용, 추가 EC2 없음)
- 블루=8080(현재 `f2r-app`), 그린=8083(새 유닛 `f2r-app-green`). 배포마다 색을 맞바꾼다.
- 새 JAR를 비활성 색 포트에서 기동 → 로컬 헬스·스모크 → 새 타깃 그룹(`f2r-app-tg-green`) healthy → ALB 443 리스너 **기본 동작만** 새 TG로 변경(원자적). 규칙 우선순위 1(`academy.feel2real.co.kr`→8082)은 건드리지 않는다.
- 이전 앱은 전환 후 5분(스트리밍 요청 상한 280초 + 여유) 유지 후 정상 종료. 문제 시 리스너를 되돌린다(수초).

## 2. 사전 점검 8항목과 현재 판단
| # | 항목 | 코드·설정 근거 | 판단 |
|---|---|---|---|
| 1 | 메모리·JVM 최대 사용 | `-Xmx2048m`, 호스트 7.8GB. 실측은 `a1-precheck`(free·cgroup·VmHWM·jcmd) | 실측 후 확정 |
| 2 | 두 JVM 동시 OOM 위험 | 힙 상한 2×2048MB + 메타스페이스·스레드·임베딩 서버(MemoryMax 2000M)·AcademyCraft·위키 | 게이트 `a1_mem_gate`(가용 ≥2500MB) 필수, 그린 `-Xmx`는 1536m로 낮추는 안 검토 |
| 3 | `@Scheduled` 16건 중복 | 아래 §3 | **그대로 중복 기동 금지** — 스위치 필요 |
| 4 | KIS 웹소켓 중복 | `WemadeKisWebSocket.@PostConstruct`가 키가 있으면 즉시 연결(스위치 없음) | 그린은 키 없이 기동하거나 코드 스위치 필요 |
| 5 | DB 풀·RDS 여유 | Hikari 기본(최대 10, yaml에 설정 없음), RDS max 60, 현재 18 | 중복 시 최대 +10 → 게이트 `a1_conn_gate`(≤40) |
| 6 | Flyway 동시 실행 | prd `flyway.enabled: true, validate-on-migrate`. Flyway는 DB 잠금으로 직렬화 | 같은 SHA면 no-op, **새 마이그레이션이 있으면 그린 기동이 곧 DB 변경** → 추가 전용(expand) 규칙 + 별도 승인 |
| 7 | ALB 기존 연결·스트리밍 | 전환은 새 요청만 새 TG로. 기존 연결은 이전 앱이 계속 처리 | 이전 앱 5분 유지, ALB idle timeout ≥ 300 확인 필요(precheck 출력) |
| 8 | 8083 외부 차단 | SG 인바운드 확인(`a1-precheck`). 그린 TG용 규칙은 **ALB SG에서만** 허용 | 0.0.0.0/0 노출 시 중단 |

## 3. 스케줄러·워커 중복 실행 위험 (코드 기준)
| 작업 | 위치 | 중복 시 위험 | 그린 대기 중 끄는 방법 |
|---|---|---|---|
| 퍼블리싱 워커(10초 폴링) | `PublishingWorker.poll/claimAndProvision` — `findById` 후 상태 변경, 행 잠금·@Version 없음(주석은 "비관적 락") | **같은 작업 이중 처리 가능** | `PUBLISHING_WORKER_ENABLED=false` |
| HWPX 워커(10초) | `HwpxWorker.claim` — 동일 패턴 | 이중 처리 가능 | `HWPX_WORKER_ENABLED=false` |
| 위메이드 수집(평일 16:30, 장중 10분) | `WemadeCollectionScheduler` cron | 중복 수집(DB 중복 적재 여부 미확인), KIS 호출 중복 | 평일 장중·16:20~16:50 KST 회피, 코드 스위치 추가 권장 |
| KIS 웹소켓 | 위 4 | 같은 키 이중 연결 → 한쪽 끊김 | 키 없는 그린(PENDING으로 비활성) 또는 스위치 |
| EASY 수집 02:30 | `easy.collection.cron` | RUNNING 체크 있으나 경합 여지 | `EASY_COLLECTION_CRON=-` |
| 차트 재조사 03:15 | `chart.re-research-cron` | 중복 LLM 호출 | `CHART_RE_RESEARCH_CRON=-` |
| 이벤트 보존 삭제 04:20 | `SiteEventRetentionJob` | 멱등 삭제 | 시각 회피 |
| 공식 업데이트 탐색 11:00/21:00 | 기본 `scheduler-enabled:false` | 없음 | 해당 없음 |
| 영상 정리·업로드 복구 | `transactions.claimNext/claimRecovery`(DB 선점) | 선점 방식이라 낮음 | 확인 완료 후 유지 |
| ALB 통계 워커 | `app.statistics.alb.enabled`(기본 false) | 없음 | 해당 없음 |
| 영상 최적화 | `optimization-enabled:false` | 없음 | 해당 없음 |
| 퍼블리싱 점검 게이트 tick | 프로세스 내 상태 | 프로세스별 독립 | 해당 없음 |

**핵심 한계**: 환경변수로 끈 그린은 전환 후에도 스케줄러가 꺼진 채라 최종 앱이 될 수 없다. 해결책(코드 변경·별도 PR·승인 필요): MySQL `GET_LOCK('f2r-leader')` 기반 **리더 게이트** — 스케줄 작업과 KIS 웹소켓이 리더일 때만 동작, 이전 앱이 내려가면 연결이 닫히며 잠금이 풀려 그린이 수 초 내 승계. 퍼블리싱·HWPX 선점은 `UPDATE … WHERE status='QUEUED'` 원자 갱신으로 바꾼다.

## 4. 헬스체크 권장 (현재: 30초 간격, 정상 2, 불량 3)
| 항목 | 현재 | 권장 | 이유 |
|---|---|---|---|
| interval | 30s | **10s** | 불량 판정 90s→30s, 그린 편입 60s→20s |
| timeout | (precheck로 확인) | **5s** (interval보다 작아야 함) | DB 점검 포함 health의 일시 지연 허용 |
| healthy threshold | 2 | **2** | 편입 20s |
| unhealthy threshold | 3 | **3** | GC·일시 지연 1~2회로 제외되는 플래핑 방지 |
| deregistration delay | (확인) | 구 TG **300s** | 스트리밍 280s 완료 |
- 앱 기동 ≈ 50s, graceful shutdown 30s. 헬스 경로 `/actuator/health`.
- **헬스체크 단축만으로 단일 앱 재시작 502는 없어지지 않는다**: 타깃이 1개뿐이면 ALB는 불량이어도 fail-open으로 보내고, 연결 거부는 즉시 502다. 단축은 감지·편입 시간만 줄이므로 A1 전환과 함께 검증한다. 변경은 TG 속성 수정이라 승인 후 적용.

## 5. 리허설(8083, 전환 없음) 조건 — 모두 충족해야 실행
1. `a1-precheck` 게이트 PASS(가용 메모리 ≥2500MB, 예상 DB 연결 ≤40, 8083 free, 8083 외부 노출 없음).
2. **같은 JAR(운영 SHA `2bed3918`)** 사용 → Flyway 대기 마이그레이션 없음(no-op).
3. 환경: `PUBLISHING_WORKER_ENABLED=false`, `HWPX_WORKER_ENABLED=false`, `EASY_COLLECTION_CRON=-`, `CHART_RE_RESEARCH_CRON=-`, KIS 키 미주입(또는 코드 스위치), `SERVER_PORT=8083`.
4. 시각: 평일 장중(09:00~15:40 KST)·16:20~16:50·02:20~04:30 회피.
5. 흐름: 기동 → 로컬 `/actuator/health` UP → 종료. ALB·SG·DB 변경 없음, 소요 ≤3분.
6. 기동 시 `ApplicationReadyEvent` 시드(`WemadeSeedService`, `ChartInitialPublicationRunner` 등)는 데이터 존재 확인 후 건너뛰는 멱등 구조이고 운영 앱이 재시작할 때마다 이미 같은 방식으로 실행된다(`WemadeSeedService.loadPrices`·차트 publication은 확인, 나머지 시드의 멱등성은 리허설 전 재확인). 알려진 잔여 위험: 기동 중 DB 연결 약 10개 추가, 2~4항 스위치를 놓치면 중복 실행.

## 6. 비용
A1: 추가 EC2 없음, 타깃 그룹·리스너 변경 무료, 헬스체크 증가분 무시 가능 → 월 약 $0. 서버 2대 롤링(C안)은 별도 승인.

## 7. #860 보안 보완 및 검수 인계 (2026-10-22)

- 호스트는 `a1-precheck.py`가 조회한다. `ps`는 RSS/스레드/프로세스 종류만 읽고 인자·PID·사용자명을 출력하지 않는다. systemd는 상태/메모리/재시작 정책만 조회한다. `ExecStart`, 유닛 원문, 환경값, 환경파일 경로는 조회·출력하지 않는다. JVM 인자도 정확한 숫자형 Xms/Xmx만 내부 파싱하며 외부 SSM 투영에서는 제외한다.
- DB 호스트·사용자·DB명·비밀번호는 `/dev/shm` 우선(불가하면 OS 임시 디렉터리)의 0700 디렉터리/생성 시점부터 0600 파일에만 쓴다. SQL은 stdin, 연결 설정은 `--defaults-file`로 전달한다. DB명·계정별 집계 및 클라이언트 오류 원문은 출력하지 않는다. 세션/트랜잭션은 READ ONLY, SELECT/SHOW 후 ROLLBACK한다.
- 성공·오류·시간 초과·SIGTERM/SIGINT에서 임시 파일을 정리한다. SIGKILL/호스트 전원 상실은 어떤 프로세스도 finally 실행을 보장할 수 없다. RAM 저장소 우선으로 디스크 잔존을 줄이며, 강제 종료 뒤 tmpfs 잔존이 있으면 운영자가 승인된 절차로 확인해야 한다. 이를 자동 청소하는 운영 변경은 이 PR에 없다.
- `a1-aws-precheck.py`는 AWS 응답을 메모리에서 처리하고 숫자/고정 enum만 출력한다. EC2/RDS 이름·ARN·IP·SG ID·태그·스냅샷 이름은 로그에 남기지 않는다. RDS는 실행 내 정렬 순서 db1/db2/db3 별칭이며 서로 다른 실행 사이 영속 식별자로 쓰면 안 된다. 8083 IPv4/IPv6/포트범위/ALB SG 외 출처를 개수로 보고한다.
- SSM 명령에는 저장소의 고정 진단 코드만 base64로 포함된다(암호화 수단이 아님). 비밀값을 명령에 보간하지 않는다. 원격 코드 임시 디렉터리는 umask 077 및 EXIT/TERM/INT/HUP trap으로 정리한다. SSM stdout 생성 단계와 GitHub 출력 단계 모두 허용 필드를 제한하며 stderr 원문은 버린다. SSM 자체 명령 이력/관리 로그는 AWS 정책에 따라 남는다. 이 PR은 보존 설정·로그 삭제를 변경하지 않는다.
- 12개 보안 회귀 테스트: 비밀 canary, argv/SQL 분리, 파일·디렉터리 모드, 정상/실패/timeout/실제 OS SIGTERM 정리, systemd/DB/SSM 주입, AWS 오류, IPv6/범위 SG, 전체 AWS→SSM 투영. 기존 게이트 8건 유지. 실제 운영 실측은 **독립 Claude 검수·병합 승인·병합 후** `a1-precheck`만 실행한다.
- RDS 14일 지표는 사용 근거 일부이며 미사용 판정 자체가 아니다. 실제 청구 비용은 이 도구가 조회하지 않아 `not-measured`로 표시한다. 별도 승인된 청구 자료 대조 없이 가격/절감액을 확정하지 않는다. 읽기 API/SSM/CloudWatch 조회량에 따른 기존 AWS 과금 가능성이 있고 신규 리소스·유료 AI 호출은 없다.
- Claude 검수: 최신 HEAD CI 확인, canary 테스트와 코드 확인, main 병합이 Build Check→자동 배포를 유발하는 현행 워크플로인지 반드시 확인. 사용자는 #860 병합 승인과 운영 배포 승인을 구분했으므로, 자동 배포 조건이 남아 있으면 **진단 PR 병합만으로 운영 배포되지 않도록 별도 조치/승인 전 병합 금지**.

## 8. 2026-12-29 재점검 (원장 「멈춤 없는 배포 준비」)

배포 한 번에 80~96초 멈춘다(`service_gap_seconds` 최근 6회). 읽기 전용 `a1-precheck` 실측(09:27 UTC, 실행 52491057436):

| 항목 | 값 | 판단 |
|---|---|---|
| 메모리 | 전체 7,819MB, 쓸 수 있음 4,786MB, 앱 실사용 1,391MB(최고 1,468MB), 스왑 0, 7일간 OOM 0 | PASS(기준 2,500MB). 둘을 함께 켜도 약 3GB 남는다 |
| DB 연결 | 현재 18, 최고 30, 상한 60 | 풀 10을 더해 28 — 기준 40 안. 도구의 게이트는 앱 지표가 공개돼 있지 않아 FAIL로 나온다 |
| 8083 | 비어 있고 외부에 열려 있지 않음 | PASS |
| 배포 역할의 ALB 권한 | 전부 없음 | §1대로 리스너를 바꾸려면 권한 추가 승인이 필요하다 |

### 예약 작업 (§3을 대신한다)
- `@Scheduled`가 16개에서 56개로 늘어 환경변수로 하나씩 끄는 방법은 쓸 수 없다. 맡은 서버 한 대(`infrastructure/lead/ServerLead`, MySQL `GET_LOCK('f2r-lead')`)에서만 돈다. 잠금을 쥔 서버가 꺼지면 몇 초 안에 다른 서버가 이어받는다.
- 기본은 「맡은 서버만」이다. 그 서버의 메모리나 붙어 있는 연결을 다루는 작업에만 `@EachServer`를 붙인다. 새 예약 작업을 만들 때 이 기준으로 정한다.
- 간격 작업이 기다리는 동안 건너뛴 것은 이어받자마자 한 번 돈다(배포가 한 시간보다 잦아도 한 시간 간격 작업이 빠지지 않는다). 시각이 정해진 작업은 그 시각에 맡고 있던 서버가 한다.
- 시세 웹소켓·자동 모의 매매·지난 시세 받기는 `ServerLead.Gained` 뒤에 시작한다.
- 스위치 `APP_SERVER_LEAD_ENABLED`(기본 false). 꺼져 있으면 한 대일 때와 같다. **리허설 전에 지금 서버가 먼저 true로 켜져 있어야 한다**(안 그러면 두 서버가 모두 맡는다).

### 전환 전에 더 볼 것
- 휴대폰·PC 코디 웹소켓은 앞 서버에 붙어 있다. 요청이 새 서버로 가면 「연결 안 됨」으로 보이므로, 전환하자마자 앞 서버의 웹소켓을 끊어 새 서버로 다시 붙게 한다.
- 대화 맥락·확인 대기 등 메모리에만 있는 상태는 지금 재시작처럼 옮겨 가지 않는다.
- 새 Flyway 마이그레이션은 앞 서버가 도는 동안 적용된다. 칸을 더하는 변경만 하고, 지우거나 이름을 바꾸는 것은 다음 배포로 나눈다.
- ALB idle timeout은 180초다. 새 ALB 권한 없이 하려면 호스트 안에서 8080을 받아 색을 바꾸는 방법(nginx)도 견준다.

### 로컬 두 대 시험 (2026-12-29)
같은 MySQL에 앱 두 대(8098·8099)를 스위치를 켜고 띄웠다. 첫째가 맡는 동안 둘째는 맡지 않았고 두 대 모두 화면을 200으로 내보냈다. 첫째를 끄자 2초 뒤 둘째가 맡았고, 둘째의 응답은 계속 200, ERROR 로그 0줄이었다.
