package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("TextbookKeys — 교재 답안지로 채점")
class TextbookKeysTest {
  static final JsonMapper JSON = JsonMapper.builder().build();

  private static JsonNode items(String json) {
    return JSON.readTree(json);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "③|3|오답|정답", // 고르는 문제는 AI 판정보다 서버 대조가 먼저다
      "③|4번|정답|오답",
      "①, ③|3,1|오답|정답",
      "①③|1|정답|오답",
      "b|B|오답|정답",
      "O|X|정답|오답",
      "1,3|13|오답|확인 필요", // 두 자리로 붙여 읽은 답은 틀렸다고 하지 않는다
      "③|잘 안 보임|오답|확인 필요",
      "②, ⑤|2,5|오답|정답",
      "②, ⑤|25|정답|정답",
      "b, d|d b|오답|정답",
      "②|b|오답|확인 필요", // 번호로 묻는데 기호로 쓴 답
      "T|O|오답|정답", // 맞음·틀림 표시는 T·O, F·X를 같게 본다
      "X|F|오답|정답",
      "O|0|오답|정답",
      "(1) F (2) T|(1) T (2) F|오답|오답", // 짝이 있는 답은 묶음으로 보지 않는다
      "(1) F (2) T|F T|정답|정답",
      "a. T b. T c. F|a. T b. T c. F|오답|정답",
      "'T, F, T'|'F, T, F'|오답|오답",
      "'b, A'|'a, B'|오답|오답",
      "'b, A'|'b, A'|오답|정답",
      "d–a–e–c–b|daecb|정답|정답",
      "a|the|오답|오답",
      "⑤ 또는 ③ (문제를 보고 확정)|5|정답|정답", // 책의 정답이 서로 다른 문항은 서버가 가리지 않는다
      "⑤ 또는 ③ (문제를 보고 확정)|5|확인 필요|확인 필요",
      "③|3|확인 필요|확인 필요",
      "③|''|오답|오답", // 비워 둔 문제
      "③|''|정답|확인 필요",
      "He doesn’t like it.|he doesn't  like it|오답|정답",
      "went|goed|오답|오답",
      "is not|isn't|정답|정답",
      "went|gone|''|확인 필요"
  })
  void givenStoredAnswer_whenCompared_thenChoiceIsServerSideAndWrittenFollowsVerdict(String answer, String student, String said, String expected) {
    // given / when
    String verdict = TextbookKeys.verdict(answer, student, said);

    // then
    assertThat(verdict).isEqualTo(expected);
  }

  @Test
  void givenUnreadAndUnknownNumbers_whenGrading_thenTheyLeaveTheTotalAndMissingNumbersAreReported() {
    // given
    var answers = new LinkedHashMap<>(Map.of("A-1", "③"));
    answers.put("A-2", "①");
    answers.put("B-1", "went");
    answers.put("B-2", "gone");

    // when
    var graded = TextbookKeys.grade(answers, items("""
        [{"no":"a-1","studentAnswer":"3","verdict":"정답"},
         {"no":"A-2","studentAnswer":"2","verdict":"오답","topic":"시제","reason":"과거형 혼동"},
         {"no":"B-1","studentAnswer":"","verdict":"확인 필요"},
         {"no":"C-9","studentAnswer":"1","verdict":"오답"}]"""));

    // then
    assertThat(graded.total()).isEqualTo(2);
    assertThat(graded.correct()).isEqualTo(1);
    assertThat(graded.wrong()).singleElement().satisfies(row -> {
      assertThat(row).containsEntry("no", "A-2").containsEntry("topic", "시제");
      assertThat(row.get("reason")).isEqualTo("학생 답 2 · 정답 ① · 과거형 혼동");
    });
    assertThat(graded.needsCheck()).extracting(row -> row.get("no")).containsExactly("B-1", "C-9");
    assertThat(graded.notInPhoto()).containsExactly("B-2");
  }

  @Test
  void givenSameNumbersInOtherOrder_whenGrading_thenItemsKeyIsTheSameButOtherPageDiffers() {
    // given
    var answers = Map.of("1", "①", "2", "②", "3", "③");

    // when
    var first = TextbookKeys.grade(answers, items("[{\"no\":\"1\",\"studentAnswer\":\"1\"},{\"no\":\"2\",\"studentAnswer\":\"2\"}]"));
    var reread = TextbookKeys.grade(answers, items("[{\"no\":\"2\",\"studentAnswer\":\"\",\"verdict\":\"확인 필요\"},{\"no\":\"1\",\"studentAnswer\":\"1\"}]"));
    var other = TextbookKeys.grade(answers, items("[{\"no\":\"3\",\"studentAnswer\":\"3\"}]"));

    // then
    assertThat(reread.itemsKey()).isEqualTo(first.itemsKey());
    assertThat(other.itemsKey()).isNotEqualTo(first.itemsKey());
  }

  @Test
  void givenRepeatedNumber_whenGrading_thenRefusedInsteadOfGuessing() {
    // given
    var twice = items("[{\"no\":\"1\",\"studentAnswer\":\"1\"},{\"no\":\" 1 \",\"studentAnswer\":\"2\"}]");

    // when / then
    assertThatThrownBy(() -> TextbookKeys.grade(Map.of("1", "①"), twice)).hasMessageContaining("같은 번호가 두 번");
  }

  @Test
  void givenTitles_whenNormalized_thenSpacingIsIgnoredButHyphenKeepsUnitsApart() {
    // given / when / then
    assertThat(TextbookKeys.normal("Grammar Map  Starter B")).isEqualTo(TextbookKeys.normal("grammar map starter b"));
    assertThat(TextbookKeys.normal("Unit 1-1")).isNotEqualTo(TextbookKeys.normal("Unit 11"));
  }
}
