package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class ServerTaskServiceTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  final CoordJobRepository jobs = mock();
  final CoordJobEventRepository events = mock();
  final ApplicationEventPublisher publisher = mock();
  final ServerTaskService service = new ServerTaskService(jobs, events, publisher,
      Clock.fixed(Instant.parse("2026-12-12T01:00:00Z"), ZoneOffset.UTC));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final JsonMapper json = JsonMapper.builder().build();

  @BeforeEach
  void givenNoEarlierRequest() {
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenReturn(Optional.empty());
    when(jobs.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  CoordJob requested() {
    service.request(owner, "grant-1", 3L,
        json.readTree("{\"requestId\":\"" + REQUEST + "\",\"type\":\"ledger\",\"instructions\":\"11월 카드 분개\"}"));
    var saved = ArgumentCaptor.forClass(CoordJob.class);
    verify(jobs, atLeastOnce()).save(saved.capture());
    return saved.getValue();
  }

  @Test
  void givenLedgerRequest_whenRequest_thenQueuedAndWorkerWoken() {
    // given / when
    var job = requested();

    // then
    assertThat(job.getKind()).isEqualTo(ServerTaskService.KIND);
    assertThat(job.getStatus()).isEqualTo(CoordJob.QUEUED);
    assertThat(job.getPlanJson()).contains("\"type\":\"LEDGER\"").contains("\"grant\":\"grant-1\"").contains("\"role\":\"TUTOR\"");
    verify(publisher).publishEvent(any(ServerTaskQueued.class));
  }

  @Test
  void givenStudentOrUnknownType_whenRequest_thenRejected() {
    // given
    var student = new AuthenticatedPrincipal(9L, "s", "STUDENT");

    // when / then
    assertThatThrownBy(() -> service.request(student, "g", 3L, json.readTree("{}")))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.request(owner, "g", 3L,
        json.readTree("{\"requestId\":\"" + REQUEST + "\",\"type\":\"PAY\",\"instructions\":\"송금\"}")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenQueuedJob_whenClaimThenFinish_thenRunningThenCompletedWithApprovals() {
    // given
    var job = requested();
    when(jobs.findLockedByJobIdAndKind(job.getJobId(), ServerTaskService.KIND)).thenReturn(Optional.of(job));

    // when
    var claimed = service.claim(job.getJobId());
    var again = service.claim(job.getJobId());
    service.finish(job.getJobId(), true, "분개 3건 준비", 3);

    // then
    assertThat(claimed).get().satisfies(c -> {
      assertThat(c.userId()).isEqualTo(7L);
      assertThat(c.academyId()).isEqualTo(3L);
      assertThat(c.role()).isEqualTo("TUTOR");
      assertThat(c.type()).isEqualTo("LEDGER");
    });
    assertThat(again).isEmpty();
    assertThat(job.getStatus()).isEqualTo(CoordJob.COMPLETED);
    assertThat(service.view(job)).containsEntry("approvals", 3).containsEntry("summary", "분개 3건 준비");
  }

  @Test
  void givenSameRequestIdOfOtherKind_whenRequest_thenRejected() {
    // given
    var other = new CoordJob("j", 7L, 0L, REQUEST, CoordPcTaskService.KIND, "MCP", null, "{}", "h",
        java.time.LocalDateTime.now(), java.time.LocalDateTime.now());
    when(jobs.findByUserIdAndRequestId(7L, REQUEST)).thenReturn(Optional.of(other));

    // when / then
    assertThatThrownBy(() -> service.request(owner, "g", 3L,
        json.readTree("{\"requestId\":\"" + REQUEST + "\",\"type\":\"LEDGER\",\"instructions\":\"x\"}")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givenTokens_whenCostAndLabel_thenWonAndFreeDuringMvp() {
    // given
    var usage = new ServerTaskUsage(null, BigDecimal.valueOf(4500), BigDecimal.valueOf(22500), BigDecimal.valueOf(450),
        BigDecimal.valueOf(5625), false, Clock.systemUTC());

    // when
    var cost = usage.cost(new ServerTaskUsage.Tokens(1_000_000, 100_000, 0, 0));
    String label = usage.label(cost, BigDecimal.valueOf(12345));

    // then
    assertThat(cost).isEqualByComparingTo("6750");
    assertThat(label).isEqualTo("이번 일 약 6,750원 · 이번 달 청구 예정 12,345원 (MVP 기간 무료)");
  }

  @Test
  void givenOwnQueuedJob_whenCancel_thenCancelled() {
    // given
    var job = requested();
    when(jobs.findLockedByJobIdAndKind(job.getJobId(), ServerTaskService.KIND)).thenReturn(Optional.of(job));

    // when
    var out = service.cancel(owner, job.getJobId());

    // then
    assertThat(out).containsEntry("status", CoordJob.CANCELLED);
    assertThat(job.getStatus()).isEqualTo(CoordJob.CANCELLED);
  }

  @Test
  void givenStartedOrOtherUsersJob_whenCancel_thenRefused() {
    // given
    var job = requested();
    when(jobs.findLockedByJobIdAndKind(job.getJobId(), ServerTaskService.KIND)).thenReturn(Optional.of(job));
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");

    // when / then
    assertThatThrownBy(() -> service.cancel(stranger, job.getJobId())).isInstanceOf(AccessDeniedException.class);
    service.claim(job.getJobId());
    assertThatThrownBy(() -> service.cancel(owner, job.getJobId()))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("이미 시작한 일");
    assertThat(job.getStatus()).isEqualTo(CoordJob.RUNNING);
  }
}
