package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class StudentCodiHomeworkTest {
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiMessageRepository repository = mock(StudentCodiMessageRepository.class);
  private final StudentCodiMessages messages = mock(StudentCodiMessages.class);
  private final EasyLessonRecordService lessons = mock(EasyLessonRecordService.class);
  private final StudentCodiHomework homework = new StudentCodiHomework(codi, repository, messages, lessons,
      Clock.fixed(Instant.parse("2026-12-24T18:00:00+09:00"), ZoneId.of("Asia/Seoul")));

  @BeforeEach
  void signedInStudentWithHomework() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    when(codi.consentedMe(student)).thenReturn(new StudentCodiService.Me(code, null, null));
    book(lesson(11L, "2026-12-22", null, "워크북 12쪽", "WEB"));
  }

  private void book(LessonView... views) {
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons", List.of(views)));
  }

  private static LessonView lesson(long id, String date, String check, String next, String source) {
    return new LessonView(id, 4L, null, null, date, "관계사", check, null, null, next, null, source);
  }

  private static StudentCodiMessage told() {
    return new StudentCodiMessage(3L, 4L, false, "숙제 다 했어요: 워크북 12쪽", LocalDateTime.parse("2026-12-24T17:00:00")).about("HOMEWORK", 11L);
  }

  private void toldAlready(StudentCodiMessage message) {
    when(repository.findFirstByBusinessIdAndStudentIdAndTaskKindAndTaskRefIdOrderByMessageIdDesc(3L, 4L, "HOMEWORK", 11L))
        .thenReturn(Optional.of(message));
    when(repository.findByMessageIdAndBusinessIdAndStudentId(7L, 3L, 4L)).thenReturn(Optional.of(message));
  }

  @Test
  void givenHomework_whenStudentPressesDone_thenOneLetterPointsToThatHomework() {
    // given
    var letter = new StudentCodiMessage(3L, 4L, false, "x", LocalDateTime.parse("2026-12-24T18:00:00"));
    when(messages.write(3L, 4L, false, "숙제 다 했어요: 워크북 12쪽")).thenReturn(letter);
    // when
    homework.done(student);
    // then
    assertThat(letter.getTaskKind()).isEqualTo("HOMEWORK");
    assertThat(letter.getTaskRefId()).isEqualTo(11L);
  }

  @Test
  void givenAlreadyTold_whenPressedAgain_thenNoSecondLetter() {
    // given
    toldAlready(told());
    // when
    var state = homework.done(student);
    // then
    assertThat(state).containsEntry("state", "TOLD");
    verify(messages, never()).write(anyLong(), anyLong(), anyBoolean(), anyString());
  }

  @Test
  void givenNoHomework_whenPressed_thenNotFound() {
    // given
    book();
    // when / then
    assertThat(homework.current(student).getBody()).isEmpty();
    assertThatThrownBy(() -> homework.done(student)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenToldHomework_whenAcademyChecksTwice_thenStudentBookGetsOneRecord() {
    // given
    var message = told();
    toldAlready(message);
    var form = ArgumentCaptor.forClass(LessonForm.class);
    // when
    homework.check(3L, 4L, 7L, "DONE");
    homework.check(3L, 4L, 7L, "PARTIAL");
    // then
    verify(lessons, times(1)).createLesson(org.mockito.ArgumentMatchers.eq(3L), org.mockito.ArgumentMatchers.eq(4L), form.capture(),
        org.mockito.ArgumentMatchers.eq("WEB"));
    assertThat(form.getValue().lessonDate()).isEqualTo("2026-12-24");
    assertThat(form.getValue().homeworkCheck()).isEqualTo("DONE");
    assertThat(form.getValue().homeworkDoneNote()).isEqualTo("학생 앱에서 알림: 워크북 12쪽");
    assertThat(message.getTaskResult()).isEqualTo("DONE");
  }

  @Test
  void givenTodaysLessonWithoutCheck_whenAcademyChecks_thenThatLessonIsFilledAndRestKept() {
    // given
    toldAlready(told());
    book(lesson(12L, "2026-12-24", null, "단어 30개", "WEB"), lesson(11L, "2026-12-22", null, "워크북 12쪽", "WEB"));
    var form = ArgumentCaptor.forClass(LessonForm.class);
    // when
    homework.check(3L, 4L, 7L, "PARTIAL");
    // then
    verify(lessons).updateLesson(org.mockito.ArgumentMatchers.eq(3L), org.mockito.ArgumentMatchers.eq(12L), form.capture());
    assertThat(form.getValue().homeworkCheck()).isEqualTo("PARTIAL");
    assertThat(form.getValue().nextHomework()).isEqualTo("단어 30개");
    assertThat(form.getValue().lessonRange()).isEqualTo("관계사");
    verify(lessons, never()).createLesson(any(), any(), any(), any());
  }

  @Test
  void givenOrdinaryLetterOrWrongResult_whenChecking_thenRefused() {
    // given
    when(repository.findByMessageIdAndBusinessIdAndStudentId(8L, 3L, 4L)).thenReturn(Optional.of(
        new StudentCodiMessage(3L, 4L, false, "안녕하세요", LocalDateTime.parse("2026-12-24T17:00:00"))));
    // when / then
    assertThatThrownBy(() -> homework.check(3L, 4L, 8L, "DONE")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> homework.check(3L, 4L, 8L, "MAYBE")).isInstanceOf(IllegalArgumentException.class);
    verify(lessons, never()).createLesson(any(), any(), any(), any());
  }

  @Test
  void givenStudentBook_whenTeacherOpensStudent_thenHomeworkAndStudyShown() {
    // given
    book(lesson(13L, "2026-12-23", null, null, "STUDENT"), lesson(11L, "2026-12-22", null, "워크북 12쪽", "WEB"));
    // when
    var glance = homework.glance(3L, 4L);
    // then
    assertThat(glance.get("homework")).isEqualTo(new java.util.LinkedHashMap<>() {{ put("text", "워크북 12쪽"); put("date", "2026-12-22"); put("state", null); }});
    assertThat(glance.get("study")).isEqualTo(Map.of("date", "2026-12-23", "learned", "관계사"));
    assertThat(glance.get("grading")).isNull();
  }
}
