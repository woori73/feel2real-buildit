package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 원장·개인 코디 한 턴을 자리(LIGHT·WORK)와 자리별 공급자(OpenAI·Claude)로 보낸다(CODI_MODEL_POLICY_r1 §3-1).
 * OpenAI 잔액·한도가 다 됐으면 같은 턴을 Claude가 이어서 답한다(원장 승인 2026-12-26).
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
    if (openAi) {
      CodiTurnTiming.model("OpenAI", chatGpt.model(tier));
      try {
        return chatGpt.answer(history, prompt, photos, turn, activity, tier, phoneReady);
      } catch (RuntimeException failure) {
        if (!CodiQuota.isExhausted(failure) || worked(activity)) throw failure;
      }
    }
    CodiTurnTiming.model("Claude", brain.claudeModel(tier));
    return messages.answer(history, question, photos, turn, activity, prompt, phoneReady, brain.claudeModel(tier));
  }

  /** 이 턴에서 이미 도구를 썼는가. 썼으면 같은 일을 두 번 하지 않게 이어 답하지 않는다. */
  private static boolean worked(CodiToolActivity activity) {
    return activity.steps().stream()
        .anyMatch(step -> !CodiToolActivity.TOOLS_LABEL.equals(step.label()) && !CodiToolActivity.THINKING_LABEL.equals(step.label()));
  }
}
