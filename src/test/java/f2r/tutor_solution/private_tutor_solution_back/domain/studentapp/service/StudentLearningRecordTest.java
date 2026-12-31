package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WeaknessTopic;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WeaknessView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamVersions;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

/** 학생 한 명의 학습 기록: 응시·틀린 문항 태그·무응답/오답·미완료 배정·약점(가명, 무DB). */
@SuppressWarnings("unchecked")
class StudentLearningRecordTest {
  static final long BUSINESS = 1L, OTHER_BUSINESS = 2L, STUDENT = 7L;

  StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  StudentExamAssignmentRepository assignments = mock(StudentExamAssignmentRepository.class);
  TpExamRepository exams = mock(TpExamRepository.class);
  ExamVersions versions = mock(ExamVersions.class);
  EasyLessonRecordService lessons = mock(EasyLessonRecordService.class);
  JdbcTemplate jdbc = mock(JdbcTemplate.class);
  StudentLearningRecord record = new StudentLearningRecord(results, assignments, exams, versions, lessons, jdbc, new ObjectMapper(),
      mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentPracticeService.class));

  @BeforeEach
  void setUp() {
    var toeic = TpExam.create("TP-TOEIC-07", "TOEIC", "TOEIC Set 07", null, null, 3600, "PUBLISHED");
    toeic.setExamId(71L);
    var sat = TpExam.create("TP-SAT-02", "SAT", "SAT Set 02", null, null, 3600, "PUBLISHED");
    sat.setExamId(72L);
    when(exams.findByExamCode("TP-TOEIC-07")).thenReturn(Optional.of(toeic));
    when(exams.findByExamCodeAndStatus("TP-SAT-02", "PUBLISHED")).thenReturn(Optional.of(sat));
    when(exams.findByExamCodeAndStatus("TP-TOEIC-07", "PUBLISHED")).thenReturn(Optional.of(toeic));
    when(results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(BUSINESS, STUDENT)).thenReturn(List.of(
        StudentExamResult.builder().businessId(BUSINESS).studentId(STUDENT).attemptId(41L).examCode("TP-TOEIC-07")
            .examTitle("TOEIC Set 07").attemptNo(1).submittedAt(LocalDateTime.of(2026, 12, 10, 10, 0)).score(60).maxScore(100)
            .totalCount(10).correctCount(7)
            .wrongItems("[{\"no\":\"3\",\"topic\":\"Part 5 품사\",\"reason\":\"내 답 B · 정답 C\"},"
                + "{\"no\":\"8\",\"topic\":\"Part 7 추론\",\"reason\":\"내 답 없음 · 정답 A\"}]").build()));
    when(assignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(BUSINESS, STUDENT)).thenReturn(List.of(
        new StudentExamAssignment(BUSINESS, STUDENT, "TP-TOEIC-07", 9L, LocalDateTime.of(2026, 12, 1, 9, 0)),
        new StudentExamAssignment(BUSINESS, STUDENT, "TP-SAT-02", 9L, LocalDateTime.of(2026, 12, 9, 9, 0))));
    when(jdbc.queryForList(contains("status='IN_PROGRESS'"), eq(Long.class), eq(-STUDENT), eq(72L))).thenReturn(List.of());
    // 41번 응시 8번 문항(question 801)에 선생님 메모
    doAnswer(i -> {
      ResultSet rs = mock(ResultSet.class);
      when(rs.getLong(1)).thenReturn(801L);
      when(rs.getString(2)).thenReturn("추론 근거 문장 찾기 연습");
      ((RowCallbackHandler) i.getArgument(1)).processRow(rs);
      return null;
    }).when(jdbc).query(contains("from tp_attempt_question_marks where attempt_id=? and reason"), any(RowCallbackHandler.class), eq(41L));
    doAnswer(i -> {
      ResultSet rs = mock(ResultSet.class);
      when(rs.getLong(1)).thenReturn(801L);
      when(rs.getInt(2)).thenReturn(8);
      ((RowCallbackHandler) i.getArgument(1)).processRow(rs);
      return null;
    }).when(jdbc).query(contains("from tp_questions where question_id in (801)"), any(RowCallbackHandler.class));
  }

  @Test
  @DisplayName("given TOEIC 제출 1건·SAT 미제출 배정 when 학습 기록 then 틀린 문항 태그·무응답/오답·선생님 메모와 미완료 배정이 나온다")
  void recordHasWrongTagsAndUnfinished() {
    // when
    var out = record.build(BUSINESS, STUDENT, false);

    // then
    List<?> attempts = (List<?>) out.get("attempts");
    var first = (Map<?, ?>) attempts.getFirst();
    assertThat(first.get("kindLabel")).isEqualTo("TOEIC");
    assertThat(first.get("score")).isEqualTo("60/100");
    List<?> wrong = (List<?>) first.get("wrongItems");
    assertThat(wrong).hasSize(2);
    assertThat((Map<Object, Object>) wrong.get(0)).containsEntry("tag", "Part 5 품사").containsEntry("outcome", "WRONG");
    assertThat((Map<Object, Object>) wrong.get(1)).containsEntry("tag", "Part 7 추론").containsEntry("outcome", "UNANSWERED")
        .containsEntry("teacherNote", "추론 근거 문장 찾기 연습");
    List<?> unfinished = (List<?>) out.get("assignedUnfinished");
    assertThat(unfinished).singleElement().satisfies(u -> assertThat((Map<Object, Object>) u)
        .containsEntry("title", "SAT Set 02").containsEntry("status", "NOT_STARTED").containsEntry("kindLabel", "SAT"));
    assertThat(out).doesNotContainKey("gradings");
  }

  @Test
  @DisplayName("given 학생 코디용(withBook) when 학습 기록 then 앱 기록이 아닌 채점 기록과 약점 정리가 붙고 피드백 글은 없다")
  void studentVariantAddsBookWithoutFeedback() {
    // given
    when(lessons.studentBook(BUSINESS, STUDENT)).thenReturn(Map.of(
        "gradings", List.of(
            new GradingView(5L, STUDENT, null, "2026-12-05", "영어", "학습지 3", 20, 15,
                List.of(new WrongItem("4", "관계대명사", "내 답 없음")), "원장 피드백 글", "GRADED", "MANUAL", List.of()),
            new GradingView(6L, STUDENT, null, "2026-12-10", "디지털 모의고사", "TOEIC Set 07", 10, 7, List.of(),
                "앱", "GRADED", StudentExamAppService.SOURCE, List.of())),
        "weakness", new WeaknessView(1L, "추론 문항 근거 찾기가 약함", List.of(new WeaknessTopic("추론", "HIGH", "근거")),
            "AI", "2026-12-06T10:00:00")));

    // when
    var out = record.build(BUSINESS, STUDENT, true);

    // then
    List<?> gradings = (List<?>) out.get("gradings");
    assertThat(gradings).singleElement().satisfies(g -> assertThat(g.toString()).contains("관계대명사").contains("UNANSWERED")
        .doesNotContain("원장 피드백 글"));
    assertThat(((Map<?, ?>) out.get("weakness")).get("summary")).isEqualTo("추론 문항 근거 찾기가 약함");
  }

  @Test
  @DisplayName("given 다른 학원 번호 when 학습 기록 then 그 학원 것만 조회하고 이 학원 응시는 나오지 않는다")
  void scopedToBusiness() {
    // when
    var out = record.build(OTHER_BUSINESS, STUDENT, false);

    // then
    assertThat((List<?>) out.get("attempts")).isEmpty();
    assertThat((List<?>) out.get("assignedUnfinished")).isEmpty();
    verify(jdbc).query(contains("where a.business_id=? and r.student_id=?"), any(RowCallbackHandler.class),
        eq(OTHER_BUSINESS), eq(STUDENT));
    verify(results, never()).findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(eq(BUSINESS), any());
    verify(jdbc, never()).query(anyString(), any(RowCallbackHandler.class), eq(BUSINESS), eq(STUDENT));
  }
}
