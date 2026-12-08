package f2r.tutor_solution.private_tutor_solution_back.domain.thinq;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** ThinQ Connect REST. Never propagate upstream payloads, headers or transport exceptions. */
@Component
class LgThinQClient {
  static final String UNREACHABLE = "청소기에 닿지 못했어요";
  static final String RECONNECT = "LG 연결이 만료됐어요. 서버의 청소기 열쇠를 갱신해 주세요.";

  static final class Failure extends RuntimeException {
    final boolean offline;

    Failure(String message, boolean offline) {
      super(message);
      this.offline = offline;
    }
  }

  private final ObjectMapper json;
  private final String appKey, country, clientId = UUID.randomUUID().toString();
  private final URI base;
  private final HttpClient http =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(4))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  @org.springframework.beans.factory.annotation.Autowired
  LgThinQClient(
      ObjectMapper json,
      @Value("${LG_THINQ_COUNTRY:KR}") String country,
      @Value("${LG_THINQ_REGION:KIC}") String region) {
    this(json, publicApplicationId(), country, regionalBase(region, country));
  }

  LgThinQClient(ObjectMapper json, String appKey, String country, URI base) {
    this.base = base;
    this.json = json;
    this.appKey = appKey;
    this.country = country;
  }

  private static String publicApplicationId() {
    try (var input = LgThinQClient.class.getResourceAsStream("/META-INF/thinq/application-id")) {
      if (input == null) throw new IllegalStateException("Missing ThinQ SDK resource");
      return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Cannot read ThinQ SDK resource", e);
    }
  }

  private static URI regionalBase(String region, String country) {
    if (!Set.of("KIC", "AIC", "EIC").contains(region) || !country.matches("[A-Z]{2}"))
      throw new IllegalArgumentException("Invalid ThinQ region");
    return URI.create("https://api-" + region.toLowerCase(Locale.ROOT) + ".lgthinq.com/");
  }

  JsonNode request(String pat, String path, String command) {
    if (appKey.isBlank()) throw new Failure(UNREACHABLE, false);
    var id = UUID.randomUUID();
    var messageId =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                java.nio.ByteBuffer.allocate(16)
                    .putLong(id.getMostSignificantBits())
                    .putLong(id.getLeastSignificantBits())
                    .array());
    try {
      var req =
          HttpRequest.newBuilder(base.resolve(path))
              .timeout(Duration.ofSeconds(8))
              .header("Authorization", "Bearer " + pat)
              .header("x-country", country)
              .header("x-message-id", messageId)
              .header("x-client-id", clientId)
              .header("x-api-key", appKey)
              .header("x-service-phase", "OP");
      if (command != null) {
        req.header("Content-Type", "application/json")
            .header("x-conditional-control", "true")
            .POST(
                HttpRequest.BodyPublishers.ofString(
                    json.writeValueAsString(
                        Map.of("operation", Map.of("cleanOperationMode", command)))));
      }
      var res = http.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
      if (res.statusCode() == 401) throw new Failure(RECONNECT, false);
      var payload = res.body().length == 0 ? json.createObjectNode() : json.readTree(res.body());
      if (res.statusCode() / 100 != 2 || payload.hasNonNull("error")) {
        String code = payload.path("error").path("code").asText("");
        if (Set.of("1103", "1218", "1302").contains(code)) throw new Failure(RECONNECT, false);
        throw new Failure(UNREACHABLE, "1222".equals(code));
      }
      return payload.path("response");
    } catch (Failure e) {
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new Failure(UNREACHABLE, false);
    } catch (Exception e) {
      throw new Failure(UNREACHABLE, false);
    }
  }
}
