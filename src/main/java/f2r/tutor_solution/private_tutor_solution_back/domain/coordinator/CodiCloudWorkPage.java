package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiCloudWorkPage {
  private final CodiCloudJobs jobs;
  private final CodiAppAccess codi;

  @GetMapping("/codi/cloud-work/{id}")
  String view(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID id,
      HttpServletResponse response) {
    status(principal, id, response);
    return "codi_cloud_work";
  }

  @GetMapping("/api/dashboard/codi-agent/cloud-work/{id}")
  @ResponseBody
  CodiCloudJobs.OwnerStatus status(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID id,
      HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    return jobs.status(principal, codi.requireAcademy(principal), id.toString());
  }

  @GetMapping("/api/dashboard/codi-agent/cloud-work/{id}/csv")
  ResponseEntity<String> csv(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID id,
      HttpServletResponse response) {
    var result = status(principal, id, response).result();
    if (result == null || !result.hasNonNull("count")) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=codi-card-usage.csv")
        .body("\uFEFF시작일,종료일,합계(원),건수\n"
            + result.path("from").asText() + "," + result.path("through").asText() + ","
            + result.path("total").asLong() + "," + result.path("count").asLong() + "\n");
  }
}
