package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.io.IOException;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class CodiVoiceTtsTest {
  private final CodiVoiceTts.Transport transport = mock(CodiVoiceTts.Transport.class);

  private CodiVoiceTts tts(boolean enabled, String key) {
    return new CodiVoiceTts(enabled, key, "voice-1", "model-1", "https://tts.example", transport);
  }

  @Test
  void given_스위치_꺼짐_when_읽기_then_데모_비활성_예외_외부호출_없음() throws Exception {
    // given
    CodiVoiceTts off = tts(false, "test-key");
    // when / then
    assertThatThrownBy(() -> off.speak("안녕하세요")).isInstanceOf(DemoFeatureDisabledException.class);
    verify(transport, never()).post(any(), anyString(), anyString());
  }

  @Test
  void given_스위치_켜짐_키_없음_when_읽기_then_데모_비활성_예외() {
    // given
    CodiVoiceTts noKey = tts(true, " ");
    // when / then
    assertThatThrownBy(() -> noKey.speak("안녕하세요")).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  void given_정상_응답_when_읽기_then_mp3_반환_목소리_모델_키_전달() throws Exception {
    // given
    byte[] mp3 = {1, 2, 3};
    when(transport.post(any(), eq("test-key"), anyString())).thenReturn(new CodiVoiceTts.Reply(200, mp3));
    // when
    byte[] result = tts(true, "test-key").speak("**민수** 3시에 왔어요");
    // then
    ArgumentCaptor<URI> uri = ArgumentCaptor.forClass(URI.class);
    ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
    verify(transport).post(uri.capture(), eq("test-key"), body.capture());
    assertThat(result).isEqualTo(mp3);
    assertThat(uri.getValue().toString()).startsWith("https://tts.example/v1/text-to-speech/voice-1?");
    assertThat(body.getValue()).contains("\"model_id\":\"model-1\"").contains("민수 3시에 왔어요").doesNotContain("**");
  }

  @Test
  void given_빈글_또는_너무_긴글_when_읽기_then_400() {
    // given
    CodiVoiceTts on = tts(true, "test-key");
    String tooLong = "가".repeat(CodiVoiceTts.MAX_TEXT + 1);
    // when / then
    assertThatThrownBy(() -> on.speak("  ")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    assertThatThrownBy(() -> on.speak(tooLong)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
  }

  @Test
  void given_외부_오류_응답_when_읽기_then_502() throws Exception {
    // given
    when(transport.post(any(), anyString(), anyString())).thenReturn(new CodiVoiceTts.Reply(401, new byte[0]));
    // when / then
    assertThatThrownBy(() -> tts(true, "test-key").speak("안녕")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("502");
  }

  @Test
  void given_연결_실패_when_읽기_then_502() throws Exception {
    // given
    when(transport.post(any(), anyString(), anyString())).thenThrow(new IOException("down"));
    // when / then
    assertThatThrownBy(() -> tts(true, "test-key").speak("안녕")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("502");
  }
}
