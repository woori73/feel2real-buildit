package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class CodiHometaxJobs {
  static final String SOURCE = "HOMETAX_DEMO";
  public static final String TYPE = "HOMETAX_FILL";
  static final String PC = "ACADEMY_PC";
  static final String INSTRUCTIONS = "학원 PC에서 tools/f2r-pc/hometax/rehearse.py를 동봉한 가명 장부와 --live-job 작업번호로 실행하세요. screen_ticket은 PC의 숨김 입력 또는 CODI_SCREEN_TICKET으로만 전달하세요. "
      + "시험 금고가 연결되었으면 --check-vault로 시연 인증서 준비 상태를 확인하세요. "
      + "원장 확인 대기 화면에서 멈추세요. 세무 제출은 하지 마세요. f2r_pc_task_finish에는 outcome DONE 또는 FAILED와 고정 요약 ‘입력 연습’만 보내세요.";
  private final CodiAppAccess access;
  private final CodiDemoTuition demo;
  private final CoordJobRepository jobs;
  private final AcademyEasyBusinessLinkRepository links;
  private final ObjectMapper json;

  Long academy(AuthenticatedPrincipal owner) {
    Long id = access.enabledAcademy(owner);
    return id != null && demo.available(id) ? id : null;
  }

  @Transactional
  public Map<String, Object> queue(AuthenticatedPrincipal owner, long academy, String cardId) {
    if (!Objects.equals(academy(owner), academy)) throw new AccessDeniedException("시연 학원 전용입니다.");
    String requestId = "hometax-" + UUID.fromString(cardId);
    jobs.lockDraftOwner(owner.userId());
    var prior = jobs.findByUserIdAndRequestId(owner.userId(), requestId);
    if (prior.isPresent()) {
      var existing = prior.get();
      if (!SOURCE.equals(existing.getSource()) || CoordPcTaskService.academyId(existing) != academy)
        throw new IllegalStateException("다른 작업에 사용된 요청입니다.");
      return Map.of("jobId", existing.getJobId());
    }
    var businesses = links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academy);
    if (businesses.size() != 1) throw new IllegalStateException("시연 학원의 연결 사업체를 확인해 주세요.");
    var plan = Map.of("type", TYPE, "action", CoordPcTaskService.KIND, "academyId", academy,
        "title", "홈택스 입력 연습", "preferredWorker", PC, "exam", Map.of());
    String body = json.writeValueAsString(plan);
    var now = LocalDateTime.now(KstTime.ZONE);
    var job = new CoordJob(UUID.randomUUID().toString(), owner.userId(), businesses.getFirst().getBusiness().getBusinessId(),
        requestId, CoordPcTaskService.KIND, SOURCE, "코디 시연", body, CoordinatorService.sha256(body), now, now.plusDays(1));
    job.moveTo(CoordJob.QUEUED, now);
    jobs.save(job);
    return Map.of("jobId", job.getJobId());
  }
}
