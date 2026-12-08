package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

class CodiHometaxJobsTest {
  final JsonMapper json = JsonMapper.builder().build();
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final CodiDemoTuition demo = mock(CodiDemoTuition.class);
  final CoordJobRepository jobs = mock(CoordJobRepository.class);
  final AcademyEasyBusinessLinkRepository links = mock(AcademyEasyBusinessLinkRepository.class);
  final CodiHometaxJobs service = new CodiHometaxJobs(access, demo, jobs, links, json);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(46L, "demo-owner", "ADMIN");
  final String card = UUID.randomUUID().toString();

  @Test void givenAnotherAcademy_whenQueueing_thenNoWorkIsStored() {
    when(access.enabledAcademy(owner)).thenReturn(15L);
    when(demo.available(15)).thenReturn(true);
    assertThatThrownBy(() -> service.queue(owner, 12, card)).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(jobs);
  }

  @Test void givenApprovedDemoCard_whenClaimedOnAcademyPc_thenOneJobAndOnlySafeReceipt() {
    when(access.enabledAcademy(owner)).thenReturn(12L);
    when(demo.available(12)).thenReturn(true);
    var link = mock(AcademyEasyBusinessLink.class);
    var business = mock(EasyBusiness.class);
    when(link.getBusiness()).thenReturn(business);
    when(business.getBusinessId()).thenReturn(7L);
    when(links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(12L)).thenReturn(List.of(link));
    var receipt = service.queue(owner, 12, card);
    var captured = ArgumentCaptor.forClass(CoordJob.class);
    verify(jobs).save(captured.capture());
    var job = captured.getValue();
    when(jobs.findByUserIdAndRequestId(46L, "hometax-" + card)).thenReturn(Optional.of(job));
    assertThat(service.queue(owner, 12, card)).isEqualTo(receipt);
    verify(jobs, times(1)).save(any());
    var worker = new CoordPcTaskService(jobs, mock(CoordJobEventRepository.class), mock(CodiProductionUsage.class));
    ReflectionTestUtils.setField(worker, "hometax", service);
    when(jobs.findLockedByJobIdAndKind(job.getJobId(), CoordPcTaskService.KIND)).thenReturn(Optional.of(job));
    assertThatThrownBy(() -> worker.claim(owner, job.getJobId(), "CLOUD", "demo"))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(job.getStatus()).isEqualTo(CoordJob.QUEUED);
    var otherOwner = new AuthenticatedPrincipal(47L, "other-test-owner", "ADMIN");
    when(access.enabledAcademy(otherOwner)).thenReturn(13L);
    when(demo.available(13)).thenReturn(true);
    assertThatThrownBy(() -> worker.claim(otherOwner, job.getJobId(), "ACADEMY_PC", "demo"))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(job.getStatus()).isEqualTo(CoordJob.QUEUED);
    var claim = worker.claim(owner, job.getJobId(), "ACADEMY_PC", "demo", "grant");
    assertThat(claim).doesNotContainKey("upload_session");
    assertThat(claim.get("workInstructions").toString()).contains("hometax/rehearse.py", "제출은 하지");
    assertThat(job.getFactoryUploadClaimHash()).isEqualTo(CodiWorkScreen.ticketHash(job.getJobId(),
        (String) claim.get("screen_ticket")));
    worker.finish(owner, job.getJobId(), json.createObjectNode().put("outcome", "DONE").put("summary", "discard-this"));
    assertThat(job.getStatus()).isEqualTo(CoordJob.COMPLETED);
    assertThat(job.getResultJson()).contains("원장 확인 대기").doesNotContain("discard-this");
  }
}
