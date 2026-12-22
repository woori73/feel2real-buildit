package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CodiMemberChatTest {
  static final Instant EVE = Instant.parse("2026-12-28T14:59:59Z");
  static final Instant OPENING = Instant.parse("2026-12-28T15:00:00Z");
  final AuthenticatedPrincipal member = new AuthenticatedPrincipal(70L, "member", "STUDENT");
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  final CodiMemberGate gate = mock(CodiMemberGate.class);
  final CodiMessages claude = mock(CodiMessages.class);

  @BeforeEach void open() {
    when(gate.allows(member)).thenReturn(true);
    when(claude.available()).thenReturn(true);
  }

  @Test void givenStartDate_whenChoosing_thenMembersOnlyFromKoreanMidnight() {
    // given
    var chat = new CodiMemberChat(gate, claude, "2026-12-29");
    // when / then
    assertThat(chat.haiku(member, EVE)).isFalse();
    assertThat(chat.haiku(member, OPENING)).isTrue();
    assertThat(chat.haiku(owner, OPENING)).isFalse();
  }

  @Test void givenNoKeyOrNoDate_whenChoosing_thenKeepsCurrentRoute() {
    // given
    var blank = new CodiMemberChat(gate, claude, "");
    // when / then
    assertThat(blank.haiku(member, OPENING)).isFalse();
    when(claude.available()).thenReturn(false);
    assertThat(new CodiMemberChat(gate, claude, "2026-12-29").haiku(member, OPENING)).isFalse();
  }

  @Test void givenAnswers_whenAddingNote_thenOnlyMembersFirstAnswer() {
    // given
    var chat = new CodiMemberChat(gate, claude, "");
    // when / then
    assertThat(chat.connectNote(member, true)).contains("지피지기를 연결하면");
    assertThat(chat.connectNote(member, false)).isEmpty();
    assertThat(chat.connectNote(owner, true)).isEmpty();
  }

  @Test void givenMissingClient_whenAskingAvailability_thenFalse() {
    // given / when / then
    assertThat(new CodiMessages(null, "a", "b", java.time.Clock.systemUTC()).available()).isFalse();
  }
}
