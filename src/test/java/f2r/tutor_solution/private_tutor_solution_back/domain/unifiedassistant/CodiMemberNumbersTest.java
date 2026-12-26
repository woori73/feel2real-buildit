package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberNumbers.Step;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class CodiMemberNumbersTest {
  static final LocalDate D29 = LocalDate.of(2026, 12, 29), D30 = D29.plusDays(1);

  static Step step(long user, String kind, String at) {
    return new Step(user, kind, LocalDateTime.parse(at));
  }

  final List<Step> steps = List.of(
      step(1, "OPEN", "2026-12-29T09:00"), step(1, "FSS_START", "2026-12-29T09:01"), step(1, "ANSWER", "2026-12-29T09:02"),
      step(1, "ANSWER", "2026-12-29T09:05"), step(1, "ANSWER_FAIL", "2026-12-29T09:06"), step(1, "FSS_SUBMIT", "2026-12-29T09:13"),
      step(1, "FSS_DONE", "2026-12-29T09:13"), step(2, "OPEN", "2026-12-29T10:00"), step(1, "OPEN", "2026-12-30T08:00"),
      step(3, "OPEN", "2026-12-30T08:00"), step(3, "CHAT", "2026-12-30T08:01"));
  final Map<Long, LocalDate> first = Map.of(1L, D29, 2L, D29, 3L, D30);

  @Test void givenTwoDays_whenCounting_thenPeopleOnceAndReturnRateOnlyForThoseWhoseNextDayPassed() {
    // when
    var total = CodiMemberNumbers.total(steps, first, D29, D30);
    // then: 30일에 처음 온 3번은 다음 날이 아직 없어 비율에서 뺀다
    assertThat(total).containsEntry("visitors", 3).containsEntry("askers", 1).containsEntry("answers", 2)
        .containsEntry("failedAnswers", 1).containsEntry("answerPct", 67).containsEntry("chatMessages", 1)
        .containsEntry("newMembersWithNextDay", 2).containsEntry("returnedNextDay", 1).containsEntry("returnedNextDayPct", 50);
    assertThat(total.get("complaint")).isEqualTo(Map.of("startedMembers", 1, "submitted", 1, "received", 1));
    assertThat(total.get("complaintEffort")).isEqualTo(Map.of("filings", 1, "avgTalks", 2f, "avgMinutes", 12f));
  }

  @Test void givenOneDay_whenCounting_thenNewAndReturningAreSeparated() {
    // when
    var day = CodiMemberNumbers.day(steps, first, D30);
    // then
    assertThat(day).containsEntry("visitors", 2).containsEntry("newMembers", 1).containsEntry("cameYesterdayToo", 1).containsEntry("answerPct", null);
  }

  @Test void givenBrokenDatabase_whenRecording_thenMemberIsNotStopped() {
    // given
    var db = mock(JdbcTemplate.class);
    when(db.update(anyString(), any(Object[].class))).thenThrow(new DataAccessResourceFailureException("down"));
    // when / then
    assertThatCode(() -> new CodiMemberNumbers(db, Set.of()).record(7L, "OPEN")).doesNotThrowAnyException();
  }

  @Test void givenScreen_whenSendingStep_thenOnlyKnownKindsFromOurPageAreKept() {
    // given
    var numbers = mock(CodiMemberNumbers.class);
    var api = new CodiMemberNumbersController(numbers, List.of("https://feel2real.co.kr"));
    var member = new AuthenticatedPrincipal(7L, "m", "STUDENT");
    // when / then: 제출·접수는 화면이 지어낼 수 없다
    assertThatThrownBy(() -> api.step(member, "https://feel2real.co.kr", new CodiMemberNumbersController.MemberStep("FUND_DONE")))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> api.step(member, "https://other.example", new CodiMemberNumbersController.MemberStep("SMS_OPEN")))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(numbers);
    api.step(member, "https://feel2real.co.kr", new CodiMemberNumbersController.MemberStep("SMS_OPEN"));
    verify(numbers).record(7L, "SMS_OPEN");
  }

  @Test void givenLimitOrStopOrBusy_whenFailing_thenNotCountedAsBlockedAnswer() {
    // given / when / then
    assertThat(CodiWorkAgentController.blocked(new CodiMemberChat.DailyFull(5, false))).isFalse();
    assertThat(CodiWorkAgentController.blocked(new ResponseStatusException(HttpStatus.CONFLICT))).isFalse();
    assertThat(CodiWorkAgentController.blocked(new IllegalStateException("model"))).isTrue();
  }
}
