package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service.NewStartConsultationService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 코디 도구 「NewStart 상담 운영자 답변 등록」(원장 지시 2026-12-17). 관리자 상담 화면의 [회원에게 답변]과 같은 서비스를 부른다.
 * 초안에는 상담 번호·지금 상태·답변 글자 수·첫 줄만 보이고, 원장이 대화에서 동의해야 회원에게 전달된다.
 */
@Component
public class CoordNewStartAnswer {

  static final String KIND = "NEWSTART_ANSWER";
  private static final int PREVIEW_CHARS = 60;

  private final NewStartConsultationService consultations;

  public CoordNewStartAnswer(NewStartConsultationService consultations) {
    this.consultations = consultations;
  }

  CoordActions.Draft prepare(AuthenticatedPrincipal p, Long consultationId, String content) {
    requireAdmin(p);
    if (consultationId == null || consultationId <= 0) throw new IllegalArgumentException("consultationId(상담 번호)를 알려 주세요.");
    String text = NewStartConsultationService.requireMessage(content);
    var status = consultations.adminStatus(p, consultationId);
    String first = text.lines().findFirst().orElse("").strip();
    if (first.length() > PREVIEW_CHARS) first = first.substring(0, PREVIEW_CHARS) + "…";
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("consultationId", consultationId);
    plan.put("content", text);
    plan.put("statusBefore", status.status());
    String title = "NewStart 상담 " + consultationId + "번 운영자 답변 · 지금 상태 " + status.statusLabel()
        + " · 답변 " + text.length() + "자 · 첫 줄 「" + first + "」 · 동의하면 회원에게 바로 전달됩니다.";
    return new CoordActions.Draft(KIND, plan, title, title);
  }

  /** 원장 동의 뒤 등록하고, 바뀐 상태를 다시 읽어 돌려준다. */
  Map<String, Object> execute(AuthenticatedPrincipal p, JsonNode plan) {
    requireAdmin(p);
    long id = plan.path("consultationId").asLong();
    var message = consultations.adminAnswer(p, id, plan.path("content").asString(""));
    var after = consultations.adminStatus(p, id);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("label", "NewStart 상담 운영자 답변");
    result.put("consultationId", id);
    result.put("messageId", message.messageId());
    result.put("status", after.status());
    result.put("statusLabel", after.statusLabel());
    return result;
  }

  private static void requireAdmin(AuthenticatedPrincipal p) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
  }
}
