package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/dashboard/codi-agent/catalog/templates")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiCatalogTemplatesController {
  private final CodiCatalogTemplates templates;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @ModelAttribute
  void guard(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    if (!"GET".equals(request.getMethod()) && !origins.contains(java.util.Objects.toString(request.getHeader("Origin"), ""))) {
      throw new AccessDeniedException("코디 화면에서 다시 시도해 주세요.");
    }
  }

  @GetMapping
  CodiCatalogTemplates.Listing list(@AuthenticationPrincipal AuthenticatedPrincipal owner) { return templates.list(owner); }

  @GetMapping("/{id}")
  CodiCatalogTemplates.Card get(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id) {
    return templates.get(owner, id);
  }

  @PostMapping(value = "/outline", consumes = MediaType.APPLICATION_JSON_VALUE)
  List<String> outline(@AuthenticationPrincipal AuthenticatedPrincipal owner, @RequestBody CodiCatalogTemplates.PublishRequest request) {
    return templates.preview(owner, request).sentences();
  }

  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  CodiCatalogTemplates.Card create(@AuthenticationPrincipal AuthenticatedPrincipal owner, @RequestBody CodiCatalogTemplates.PublishRequest request) {
    return templates.save(owner, null, request);
  }

  @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  CodiCatalogTemplates.Card update(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id,
      @RequestBody CodiCatalogTemplates.PublishRequest request) { return templates.save(owner, id, request); }

  @PostMapping(value = "/{id}/adapt", consumes = MediaType.APPLICATION_JSON_VALUE)
  CodiCatalogTemplates.Draft adapt(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id) {
    return templates.adapt(owner, id);
  }

  @PostMapping(value = "/{id}/approve", consumes = MediaType.APPLICATION_JSON_VALUE)
  CodiCatalogTemplates.Copy approve(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id,
      @RequestBody CodiCatalogTemplates.ApproveRequest request) { return templates.approve(owner, id, request); }
}
