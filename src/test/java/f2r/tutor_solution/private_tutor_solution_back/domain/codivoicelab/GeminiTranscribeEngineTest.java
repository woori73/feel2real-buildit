package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GeminiTranscribeEngineTest {
  private final ObjectMapper json = new ObjectMapper();

  private record Sent(URI uri, Map<String, String> headers, String body) {}

  private static GeminiTranscribeEngine engine(String mode, List<Sent> sent, int status, String reply, String key) {
    return new GeminiTranscribeEngine("gemini-transcribe-1", mode, "ko-KR", List.of("코디", "F2R"), () -> key,
        (uri, headers, body) -> {
          sent.add(new Sent(uri, headers, new String(body, StandardCharsets.UTF_8)));
          return new SttHttp.Reply(status, reply);
        });
  }

  @Test
  void given_정상응답_when_받아쓰면_then_문서대로_보내고_steps의_글을_돌려준다() throws Exception {
    // given
    var sent = new ArrayList<Sent>();
    String reply = "{\"status\":\"completed\",\"steps\":[{\"type\":\"model_output\",\"content\":[{\"type\":\"text\",\"text\":\"내일 세 시 수업 \"}]}]}";
    var engine = engine("smart", sent, 200, reply, "g-key");

    // when
    String text = engine.transcribe(new byte[] {9, 8, 7}, "audio/webm;codecs=opus");

    // then
    assertThat(text).isEqualTo("내일 세 시 수업");
    Sent s = sent.get(0);
    assertThat(s.uri()).isEqualTo(GeminiTranscribeEngine.ENDPOINT);
    assertThat(s.headers()).containsEntry("x-goog-api-key", "g-key").containsEntry("Content-Type", "application/json");
    JsonNode body = json.readTree(s.body());
    assertThat(body.path("model").asText()).isEqualTo("gemini-transcribe-1");
    assertThat(body.path("store").asBoolean(true)).isFalse();
    JsonNode audio = body.path("input").get(0);
    assertThat(audio.path("type").asText()).isEqualTo("audio");
    assertThat(audio.path("mime_type").asText()).isEqualTo("audio/webm");
    assertThat(Base64.getDecoder().decode(audio.path("data").asText())).containsExactly(9, 8, 7);
    JsonNode config = body.path("generation_config").path("transcription_config");
    assertThat(config.path("language_codes").get(0).asText()).isEqualTo("ko-KR");
    assertThat(config.path("custom_vocabulary").size()).isEqualTo(2);
    assertThat(config.path("mode").asText()).isEqualTo("smart");
  }

  @Test
  void given_공급자_오류_when_받아쓰면_then_상태와_분류만_담은_실패() {
    // given
    var engine = engine("verbatim", new ArrayList<>(), 429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"message\":\"x\"}}", "g");

    // when / then
    assertThatThrownBy(() -> engine.transcribe(new byte[] {1}, "audio/webm"))
        .isInstanceOfSatisfying(SttEngine.SttFailure.class, f -> assertThat(f.code()).isEqualTo("http_429:RESOURCE_EXHAUSTED"));
  }

  @Test
  void given_휴대폰_mp4녹음_when_형식을_정하면_then_m4a로_보낸다() {
    // given / when / then
    assertThat(GeminiTranscribeEngine.mimeType("audio/mp4")).isEqualTo("audio/m4a");
    assertThat(GeminiTranscribeEngine.mimeType("audio/ogg;codecs=opus")).isEqualTo("audio/ogg");
    assertThat(GeminiTranscribeEngine.mimeType("audio/x-wav")).isEqualTo("audio/wav");
  }

  @Test
  void given_steps가_없는_응답_when_글을_뽑으면_then_output_text를_쓴다() throws Exception {
    // given
    JsonNode reply = json.readTree("{\"output_text\":\" 안녕 \"}");

    // when / then
    assertThat(GeminiTranscribeEngine.text(reply)).isEqualTo("안녕");
  }

  @Test
  void given_열쇠와_방식_when_엔진을_보면_then_id와_모델에_방식이_붙고_열쇠없으면_건너뛴다() {
    // given
    var verbatim = engine("verbatim", new ArrayList<>(), 200, "{}", "g");
    var noKey = engine("smart", new ArrayList<>(), 200, "{}", "");

    // when / then
    assertThat(verbatim.id()).isEqualTo("gemini-verbatim");
    assertThat(verbatim.model()).isEqualTo("gemini-transcribe-1 (verbatim)");
    assertThat(verbatim.available()).isTrue();
    assertThat(noKey.available()).isFalse();
  }
}
