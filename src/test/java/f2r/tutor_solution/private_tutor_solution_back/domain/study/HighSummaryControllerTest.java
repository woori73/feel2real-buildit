package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;

class HighSummaryControllerTest {
  @TempDir Path folder;

  @Test
  @DisplayName("given 국어·수학 요약본 when 받으면 then 한글 이름이 붙은 PDF가 나온다")
  void downloadsSummary() throws Exception {
    // given
    var clips = new StudyClips(folder.toString());
    var controller = new HighSummaryController(clips);
    for (var file : HighSummaryController.FILES.entrySet()) {
      clips.save(file.getKey() + ".pdf", "%PDF-1".getBytes());
      // when
      var response = controller.summary(file.getKey());
      // then
      assertThat(response.getHeaders().getContentType()).hasToString("application/pdf");
      assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo(file.getValue().title() + " 요약본.pdf");
    }
  }

  @Test
  @DisplayName("given 국어·수학 견본 when 보는 화면을 그리면 then 회원만 여는 주소의 영상과 요약본이 있다")
  void rendersVideo() throws Exception {
    // given
    var clips = new StudyClips(folder.toString());
    var controller = new HighSummaryController(clips);
    for (var file : HighSummaryController.FILES.entrySet()) {
      var name = file.getKey();
      clips.save(name + ".mp4", new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p'});
      var model = new ExtendedModelMap();
      // when
      var page = ZeroMathControllerTest.render(controller.watch(name, model), model);
      // then
      assertThat(page.select("h1").text()).isEqualTo(file.getValue().title() + " 내신 영상");
      assertThat(page.select("video").attr("src")).isEqualTo("/wiki/high-summary/" + name + "/video.mp4");
      assertThat(new ClassPathResource("static" + page.select("video").attr("poster")).exists()).isTrue();
      assertThat(page.select(".dl a").eachAttr("href")).containsExactly("/wiki/high-summary/" + name + ".pdf");
      assertThat(controller.video(name).getBody().contentLength()).isEqualTo(8);
    }
  }

  @Test
  @DisplayName("given 목록에 없는 이름 when 열거나 받으면 then 404")
  void rejectsUnknownName() {
    // given
    var controller = new HighSummaryController(new StudyClips(folder.toString()));
    // when & then
    assertThatThrownBy(() -> controller.summary("high-english-13-4")).isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("404");
    assertThatThrownBy(() -> controller.video("high-english-13-4")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.watch("high-english-13-4", new ExtendedModelMap())).isInstanceOf(ResponseStatusException.class);
  }
}
