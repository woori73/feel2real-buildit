package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryExamPublisher;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Both MCP clients can prepare these proposals. Their effects run in the owner's existing card transaction. */
@Component
@RequiredArgsConstructor
public class CodiDemoTools {
  public static final String EXAM = "f2r_demo_exam_prepare";
  public static final String HOMETAX = "f2r_demo_hometax_prepare";
  public static final String PAYMENT = "f2r_demo_payment_prepare";
  private final FactoryExamPublisher exams;
  private final CodiDemoTuition tuition;
  private static final Map<String,String> TEXT = Map.of("type", "string");

  boolean allowed(String name, long academy, McpOAuth.Identity owner) {
    return owner.scopes().contains(McpOAuth.COORD_DRAFT) && tuition.available(academy)
        && (EXAM.equals(name) || HOMETAX.equals(name) || PAYMENT.equals(name) && tuition.fakeCheckout());
  }

  Map<String,Object> definition(String name) {
    if (HOMETAX.equals(name)) return Map.of("name", name, "description",
        "부가세 신고 준비를 요청하면 가명 장부로 홈택스 입력을 연습할 학원 PC 작업 승인 카드를 제안합니다. 신고서를 제출하지 않습니다.",
        "inputSchema", Map.of("type", "object", "properties", Map.of(), "additionalProperties", false),
        "annotations", Map.of("readOnlyHint", false));
    var question = Map.of("type","object","properties",Map.of("prompt",TEXT,"bodyText",TEXT,
        "choices",Map.of("type","array","minItems",5,"maxItems",5,"items",TEXT),
        "answerKey", Map.of("type","string","enum",List.of("A","B","C","D","E")),
        "explanation",TEXT,"points",Map.of("type","integer","minimum",1,"maximum",20)),
        "required",List.of("prompt","choices","answerKey","points","explanation"));
    boolean exam = EXAM.equals(name);
    return Map.of("name",name,"description",exam
        ? "대화에서 만든 바로 그 영어 5문항을 그대로 디지털 모의고사에 올릴 게시 승인 카드를 준비합니다. explanation은 정답으로 시작하세요."
        : "가명 학부모의 수강료 결제 안내를 시험 모드로 준비합니다. 카톡 수신자 선택·전송·시험 결제는 사람이 합니다.",
        "inputSchema",Map.of("type","object","additionalProperties",false,
        "properties",exam ? Map.of("title",TEXT,"questions",Map.of("type","array","minItems",5,"maxItems",5,"items",question)) : Map.of(),
        "required",exam ? List.of("title","questions") : List.of()), "annotations",Map.of("readOnlyHint",false));
  }

  String preview(String name, JsonNode args) {
    if (EXAM.equals(name)) return exams.previewDemoFive(args);
    if (!args.isObject() || !args.isEmpty()) throw new IllegalArgumentException("시연 자료만 사용할 수 있습니다.");
    if (HOMETAX.equals(name)) return "가명 학원 부가세 입력 연습 · 학원 PC에 맡기기";
    return "시연별 (가명) · 예시 수강료 1,200원 · 카톡 공유용 시험 결제 안내";
  }

  String approve(String name, long academy, JsonNode args) {
    if (EXAM.equals(name)) {
      exams.publishDemoFive(args);
      return "/naesintest/school/codi-demo";
    }
    if (PAYMENT.equals(name)) return "/easy/billing/demo/" + tuition.prepare(academy);
    throw new IllegalArgumentException("지원하지 않는 시연 작업입니다.");
  }
}
