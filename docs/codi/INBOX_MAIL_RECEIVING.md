# 받은 자료함 메일 수신 제안

원장 승인 후 적용할 구성이다. 수신 도메인 예시는 `inbox.feel2real.co.kr`이다. 개인 주소의 로컬 부분은 192비트 난수다. 앱은 수신 도메인을 설정하기 전까지 준비 중으로 표시한다.

## AWS 서울 리전

AWS의 Email Receiving Endpoints 표에서 서울(ap-northeast-2)의 수신 엔드포인트를 확인했다. 전용 하위 도메인의 SES 도메인 자격 증명을 서울에 생성하고 소유권 확인 레코드를 등록한다. [AWS 리전별 SES 수신 엔드포인트](https://docs.aws.amazon.com/general/latest/gr/ses.html)

| DNS 이름 | 유형 | 우선순위 | 값 |
|---|---|---:|---|
| inbox.feel2real.co.kr | MX | 10 | inbound-smtp.ap-northeast-2.amazonaws.com. |
| SES가 도메인 검증 화면에 표시하는 이름 | CNAME 또는 TXT |  | SES가 실제 발급한 검증 값 |

기존 루트 도메인 메일을 계속 받기 위해 새 하위 도메인에만 레코드를 추가한다. [SES MX 설정](https://docs.aws.amazon.com/ses/latest/dg/receiving-email-mx-record.html)

## 수신 공정

1. 수신 규칙의 대상을 위 하위 도메인으로 제한하고 바이러스·스팸 검사를 활성화한다. 첫 작업은 공개 접근이 차단된 서울 S3 버킷의 `raw/`에 원본 저장, 다음 작업은 SES 수신 이벤트로 Lambda 호출이다. S3 ObjectCreated 이벤트에는 SES 검사 결과가 없으므로 사용하지 않는다.
2. 제안 핸들러 `ops/codi-inbox/ses_relay.py`는 봉투 수신자가 하나이고 스팸·바이러스 결과가 모두 PASS일 때만 전달한다. S3 객체 읽기는 이 버킷의 raw 접두사로 제한하고 SES SourceAccount·SourceArn으로 호출자를 제한한다. raw 객체는 하루 후 만료한다.
3. Lambda에는 MAIL_DOMAIN, MAIL_BUCKET, HTTPS RELAY_URL, RELAY_SECRET(Secrets Manager 식별자)을 설정한다. 앱에는 APP_CODIINBOX_MAILDOMAIN 및 APP_CODIINBOX_MAILRELAYKEY에 해당하는 Spring 속성 `app.codi-inbox.mail-domain`, `app.codi-inbox.mail-relay-key`를 설정한다. 32바이트 이상 무작위 공유 키는 원장이 Secrets Manager에 등록한다. 릴레이는 검사 통과한 봉투 수신자·SES 메시지 ID·시각·원본 해시를 HMAC-SHA256으로 인증한다. 요청 본문·수신 주소·서명과 키는 로그에 기록하지 않는다.
4. SES 호출과 람다 실패에 재시도·실패 큐와 건수 알람을 설정한다. 정상 수신 메시지 ID는 재시도해도 한 번만 저장한다. 첨부가 없는 메일과 거부된 메일은 학원 업무를 시작하지 않는다.

메일 한 통은 원본 32 MiB, 첨부 8개, 학원별 한국 날짜 하루 30통까지다. 파일 종류와 실제 바이트 형식을 확인한다. 첨부 중 하나라도 거부되면 해당 메일 전체를 취소한다. 본문은 최대 2,000자까지 일반 텍스트 메모로만 보관한다. 주소 재발급은 같은 학원의 기존 주소를 즉시 무효화하며 그날 사용량을 유지한다. 자체 SES·DNS·S3·Lambda·IAM 변경과 운영 수신 시험은 별도 승인이 필요하다.
