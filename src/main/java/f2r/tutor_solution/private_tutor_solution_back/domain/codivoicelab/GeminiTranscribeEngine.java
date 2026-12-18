package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Gemini 받아쓰기 전용 모델(Interactions API {@code POST /v1beta/interactions}). 문서(ai.google.dev 「Audio transcription」) 기준:
 * 녹음은 {@code input[{type:"audio", data(base64), mime_type}]}(요청 20MB까지), 설정은
 * {@code generation_config.transcription_config}의 {@code language_codes}(BCP-47)·{@code custom_vocabulary}·{@code mode}
 * (verbatim 기본, smart = 군말 빼고 다듬기). 글은 {@code steps[].content[]}의 text. {@code store:false}로 기록을 남기지 않는다.
 */
final class GeminiTranscribeEngine implements SttEngine {
  static final URI ENDPOINT = URI.create("https://generativelanguage.googleapis.com/v1beta/interactions");

  private final String model;
  private final String mode;
  private final String language;
  private final List<String> vocabulary;
  private final Supplier<String> key;
  private final SttHttp http;
  private final ObjectMapper json = new ObjectMapper();

  GeminiTranscribeEngine(String model, String mode, String language, List<String> vocabulary, Supplier<String> key, SttHttp http) {
    this.model = model == null ? "" : model.strip();
    this.mode = mode;
    this.language = language == null ? "" : language.strip();
    this.vocabulary = vocabulary == null ? List.of() : vocabulary;
    this.key = key;
    this.http = http;
  }

  @Override public String id() { return "gemini-" + mode; }

  @Override public String model() { return model + " (" + mode + ")"; }

  @Override
  public boolean available() {
    String k = key.get();
    return !model.isEmpty() && k != null && !k.isBlank();
  }

  @Override
  public String transcribe(byte[] audio, String mediaType) throws IOException, InterruptedException {
    SttHttp.Reply reply = http.post(ENDPOINT, Map.of("x-goog-api-key", key.get(), "Content-Type", "application/json"),
        json.writeValueAsString(body(audio, mediaType)).getBytes(StandardCharsets.UTF_8));
    JsonNode parsed = SttJson.parse(json, reply.body());
    if (reply.status() / 100 != 2) throw new SttFailure(SttJson.failure(reply.status(), parsed.path("error").path("status").asText("")));
    return text(parsed);
  }

  ObjectNode body(byte[] audio, String mediaType) {
    ObjectNode body = json.createObjectNode();
    body.put("model", model);
    body.put("store", false);
    body.putArray("input").addObject()
        .put("type", "audio")
        .put("data", Base64.getEncoder().encodeToString(audio))
        .put("mime_type", mimeType(mediaType));
    ObjectNode config = body.putObject("generation_config").putObject("transcription_config");
    if (!language.isEmpty()) config.putArray("language_codes").add(language);
    if (!vocabulary.isEmpty()) {
      ArrayNode words = config.putArray("custom_vocabulary");
      vocabulary.forEach(words::add);
    }
    config.put("mode", mode);
    return body;
  }

  /** 문서의 지원 형식 이름으로. 휴대폰 녹음 mp4는 m4a로 보낸다. */
  static String mimeType(String contentType) {
    String type = SttJson.mediaType(contentType);
    return switch (type) {
      case "audio/mp4", "audio/x-m4a" -> "audio/m4a";
      case "audio/x-wav", "audio/wave" -> "audio/wav";
      default -> type;
    };
  }

  /** 받아쓴 글: 모든 단계의 text 내용을 이어 붙인다(보통 하나). 없으면 output_text. */
  static String text(JsonNode reply) {
    var out = new StringBuilder();
    for (JsonNode step : reply.path("steps"))
      for (JsonNode content : step.path("content"))
        if ("text".equals(content.path("type").asText("text"))) out.append(content.path("text").asText(""));
    String text = out.toString().strip();
    return text.isEmpty() ? reply.path("output_text").asText("").strip() : text;
  }
}
