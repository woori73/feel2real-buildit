package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OpenAiTranscribeEngineTest {
  private record Sent(URI uri, Map<String, String> headers, String body) {}

  private static OpenAiTranscribeEngine engine(List<Sent> sent, int status, String reply, String key) {
    return new OpenAiTranscribeEngine("gpt-transcribe", "ko", List.of("코디", "비서방"), () -> key, (uri, headers, body) -> {
      sent.add(new Sent(uri, headers, new String(body, StandardCharsets.UTF_8)));
      return new SttHttp.Reply(status, reply);
    });
  }

  @Test
  void given_정상응답_when_받아쓰면_then_공식_필드로_보내고_글을_돌려준다() throws Exception {
    // given
    var sent = new ArrayList<Sent>();
    var engine = engine(sent, 200, "{\"text\":\" 코디야 출석 체크해 줘 \"}", "sk-test");

    // when
    String text = engine.transcribe(new byte[] {1, 2, 3}, "audio/webm;codecs=opus");

    // then
    assertThat(text).isEqualTo("코디야 출석 체크해 줘");
    Sent s = sent.get(0);
    assertThat(s.uri()).isEqualTo(OpenAiTranscribeEngine.ENDPOINT);
    assertThat(s.headers().get("Authorization")).isEqualTo("Bearer sk-test");
    assertThat(s.headers().get("Content-Type")).startsWith("multipart/form-data; boundary=codi-");
    assertThat(s.body()).contains("name=\"model\"\r\n\r\ngpt-transcribe\r\n")
        .contains("name=\"response_format\"\r\n\r\njson\r\n")
        .contains("name=\"languages[]\"\r\n\r\nko\r\n")
        .contains("name=\"keywords[]\"\r\n\r\n코디\r\n")
        .contains("name=\"keywords[]\"\r\n\r\n비서방\r\n")
        .contains("filename=\"dictation.webm\"\r\nContent-Type: audio/webm\r\n")
        .doesNotContain("name=\"language\"\r\n");
  }

  @Test
  void given_공급자_거절_when_받아쓰면_then_상태와_코드만_담은_실패() {
    // given
    var engine = engine(new ArrayList<>(), 400, "{\"error\":{\"code\":\"invalid_value\",\"message\":\"secret text\"}}", "sk-test");

    // when / then
    assertThatThrownBy(() -> engine.transcribe(new byte[] {1}, "audio/webm"))
        .isInstanceOfSatisfying(SttEngine.SttFailure.class, f -> assertThat(f.code()).isEqualTo("http_400:invalid_value"));
  }

  @Test
  void given_열쇠없음_when_사용가능_여부를_보면_then_false() {
    // given
    var noKey = engine(new ArrayList<>(), 200, "{}", null);
    var withKey = engine(new ArrayList<>(), 200, "{}", "sk-test");

    // when / then
    assertThat(noKey.available()).isFalse();
    assertThat(withKey.available()).isTrue();
    assertThat(withKey.id()).isEqualTo("openai");
  }
}
