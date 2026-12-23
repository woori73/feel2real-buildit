package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class CodiWorkResumeController {
  private final CodiAppAccess access;
  private final AcademyRepository academies;
  private final CodiAgentConversation conversation;

  /** personal=true면 업무 공간 없는 개인 비서(academyName=null, 학원 도구 없음). */
  record Session(String academyName, List<CodiWorkAgent.RestoredConversation> conversations, boolean agentEngine, boolean toolsConnected, boolean personal) {}

  /** conversation: 지난 대화 목록에서 연 대화 id(없으면 지금 대화). 내 방의 대화가 아니면 404. */
  @GetMapping("/api/dashboard/codi-agent/session")
  @PreAuthorize("hasAnyRole('ADMIN','TUTOR') or @codiMemberGate.allows(principal)")
  public Session session(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(name = "conversation", required = false) java.util.UUID opened, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    long academy = access.requireWorkspace(principal);
    if (academy == CodiAppAccess.PERSONAL) {
      return new Session(null, conversation.resume(principal, academy, opened), true, false, true);
    }
    String name = academies.findById(academy).map(Academy::getName).orElseThrow(CodiAppAccess.NotReady::new);
    return new Session(name, conversation.resume(principal, academy, opened), true,
        conversation.connected(principal, academy), false);
  }
}
