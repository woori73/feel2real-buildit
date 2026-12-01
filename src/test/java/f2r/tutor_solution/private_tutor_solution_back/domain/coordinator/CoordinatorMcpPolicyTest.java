package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.junit.jupiter.api.Test;

class CoordinatorMcpPolicyTest {
  @Test
  void givenDefaultClosed_whenTutorRequestsAccess_thenDeniedEvenWithCorrectRole() {
    assertThat(new CoordinatorMcpPolicy("").allows(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isFalse();
    assertThat(new CoordinatorMcpPolicy("").allows(null)).isFalse();
  }

  @Test
  void givenExplicitIds_whenOtherTutorOrStudentRequestsAccess_thenOnlyExactTutorMatches() {
    var policy = new CoordinatorMcpPolicy("5, 17");
    assertThat(policy.allows(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isTrue();
    assertThat(policy.allows(new AuthenticatedPrincipal(17L, "pilot2", "TUTOR"))).isTrue();
    assertThat(policy.allows(new AuthenticatedPrincipal(6L, "other", "TUTOR"))).isFalse();
    assertThat(policy.allows(new AuthenticatedPrincipal(5L, "student", "STUDENT"))).isFalse();
    assertThat(policy.allowsNotice(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isTrue();
    assertThat(policy.allowsNotice(new AuthenticatedPrincipal(6L, "other", "TUTOR"))).isFalse();
    assertThat(new CoordinatorMcpPolicy("").allowsNotice(new AuthenticatedPrincipal(6L, "existing-owner", "TUTOR"))).isTrue();
    assertThat(new CoordinatorMcpPolicy("*").allows(new AuthenticatedPrincipal(5L, "pilot", "TUTOR"))).isFalse();
  }
}
