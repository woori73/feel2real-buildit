package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
      assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo(file.getValue() + ".pdf");
    }
  }

  @Test
  @DisplayName("given 목록에 없는 이름 when 받으면 then 404")
  void rejectsUnknownName() {
    // given
    var controller = new HighSummaryController(new StudyClips(folder.toString()));
    // when & then
    assertThatThrownBy(() -> controller.summary("high-english-13-4")).isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("404");
  }
}
