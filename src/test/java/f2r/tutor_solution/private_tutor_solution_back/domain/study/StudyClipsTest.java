package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;

class StudyClipsTest {
  @TempDir Path folder;

  @Test
  @DisplayName("given 같은 이름의 요약본 when 두 번 넣으면 then 새 파일만 남는다")
  void replaces() throws Exception {
    // given
    var clips = new StudyClips(folder.resolve("new").toString());
    clips.save("a-1.pdf", "%PDF-old".getBytes());
    // when
    clips.save("a-1.pdf", "%PDF-new!".getBytes());
    // then
    assertThat(clips.has("a-1.pdf")).isTrue();
    assertThat(clips.has("a-2.pdf")).isFalse();
    assertThat(clips.get("a-1.pdf").getContentAsByteArray()).isEqualTo("%PDF-new!".getBytes());
    try (var files = Files.list(folder.resolve("new"))) {
      assertThat(files).hasSize(1);
    }
  }

  @Test
  @DisplayName("given 이름이나 내용이 맞지 않는 파일 when 넣거나 찾으면 then 거절한다")
  void refuses() {
    // given
    var clips = new StudyClips(folder.toString());
    byte[] pdf = "%PDF-1".getBytes();
    // when & then
    for (String name : new String[] {"../a.pdf", "a.html", "A.pdf", "a.mp4"}) {
      assertThatThrownBy(() -> clips.save(name, pdf)).as(name).isInstanceOf(ResponseStatusException.class);
    }
    assertThatThrownBy(() -> clips.get("../a.pdf")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> clips.get("none.pdf")).isInstanceOf(ResponseStatusException.class);
  }
}
