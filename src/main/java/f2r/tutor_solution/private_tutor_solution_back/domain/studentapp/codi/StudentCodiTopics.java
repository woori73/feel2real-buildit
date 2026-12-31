package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 재원생 코디의 과목 개념 답변(원장 지시 2026-12-24). F2R이 새로 쓴 국어·수학·통합사회·통합과학 정리를 찾아 답의 근거와 개념 카드로 준다.
 * 과목은 원장이 표본을 확인한 뒤 하나씩 연다(topic-subjects). 그 전에는 시험 학생(topic-test-students)만 쓴다.
 */
@Component
public class StudentCodiTopics {
  static final String TOOL = "study_topic";
  static final String CARD = "STUDY_TOPIC";
  static final int MAX = 2;
  private static final List<String> FIELDS = List.of("unit", "title", "line", "points", "table", "traps", "example");

  private final StudyTopics topics;
  private final Set<String> open;
  private final Set<Long> testers;

  public StudentCodiTopics(StudyTopics topics, @Value("${buildit.student-codi.topic-subjects:}") String open,
      @Value("${buildit.student-codi.topic-test-students:}") String testers) {
    this.topics = topics;
    this.open = split(open);
    this.testers = split(testers).stream().map(Long::valueOf).collect(Collectors.toSet());
  }

  /** 이 학생에게 연 과목. 비어 있으면 도구를 보이지 않는다. */
  List<String> subjects(Long studentId) {
    return List.of("국어", "수학", "통합사회", "통합과학").stream().filter(s -> testers.contains(studentId) || open.contains(s)).toList();
  }

  /** 「코디와 연습」에서 이 과목을 이 학생에게 열었는지(영어는 개념 도구에는 없고 연습에만 있다). */
  boolean opened(Long studentId, String subject) {
    return testers.contains(studentId) || open.contains(subject);
  }

  /** 숨겨 둔 새 기능을 먼저 써 보는 시험 학생인지. */
  boolean tester(Long studentId) {
    return testers.contains(studentId);
  }

  static CodiStudentModels.ToolSpec spec(List<String> subjects) {
    return new CodiStudentModels.ToolSpec(TOOL,
        "고등학교 " + String.join("·", subjects) + " 개념 정리(학원 자료)를 찾습니다. 개념·작품·단원을 물으면 먼저 부르고 결과를 근거로 짧게 설명하세요. "
            + "찾은 정리와 O·X 문제는 화면에 카드로 같이 뜨니 내용을 다 옮겨 적지 마세요. "
            + "topics가 비면 더 짧거나 다른 이름으로 한 번만 더 찾고, 그래도 없으면 「학원 정리에는 아직 없어」라고 말한 뒤 아는 만큼만 도와주고, 학원 자료라고 하지 마세요. 영어 질문에는 쓰지 않습니다.",
        Map.of("type", "object", "properties", Map.of(
            "query", Map.of("type", "string", "description", "개념·작품·단원 이름만 짧게(예: 롤스, 이차방정식 판별식, 판의 이동)"),
            "subject", Map.of("type", "string", "enum", subjects)), "required", List.of("query", "subject"), "additionalProperties", false));
  }

  record Found(Map<String, Object> result, List<Map<String, Object>> cards) {}

  /** 모델에는 O·X의 답을 주지 않는다(학생이 카드에서 눌러 확인한다). */
  Found find(Long studentId, String query, String subject) {
    var allowed = subjects(studentId);
    if (allowed.isEmpty()) throw new IllegalArgumentException("학생 코디에 없는 도구야.");
    var hits = topics.best(query, allowed.contains(subject) ? List.of(subject) : allowed, MAX);
    var drilled = topics.practice().stream().map(i -> i.path("topic").asString("")).collect(Collectors.toSet());
    var cards = hits.stream().map(t -> card(t, drilled)).toList();
    if (hits.isEmpty()) return new Found(Map.of("topics", List.of(), "message", "학원 정리 자료에 없는 내용이야. 있다고 하지 마."), cards);
    return new Found(Map.of("topics", hits.stream().map(t -> plain(pick(t, FIELDS))).toList(),
        "message", "이 내용을 근거로 답해. 정리 전체와 O·X 문제는 카드로 화면에 떠."), cards);
  }

  /** 핵심어 표시([[ ]])는 화면용이라 모델에는 빼고 준다(답에 괄호가 섞이지 않게). */
  private static Object plain(Object value) {
    if (value instanceof String s) return s.replace("[[", "").replace("]]", "");
    if (value instanceof List<?> list) return list.stream().map(StudentCodiTopics::plain).toList();
    if (value instanceof Map<?, ?> map) {
      var out = new LinkedHashMap<Object, Object>();
      map.forEach((k, v) -> out.put(k, plain(v)));
      return out;
    }
    return value;
  }

  private static Map<String, Object> card(JsonNode topic, Set<String> drilled) {
    var out = new LinkedHashMap<String, Object>(Map.of("type", CARD, "summary", topic.path("title").asString("")));
    var body = pick(topic, FIELDS);
    body.putAll(pick(topic, List.of("ox")));
    // 연습 문제가 있는 단원이면 카드에서 바로 「코디와 연습」으로 간다.
    if (drilled.contains(topic.path("id").asString(""))) body.put("practice", topic.path("id").asString(""));
    out.put("topic", body);
    return out;
  }

  /** 카드와 도구 결과는 보통의 Map·List로 만든다(응답을 쓰는 쪽의 JSON 도구가 달라도 같은 모양). */
  @SuppressWarnings("unchecked")
  private static Map<String, Object> pick(JsonNode topic, List<String> fields) {
    Map<String, Object> all = JsonMapper.builder().build().convertValue(topic, Map.class);
    var out = new LinkedHashMap<String, Object>();
    fields.forEach(f -> { if (all.get(f) != null) out.put(f, all.get(f)); });
    return out;
  }

  private static Set<String> split(String value) {
    return Arrays.stream(value.split(",")).map(String::strip).filter(s -> !s.isEmpty()).collect(Collectors.toSet());
  }
}
