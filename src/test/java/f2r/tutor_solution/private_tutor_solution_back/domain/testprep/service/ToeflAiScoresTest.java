package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SectionScore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttemptAnswer;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptAnswerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

class ToeflAiScoresTest {
  ToeflGrader grader = mock(ToeflGrader.class);
  TpAttemptRepository attempts = mock(TpAttemptRepository.class);
  TpAttemptAnswerRepository answers = mock(TpAttemptAnswerRepository.class);
  TransactionTemplate tx = mock(TransactionTemplate.class);
  JdbcTemplate jdbc;
  ToeflAiScores scores;
  TpAttempt attempt = new TpAttempt();

  @BeforeEach
  void setUp() throws Exception {
    jdbc = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1"));
    jdbc.execute("CREATE TABLE tp_ai_scores(attempt_id BIGINT,question_id BIGINT,status VARCHAR(10),score TINYINT,heard_text TEXT,"
        + "feedback_json TEXT,tries TINYINT DEFAULT 0,created_at TIMESTAMP,updated_at TIMESTAMP,PRIMARY KEY(attempt_id,question_id))");
    org.mockito.Mockito.doAnswer(i -> { i.<Consumer<TransactionStatus>>getArgument(0).accept(null); return null; }).when(tx).executeWithoutResult(any());
    scores = new ToeflAiScores(grader, jdbc, attempts, answers, tx, Runnable::run);
    when(grader.available()).thenReturn(true);
    attempt.setAttemptId(1L);
    attempt.setSectionScoresJson(new ObjectMapper().writeValueAsString(sections()));
    when(attempts.findForUpdate(1L)).thenReturn(Optional.of(attempt));
    TpAttemptAnswer a = mock(TpAttemptAnswer.class);
    when(a.getAnswerText()).thenReturn("my answer");
    when(answers.findByAttemptIdAndQuestionId(anyLong(), anyLong())).thenReturn(Optional.of(a));
  }

  static List<SectionScore> sections() {
    return List.of(new SectionScore("READING", 50, 50, 50, 40, 80.0, 5.0, null, null),
        new SectionScore("WRITING", 12, 10, 12, 8, 80.0, 5.0, null, null),
        new SectionScore("SPEAKING", 11, 0, 0, 0, null, null, null, null));
  }

  static ReviewItem item(long id, String section, String type, String answer) {
    return new ReviewItem(id, section, type, "prompt", "body", "NONE", List.of(), answer, null, null, false, "", (int) id, null, null);
  }

  static ReviewView view(String emailAnswer) {
    return new ReviewView(1L, "Set 02", "PRACTICE", "2026-12-27 10:00", false, 5.0, 80.0, sections(),
        List.of(item(1, "WRITING", "WRITE_EMAIL", emailAnswer), item(2, "WRITING", "WRITE_DISCUSSION", "글"), item(3, "SPEAKING", "SPEAK_REPEAT", null)),
        "", null, null, null, null);
  }

  static ToeflGrader.Grade grade(int score) {
    return new ToeflGrader.Grade(score, null, new ToeflGrader.Feedback("why", List.of("good"), List.of(), "next"));
  }

  @Test
  @DisplayName("해설을 열면 답한 문항만 한 번 채점하고, 다시 열면 저장된 점수를 준다")
  void scoresOnce() throws Exception {
    // given
    when(grader.grade(any(), any(), any(), any())).thenReturn(grade(2));
    // when
    var first = scores.attach(view("메일"));
    var again = scores.attach(view("메일"));
    // then
    assertThat(first.items().get(0).ai().score()).isEqualTo(2);
    assertThat(again.items().get(1).ai().why()).isEqualTo("why");
    assertThat(again.items().get(2).ai()).isNull();
    verify(grader, times(2)).grade(any(), any(), any(), any());
  }

  @Test
  @DisplayName("쓰기가 모두 채점되면 쓰기와 종합 밴드를 다시 내고, 답이 없는 말하기 밴드는 비워 둔다")
  void updatesBands() throws Exception {
    // given: 문장 만들기 8/10 + 이메일 1 + 토론 1 = 10/20
    when(grader.grade(any(), any(), any(), any())).thenReturn(grade(1));
    // when
    scores.attach(view("메일"));
    // then
    assertThat(attempt.getSectionScoresJson()).contains("\"section\":\"WRITING\"").contains("\"band\":" + TestPrepService.bandFor(50));
    assertThat(attempt.getSectionScoresJson()).contains("\"section\":\"SPEAKING\",\"totalCount\":11,\"autoCount\":0,\"answered\":0,\"correct\":0,\"accuracy\":null,\"band\":null");
    assertThat(attempt.getOverallBand()).isNotNull();
  }

  @Test
  @DisplayName("채점이 실패하면 밴드를 바꾸지 않고 1분 뒤 다시, 모두 세 번까지만 시도한다")
  void failureKeepsBand() throws Exception {
    // given
    String before = attempt.getSectionScoresJson();
    when(grader.grade(any(), any(), any(), any())).thenThrow(new IllegalStateException("score_not_json"));
    // when
    var v = scores.attach(view(null));
    scores.attach(view(null));
    for (int i = 0; i < 4; i++) {
      jdbc.update("UPDATE tp_ai_scores SET updated_at = DATEADD('MINUTE', -5, updated_at)");
      scores.attach(view(null));
    }
    // then
    assertThat(v.items().get(1).ai().status()).isEqualTo("FAILED");
    assertThat(attempt.getSectionScoresJson()).isEqualTo(before);
    verify(grader, times(3)).grade(any(), any(), any(), any());
  }

  @Test
  @DisplayName("고쳐 쓴 글의 점수는 저장하지 않으며 말하기·빈 글은 거절한다")
  void rewriteDoesNotStore() throws Exception {
    // given
    when(grader.grade("WRITE_EMAIL", "prompt", "body", "better")).thenReturn(grade(4));
    // when
    var ai = scores.rewrite(view("메일"), 1L, " better ");
    // then
    assertThat(ai.score()).isEqualTo(4);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tp_ai_scores", Integer.class)).isZero();
    assertThatThrownBy(() -> scores.rewrite(view("메일"), 3L, "x")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> scores.rewrite(view("메일"), 1L, " ")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("토플 세트가 아니면 아무것도 하지 않는다")
  void ignoresOtherKinds() throws Exception {
    // given
    var toeic = new ReviewView(1L, "t", "TOEIC", null, false, null, null, List.of(), view("메일").items(), "", null, null, null, null);
    // when / then
    assertThat(scores.attach(toeic)).isSameAs(toeic);
    verify(grader, never()).grade(any(), any(), any(), any());
  }

  static ReviewView apView(String second) {
    return new ReviewView(1L, "AP 1", "AP", null, false, null, null, List.of(),
        List.of(item(1, "ESSAY", "AP_LANG_SYNTHESIS", "글"), item(2, "ESSAY", "AP_LANG_ARGUMENT", second)), "", null, null, null, null);
  }

  @Test
  @DisplayName("AP는 쓴 에세이가 모두 채점되면 객관식 45·에세이 55로 환산하고, 안 쓴 에세이는 0점이다")
  void apComposite() throws Exception {
    // given: 객관식 45문항 중 36개, 에세이 두 편 중 한 편만 써서 4점
    attempt.setSectionScoresJson(new ObjectMapper().writeValueAsString(List.of(
        new SectionScore("MC", 45, 45, 45, 36, 80.0, null, null, null), new SectionScore("ESSAY", 2, 0, 0, 0, null, null, null, null))));
    when(grader.grade(any(), any(), any(), any())).thenReturn(grade(4));
    // when
    var v = scores.attach(apView(null));
    // then: 36 + 55*4/12 = 36 + 18
    assertThat(v.items().get(0).ai().score()).isEqualTo(4);
    assertThat(attempt.getSectionScoresJson()).contains("\"scaled\":36,\"scaleMax\":45").contains("\"scaled\":18,\"scaleMax\":55");
    assertThat(attempt.getOverallBand()).isNull();
  }

  @Test
  @DisplayName("AP 에세이 채점이 하나라도 실패하면 환산 점수를 내지 않는다")
  void apWaitsForEveryEssay() throws Exception {
    // given
    String before = new ObjectMapper().writeValueAsString(List.of(new SectionScore("MC", 45, 45, 45, 36, 80.0, null, null, null)));
    attempt.setSectionScoresJson(before);
    when(grader.grade(org.mockito.ArgumentMatchers.eq("AP_LANG_SYNTHESIS"), any(), any(), any())).thenReturn(grade(4));
    when(grader.grade(org.mockito.ArgumentMatchers.eq("AP_LANG_ARGUMENT"), any(), any(), any())).thenThrow(new IllegalStateException("score_not_json"));
    // when
    scores.attach(apView("글"));
    // then
    assertThat(attempt.getSectionScoresJson()).isEqualTo(before);
  }
}
