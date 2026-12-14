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
  private final SupertonicTts male = mock(SupertonicTts.class);

  private CodiVoiceTts tts(boolean enabled, String key) {
    return new CodiVoiceTts(enabled, true, key, "voice-1", "model-1", "[cheerfully]", 1.2, 0.5, 0.8, "https://tts.example", transport, male);
  }

  @Test
  void given_스위치_꺼짐_when_읽기_then_데모_비활성_예외_외부호출_없음() throws Exception {
    // given
    CodiVoiceTts off = tts(false, "test-key");
    // when / then
    assertThatThrownBy(() -> off.speak("안녕하세요", "female")).isInstanceOf(DemoFeatureDisabledException.class);
    verify(transport, never()).post(any(), anyString(), anyString());
  }

  @Test
  void given_스위치_켜짐_키_없음_when_읽기_then_데모_비활성_예외() {
    // given
    CodiVoiceTts noKey = tts(true, " ");
    // when / then
    assertThatThrownBy(() -> noKey.speak("안녕하세요", "female")).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  void given_정상_응답_when_읽기_then_mp3_반환_목소리_모델_키_전달() throws Exception {
    // given
    byte[] mp3 = {1, 2, 3};
    when(transport.post(any(), eq("test-key"), anyString())).thenReturn(new CodiVoiceTts.Reply(200, mp3));
    // when
    byte[] result = tts(true, "test-key").speak("**민수** 3시에 왔어요", "female");
    // then
    ArgumentCaptor<URI> uri = ArgumentCaptor.forClass(URI.class);
    ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
    verify(transport).post(uri.capture(), eq("test-key"), body.capture());
    assertThat(result).isEqualTo(mp3);
    assertThat(uri.getValue().toString()).startsWith("https://tts.example/v1/text-to-speech/voice-1?");
    assertThat(body.getValue()).contains("\"model_id\":\"model-1\"").contains("[cheerfully] 민수 3시에 왔어요").contains("\"speed\":1.2").contains("\"stability\":0.5").contains("\"similarity_boost\":0.8").doesNotContain("**");
  }

  @Test
  void given_빈글_또는_너무_긴글_when_읽기_then_400() {
    // given
    CodiVoiceTts on = tts(true, "test-key");
    String tooLong = "가".repeat(CodiVoiceTts.MAX_TEXT + 1);
    // when / then
    assertThatThrownBy(() -> on.speak("  ", "female")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    assertThatThrownBy(() -> on.speak(tooLong, "female")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
  }

  @Test
  void given_남성_목소리_when_읽기_then_Supertonic_사용_ElevenLabs_호출_없음() throws Exception {
    // given
    when(male.speak("안녕하세요", "M1")).thenReturn(new byte[] {9});
    // when
    byte[] result = tts(false, "").speak("안녕하세요", "male");
    // then
    assertThat(result).containsExactly(9);
    verify(transport, never()).post(any(), anyString(), anyString());
  }

  @Test
  void given_모르는_목소리_when_읽기_then_400() {
    // given
    CodiVoiceTts on = tts(true, "test-key");
    // when / then
    assertThatThrownBy(() -> on.speak("안녕", "robot")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
  }

  @Test
  void given_목소리_생략_when_읽기_then_여성_ElevenLabs() throws Exception {
    // given
    when(transport.post(any(), anyString(), anyString())).thenReturn(new CodiVoiceTts.Reply(200, new byte[] {1}));
    // when
    tts(true, "test-key").speak("안녕", null);
    // then
    verify(transport).post(any(), eq("test-key"), anyString());
    verify(male, never()).speak(anyString(), anyString());
  }

  @Test
  void given_외부_오류_응답_when_읽기_then_502() throws Exception {
    // given
    when(transport.post(any(), anyString(), anyString())).thenReturn(new CodiVoiceTts.Reply(401, new byte[0]));
    // when / then
    assertThatThrownBy(() -> tts(true, "test-key").speak("안녕", "female")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("502");
  }

  @Test
  void given_연결_실패_when_읽기_then_502() throws Exception {
    // given
    when(transport.post(any(), anyString(), anyString())).thenThrow(new IOException("down"));
    // when / then
    assertThatThrownBy(() -> tts(true, "test-key").speak("안녕", "female")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("502");
  }

  @Test
  void given_시연_모드_꺼짐_when_여성_읽기_then_Supertonic_F1_ElevenLabs_호출_없음() throws Exception {
    // given
    CodiVoiceTts normal = new CodiVoiceTts(true, false, "test-key", "voice-1", "model-1", "[cheerfully]", 1.2, 0.5, 0.8,
        "https://tts.example", transport, male);
    when(male.speak("안녕하세요", "F1")).thenReturn(new byte[] {5});
    // when
    byte[] result = normal.speak("안녕하세요", null);
    // then
    assertThat(result).containsExactly(5);
    verify(transport, never()).post(any(), anyString(), anyString());
  }
}
