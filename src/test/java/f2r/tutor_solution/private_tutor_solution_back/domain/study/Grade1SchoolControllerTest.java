package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;

class Grade1SchoolControllerTest {
  @TempDir Path folder;
  StudyClips clips;
  Grade1SchoolController controller;

  @BeforeEach
  void setUp() {
    clips = new StudyClips(folder.toString());
    controller = new Grade1SchoolController(clips);
  }

  @Test
  @DisplayName("given 경향과 부록 2호만 올라온 서버 when 목록을 그리면 then 올라온 자료만 링크로 나온다")
  void listsOnlyUploadedFiles() throws Exception {
    // given
    clips.save("grade1-trend.pdf", "%PDF-1".getBytes());
    clips.save("grade1-supplement-2.pdf", "%PDF-1".getBytes());
    clips.save("grade1-hyundai-math.mp4", new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p'});
    var model = new ExtendedModelMap();
    // when
    var page = ZeroMathControllerTest.render(controller.list(model), model);
    // then
    assertThat(page.select(".hm a").eachAttr("href")).containsExactly("/study/high/grade1/trend.pdf",
        "/study/high/grade1/supplement-2.pdf", "/study/high/grade1/hyundai-math/video");
    assertThat(page.select("#books b").eachText()).containsExactly("별책 부록 2호 숙명여고·경기여고");
    assertThat(page.select(".sbj dt").eachText()).containsExactly("국어", "영어", "수학", "통합사회", "통합과학");
  }

  @Test
  @DisplayName("given 올라온 파일이 없는 서버 when 목록을 그리면 then 빈 칸 없이 경향 설명만 나온다")
  void hidesEmptySections() throws Exception {
    // given
    var model = new ExtendedModelMap();
    // when
    var page = ZeroMathControllerTest.render(controller.list(model), model);
    // then
    assertThat(page.select("#books, #videos, .hm")).isEmpty();
    assertThat(page.select("#trend h2").text()).isEqualTo("2026년 고1 시험은 이렇게 나왔습니다");
  }

  @Test
  @DisplayName("given 올라온 부록과 영상 when 열면 then 한글 이름의 PDF와 보는 화면이 나온다")
  void opensFiles() throws Exception {
    // given
    clips.save("grade1-supplement-1.pdf", "%PDF-1".getBytes());
    clips.save("grade1-hyundai-korean.mp4", new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p'});
    var model = new ExtendedModelMap();
    // when
    var pdf = controller.pdf("supplement-1");
    var watch = ZeroMathControllerTest.render(controller.watch("hyundai-korean", model), model);
    // then
    assertThat(pdf.getHeaders().getContentType()).hasToString("application/pdf");
    assertThat(pdf.getHeaders().getContentDisposition().getFilename()).isEqualTo("예비 고1 별책 부록 1호 압구정고·현대고.pdf");
    assertThat(watch.select("video").attr("src")).isEqualTo("/study/high/grade1/hyundai-korean/video.mp4");
    assertThat(controller.video("hyundai-korean").getBody().contentLength()).isEqualTo(8);
  }

  @Test
  @DisplayName("given 회원만 보는 다른 파일이나 올라오지 않은 호 when 공개 주소로 열면 then 404")
  void rejectsOtherFiles() throws Exception {
    // given
    clips.save("high-korean-wonga.pdf", "%PDF-1".getBytes());
    clips.save("grade1-extra.pdf", "%PDF-1".getBytes());
    // when & then
    for (String code : new String[] {"high-korean-wonga", "../high-korean-wonga", "extra", "supplement-3", "hyundai-math"}) {
      assertThatThrownBy(() -> controller.pdf(code)).as(code).isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    }
    assertThatThrownBy(() -> controller.watch("hyundai-math", new ExtendedModelMap())).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.video("trend")).isInstanceOf(ResponseStatusException.class);
  }
}
