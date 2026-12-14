package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class CodiAbsenceScheduleApi {
  private final CodiScheduledAbsences schedules;

  @GetMapping("/api/dashboard/codi-agent/absence-schedule")
  @PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
  ResponseEntity<List<CodiScheduledAbsences.View>> read(@AuthenticationPrincipal AuthenticatedPrincipal owner) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(schedules.status(owner));
  }
}
