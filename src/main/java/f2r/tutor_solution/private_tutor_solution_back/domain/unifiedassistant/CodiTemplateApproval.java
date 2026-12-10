package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.InstantSource;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class CodiTemplateApproval {
  private static final String PURPOSE = "codi-catalog-copy";
  private final SecretKey key;
  private final InstantSource clock;

  CodiTemplateApproval(JwtProperties properties, InstantSource clock) {
    this.key = Keys.hmacShaKeyFor(digest(PURPOSE + ":" + properties.secret()));
    this.clock = clock;
  }

  String issue(long academy, long owner, String source, CodiTemplateOutline.Kind kind, String body) {
    var now = clock.instant();
    return Jwts.builder().issuer(PURPOSE).subject(owner + ":" + academy).id(UUID.randomUUID().toString())
        .claim("source", source).claim("kind", kind.name()).claim("content", content(body))
        .issuedAt(Date.from(now)).expiration(Date.from(now.plus(Duration.ofMinutes(30))))
        .signWith(key, Jwts.SIG.HS256).compact();
  }

  record Approved(String id, CodiTemplateOutline.Kind kind) {}

  Approved open(long academy, long owner, String source, String body, String token) {
    try {
      var claims = Jwts.parser().verifyWith(key).requireIssuer(PURPOSE).requireSubject(owner + ":" + academy)
          .require("source", source).require("content", content(body)).clock(() -> Date.from(clock.instant()))
          .build().parseSignedClaims(token).getPayload();
      return new Approved(claims.getId(), CodiTemplateOutline.Kind.valueOf(claims.get("kind", String.class)));
    } catch (JwtException | IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "초안이 달라졌거나 시간이 지났어요. 다시 만들어 주세요.");
    }
  }

  private static String content(String body) { return HexFormat.of().formatHex(digest(body)); }

  private static byte[] digest(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
