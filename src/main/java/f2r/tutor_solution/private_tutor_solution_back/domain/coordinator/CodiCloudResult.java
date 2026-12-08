package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class CodiCloudResult {
  private static final Set<String> ISSUERS = Set.of("신한", "KB국민", "삼성", "현대", "롯데", "비씨", "하나", "우리", "NH농협", "씨티", "수협", "광주", "전북", "제주", "기타");

  private CodiCloudResult() {}

  static JsonNode parse(ObjectMapper json, CodiCloudTask task, JsonNode input) {
    String outcome = input.path("outcome").asText();
    var output = json.createObjectNode().put("outcome", outcome);
    if (Set.of("PHONE_REQUIRED", "APPROVAL_WAIT", "FAILED").contains(outcome)) {
      if (input.size() != 1) throw invalid();
      return output;
    }
    if (!"DONE".equals(outcome)) throw invalid();
    output.put("login", "로그인 끝남");
    if (task == CodiCloudTask.HOMETAX_FILL) {
      if (input.size() != 1) throw invalid();
      return output.put("filled", CodiCloudTask.VAT_FIELDS.size());
    }
    output.put("total", CodiCloudTask.amount(input.path("total"), true));
    if (task.isUsage()) {
      if (input.size() != 3) throw invalid();
      return output.put("count", CodiCloudTask.amount(input.path("count"), false));
    }
    JsonNode rows = input.path("rows");
    if (input.size() != 3 || !rows.isArray() || rows.size() > 100) throw invalid();
    var safeRows = output.putArray("rows");
    for (JsonNode row : rows) {
      String issuer = row.path("issuer").asText();
      String lastFour = row.path("lastFour").asText("");
      if (!ISSUERS.contains(issuer) || !lastFour.matches("[0-9]{0}|[0-9]{4}")
          || row.size() != (row.has("lastFour") ? 3 : 2)) throw invalid();
      var safe = safeRows.addObject().put("issuer", issuer)
          .put("amount", CodiCloudTask.amount(row.path("amount"), true));
      if (!lastFour.isEmpty()) safe.put("lastFour", lastFour);
    }
    return output;
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "작업 결과 형식을 확인해 주세요.");
  }
}
