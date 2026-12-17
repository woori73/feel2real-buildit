package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 듀플렉스 음성 대화 시험(원장 지시 2026-12-17). 서버가 Live Interactions API에 대화 하나를 만들고, 그 대화에만 쓰는
 * 짧은 열쇠(auth_tokens/...)를 받아 화면에 준다. 서버 열쇠(GEMINI_API_KEY)는 화면으로 나가지 않는다.
 * 문서: aistudio.google.com/docs/live-api/duplex · /docs/live-api/live-interactions (2026-12-17 확인).
 * 음성·자막은 서버를 지나지 않는다(화면 ↔ 모델 직접 WebRTC).
 */
@Service
public class DuplexVoiceSessions {
  static final String API = "https://generativelanguage.googleapis.com/v1beta/interactions";
  /** 열쇠는 연결·재연결에만 쓰인다(이미 붙은 대화는 계속된다). 문서 기본 30분보다 짧게. */
  static final Duration TOKEN_TTL = Duration.ofMinutes(15);
  static final String UNAVAILABLE = "지금은 음성 대화 시험을 쓸 수 없습니다.";
  static final String BUSY = "무료 사용 한도에 걸렸어요. 잠시 뒤 다시 해 주세요.";
  static final String FAILED = "음성 대화를 시작하지 못했어요. 잠시 뒤 다시 해 주세요.";

  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(DuplexVoiceSessions.class);

  /** 맞장구 빈도. 문서의 지시문 문구(verbatim)를 그대로 붙인다. NORMAL은 붙이지 않음(기본 동작). */
  public enum Backchannel {
    LOW("Model backchannel frequency: LOW.\n"
        + "- Do not emit mid-turn backchannels (e.g., \"mm-hmm\", \"yeah\", \"right\") while the user is speaking;"
        + " remain completely silent until the user finishes their turn (unless explicitly asked to echo or confirm)."),
    NORMAL(null),
    HIGH("Model backchannel frequency: HIGH.\n"
        + "- Actively emit ultra-brief (1-3 words, <= 800ms), context-relevant verbal backchannels (e.g., \"mm-hmm\","
        + " \"yeah\", \"got it\", \"oh nice\") at natural clause boundaries while the user is speaking without spilling"
        + " over into multi-word sentences or hijacking the floor.");

    final String knob;

    Backchannel(String knob) {
      this.knob = knob;
    }
  }

  static final String PERSONA = """
      You are 코디 (Codi), the personal chief-of-staff assistant of the user, who runs a private academy.
      Always speak natural, warm, short Korean and address the user as 원장님.
      Keep every spoken reply to one or two short sentences so 원장님 can jump in at any time, and yield immediately when interrupted.
      This is an experimental voice conversation. When the session begins, greet 원장님 briefly in Korean and say in one short sentence that this is a test voice conversation.
      In this test you cannot open apps or read or change academy records; if asked, say so briefly and help by talking it through.""";

  /** 화면에 주는 값: 대화 id와 그 대화 전용 짧은 열쇠. */
  public record Session(String interactionId, String authToken, String expiresAt) {}

  /** HTTP 한 번(테스트에서 바꿔 끼운다). */
  interface Transport {
    Reply post(String url, String apiKey, String json) throws IOException, InterruptedException;
  }

  record Reply(int status, String body) {}

  private final ObjectMapper json = new ObjectMapper();
  private final Transport http;
  private final Clock clock;
  private final boolean enabled;
  private final String apiKey;
  private final String model;
  private final String language;

  @Autowired
  DuplexVoiceSessions(
      @Value("${codi.voice.duplex.enabled:true}") boolean enabled,
      @Value("${GEMINI_API_KEY:}") String apiKey,
      @Value("${codi.voice.duplex.model:gemini-live-duplex-1}") String model,
      @Value("${codi.voice.duplex.language:}") String language) {
    this(javaHttp(), Clock.systemUTC(), enabled, apiKey, model, language);
  }

  DuplexVoiceSessions(Transport http, Clock clock, boolean enabled, String apiKey, String model, String language) {
    this.http = http;
    this.clock = clock;
    this.enabled = enabled;
    this.apiKey = apiKey == null ? "" : apiKey.strip();
    this.model = model == null ? "" : model.strip();
    this.language = language == null ? "" : language.strip();
  }

  /** 켜져 있고 서버 열쇠·모델이 있을 때만 쓸 수 있다. */
  public boolean available() {
    return enabled && !apiKey.isEmpty() && !model.isEmpty();
  }

  /** 대화를 만들고 그 대화 전용 열쇠를 받는다. 실패는 화면용 짧은 문구의 ResponseStatusException. */
  public Session open(Backchannel backchannel) {
    if (!available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
    JsonNode created = call(API, createBody(backchannel == null ? Backchannel.NORMAL : backchannel), "create");
    String id = created.path("id").asText("");
    if (id.isBlank()) throw fail("create", 200, "missing_id");
    ObjectNode tokenBody = json.createObjectNode().put("expire_time", clock.instant().plus(TOKEN_TTL).toString());
    JsonNode token = call(API + "/" + URLEncoder.encode(id, StandardCharsets.UTF_8) + "/auth_tokens", tokenBody,
        "auth_token");
    String authToken = token.path("auth_token").asText("");
    if (!authToken.startsWith("auth_tokens/")) throw fail("auth_token", 200, "missing_token");
    return new Session(id, authToken, token.path("expires_at").asText(""));
  }

  /** POST /v1beta/interactions 본문: store=false 필수, 도구 없음(1단계). */
  ObjectNode createBody(Backchannel backchannel) {
    ObjectNode body = json.createObjectNode();
    body.put("model", model);
    body.put("store", false);
    body.put("system_instruction", instruction(backchannel));
    if (!language.isEmpty()) {
      body.putObject("generation_config").putObject("speech_config").put("language", language);
    }
    return body;
  }

  /** 페르소나 뒤에 빈 줄 하나, 그다음 문서 문구 그대로(문서: 페르소나 + "\n\n" + 지시문). */
  static String instruction(Backchannel backchannel) {
    return backchannel == null || backchannel.knob == null ? PERSONA : PERSONA + "\n\n" + backchannel.knob;
  }

  private JsonNode call(String url, ObjectNode body, String step) {
    Reply reply;
    try {
      reply = http.post(url, apiKey, json.writeValueAsString(body));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw fail(step, 0, "interrupted");
    } catch (IOException e) {
      throw fail(step, 0, e.getClass().getSimpleName());
    }
    JsonNode parsed = parse(reply.body());
    if (reply.status() / 100 != 2) throw fail(step, reply.status(), parsed.path("error").path("status").asText(""));
    return parsed;
  }

  private JsonNode parse(String body) {
    try {
      return body == null || body.isBlank() ? json.createObjectNode() : json.readTree(body);
    } catch (IOException e) {
      return json.createObjectNode();
    }
  }

  /** 운영 로그 한 줄: 단계·HTTP 코드·공급자 고정 분류만(열쇠·본문 없음). */
  private ResponseStatusException fail(String step, int status, String code) {
    LOG.warn("Codi duplex voice open failed step={} http={} code={}", step, status, safe(code));
    if (status == 429) return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, BUSY);
    return new ResponseStatusException(HttpStatus.BAD_GATEWAY, FAILED);
  }

  static String safe(String value) {
    if (value == null || value.isBlank()) return "-";
    String v = value.strip();
    return v.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,59}") ? v : "other";
  }

  private static Transport javaHttp() {
    HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    return (url, key, body) -> {
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
          .timeout(Duration.ofSeconds(20))
          .header("x-goog-api-key", key)
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
          .build();
      HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      return new Reply(response.statusCode(), response.body());
    };
  }
}
