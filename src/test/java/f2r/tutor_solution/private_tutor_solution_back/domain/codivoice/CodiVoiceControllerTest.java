package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiVoiceControllerTest {

  @Test
  void given_RIFF_머리_when_형식_판별_then_wav() {
    // given
    byte[] wav = {'R', 'I', 'F', 'F', 0, 0};
    // when
    String type = CodiVoiceController.audioType(wav);
    // then
    assertThat(type).isEqualTo("audio/wav");
  }

  @Test
  void given_mp3_또는_짧은_자료_when_형식_판별_then_mpeg() {
    // given
    byte[] mp3 = {'I', 'D', '3', 4, 0};
    byte[] tiny = {'R', 'I'};
    // when / then
    assertThat(CodiVoiceController.audioType(mp3)).isEqualTo("audio/mpeg");
    assertThat(CodiVoiceController.audioType(tiny)).isEqualTo("audio/mpeg");
    assertThat(CodiVoiceController.audioType(null)).isEqualTo("audio/mpeg");
  }
}
