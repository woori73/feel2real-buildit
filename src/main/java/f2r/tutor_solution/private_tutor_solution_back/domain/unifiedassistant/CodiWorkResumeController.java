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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class CodiWorkResumeController {
  private final CodiAppAccess access;
  private final AcademyRepository academies;
  private final CodiAgentConversation conversation;

  /** personal=true면 업무 공간 없는 개인 비서(academyName=null, 학원 도구 없음). */
  record Session(String academyName, List<CodiWorkAgent.RestoredConversation> conversations, boolean agentEngine, boolean toolsConnected, boolean personal, boolean wikiAuthorized) {}

  @GetMapping("/api/dashboard/codi-agent/session")
  @PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
  public Session session(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    long academy = access.requireWorkspace(principal);
    if (academy == CodiAppAccess.PERSONAL) {
      return new Session(null, conversation.resume(principal, academy), true, false, true, false);
    }
    String name = academies.findById(academy).map(Academy::getName).orElseThrow(CodiAppAccess.NotReady::new);
    var connections = conversation.connections(principal, academy);
    return new Session(name, conversation.resume(principal, academy), true, connections.f2r(), false, connections.wiki());
  }
}
