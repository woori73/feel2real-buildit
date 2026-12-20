package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardAttendanceService {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Set<String> TYPES = Set.of("CHECK_IN", "ABSENT", "LATE", "EARLY_LEAVE");
  private final CoordinatorService coordinator;
  private final CoordJobRepository jobs;
  private final EasyTutorAccessService access;
  private final ParentNoticeService owners;
  @org.springframework.beans.factory.annotation.Value("${buildit.unified-assistant.write-enabled:false}")
  private boolean writeEnabled;

  public static final class WritesDisabled extends ResponseStatusException {
    public WritesDisabled() { super(HttpStatus.FORBIDDEN, "학원 업무 쓰기가 비활성 상태입니다."); }
  }

  private void requireWrites() {
    if (!writeEnabled) throw new WritesDisabled();
  }

  public record Search(Long businessId, String query) {}
  public record Decision(String jobId, String planHash) {}

  @Transactional(readOnly = true)
  public Map<String, Object> search(AuthenticatedPrincipal principal, Search request) {
    String stage = "OWNER";
    try {
      owners.requireOwner(principal);
      String query = request.query() == null ? "" : request.query().strip();
      if (query.isEmpty() || query.length() > 100) throw new IllegalArgumentException("학생 이름을 100자 이내로 입력하세요.");
      stage = "ALLOWED_BUSINESSES";
      List<EasyBusinessResponse> businesses = access.allowedBusinesses(principal);
      if (request.businessId() == null && businesses.size() > 1) {
        return Map.of("status", "BUSINESS_REQUIRED", "businesses", businesses);
      }
      stage = "SELECT_BUSINESS";
      Long businessId = business(principal, request.businessId(), businesses);
      stage = "STUDENT_SEARCH";
      return coordinator.searchStudents(businessId, query, principal.requiresLinkedStudent());
    } catch (AccessDeniedException | ResponseStatusException denial) {
      if (principal != null && principal.codiAcademyId() != null
          && (!(denial instanceof ResponseStatusException status) || status.getStatusCode().value() == 403)) {
        log.warn("codi_attendance_search_denied academy={} stage={} reason={}", principal.codiAcademyId(),
            stage, denial instanceof NoAvailableBusiness ? "NO_AVAILABLE_BUSINESS" : "FORBIDDEN");
      }
      throw denial;
    }
  }

  /** Verify persisted status as another tab may already have processed the job. */
  @Transactional(readOnly = true)
  public boolean awaitingApproval(AuthenticatedPrincipal owner, Decision decision) {
    var allowed = access.allowedBusinesses(owner);
    return jobs.findById(decision.jobId())
        .filter(job -> owner.userId().equals(job.getUserId()) && "DASHBOARD".equals(job.getSource())
            && Set.of("ATTENDANCE", CodiBatchAttendance.KIND).contains(job.getKind()) && decision.planHash().equals(job.getPlanHash())
            && CoordJob.REVIEW_REQUIRED.equals(job.getStatus())
            && job.getExpiresAt().isAfter(java.time.LocalDateTime.now(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE))
            && allowed.stream().anyMatch(b -> b.businessId().equals(job.getBusinessId())))
        .isPresent();
  }

  @Transactional
  public Map<String, Object> preview(AuthenticatedPrincipal principal, CoordinatorService.AttendanceRequest request) {
    owners.requireOwner(principal);
    requireWrites();
    Long businessId = business(principal, request.businessId(), access.allowedBusinesses(principal));
    String requestId = CoordinatorService.requireRequestId(request.requestId());
    if (!TYPES.contains(request.eventType() == null ? "" : request.eventType())) {
      throw new IllegalArgumentException("출결 구분을 선택하세요.");
    }
    jobs.lockDraftOwner(principal.userId());
    CoordJob replay = jobs.findByUserIdAndRequestId(principal.userId(), requestId).orElse(null);
    if (replay != null) requireScope(replay, businessId);
    return response(coordinator.attendanceDraft(principal, "DASHBOARD", null, request, "", businessId, replay));
  }

  @Transactional
  public Map<String, Object> confirm(AuthenticatedPrincipal principal, Decision request) {
    requireWrites();
    CoordJob job = owned(principal, request);
    if (CoordJob.REVIEW_REQUIRED.equals(job.getStatus())) {
      coordinator.confirmDashboardAttendance(principal, job, request.planHash());
    }
    return jobResponse(job);
  }

  @Transactional
  public Map<String, Object> undo(AuthenticatedPrincipal principal, Decision request) {
    requireWrites();
    CoordJob job = owned(principal, request);
    if (!CoordJob.CANCELLED.equals(job.getStatus())) {
      coordinator.undo(principal, job, null, "", "DASHBOARD");
    }
    return jobResponse(job);
  }

  private CoordJob owned(AuthenticatedPrincipal principal, Decision request) {
    owners.requireOwner(principal);
    jobs.lockDraftOwner(principal.userId());
    CoordJob job = jobs.findLockedByJobIdAndUserIdAndKindAndSource(
        request.jobId() == null ? "" : request.jobId(), principal.userId(), "ATTENDANCE", "DASHBOARD")
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "출결 초안을 찾을 수 없습니다."));
    access.requireAllowedBusiness(principal, job.getBusinessId());
    if (request.planHash() == null || !MessageDigest.isEqual(
        job.getPlanHash().getBytes(StandardCharsets.UTF_8), request.planHash().getBytes(StandardCharsets.UTF_8))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "확인한 초안과 일치하지 않습니다.");
    }
    return job;
  }

  private static void requireScope(CoordJob job, Long businessId) {
    if (!"ATTENDANCE".equals(job.getKind()) || !"DASHBOARD".equals(job.getSource())
        || !businessId.equals(job.getBusinessId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "다른 업무에 사용된 요청 ID입니다.");
    }
  }

  public static final class NoAvailableBusiness extends AccessDeniedException {
    public NoAvailableBusiness() { super("연결된 사업체가 없습니다."); }
  }

  private Long business(AuthenticatedPrincipal principal, Long requested, List<EasyBusinessResponse> choices) {
    if (requested != null) {
      access.requireAllowedBusiness(principal, requested);
      return requested;
    }
    if (choices.isEmpty()) throw new NoAvailableBusiness();
    if (choices.size() != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "사업체를 선택해 주세요.");
    return choices.getFirst().businessId();
  }

  private Map<String, Object> jobResponse(CoordJob job) {
    Map<String, Object> result = response(coordinator.view(job, "", false));
    result.put("planHash", job.getPlanHash());
    if (CoordJob.FAILED.equals(job.getStatus()) && CoordinatorService.ATTENDANCE_DUPLICATE.equals(job.getError())) {
      result.put("status", "ALREADY_RECORDED");
      result.put("message", "같은 날짜와 구분의 출결이 이미 있어 추가 기록하지 않았습니다.");
    }
    return result;
  }

  private static Map<String, Object> response(Map<String, Object> source) {
    Map<String, Object> result = new LinkedHashMap<>();
    for (String key : List.of("jobId", "status", "summary", "planHash", "result", "createdAt", "expiresAt", "eventId", "sendPageUrl")) {
      if (source.containsKey(key)) result.put(key, JSON.convertValue(source.get(key), Object.class));
    }
    String status = String.valueOf(source.get("status"));
    result.put("message", switch (status) {
      case "review_required" -> "출결 초안입니다. 원장님이 승인하면 기록됩니다.";
      case "completed" -> "출결을 기록했습니다.";
      case "cancelled" -> "출결 기록을 취소했습니다.";
      case "ALREADY_RECORDED" -> "같은 날짜와 구분의 출결이 이미 있습니다.";
      case "expired" -> "초안이 만료됐습니다. 다시 요청해 주세요.";
      default -> "출결 요청 상태를 확인해 주세요.";
    });
    return result;
  }
}
