package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 원장·개인 코디 한 턴을 자리(CHAT·LIGHT·WORK)와 자리별 공급자(OpenAI·Claude)로 보낸다(CODI_MODEL_POLICY_r1 §3-1).
 * 자유대화가 넘기거나(<<ESCALATE>>·빈 답·거절) 그 모델을 쓸 수 없으면 같은 턴을 다음 자리로 다시 돌리고 사용량을 더한다.
 * 다음 자리의 공급자가 달라도(예: 자유대화 OpenAI, 학원 업무 Claude) 그대로 넘긴다.
 */
@Component
class CodiTurns {
  private final CodiBrain brain;
  private final CodiChatGpt chatGpt;
  private final CodiMessages messages;

  CodiTurns(CodiBrain brain, CodiChatGpt chatGpt, CodiMessages messages) {
    this.brain = brain;
    this.chatGpt = chatGpt;
    this.messages = messages;
  }

  /**
   * requested: 화면 선택(auto·claude·chatgpt). question: 원문(Claude 기록용), prompt: 공급자로 보내는 글(개인정보 가림·기억 포함).
   */
  CodiMessages.Reply answer(String requested, CodiBrain.Route route, List<CodiMessages.Exchange> history,
      String question, String prompt, CodiGradingPhotos photos, CodiAgentMcp.Turn turn, CodiToolActivity activity,
      boolean phoneReady) {
    var tier = route.first();
    CodiMessages.Reply chat = null;
    if (tier == CodiBrain.Tier.CHAT) {
      tier = route.escalation();
      String provider = brain.provider(CodiBrain.Tier.CHAT, requested);
      String model = model(provider, CodiBrain.Tier.CHAT);
      // 자유대화와 다음 자리가 같은 공급자·같은 모델이면(예: 예전 단일 모델 설정) 한 번만 부른다.
      if (!model.isBlank() && !(provider.equals(brain.provider(tier, requested))
          && model.equals(model(provider, tier)))) {
        chat = CodiBrain.OPENAI.equals(provider)
            ? chatGpt.chat(history, prompt, activity, phoneReady)
            : messages.chat(history, question, activity, prompt, model);
        if (chat != null && !CodiEscalation.escalates(chat.text())) return chat;
      }
    }
    var done = CodiBrain.OPENAI.equals(brain.provider(tier, requested))
        ? chatGpt.answer(history, prompt, photos, turn, activity, tier, phoneReady)
        : messages.answer(history, question, photos, turn, activity, prompt, phoneReady, brain.claudeModel(tier));
    return chat == null ? done : new CodiMessages.Reply(done.text(), done.model(), plus(done.usage(), chat.usage()),
        done.phone());
  }

  private String model(String provider, CodiBrain.Tier tier) {
    return CodiBrain.OPENAI.equals(provider) ? chatGpt.model(tier) : brain.claudeModel(tier);
  }

  static CodiMessages.Usage plus(CodiMessages.Usage a, CodiMessages.Usage b) {
    if (a == null) return b;
    if (b == null) return a;
    return new CodiMessages.Usage(a.input() + b.input(), a.output() + b.output(), a.cacheRead() + b.cacheRead(),
        a.cacheWrite() + b.cacheWrite());
  }
}
