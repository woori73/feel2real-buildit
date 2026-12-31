package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneLessons;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 비서가 코디 손을 가르치는 도구: 막힌 기록 보기, 요령 남기기, 예전에 되던 일 다시 시험하기(원장 2026-12-31). */
final class CodiPhoneLearn {
  static final String NAME = "codi_phone_learn";
  static final String DESCRIPTION = "코디 손(사용자 휴대폰 조작)이 막힌 기록을 보고 요령을 남겨 다음에 덜 막히게 합니다. 막힌 동작은 서버가 저절로 모읍니다."
      + " action: review=최근 막힌 곳(잦은 순)·남긴 요령·시험 목록."
      + " save_rule=요령 한 줄 남기기(text 300자 이하, app=패키지 이름, 모든 앱이면 비움, 고치려면 ruleId). 실제로 풀린 방법만 적습니다. 다음에 그 앱이 앞에 오면 codi_phone_step 응답의 lessons로 나옵니다."
      + " 결제·전송·로그인처럼 사용자가 직접 누르게 막아 둔 것을 돌아가는 방법, 사람 이름, 대화 내용, 비밀번호는 적지 않습니다. 새 요령을 더하기 전에 비슷한 요령을 고치거나 drop_rule로 지워 짧게 둡니다."
      + " save_check=잘 되는 일을 시험으로 남기기(name, steps=codi_phone_step의 steps와 같음, expect=끝났을 때 화면에 보여야 할 글). 앱을 열고 화면을 옮기는 정도로 만들고, 사용자의 글·기록이 바뀌는 일은 넣지 않습니다."
      + " run_check=시험 하나를 실제 휴대폰에서 다시 돌리기(name을 비우면 가장 오래 안 돌린 것). 사용자가 휴대폰을 쓰고 있으면 돌리지 않습니다."
      + " 요령을 바꾼 뒤에는 관련 시험을 다시 돌려 예전에 되던 일이 그대로인지 봅니다. drop_rule(ruleId), drop_check(name)=지우기.";
  private static final int LOOKS = 14;
  /** 일이 틀린 것이 아니라 휴대폰을 못 쓴 것: 시험 결과로 세지 않는다. */
  private static final Set<String> NOT_RUN = Set.of("BUSY", "UNAVAILABLE", "SHARE_PAUSED", "RISK_SCREEN", "TIME_LIMIT");

  private final PhoneLessons lessons;
  private final ObjectMapper json;

  CodiPhoneLearn(PhoneLessons lessons, ObjectMapper json) {
    this.lessons = lessons;
    this.json = json;
  }

  static Map<String, Object> schema() {
    var text = Map.<String, Object>of("type", "string");
    return Map.of("action", Map.of("type", "string", "enum", List.of("review", "save_rule", "drop_rule", "save_check", "run_check", "drop_check")),
        "app", Map.of("type", "string", "maxLength", 200), "text", Map.of("type", "string", "maxLength", 300), "ruleId", Map.of("type", "integer"),
        "name", Map.of("type", "string", "maxLength", 80), "expect", Map.of("type", "string", "maxLength", 100),
        "steps", Map.of("type", "array", "minItems", 1, "maxItems", CodiPhoneBatch.MAX_STEPS, "items", Map.of("type", "object",
            "properties", Map.of("action", text, "label", text, "value", text), "required", List.of("action"))));
  }

  /** 휴대폰이 없어도 되는 일이면 결과, 시험 돌리기면 null. */
  Object withoutPhone(long owner, JsonNode args) {
    String name = args.path("name").asText("").strip();
    return switch (args.path("action").asText("")) {
      case "review" -> lessons.review(owner);
      case "save_rule" -> saveRule(owner, args);
      case "drop_rule" -> Map.of("dropped", args.path("ruleId").isIntegralNumber() && lessons.dropRule(owner, args.path("ruleId").asLong()));
      case "save_check" -> saveCheck(owner, name, args);
      case "drop_check" -> Map.of("dropped", lessons.dropCheck(owner, name));
      case "run_check" -> null;
      default -> throw McpOAuth.error(400, "invalid_action");
    };
  }

  private Object saveRule(long owner, JsonNode args) {
    String text = args.path("text").asText("").strip().replaceAll("\\s+", " ");
    String app = args.path("app").asText("").strip();
    if (text.isEmpty() || text.length() > 300 || !McpRedaction.withoutCredentials(text).equals(text)) throw McpOAuth.error(400, "invalid_text");
    if (!app.matches("[A-Za-z0-9_.]{0,200}")) throw McpOAuth.error(400, "invalid_app");
    var id = lessons.saveRule(owner, args.path("ruleId").isIntegralNumber() ? args.path("ruleId").asLong() : null, app, text);
    if (id.isEmpty()) throw McpOAuth.error(404, "rule_not_found");
    var out = new LinkedHashMap<String, Object>();
    out.put("ruleId", id.get());
    var checks = lessons.checks(owner).stream().map(PhoneLessons.Check::name).toList();
    if (!checks.isEmpty()) {
      out.put("checks", checks);
      out.put("next", "이 요령과 관련 있는 시험을 run_check로 다시 돌려 예전에 되던 일이 그대로인지 확인하세요.");
    }
    return out;
  }

  private Object saveCheck(long owner, String name, JsonNode args) {
    String expect = args.path("expect").asText("").strip();
    if (name.isEmpty() || name.length() > 80) throw McpOAuth.error(400, "invalid_name");
    if (expect.isEmpty() || expect.length() > 100) throw McpOAuth.error(400, "invalid_expect");
    if (CodiPhoneBatch.parse(args) == null) throw McpOAuth.error(400, "invalid_phone_steps");
    lessons.saveCheck(owner, name, args.path("steps").toString(), expect);
    return Map.of("saved", name);
  }

  Map<String, Object> run(long owner, String grant, JsonNode args, CodiPhoneBatch batch, CodiPhoneBatch.Hand hand, Runnable pause) {
    String name = args.path("name").asText("").strip();
    var check = name.isEmpty() ? lessons.checks(owner).stream().findFirst() : lessons.check(owner, name);
    if (check.isEmpty()) throw McpOAuth.error(404, "check_not_found");
    var steps = CodiPhoneBatch.parse(json.createObjectNode().set("steps", json.readTree(check.get().stepsJson())));
    if (steps == null) throw McpOAuth.error(400, "invalid_phone_steps");
    var ran = batch.run(owner, grant, steps);
    var last = ran.last();
    String stop = ran.stopped();
    boolean shown = false;
    // 웹 화면은 뜨는 데 몇 초 걸린다.
    for (int i = 0; stop == null && !(shown = shows(last, check.get().expect())) && i < LOOKS; i++) {
      pause.run();
      last = hand.directStep(owner, grant, null, null, "screen", "", false);
      if (last.screenId() == null) stop = last.outcome();
    }
    if (stop == null && !shown) stop = "EXPECT_NOT_SHOWN";
    boolean counted = stop == null || !NOT_RUN.contains(stop);
    if (counted) lessons.checked(owner, check.get().name(), stop == null, stop);
    var out = new LinkedHashMap<String, Object>();
    out.put("name", check.get().name());
    out.put("result", stop == null ? "OK" : counted ? "FAILED" : "NOT_RUN");
    if (stop != null) out.put("stopped", stop);
    out.put("steps", ran.steps());
    if (counted && stop != null) out.put("next", "예전에 되던 일이 막혔습니다. codi_phone_step으로 지금 화면을 보고 왜인지 찾은 뒤, 요령이나 시험 순서를 고치세요.");
    return out;
  }

  private static boolean shows(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.DirectStep step, String expect) {
    if (step.screenId() == null) return false;
    String want = plain(expect);
    return plain(step.screen().title()).contains(want) || step.screen().lines().stream().anyMatch(line -> plain(line).contains(want));
  }

  private static String plain(String text) {
    return text == null ? "" : text.replaceAll("[\\s\\u200b]+", "").toLowerCase(java.util.Locale.ROOT);
  }
}
