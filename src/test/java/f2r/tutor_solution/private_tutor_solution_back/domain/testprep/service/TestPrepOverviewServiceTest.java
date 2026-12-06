package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("unchecked")
@DisplayName("TestPrepOverviewService — 종류·유형별 문항 수와 최근 올라간 시험")
class TestPrepOverviewServiceTest {

  final TpExamRepository exams = mock(TpExamRepository.class);
  final TpQuestionRepository questions = mock(TpQuestionRepository.class);
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 1, 12, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  final TestPrepOverviewService service = new TestPrepOverviewService(exams, questions, clock);

  TpExam exam(long id, String kind, String status, String title, LocalDateTime created) {
    TpExam e = mock(TpExam.class);
    when(e.getExamId()).thenReturn(id);
    when(e.getKind()).thenReturn(kind);
    when(e.getStatus()).thenReturn(status);
    when(e.getTitle()).thenReturn(title);
    when(e.getExamCode()).thenReturn("TP-" + id);
    when(e.getCreatedAt()).thenReturn(created);
    return e;
  }

  @Test
  @DisplayName("given 내신 2개(게시·초안)·토익 1개 when 현황 then 종류별 시험·문항·유형 수와 최근 14일 시험만 보인다")
  void countsByKindTypeAndRecent() {
    // given
    var all = List.of(
        exam(1, "NAESIN", "PUBLISHED", "덕명중 기말 L5", LocalDateTime.of(2026, 11, 28, 9, 0)),
        exam(2, "NAESIN", "DRAFT", "신구중 기말", LocalDateTime.of(2026, 11, 10, 9, 0)),
        exam(3, "TOEIC", "PUBLISHED", "토익 RC 1회", LocalDateTime.of(2026, 11, 30, 9, 0)));
    when(exams.findAll()).thenReturn(all);
    when(questions.countByExamAndTaskType()).thenReturn(List.of(
        new Object[] {1L, "NAESIN_MC5", 30L}, new Object[] {1L, "NAESIN_MC5_MULTI", 10L},
        new Object[] {2L, "NAESIN_MC5", 20L}, new Object[] {3L, "PART5", 30L}));

    // when
    Map<String, Object> out = service.overview(null);

    // then
    assertThat(out).containsEntry("totalExams", 3L).containsEntry("totalQuestions", 90L).containsEntry("recentCount", 2);
    var kinds = (List<Map<String, Object>>) out.get("kinds");
    assertThat(kinds).extracting(k -> k.get("kind")).containsExactly("NAESIN", "TOEIC");
    assertThat(kinds.get(0)).containsEntry("publishedExams", 1L).containsEntry("otherExams", 1L).containsEntry("questions", 60L);
    assertThat((Map<String, Long>) kinds.get(0).get("taskTypes")).containsEntry("NAESIN_MC5", 50L).containsEntry("NAESIN_MC5_MULTI", 10L);
    var recent = (List<Map<String, Object>>) out.get("recent");
    assertThat(recent).extracting(r -> r.get("title")).containsExactly("토익 RC 1회", "덕명중 기말 L5");
    assertThat(recent.get(1)).containsEntry("questions", 40L).containsEntry("createdOn", "2026-11-28");
  }

  @Test
  @DisplayName("given days=30 when 현황 then 30일 안의 시험까지 최근으로 센다")
  void customWindow() {
    // given
    var one = List.of(exam(2, "NAESIN", "DRAFT", "신구중 기말", LocalDateTime.of(2026, 11, 10, 9, 0)));
    when(exams.findAll()).thenReturn(one);
    when(questions.countByExamAndTaskType()).thenReturn(List.of());

    // when
    Map<String, Object> out = service.overview(30);

    // then
    assertThat(out).containsEntry("recentDays", 30).containsEntry("recentCount", 1);
  }
}
