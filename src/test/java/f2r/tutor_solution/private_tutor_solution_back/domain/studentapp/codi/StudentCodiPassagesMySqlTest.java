package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyPassages;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

/** 학생 코디의 영어 지문 해설 찾기. 지문은 모두 시험용으로 새로 쓴 글이다. */
@SpringBootTest
@Transactional
@TestPropertySource(properties = {"app.jwt.secret=12345678901234567890123456789012", "buildit.student-codi.topic-test-students=50"})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class StudentCodiPassagesMySqlTest {
  private static final String BIRD = "The small bird built its nest under our kitchen window. Every morning it sang before the sun came up.";
  private static final String BREAD = "Fresh bread needs time to rest before you cut it. If you hurry, the inside becomes sticky.";

  @Autowired StudentCodiPassages codi;
  @Autowired StudyPassages passages;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void twoBooks() {
    jdbc.update("DELETE FROM study_passages");
    passages.save(json(item("견본 3월", "견본 3월", "33", "창가의 새", BIRD), item("견본 3월", "견본 3월", "41~42", "빵 자르기", BREAD),
        item("견본 책", "견본 책 1장", "3강 5번", "빵을 쉬게 하는 까닭", BREAD), item("견본 책", "견본 책 1장", "4강 5번", "새의 노래", BIRD)));
  }

  private static String item(String book, String source, String no, String title, String passage) {
    return """
        {"book":"%s","source":"%s","no":"%s","title_ko":"%s","type":"빈칸","gist":"요지","passage":"%s",
         "sentences":[{"n":1,"role":"주제","chunks":[{"en":"<<First>> **line** {{to read}}","ko":"읽을"},{"en":"[that works]","ko":"되는"}],"ko":"첫 문장"}],
         "grammar":[{"s":1,"point":"to부정사","explain":"설명"}],"quiz":[{"q":"물음","a":"답"}],"wb":{"secret":"워크북"}}""".formatted(book, source, no, title, passage);
  }

  private static byte[] json(String... items) {
    return ("[" + String.join(",", items) + "]").getBytes(StandardCharsets.UTF_8);
  }

  private static String title(Map<String, Object> found) {
    return found.get("guide") instanceof Map<?, ?> g ? String.valueOf(g.get("title")) : null;
  }

  @Test
  void 시험과_번호를_말하면_그_해설만_표시를_뺀_글로_준다() {
    // when
    var found = codi.find(50L, "견본 3월", "42번", "");
    // then
    assertThat(title(found)).isEqualTo("빵 자르기");
    assertThat(found.toString()).contains("First line to read that works", "첫 문장", "to부정사").doesNotContain("<<", "**", "워크북");
  }

  @Test
  void 번호_없이_지문_문장만_적어도_찾는다() {
    // when
    var found = codi.find(50L, "견본 책", "", "every morning it sang before the sun");
    // then: 두 책에 같은 글이 있어 어느 것인지 되묻고, 번호를 함께 말하면 하나로 정한다
    assertThat(found.get("candidates")).asList().hasSize(2);
    assertThat(title(codi.find(50L, "", "33", "every morning it sang before the sun"))).isEqualTo("창가의 새");
  }

  @Test
  void 강을_말하지_않아_여럿이면_제목을_주고_없는_글이면_없다고_한다() {
    // when / then
    assertThat(codi.find(50L, "견본 책", "5번", "").get("candidates")).asList().hasSize(2);
    assertThat(title(codi.find(50L, "견본 책", "5번", "Fresh bread needs time to rest"))).isEqualTo("빵을 쉬게 하는 까닭");
    assertThat(codi.find(50L, "견본 3월", "20", "My uncle repairs old radios in his garage")).containsOnlyKeys("message");
    assertThat(codi.find(50L, "", "", "")).containsOnlyKeys("message");
  }

  @Test
  void 같은_문항을_다시_넣으면_새_내용으로_바뀐다() {
    // when
    passages.save(json(item("견본 3월", "견본 3월", "33", "새 제목", BIRD)));
    // then
    assertThat(title(codi.find(50L, "견본 3월", "33", ""))).isEqualTo("새 제목");
    assertThat(passages.books()).containsExactly("견본 3월", "견본 책");
    assertThatThrownBy(() -> passages.save("{}".getBytes(StandardCharsets.UTF_8))).hasMessage("json_array_required");
    assertThatThrownBy(() -> passages.save("[{\"book\":\"a\"}]".getBytes(StandardCharsets.UTF_8))).hasMessage("missing_source");
  }

  @Test
  void 공개_전에는_시험_학생만_쓴다() {
    // when / then
    assertThat(codi.books(50L)).hasSize(2);
    assertThat(codi.books(51L)).isEmpty();
    assertThatThrownBy(() -> codi.find(51L, "견본 3월", "33", "")).hasMessageContaining("없는 도구");
    assertThat(new StudentCodiPassages(passages, true, "").books(51L)).hasSize(2);
    assertThat(StudentCodiPassages.spec(List.of("견본 3월")).schema().toString()).contains("견본 3월");
  }
}
