package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

/** 원장이 말한 입금이 초안 → 확정을 거쳐 회원 포인트로 한 번만 들어가는지. */
@SpringBootTest
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class CoordPointChargeMySqlTest {
  @Autowired CoordinatorService coord;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired AcademyService academies;

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  User user(Role role) {
    String id = "pc" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.saveAndFlush(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build());
  }

  @Test
  void given_회원의_충전_신청_when_이름과_금액을_말하고_확정하면_then_한_번만_충전된다() {
    // given
    User owner = user(Role.ADMIN);
    long member = user(Role.STUDENT).getUserId();
    String name = "견본" + member;
    var admin = new AuthenticatedPrincipal(owner.getUserId(), owner.getLoginId(), "ADMIN", null);
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken(admin, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    academies.nameOwn(user(Role.TUTOR).getUserId(), "견본학원"); // 관리자는 모든 사업체를 본다
    points.requestCharge(member, 10_000, name, true);
    String request = UUID.randomUUID().toString();
    // when
    var draft = coord.requestPointCharge(admin, "test", request, name, 10_000, null, "https://example.test");
    // then: 초안만으로는 들어가지 않는다
    assertThat(points.balance(member)).isZero();
    // when
    var done = coord.confirmFromChat(admin, (String) draft.get("jobId"), (String) draft.get("planHash"), "https://example.test");
    // then
    assertThat(points.balance(member)).isEqualTo(10_000);
    assertThat(done.get("message").toString()).contains(name).contains("10,000포인트를 충전했습니다");
    // when / then: 같은 입금을 다시 말하거나 되돌리기를 불러도 포인트는 그대로다
    assertThatThrownBy(() -> coord.requestPointCharge(admin, "test", UUID.randomUUID().toString(), name, 10_000, null, "https://example.test"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> coord.undoFromChat(admin, (String) draft.get("jobId"), null, "https://example.test")).isInstanceOf(IllegalStateException.class);
    assertThat(points.balance(member)).isEqualTo(10_000);
  }
}
