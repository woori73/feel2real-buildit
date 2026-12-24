package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.springframework.stereotype.Component;

/**
 * PC 코디 연결용 일회용 코드. 2분 동안 한 번만 쓸 수 있고 메모리에만 둔다(서버가 다시 켜지면 연결 단추를 한 번 더 누르면 된다).
 * PC 프로그램만 아는 값(verifier)의 SHA-256(challenge)을 함께 묶어, 코드를 엿본 다른 프로그램은 바꿀 수 없다(PKCE S256).
 */
@Component
class PcHandCodes {
  static final Duration LIFETIME = Duration.ofMinutes(2);
  private static final SecureRandom RANDOM = new SecureRandom();

  private record Entry(AuthenticatedPrincipal owner, String challenge, Instant expires) {}

  private final InstantSource clock;
  private final Map<String, Entry> codes = new ConcurrentHashMap<>();

  PcHandCodes(InstantSource clock) {
    this.clock = clock;
  }

  /** 새 코드를 만든다. challenge는 43자 base64url이어야 한다. */
  String issue(AuthenticatedPrincipal owner, String challenge) {
    if (challenge == null || !challenge.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("challenge");
    Instant now = clock.instant();
    codes.values().removeIf(entry -> !entry.expires().isAfter(now));
    byte[] raw = new byte[32];
    RANDOM.nextBytes(raw);
    String code = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    codes.put(code, new Entry(owner, challenge, now.plus(LIFETIME)));
    return code;
  }

  /** 코드를 쓴다. 맞든 틀리든 그 코드는 바로 없어진다. */
  Optional<AuthenticatedPrincipal> redeem(String code, String verifier) {
    if (code == null || verifier == null) return Optional.empty();
    Entry entry = codes.remove(code);
    if (entry == null || !entry.expires().isAfter(clock.instant())) return Optional.empty();
    boolean same = MessageDigest.isEqual(
        challengeOf(verifier).getBytes(StandardCharsets.US_ASCII), entry.challenge().getBytes(StandardCharsets.US_ASCII));
    return same ? Optional.of(entry.owner()) : Optional.empty();
  }

  static String challengeOf(String verifier) {
    try {
      return Base64.getUrlEncoder().withoutPadding().encodeToString(
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
