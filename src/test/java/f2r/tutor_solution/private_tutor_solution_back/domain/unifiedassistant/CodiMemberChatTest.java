package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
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

  final PointService points = mock(PointService.class);

  final CodiMemberAi ai = mock(CodiMemberAi.class);

  private CodiMemberChat chat(String haikuFrom) {
    return new CodiMemberChat(gate, claude, haikuFrom, 20, 5, db, points, ai);
  }

  @BeforeEach void open() {
    when(gate.allows(member)).thenReturn(true);
    when(gate.thanks(member)).thenReturn(true);
    when(claude.available()).thenReturn(true);
    when(ai.closedNote(org.mockito.ArgumentMatchers.any())).thenReturn("");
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
    assertThat(chat.price(admin, EVE, false)).isEqualTo(CodiMemberChat.Price.NONE);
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

  private static final Instant NOON = Instant.parse("2026-12-29T03:00:00Z");

  /** 한국 날짜 12월 29일 0시부터 센 답의 수. */
  private void answered(int count) {
    when(db.queryForObject(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(Integer.class),
        org.mockito.ArgumentMatchers.eq(70L), org.mockito.ArgumentMatchers.eq(java.sql.Timestamp.from(OPENING)))).thenReturn(count);
  }

  @Test void givenNineteenAnswersToday_whenAskingTheTwentieth_thenFreeAndToldThatFreeIsUsedUp() {
    // given
    answered(19);
    var chat = chat("");
    // when
    var price = chat.price(member, NOON, true);
    chat.charge(member, price, java.util.UUID.randomUUID());
    // then
    assertThat(price.cost()).isZero();
    assertThat(chat.note(member, price)).contains("오늘 무료 20번을 다 썼어요");
    org.mockito.Mockito.verifyNoInteractions(points);
  }

  @Test void givenTwentyAnswersAndNoPoints_whenAsking_thenOnlyMemberIsStoppedWithTheWayToCharge() {
    // given
    answered(20);
    when(points.balance(70L)).thenReturn(9);
    var chat = chat("");
    // when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> chat.price(member, NOON, false))
        .isInstanceOf(CodiMemberChat.DailyFull.class).hasMessageContaining("오늘 무료 20번을 다 썼어요").hasMessageContaining("포인트 충전");
    assertThat(chat.price(owner, NOON, false)).isEqualTo(CodiMemberChat.Price.NONE);
  }

  @Test void givenTwentyAnswersAndPoints_whenAsking_thenTalkCostsTenAndPhotoFiftyOncePerRequest() {
    // given
    answered(20);
    when(points.balance(70L)).thenReturn(1_500);
    var chat = chat("");
    var request = java.util.UUID.randomUUID();
    // when
    var talk = chat.price(member, NOON, false);
    chat.charge(member, talk, request);
    // then
    assertThat(talk.cost()).isEqualTo(10);
    assertThat(chat.price(member, NOON, true).cost()).isEqualTo(50);
    assertThat(chat.note(member, talk)).contains("10포인트를 썼어요").contains("1,490");
    org.mockito.Mockito.verify(points).spend(70L, 10, "CODI-APP:" + request, "코디 대화");
  }

  @Test void givenGeneralMember_whenAsking_thenFiveFreeCountingWorkOtherThanTalk() {
    // given: 답 4번 + 채무 사진 정리 1번
    var general = new AuthenticatedPrincipal(71L, "general", "STUDENT");
    when(gate.allows(general)).thenReturn(true);
    when(db.queryForObject(org.mockito.ArgumentMatchers.contains("codi_agent_turns"), org.mockito.ArgumentMatchers.eq(Integer.class),
        org.mockito.ArgumentMatchers.eq(71L), org.mockito.ArgumentMatchers.any())).thenReturn(4);
    when(db.queryForObject(org.mockito.ArgumentMatchers.contains("codi_member_uses"), org.mockito.ArgumentMatchers.eq(Integer.class),
        org.mockito.ArgumentMatchers.eq(71L), org.mockito.ArgumentMatchers.any())).thenReturn(0, 1);
    var chat = chat("");
    // when / then
    assertThat(chat.left(general, NOON)).isEqualTo("오늘 무료 5번 중 1번 남았어요.");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> chat.price(general, NOON, false))
        .isInstanceOf(CodiMemberChat.DailyFull.class).hasMessageContaining("오늘 무료 5번을 다 썼어요").hasMessageContaining("감사회원은");
    assertThat(chat.connectNote(general, true)).isEmpty();
  }

  @Test void givenWorkOtherThanTalk_whenDoneOrFailed_thenOnlyDoneIsCounted() {
    // given
    var chat = chat("");
    // when
    chat.use(member, "DEBT_PHOTO", true, () -> "", text -> !text.isEmpty());
    org.mockito.Mockito.verify(db, org.mockito.Mockito.never()).update(org.mockito.ArgumentMatchers.anyString(), (Object[]) org.mockito.ArgumentMatchers.any());
    String made = chat.use(member, "FSS_TEXT", false, () -> "글", text -> !text.isEmpty());
    // then
    assertThat(made).isEqualTo("글");
    org.mockito.Mockito.verify(db).update(org.mockito.ArgumentMatchers.contains("codi_member_uses"), org.mockito.ArgumentMatchers.eq(70L),
        org.mockito.ArgumentMatchers.eq("FSS_TEXT"), org.mockito.ArgumentMatchers.any());
  }

  @Test void givenSwitchClosed_whenMemberAsks_thenStoppedWithTheNoticeBeforeAnyWork() {
    // given
    when(ai.closedNote(EVE)).thenReturn("12월 29일 오후 7시부터");
    var chat = chat("");
    // when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> chat.price(member, EVE, false))
        .isInstanceOf(CodiMemberChat.DailyFull.class).hasMessageContaining("12월 29일 오후 7시부터");
    assertThat(chat.left(member, EVE)).isEqualTo("12월 29일 오후 7시부터");
    assertThat(chat.closed(member, EVE)).isEqualTo("12월 29일 오후 7시부터");
    assertThat(chat.price(owner, EVE, false)).isEqualTo(CodiMemberChat.Price.NONE);
    org.mockito.Mockito.verifyNoInteractions(db, points);
  }

  @Test void givenOpeningTime_whenItArrives_thenOpensByItselfAndSaysTheKoreanTimeBeforeIt() {
    // given
    var real = new CodiMemberAi(db);
    var seven = Instant.parse("2026-12-29T10:00:00Z");
    when(db.queryForObject(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(java.time.LocalDateTime.class)))
        .thenReturn(java.time.LocalDateTime.of(2026, 12, 29, 10, 0));
    // when / then
    assertThat(real.closedNote(seven.minusSeconds(1))).isEqualTo("지피지기에게 묻기는 12월 29일 오후 7시부터 사용할 수 있어요.");
    assertThat(real.open(seven.minusSeconds(1))).isFalse();
    assertThat(real.closedNote(seven)).isEmpty();
    assertThat(real.open(seven)).isTrue();
  }

  @Test void givenClosedByOperator_whenAsking_thenNoTimeIsPromised() {
    // given
    var real = new CodiMemberAi(db);
    // when / then
    assertThat(real.closedNote(OPENING)).isEqualTo(CodiMemberAi.WAIT);
    assertThat(real.open(OPENING)).isFalse();
    assertThat(CodiMemberAi.korean(Instant.parse("2026-12-28T15:30:00Z"))).isEqualTo("12월 29일 오전 12시 30분");
  }
}
