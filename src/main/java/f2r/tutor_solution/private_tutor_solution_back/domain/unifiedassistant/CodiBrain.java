package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 코디 답변 모델 스위치(원장 결정 2026-12-10, docs/codi/CODI_MODEL_POLICY_r1.md §3-1).
 *
 * <p>세 자리(자유대화·일반 업무·학원 핵심 업무)마다 공급자(openai|claude)와 공급자별 모델이 있다.
 * codi.default-brain(CODI_DEFAULT_BRAIN)은 세 자리를 한 번에 정하는 지름길이고, 자리별 공급자(CODI_CHAT_PROVIDER 등)를
 * 적으면 그 값이 이긴다. 화면에서 Claude/ChatGPT를 직접 고르면 그 턴은 모든 자리가 그 공급자다.
 */
@Component
final class CodiBrain {
  static final String CLAUDE = "claude";
  static final String CHATGPT = "chatgpt";
  static final String OPENAI = "openai";

  /**
   * CHAT=예전 자유대화 자리(2026-12-11 원장 결정으로 대화 턴은 더 이상 이 자리를 먼저 거치지 않는다. 공급자·모델 설정만 남음),
   * LIGHT=일반 업무·백그라운드·학생 공부, WORK=학원 핵심 업무·사진·비서 비교(학생도 자기 자료로 쓴다).
   */
  enum Tier { CHAT, LIGHT, WORK }

  /** first: 이 턴을 받는 자리. escalation: 지금은 늘 first와 같다(가벼운 첫 단계 없음, 원장 결정 2026-12-11). */
  record Route(Tier first, Tier escalation) {}

  private final String defaultBrain;
  private final String chatProvider;
  private final String lightProvider;
  private final String workProvider;
  private final String claudeChat;
  private final String claudeLight;
  private final String claudeWork;

  @Autowired
  CodiBrain(@Value("${codi.default-brain:chatgpt}") String defaultBrain,
      @Value("${codi.tier.chat.provider:}") String chatProvider,
      @Value("${codi.tier.light.provider:}") String lightProvider,
      @Value("${codi.tier.work.provider:}") String workProvider,
      @Value("${codi.claude.chat-model:claude-haiku-5-5}") String claudeChat,
      @Value("${codi.claude.light-model:claude-sonnet-5-5}") String claudeLight,
      @Value("${codi.claude.work-model:claude-sonnet-5-5}") String claudeWork) {
    String value = normalized(defaultBrain);
    if (!CLAUDE.equals(value) && !CHATGPT.equals(value))
      throw new IllegalArgumentException("codi.default-brain은 claude 또는 chatgpt여야 합니다.");
    this.defaultBrain = value;
    String fallback = CLAUDE.equals(value) ? CLAUDE : OPENAI;
    this.chatProvider = provider(chatProvider, fallback);
    this.lightProvider = provider(lightProvider, fallback);
    this.workProvider = provider(workProvider, fallback);
    this.claudeChat = claudeChat.strip();
    this.claudeLight = claudeLight.strip();
    this.claudeWork = claudeWork.strip();
  }

  /** 기본 스위치만(자리별 공급자 없음, Claude 모델은 기본값). */
  CodiBrain(String defaultBrain) {
    this(defaultBrain, "", "", "", "claude-haiku-5-5", "claude-sonnet-5-5", "claude-sonnet-5-5");
  }

  private static String normalized(String value) {
    return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
  }

  /** 빈 값 = 기본 스위치를 따름. openai(chatgpt도 같은 뜻)·claude만 받는다. 잘못된 값이면 앱이 뜨지 않는다. */
  private static String provider(String configured, String fallback) {
    String value = normalized(configured);
    if (value.isEmpty()) return fallback;
    if (CHATGPT.equals(value) || OPENAI.equals(value)) return OPENAI;
    if (CLAUDE.equals(value)) return CLAUDE;
    throw new IllegalArgumentException("codi.tier.*.provider는 openai 또는 claude여야 합니다.");
  }

  String defaultBrain() {
    return defaultBrain;
  }

  /** 설정된 자리 공급자(openai|claude). */
  String provider(Tier tier) {
    return switch (tier) {
      case CHAT -> chatProvider;
      case LIGHT -> lightProvider;
      case WORK -> workProvider;
    };
  }

  /** 화면 선택(claude·chatgpt)이 있으면 그 턴은 모든 자리가 그 공급자, auto·없음이면 자리 설정. */
  String provider(Tier tier, String requested) {
    if (CLAUDE.equals(requested)) return CLAUDE;
    if (CHATGPT.equals(requested)) return OPENAI;
    return provider(tier);
  }

  boolean openAi(Tier tier) {
    return OPENAI.equals(provider(tier));
  }

  /** Claude 쪽 자리별 모델. */
  String claudeModel(Tier tier) {
    return switch (tier) {
      case CHAT -> claudeChat;
      case LIGHT -> claudeLight;
      case WORK -> claudeWork;
    };
  }

  /** 화면 선택(auto·claude·chatgpt·없음)을 표시용 공급자 이름으로 바꾼다(모델 이름을 못 받았을 때의 꼬리표). */
  String provider(String requested) {
    String brain = CLAUDE.equals(requested) || CHATGPT.equals(requested) ? requested : defaultBrain;
    return CHATGPT.equals(brain) ? "ChatGPT" : "Claude";
  }

  /**
   * 원장·개인 코디: 도구가 줄어든 가벼운 첫 단계 없이(원장 결정 2026-12-11) 처음부터 도구가 다 붙은 자리에서 받는다.
   * 사진·첨부(채점 포함)·승인 카드 답과 학원 원장·관리자(F2R 학원 도구가 붙은 턴)는 WORK, 그 밖의 개인 코디 턴은 LIGHT.
   */
  static Route route(boolean academyTools, boolean attachments, boolean approvalReply) {
    var tier = attachments || approvalReply || academyTools ? Tier.WORK : Tier.LIGHT;
    return new Route(tier, tier);
  }

  /**
   * 학생 코디: 사진·첨부는 WORK(원장과 같음), 그 밖에는 LIGHT. 가벼운 첫 단계(CHAT)는 없다(원장 결정 2026-12-11).
   * 학생에게 닫힌 것은 자리가 아니라 자료 범위다(원장 F2R 도구·다른 학생 자료 없음).
   */
  static Route studentRoute(boolean photo) {
    var tier = photo ? Tier.WORK : Tier.LIGHT;
    return new Route(tier, tier);
  }
}
