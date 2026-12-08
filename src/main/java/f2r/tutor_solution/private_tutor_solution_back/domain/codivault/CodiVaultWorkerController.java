package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

/**
 * 학원 PC 작업(HOMETAX_FILL 등) 전용. 로그인 대신 「코디 금고」에서 발급한 PC 열쇠(Bearer cv_…)로 부른다.
 * MCP·코디 대화에는 이 길이 없다. 계약: docs/codi/CODI_VAULT_WORKER_r1.md
 */
@RestController
@RequestMapping("/api/codi-vault-worker")
class CodiVaultWorkerController {
  private final CodiVaultService vault;
  private final CodiVaultMemoryService memory;
  private final CodiVaultApprovalService approvals;

  CodiVaultWorkerController(CodiVaultService vault, CodiVaultMemoryService memory, CodiVaultApprovalService approvals) {
    this.vault = vault;
    this.memory = memory;
    this.approvals = approvals;
  }

  record SecretRequest(String itemId, String purpose, String jobId, String approvalId) {}

  record SessionSave(String site, String label, JsonNode state, String jobId) {}

  record ApprovalRequest(String itemId, String site, String purpose, String jobId) {}

  record SessionOpen(String site, String purpose, String jobId, String approvalId) {}

  record ProfileRequest(String purpose, String jobId) {}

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
    return vault.workerSecret(bearer(auth), in.itemId(), in.purpose(), in.jobId(), in.approvalId());
  }

  /** 로그인 성공 직후 storageState 저장. 사이트 로그인 유지가 꺼져 있으면 saved=false. */
  @PostMapping("/sessions")
  Map<String, Object> saveSession(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      @RequestBody SessionSave in, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return memory.workerSaveSession(bearer(auth), in.site(), in.label(), in.state(), in.jobId());
  }

  @PostMapping("/sessions/open")
  Map<String, Object> openSession(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      @RequestBody SessionOpen in, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("Pragma", "no-cache");
    return memory.workerOpenSession(bearer(auth), in.site(), in.purpose(), in.jobId(), in.approvalId());
  }

  @PostMapping("/profile")
  Map<String, Object> profile(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      @RequestBody ProfileRequest in, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("Pragma", "no-cache");
    return memory.workerProfile(bearer(auth), in.purpose(), in.jobId());
  }

  /** 인증서·홈택스·카드사 값을 꺼내기 전 원장 승인 요청. 오늘 같은 site를 승인했으면 바로 APPROVED(자동 승인). */
  @PostMapping("/approvals")
  CodiVaultApprovalService.ApprovalView requestApproval(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth, @RequestBody ApprovalRequest in,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return approvals.workerRequest(bearer(auth), in.itemId(), in.site(), in.purpose(), in.jobId());
  }

  /** 승인 상태. PENDING이면 몇 초 뒤 다시, EXPIRED·DENIED면 작업을 멈춘다. */
  @GetMapping("/approvals/{id}")
  CodiVaultApprovalService.ApprovalView approval(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth, @PathVariable String id,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return approvals.workerStatus(bearer(auth), id);
  }

  /** 작업 끝. 이 작업에서 「아니요」를 받은 사이트의 로그인 상태를 지운다. */
  @PostMapping("/jobs/{jobId}/finish")
  Map<String, Object> finishJob(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      @PathVariable String jobId, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return memory.workerFinishJob(bearer(auth), jobId);
  }

  static String bearer(String auth) {
    return auth != null && auth.startsWith("Bearer ") ? auth.substring(7).strip() : null;
  }
}
