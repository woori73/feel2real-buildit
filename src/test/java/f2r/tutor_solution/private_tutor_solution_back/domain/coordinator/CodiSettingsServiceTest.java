package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("코디 설정 — 제작 완료 후 내신 Wiki 자동 저장")
class CodiSettingsServiceTest {
  final UserRepository users = mock(UserRepository.class);
  final CodiSettingsService service = new CodiSettingsService(users);

  User owner() {
    return User.builder().loginId("owner").password("x").name("원장").role(Role.TUTOR).build();
  }

  @Test
  @DisplayName("given 새 원장 계정 when 설정 조회 then 기본값은 켜짐")
  void defaultIsOn() {
    // given
    when(users.findById(7L)).thenReturn(Optional.of(owner()));

    // when
    boolean on = service.wikiAutoSave(7L);

    // then
    assertThat(on).isTrue();
  }

  @Test
  @DisplayName("given 원장 계정 when 자동 저장을 끔 then 다음 조회부터 꺼짐")
  void turnOff() {
    // given
    User u = owner();
    when(users.findById(7L)).thenReturn(Optional.of(u));

    // when
    service.updateWikiAutoSave(7L, false);

    // then
    assertThat(u.isCodiWikiAutoSave()).isFalse();
    assertThat(service.wikiAutoSave(7L)).isFalse();
  }

  @Test
  @DisplayName("given 없는 계정 when 설정 변경 then 거절")
  void unknownUser() {
    // given
    when(users.findById(9L)).thenReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.updateWikiAutoSave(9L, true)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 새 원장 계정 when 연락처로 나를 찾기 조회 then 기본값은 꺼짐")
  void contactDiscoverableDefaultsOff() {
    // given
    when(users.findById(7L)).thenReturn(Optional.of(owner()));

    // when
    boolean on = service.contactDiscoverable(7L);

    // then
    assertThat(on).isFalse();
    assertThat(service.contactDiscoverable(null)).isFalse();
  }

  @Test
  @DisplayName("given 원장 계정 when 연락처로 나를 찾기를 켰다 끔 then 계정 값이 따라 바뀐다")
  void contactDiscoverableToggles() {
    // given
    User u = owner();
    when(users.findById(7L)).thenReturn(Optional.of(u));

    // when
    boolean turnedOn = service.updateContactDiscoverable(7L, true);
    boolean afterOn = service.contactDiscoverable(7L);
    service.updateContactDiscoverable(7L, false);

    // then
    assertThat(turnedOn).isTrue();
    assertThat(afterOn).isTrue();
    assertThat(u.isCodiContactDiscoverable()).isFalse();
  }
}
