package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * OpenAI 받아쓰기 최신 모델(POST /v1/audio/transcriptions, multipart). 공식 SDK 정의 기준:
 * {@code languages[]}(ISO-639-1, 이 모델은 language 대신 languages), {@code keywords[]}(낱말 힌트), {@code response_format=json} → {@code {"text"}}.
 */
final class OpenAiTranscribeEngine implements SttEngine {
  static final URI ENDPOINT = URI.create("https://api.openai.com/v1/audio/transcriptions");

  private final String model;
  private final String language;
  private final List<String> keywords;
  private final Supplier<String> key;
  private final SttHttp http;
  private final ObjectMapper json = new ObjectMapper();

  OpenAiTranscribeEngine(String model, String language, List<String> keywords, Supplier<String> key, SttHttp http) {
    this.model = model == null ? "" : model.strip();
    this.language = language == null ? "" : language.strip();
    this.keywords = keywords == null ? List.of() : keywords;
    this.key = key;
    this.http = http;
  }

  @Override public String id() { return "openai"; }

  @Override public String model() { return model; }

  @Override
  public boolean available() {
    String k = key.get();
    return !model.isEmpty() && k != null && !k.isBlank();
  }

  @Override
  public String transcribe(byte[] audio, String mediaType) throws IOException, InterruptedException {
    String boundary = "codi-" + UUID.randomUUID();
    SttHttp.Reply reply = http.post(ENDPOINT, Map.of("Authorization", "Bearer " + key.get(),
        "Content-Type", "multipart/form-data; boundary=" + boundary), body(boundary, audio, mediaType));
    JsonNode parsed = SttJson.parse(json, reply.body());
    if (reply.status() / 100 != 2) throw new SttFailure(SttJson.failure(reply.status(), parsed.path("error").path("code").asText("")));
    return parsed.path("text").asText("").strip();
  }

  /** multipart 본문. 배열은 공식 SDK처럼 「이름[]」을 여러 번 쓴다. */
  byte[] body(String boundary, byte[] audio, String mediaType) throws IOException {
    var out = new ByteArrayOutputStream(audio.length + 2048);
    field(out, boundary, "model", model);
    field(out, boundary, "response_format", "json");
    if (!language.isEmpty()) field(out, boundary, "languages[]", language);
    for (String word : keywords) field(out, boundary, "keywords[]", word);
    String type = SttJson.mediaType(mediaType);
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
        + CodiDictation.fileName(type) + "\"\r\nContent-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
    out.write(audio);
    out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    return out.toByteArray();
  }

  private static void field(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
        .getBytes(StandardCharsets.UTF_8));
  }
}
