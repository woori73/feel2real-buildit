package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class LessonPolicy {
  static final JsonMapper JSON = JsonMapper.builder().build();
  static final List<String> FIELDS = List.of("scope", "concepts", "difficulty", "homework", "next");
  static final List<String> ACTIVE = List.of("RECORDING", "PROCESSING", "DRAFT");
  static final int MAX_CHUNKS = 24, MAX_BYTES = 8 * 1024 * 1024;

  static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "입력 내용을 확인해 주세요.");
  }

  static ResponseStatusException denied() {
    return new ResponseStatusException(HttpStatus.FORBIDDEN, "이 학생의 수업 기록 권한이나 녹음 동의를 확인해 주세요.");
  }

  static ResponseStatusException conflict() {
    return new ResponseStatusException(HttpStatus.CONFLICT, "수업 기록 상태를 다시 확인해 주세요.");
  }

  static void consent(String signer, boolean ageVerified) {
    if (!"GUARDIAN".equals(signer) && !("STUDENT".equals(signer) && ageVerified)) throw invalid();
  }

  static String mask(String text, List<String> names) {
    for (String name :
        names.stream()
            .filter(n -> n != null && !n.isBlank())
            .distinct()
            .sorted(Comparator.comparingInt(String::length).reversed())
            .toList()) text = text.replace(name, "[학생]");
    return text;
  }

  static Map<String, String> fields(JsonNode raw) {
    if (raw == null
        || !raw.isObject()
        || !Set.copyOf(raw.propertyNames()).equals(Set.copyOf(FIELDS))) throw invalid();
    var result = new LinkedHashMap<String, String>();
    for (String key : FIELDS) {
      var value = raw.get(key);
      int max = key.equals("homework") ? 500 : 280;
      if (!value.isTextual() || value.asText().length() > max) throw invalid();
      result.put(key, value.asText().strip());
    }
    return result;
  }
}
