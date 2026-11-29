package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/dashboard/codi-agent")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
public class CodiWorkAgentController {
  private final CodiWorkAgent agent;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @PostMapping("/conversation")
  public CodiWorkAgent.Answer send(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody CodiWorkAgent.Request body, HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!origins.contains(request.getHeader("Origin") == null ? "" : request.getHeader("Origin"))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    }
    return agent.send(principal, body);
  }
}
