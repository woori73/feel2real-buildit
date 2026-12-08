package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiCloudSites;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiCloudJobsTest {
  private final CoordJobRepository repository = mock(CoordJobRepository.class);
  private final JsonMapper json = JsonMapper.builder().build();
  private final CodiCloudJobs service = new CodiCloudJobs(repository,
      mock(AcademyEasyBusinessLinkRepository.class), mock(CodiAppAccess.class), json, mock(CodiCloudSites.class));

  CodiCloudJobsTest() {
    ReflectionTestUtils.setField(service, "enabled", true);
  }

  @Test
  void givenNoApproval_whenWorkerClaims_thenNoJobIsStarted() {
    when(repository.nextCloudJob(eq(12L), any(), any())).thenReturn(Optional.empty());
    assertThat(service.claim(12L, "worker-a")).isNull();
    verify(repository, never()).save(any());
  }

  @Test
  void givenApprovedOwnedJob_whenWorkerClaims_thenOnlyItsLeaseCanUseVault() {
    var job = job();
    job.moveTo(CoordJob.APPROVED, LocalDateTime.now(KstTime.ZONE));
    when(repository.nextCloudJob(eq(12L), any(), any())).thenReturn(Optional.of(job));
    when(repository.findLockedByJobIdAndKind("job", CodiCloudJobs.KIND)).thenReturn(Optional.of(job));

    var claim = service.claim(12L, "worker-a");

    assertThat(claim.preferredWorker()).isEqualTo("CLOUD_BROWSER");
    assertThat(job.getCloudWorkerClaimHash()).hasSize(64).doesNotContain(claim.lease());
    assertThat(service.authorize(12L, "worker-a", job.getJobId(), claim.lease()).task()).isEqualTo(CodiCloudTask.CARD_SALES);
    assertThatThrownBy(() -> service.authorize(13L, "worker-a", job.getJobId(), claim.lease()))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.authorize(12L, "worker-b", job.getJobId(), claim.lease()))
        .isInstanceOf(ResponseStatusException.class);

    service.finish(12L, "worker-a", job.getJobId(), claim.lease(), json.createObjectNode().put("outcome", "PHONE_REQUIRED"));

    assertThat(job.getStatus()).isEqualTo(CoordJob.COMPLETED);
    assertThat(job.getResultJson()).contains("PHONE_REQUIRED");
    assertThat(job.getCloudWorkerClaimHash()).isNull();
    assertThatThrownBy(() -> service.authorize(12L, "worker-a", job.getJobId(), claim.lease()))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenAResultContainingCredentials_whenProcessed_thenItIsRejected() {
    var result = json.readTree("""
        {"outcome":"DONE","total":1000,"rows":[{"issuer":"신한","amount":1000,"lastFour":"4321000011115678"}]}
        """);
    assertThatThrownBy(() -> CodiCloudResult.parse(json, CodiCloudTask.CARD_SALES, result))
        .isInstanceOf(ResponseStatusException.class);
    var usage = json.readTree("""
        {"outcome":"DONE","total":1000,"count":2,"cookie":"fake-cookie"}
        """);
    assertThatThrownBy(() -> CodiCloudResult.parse(json, CodiCloudTask.KB_USAGE, usage))
        .isInstanceOf(ResponseStatusException.class);
  }

  private CoordJob job() {
    var now = LocalDateTime.now(KstTime.ZONE);
    return new CoordJob("job", 4L, 1L, "card", CodiCloudJobs.KIND, CodiCloudJobs.SOURCE, "코디",
        """
        {"task":"CARD_SALES","academyId":12,"preferredWorker":"CLOUD_BROWSER","from":"2026-12-01","through":"2026-12-08"}
        """, "planHash", now, now.plusMinutes(15));
  }
}
