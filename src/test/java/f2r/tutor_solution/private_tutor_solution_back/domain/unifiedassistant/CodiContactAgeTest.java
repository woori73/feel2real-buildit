package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CodiContactAgeTest {
  private final UserRepository users = mock(UserRepository.class);
  private final Clock after = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneId.of("Asia/Seoul"));
  private final CodiContactAge ages = new CodiContactAge(users, after, LocalDate.parse("2026-12-17"));

  private void facts(long id, String role, boolean school, boolean confirmed) {
    when(users.findCodiAgeFacts(id)).thenReturn(List.<Object[]>of(new Object[] {id, "01012345678", role, school, confirmed}));
  }

  @Test void givenRolesAndRecords_whenClassifying_thenOperatorsAdultSchoolMinorRestUnknownUntilConfirmed() {
    // given / when / then
    assertThat(CodiContactAge.classify("TUTOR", false, false)).isEqualTo(CodiContactAge.Age.ADULT);
    assertThat(CodiContactAge.classify("ADMIN", true, false)).isEqualTo(CodiContactAge.Age.ADULT);
    assertThat(CodiContactAge.classify("STUDENT", true, true)).isEqualTo(CodiContactAge.Age.MINOR);
    assertThat(CodiContactAge.classify("STUDENT", false, false)).isEqualTo(CodiContactAge.Age.UNKNOWN);
    assertThat(CodiContactAge.classify("STUDENT", false, true)).isEqualTo(CodiContactAge.Age.ADULT);
  }

  @Test void givenAdultStudent_whenCheckingMatchable_thenMatched() {
    // given
    facts(11L, "STUDENT", false, true);
    // when / then
    assertThat(ages.matchable(11L)).isTrue();
  }

  @Test void givenMinorStudent_whenCheckingMatchable_thenExcluded() {
    // given
    facts(12L, "STUDENT", true, false);
    // when / then
    assertThat(ages.matchable(12L)).isFalse();
  }

  @Test void givenUnknownAge_whenNotConfirmed_thenExcluded() {
    // given
    facts(13L, "STUDENT", false, false);
    // when / then
    assertThat(ages.matchable(13L)).isFalse();
    assertThat(ages.of(13L)).isEqualTo(CodiContactAge.Age.UNKNOWN);
  }

  @Test void givenMissingUser_whenCheckingMatchable_thenTreatedAsMinor() {
    // given
    when(users.findCodiAgeFacts(99L)).thenReturn(List.of());
    // when / then
    assertThat(ages.matchable(99L)).isFalse();
  }

  @Test void givenUnknownAge_whenConfirmingAdult_thenTimestampSaved() {
    // given
    facts(13L, "STUDENT", false, false);
    User user = User.builder().loginId("unknown13").password("x").name("이름").role(Role.STUDENT).build();
    when(users.findById(13L)).thenReturn(Optional.of(user));
    // when
    var age = ages.confirmAdult(13L);
    // then
    assertThat(age).isEqualTo(CodiContactAge.Age.ADULT);
    assertThat(user.getCodiAdultConfirmedAt()).isNotNull();
  }

  @Test void givenMinorStudent_whenConfirmingAdult_thenForbiddenAndNothingSaved() {
    // given
    facts(12L, "STUDENT", true, false);
    // when / then
    assertThatThrownBy(() -> ages.confirmAdult(12L))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    verify(users, never()).findById(anyLong());
  }

  @Test void givenAdultStudent_whenBeforeNoticeEffectiveDate_thenNotYetMatched() {
    // given: 처리방침 개정 시행일 전
    var before = new CodiContactAge(users, Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneId.of("Asia/Seoul")),
        LocalDate.parse("2026-12-17"));
    facts(11L, "STUDENT", false, true);
    facts(14L, "TUTOR", false, false);
    // when / then
    assertThat(before.matchable(11L)).isFalse();
    assertThat(before.matchable(14L)).isTrue();
  }
}
