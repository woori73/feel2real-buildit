package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiVoiceTts;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class AdReelVideoTest {
  /** 목소리가 꺼진 서버. */
  private static final AdReelVoice QUIET = new AdReelVoice(org.mockito.Mockito.mock(CodiVoiceTts.class));

  @Test
  void givenScene_whenStill_thenHalfSizePortraitPicture() throws Exception {
    // given / when
    var picture = ImageIO.read(new ByteArrayInputStream(AdReelVideo.still(AdReelPainterTest.sample("BLUE"), 0)));
    // then
    assertThat(picture.getWidth()).isEqualTo(540);
    assertThat(picture.getHeight()).isEqualTo(960);
  }

  @Test
  void givenMissingOrFailingTool_whenMade_thenIoFailure() {
    // given / when / then
    assertThatThrownBy(() -> new AdReelVideo("/no/such/ffmpeg", QUIET).make(AdReelPainterTest.sample("BLUE"))).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> new AdReelVideo("false", QUIET).make(AdReelPainterTest.sample("BLUE"))).isInstanceOf(IOException.class);
  }
}
