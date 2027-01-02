package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot.Answer;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLedgerMerchantRule.Target;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot.Rule;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyVatService;
import java.time.LocalDate;
import java.util.HashSet;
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
  static final String VAT = "LEDGER_VAT";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final EasyLedgerAutopilot ledger;
  private final EasyVatService vat;

  @Override public Set<String> areas() { return Set.of("LEDGER"); }
  @Override public Set<String> kinds() { return Set.of(ANSWER, RULE, VAT); }

  @Override
  public Draft prepare(String area, Long bid, String action, JsonNode args) {
    if (VAT.equals(action)) return prepareVat(bid, args);
    if (ANSWER.equals(action)) {
      List<Answer> answers = parseAnswers(args.path("answers"));
      ledger.validateAnswers(bid, answers);
      var choices = ledger.answerLabels(bid, answers);
      var rules = new ArrayList<Rule>();
      var conditions = new HashSet<String>();
      if (args.has("rules")) {
        if (!args.path("rules").isArray()) throw new IllegalArgumentException("규칙 목록을 확인해 주세요.");
        for (var input : args.path("rules")) {
          long id = input.path("txnId").asLong(-1);
          var answer = answers.stream().filter(a -> a.txnId() == id).findFirst().orElseThrow(
              () -> new IllegalArgumentException("답변에 포함한 거래를 규칙의 기준으로 선택해 주세요."));
          if (answer.remember() || !answer.choice().equals(input.path("choice").asText())
              || input.path("remove").asBoolean(false))
            throw new IllegalArgumentException("선택한 답과 같은 새 규칙을 제안해 주세요.");
          var rule = parseRule(bid,input);
          if (!conditions.add(rule.conditionId())) throw new IllegalArgumentException("겹치는 규칙을 확인해 주세요.");
          rules.add(rule);
        }
      }
      long remembered = answers.stream().filter(Answer::remember).count();
      String title = "확인 필요 " + answers.size() + "건을 이렇게 넣고"
          + (rules.isEmpty() && remembered == 0 ? " 정리할까요?" : ", 다음 거래에도 규칙을 적용할까요?")
          + "\n" + String.join("\n", choices);
      if (!rules.isEmpty()) title += "\n새 규칙 " + rules.size() + "개 · "
          + String.join(" / ", rules.stream().map(r -> r.label() + " → " + ledger.ruleLabel(r.choice())).toList());
      return new Draft(ANSWER, Map.of("answers", answers, "choices", choices, "rules", rules), title, title);
    }
    var rule = parseRule(bid,args);
    String title = rule.label() + (rule.remove() ? " 규칙 없애기" : " → " + ledger.ruleLabel(rule.choice()));
    return new Draft(RULE,Map.of("rule",rule),title,title);
  }

  private Draft prepareVat(Long bid, JsonNode args) {
    String type = args.path("vatType").asString("");
    if (!Set.of("GENERAL", "EXEMPT").contains(type)) throw new IllegalArgumentException("일반과세인지 면세인지 알려 주세요.");
    boolean on = "GENERAL".equals(type);
    LocalDate from = on && args.hasNonNull("startDate") ? LocalDate.parse(args.path("startDate").asString()) : null;
    var change = vat.preview(bid, on, from);
    String title = (on ? from + "부터 부가세를 따로 적는 장부(일반과세)로 바꿀까요?" : "부가세를 나누지 않는 장부로 되돌릴까요?")
        + "\n거래 " + change.affected() + "건을 다시 정리합니다."
        + (change.closed() > 0 ? " 마감한 기간의 " + change.closed() + "건은 그대로 둡니다." : "");
    return new Draft(VAT, on ? Map.of("vatType", type, "startDate", from.toString()) : Map.of("vatType", type), title, title);
  }

  private Rule parseRule(Long bid, JsonNode input) {
    var weekday = input.get("weekday");
    if (weekday != null && (!weekday.isIntegralNumber() || weekday.asLong() < 1 || weekday.asLong() > 7))
      throw new IllegalArgumentException("요일은 월요일 1부터 일요일 7까지입니다.");
    return ledger.prepareRule(bid,input.has("txnId") ? input.path("txnId").asLong(-1) : null,
        input.path("merchant").asString(null), EasyTxnDirection.valueOf(input.path("direction").asString("")),
        Target.valueOf(input.path("target").asString("MERCHANT")),weekday == null ? 0 : weekday.asInt(),
        input.path("choice").asString(""),input.path("remove").asBoolean(false));
  }

  private static List<Answer> parseAnswers(JsonNode values) {
    List<Answer> answers = new ArrayList<>();
    if (!values.isArray() || values.isEmpty()) throw new IllegalArgumentException("확인할 거래를 골라 주세요.");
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
    if (VAT.equals(kind)) {
      boolean on = "GENERAL".equals(plan.path("vatType").asString());
      var change = vat.apply(bid, on, on ? LocalDate.parse(plan.path("startDate").asString()) : null);
      return Map.of("label", "장부 부가세 방식 변경 완료", "reposted", change.affected(), "closedKept", change.closed());
    }
    if (ANSWER.equals(kind)) {
      var answers = parseAnswers(plan.path("answers"));
      var rules = plan.path("rules").valueStream().map(node -> JSON.convertValue(node,Rule.class)).toList();
      ledger.applyBatch(bid, answers, rules);
      return Map.of("label", "거래 " + answers.size() + "건 정리 완료", "resolved", answers.size());
    }
    if (plan.has("rule")) ledger.applyCondition(bid,JSON.convertValue(plan.get("rule"),Rule.class));
    else ledger.applyRule(bid, EasyTxnDirection.valueOf(plan.path("direction").asString()),
        plan.path("merchant").asString(), plan.path("choice").asString(), plan.path("remove").asBoolean());
    return Map.of("label", "다음 거래에 적용할 규칙 변경 완료");
  }

  @Override
  public void undo(String kind, JsonNode plan, JsonNode result) {
    throw new IllegalStateException("거래는 장부에서 수정하고 자동 규칙은 코디에서 다시 바꿀 수 있습니다.");
  }
}
