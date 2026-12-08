# 코디 클라우드 브라우저 워커

학원마다 전용 Fargate 작업을 둔다. EventBridge Scheduler가 분 단위로 실행하고 컨테이너는 승인된 작업 한 건만 가져온 뒤 종료한다. 대기열 조회만 하고 끝나는 실행에도 Fargate 요금이 발생한다. 월 조회 기간은 승인일 기준 한국 시간으로 고정한다.

## 사이트 구성

실제 로그인 뒤 화면을 확인한 사이트의 아래 항목을 검토해 `CODI_SITE_CONFIG_JSON`에 넣는다. Fargate는 `SiteConfigParameterArn`으로 배포 환경의 값을 받는다. 서버에서 지정한 공식 사이트의 HTTPS 주소만 받는다. 계정은 금고에서 해당 사이트 코드로 등록한다.

| 작업 키 | 공식 사이트 | 결과 |
| --- | --- | --- |
| `CARD_SALES` | 여신금융협회 | 월 합계와 카드사별 표, 카드번호가 보이면 끝 4자리 |
| `SHINHAN_USAGE` | 신한카드 | 월 합계·건수 CSV |
| `KB_USAGE` | KB국민카드 | 월 합계·건수 CSV |
| `HOMETAX_FILL` | 홈택스 | 승인 카드의 귀속기와 네 금액 입력 후 종료 |

- 공통 키는 `origins`, `loginUrl`, `workUrl`, `user`, `password`, `signIn`, `logged`, `ready`, `postRules`다. `challenge`에는 사이트별 인증·보안 프로그램 화면의 셀렉터를 넣고, `loginFailed`에는 로그인 실패 표식을 넣을 수 있다. `postRules`의 각 규칙에는 로그인·읽기 조회에 필요한 `url`을 정확히 지정한다. 여러 기능을 공유하는 URL에는 `actionIdSource`(`query` 또는 URL 인코딩 `form`)와 검토한 `actionIds`를 지정한다. `wqAction.do`는 actionId 없는 규칙으로 등록할 수 없다. 등록되지 않은 값과 중복·누락된 값은 차단한다.
- 월 조회는 `from`, `through`, `query`, `resultReady`, `total`을 지정한다. `resultReady`는 요청한 기간의 새 결과가 표시된 경우에만 나타나는 표식이어야 한다. 매출은 `rows`, `issuer`, `amount`, 필요 시 `cardNumber`를 지정한다. 카드사 이용내역은 `count`를 지정한다.
- 홈택스는 `filingPeriod`, `reviewBoundary`, `fields`의 `salesSupply`, `salesVat`, `purchaseSupply`, `purchaseVat`를 지정한다. 귀속기 표식은 확정된 폼에서 `YYYY-H1` 또는 `YYYY-H2`로 확인할 수 있어야 한다. 마지막 제출 요청 경로는 허용 목록에 넣지 않는다. 실제 사이트의 임시저장 여부는 사이트 동작으로 확인한다. 코디 작업 종료 시 브라우저가 닫힌다.

서버의 사이트 호스트는 아래 환경변수로 지정한다. 같은 값은 임대 응답에 포함되며 워커는 해당 호스트 아래에서만 브라우저를 연다.

| 작업 | 환경변수 |
| --- | --- |
| `CARD_SALES` | `CODI_CLOUD_BROWSER_CARD_SALES_HOST` |
| `SHINHAN_USAGE` | `CODI_CLOUD_BROWSER_SHINHAN_USAGE_HOST` |
| `KB_USAGE` | `CODI_CLOUD_BROWSER_KB_USAGE_HOST` |
| `HOMETAX_FILL` | `CODI_CLOUD_BROWSER_HOMETAX_FILL_HOST` |

## 승인과 종료

워커는 임대 후 `/approvals`를 호출하고 APPROVED 상태의 승인 ID로만 로그인 기록을 연다. 비밀번호가 필요하면 `/approvals`를 다시 호출한다. 같은 작업과 사이트의 승인을 재사용하므로 승인 카드는 한 장만 뜬다. PENDING이면 3초마다 최대 12분간 상태를 확인한다. DENIED 또는 EXPIRED가 되면 「승인을 기다려요」로 끝낸다. 정상 처리나 오류, 18분 제한, 중단 신호를 받으면 브라우저를 정리하고 `jobs/{id}/finish`로 결과를 보낸다. 종료 통지가 HTTP 오류나 연결 오류로 실패하면 짧은 제한 안에서 FAILED로 한 번만 다시 보낸다. 작업별 로그인 유지 거절은 종료 처리에서 반영한다. 강제 종료나 서버 미도달로 통지를 못 받으면 서버가 임대 만료 작업을 FAILED로 닫는다. 같은 작업은 재임대하지 않는다.

## AWS 시험 배포

1. 사이트당 가짜 계정부터 작업과 승인 화면을 확인한다. 실제 사이트 세션·카드사별 합계·홈택스 귀속기·OTP 중단을 확인한 뒤 해당 사이트 구성을 확정한다.
2. 코디 기억 설정에서 학원별 클라우드 열쇠를 발급하고 그 학원 전용 AWS Secrets Manager 시크릿으로 저장한다. 같은 화면에서 연결을 해제할 수 있다.
3. `fargate-egress.yml`을 먼저 배포한다. 워커 전용 VPC의 인터넷 트래픽은 Network Firewall과 NAT를 지나간다. 정확한 F2R·검토 사이트 이름은 `AllowedSiteDomains`에 넣고 AWS 엔드포인트용 이름은 `PrivateServiceDnsDomains`에 넣는다. DNS 기본 차단과 TLS 도메인 허용을 각각 검증한다. AWS 서비스 호출에는 전용 VPC 엔드포인트를 사용한다.
4. 배포 환경에서 `PLAYWRIGHT_IMAGE` 빌드 인자로 잠금 파일과 같은 버전의 공식 Playwright 이미지를 지정한다. ECR 이미지 다이제스트, F2R HTTPS 시작 주소, 학원별 열쇠, 사이트 설정 파라미터, 송신 제한 스택 이름을 `fargate.yml`에 넘긴다. 실행 역할은 해당 이미지, 학원별 시크릿, 설정 파라미터, KMS로 암호화한 스택 로그 그룹을 사용한다.
5. 시험 서버에서 `CODI_CLOUD_BROWSER_ENABLED=true`를 켜고 스케줄을 활성화한다. 비루트 Chromium 샌드박스 기동과 사이트별 동작을 확인한다. 예약 실행의 실패는 ECS 종료 상태로 확인할 수 있다.
6. 원장 PC를 끄고 코디에서 월 카드매출 조회 카드 승인 한 번으로 결과가 도착하는지 확인한다.

## 검증

```sh
npm ci
npx playwright install chromium --only-shell
npm test
```

테스트는 루프백 가짜 사이트, 가짜 금고와 대기열만 사용한다. 브라우저 패키지가 설치된 시험 환경은 `TEST_CHROMIUM_EXECUTABLE`로 Chromium 경로를 지정할 수 있다. 앱 안에서는 「휴대폰 확인 필요」가 대화 결과 링크 옆과 작업 페이지에 표시된다. 푸시와 원격 넘겨받기는 후속 단계다.
