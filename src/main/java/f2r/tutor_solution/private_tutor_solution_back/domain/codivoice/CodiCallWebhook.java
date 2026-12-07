package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 전화 비서(ElevenLabs 에이전트) 통화 종료 webhook(post-call)을 받아 통화 요약 카드로 저장한다.
 *
 * <p>서명: 헤더 {@code ElevenLabs-Signature: t=<unix초>,v0=<hex>}, v0 = HMAC-SHA256(비밀값, "t.원문").
 * 비밀값은 ELEVENLABS_WEBHOOK_SECRET 환경변수로만 받는다.
 */
@Service
public class CodiCallWebhook {
  static final long TOLERANCE_SECS = 30 * 60;
  static final int MAX_BODY = 2 * 1024 * 1024;

  /** 웹훅 본문에서 카드에 쓰는 값만 뽑은 결과. */
  record Parsed(String type, String agentId, String conversationId, String callerName, String purpose,
      String callbackTime, String summary, String callerLast4, Instant startedAt, Integer durationSecs) {}

  enum Outcome { SAVED, DUPLICATE, IGNORED }

  private final boolean enabled;
  private final String secret, agentId;
  private final Long academyId;
  private final CodiCallSummaryRepository repository;
  private final Clock clock;
  private final ObjectMapper json = new ObjectMapper();

  @Autowired
  CodiCallWebhook(
      @Value("${elevenlabs.enabled:false}") boolean enabled,
      @Value("${ELEVENLABS_WEBHOOK_SECRET:}") String secret,
      @Value("${elevenlabs.phone-agent.id:agent_7501m981rmfeerqtse6msdbn42nt}") String agentId,
      @Value("${elevenlabs.phone-agent.academy-id:#{null}}") Long academyId,
      CodiCallSummaryRepository repository) {
    this(enabled, secret, agentId, academyId, repository, Clock.systemUTC());
  }

  CodiCallWebhook(boolean enabled, String secret, String agentId, Long academyId,
      CodiCallSummaryRepository repository, Clock clock) {
    this.enabled = enabled;
    this.secret = secret == null ? "" : secret.trim();
    this.agentId = agentId;
    this.academyId = academyId;
    this.repository = repository;
    this.clock = clock;
  }

  @Transactional
  public Outcome receive(String signatureHeader, byte[] body) {
    if (!enabled || secret.isEmpty()) throw new DemoFeatureDisabledException("전화 비서 통화 요약은 데모 버전에서 꺼져 있습니다.");
    if (body.length > MAX_BODY) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    if (!verify(signatureHeader, body)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "서명이 맞지 않습니다.");
    Parsed parsed = parse(body);
    if (!"post_call_transcription".equals(parsed.type()) || !agentId.equals(parsed.agentId())
        || parsed.conversationId() == null || academyId == null) {
      return Outcome.IGNORED;
    }
    if (repository.existsByConversationId(parsed.conversationId())) return Outcome.DUPLICATE;
    repository.save(new CodiCallSummary(parsed.conversationId(), academyId, parsed));
    return Outcome.SAVED;
  }

  /** ElevenLabs 서명 확인. 시간 차이가 30분을 넘으면 거절한다(재전송 공격 방지). */
  boolean verify(String header, byte[] body) {
    if (header == null) return false;
    String timestamp = null, signature = null;
    for (String part : header.split(",")) {
      String[] kv = part.trim().split("=", 2);
      if (kv.length != 2) continue;
      if ("t".equals(kv[0])) timestamp = kv[1];
      else if ("v0".equals(kv[0])) signature = kv[1];
    }
    if (timestamp == null || signature == null || !timestamp.matches("\\d{1,12}") || !signature.matches("[0-9a-fA-F]{64}")) return false;
    long now = clock.instant().getEpochSecond();
    if (Math.abs(now - Long.parseLong(timestamp)) > TOLERANCE_SECS) return false;
    byte[] expected = hmac(timestamp + "." + new String(body, StandardCharsets.UTF_8));
    return MessageDigest.isEqual(expected, HexFormat.of().parseHex(signature.toLowerCase()));
  }

  byte[] hmac(String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException(e);
    }
  }

  Parsed parse(byte[] body) {
    JsonNode root;
    try {
      root = json.readTree(body);
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "본문을 읽지 못했습니다.");
    }
    JsonNode data = root.path("data");
    JsonNode analysis = data.path("analysis");
    JsonNode collected = analysis.path("data_collection_results");
    JsonNode metadata = data.path("metadata");
    String phone = text(metadata.path("phone_call").path("external_number"));
    if (phone == null) phone = text(data.path("conversation_initiation_client_data").path("dynamic_variables").path("system__caller_id"));
    long started = metadata.path("start_time_unix_secs").asLong(0);
    int duration = metadata.path("call_duration_secs").asInt(-1);
    String summary = text(analysis.path("transcript_summary"));
    String purpose = collectedValue(collected, "call_purpose");
    return new Parsed(
        text(root.path("type")),
        text(data.path("agent_id")),
        text(data.path("conversation_id")),
        cut(collectedValue(collected, "caller_name"), 80),
        cut(purpose != null ? purpose : summary, 500),
        cut(collectedValue(collected, "preferred_callback_time"), 120),
        cut(summary, 2000),
        last4(phone),
        started > 0 ? Instant.ofEpochSecond(started) : null,
        duration >= 0 ? duration : null);
  }

  static String last4(String phone) {
    if (phone == null) return null;
    String digits = phone.replaceAll("\\D", "");
    return digits.length() >= 4 ? digits.substring(digits.length() - 4) : null;
  }

  private static String collectedValue(JsonNode collected, String key) {
    return text(collected.path(key).path("value"));
  }

  private static String text(JsonNode node) {
    if (node == null || node.isMissingNode() || node.isNull()) return null;
    String value = node.asText().strip();
    return value.isEmpty() || "null".equalsIgnoreCase(value) ? null : value;
  }

  private static String cut(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }
}
