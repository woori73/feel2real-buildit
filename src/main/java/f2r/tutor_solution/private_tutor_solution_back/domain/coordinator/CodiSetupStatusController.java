package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CodiSetupStatusController {
  private final CodiSetupStatusService service;

  @GetMapping("/api/codi/setup-status")
  public ResponseEntity<Map<String, CodiSetupStatusService.Step>> status(
      @AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestParam(required = false) Long businessId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.status(principal, businessId).appSteps());
  }
}
