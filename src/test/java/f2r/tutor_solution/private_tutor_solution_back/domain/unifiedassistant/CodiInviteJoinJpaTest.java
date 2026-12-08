package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 같은 사람 중복 가입 판단 쿼리(임베디드 H2, MySQL 모드). 번호는 users 표에만 있고 초대 기록에는 없다. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaConfig.class)
@TestPropertySource(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:codiinvitejoin;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
class CodiInviteJoinJpaTest {
  @Autowired UserRepository users;
  @Autowired CodiInviteJoinRepository joins;

  private User save(String loginId, String phone) {
    return users.save(User.builder().loginId(loginId).password("x").name("이름").nickname(loginId).phone(phone).role(Role.TUTOR).build());
  }

  @Test
  @DisplayName("given 같은 번호의 다른 계정이 이미 귀속 when 새 계정을 확인하면 then 중복으로 본다")
  void detectsOtherAccountWithSamePhone() {
    // given
    User inviter = save("inviter", "010-0000-1111");
    User first = save("first", "010-0000-2222");
    User second = save("second", "010-0000-2222");
    User other = save("other", "010-0000-3333");
    joins.save(new CodiInviteJoin(inviter.getUserId(), first.getUserId(), LocalDateTime.of(2026, 12, 8, 13, 0)));
    // when / then
    assertThat(joins.existsOtherAccountWithPhone("010-0000-2222", second.getUserId())).isTrue();
    assertThat(joins.existsOtherAccountWithPhone("010-0000-2222", first.getUserId())).isFalse();
    assertThat(joins.existsOtherAccountWithPhone("010-0000-3333", other.getUserId())).isFalse();
    assertThat(joins.countByInviterUserId(inviter.getUserId())).isEqualTo(1);
  }
}
