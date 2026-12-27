package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiPracticeTest {

  static final String MADE = """
      좋아! ```json
      {"topic":"일차방정식","problems":[
        {"question":"$2x+3=7$일 때 $x$는?","choices":["1","2","3","4","5"],"answer":"2","explanation":"2x=4"},
        {"question":"$3x-1=8$일 때 $x$는?","choices":[],"answer":"3","explanation":"3x=9"},
        {"question":"$x+1=0$일 때 $x$는?","choices":["-1","0","1","2","3"],"answer":"①","explanation":"x=-1"},
        {"question":"넷째 문제","choices":[],"answer":"9","explanation":""}
      ]}
      ```""";

  @Test
  @DisplayName("given 모델이 만든 JSON when parse then 3개까지 문제·보기·정답을 읽는다")
  void parsesProblems() {
    // when
    var batch = StudentCodiPractice.parse(MADE);
    // then
    assertThat(batch.topic()).isEqualTo("일차방정식");
    assertThat(batch.problems()).hasSize(3);
    assertThat(batch.problems().get(0).choices()).hasSize(5);
    assertThat(batch.problems().get(1).choices()).isEmpty();
  }

  @Test
  @DisplayName("given 깨진 답·정답이 보기 번호가 아닌 객관식 when parse then null이거나 그 문제를 뺀다")
  void dropsBadShapes() {
    // given
    String badChoice = "{\"problems\":[{\"question\":\"q\",\"choices\":[\"a\",\"b\"],\"answer\":\"a\"}]}";
    // when / then
    assertThat(StudentCodiPractice.parse("죄송해요")).isNull();
    assertThat(StudentCodiPractice.parse(badChoice)).isNull();
    assertThat(StudentCodiPractice.parse("{\"problems\":[{\"question\":\"q\",\"choices\":[\"a\",\"b\",\"c\"],\"answer\":\"5\"}]}")).isNull();
  }

  @Test
  @DisplayName("given 검산 답 when agreed then 정답이 같은 문제만 남는다(번호 표기 ③·3번 같게 봄)")
  void keepsOnlyAgreed() {
    // given
    var batch = StudentCodiPractice.parse(MADE);
    // when
    var kept = StudentCodiPractice.agreed(batch, "{\"answers\":[\"2번\",\"4\",\"(1)\"]}");
    // then: 2번 문제(주관식 3 ≠ 4)는 빠진다
    assertThat(kept).extracting(StudentCodiPractice.Problem::answer).containsExactly("2", "①");
    assertThat(StudentCodiPractice.agreed(batch, "모르겠어")).isEmpty();
  }

  @Test
  @DisplayName("given 문제 묶음 when checkPrompt then 정답·풀이 없이 문제와 보기만 넣는다")
  void checkPromptHidesAnswers() {
    // given
    var batch = StudentCodiPractice.parse(MADE);
    // when
    String prompt = StudentCodiPractice.checkPrompt(batch);
    // then
    assertThat(prompt).contains("$2x+3=7$").contains("1) 1").doesNotContain("2x=4").doesNotContain("explanation");
  }

  @Test
  @DisplayName("given 남은 문제 when card then 화면용 PRACTICE 카드가 된다")
  void cardShape() {
    // given
    var p = new StudentCodiPractice.Problem("q", List.of(), "3", "풀이");
    // when
    var card = StudentCodiPractice.card("주제", List.of(p));
    // then
    assertThat(card).containsEntry("type", "PRACTICE").containsEntry("topic", "주제");
    assertThat((List<?>) card.get("problems")).hasSize(1);
  }

  @Test
  @DisplayName("given 여러 표기 when choiceIndex·plain then 같은 값으로 맞춘다")
  void normalizes() {
    // when / then
    assertThat(StudentCodiPractice.choiceIndex("⑤")).isEqualTo(5);
    assertThat(StudentCodiPractice.choiceIndex("3번")).isEqualTo(3);
    assertThat(StudentCodiPractice.choiceIndex("6")).isNull();
    assertThat(StudentCodiPractice.plain(" $x = 2$. ")).isEqualTo("x=2");
  }

  @Test
  @DisplayName("given 유형 이름만 when makeFor then 푼 문제를 찾지 않고 그 유형으로 만들게 한다")
  void makesFromTypeName() {
    // when
    String ask = StudentCodiPractice.makeFor("영어 「관계대명사\n what」 (고1)");
    // then
    assertThat(ask).startsWith("학생이 시험에서 자주 틀리는 유형: 영어 「관계대명사 what」 (고1)\n").contains("되묻지 말고", "학생 학년의 시험 수준", "\"problems\"")
        .doesNotContain("방금 푼 문제", "원래 문제");
  }
}
