package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class HomepageWriterTest {
  static final List<String> PHOTOS = List.of(HomepageSpecTest.T1, HomepageSpecTest.T2, HomepageSpecTest.T3);

  static String answer(String lead) {
    return "```json\n{\"note\":\"다시 풀기를 앞에 세웠어요.\",\"page\":{\"look\":\"CALM\",\"color\":\"GREEN\",\"title\":\"그날 틀린 문제는 그날\",\"mark\":\"그날\",\"lead\":\"" + lead
        + "\",\"heroPhoto\":\"p2\",\"steps\":[{\"name\":\"풀기\",\"text\":\"\",\"photo\":\"p2\"},{\"name\":\"다시\",\"text\":\"\",\"photo\":\"p9\"}],\"teacherPhoto\":\"p1\",\"address\":\"gyeonbon\"}}\n```";
  }

  @Test
  void givenAnswer_whenRead_thenPhotosAreUsedOnceAndTheRestGoToTheGallery() {
    // given / when
    var w = HomepageWriter.read(answer("한 반 4명"), "한 반 4명", null, PHOTOS);
    // then
    assertThat(w.note()).isEqualTo("다시 풀기를 앞에 세웠어요.");
    assertThat(w.spec().heroPhoto()).isEqualTo(HomepageSpecTest.T2);
    assertThat(w.spec().steps()).extracting(HomepageSpec.Step::photo).containsOnly("");
    assertThat(w.spec().teacherPhoto()).isEqualTo(HomepageSpecTest.T1);
    assertThat(w.spec().gallery()).containsExactly(HomepageSpecTest.T3);
    assertThat(w.spec().address()).isEqualTo("gyeonbon");
  }

  @Test
  void givenNumberTheOwnerNeverSaid_whenRead_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> HomepageWriter.read(answer("15년 경력"), "한 반 4명, 전화 02-1515-0000", null, PHOTOS)).hasMessageContaining("15");
    assertThat(HomepageWriter.invented("월 280,000원", "월 280000원")).isNull();
    assertThat(HomepageWriter.invented("한 반 4명", "소수 정예")).isNull();
    assertThat(HomepageWriter.invented("등급 95% 향상", "95점")).isNull();
  }

  @Test
  void givenBrokenAnswer_whenRead_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> HomepageWriter.read("못 하겠습니다", "", null, List.of())).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> HomepageWriter.read("{\"note\":\"x\"}", "", null, List.of())).isInstanceOf(IllegalArgumentException.class);
  }
}
