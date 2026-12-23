package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import io.jsonwebtoken.Jwts;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * 웹 푸시 보내기(RFC 8030·8292). 내용 없이 신호만 보내고, 휴대폰의 앱이 학생 로그인으로 내용을 가져가 보여 준다.
 * 그래서 숙제 내용이 알림 중계 회사를 지나가지 않는다.
 */
@Component
public class StudentCodiPushSender {
  static final String SUBJECT = "https://feel2real.co.kr";
  private static final String KEY_LABEL = "push-key";
  private static final int COORDINATE_BYTES = 32;

  private final StudentCodiPushKeyRepository keys;
  private final StudentInviteCipher cipher;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
      .followRedirects(HttpClient.Redirect.NEVER).build();

  public StudentCodiPushSender(StudentCodiPushKeyRepository keys, StudentInviteCipher cipher) {
    this.keys = keys;
    this.cipher = cipher;
  }

  /** 휴대폰 브라우저 회사의 알림 서버 주소만 받는다(서버가 엉뚱한 곳으로 요청을 보내지 않게). */
  static boolean allowed(String endpoint) {
    try {
      URI u = URI.create(endpoint);
      if (!"https".equals(u.getScheme()) || u.getHost() == null || u.getUserInfo() != null || u.getPort() != -1) return false;
      String host = u.getHost().toLowerCase(Locale.ROOT);
      return host.equals("fcm.googleapis.com") || host.endsWith(".push.apple.com")
          || host.endsWith(".push.services.mozilla.com") || host.endsWith(".notify.windows.com");
    } catch (IllegalArgumentException | NullPointerException e) {
      return false;
    }
  }

  public String publicKey() { return key().getPublicKey(); }

  private synchronized StudentCodiPushKey key() {
    return keys.findById(StudentCodiPushKey.ONLY).orElseGet(() -> keys.saveAndFlush(newKey()));
  }

  private StudentCodiPushKey newKey() {
    try {
      var generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(new ECGenParameterSpec("secp256r1"));
      var pair = generator.generateKeyPair();
      var point = ((ECPublicKey) pair.getPublic()).getW();
      byte[] raw = new byte[1 + 2 * COORDINATE_BYTES];
      raw[0] = 4;
      coordinate(point.getAffineX().toByteArray(), raw, 1);
      coordinate(point.getAffineY().toByteArray(), raw, 1 + COORDINATE_BYTES);
      return new StudentCodiPushKey(Base64.getUrlEncoder().withoutPadding().encodeToString(raw),
          cipher.encrypt(Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()), KEY_LABEL, 0));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("알림 열쇠를 만들지 못했습니다.", e);
    }
  }

  private static void coordinate(byte[] value, byte[] out, int at) {
    int skip = Math.max(0, value.length - COORDINATE_BYTES);
    int length = value.length - skip;
    System.arraycopy(value, skip, out, at + COORDINATE_BYTES - length, length);
  }

  /** 알림 서버에 보일 서명: 받는 곳·12시간 기한·보낸 곳. */
  String authorization(String endpoint, Instant now) {
    var key = key();
    try {
      PrivateKey secret = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(
          Base64.getDecoder().decode(cipher.decrypt(key.getPrivateKeyEnc(), KEY_LABEL, 0))));
      URI u = URI.create(endpoint);
      String token = Jwts.builder().header().type("JWT").and().audience().single(u.getScheme() + "://" + u.getHost())
          .expiration(Date.from(now.plus(Duration.ofHours(12)))).subject(SUBJECT).signWith(secret, Jwts.SIG.ES256).compact();
      return "vapid t=" + token + ", k=" + key.getPublicKey();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("알림 열쇠를 열지 못했습니다.", e);
    }
  }

  /** 응답 코드. 201이면 접수, 404·410이면 없어진 주소다. 연결하지 못하면 0. */
  int send(String endpoint) {
    try {
      var request = HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(10))
          .header("Authorization", authorization(endpoint, Instant.now())).header("TTL", "86400").header("Urgency", "normal")
          .POST(HttpRequest.BodyPublishers.noBody()).build();
      return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return 0;
    } catch (java.io.IOException e) {
      return 0;
    }
  }
}
