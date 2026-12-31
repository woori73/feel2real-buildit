package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class PcHandCodesTest {
  static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
  static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"; // RFC 7636 부록 B
  final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-24T00:00:00Z"));
  final PcHandCodes codes = new PcHandCodes(now::get);
  final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "boss", "ADMIN", "stamp");

  @Test
  void givenRfcVerifier_whenHashing_thenKnownChallenge() {
    // given / when / then
    assertThat(PcHandCodes.challengeOf(VERIFIER)).isEqualTo(CHALLENGE);
  }

  @Test
  void givenCode_whenRedeemedTwice_thenOnlyFirstWorks() {
    // given
    String code = codes.issue(admin, CHALLENGE);
    // when / then
    assertThat(codes.redeem(code, VERIFIER)).contains(admin);
    assertThat(codes.redeem(code, VERIFIER)).isEmpty();
  }

  @Test
  void givenWrongVerifier_whenRedeeming_thenRejectedAndCodeIsGone() {
    // given
    String code = codes.issue(admin, CHALLENGE);
    // when / then
    assertThat(codes.redeem(code, "other")).isEmpty();
    assertThat(codes.redeem(code, VERIFIER)).isEmpty();
  }

  @Test
  void givenTwoMinutesPassed_whenRedeeming_thenRejected() {
    // given
    String code = codes.issue(admin, CHALLENGE);
    now.set(now.get().plus(PcHandCodes.LIFETIME));
    // when / then
    assertThat(codes.redeem(code, VERIFIER)).isEmpty();
  }

  @Test
  void givenBadChallenge_whenIssuing_thenRejected() {
    // given / when / then
    assertThatThrownBy(() -> codes.issue(admin, "short")).isInstanceOf(IllegalArgumentException.class);
    assertThat(codes.redeem(null, VERIFIER)).isEmpty();
  }
}
