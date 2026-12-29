package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;

/**
 * 「열쇠 한곳」에 넣는 서버 열쇠 목록. 값은 금고(service_keys, AES-256-GCM)가 먼저, 비어 있으면 지금처럼 서버 환경변수.
 *
 * <ul>
 *   <li>{@link Apply#NOW}: 넣거나 바꾸면 다음 호출부터 바로 쓴다(재시작 없음).
 *   <li>{@link Apply#RESTART}: 부팅 때 한 번 읽는 값(로그인 서명·토큰 암호화 키·Google 로그인 등). 다음 재시작부터 쓴다.
 * </ul>
 *
 * <p>환경에 남는 것은 DB 접속 비밀번호와 금고 마스터 키(CODI_VAULT_KEY)뿐이다 — 금고를 여는 데 필요하기 때문이다.
 * 자세한 이유는 docs/codi/KEYS_ONE_PLACE_r1.md.
 *
 * <p>Claude 구독 토큰({@code CLAUDE_CODE_OAUTH_TOKEN}, {@code claude setup-token})은 여기에 없다. F2R은 그 토큰을 받거나 보관·백업·전달하지 않는다 —
 * 원장이 작업자 저장소 GitHub secret에 직접 넣는다(KEYS_ONE_PLACE_r1 「F2R이 보관하지 않는 것」).
 */
public enum ServiceKey {
  ANTHROPIC_API_KEY("Claude 열쇠", "코디·채점·시험지 분석(Claude)", Apply.NOW, null, "ANTHROPIC_API_KEY"),
  CODI_OPENAI_API_KEY("ChatGPT 열쇠", "코디 ChatGPT 대화", Apply.NOW, null, "CODI_OPENAI_KEY_FILE"),
  OPENROUTER_API_KEY("OpenRouter 열쇠", "지금은 쓰지 않음(예전 지피지기 예비 답변)", Apply.NOW, null, "OPENROUTER_API_KEY"),
  NVIDIA_API_KEY("NVIDIA 열쇠", "지피지기 비교용 답변", Apply.NOW, null, "NVIDIA_API_KEY"),
  META_VISION_API_KEY("Meta 사진 읽기 열쇠", "채무 사진·시험지 사진 읽기", Apply.NOW, null, "META_VISION_API_KEY"),
  META_JIPJIGI_API_KEY("Meta 지피지기 열쇠", "지피지기 답변", Apply.NOW, null, "META_JIPJIGI_API_KEY"),
  NEWSTART_CAFE_NAVER_CLIENT_ID("네이버 카페 앱 ID", "카페 글쓰기", Apply.NOW, null, "NEWSTART_CAFE_NAVER_CLIENT_ID"),
  NEWSTART_CAFE_NAVER_CLIENT_SECRET("네이버 카페 앱 비밀", "카페 글쓰기", Apply.NOW, null, "NEWSTART_CAFE_NAVER_CLIENT_SECRET"),
  SNS_META_APP_ID("인스타 앱 ID", "인스타 자동 게시", Apply.NOW, null, "SNS_META_APP_ID"),
  SNS_META_APP_SECRET("인스타 앱 비밀", "인스타 자동 게시", Apply.NOW, null, "SNS_META_APP_SECRET"),
  SMTP_PASSWORD("메일 보내기 비밀번호", "비밀번호 찾기 메일·상담 알림 메일", Apply.NOW, null,
      "ACCOUNT_MAIL_PASSWORD", "NEWSTART_SMTP_PASSWORD"),
  F2R_WORKER_GITHUB_TOKEN("GitHub 열쇠(비공개 작업자 저장소)", "자동 제작 호출·금고 백업", Apply.NOW, null,
      "F2R_WORKER_DISPATCH_TOKEN"),
  JWT_SECRET("로그인 서명 열쇠", "로그인 유지·초대 링크 서명", Apply.RESTART,
      "바꾸면 다음 재시작 때 모든 사람이 로그아웃되고, 보내 둔 학생 초대 링크도 다시 보내야 합니다.", "JWT_SECRET"),
  SNS_TOKEN_KEY_BASE64("인스타 토큰 잠금 열쇠", "연결된 인스타 계정 토큰 보관", Apply.RESTART,
      "지금 서버 값과 같은 값을 넣어 주세요. 다른 값이면 인스타 계정을 다시 연결해야 합니다.", "SNS_TOKEN_KEY_BASE64"),
  NEWSTART_CAFE_TOKEN_KEY_BASE64("카페 토큰 잠금 열쇠", "연결된 네이버 카페 토큰 보관", Apply.RESTART,
      "지금 서버 값과 같은 값을 넣어 주세요. 다른 값이면 카페를 다시 연결해야 합니다.", "NEWSTART_CAFE_TOKEN_KEY_BASE64"),
  GOOGLE_CLIENT_ID("Google 로그인 ID", "Google 로그인", Apply.RESTART,
      "ID와 비밀을 둘 다 넣어야 쓰입니다.", "GOOGLE_CLIENT_ID"),
  GOOGLE_CLIENT_SECRET("Google 로그인 비밀", "Google 로그인", Apply.RESTART,
      "ID와 비밀을 둘 다 넣어야 쓰입니다.", "GOOGLE_CLIENT_SECRET"),
  F2R_PAYMENT_WEBHOOK_SECRET("결제 알림 확인값", "수강료 결제 알림", Apply.RESTART, null, "F2R_PAYMENT_WEBHOOK_SECRET"),
  KICC_VAN_TID("카드 결제 단말기 번호(TID)", "학원비 카드 결제", Apply.RESTART,
      "단말기 번호와 사업자번호를 둘 다 넣어야 켜집니다.", "KICC_VAN_TID"),
  KICC_BUSS_NO("카드 결제 사업자번호", "학원비 카드 결제", Apply.RESTART,
      "단말기 번호와 사업자번호를 둘 다 넣어야 켜집니다.", "KICC_BUSS_NO"),
  OPENAI_API_KEY("OpenAI 열쇠(문제 변형·차트·상담)", "문제 변형·BuildIt 차트·지피지기 Luna", Apply.RESTART, null, "OPENAI_API_KEY"),
  GEMINI_API_KEY("Gemini 열쇠", "문제 생성·BuildIt 차트 조사·코디 음성 대화 시험", Apply.RESTART, null, "GEMINI_API_KEY"),
  ELEVENLABS_API_KEY("ElevenLabs 열쇠", "코디 목소리", Apply.RESTART, null, "ELEVENLABS_API_KEY"),
  ELEVENLABS_WEBHOOK_SECRET("ElevenLabs 통화 알림 확인값", "전화 비서 통화 요약", Apply.RESTART, null, "ELEVENLABS_WEBHOOK_SECRET"),
  BIZINFO_API_KEY("기업마당 열쇠", "정부 지원 공고 모으기", Apply.RESTART, null, "BIZINFO_API_KEY"),
  STUDIO_AGENT_TOKEN("제작소 작업 열쇠", "AI 제작소 작업 세션", Apply.RESTART, null, "STUDIO_AGENT_TOKEN"),
  SNS_WORKER_TOKEN("인스타 그림 작업자 열쇠", "인스타 이미지 GPU 작업자", Apply.RESTART, null, "SNS_WORKER_TOKEN"),
  STUDENT_INVITE_ENCRYPTION_KEY("학생 초대 잠금 열쇠", "학생 초대 링크 보관", Apply.RESTART,
      "지금 서버 값과 같은 값을 넣어 주세요. 다르면 보내 둔 학생 초대 링크를 다시 보내야 합니다.", "STUDENT_INVITE_ENCRYPTION_KEY"),
  CODEF_CLIENT_ID("CODEF 앱 ID", "통장 거래 모으기", Apply.NOW, null, "CODEF_CLIENT_ID"),
  CODEF_CLIENT_SECRET("CODEF 앱 비밀", "통장 거래 모으기", Apply.NOW, null, "CODEF_CLIENT_SECRET"),
  CREFIA_CLIENT_ID("여신협회 앱 ID", "카드 매출 모으기", Apply.NOW, null, "CREFIA_CLIENT_ID"),
  CREFIA_CLIENT_SECRET("여신협회 앱 비밀", "카드 매출 모으기", Apply.NOW, null, "CREFIA_CLIENT_SECRET");

  public enum Apply { NOW, RESTART }

  private final String label;
  private final String usedFor;
  private final Apply apply;
  private final String warning;
  private final List<String> envNames;

  ServiceKey(String label, String usedFor, Apply apply, String warning, String... envNames) {
    this.label = label;
    this.usedFor = usedFor;
    this.apply = apply;
    this.warning = warning;
    this.envNames = List.of(envNames);
  }

  public String label() { return label; }
  public String usedFor() { return usedFor; }
  public Apply apply() { return apply; }
  public String warning() { return warning; }
  /** 금고가 비었을 때 쓰는 기존 환경변수 이름(값을 그대로 쓰는 변수만; 파일 경로 변수는 {@link #fileEnv()}). */
  public List<String> envNames() { return fileEnv() ? List.of() : envNames; }
  /** 금고가 빈 상태에서 서버 설정이 쓰이는지 볼 때 보는 환경변수 이름. */
  List<String> fallbackEnvNames() { return envNames; }
  /** 환경변수가 값이 아니라 값이 든 파일 경로인 열쇠. */
  boolean fileEnv() { return this == CODI_OPENAI_API_KEY; }

  public static ServiceKey parse(String name) {
    try {
      return ServiceKey.valueOf(name == null ? "" : name.strip());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("모르는 열쇠 이름입니다.");
    }
  }
}
