package f2r.tutor_solution.private_tutor_solution_back.domain.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Student;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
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
  @Autowired EntityManager em;

  @BeforeEach
  void googleProfiles() {
    // google_signup_profiles는 엔티티가 없어 테스트에서 최소 칼럼만 만든다.
    em.createNativeQuery("CREATE TABLE IF NOT EXISTS google_signup_profiles (user_id BIGINT, kind VARCHAR(20))").executeUpdate();
  }

  private static Map<Long, Object[]> byId(java.util.List<Object[]> rows) {
    return rows.stream().collect(Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> r));
  }

  private static boolean flag(Object value) {
    return value instanceof Boolean b ? b : ((Number) value).longValue() != 0;
  }

  private User save(String loginId, Role role, String phone, boolean discoverable) {
    User user = User.builder().loginId(loginId).password("x").name("이름").nickname(loginId).phone(phone).role(role).build();
    user.updateCodiContactDiscoverable(discoverable);
    return users.save(user);
  }

  @Test
  @DisplayName("given 켠 강사·끈 강사·번호 없는 강사·켠 학생 when 맞추기 후보 조회 then 켠·번호 있는 계정만 나이 근거와 함께 나온다")
  void onlyDiscoverableAccountsWithPhone() {
    // given
    User on = save("tutor-on", Role.TUTOR, "010-1111-2222", true);
    save("tutor-off", Role.TUTOR, "010-3333-4444", false);
    save("tutor-nophone", Role.TUTOR, "", true);
    User student = save("student-on", Role.STUDENT, "010-5555-6666", true);

    // when
    var rows = byId(users.findCodiContactCandidates());

    // then: 나이 판단(성인만 맞추기)은 CodiContactAge가 한다. 쿼리는 근거만 준다.
    assertThat(rows.keySet()).containsExactlyInAnyOrder(on.getUserId(), student.getUserId());
    assertThat(rows.get(on.getUserId())[1]).isEqualTo("010-1111-2222");
    assertThat(rows.get(on.getUserId())[2]).isEqualTo("TUTOR");
  }

  @Test
  @DisplayName("given 학생 프로필·Google 학생 가입·성인 확인·아무것도 없음 when 나이 근거 조회 then 학교 기록과 성인 확인이 그대로 나온다")
  void ageFactsReflectSchoolRecordAndAdultConfirmation() {
    // given
    User withProfile = save("st-profile", Role.STUDENT, "010-1000-0001", true);
    em.persist(Student.builder().user(withProfile).schoolName("가람고").grade((byte) 2).build());
    User googleStudent = save("st-google", Role.STUDENT, "010-1000-0002", true);
    em.createNativeQuery("INSERT INTO google_signup_profiles (user_id, kind) VALUES (?, 'student')")
        .setParameter(1, googleStudent.getUserId()).executeUpdate();
    User confirmed = save("adult-ok", Role.STUDENT, "010-1000-0003", true);
    confirmed.confirmCodiAdult(LocalDateTime.of(2026, 12, 10, 9, 0));
    User unknown = save("who-knows", Role.STUDENT, "010-1000-0004", true);
    em.flush();

    // when
    var rows = byId(users.findCodiContactCandidates());

    // then: [3]=학교 기록, [4]=성인 확인
    assertThat(flag(rows.get(withProfile.getUserId())[3])).isTrue();
    assertThat(flag(rows.get(googleStudent.getUserId())[3])).isTrue();
    assertThat(flag(rows.get(confirmed.getUserId())[3])).isFalse();
    assertThat(flag(rows.get(confirmed.getUserId())[4])).isTrue();
    assertThat(flag(rows.get(unknown.getUserId())[3])).isFalse();
    assertThat(flag(rows.get(unknown.getUserId())[4])).isFalse();
    assertThat(users.findCodiAgeFacts(unknown.getUserId())).hasSize(1);
  }

  @Test
  @DisplayName("given 설정하지 않은 새 강사 when 맞추기 대상 조회 then 기본 꺼짐이라 나오지 않는다")
  void newTutorIsHiddenByDefault() {
    // given
    users.save(User.builder().loginId("tutor-new").password("x").name("이름").nickname("새 강사").phone("010-7777-8888").role(Role.TUTOR).build());

    // when
    var rows = users.findCodiContactCandidates();

    // then
    assertThat(rows).isEmpty();
  }
}
