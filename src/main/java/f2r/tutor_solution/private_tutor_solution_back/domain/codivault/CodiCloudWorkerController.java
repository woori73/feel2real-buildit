package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudJobs;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudTask;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

/** The worker's token and job lease narrow access to one approved academy and operation. */
@RestController
@RequestMapping("/api/codi-vault-worker/cloud")
@RequiredArgsConstructor
class CodiCloudWorkerController {
  private static final String LEASE = "X-Codi-Job-Lease";
  private static final String APPROVAL = "X-Codi-Vault-Approval";
  private final CodiVaultService vault;
  private final CodiVaultMemoryService memory;
  private final CodiVaultApprovalService approvals;
  private final CodiCloudJobs jobs;
  private final CodiCloudSites sites;

  record ApprovalRequest(String jobId) {}

  // Spring MVC may log the request and response objects at DEBUG or TRACE.
  record SensitiveResponse(@JsonValue Map<String, ?> body) {
    @Override public String toString() { return "[protected vault response]"; }
  }

  record SessionState(JsonNode value) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    SessionState {}
    @Override public String toString() { return "[protected session state]"; }
  }

  @ModelAttribute
  void disableCache(HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    response.setHeader(HttpHeaders.PRAGMA, "no-cache");
  }

  @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
  ResponseEntity<Void> malformedBody() {
    return ResponseEntity.badRequest().build();
  }

  @PostMapping("/claim")
  ResponseEntity<CodiCloudJobs.Claim> claim(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token) {
    var device = device(token);
    var claim = jobs.claim(device.getAcademyId(), device.getId());
    return claim == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(claim);
  }

  @PostMapping("/approvals")
  @Transactional
  public CodiVaultApprovalService.ApprovalView request(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token,
      @RequestHeader(LEASE) String lease, @RequestBody ApprovalRequest input) {
    var device = device(token);
    var task = task(device, input.jobId(), lease);
    return approvals.cloudRequest(device, task.siteCode(), task.purpose(), input.jobId());
  }

  @GetMapping("/approvals/{id}")
  @Transactional
  public CodiVaultApprovalService.ApprovalView approval(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token,
      @RequestHeader(LEASE) String lease, @PathVariable String id, @RequestParam String jobId) {
    var device = device(token);
    var task = task(device, jobId, lease);
    return approvals.cloudStatus(device, id, task.siteCode(), task.purpose(), jobId);
  }

  @PostMapping("/jobs/{job}/sessions/open")
  @Transactional
  public SensitiveResponse open(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token,
      @PathVariable String job, @RequestHeader(LEASE) String lease, @RequestHeader(APPROVAL) String approval) {
    var device = device(token);
    var task = approvedTask(device, job, lease, approval);
    return new SensitiveResponse(memory.openWorkerSession(device, sites.host(task), task.purpose(), job, approval));
  }

  @PostMapping("/jobs/{job}/sessions")
  @Transactional
  public Map<String, Object> save(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token,
      @PathVariable String job, @RequestHeader(LEASE) String lease, @RequestHeader(APPROVAL) String approval,
      @RequestBody SessionState state) {
    var device = device(token);
    var task = approvedTask(device, job, lease, approval);
    return memory.saveWorkerSession(device, sites.host(task), task.label(), state.value(), job);
  }

  @PostMapping("/jobs/{job}/secrets")
  @Transactional
  public SensitiveResponse password(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token,
      @PathVariable String job, @RequestHeader(LEASE) String lease, @RequestHeader(APPROVAL) String approval) {
    var device = device(token);
    var task = approvedTask(device, job, lease, approval);
    return new SensitiveResponse(Map.of("secret", vault.cloudPassword(device, task.siteCode(), task.purpose(), job, approval)));
  }

  @PostMapping("/jobs/{job}/finish")
  @Transactional
  public ResponseEntity<Void> finish(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token,
      @PathVariable String job, @RequestHeader(LEASE) String lease, @RequestBody JsonNode result) {
    var device = device(token);
    jobs.finish(device.getAcademyId(), device.getId(), job, lease, result);
    memory.finishWorkerJob(device, job);
    return ResponseEntity.noContent().build();
  }

  private CodiCloudTask task(CodiVaultDevice device, String job, String lease) {
    return jobs.authorize(device.getAcademyId(), device.getId(), job, lease).task();
  }

  private CodiCloudTask approvedTask(CodiVaultDevice device, String job, String lease, String approval) {
    CodiCloudTask task = task(device, job, lease);
    approvals.requireCloudApproval(device, approval, task.siteCode(), task.purpose(), job);
    return task;
  }

  private CodiVaultDevice device(String auth) {
    return vault.cloudDevice(CodiVaultWorkerController.bearer(auth));
  }
}
