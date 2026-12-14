package f2r.tutor_solution.private_tutor_solution_back.domain.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 코디 연락처 맞추기 대상 쿼리 — 「연락처로 나를 찾을 수 있게 하기」를 켠 계정만(임베디드 H2, MySQL 모드). */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaConfig.class)
@TestPropertySource(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:contactdiscoverable;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
class UserContactDiscoverableJpaTest {
  @Autowired UserRepository users;

  private User save(String loginId, Role role, String phone, boolean discoverable) {
    User user = User.builder().loginId(loginId).password("x").name("이름").nickname(loginId).phone(phone).role(role).build();
    user.updateCodiContactDiscoverable(discoverable);
    return users.save(user);
  }

  @Test
  @DisplayName("given 켠 강사·끈 강사·번호 없는 강사·켠 학생 when 맞추기 대상 조회 then 켠 강사만 나온다")
  void onlyDiscoverableTutorsWithPhone() {
    // given
    User on = save("tutor-on", Role.TUTOR, "010-1111-2222", true);
    save("tutor-off", Role.TUTOR, "010-3333-4444", false);
    save("tutor-nophone", Role.TUTOR, "", true);
    save("student-on", Role.STUDENT, "010-5555-6666", true);

    // when
    var rows = users.findIdAndPhoneByRole(Role.TUTOR);

    // then
    assertThat(rows).hasSize(1);
    assertThat(rows.getFirst()[0]).isEqualTo(on.getUserId());
    assertThat(rows.getFirst()[1]).isEqualTo("010-1111-2222");
  }

  @Test
  @DisplayName("given 설정하지 않은 새 강사 when 맞추기 대상 조회 then 기본 꺼짐이라 나오지 않는다")
  void newTutorIsHiddenByDefault() {
    // given
    users.save(User.builder().loginId("tutor-new").password("x").name("이름").nickname("새 강사").phone("010-7777-8888").role(Role.TUTOR).build());

    // when
    var rows = users.findIdAndPhoneByRole(Role.TUTOR);

    // then
    assertThat(rows).isEmpty();
  }
}
