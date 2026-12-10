package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class CodiContactMatchTest {
  private final UserRepository users = mock(UserRepository.class);
  private static final Clock AFTER = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
  private static final Clock BEFORE = Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate ADULTS_FROM = LocalDate.parse("2026-12-17");

  private CodiContactMatch matcher(Clock clock) {
    return new CodiContactMatch(users, new CodiContactAge(users, clock, ADULTS_FROM), clock);
  }

  /** [userId, phone, role, 학교 기록, 성인 확인] */
  private static Object[] row(long id, String phone, String role, boolean school, boolean confirmed) {
    return new Object[] {id, phone, role, school, confirmed};
  }

  @Test void givenVariousPhoneFormats_whenNormalizing_thenOnlyKoreanMobilesBecome010Digits() {
    // given / when / then
    assertThat(CodiContactMatch.normalize("010-1234-5678")).isEqualTo("01012345678");
    assertThat(CodiContactMatch.normalize("+82 10 1234 5678")).isEqualTo("01012345678");
    assertThat(CodiContactMatch.normalize("011-123-4567")).isEqualTo("0111234567");
    assertThat(CodiContactMatch.normalize("02-123-4567")).isNull();
    assertThat(CodiContactMatch.normalize("1588-0000")).isNull();
    assertThat(CodiContactMatch.normalize(null)).isNull();
  }

  @Test void givenNormalizedPhone_whenHashing_thenLowercaseSha256Hex() {
    // given
    String phone = "01012345678";
    // when
    String hash = CodiContactMatch.hash(phone);
    // then
    assertThat(hash).hasSize(64).matches("[0-9a-f]+");
    assertThat(CodiContactMatch.hash(phone)).isEqualTo(hash);
  }

  @Test void givenTutorPhones_whenMatching_thenReturnsOnlyOtherCodiUsers() {
    // given
    when(users.findCodiContactCandidates()).thenReturn(List.of(
        row(1L, "010-1111-2222", "TUTOR", false, false), row(2L, "+82-10-3333-4444", "TUTOR", false, false), row(3L, "02-555-6666", "TUTOR", false, false)));
    var matcher = matcher(AFTER);
    String friend = CodiContactMatch.hash("01033334444"), me = CodiContactMatch.hash("01011112222"), stranger = CodiContactMatch.hash("01099998888");
    // when
    var matched = matcher.match(1L, List.of(friend, me, stranger));
    // then
    assertThat(matched).containsExactly(friend);
  }

  @Test void givenBadOrTooManyHashes_whenMatching_thenRejects() {
    // given
    when(users.findCodiContactCandidates()).thenReturn(List.of());
    var matcher = matcher(AFTER);
    // when / then
    assertThatThrownBy(() -> matcher.match(1L, List.of("01012345678"))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> matcher.match(1L, Collections.nCopies(CodiContactMatch.MAX_HASHES + 1, CodiContactMatch.hash("01012345678"))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> matcher.match(1L, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test void givenCachedPhones_whenWithinTenMinutes_thenReadsUsersOnce() {
    // given
    when(users.findCodiContactCandidates()).thenReturn(List.<Object[]>of(row(2L, "01033334444", "TUTOR", false, false)));
    var matcher = matcher(BEFORE);
    // when
    matcher.match(1L, List.of(CodiContactMatch.hash("01033334444")));
    matcher.match(1L, List.of(CodiContactMatch.hash("01033334444")));
    // then
    verify(users, times(1)).findCodiContactCandidates();
  }

  @Test void givenCachedPhones_whenSettingChangesAndCacheIsForgotten_thenReadsUsersAgain() {
    // given
    when(users.findCodiContactCandidates()).thenReturn(List.<Object[]>of(row(2L, "01033334444", "TUTOR", false, false)), List.of());
    var matcher = matcher(BEFORE);
    String hash = CodiContactMatch.hash("01033334444");
    var before = matcher.match(1L, List.of(hash));
    // when
    matcher.forget();
    var after = matcher.match(1L, List.of(hash));
    // then
    assertThat(before).containsExactly(hash);
    assertThat(after).isEmpty();
  }

  @Test void givenAdultStudentMinorStudentAndUnknownAge_whenMatching_thenOnlyAdultsAreFound() {
    // given: 성인 확인한 학생, 학교 기록이 있는 학생(미성년), 나이 모름, 학원 원장.
    String adult = CodiContactMatch.hash("01010000001"), minor = CodiContactMatch.hash("01010000002"),
        unknown = CodiContactMatch.hash("01010000003"), tutor = CodiContactMatch.hash("01010000004");
    when(users.findCodiContactCandidates()).thenReturn(List.of(
        row(11L, "010-1000-0001", "STUDENT", false, true),
        row(12L, "010-1000-0002", "STUDENT", true, true),
        row(13L, "010-1000-0003", "STUDENT", false, false),
        row(14L, "010-1000-0004", "TUTOR", false, false)));
    // when
    var matched = matcher(AFTER).match(1L, List.of(adult, minor, unknown, tutor));
    // then
    assertThat(matched).containsExactlyInAnyOrder(adult, tutor);
  }

  @Test void givenAdultStudent_whenBeforeNoticeTakesEffect_thenOnlyOperatorsAreFound() {
    // given: 처리방침 개정 시행일(12-17) 전에는 지금처럼 학원 운영 계정만.
    String adult = CodiContactMatch.hash("01010000001"), tutor = CodiContactMatch.hash("01010000004");
    when(users.findCodiContactCandidates()).thenReturn(List.of(
        row(11L, "010-1000-0001", "STUDENT", false, true), row(14L, "010-1000-0004", "TUTOR", false, false)));
    // when
    var matched = matcher(BEFORE).match(1L, List.of(adult, tutor));
    // then
    assertThat(matched).containsExactly(tutor);
  }

  @Test void givenSpringContainer_whenCreatingTheService_thenUsesTheRepositoryConstructor() {
    // given
    try (var context = new AnnotationConfigApplicationContext()) {
      context.registerBean(UserRepository.class, () -> mock(UserRepository.class));
      context.registerBean(CodiContactAge.class, () -> new CodiContactAge(mock(UserRepository.class), "2026-12-17"));
      context.registerBean(CodiContactMatch.class);

      // when
      context.refresh();

      // then
      assertThat(context.getBean(CodiContactMatch.class)).isNotNull();
    }
  }
}
