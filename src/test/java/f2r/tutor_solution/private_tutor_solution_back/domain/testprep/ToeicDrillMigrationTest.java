package f2r.tutor_solution.private_tutor_solution_back.domain.testprep;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** V1303 토익 10문제 연습 원고의 모양을 지킨다. */
class ToeicDrillMigrationTest {

  private static final Pattern ROW = Pattern.compile(
      "'READING', 'TOEIC_P5', '((?:[^']|'')*)', NULL, 'NONE', '(\\[(?:[^']|'')*\\])', '([A-D])', 1, '((?:[^']|'')*)', (\\d+)\\)");

  @Test
  @DisplayName("given V1303 원고 when 읽으면 then 11세트 110문항이고 정답 낱말·해석·나머지 세 보기의 이유가 모두 해설에 있다")
  void drillsAreComplete() throws Exception {
    // given
    String sql = Files.readString(Path.of("src/main/resources/db/migration/V1303__testprep_toeic_drills.sql"));
    // when
    Matcher m = ROW.matcher(sql);
    Map<String, Integer> letters = new HashMap<>();
    int rows = 0;
    while (m.find()) {
      List<?> choices = new ObjectMapper().readValue(m.group(2).replace("''", "'"), List.class);
      String answer = m.group(3);
      String explanation = m.group(4).replace("''", "'");
      // then
      assertThat(choices).as(m.group(1)).hasSize(4).doesNotHaveDuplicates();
      assertThat(m.group(1)).contains("-------");
      assertThat(explanation).contains("정답 (" + answer + ") " + choices.get(answer.charAt(0) - 'A') + ".")
          .contains("해석: ").contains("포인트: ");
      String wrong = explanation.substring(explanation.indexOf("오답: "));
      for (String letter : List.of("A", "B", "C", "D")) {
        if (letter.equals(answer)) assertThat(wrong).doesNotContain("(" + letter + ")");
        else assertThat(wrong).contains("(" + letter + ")");
      }
      assertThat(Integer.parseInt(m.group(5))).isEqualTo(rows % 10 + 1);
      letters.merge(answer, 1, Integer::sum);
      rows++;
    }
    assertThat(rows).isEqualTo(110);
    assertThat(sql.split("INSERT INTO tp_exams", -1)).hasSize(12);
    assertThat(letters.values()).allMatch(n -> n >= 22 && n <= 33);
  }
}
