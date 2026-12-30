package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Scene;
import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Voice;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiVoiceTts;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;

class AdReelVoiceTest {
  private static final AudioFormat FORMAT = new AudioFormat(1000, 16, 1, true, false);
  private final CodiVoiceTts tts = mock(CodiVoiceTts.class);

  private static AdReelSpec spec(Voice voice, String... say) {
    var s = AdReelPainterTest.sample("BLUE");
    var scenes = new java.util.ArrayList<Scene>();
    for (int i = 0; i < say.length; i++) {
      Scene c = s.scenes().get(i);
      scenes.add(new Scene(c.kind(), c.big(), c.items(), c.sub(), say[i]));
    }
    return AdReelSpec.checked(new AdReelSpec(s.academy(), s.theme(), scenes, s.legal(), s.caption(), voice, AdReelSpec.Music.NONE));
  }

  /** 1초마다 값이 1, 2, 3…인 소리. */
  private static byte[] wav(int seconds) throws Exception {
    byte[] pcm = new byte[seconds * 2000];
    for (int i = 0; i < pcm.length; i += 2) pcm[i] = (byte) (i / 2000 + 1);
    var out = new ByteArrayOutputStream();
    AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2), AudioFileFormat.Type.WAVE, out);
    return out.toByteArray();
  }

  @Test
  void givenSpokenLines_whenPlaced_thenEachStartsWithItsSceneAndEmptySceneIsQuiet() throws Exception {
    // given 두 번째 장면은 읽지 않는다
    when(tts.free()).thenReturn(true);
    when(tts.tell(any(), eq(true))).thenReturn(new CodiVoiceTts.Track(wav(8), new double[] {0, 2, 4, 6}, new double[] {1.9, 1.9, 1.9, 1.9}));
    // when
    var sound = new AdReelVoice(tts).of(spec(Voice.MALE, "하나", "", "둘", "셋", "넷"));
    // then
    verify(tts).tell(List.of("하나", "둘", "셋", "넷"), true);
    byte[] all;
    try (var in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(sound.wav()))) {
      all = in.readAllBytes();
    }
    assertThat(all).hasSize(60_000);
    double[] begin = new double[5];
    for (int i = 1; i < 5; i++) begin[i] = begin[i - 1] + sound.seconds()[i - 1];
    assertThat(all[(int) (0.2 * 1000) * 2]).isZero();
    assertThat(all[(int) (1.0 * 1000) * 2]).isEqualTo((byte) 1);
    assertThat(all[(int) ((begin[1] + 1) * 1000) * 2]).isZero();
    assertThat(all[(int) ((begin[2] + 1) * 1000) * 2]).isEqualTo((byte) 3);
    assertThat(all[(int) ((begin[4] + 1) * 1000) * 2]).isEqualTo((byte) 7);
  }

  @Test
  void givenNoVoiceOrServerOff_whenAsked_thenSilentAndNothingRead() throws Exception {
    // given
    when(tts.free()).thenReturn(false);
    var voice = new AdReelVoice(tts);
    // when / then
    assertThat(voice.of(spec(Voice.FEMALE, "하나", "둘", "셋", "넷", "다섯")).wav()).isNull();
    when(tts.free()).thenReturn(true);
    assertThat(voice.of(spec(Voice.NONE, "하나", "둘", "셋", "넷", "다섯")).wav()).isNull();
    verify(tts, never()).tell(any(), anyBoolean());
  }

  @Test
  void givenLongLine_whenTimed_thenThatSceneGrowsAndTotalStaysThirty() {
    // given
    var s = spec(Voice.FEMALE, "하나", "둘", "셋", "넷", "다섯");
    // when
    double[] out = s.seconds(new double[] {8, 2, 3, 2, 3});
    // then
    assertThat(Arrays.stream(out).sum()).isCloseTo(30, within(1e-9));
    assertThat(out[0]).isGreaterThanOrEqualTo(8.74);
    assertThat(out[2]).isGreaterThanOrEqualTo(3.74);
    assertThatThrownBy(() -> s.seconds(new double[] {8, 8, 8, 8, 8})).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenVoice_whenLastScene_thenSaysItIsMadeByAi() {
    // given / when / then
    assertThat(spec(Voice.FEMALE, "하나", "", "", "", "").fine()).endsWith(" · AI 목소리");
    assertThat(spec(Voice.NONE, "하나", "", "", "", "").fine()).doesNotContain("AI");
    assertThat(spec(Voice.FEMALE, "", "", "", "", "").fine()).doesNotContain("AI");
    var s = spec(Voice.FEMALE, "하나", "", "", "", "");
    var played = new AdReelSpec(s.academy(), s.theme(), s.scenes(), "", s.caption(), Voice.FEMALE, AdReelSpec.Music.CALM);
    assertThat(played.fine()).isEqualTo("AI 목소리·음악");
    assertThat(played.silent().fine()).isEqualTo("AI 음악");
    assertThatThrownBy(() -> spec(Voice.FEMALE, "가".repeat(60), "가".repeat(60), "가".repeat(60), "가".repeat(60), "")).hasMessageContaining("30초를 넘어요");
  }
}
