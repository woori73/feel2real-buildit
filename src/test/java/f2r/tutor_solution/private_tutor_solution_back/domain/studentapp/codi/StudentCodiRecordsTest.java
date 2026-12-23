package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.EventView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StudentCodiRecordsTest {
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiUsage usage = mock(StudentCodiUsage.class);
  private final CodiStudentModels models = mock(CodiStudentModels.class);
  private final EasyLessonRecordService lessons = mock(EasyLessonRecordService.class);
  private final StudentCodiRecords api = new StudentCodiRecords(codi, usage, StudentCodiSettings.defaults(), models, lessons);

  @BeforeEach
  void signedInStudent() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    var profile = mock(StudentCodiProfile.class);
    when(profile.getAnonId()).thenReturn("anon");
    when(codi.consentedMe(student)).thenReturn(new StudentCodiService.Me(code, mock(EasyStudent.class), profile));
  }

  private static GradingView grading(long id, String day, String subject, String status, String source) {
    return new GradingView(id, 4L, null, day, subject, "교재", 50, 37,
        List.of(new WrongItem("3", "재귀용법", "강조용법과 구분")), "선생님 피드백", status, source, List.of());
  }

  private static LessonView lesson(String day, String learned, String homework) {
    return new LessonView(1L, 4L, null, null, day, learned, null, null, null, homework, "선생님 메모", "WEB");
  }

  private static EventView event(long id, String at, Long corrects) {
    return new EventView(id, "CHECK_IN", "등원", LocalDateTime.parse(at), "내부 메모", "MANUAL", corrects, null);
  }

  @Test
  void givenBook_whenOpened_thenOnlyOwnAttendanceAndGradedPapersWithoutTeacherWords() {
    // given
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of(
        "attendance", List.of(event(3, "2026-12-23T15:30:00", 2L), event(2, "2026-12-23T15:00:00", null), event(1, "2026-11-11T00:00:00", null)),
        "gradings", List.of(grading(1, "2026-12-23", "문법", "GRADED", "MCP"), grading(2, "2026-12-23", "모의고사", "GRADED", "APP"),
            grading(3, "2026-12-23", "채점 전", "PENDING", "WEB"))));
    // when
    String body = api.records(student).getBody().toString();
    // then
    assertThat(body).contains("재귀용법", "time=15:30", "date=2026-11-11, label=등원, time=null")
        .doesNotContain("15:00", "모의고사", "채점 전", "선생님", "내부 메모");
  }

  @Test
  void givenLatestGrading_whenCoached_thenCodiSpeaksFromThatDayAndUseIsRecorded() {
    // given
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("gradings", List.of(grading(1, "2026-12-23", "문법", "GRADED", "MCP"))));
    when(models.replyWithClaude(any(), any(), any())).thenReturn(new CodiStudentModels.Result(" 잘했어 ", "m", "haiku", 100, 20, 0));
    // when
    var body = api.coach(student).getBody();
    // then
    assertThat(body).containsEntry("text", "잘했어").containsEntry("date", "2026-12-23");
    verify(codi).checkLimits(any());
    verify(usage).record(any());
  }

  @Test
  void givenNothingGraded_whenCoached_thenNoModelIsCalled() {
    // given
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of());
    // when / then
    assertThatThrownBy(() -> api.coach(student)).hasMessageContaining("채점한 기록이 없어");
    verifyNoInteractions(models);
  }

  @Test
  void givenGradingsAndLessons_whenFactsBuilt_thenOnlyLatestDayAndWrittenHomeworkAreUsed() {
    // given
    var graded = List.of(grading(1, "2026-12-23", "문법", "GRADED", "MCP"), grading(2, "2026-12-02", "옛 채점", "GRADED", "MCP"));
    // when
    String none = StudentCodiRecords.facts(graded, List.of(lesson("2026-12-02", "옛 수업", "지난 숙제")));
    String written = StudentCodiRecords.facts(graded, List.of(lesson("2026-12-23", "대명사", "워크북 74쪽")));
    // then
    assertThat(none).contains("37/50", StudentCodiRecords.NO_HOMEWORK).doesNotContain("옛 채점", "지난 숙제", "선생님");
    assertThat(written).contains("그날 배운 것: 대명사", "다음 숙제: 워크북 74쪽");
  }
}
