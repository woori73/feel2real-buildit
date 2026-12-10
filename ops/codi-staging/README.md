# 코디 Android 시험 서비스

연산4의 비-main 배포 워크플로는 같은 커밋에서 빌드한 JAR와 이 디렉터리의 두 파일을 사용한다. EC2의 JVM은 Java 21이다.

| 파일 | 설치 위치 | 소유권·권한 |
| --- | --- | --- |
| SHA를 확인한 서버 JAR | `/opt/f2r-codi-staging/app.jar` | root 소유, 서비스가 읽을 수 있게 설치 |
| `start-codi.py` | `/opt/f2r-codi-staging/start-codi.py` | root 소유, 0644 |
| `codi-staging.service` | `/etc/systemd/system/codi-staging.service` | root 소유, 0644 |
| 스테이징 비밀 파일 | `/etc/f2r-codi-staging/runtime.env` | root 소유, 0600 |

기존 Publishing Staging의 setup·db-setup 단계는 서비스 및 환경 파일을 다시 쓴다. 코디 배포에서는 그 단계 대신 위 서비스 정의를 사용한다. `systemctl cat codi-staging.service`로 기존 drop-in까지 확인한다. 서비스에는 운영 `/etc/f2r/env`와 Publishing용 `/etc/f2r/staging.env`를 연결하지 않는다.

## 런타임 설정

`runtime.env`에 다음 값만 넣는다. 비밀번호와 JWT 키는 비밀 채널에서 생성·관리한다.

| 변수 | 값 |
| --- | --- |
| `CODI_DB_HOST` | 시험 DB 호스트 |
| `CODI_DB_PORT` | MySQL 포트. 생략하면 3306 |
| `CODI_DB_PASSWORD` | 전용 DB 사용자 `codi_staging`의 비밀번호 |
| `CODI_JWT_SECRET` | 운영과 별도로 생성한 무작위 서명 키. 최소 32바이트 |

런처는 위 값만 JVM에 전달하고 JAR 내부의 `config/application-codi-staging.yaml`을 단독으로 로드한다. DB 이름은 `feel2real_codi_staging`으로 고정된다. 전용 사용자는 이 스키마에만 마이그레이션·앱 실행 권한을 갖도록 구성한다. 실제 DB에서 `SHOW GRANTS FOR CURRENT_USER`와 운영 스키마에 대한 `USE` 거부를 확인한다. 전체 서버 권한과 운영 DB 계정은 사용하지 않는다.

Flyway는 `db/migration`과 코디 시험 전용 `db/codi-acceptance-seed`를 적용한다. 후자는 `feel2real_codi_staging`에서 시험 원장에게 연결된 기존 가명 학생의 채점 대기 자료 한 건만 준비한다. 학생 46은 제외하며 시험용 MySQL CLI 비밀번호는 필요 없다. 일반 마이그레이션 경로에는 V2·V910 등 초기 로그인 계정을 만드는 마이그레이션이 있다. 외부 접근을 열기 전에 스테이징의 초기 계정을 점검하고 기본 비밀번호를 무효화한 뒤 가명 시험 계정을 제공한다. 운영 DB 백업이나 운영 학생 자료를 가져오지 않는다.

### 가명 시험 계정

로컬 로그인 검증에 사용한 앱 ID는 `codi-env-pilot`이다. EC2 시험 DB에서 이 ID와 가명 학원에 대한 원장 권한을 먼저 확인한다. 없으면 시험 DB에만 가명 학원·원장 계정을 준비하고 임의 비밀번호를 비밀 채널로 전달한다. DB 접속 사용자 `codi_staging`은 앱 로그인과 별개다.

### 외부 연동과 비밀

JVM에는 위 네 환경 값과 런처의 고정값을 전달한다. M1이 활성화되면 전용 설정과 자격 증명 파일 경로 두 개가 추가된다. 운영 환경 파일, 결제 웹훅 키, 카카오 OAuth 비밀 및 토큰, 카페 OAuth 비밀 및 저장 토큰 키, 문자 발송 설정, SMTP 자격 증명, 공용 Claude API 키와 AWS 키는 가져오지 않는다. 프로필은 결제, 접수 SMS·메일, 카페, 공용 Claude 모델, MCP, 출판 워커를 비활성화한다. 가명 DB와 전용 저장 디렉터리에는 운영 발송 자격 증명을 복사하지 않는다.

### M1 자유대화 개통

`20-m1-chat.conf.example`은 코디 자유대화만 켜는 systemd drop-in이다. 전용 콘솔 키를 스테이징 비밀 저장소에서 호스트의 `/etc/f2r-codi-staging/secrets/codi-anthropic-key`에 root 소유 0600으로 공급하고 drop-in을 `/etc/systemd/system/codi-staging.service.d/20-m1-chat.conf`에 설치한다. systemd의 `LoadCredential`가 서비스 전용 읽기 파일을 제공한다. 런처는 JVM에 해당 경로를 전달한다. 키 값은 JVM 환경·명령행·로그·APK에 넣지 않는다. 글로벌 `anthropic.enabled`는 false를 유지한다.

스테이징 호스트의 기존 `10-net.conf`에는 DB·ALB·DNS 허용값이 들어 있다. M1 drop-in은 Anthropic이 공표한 **API 수신(ingress) CIDR**만 추가한다. 설치 시점의 공식 목록과 대조한다. VPC egress도 그 목적지 TCP 443을 허용해야 한다. `IPAddressDeny=any`를 유지한다. systemd 주소 필터에는 DNS 이름이나 포트 조건을 쓸 수 없다. 공급자의 주소가 바뀌면 새 주소 범위를 검토해 갱신한다. [Anthropic IP 주소 안내](https://platform.claude.com/docs/en/api/ip-addresses)

호스트 설정을 반영한 뒤 권한이 있는 가명 계정으로 `/codi`에서 일반 질문 한 건을 보내 실제 답변을 확인한다. 서버 헬스와 로그인만으로는 공급자 키·잔액·TLS 연결을 확인할 수 없다. 키·주소 미구성 시 활성화 drop-in을 설치하지 않으면 기존 스테이징을 기동할 수 있다. 롤백은 해당 drop-in 및 추가한 VPC 허용 규칙을 제거하고 systemd를 daemon-reload한 뒤 서비스를 재시작한다.

## 호스트와 연결

RDS 장애 조치 등으로 엔드포인트의 IP가 바뀌면 `10-net.conf`의 기존 RDS 허용값(`10.0.12.13/32`)을 새 주소의 `/32`로 교체하고, `daemon-reload` 후 `codi-staging.service`만 재시작해 8083의 `/actuator/health`가 `UP`인지 확인한다.

기동 직전 호스트에서 `ss -ltn 'sport = :8083'`로 리스너가 없는지 확인한다. 이미 점유된 경우 기동을 보류한다. 내부 시험용 systemd drop-in에는 DB·DNS와 내부 검증에 필요한 루프백 주소만 허용한다. 내부에서 `http://127.0.0.1:8083/actuator/health` 및 `/codi`를 확인한다. Secure 쿠키를 사용하는 로그인은 같은 8083 백엔드로 연결되는 내부 TLS 경로에서 검증한다. 실제 앱 DB 세션의 `SELECT DATABASE()` 결과와 로그인 후 코디 화면이 확인된 뒤 외부 연결을 진행한다.

- 타깃 포트는 8083, 헬스 체크는 `/actuator/health`다. 전용 HTTPS 호스트의 루트에서 JAR에 포함된 코디 화면·정적 파일·API를 함께 제공한다. 앱 진입점은 `/codi`다.
- 8083 인바운드는 ALB 보안그룹으로 제한한다. 앱은 이 경로의 전달 헤더를 이용해 HTTPS 로그인 복귀 주소를 만든다. 스테이징 JWT 쿠키는 `STAGING_ACCESS_TOKEN`이고 Secure·HttpOnly·호스트 전용이다.
- 서비스는 자체 상태 디렉터리와 임시 디렉터리를 사용한다. 주소 필터의 기본값은 `IPAddressDeny=any`다. 호스트별 systemd drop-in의 `[Service]`에서 ALB 노드가 사용하는 서브넷, 시험 DB 주소 및 필요한 VPC DNS 리졸버 주소만 `IPAddressAllow=`로 추가한다. 이 설정은 송수신 양쪽에 적용된다. 공유 서브넷에서는 타깃 보안그룹의 ALB 소스 제한도 필요하다. EC2의 systemd/cgroup이 해당 필터를 지원하는지 서비스 로그에서 확인한다.
- `codi-staging` 프로필에서는 예약 작업을 등록하지 않는다. 공용 Claude·결제·MCP·출판 워커는 꺼진다. AcademyCraft 게이트웨이 비밀을 제공하지 않으면 학원 API는 503으로 응답한다. M1 자유대화는 AcademyCraft를 호출하지 않는다.

개통 검수 시 `https://codi-staging.feel2real.co.kr/codi`에서 로그인, 새싹 마스코트와 자유대화 답변을 확인한다. 로그인 직후 쿠키와 API Origin이 스테이징 호스트 범위인지 확인한다.


## M2 학원 업무의 AcademyCraft 연결

M2-a 안내문에서 원장 권한 확인이 503이면 다음 세 조건을 확인한다.

1. 같은 호스트 127.0.0.1:8082의 AcademyCraft 상류가 정상 응답한다.
2. 상류와 코디에 동일한 32바이트 이상의 시험 게이트웨이 시크릿을 설정한다. 코디에는 전용 파일을 root:root 0600으로 준비하고 `30-academy-gateway.conf.example`을 unit drop-in으로 설치한다. 런처는 해당 systemd credential만 `ACADEMYCRAFT_GATEWAY_SECRET`으로 JVM에 전달한다. 단순히 runtime.env에 임의의 환경변수를 추가하면 허용 목록에서 제거된다.
3. codi-env-pilot 계정의 학원 소유 연결이 실제 ACADEMY_OWNER 컨텍스트로 반환된다.

이 런처 파일과 drop-in을 적용한 뒤 systemctl daemon-reload 및 codi-staging.service만 재시작한다. 현재 JAR와 APK를 사용한다. 키 원문과 요청 인증 헤더는 출력하지 않는다. 원장 컨텍스트 확인 뒤 실제 안내문 preview→승인→저장→월 사용량을 시험한다.


## 외부 MCP 학원 업무 시험 (운영 개방과 별도)

새 JAR와 같은 커밋의 `start-codi.py`를 함께 설치한다. 기본은 MCP OFF다. 전용 시험 DB·REA 시크릿·127.0.0.1:8082 상류·시험 원장의 실제 학원 소유 및 김민수 2명은 보존한다. 운영 `/etc/f2r/env`는 수정하지 않는다.

`runtime.env`의 명시적 시험 설정:

```dotenv
CODI_MCP_ENABLED=true
CODI_MCP_TUTOR_USER_IDS=5
CODI_MCP_TRUSTED_PROXIES=127.0.0.1/32,10.0.1.147/32,10.0.2.225/32
APP_MCP_ALLOWED_SCOPES="coord:draft parent-notice:draft offline_access"
CODI_MCP_REDIRECT_URIS=https://claude.ai/api/mcp/auth_callback
```

프록시 주소 예시는 현재 `20-alb.conf`에 허용된 ALB 노드와 루프백이다. 배포 직전 실제 허용 노드를 대조하고 IP 변경 시 함께 갱신한다. 전역/공인 주소 범위는 런처가 거부하며, framework 전달 헤더를 쓰면서 신뢰 주소가 없으면 MCP는 503으로 차단한다.

`5`는 배포 직전 DB에서 `codi-env-pilot`의 현재 user_id·TUTOR·활성 소유 학원과 business 링크를 확인한 경우에만 쓴다. ChatGPT 시험은 커넥터 관리 화면에 표시된 정확한 callback URI를 위 목록에 쉼표로 추가한다. wildcard나 임의 외부 callback은 허용하지 않는다. issuer/resource는 `https://codi-staging.feel2real.co.kr`와 `/mcp`, 내부 위임 포트는 8083이다. 기존 OAuth 연결의 권한은 자동 확장되지 않으며 시험 원장이 별도로 동의해야 한다.

배포 전 기존 JAR·런처·runtime.env·drop-in을 백업하고 해시를 확인한다. `codi-staging.service`만 재시작한다. 헬스 200, OAuth metadata의 위 세 scope, 동의 없는 도구 호출 거부, 시험 원장 OAuth/PKCE, 반 없는 동명이인 2명 선택, 출결·채점·수납의 초안까지 무기록을 확인한다. 사용자 동의 후 각 confirm의 planHash/만료/소유권 재검사와 1회 기록을 시험 DB에서 검증한다. 다른 원장·사업체·작업 ID와 회수된 소유권은 거부돼야 한다. 안내문은 초안 저장까지만, 외부 발송은 없다. 운영 scope 확장은 보안 승인 후 별도 작업이다.

중단은 `CODI_MCP_ENABLED=false`로 재시작한다. 원장 ID를 허용 목록에서 빼도 기존 grant의 coord:draft가 실행 시 제거된다. 롤백 시 원래 JAR·런처·환경 파일을 함께 복구하고 기존 REA 연결·시험 DB/소유권·학생 링크를 다시 확인한다.

### 수용 시험용 내신 Wiki

별도 서비스 `codi-staging-wiki`는 시작할 때마다 전용 임시 디렉터리에 SQLite DB를 만들고, 시험 원장의 개인 공간에 학교 프린트 한 건을 넣는다. 조회 조건은 **다온시연중학교(가명) / 2 / 2026 / 2 / 기말 / 영어**다. 자료에 적힌 범위는 3과 비교급과 4과 미래 표현이다. 학교 공지 검색 결과와 구별하기 위해 자료 제목에 ‘시연용’을 붙였다.

시험 호스트에서 서비스를 설치할 때의 절차다.

1. 검증된 커밋의 `ops/codi-staging/wiki`, `problem-generator/wiki-backend-src`를 같은 디렉터리 구조로 `/opt/f2r-codi-staging-wiki/`에 설치한다. 그 위치에서 `python3 -m venv venv`, `venv/bin/pip install -r problem-generator/wiki-backend-src/requirements.txt`를 실행한다.
2. `/etc/f2r-codi-staging/wiki-pilot.env`에 `CODI_STAGING_PILOT_ID`를 시험 앱이 확인한 `codi-env-pilot` 원장의 숫자 사용자 ID로 설정한다. 시험 전용 Wiki 서명 키는 `/etc/f2r-codi-staging/secrets/wiki-identity`에 root 소유, 모드 0600으로 준비한다. 나중에 앱과 연결할 때 시험 앱의 `app.wiki.identity-secret`과 같은 시험 전용 키를 쓴다.
3. `sudo install -m 0644 ops/codi-staging/wiki/codi-staging-wiki.service /etc/systemd/system/`, `sudo systemctl daemon-reload`, `sudo systemctl start codi-staging-wiki`를 실행한다. 같은 호스트에서 `curl --fail http://127.0.0.1:18083/api/health`로 확인한다. `sudo systemctl stop codi-staging-wiki`로 종료하면 시험 DB가 정리된다.

수용 시험 5번은 기존 결정대로 `CODI_STAGING_WIKI_URL`을 비워 둔 채 공식 공지 출처와 인강 승인 카드를 검증한다. 격리 Wiki 자체의 요청 검증은 저장소 루트에서 `python -m unittest discover -s ops/codi-staging/wiki -v`로 실행한다.

### 코디 에이전트 시험 학원

시험 원장 `codi-env-pilot`의 F2R 학원을 시험 DB에서 확인한 뒤 전용 서비스에 `CODI_APP_PILOT_ACADEMY_ID` 한 개를 지정한다. 새 런처는 이 값으로 코디 앱 학원 허용 목록을 설정한다. 로그인할 때 원장 권한과 학원 연결을 다시 확인한다.

### 시험 MCP 외부 수신

Anthropic MCP 커넥터의 발신 IPv4 범위는 2026-12-07 확인 기준 `160.79.104.0/21`과 `153.61.208.0/20`이다. 변경 전 공식 Outbound 표를 다시 확인한다. HTTPS 리스너와 WAF에서 출발지 CIDR, 시험 호스트, 경로(`/mcp`, `/.well-known/oauth-*`)가 모두 맞는 요청만 기존 시험 대상 그룹에 전달한다. 서버에서 API를 호출하는 방향은 위 M1 drop-in을 따른다. [Anthropic IP 주소](https://platform.claude.com/docs/en/api/ip-addresses) · [MCP 커넥터](https://platform.claude.com/docs/en/agents-and-tools/mcp-connector)

### ⑤·⑥ 가명 학원 리허설

기존 8083 MCP 시범 원장과 단일 학원 설정에서 `CODI_DEMO_CARDS=true`일 때만 두 카드를 켠다.
카카오 공유에는 시험 도메인에 등록한 JavaScript 키를 `CODI_DEMO_KAKAO_JS_KEY`로 지정한다.
시험 DB에서 `ops/codi-staging/demo-payment-fixture.sql`을 적용하면 해당 월의 가명 학생·예시 청구가 준비된다.
코디에서 만든 영어 5문항을 게시 승인한 뒤 시연 학원 시험 목록에서 확인한다.
결제 안내 카드를 열고 원장이 카톡 수신자를 고르면 학부모 역할 참가자가 1,200원 시험 결제를 완료한다.
같은 달에 다시 준비 SQL을 실행해도 완료한 시험 납부 기록은 보존된다.
