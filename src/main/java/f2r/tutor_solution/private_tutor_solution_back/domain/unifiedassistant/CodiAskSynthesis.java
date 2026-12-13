package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AskSynthesizer;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/**
 * 「비서들에게 묻기」 종합 의견을 코디 보통 모델 길로 쓴다(CODI_MODEL_POLICY_r1 §3-1): 학원 핵심 업무(WORK) 자리 공급자가
 * OpenAI면 ChatGPT, 아니면 Claude. 둘 다 스트리밍이고 고정 지시는 맨 앞(Claude는 cache_control, OpenAI는 자동 캐시).
 */
@Component
final class CodiAskSynthesis implements AskSynthesizer {
  static final int MAX_TOKENS = CodiLimits.OUTPUT_TOKENS;

  private final ClaudeCodiChatEngine engine;
  private final CodiChatGpt chatGpt;
  private final CodiBrain brain;

  CodiAskSynthesis(ClaudeCodiChatEngine engine, CodiChatGpt chatGpt, CodiBrain brain) {
    this.engine = engine;
    this.chatGpt = chatGpt;
    this.brain = brain;
  }

  @Override
  public String write(String system, String input, Consumer<String> delta) {
    if (brain.openAi(CodiBrain.Tier.WORK)) return chatGpt.textStream(true, system, input, MAX_TOKENS, delta);
    return engine.streamText(system, input, MAX_TOKENS, delta);
  }
}
