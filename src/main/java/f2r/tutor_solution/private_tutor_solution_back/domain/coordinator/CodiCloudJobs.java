package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiCloudSites;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class CodiCloudJobs {
  static final String KIND = "CLOUD_BROWSER";
  static final String SOURCE = "CODI_APPROVAL";
  private static final int LEASE_MINUTES = 20;
  private static final SecureRandom RANDOM = new SecureRandom();
  private final CoordJobRepository jobs;
  private final AcademyEasyBusinessLinkRepository links;
  private final CodiAppAccess access;
  private final ObjectMapper json;
  private final CodiCloudSites sites;

  @Value("${codi.cloud-browser.enabled:false}")
  private boolean enabled;

  public boolean available() { return enabled; }

  public record OwnerStatus(String status, String title, JsonNode result) {}
  public record Claim(String id, String lease, String preferredWorker, CodiCloudTask task, String siteHost,
                      String from, String through, JsonNode form) {
    @Override public String toString() { return "Cloud browser claim"; }
  }
  public record Authorization(CodiCloudTask task) {}

  /** Called only by the existing server-side approval button handler. */
  @Transactional
  public Map<String, String> approve(AuthenticatedPrincipal owner, long academy, String card, JsonNode args) {
    requireEnabled();
    if (access.requireAcademy(owner) != academy) throw missing();
    CodiCloudTask task = CodiCloudTask.parse(args);
    task.validate(args);
    sites.host(task);
    String reference = "cloud-" + UUID.fromString(card);
    jobs.lockDraftOwner(owner.userId());
    var existing = jobs.findByUserIdAndRequestId(owner.userId(), reference);
    if (existing.isPresent()) {
      CoordJob prior = existing.get();
      if (!matches(prior, academy) || CodiCloudTask.parse(plan(prior)) != task) throw missing();
      return Map.of("jobId", prior.getJobId());
    }
    var businesses = links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academy);
    if (businesses.size() != 1) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "코디에 연결된 사업체를 확인해 주세요.");
    }
    LocalDateTime now = now();
    var plan = json.createObjectNode().put("task", task.name()).put("academyId", academy)
        .put("preferredWorker", KIND).put("from", now.toLocalDate().withDayOfMonth(1).toString())
        .put("through", now.toLocalDate().toString());
    if (task == CodiCloudTask.HOMETAX_FILL) {
      var form = plan.putObject("form").put("period", args.path("period").asText());
      for (String field : CodiCloudTask.VAT_FIELDS) form.set(field, args.path(field));
    }
    String body = json.writeValueAsString(plan);
    var job = new CoordJob(UUID.randomUUID().toString(), owner.userId(),
        businesses.getFirst().getBusiness().getBusinessId(), reference, KIND, SOURCE, "코디", body,
        CoordinatorService.sha256(body), now, now.plusMinutes(25));
    job.moveTo(CoordJob.APPROVED, now);
    jobs.save(job);
    return Map.of("jobId", job.getJobId());
  }

  @Transactional
  public Claim claim(long academy, String device) {
    requireEnabled();
    LocalDateTime now = now();
    LocalDateTime stale = now.minusMinutes(LEASE_MINUTES);
    jobs.lockCloudAcademy(academy);
    jobs.failStaleCloudJobs(academy, now, stale);
    if (jobs.cloudRunning(academy, stale) > 0) return null;
    return jobs.nextCloudJob(academy, now).map(job -> {
      String lease = Base64.getUrlEncoder().withoutPadding().encodeToString(RANDOM.generateSeed(32));
      job.bindCloudWorker(leaseHash(device, lease));
      job.moveTo(CoordJob.RUNNING, now);
      JsonNode plan = plan(job);
      CodiCloudTask task = CodiCloudTask.parse(plan);
      return new Claim(job.getJobId(), lease, KIND, task, sites.host(task),
          plan.path("from").asText(), plan.path("through").asText(), plan.get("form"));
    }).orElse(null);
  }

  @Scheduled(fixedDelayString = "${codi.cloud-browser.sweep-delay-ms:60000}",
      initialDelayString = "${codi.cloud-browser.sweep-delay-ms:60000}")
  @Transactional
  public void failStaleCloudJobs() {
    if (!enabled) return;
    LocalDateTime now = now();
    jobs.failStaleCloudJobs(null, now, now.minusMinutes(LEASE_MINUTES));
  }

  /** A job lock stays held until the caller's vault transaction completes. */
  @Transactional
  public Authorization authorize(long academy, String device, String id, String lease) {
    return new Authorization(CodiCloudTask.parse(plan(running(academy, device, id, lease))));
  }

  @Transactional
  public void finish(long academy, String device, String id, String lease, JsonNode payload) {
    CoordJob job = running(academy, device, id, lease);
    CodiCloudTask task = CodiCloudTask.parse(plan(job));
    JsonNode result = CodiCloudResult.parse(json, task, payload);
    job.bindCloudWorker(null);
    LocalDateTime finished = now();
    job.complete(json.writeValueAsString(result), finished);
    if ("FAILED".equals(result.path("outcome").asText())) job.fail("클라우드 작업이 중단됐습니다.", finished);
  }

  @Transactional(readOnly = true)
  public OwnerStatus status(AuthenticatedPrincipal owner, long academy, String id) {
    if (access.requireAcademy(owner) != academy) throw missing();
    CoordJob job = jobs.findById(id).filter(j -> matches(j, academy) && j.getUserId().equals(owner.userId()))
        .orElseThrow(CodiCloudJobs::missing);
    String state = job.getStatus();
    JsonNode plan = plan(job);
    JsonNode result = job.getResultJson() == null ? null : json.readTree(job.getResultJson());
    LocalDateTime now = now();
    boolean leased = CoordJob.RUNNING.equals(state) && job.getUpdatedAt().isAfter(now.minusMinutes(LEASE_MINUTES));
    if (result == null && !leased && !job.getExpiresAt().isAfter(now)) state = CoordJob.EXPIRED;
    if (result != null) {
      result = result.deepCopy();
      ((tools.jackson.databind.node.ObjectNode) result)
          .put("from", LocalDate.parse(plan.path("from").asText()).toString())
          .put("through", LocalDate.parse(plan.path("through").asText()).toString());
    }
    return new OwnerStatus(state, CodiCloudTask.parse(plan).title(), result);
  }

  private CoordJob running(long academy, String device, String id, String lease) {
    requireEnabled();
    if (lease == null || !lease.matches("[A-Za-z0-9_-]{43}")) throw missing();
    CoordJob job = jobs.findLockedByJobIdAndKind(id, KIND).orElseThrow(CodiCloudJobs::missing);
    LocalDateTime now = now();
    if (!matches(job, academy) || !CoordJob.RUNNING.equals(job.getStatus())
        || !job.getUpdatedAt().isAfter(now.minusMinutes(LEASE_MINUTES))
        || job.getCloudWorkerClaimHash() == null || !MessageDigest.isEqual(
            job.getCloudWorkerClaimHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
            leaseHash(device, lease).getBytes(java.nio.charset.StandardCharsets.US_ASCII))) throw missing();
    return job;
  }

  private boolean matches(CoordJob job, long academy) {
    return KIND.equals(job.getKind()) && SOURCE.equals(job.getSource())
        && KIND.equals(plan(job).path("preferredWorker").asText())
        && plan(job).path("academyId").asLong() == academy;
  }

  private JsonNode plan(CoordJob job) { return json.readTree(job.getPlanJson()); }

  private static String leaseHash(String device, String lease) { return CoordinatorService.sha256(device + ":" + lease); }

  private static LocalDateTime now() { return LocalDateTime.now(KstTime.ZONE); }

  private void requireEnabled() {
    if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "클라우드 작업을 사용할 수 없습니다.");
  }

  private static ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
}
