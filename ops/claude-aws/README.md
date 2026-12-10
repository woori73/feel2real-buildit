# Claude Platform on AWS로 바꾸기 (결제를 AWS로)

Anthropic 콘솔 카드 결제가 막혔을 때, Claude 호출을 **AWS 결제**로 돌리는 방법. 코드 기본값은 그대로(direct)이고, 서버 환경변수 3개만 바꾸면 된다.

- 왜 Bedrock이 아닌가: Bedrock은 MCP 연결·웹 검색·웹 문서 열기가 없어 코디가 F2R 도구와 학교 공지 조사를 못 한다(「Claude 능력 그대로」 원칙 위반). Claude Platform on AWS는 Anthropic이 운영하고 기능이 Anthropic API와 같다. 모델 이름도 그대로(`claude-sonnet-5-5` 등).
- 비밀값 없음: API 키 대신 EC2 인스턴스의 IAM 역할을 쓴다. 키를 채팅·파일에 적지 않는다.

## 원장(AWS 콘솔)
1. AWS 콘솔에서 **Claude Platform on AWS**를 구독(AWS Marketplace)하고 워크스페이스를 만든다. 결제는 AWS 계정 결제수단.
2. 워크스페이스 ID와 리전을 확인한다(서비스가 열린 리전).
3. 운영(및 스테이징) EC2 인스턴스의 IAM 역할에 Claude Platform on AWS 호출 권한을 붙인다.

## 서버(`/etc/f2r/env`, systemd EnvironmentFile)
```
ANTHROPIC_BACKEND=aws
AWS_REGION=<리전>
ANTHROPIC_AWS_WORKSPACE_ID=<워크스페이스 ID>
```
재시작 후 코디에 한 마디 → 답이 오면 성공. 403이면 워크스페이스 ID 또는 IAM 권한 확인.

## 되돌리기
`ANTHROPIC_BACKEND` 줄을 지우거나 `direct`로 바꾸고 재시작 → 기존 Anthropic API 키 사용.
