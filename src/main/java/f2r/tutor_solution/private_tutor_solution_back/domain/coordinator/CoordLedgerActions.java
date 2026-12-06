package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot.Answer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
final class CoordLedgerActions implements CoordActions {

  static final String ANSWER = "LEDGER_ANSWER";
  static final String RULE = "LEDGER_RULE";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final EasyLedgerAutopilot ledger;

  @Override public Set<String> areas() { return Set.of("LEDGER"); }
  @Override public Set<String> kinds() { return Set.of(ANSWER, RULE); }

  @Override
  public Draft prepare(String area, Long bid, String action, JsonNode args) {
    if (ANSWER.equals(action)) {
      List<Answer> answers = parseAnswers(args.path("answers"));
      ledger.validateAnswers(bid, answers);
      var choices = ledger.answerLabels(bid, answers);
      String title = String.join(" · ", choices);
      return new Draft(ANSWER, Map.of("answers", answers, "choices", choices), title, title);
    }
    String merchant = args.path("merchant").asString("").strip();
    boolean remove = args.path("remove").asBoolean(false);
    String choice = args.path("choice").asString("");
    var direction = EasyTxnDirection.valueOf(args.path("direction").asString(""));
    ledger.validateRule(direction, merchant, choice, remove);
    String title = remove ? merchant + " 규칙 없애기" : merchant + " → " + ledger.ruleLabel(choice);
    return new Draft(RULE, Map.of("merchant", merchant, "direction", direction, "choice", choice, "remove", remove), title, title);
  }

  private static List<Answer> parseAnswers(JsonNode values) {
    List<Answer> answers = new ArrayList<>();
    if (!values.isArray() || values.size() > 50) throw new IllegalArgumentException("확인할 거래를 1~50건 골라 주세요.");
    values.forEach(value -> {
      if (!value.path("txnId").isIntegralNumber() || value.path("txnId").asLong() <= 0
          || !value.path("choice").isTextual() || !value.path("remember").isBoolean()) {
        throw new IllegalArgumentException("거래 번호와 선택, 다음에도 사용할지 입력해 주세요.");
      }
      answers.add(JSON.convertValue(value, Answer.class));
    });
    return answers;
  }

  @Override
  public Map<String, Object> execute(String kind, JsonNode plan) {
    long bid = plan.path("businessId").asLong();
    if (ANSWER.equals(kind)) {
      var answers = parseAnswers(plan.path("answers"));
      ledger.applyAnswers(bid, answers);
      return Map.of("label", "거래 " + answers.size() + "건 정리 완료", "resolved", answers.size());
    }
    ledger.applyRule(bid, EasyTxnDirection.valueOf(plan.path("direction").asString()),
        plan.path("merchant").asString(), plan.path("choice").asString(), plan.path("remove").asBoolean());
    return Map.of("label", "다음 거래에 적용할 규칙 변경 완료");
  }

  @Override
  public void undo(String kind, JsonNode plan, JsonNode result) {
    throw new IllegalStateException("거래는 장부에서 수정하고 자동 규칙은 코디에서 다시 바꿀 수 있습니다.");
  }
}
