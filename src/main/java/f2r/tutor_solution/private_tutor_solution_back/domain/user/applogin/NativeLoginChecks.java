package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 휴대폰 기본 로그인(원장 2026-12-16: 크롬 왕복 없이)에서 앱이 받아 온 확인값을 해당 회사 서버에 직접 물어 본다.
 * 구글: ID 토큰(받는 쪽 = 홈페이지 구글 로그인과 같은 클라이언트, 이메일 확인됨). 카카오: 사용자 토큰 → 회원번호.
 */
@Component
public class NativeLoginChecks {
  /** 확인된 구글 사용자. */
  public record GoogleUser(String sub, String email) {}

  private static final ObjectMapper JSON = new ObjectMapper();
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private final String googleClientId;

  public NativeLoginChecks(@Value("${spring.security.oauth2.client.registration.google-student.client-id:}") String googleClientId) {
    this.googleClientId = googleClientId == null ? "" : googleClientId.strip();
  }

  public String googleClientId() {
    return googleClientId;
  }

  public Optional<GoogleUser> google(String idToken) {
    if (idToken == null || idToken.isBlank() || googleClientId.isEmpty()) return Optional.empty();
    return get("https://oauth2.googleapis.com/tokeninfo?id_token=" + URLEncoder.encode(idToken, StandardCharsets.UTF_8), null)
        .flatMap(body -> googleUser(body, googleClientId, System.currentTimeMillis() / 1000));
  }

  /** 구글 답에서 우리 앱 것·이메일 확인·안 만료만 받는다. */
  static Optional<GoogleUser> googleUser(JsonNode body, String clientId, long nowSeconds) {
    String aud = body.path("aud").asText("");
    String iss = body.path("iss").asText("");
    String sub = body.path("sub").asText("");
    String email = body.path("email").asText("");
    boolean verified = "true".equals(body.path("email_verified").asText(""));
    long exp = body.path("exp").asLong(0);
    if (!aud.equals(clientId) || !(iss.equals("accounts.google.com") || iss.equals("https://accounts.google.com"))) return Optional.empty();
    if (!verified || sub.isEmpty() || sub.length() > 64 || email.isEmpty() || email.length() > 100 || exp < nowSeconds) return Optional.empty();
    return Optional.of(new GoogleUser(sub, email));
  }

  public Optional<String> kakao(String accessToken) {
    if (accessToken == null || accessToken.isBlank()) return Optional.empty();
    return get("https://kapi.kakao.com/v2/user/me", "Bearer " + accessToken.strip()).flatMap(NativeLoginChecks::kakaoSubject);
  }

  /** 카카오 회원번호(홈페이지 카카오 로그인과 같은 꼴만). */
  static Optional<String> kakaoSubject(JsonNode body) {
    String id = body.path("id").asText("");
    return id.matches("[1-9][0-9]{0,18}") ? Optional.of(id) : Optional.empty();
  }

  private Optional<JsonNode> get(String url, String authorization) {
    try {
      var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).GET();
      if (authorization != null) request.header("Authorization", authorization);
      var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) return Optional.empty();
      return Optional.of(JSON.readTree(response.body()));
    } catch (Exception e) {
      if (e instanceof InterruptedException) Thread.currentThread().interrupt();
      return Optional.empty();
    }
  }
}
