package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 코디 훈련 통로(원장 확정 2026-12-16 「추천대로」): 개발 Claude가 F2R 연결(MCP)로 원장 코디와 무선 디버깅 없이 주고받는다.
 * 원장 계정(ADMIN)만 쓴다. 말은 숨은 훈련 대화로 가서 원장이 보던 대화와 섞이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class CodiTraining {
  private final CodiAgentConversation conversation;
  private final CodiAppAccess access;
  private final CodiExam exam;

  /** 코디 시험지: START=뒤에서 시작(돌고 있으면 그대로), RESULT=지금까지의 점수표. */
  public Map<String, Object> exam(AuthenticatedPrincipal owner, String action) {
    return switch (action) {
      case "START" -> exam.start(owner);
      case "RESULT" -> exam.result();
      default -> throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, "exam은 START 또는 RESULT입니다.");
    };
  }

  public Map<String, Object> say(AuthenticatedPrincipal owner, String message) {
    long academy = access.requireWorkspace(owner);
    return reply(conversation.training(owner.forCodiAcademy(academy), academy, message));
  }

  public Map<String, Object> approve(AuthenticatedPrincipal owner, String cardId) {
    long academy = access.requireWorkspace(owner);
    return reply(conversation.trainingApprove(owner.forCodiAcademy(academy), academy, cardId));
  }

  /** 훈련 결과: 코디 답 글, 카드(id·종류·요약·훈련에서 누를 수 있는지), 쓴 도구 단계. */
  static Map<String, Object> reply(CodiWorkAgent.Answer answer) {
    var out = new LinkedHashMap<String, Object>();
    out.put("message", answer.message() == null ? "" : answer.message());
    out.put("cards", answer.cards() == null ? List.of() : answer.cards().stream().map(c -> Map.of(
        "id", c.id(), "type", c.type(), "summary", c.summary() == null ? "" : c.summary(),
        "trainingCanPress", CodiAgentConversation.TRAINING_CARDS.contains(c.type()))).toList());
    out.put("tools", answer.tools() == null ? List.of() : answer.tools());
    if (answer.model() != null) out.put("model", answer.model());
    return out;
  }
}
