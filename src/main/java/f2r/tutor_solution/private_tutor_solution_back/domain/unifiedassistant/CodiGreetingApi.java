package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class CodiGreetingApi {
  private final CodiGreeting greeting;

  @GetMapping("/api/dashboard/codi-agent/greeting")
  @PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
  ResponseEntity<CodiGreeting.Greeting> read(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(greeting.read(principal));
  }
}
