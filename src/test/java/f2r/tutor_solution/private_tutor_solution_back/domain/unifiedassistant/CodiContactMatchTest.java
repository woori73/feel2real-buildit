package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class CodiContactMatchTest {
  private final UserRepository users = mock(UserRepository.class);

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
    when(users.findIdAndPhoneByRole(Role.TUTOR)).thenReturn(List.of(
        new Object[] {1L, "010-1111-2222"}, new Object[] {2L, "+82-10-3333-4444"}, new Object[] {3L, "02-555-6666"}));
    var matcher = new CodiContactMatch(users);
    String friend = CodiContactMatch.hash("01033334444"), me = CodiContactMatch.hash("01011112222"), stranger = CodiContactMatch.hash("01099998888");
    // when
    var matched = matcher.match(1L, List.of(friend, me, stranger));
    // then
    assertThat(matched).containsExactly(friend);
  }

  @Test void givenBadOrTooManyHashes_whenMatching_thenRejects() {
    // given
    when(users.findIdAndPhoneByRole(Role.TUTOR)).thenReturn(List.of());
    var matcher = new CodiContactMatch(users);
    // when / then
    assertThatThrownBy(() -> matcher.match(1L, List.of("01012345678"))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> matcher.match(1L, Collections.nCopies(CodiContactMatch.MAX_HASHES + 1, CodiContactMatch.hash("01012345678"))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> matcher.match(1L, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test void givenCachedPhones_whenWithinTenMinutes_thenReadsUsersOnce() {
    // given
    when(users.findIdAndPhoneByRole(Role.TUTOR)).thenReturn(List.<Object[]>of(new Object[] {2L, "01033334444"}));
    var matcher = new CodiContactMatch(users, Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC));
    // when
    matcher.match(1L, List.of(CodiContactMatch.hash("01033334444")));
    matcher.match(1L, List.of(CodiContactMatch.hash("01033334444")));
    // then
    verify(users, times(1)).findIdAndPhoneByRole(Role.TUTOR);
  }

  @Test void givenCachedPhones_whenSettingChangesAndCacheIsForgotten_thenReadsUsersAgain() {
    // given
    when(users.findIdAndPhoneByRole(Role.TUTOR)).thenReturn(List.<Object[]>of(new Object[] {2L, "01033334444"}), List.of());
    var matcher = new CodiContactMatch(users, Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC));
    String hash = CodiContactMatch.hash("01033334444");
    var before = matcher.match(1L, List.of(hash));
    // when
    matcher.forget();
    var after = matcher.match(1L, List.of(hash));
    // then
    assertThat(before).containsExactly(hash);
    assertThat(after).isEmpty();
  }

  @Test void givenSpringContainer_whenCreatingTheService_thenUsesTheRepositoryConstructor() {
    // given
    try (var context = new AnnotationConfigApplicationContext()) {
      context.registerBean(UserRepository.class, () -> mock(UserRepository.class));
      context.registerBean(CodiContactMatch.class);

      // when
      context.refresh();

      // then
      assertThat(context.getBean(CodiContactMatch.class)).isNotNull();
    }
  }
}
