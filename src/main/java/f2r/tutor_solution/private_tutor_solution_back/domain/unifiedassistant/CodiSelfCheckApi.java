package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 코디 자동 점검의 최근 결과(운영자만). 새것부터 최대 60건. */
@RestController
@RequiredArgsConstructor
class CodiSelfCheckApi {
  private final CodiSelfCheck check;

  @GetMapping("/api/dashboard/codi-agent/self-check")
  @PreAuthorize("hasRole('ADMIN')")
  ResponseEntity<List<CodiSelfCheck.Result>> read() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(check.recent());
  }
}
