package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class AdReelVideoTest {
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
    assertThatThrownBy(() -> new AdReelVideo("/no/such/ffmpeg").make(AdReelPainterTest.sample("BLUE"))).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> new AdReelVideo("false").make(AdReelPainterTest.sample("BLUE"))).isInstanceOf(IOException.class);
  }
}
