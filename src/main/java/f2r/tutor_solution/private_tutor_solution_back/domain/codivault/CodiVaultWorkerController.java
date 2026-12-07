package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

/**
 * 학원 PC 작업(HOMETAX_FILL 등) 전용. 로그인 대신 「코디 기억 설정」에서 발급한 PC 열쇠(Bearer cv_…)로 부른다.
 * MCP·코디 대화에는 이 길이 없다. 계약: docs/codi/CODI_VAULT_WORKER_r1.md
 */
@RestController
@RequestMapping("/api/codi-vault-worker")
class CodiVaultWorkerController {
  private final CodiVaultService vault;

  CodiVaultWorkerController(CodiVaultService vault) {
    this.vault = vault;
  }

  record SecretRequest(String itemId, String purpose, String jobId) {}

  @GetMapping("/items")
  List<CodiVaultService.ItemView> items(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return vault.workerItems(bearer(auth));
  }

  @PostMapping("/secrets")
  Map<String, Object> secret(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      @RequestBody SecretRequest in, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("Pragma", "no-cache");
    return vault.workerSecret(bearer(auth), in.itemId(), in.purpose(), in.jobId());
  }

  static String bearer(String auth) {
    return auth != null && auth.startsWith("Bearer ") ? auth.substring(7).strip() : null;
  }
}
