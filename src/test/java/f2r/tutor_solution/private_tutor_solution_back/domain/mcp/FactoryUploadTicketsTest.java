package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class FactoryUploadTicketsTest {
  private static final McpOAuth.Identity WORKER =
      new McpOAuth.Identity("grant", new AuthenticatedPrincipal(1L, "worker", "ADMIN"), Set.of("coord:draft"));

  @Test
  void givenEightUnusedTickets_whenIssuingAnotherForTheJob_then429UntilOneIsRedeemed() {
    // given
    var tickets = new FactoryUploadTickets();
    var file = FactoryFiles.prepare("job", "claim", "문제지.pdf", "문제지");
    String first = tickets.issue(WORKER, file);
    for (int i = 1; i < 8; i++) tickets.issue(WORKER, file);

    // when and then
    assertThatThrownBy(() -> tickets.issue(WORKER, file)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(429));
    assertThat(tickets.issue(WORKER, FactoryFiles.prepare("other-job", "claim", "해설.pdf", null))).isNotBlank();
    assertThat(tickets.redeem(first).upload()).isEqualTo(file);
    assertThat(tickets.redeem(first)).isNull();
    assertThat(tickets.issue(WORKER, file)).isNotBlank();
  }

  @Test
  void givenAnUnusedTicket_whenTenMinutesHaveElapsed_thenItCannotBeRedeemed() {
    // given
    var clock = new TestClock();
    var tickets = new FactoryUploadTickets(clock);
    String token = tickets.issue(WORKER, FactoryFiles.prepare("job", "claim", "문제지.pdf", null));

    // when
    clock.now = clock.now.plus(FactoryUploadTickets.TTL);

    // then
    assertThat(tickets.redeem(token)).isNull();
  }

  @Test
  void givenUndeclaredBodyLength_whenReadingPastTheLimit_thenTheReaderConsumesOnlyOneExtraByte() throws Exception {
    // given
    var source = new ByteArrayInputStream(new byte[16]);
    var limited = new McpStudioUploadController.Limited(source, 8);

    // when and then
    assertThatThrownBy(() -> limited.read(new byte[16])).isInstanceOf(McpStudioUploadController.Limited.TooLarge.class);
    assertThat(source.available()).isEqualTo(7);
  }

  @Test
  void givenDeclaredSizeOver50MiB_whenUploading_then413BeforeReadingTheBody() throws Exception {
    // given
    var tickets = new FactoryUploadTickets();
    var file = FactoryFiles.prepare("job", "claim", "문제지.pdf", null);
    var request = mock(HttpServletRequest.class);
    when(request.getHeader(FactoryUploadController.TICKET_HEADER)).thenReturn(tickets.issue(WORKER, file));
    when(request.getContentLengthLong()).thenReturn(FactoryFiles.MAX_BYTES + 1);
    var oauth = mock(McpOAuth.class);
    when(oauth.refreshTicketIdentity(WORKER.grantId())).thenReturn(WORKER);
    when(oauth.coordinatorAllowed(WORKER.principal())).thenReturn(true);
    var controller = new FactoryUploadController(tickets, mock(FactoryFiles.class), oauth, mock(McpRateLimit.class));

    // when and then
    assertThatThrownBy(() -> controller.upload(request)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(413));
    verify(request, never()).getInputStream();
  }

  private static class TestClock extends Clock {
    Instant now = Instant.parse("2026-12-02T00:00:00Z");

    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return this; }
    @Override public Instant instant() { return now; }
  }
}
