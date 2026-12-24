package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/** 실제 연습 문항으로 채점·도움·열림 확인(기록은 비어 있음). 저장까지는 ExamAssignmentMySqlTest. */
class StudentPracticeServiceTest {
  private static final StudyTopics DATA = new StudyTopics();
  private final StudentPracticeService practice =
      new StudentPracticeService(mock(JdbcTemplate.class), DATA, new StudentCodiTopics(DATA, "", "50"));

  @Test
  void givenPracticeItems_whenRead_thenEveryTopicHasThreeLevelsAndCleanChoices() {
    // given
    var items = DATA.practice();
    var ids = new HashSet<String>();
    // when / then
    for (var i : items) {
      assertThat(ids.add(i.path("id").asString(""))).isTrue();
      assertThat(DATA.topic(i.path("topic").asString(""))).isNotNull();
      var concepts = i.path("concepts").valueStream().map(c -> c.asString("")).toList();
      assertThat(concepts).hasSize(3).doesNotHaveDuplicates().contains(i.path("concept").asString(""));
      for (String task : List.of("main", "again")) {
        int answer = i.path(task).path("answer").asInt();
        assertThat(i.path(task).path("slips").valueStream().map(s -> s.path("answer").asInt()).toList()).doesNotContain(answer);
      }
    }
    for (String topic : items.stream().map(i -> i.path("topic").asString("")).distinct().toList()) {
      assertThat(items.stream().filter(i -> topic.equals(i.path("topic").asString(""))).map(i -> i.path("level").asInt()).distinct().toList())
          .contains(1, 2, 3);
    }
  }

  @Test
  void givenKnownSlip_whenAnswered_thenSaysWhyAndNeverTheAnswer() {
    // given: 근과 계수 단원의 실전 문제. 답은 -1
    var view = practice.open(1, 50, "math-06");
    var item = (Map<?, ?>) view.get("item");
    // when
    var slip = practice.answer(1, 50, (String) item.get("id"), false, 5);
    var other = practice.answer(1, 50, (String) item.get("id"), false, 777);
    var right = practice.answer(1, 50, (String) item.get("id"), false, -1);
    // then
    assertThat(item.get("level")).isEqualTo("실전");
    assertThat(item.toString()).doesNotContain("solution", "answer=", "slips");
    assertThat(slip.get("correct")).isEqualTo(false);
    assertThat(slip.get("say").toString()).contains("합은 빼야 해");
    assertThat(other.get("say").toString()).contains("아직 아니야");
    assertThat(right.get("say").toString()).contains("다음 단계");
    assertThat(((Map<?, ?>) ((Map<?, ?>) right.get("next")).get("item")).get("level")).isEqualTo("심화");
  }

  @Test
  void givenHelpSteps_whenOpened_thenConceptIsNotGivenAwayAndSolutionLeadsToRetry() {
    // given
    String id = (String) ((Map<?, ?>) practice.open(1, 50, "math-06").get("item")).get("id");
    // when
    var clue = practice.help(1, 50, id, false, 1);
    var concepts = practice.help(1, 50, id, false, 2);
    var wrong = practice.concept(1, 50, id, false, "판별식");
    var full = practice.help(1, 50, id, false, 4);
    // then
    assertThat(clue).containsOnlyKeys("clue");
    assertThat(concepts).containsOnlyKeys("concepts");
    assertThat(wrong.get("correct")).isEqualTo(false);
    assertThat(wrong.get("say").toString()).doesNotContain("근을 넣어 차수 낮추기");
    assertThat(full.get("answer")).isEqualTo(-1);
    assertThat(((Map<?, ?>) ((Map<?, ?>) full.get("next")).get("item")).get("again")).isEqualTo(true);
    assertThatThrownBy(() -> practice.help(1, 50, id, false, 5)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> practice.answer(1, 50, id, true, 1)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("지나간 문제");
    assertThatThrownBy(() -> practice.open(1, 50, "math-94")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenClosedSubject_whenAnotherStudentEnters_thenNotFound() {
    // given / when / then: 원장이 수학을 열기 전에는 시험 학생만 쓴다
    practice.requireOpen(50);
    assertThatThrownBy(() -> practice.requireOpen(51)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenNoRecords_whenListed_thenShowsUnitsInOrderAndNoSummary() {
    // given / when
    var units = (List<?>) practice.contents(1, 50).get("units");
    // then
    assertThat(units).hasSize(4);
    assertThat(units.getFirst().toString()).contains("Ⅰ. 다항식", "state=NEW");
    assertThat(practice.summary(1, 50)).isEmpty();
  }
}
