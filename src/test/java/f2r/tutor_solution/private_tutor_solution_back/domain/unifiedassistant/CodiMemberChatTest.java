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

  final org.springframework.jdbc.core.JdbcTemplate db = mock(org.springframework.jdbc.core.JdbcTemplate.class);

  private CodiMemberChat chat(String haikuFrom) {
    return new CodiMemberChat(gate, claude, haikuFrom, 30, db);
  }

  @BeforeEach void open() {
    when(gate.allows(member)).thenReturn(true);
    when(claude.available()).thenReturn(true);
  }

  @Test void givenStartDate_whenChoosing_thenMembersOnlyFromKoreanMidnight() {
    // given
    var chat = chat("2026-12-29");
    // when / then
    assertThat(chat.haiku(member, EVE)).isFalse();
    assertThat(chat.haiku(member, OPENING)).isTrue();
    assertThat(chat.haiku(owner, OPENING)).isFalse();
  }

  @Test void givenAdminPreview_whenAskingBeforeTheOpening_thenAnswersLikeAMember() {
    // given
    var admin = new AuthenticatedPrincipal(2L, "admin", "ADMIN");
    when(gate.allows(admin)).thenReturn(true);
    when(gate.preview(admin)).thenReturn(true);
    var chat = chat("2026-12-29");
    // when
    chat.checkDaily(admin, EVE);
    // then
    assertThat(chat.haiku(admin, EVE)).isTrue();
    org.mockito.Mockito.verifyNoInteractions(db);
  }

  @Test void givenNoKeyOrNoDate_whenChoosing_thenKeepsCurrentRoute() {
    // given
    var blank = chat("");
    // when / then
    assertThat(blank.haiku(member, OPENING)).isFalse();
    when(claude.available()).thenReturn(false);
    assertThat(chat("2026-12-29").haiku(member, OPENING)).isFalse();
  }

  @Test void givenAnswers_whenAddingNote_thenOnlyMembersFirstAnswer() {
    // given
    var chat = chat("");
    // when / then
    assertThat(chat.connectNote(member, true)).contains("지피지기를 연결하면");
    assertThat(chat.connectNote(member, false)).isEmpty();
    assertThat(chat.connectNote(owner, true)).isEmpty();
  }

  @Test void givenMissingClient_whenAskingAvailability_thenFalse() {
    // given / when / then
    assertThat(new CodiMessages(null, "a", "b", java.time.Clock.systemUTC()).available()).isFalse();
  }

  @Test void givenThirtyAnswersToday_whenAskingAgain_thenOnlyMemberIsStoppedWithPlainWords() {
    // given: 한국 날짜 12월 29일 0시부터 센다
    when(db.queryForObject(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(Integer.class),
        org.mockito.ArgumentMatchers.eq(70L), org.mockito.ArgumentMatchers.eq(java.sql.Timestamp.from(OPENING))))
        .thenReturn(29, 30);
    var chat = chat("");
    var noon = Instant.parse("2026-12-29T03:00:00Z");
    // when / then
    chat.checkDaily(member, noon);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> chat.checkDaily(member, noon))
        .isInstanceOf(CodiMemberChat.DailyFull.class).hasMessageContaining("30번을 다 썼어요");
    chat.checkDaily(owner, noon);
  }
}
