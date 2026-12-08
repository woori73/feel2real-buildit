package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudJobs;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudTask;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiCloudVaultApprovalTest {
  private static final String JOB = "da948dcc-5d8c-4fd6-8922-360d5ccd62de";
  private static final CodiCloudTask TASK = CodiCloudTask.CARD_SALES;
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-08T07:00:00Z"), KstTime.ZONE);
  private final CodiVaultApprovalRepository repository = mock(CodiVaultApprovalRepository.class);
  private final CodiVaultService vault = mock(CodiVaultService.class);
  private final CodiVaultMemoryService memory = mock(CodiVaultMemoryService.class);
  private final CodiCloudJobs jobs = mock(CodiCloudJobs.class);
  private final CodiCloudSites sites = mock(CodiCloudSites.class);
  private final CodiVaultDevice device = new CodiVaultDevice(12L, "테스트", "fixture-hash", 4L, LocalDateTime.now(clock));
  private final CodiVaultApprovalService approvals = new CodiVaultApprovalService(
      vault, mock(CodiVaultItemRepository.class), repository, mock(CodiVaultEventRepository.class), clock);
  private final CodiCloudWorkerController controller = new CodiCloudWorkerController(vault, memory, approvals, jobs, sites);

  @Test
  void givenPendingOrForeignApproval_whenOpeningSessionOrSecret_thenNoVaultValueIsRead() {
    var pending = approval(JOB);
    var otherJob = approval("other-job");
    otherJob.decide(CodiVaultApproval.APPROVED, "USER:4", LocalDateTime.now(clock));
    when(repository.findByIdAndAcademyId(pending.getId(), 12L)).thenReturn(Optional.of(pending));
    when(repository.findByIdAndAcademyId(otherJob.getId(), 12L)).thenReturn(Optional.of(otherJob));
    prepareLease();

    assertThatThrownBy(() -> controller.open("Bearer fixture", JOB, "fixture-lease", pending.getId()))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.password("Bearer fixture", JOB, "fixture-lease", otherJob.getId()))
        .isInstanceOf(ResponseStatusException.class);

    verifyNoInteractions(memory, sites);
    verify(vault, never()).cloudPassword(any(), anyString(), anyString(), anyString(), anyString());
  }

  @Test
  void givenSameJobApproval_whenWorkerRequestsOneAgain_thenItReusesTheExistingApproval() {
    var existing = approval(JOB);
    existing.decide(CodiVaultApproval.APPROVED, "USER:4", LocalDateTime.now(clock));
    when(repository.findFirstByAcademyIdAndJobIdAndSiteAndPurposeAndItemIdIsNullOrderByCreatedAtDesc(
        12L, JOB, TASK.siteCode(), TASK.purpose())).thenReturn(Optional.of(existing));

    var result = approvals.cloudRequest(device, TASK.siteCode(), TASK.purpose(), JOB);

    assertThat(result.id()).isEqualTo(existing.getId());
    assertThat(result.status()).isEqualTo(CodiVaultApproval.APPROVED);
    verify(repository, never()).save(any());
  }

  @Test
  void givenFinishedCloudJob_whenReportingOutcome_thenVaultCleanupRunsForThatJob() {
    when(vault.cloudDevice("fixture")).thenReturn(device);
    var result = JsonMapper.builder().build().createObjectNode().put("outcome", "APPROVAL_WAIT");

    assertThat(controller.finish("Bearer fixture", JOB, "fixture-lease", result).getStatusCode().value()).isEqualTo(204);

    var order = inOrder(jobs, memory);
    order.verify(jobs).finish(12L, device.getId(), JOB, "fixture-lease", result);
    order.verify(memory).finishWorkerJob(device, JOB);
  }

  @Test
  void givenConfiguredCloudHost_whenResolvingIt_thenItMustMatchTheVaultSiteCode() {
    // given
    var environment = new MockEnvironment().withProperty("codi.cloud-browser.card-sales-host", "fixture");

    try (var siteCodes = mockStatic(CodiVaultSiteCode.class)) {
      siteCodes.when(() -> CodiVaultSiteCode.fromHost("fixture")).thenReturn(TASK.siteCode());
      var configured = new CodiCloudSites(environment);

      // when
      var host = configured.host(TASK);

      // then
      assertThat(host).isEqualTo("fixture");
      assertThatThrownBy(() -> configured.host(CodiCloudTask.HOMETAX_FILL)).isInstanceOf(ResponseStatusException.class);
    }
  }

  @Test
  void givenSensitiveSessionPayload_whenFormattedForDiagnostics_thenItsJsonShapeAndRedactionAreIndependent() {
    // given
    var mapper = JsonMapper.builder().build();
    var session = mapper.readValue("{\"cookies\":[\"fake-test-cookie\"]}", CodiCloudWorkerController.SessionState.class);
    var response = new CodiCloudWorkerController.SensitiveResponse(java.util.Map.of("state", session.value()));

    // when
    var responseJson = mapper.readTree(mapper.writeValueAsString(response));

    // then
    assertThat(responseJson.path("state").path("cookies").path(0).asText()).isEqualTo("fake-test-cookie");
    assertThat(response.toString()).doesNotContain("fake-test-cookie");
    assertThat(session.toString()).doesNotContain("fake-test-cookie");
  }

  private CodiVaultApproval approval(String job) {
    return new CodiVaultApproval(12L, null, TASK.siteCode(), TASK.purpose(), job,
        "테스트 승인", "DEVICE:테스트", LocalDateTime.now(clock));
  }

  private void prepareLease() {
    when(vault.cloudDevice("fixture")).thenReturn(device);
    when(jobs.authorize(12L, device.getId(), JOB, "fixture-lease")).thenReturn(new CodiCloudJobs.Authorization(TASK));
  }
}
