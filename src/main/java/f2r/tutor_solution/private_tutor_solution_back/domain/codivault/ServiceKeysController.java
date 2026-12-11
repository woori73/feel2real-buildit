package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 「열쇠 한곳」 API(관리자만, 같은 사이트 화면에서만 바꾸기). 응답에는 값이 없다(이름·상태·바꾼 날만).
 * 값을 넣거나 지우면 비공개 작업자 저장소의 금고 백업도 바로 맞춘다.
 */
@RestController
@RequestMapping("/api/admin/service-keys")
@PreAuthorize("hasRole('ADMIN')")
class ServiceKeysController {
  private final ServiceKeys keys;
  private final VaultBackup backup;
  private final List<String> origins;

  ServiceKeysController(ServiceKeys keys, VaultBackup backup,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.keys = keys;
    this.backup = backup;
    this.origins = origins;
  }

  record ValueInput(String value) {
    @Override public String toString() { return "ValueInput[redacted]"; }
  }

  record RestoreInput(String githubToken) {
    @Override public String toString() { return "RestoreInput[redacted]"; }
  }

  record Listing(List<ServiceKeys.Row> keys, VaultBackup.Status backup) {}

  @ModelAttribute
  void guard(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!request.getMethod().equals("GET") && !origins.contains(Objects.toString(request.getHeader("Origin"), ""))) {
      throw new AccessDeniedException("열쇠 화면에서 다시 시도해 주세요.");
    }
  }

  @GetMapping
  Listing list(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return new Listing(keys.rows(principal), backup.status(principal));
  }

  @PutMapping("/{name}")
  ServiceKeys.Row save(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable String name,
      @RequestBody ValueInput in) {
    ServiceKeys.Row row = keys.save(principal, name, in == null ? null : in.value());
    backup.pushQuietly();
    return row;
  }

  @DeleteMapping("/{name}")
  ServiceKeys.Row clear(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable String name) {
    ServiceKeys.Row row = keys.clear(principal, name);
    backup.pushQuietly();
    return row;
  }

  @PostMapping("/backup")
  Map<String, String> backupNow(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    ServiceKeys.requireAdmin(principal);
    return Map.of("status", backup.pushQuietly());
  }

  @PostMapping("/restore")
  VaultBackup.Restored restore(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody(required = false) RestoreInput in) {
    return backup.restoreFromGithub(principal, in == null ? null : in.githubToken());
  }
}
