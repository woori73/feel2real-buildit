package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
final class CodiPhoneDevice {
  private final boolean enabled;
  private final long owner;
  private final PublicKey key;
  private final InstantSource clock;
  private final Map<UUID, Instant> used = new HashMap<>();

  CodiPhoneDevice(
      @Value("${buildit.phone-agent.enabled:false}") boolean enabled,
      @Value("${buildit.phone-agent.owner-id:0}") long owner,
      @Value("${buildit.phone-agent.public-key:}") String enrolledKey,
      InstantSource clock)
      throws GeneralSecurityException {
    this.enabled = enabled;
    this.owner = owner;
    this.clock = clock;
    this.key =
        enrolledKey.isBlank()
            ? null
            : KeyFactory.getInstance("EC")
                .generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(enrolledKey.strip())));
  }

  synchronized void verify(
      AuthenticatedPrincipal principal, String signature, UUID nonce, long timestamp, String body) {
    Instant now = clock.instant();
    if (!enabled
        || owner <= 0
        || key == null
        || principal == null
        || !Objects.equals(principal.userId(), owner)
        || !Set.of("ADMIN", "TUTOR").contains(principal.role())
        || timestamp < now.getEpochSecond() - 60
        || timestamp > now.getEpochSecond() + 60) throw denied();
    used.values().removeIf(expiry -> !expiry.isAfter(now));
    if (used.containsKey(nonce)) throw denied();
    try {
      Signature verifier = Signature.getInstance("SHA256withECDSA");
      verifier.initVerify(key);
      verifier.update(
          ("codi-phone-v1\n" + timestamp + "\n" + nonce + "\n" + body)
              .getBytes(StandardCharsets.UTF_8));
      if (!verifier.verify(Base64.getDecoder().decode(signature))) throw denied();
    } catch (IllegalArgumentException | GeneralSecurityException invalid) {
      throw denied();
    }
    used.put(nonce, Instant.ofEpochSecond(timestamp + 61));
  }

  private static AccessDeniedException denied() {
    return new AccessDeniedException("허용된 원장 기기에서 시작해 주세요.");
  }
}
