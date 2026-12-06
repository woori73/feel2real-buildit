package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Only allowlisted identifiers and masked student identity are copied from a plan into the event. */
final class CoordBinding {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final List<String> IDS = List.of("studentId", "classId", "targetClassId", "paymentId",
      "eventId", "lessonRecordId", "gradingId", "noteId");

  private CoordBinding() {}

  static void student(Map<String, Object> plan, EasyStudent student) {
    plan.put("studentId", student.getStudentId());
    plan.put("displayName", CoordinatorService.maskName(student.getName()));
    plan.put("studentGrade", student.getGrade());
  }

  static Map<String, Object> target(Long businessId, String kind, JsonNode plan, JsonNode result) {
    Map<String, Object> target = new LinkedHashMap<>();
    target.put("businessId", businessId);
    for (String key : IDS) {
      JsonNode data = result != null && result.has(key) ? result : plan;
      if (data.path(key).isIntegralNumber()) target.put(key, data.get(key).asLong());
    }
    JsonNode identity = result != null && result.hasNonNull("displayName") ? result : plan;
    String masked = identity.path("displayName").asText("");
    if (masked.isBlank() && plan.hasNonNull("studentName")) {
      masked = CoordinatorService.maskName(plan.get("studentName").asText());
    } else if (masked.isBlank() && CoordStudentActions.STUDENT_CREATE.equals(kind)) {
      masked = CoordinatorService.maskName(plan.path("name").asText(""));
    }
    if (!masked.isBlank()) target.put("displayName", masked);
    JsonNode grade = identity.has("studentGrade") ? identity.path("studentGrade") : plan.path("grade");
    if (grade.isIntegralNumber()) target.put("grade", grade.asInt());
    return target;
  }

  static String eventMessage(Map<String, Object> target, String message) {
    String binding = JSON.writeValueAsString(target);
    String detail = message == null ? "" : message;
    int available = Math.max(0, 500 - binding.length() - 3);
    return binding + " · " + detail.substring(0, Math.min(available, detail.length()));
  }
}
