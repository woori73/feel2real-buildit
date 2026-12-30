package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ExtendedModelMap;

class HighEnglishControllerTest {
  @TempDir Path folder;
  private HighEnglishController controller;

  @BeforeEach
  void setUp() throws Exception {
    var clips = new StudyClips(folder.toString());
    clips.save(HighEnglishController.VIDEO, new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p'});
    clips.save(HighEnglishController.SUMMARY, "%PDF-1".getBytes());
    controller = new HighEnglishController(clips);
  }

  @Test
  @DisplayName("given 13강 4번 견본 when 보는 화면을 그리면 then 회원만 여는 주소의 영상과 요약본이 있다")
  void rendersSample() throws Exception {
    // given
    var model = new ExtendedModelMap();
    // when
    var page = ZeroMathControllerTest.render(controller.watch(model), model);
    // then
    assertThat(page.select("h1").text()).isEqualTo("수능특강 영어 13강 4번 내신 영상");
    assertThat(page.select("video").attr("src")).isEqualTo("/wiki/high-english/13-4/video.mp4");
    assertThat(new ClassPathResource("static" + page.select("video").attr("poster")).exists()).isTrue();
    assertThat(page.select(".dl a").eachAttr("href")).containsExactly("/wiki/high-english/13-4/summary.pdf", "/study/high#questions");
    assertThat(controller.video().getBody().contentLength()).isEqualTo(8);
  }

  @Test
  @DisplayName("given 13강 4번 견본 when 요약본을 받으면 then 한글 이름이 붙은 PDF가 나온다")
  void downloadsSummary() {
    // given & when
    var file = controller.summary();
    // then
    assertThat(file.getHeaders().getContentType()).hasToString("application/pdf");
    assertThat(file.getHeaders().getContentDisposition().getFilename()).isEqualTo("수능특강 영어 13강 4번 요약본.pdf");
  }

  @Test
  @DisplayName("given 앞서 알린 주소 when 열면 then 새 견본으로 간다")
  void movesOldAddress() {
    // given & when & then
    assertThat(controller.moved()).isEqualTo("redirect:/wiki/high-english/13-4");
  }
}
