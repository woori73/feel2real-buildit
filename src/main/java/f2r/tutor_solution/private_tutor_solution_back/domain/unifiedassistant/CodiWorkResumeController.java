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
  @org.springframework.beans.factory.annotation.Autowired(required=false) private CodiAgentConversation pilot;
  private final CodiWorkAgent agent;

  /** personal=true면 업무 공간 없는 개인 비서(academyName=null, 학원 도구 없음). */
  record Session(String academyName, List<CodiWorkAgent.RestoredConversation> conversations, boolean agentEngine, boolean toolsConnected, boolean personal) {}

  @GetMapping("/api/dashboard/codi-agent/session")
  @PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
  public Session session(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    long academy = access.requireWorkspace(principal);
    if (academy == CodiAppAccess.PERSONAL) {
      if (pilot == null) throw new CodiAppAccess.NotReady();
      return new Session(null, pilot.resume(principal, academy), true, false, true);
    }
    String name = academies.findById(academy).map(Academy::getName).orElseThrow(CodiAppAccess.NotReady::new);
    return pilot == null ? new Session(name, agent.resume(principal, academy), false, false, false)
        : new Session(name, pilot.resume(principal, academy), true, pilot.connected(principal, academy), false);
  }
}
