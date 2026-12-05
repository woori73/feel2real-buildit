package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.junit.jupiter.api.Test;

class CoordinatorMcpPolicyTest {
  @Test
  void givenNoPilotList_whenAnyOwnerRequestsAccess_thenAcademyWorkOpenButPaidToolsClosed() {
    // given
    var policy = new CoordinatorMcpPolicy("");
    var owner = new AuthenticatedPrincipal(5L, "owner", "TUTOR");
    // when / then
    assertThat(policy.allows(owner)).isTrue();
    assertThat(policy.allowsPilot(owner)).isFalse();
    assertThat(policy.allowsPilot(new AuthenticatedPrincipal(1L, "admin", "ADMIN"))).isTrue();
    assertThat(policy.allows(null)).isFalse();
    assertThat(policy.allows(new AuthenticatedPrincipal(9L, "student", "STUDENT"))).isFalse();
  }

  @Test
  void givenExplicitIds_whenOtherTutorOrStudentRequestsAccess_thenOnlyExactTutorGetsPaidTools() {
    var policy = new CoordinatorMcpPolicy("5, 17");
    assertThat(policy.allowsPilot(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isTrue();
    assertThat(policy.allowsPilot(new AuthenticatedPrincipal(17L, "pilot2", "TUTOR"))).isTrue();
    assertThat(policy.allowsPilot(new AuthenticatedPrincipal(6L, "other", "TUTOR"))).isFalse();
    assertThat(policy.allows(new AuthenticatedPrincipal(6L, "other", "TUTOR"))).isTrue();
    assertThat(policy.allows(new AuthenticatedPrincipal(5L, "student", "STUDENT"))).isFalse();
    assertThat(policy.allowsNotice(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isTrue();
    assertThat(policy.allowsNotice(new AuthenticatedPrincipal(6L, "other", "TUTOR"))).isFalse();
    assertThat(new CoordinatorMcpPolicy("").allowsNotice(new AuthenticatedPrincipal(6L, "existing-owner", "TUTOR"))).isTrue();
    assertThat(new CoordinatorMcpPolicy("*").allowsPilot(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isFalse();
  }
}
