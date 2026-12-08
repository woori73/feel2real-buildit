package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiCloudSites;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.AcademyEasyBusinessLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiCloudJobsTest {
  private final CoordJobRepository repository = mock(CoordJobRepository.class);
  private final JsonMapper json = JsonMapper.builder().build();
  private final AcademyEasyBusinessLinkRepository links = mock(AcademyEasyBusinessLinkRepository.class);
  private final CodiAppAccess access = mock(CodiAppAccess.class);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(4L, "fixture-owner", "TUTOR");
  private final CodiCloudJobs service = new CodiCloudJobs(repository, links, access, json, mock(CodiCloudSites.class));

  CodiCloudJobsTest() {
    ReflectionTestUtils.setField(service, "enabled", true);
  }

  @Test
  void givenNoApproval_whenWorkerClaims_thenNoJobIsStarted() {
    when(repository.nextCloudJob(eq(12L), any())).thenReturn(Optional.empty());
    assertThat(service.claim(12L, "worker-a")).isNull();
    verify(repository, never()).save(any());
  }

  @Test
  void givenApprovedOwnedJob_whenWorkerClaims_thenOnlyItsLeaseCanUseVault() {
    var job = job();
    job.moveTo(CoordJob.APPROVED, LocalDateTime.now(KstTime.ZONE));
    when(repository.nextCloudJob(eq(12L), any())).thenReturn(Optional.of(job));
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

  @Test
  void givenStaleRunningJob_whenWorkerPolls_thenMarkStaleJobsBeforeSelectingOnlyApprovedJobs() {
    // given
    when(repository.failStaleCloudJobs(eq(12L), any(), any())).thenReturn(1);
    when(repository.nextCloudJob(eq(12L), any())).thenReturn(Optional.empty());

    // when
    var claim = service.claim(12L, "worker-a");

    // then
    var order = inOrder(repository);
    order.verify(repository).lockCloudAcademy(12L);
    order.verify(repository).failStaleCloudJobs(eq(12L), any(), any());
    order.verify(repository).nextCloudJob(eq(12L), any());
    assertThat(claim).isNull();
  }

  @Test
  void givenSchedulerRunsWithoutPollers_whenItSweeps_thenAllAcademiesStaleJobsAreClosed() {
    // given
    var now = ArgumentCaptor.forClass(LocalDateTime.class);
    var cutoff = ArgumentCaptor.forClass(LocalDateTime.class);

    // when
    service.failStaleCloudJobs();

    // then
    verify(repository).failStaleCloudJobs(isNull(), now.capture(), cutoff.capture());
    assertThat(cutoff.getValue()).isEqualTo(now.getValue().minusMinutes(20));
    verify(repository, never()).nextCloudJob(anyLong(), any());
  }

  @Test
  void givenTheApprovedWorkerReportsFailure_whenFinishing_thenTheJobIsTerminal() {
    // given
    var job = job();
    job.moveTo(CoordJob.APPROVED, LocalDateTime.now(KstTime.ZONE));
    when(repository.nextCloudJob(eq(12L), any())).thenReturn(Optional.of(job));
    when(repository.findLockedByJobIdAndKind("job", CodiCloudJobs.KIND)).thenReturn(Optional.of(job));
    var claim = service.claim(12L, "worker-a");

    // when
    service.finish(12L, "worker-a", job.getJobId(), claim.lease(), json.createObjectNode().put("outcome", "FAILED"));

    // then
    assertThat(job.getStatus()).isEqualTo(CoordJob.FAILED);
    assertThat(job.getCloudWorkerClaimHash()).isNull();
    assertThat(job.getResultJson()).contains("FAILED");
  }

  @Test
  void givenOwnedApproval_whenApprovingThenRetrying_thenTheSameJobIsReturned() {
    // given
    when(access.requireAcademy(owner)).thenReturn(12L);
    var link = mock(AcademyEasyBusinessLink.class);
    var business = mock(EasyBusiness.class);
    when(business.getBusinessId()).thenReturn(1L);
    when(link.getBusiness()).thenReturn(business);
    when(links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(12L)).thenReturn(List.of(link));
    var card = UUID.randomUUID().toString();
    var args = json.createObjectNode().put("task", "CARD_SALES");
    var captured = ArgumentCaptor.forClass(CoordJob.class);

    // when
    var created = service.approve(owner, 12L, card, args);
    verify(repository).save(captured.capture());
    var job = captured.getValue();
    when(repository.findByUserIdAndRequestId(4L, "cloud-" + card)).thenReturn(Optional.of(job));
    var retried = service.approve(owner, 12L, card, args);

    // then
    assertThat(retried).isEqualTo(created);
    assertThat(job.getStatus()).isEqualTo(CoordJob.APPROVED);
    verify(repository, times(1)).save(any());
    assertThatThrownBy(() -> service.approve(owner, 13L, card, args)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenAnOwnedCompletedJob_whenReadingStatus_thenOnlyTheOwnerGetsTheResult() {
    // given
    when(access.requireAcademy(owner)).thenReturn(12L);
    var someoneElse = new AuthenticatedPrincipal(9L, "fixture-other", "TUTOR");
    when(access.requireAcademy(someoneElse)).thenReturn(12L);
    var job = job();
    job.complete("{\"outcome\":\"DONE\",\"total\":12000}", LocalDateTime.now(KstTime.ZONE));
    when(repository.findById("job")).thenReturn(Optional.of(job));

    // when
    var status = service.status(owner, 12L, "job");

    // then
    assertThat(status.status()).isEqualTo(CoordJob.COMPLETED);
    assertThat(status.result().path("total").asLong()).isEqualTo(12_000L);
    assertThat(status.result().path("from").asText()).isEqualTo("2026-12-01");
    assertThatThrownBy(() -> service.status(someoneElse, 12L, "job")).isInstanceOf(ResponseStatusException.class);
  }

  private CoordJob job() {
    var now = LocalDateTime.now(KstTime.ZONE);
    return new CoordJob("job", 4L, 1L, "card", CodiCloudJobs.KIND, CodiCloudJobs.SOURCE, "코디",
        """
        {"task":"CARD_SALES","academyId":12,"preferredWorker":"CLOUD_BROWSER","from":"2026-12-01","through":"2026-12-08"}
        """, "planHash", now, now.plusMinutes(15));
  }
}
