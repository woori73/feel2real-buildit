package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CodiDictationVoiceTest {
  private static final URI ENDPOINT = URI.create("https://api.openai.test/v1/audio/transcriptions");

  /** 16kHz·모노·16비트 WAV(초 단위 길이). */
  private static byte[] wav(double seconds) {
    int data = (int) (seconds * 32000);
    byte[] out = new byte[44 + data];
    byte[] riff = "RIFF".getBytes(StandardCharsets.US_ASCII), wave = "WAVE".getBytes(StandardCharsets.US_ASCII);
    System.arraycopy(riff, 0, out, 0, 4);
    System.arraycopy(wave, 0, out, 8, 4);
    out[28] = (byte) (32000 & 0xff);
    out[29] = (byte) (32000 >> 8);
    return out;
  }

  private record Sent(String apiKey, String contentType, String body) {}

  private static CodiDictation dictation(List<Sent> sent, int status, String reply) {
    return new CodiDictation(true, "gpt-transcribe", CodiDictation.prompt(List.of("Claude", "Perplexity")), ENDPOINT,
        () -> "sk-test", (uri, key, type, body) -> {
          sent.add(new Sent(key, type, new String(body, StandardCharsets.ISO_8859_1)));
          return new CodiDictation.Reply(status, reply);
        });
  }

  @Test
  void given_비서_이름_when_힌트_만들기_then_코디_용어와_비서_이름만_한_번씩() {
    // given
    List<String> names = List.of("Perplexity", "ChatGPT", "Perplexity", " ");
    // when
    String prompt = CodiDictation.prompt(names);
    // then
    assertThat(prompt).contains("코디", "비서방", "도우미", "F2R", "Perplexity", "ChatGPT");
    assertThat(prompt.indexOf("Perplexity")).isEqualTo(prompt.lastIndexOf("Perplexity"));
  }

  @Test
  void given_받아쓰기_녹음_when_다듬기_then_모델과_힌트와_녹음을_보내고_글만_돌려준다() {
    // given
    var sent = new ArrayList<Sent>();
    CodiDictation dictation = dictation(sent, 200, "{\"text\":\" 퍼플렉시티와 연결이 되었다. \"}");
    // when
    String text = dictation.transcribe(wav(2));
    // then
    assertThat(text).isEqualTo("퍼플렉시티와 연결이 되었다.");
    assertThat(sent).hasSize(1);
    assertThat(sent.getFirst().apiKey()).isEqualTo("sk-test");
    assertThat(sent.getFirst().contentType()).startsWith("multipart/form-data; boundary=");
    assertThat(sent.getFirst().body()).contains("name=\"model\"\r\n\r\ngpt-transcribe", "name=\"prompt\"",
        "filename=\"dictation.wav\"", "RIFF");
  }

  @Test
  void given_3분_넘는_녹음_또는_WAV_아님_when_다듬기_then_보내지_않고_거절() {
    // given
    var sent = new ArrayList<Sent>();
    CodiDictation dictation = dictation(sent, 200, "{\"text\":\"x\"}");
    // when / then
    assertThatThrownBy(() -> dictation.transcribe(wav(181)))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
    assertThatThrownBy(() -> dictation.transcribe("not audio at all, definitely more than forty four bytes long".getBytes()))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThat(sent).isEmpty();
  }

  @Test
  void given_스위치_꺼짐_또는_열쇠_없음_when_다듬기_then_503_안내() {
    // given
    var off = new CodiDictation(false, "gpt-transcribe", "", ENDPOINT, () -> "sk-test", (u, k, t, b) -> null);
    var noKey = new CodiDictation(true, "gpt-transcribe", "", ENDPOINT, () -> null, (u, k, t, b) -> null);
    // when / then
    assertThatThrownBy(() -> off.transcribe(wav(1))).isInstanceOf(DemoFeatureDisabledException.class);
    assertThatThrownBy(() -> noKey.transcribe(wav(1))).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  void given_모델_서버_오류_when_다듬기_then_502() {
    // given
    CodiDictation dictation = dictation(new ArrayList<>(), 500, "{\"error\":{}}");
    // when / then
    assertThatThrownBy(() -> dictation.transcribe(wav(1)))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
  }
}
