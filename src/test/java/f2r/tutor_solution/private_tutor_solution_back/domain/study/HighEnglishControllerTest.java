package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ExtendedModelMap;

class HighEnglishControllerTest {
  private final HighEnglishController controller = new HighEnglishController();

  @Test
  @DisplayName("given 13강 견본 when 보는 화면을 그리면 then 영상, 첫 그림, 요약본과 변형문제 단추가 있다")
  void rendersSample() throws IOException {
    // given
    var model = new ExtendedModelMap();
    // when
    var page = ZeroMathControllerTest.render(controller.watch(model), model);
    // then
    assertThat(page.select("h1").text()).isEqualTo("수능특강 영어 13강 요약영상");
    assertThat(page.select("video").attr("src")).isEqualTo("/study/high/english/video.mp4");
    assertThat(new ClassPathResource("static" + page.select("video").attr("poster")).exists()).isTrue();
    assertThat(page.select(".dl a").eachAttr("href")).containsExactly("/study/high/english/summary.pdf", "/study/high#questions");
    assertThat(controller.video().getBody().contentLength()).isGreaterThan(1_000_000);
  }

  @Test
  @DisplayName("given 13강 견본 when 요약본을 받으면 then 한글 이름이 붙은 PDF가 나온다")
  void downloadsSummary() throws IOException {
    // given & when
    var file = controller.summary();
    // then
    assertThat(file.getBody().contentLength()).isGreaterThan(50_000);
    assertThat(file.getHeaders().getContentType()).hasToString("application/pdf");
    assertThat(file.getHeaders().getContentDisposition().getFilename()).isEqualTo("수능특강 영어 13강 요약본.pdf");
  }
}
