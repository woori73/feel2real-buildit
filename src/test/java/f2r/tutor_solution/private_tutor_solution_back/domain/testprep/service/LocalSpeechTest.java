package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

class LocalSpeechTest {
  @Test
  @DisplayName("남은 메모리에 맞는 모델을 고르고, 모자라면 서버를 지키려고 그만둔다")
  void choosesByMemory() {
    // given / when / then
    assertThat(LocalSpeech.choose(3000)).isEqualTo(LocalSpeech.GOOD);
    assertThat(LocalSpeech.choose(800)).isEqualTo(LocalSpeech.LIGHT);
    assertThatThrownBy(() -> LocalSpeech.choose(300)).hasMessage("listen_low_memory");
  }

  @Test
  @DisplayName("소리 대신 적힌 표시는 빼고 말만 남긴다")
  void cleansMarks() {
    // given / when / then
    assertThat(LocalSpeech.clean(" [BLANK_AUDIO] (soft music)  I  think so. ♪")).isEqualTo("I think so.");
  }

  @Test
  @DisplayName("내려받은 모델의 지문이 맞을 때만 쓰고, 다르면 파일을 남기지 않는다")
  void checksTheModel(@TempDir Path dir) throws Exception {
    // given
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", x -> { x.sendResponseHeaders(200, 5); x.getResponseBody().write("hello".getBytes()); x.close(); });
    server.start();
    var speech = new LocalSpeech(dir, "http://127.0.0.1:" + server.getAddress().getPort() + "/");
    try {
      // when
      Path ok = speech.ready(new LocalSpeech.Model("a.bin", "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", 1));
      // then
      assertThat(ok).hasContent("hello");
      assertThatThrownBy(() -> speech.ready(new LocalSpeech.Model("b.bin", "00", 1))).hasMessage("listen_model_changed");
      try (var files = Files.list(dir)) { assertThat(files).containsExactly(ok); }
    } finally {
      server.stop(0);
    }
  }

  @Test
  @DisplayName("소리가 없으면 모델을 부르지 않고, WAV가 아니면 실패로 본다")
  void silenceAndOtherFormats(@TempDir Path dir) throws Exception {
    // given
    byte[] silent = ToeflGraderTest.wav();
    java.util.Arrays.fill(silent, 44, silent.length, (byte) 0);
    byte[] mp4 = new byte[64];
    System.arraycopy("ftypM4A ".getBytes(), 0, mp4, 4, 8);
    var speech = new LocalSpeech(dir, "http://127.0.0.1:1/");
    // when / then
    assertThat(speech.transcribe(RecordedSpeech.parse(ToeflGraderTest.url(silent, "audio/wav")))).isEmpty();
    assertThatThrownBy(() -> speech.transcribe(RecordedSpeech.parse(ToeflGraderTest.url(mp4, "audio/mp4")))).hasMessage("listen_not_wav");
  }

  /** 실제 모델로 듣는다. F2R_SPEECH_DIR(모델 폴더)과 F2R_SPEECH_WAV가 있을 때만 돈다. */
  @Test
  @EnabledIfEnvironmentVariable(named = "F2R_SPEECH_DIR", matches = ".+")
  @DisplayName("별도 프로그램으로 실제 녹음을 받아쓰고 임시 파일을 남기지 않는다")
  void hearsForReal() throws Exception {
    // given
    byte[] wav = Files.readAllBytes(Path.of(System.getenv("F2R_SPEECH_WAV")));
    // when
    String heard = new LocalSpeech(System.getenv("F2R_SPEECH_DIR")).transcribe(new RecordedSpeech(wav, "audio/wav"));
    // then
    System.out.println("HEARD " + heard);
    assertThat(heard).isNotBlank();
    try (var left = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
      assertThat(left.filter(p -> p.getFileName().toString().startsWith("f2r-listen-"))).isEmpty();
    }
  }
}
