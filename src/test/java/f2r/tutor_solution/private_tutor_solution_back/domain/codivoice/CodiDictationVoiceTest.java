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
  void given_예전_앱_WAV_녹음_when_받아쓰기_then_모델과_힌트와_녹음을_보내고_글만_돌려준다() {
    // given
    var sent = new ArrayList<Sent>();
    CodiDictation dictation = dictation(sent, 200, "{\"text\":\" 퍼플렉시티와 연결이 되었다. \"}");
    // when
    String text = dictation.transcribe(wav(2), "audio/wav");
    // then
    assertThat(text).isEqualTo("퍼플렉시티와 연결이 되었다.");
    assertThat(sent).hasSize(1);
    assertThat(sent.getFirst().apiKey()).isEqualTo("sk-test");
    assertThat(sent.getFirst().contentType()).startsWith("multipart/form-data; boundary=");
    assertThat(sent.getFirst().body()).contains("name=\"model\"\r\n\r\ngpt-transcribe", "name=\"prompt\"",
        "filename=\"dictation.wav\"", "RIFF");
  }

  @Test
  void given_브라우저가_통째로_녹음한_긴_말_webm_when_받아쓰기_then_길이_상한_없이_webm_그대로_한_번_보낸다() {
    // given: 5분짜리 말 한 번(opus 약 4KB/초). 예전 3분 상한이면 잘렸다.
    var sent = new ArrayList<Sent>();
    CodiDictation dictation = dictation(sent, 200, "{\"text\":\"내일 오후 세 시 수업을 네 시로 옮기고 학부모님들께 안내 문자 보낼 준비해 줘\"}");
    byte[] webm = new byte[5 * 60 * 4000];
    webm[0] = 0x1a; webm[1] = 0x45; webm[2] = (byte) 0xdf; webm[3] = (byte) 0xa3;
    // when
    String text = dictation.transcribe(webm, "audio/webm;codecs=opus");
    // then
    assertThat(text).isEqualTo("내일 오후 세 시 수업을 네 시로 옮기고 학부모님들께 안내 문자 보낼 준비해 줘");
    assertThat(sent).hasSize(1);
    assertThat(sent.getFirst().body()).contains("filename=\"dictation.webm\"", "Content-Type: audio/webm\r\n");
  }

  @Test
  void given_녹음_형식별_when_파일_이름_then_OpenAI가_아는_확장자() {
    // given / when / then
    assertThat(CodiDictation.fileName("audio/mp4")).isEqualTo("dictation.mp4");
    assertThat(CodiDictation.fileName("audio/ogg;codecs=opus")).isEqualTo("dictation.ogg");
    assertThat(CodiDictation.fileName("audio/wav")).isEqualTo("dictation.wav");
  }

  @Test
  void given_25MB_넘는_녹음_또는_빈_녹음_또는_모르는_형식_when_받아쓰기_then_보내지_않고_거절() {
    // given
    var sent = new ArrayList<Sent>();
    CodiDictation dictation = dictation(sent, 200, "{\"text\":\"x\"}");
    // when / then
    assertThatThrownBy(() -> dictation.transcribe(new byte[CodiDictation.MAX_BYTES + 1], "audio/webm"))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
    assertThatThrownBy(() -> dictation.transcribe(new byte[0], "audio/webm"))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(() -> dictation.transcribe(new byte[10], "video/quicktime"))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
    assertThat(sent).isEmpty();
  }

  @Test
  void given_스위치_꺼짐_또는_열쇠_없음_when_다듬기_then_503_안내() {
    // given
    var off = new CodiDictation(false, "gpt-transcribe", "", ENDPOINT, () -> "sk-test", (u, k, t, b) -> null);
    var noKey = new CodiDictation(true, "gpt-transcribe", "", ENDPOINT, () -> null, (u, k, t, b) -> null);
    // when / then
    assertThatThrownBy(() -> off.transcribe(wav(1), "audio/wav")).isInstanceOf(DemoFeatureDisabledException.class);
    assertThatThrownBy(() -> noKey.transcribe(wav(1), "audio/wav")).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  void given_모델_서버_오류_when_다듬기_then_502() {
    // given
    CodiDictation dictation = dictation(new ArrayList<>(), 500, "{\"error\":{}}");
    // when / then
    assertThatThrownBy(() -> dictation.transcribe(wav(1), "audio/wav"))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
  }

  @Test
  void given_설정_모델이_거절될_때_when_받아쓰기_then_알려진_모델로_다시_시도해_글을_돌려준다() {
    // given: 첫 모델은 400, 다음 모델은 성공
    var sent = new ArrayList<Sent>();
    var dictation = new CodiDictation(true, "gpt-transcribe", "", ENDPOINT, () -> "sk-test", (uri, key, type, body) -> {
      sent.add(new Sent(key, type, new String(body, StandardCharsets.ISO_8859_1)));
      return sent.size() == 1 ? new CodiDictation.Reply(400, "{\"error\":{}}") : new CodiDictation.Reply(200, "{\"text\":\"안녕\"}");
    });
    // when
    String text = dictation.transcribe(wav(1), "audio/wav");
    // then
    assertThat(text).isEqualTo("안녕");
    assertThat(sent).hasSize(2);
    assertThat(sent.get(1).body()).contains("gpt-4o-transcribe");
  }

  @Test
  void given_열쇠가_받아쓰기_모델을_못_쓸_때_403_when_받아쓰기_then_whisper_1로_다시_시도해_글을_돌려준다() {
    // given: 서버 기록(12/14) 그대로 gpt-4o-transcribe는 403, whisper-1은 성공
    var sent = new ArrayList<Sent>();
    var dictation = new CodiDictation(true, "gpt-4o-transcribe", "", ENDPOINT, () -> "sk-test", (uri, key, type, body) -> {
      sent.add(new Sent(key, type, new String(body, StandardCharsets.ISO_8859_1)));
      return sent.size() == 1
          ? new CodiDictation.Reply(403, "{\"error\":{\"code\":\"model_not_found\"}}")
          : new CodiDictation.Reply(200, "{\"text\":\"출석 확인해 줘\"}");
    });
    // when
    String text = dictation.transcribe(wav(1), "audio/wav");
    // then
    assertThat(text).isEqualTo("출석 확인해 줘");
    assertThat(sent).hasSize(2);
    assertThat(sent.get(1).body()).contains("whisper-1");
  }

  @Test
  void given_OpenAI_오류_응답_when_기록용_코드_then_짧은_코드만_남긴다() {
    // given
    String withCode = "{\"error\":{\"message\":\"긴 설명\",\"code\":\"model_not_found\"}}";
    String withType = "{\"error\":{\"type\":\"invalid_request_error\"}}";
    // when
    String a = CodiDictation.errorCode(withCode);
    String b = CodiDictation.errorCode(withType);
    String c = CodiDictation.errorCode(null);
    String d = CodiDictation.errorCode("<html>");
    // then
    assertThat(a).isEqualTo("model_not_found");
    assertThat(b).isEqualTo("invalid_request_error");
    assertThat(c).isEqualTo("none");
    assertThat(d).isEqualTo("unparsed");
  }

  @Test
  void given_설정_모델_when_시도_목록_then_설정값이_먼저이고_중복이_없다() {
    // given
    String configured = "whisper-1";
    // when
    List<String> models = CodiDictation.models(configured);
    // then
    assertThat(models).containsExactly("whisper-1", "gpt-4o-transcribe");
  }

  @Test
  void given_여러_형식_when_기록용_형식_then_짧은_이름만_남긴다() {
    // given / when / then
    assertThat(CodiDictation.traceType("audio/webm;codecs=opus")).isEqualTo("audio/webm");
    assertThat(CodiDictation.traceType(null)).isEqualTo("none");
    assertThat(CodiDictation.traceType("audio/webm 이상한 값 <script>")).isEqualTo("other");
  }

  @Test
  void given_코디용어와_비서이름_when_낱말목록을_만들면_then_용어먼저_같은말은_한번만() {
    // given
    List<String> names = List.of("Claude", "코디", " ", "Perplexity");

    // when
    List<String> words = CodiDictation.vocabulary(names);

    // then
    assertThat(words).startsWith("코디", "비서방").contains("Claude", "Perplexity").doesNotHaveDuplicates();
    assertThat(words).doesNotContain(" ");
  }

  @Test
  void given_열쇠_유무와_꺼짐_when_사용가능_여부를_보면_then_켜져있고_열쇠가_있을때만_true() {
    // given
    CodiDictation ready = dictation(new ArrayList<>(), 200, "{}");
    CodiDictation noKey = new CodiDictation(true, "gpt-transcribe", "p", ENDPOINT, () -> null, (u, k, t, b) -> null);
    CodiDictation off = new CodiDictation(false, "gpt-transcribe", "p", ENDPOINT, () -> "sk-test", (u, k, t, b) -> null);

    // when / then
    assertThat(ready.available()).isTrue();
    assertThat(ready.model()).isEqualTo("gpt-transcribe");
    assertThat(noKey.available()).isFalse();
    assertThat(off.available()).isFalse();
  }
}
