package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class StudentCodiStudyLogTest {
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiUsage usage = mock(StudentCodiUsage.class);
  private final CodiStudentModels models = mock(CodiStudentModels.class);
  private final EasyLessonRecordService lessons = mock(EasyLessonRecordService.class);
  private final StudentCodiStudyLog api = new StudentCodiStudyLog(codi, usage, StudentCodiSettings.defaults(), models, lessons);

  @BeforeEach
  void signedInStudent() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    var profile = mock(StudentCodiProfile.class);
    when(profile.getAnonId()).thenReturn("anon");
    var who = mock(f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent.class);
    when(codi.consentedMe(student)).thenReturn(new StudentCodiService.Me(code, who, profile));
    when(usage.todayKst()).thenReturn(LocalDate.of(2026, 12, 23));
  }

  private static LessonView view(long id, String learned, String homework, String source, String teacherNote) {
    return new LessonView(id, 4L, null, null, "2026-12-23", learned, null, null, null, homework, teacherNote, source);
  }

  private void answers(String text) {
    when(models.replyWithClaude(any(), any(), any())).thenReturn(new CodiStudentModels.Result(text, "m", "haiku", 100, 20, 0));
  }

  @Test
  void givenWhatTheStudentSaid_whenWritten_thenTidyNoteIsSavedForTodayAsTheStudents() throws Exception {
    // given
    answers("정리했어 {\"learned\":\"관계대명사 복습\",\"homework\":\"워크북 40쪽\"}");
    var form = new LessonForm(null, "2026-12-23", "관계대명사 복습", null, null, "워크북 40쪽", null);
    when(lessons.createLesson(3L, 4L, form, "STUDENT")).thenReturn(view(1, "관계대명사 복습", "워크북 40쪽", "STUDENT", null));
    // when
    var body = api.write(student, "관계대명사 배웠고 숙제는 워크북 40쪽", null).getBody();
    // then
    assertThat(body).containsEntry("learned", "관계대명사 복습").containsEntry("homework", "워크북 40쪽").containsEntry("mine", true);
    verify(codi).checkLimits(any());
  }

  @Test
  void givenNothingOrUnreadableAnswer_whenWritten_thenNothingIsSaved() {
    // given
    answers("{\"learned\":\"\",\"homework\":\"\"}");
    // when / then
    assertThatThrownBy(() -> api.write(student, " ", null)).hasMessageContaining("찍거나 말해");
    assertThatThrownBy(() -> api.write(student, "음", null)).isInstanceOf(ResponseStatusException.class);
    verify(lessons, never()).createLesson(any(), any(), any(), any());
  }

  @Test
  void givenTeacherAndStudentNotes_whenEditing_thenOnlyOwnNoteChangesAndTeacherMemoStaysHidden() {
    // given
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons",
        List.of(view(1, "분사", "20쪽", "STUDENT", "발음 연습"), view(2, "시제", "10쪽", "WEB", "비밀 메모"))));
    when(lessons.updateLesson(eq(3L), eq(1L), any())).thenReturn(view(1, "분사구문", "21쪽", "STUDENT", "발음 연습"));
    // when
    api.edit(student, 1L, new StudentCodiStudyLog.Edit("분사구문", "21쪽"));
    // then
    verify(lessons).updateLesson(3L, 1L, new LessonForm(null, "2026-12-23", "분사구문", null, null, "21쪽", "발음 연습"));
    assertThatThrownBy(() -> api.edit(student, 2L, new StudentCodiStudyLog.Edit("x", "y"))).hasMessageContaining("내가 적은");
    assertThat(api.list(student).getBody().toString()).contains("시제", "분사").doesNotContain("비밀 메모", "발음 연습");
  }

  @Test
  void givenModelAnswers_whenParsed_thenLengthIsCutAndBadShapeIsRejected() {
    // given / when / then
    assertThat(StudentCodiStudyLog.parse("{\"learned\":\"" + "가".repeat(400) + "\"}").learned()).hasSize(300);
    assertThat(StudentCodiStudyLog.parse("{\"homework\":\"40쪽\"}").learned()).isNull();
    assertThat(StudentCodiStudyLog.parse("모르겠어")).isNull();
    assertThat(StudentCodiStudyLog.parse(null)).isNull();
  }
}
