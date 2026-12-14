package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/dashboard/codi-agent/catalog")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiTaskCatalogController {
  private final CodiTaskCatalog catalog;

  @GetMapping
  ResponseEntity<CodiTaskCatalog.Listing> list(@AuthenticationPrincipal AuthenticatedPrincipal owner) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(catalog.list(owner));
  }

  @PostMapping(value = "/{id}/start", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void start(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String id) {
    catalog.start(owner, id);
  }
}
