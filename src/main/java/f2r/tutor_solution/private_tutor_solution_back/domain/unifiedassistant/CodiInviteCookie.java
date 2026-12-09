package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 초대 쿠키 값 {@code 코드.누른시각(epoch초).서명}. 서명은 서버 비밀키(app.jwt.secret) HMAC-SHA256이라
 * 브라우저에서 누른 시각을 바꾸면(예: 가입 뒤로 당겨 기존 계정을 「새 가입」처럼 보이게) 읽지 않는다.
 */
@Component
class CodiInviteCookie {
  private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
  private static final String PURPOSE = "codi-invite-v1:";
  private final SecretKeySpec key;

  CodiInviteCookie(@Value("${app.jwt.secret}") String secret) {
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  record Clicked(String code, LocalDateTime at) {}

  String value(String code, Instant clickedAt) {
    String body = code + "." + clickedAt.getEpochSecond();
    return body + "." + sign(body);
  }

  /** 서명이 맞을 때만 코드와 누른 시각을 돌려준다. 형식이 틀리거나 서명이 다르면 비어 있다. */
  Optional<Clicked> read(String value) {
    if (value == null) return Optional.empty();
    int last = value.lastIndexOf('.');
    int first = value.indexOf('.');
    if (first <= 0 || last <= first) return Optional.empty();
    String body = value.substring(0, last);
    byte[] given = value.substring(last + 1).getBytes(StandardCharsets.US_ASCII);
    if (!MessageDigest.isEqual(given, sign(body).getBytes(StandardCharsets.US_ASCII))) return Optional.empty();
    try {
      long epoch = Long.parseLong(body.substring(first + 1));
      return Optional.of(new Clicked(body.substring(0, first), LocalDateTime.ofInstant(Instant.ofEpochSecond(epoch), KOREA)));
    } catch (RuntimeException e) {
      return Optional.empty();
    }
  }

  private String sign(String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      return Base64.getUrlEncoder().withoutPadding()
          .encodeToString(mac.doFinal((PURPOSE + body).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
