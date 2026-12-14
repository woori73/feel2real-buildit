package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.*;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** Both MCP clients hand off human-only choices to the same authenticated meeting workspace. */
@Service
public class PlanConnector {
  public static final Set<String> NAMES =
      Set.of(
          "f2r_bizplan_form_begin",
          "f2r_bizplan_form_read",
          "f2r_bizplan_export",
          "f2r_bizplan_mentoring_add");
  private final MeetingRecords records;

  PlanConnector(MeetingRecords records) {
    this.records = records;
  }

  public Object call(AuthenticatedPrincipal actor, String name, JsonNode args, String base) {
    long business = args.path("businessId").asLong();
    var owner = records.owner(actor, business);
    String workspace = base + "/codi#meeting-" + business;
    if ("f2r_bizplan_form_begin".equals(name))
      return Map.of("url", workspace, "message", "빈 양식과 작성 안내를 등록해 주세요.");
    if ("f2r_bizplan_mentoring_add".equals(name)) {
      var job = records.owned(owner, args.path("recordId").asText());
      return Map.of(
          "url", workspace, "phase", job.phase, "message", "내 기록에서 근거를 확인하고 반영할 항목을 골라 주세요.");
    }
    var form = records.form(owner, args.path("formId").asText());
    if ("f2r_bizplan_form_read".equals(name)) return records.describe(form);
    records.requireConfirmed(form);
    int version = args.path("version").asInt(-1);
    if (version < 0 || version > form.revision) throw PlanHwpx.invalid();
    return Map.of(
        "downloadUrl",
        base
            + "/api/dashboard/codi-agent/meeting-records/"
            + business
            + "/forms/"
            + form.id
            + "/versions/"
            + version,
        "format",
        records.profile(form).output(),
        "version",
        version);
  }
}
