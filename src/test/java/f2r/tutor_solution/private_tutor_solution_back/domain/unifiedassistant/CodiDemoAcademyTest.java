package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CodiDemoAcademyTest {
  private static final String LOGIN = "g_demo_owner";
  private final AcademyRepository academies = mock(AcademyRepository.class);

  @Test void givenExplicitAcademyId_whenResolving_thenItWinsWithoutLookup() {
    // given
    var demo = new CodiDemoAcademy(academies, 12L, LOGIN);
    // when / then
    assertThat(demo.id()).isEqualTo(12L);
    assertThat(demo.is(12L)).isTrue();
    assertThat(demo.is(13L)).isFalse();
    verifyNoInteractions(academies);
  }

  @Test void givenOwnerLoginId_whenAcademyExists_thenResolvedOnceAndCached() {
    // given
    when(academies.findAcademyIdByTutorLoginIdAndRole(LOGIN, Role.TUTOR)).thenReturn(Optional.of(77L));
    var demo = new CodiDemoAcademy(academies, 0L, " " + LOGIN + " ");
    // when
    long first = demo.id();
    long second = demo.id();
    // then
    assertThat(first).isEqualTo(77L);
    assertThat(second).isEqualTo(77L);
    verify(academies, times(1)).findAcademyIdByTutorLoginIdAndRole(LOGIN, Role.TUTOR);
  }

  @Test void givenOwnerAccountMissing_whenResolving_thenOffAndLookedUpAgainLater() {
    // given
    when(academies.findAcademyIdByTutorLoginIdAndRole(LOGIN, Role.TUTOR)).thenReturn(Optional.empty(), Optional.of(5L));
    var demo = new CodiDemoAcademy(academies, 0L, LOGIN);
    // when / then
    assertThat(demo.id()).isZero();
    assertThat(demo.is(0L)).isFalse();
    assertThat(demo.id()).isEqualTo(5L);
  }

  @Test void givenNoSettings_whenResolving_thenOffWithoutLookup() {
    // given
    var demo = new CodiDemoAcademy(academies, 0L, "");
    // when / then
    assertThat(demo.id()).isZero();
    assertThat(demo.ownedBy(3L)).isNull();
    verifyNoInteractions(academies);
  }

  @Test void givenTutors_whenCheckingOwnership_thenOnlyTheDemoAcademysTutorMatches() {
    // given
    var demo = new CodiDemoAcademy(academies, 9L, "");
    when(academies.findAcademyIdByTutorUserIdAndRole(1L, Role.TUTOR)).thenReturn(Optional.of(9L));
    when(academies.findAcademyIdByTutorUserIdAndRole(2L, Role.TUTOR)).thenReturn(Optional.of(10L));
    when(academies.findAcademyIdByTutorUserIdAndRole(3L, Role.TUTOR)).thenReturn(Optional.empty());
    // when / then
    assertThat(demo.ownedBy(1L)).isEqualTo(9L);
    assertThat(demo.ownedBy(2L)).isNull();
    assertThat(demo.ownedBy(3L)).isNull();
    assertThat(demo.ownedBy(null)).isNull();
  }
}
