package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 원장·개인 코디 한 턴을 자리(LIGHT·WORK)와 자리별 공급자(OpenAI·Claude)로 보낸다(CODI_MODEL_POLICY_r1 §3-1).
 * 가벼운 첫 단계(CHAT)는 없다 — 처음부터 도구가 다 붙은 자리에서 한 번에 받는다(원장 결정 2026-12-11).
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
    boolean openAi = CodiBrain.OPENAI.equals(brain.provider(tier, requested));
    CodiTurnTiming.model(openAi ? "OpenAI" : "Claude", openAi ? chatGpt.model(tier) : brain.claudeModel(tier));
    return openAi
        ? chatGpt.answer(history, prompt, photos, turn, activity, tier, phoneReady)
        : messages.answer(history, question, photos, turn, activity, prompt, phoneReady, brain.claudeModel(tier));
  }
}
