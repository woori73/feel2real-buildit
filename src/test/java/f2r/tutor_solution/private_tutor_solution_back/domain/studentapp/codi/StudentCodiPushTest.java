package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StudentCodiPushTest {
  private static final String URL = "https://fcm.googleapis.com/fcm/send/a";
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiPushTargetRepository targets = mock(StudentCodiPushTargetRepository.class);
  private final StudentCodiPushSender sender = mock(StudentCodiPushSender.class);
  private final EasyLessonRecordService lessons = mock(EasyLessonRecordService.class);
  private final EasyAttendanceService attendance = mock(EasyAttendanceService.class);
  private final StudyPackAppExams packs = mock(StudyPackAppExams.class);
  private final StudentCodiMessageRepository messages = mock(StudentCodiMessageRepository.class);
  private final StudentCodiPushTarget phone = new StudentCodiPushTarget(URL, "h", LocalDateTime.now());

  @BeforeEach
  void signedInStudent() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    var me = new StudentCodiService.Me(code, mock(EasyStudent.class), mock(StudentCodiProfile.class));
    when(codi.consentedMe(student)).thenReturn(me);
    when(codi.me(student)).thenReturn(me);
    phone.owner(3L, 4L, null, null);
    when(targets.findAll()).thenReturn(List.of(phone));
    when(sender.send(URL)).thenReturn(201);
    when(attendance.studentOverview(3L)).thenReturn(List.of(new EasyAttendanceService.StudentOverviewRow(4L, "학생", null, 2,
        List.of(), List.of("THU"), null, 0, null)));
  }

  /** 2026-12-23은 수요일. */
  private StudentCodiPush at(String time) {
    return new StudentCodiPush(codi, targets, sender, lessons, attendance, packs, messages,
        Clock.fixed(Instant.parse("2026-12-23T" + time + ":00+09:00"), ZoneId.of("Asia/Seoul")));
  }

  private void homework(String text, String source, String teacherNote) {
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons", List.of(
        new LessonView(1L, 4L, null, null, "2026-12-23", "대명사", null, null, null, text, teacherNote, source))));
  }

  @Test
  void givenLetterFromAcademyAtNight_whenMorningComes_thenPhoneRingsOnceAndShowsTheLetter() {
    // given
    var letter = new StudentCodiMessage(3L, 4L, true, "내일 워크북 가져와", LocalDateTime.parse("2026-12-23T22:00:00"));
    when(messages.findByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNullOrderByMessageIdAsc(3L, 4L, true)).thenReturn(List.of(letter));
    when(targets.findByBusinessIdAndStudentId(3L, 4L)).thenReturn(List.of(phone));
    when(targets.findByEndpointHash(any())).thenReturn(Optional.of(phone));
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons", List.of()));
    // when: 밤에는 울리지 않는다
    at("22:00").tellMessage(3L, 4L);
    verifyNoInteractions(sender);
    at("09:00").tick();
    at("09:10").tick();
    // then
    verify(sender, times(1)).send(URL);
    assertThat(at("09:10").message(student, new StudentCodiPush.Phone(URL)).getBody())
        .containsEntry("title", "선생님이 보낸 글").containsEntry("body", "내일 워크북 가져와");
  }

  @Test
  void givenPhoneCannotBeReached_whenTellingLetter_thenItStaysForTheNextTick() {
    // given
    var letter = new StudentCodiMessage(3L, 4L, true, "안녕", LocalDateTime.parse("2026-12-23T15:00:00"));
    when(messages.findByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNullOrderByMessageIdAsc(3L, 4L, true)).thenReturn(List.of(letter));
    when(targets.findByBusinessIdAndStudentId(3L, 4L)).thenReturn(List.of(phone));
    when(sender.send(URL)).thenReturn(0);
    // when
    at("15:00").tellMessage(3L, 4L);
    // then
    assertThat(letter.getNotifiedAt()).isNull();
  }

  @Test
  void givenHomeworkWrittenByAcademy_whenTicking_thenToldOnceAndAgainOnlyWhenChanged() {
    // given
    homework("워크북 40쪽", "MCP", null);
    // when
    at("16:00").tick();
    at("16:10").tick();
    homework("워크북 41쪽", "MCP", null);
    at("16:20").tick();
    // then
    verify(sender, times(2)).send(URL);
  }

  @Test
  void givenStudentsOwnHomework_whenEveOfClass_thenRemindedOnceAtSeven() {
    // given: 내일(목요일)이 수업일
    homework("워크북 40쪽", "STUDENT", null);
    // when
    at("16:00").tick();
    verifyNoInteractions(sender);
    at("19:00").tick();
    at("19:10").tick();
    // then
    verify(sender, times(1)).send(URL);
  }

  @Test
  void givenStudentNoteOverAcademyHomeworkSameDay_whenTicking_thenAcademyHomeworkIsStillTold() {
    // given
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons", List.of(
        new LessonView(2L, 4L, null, null, "2026-12-23", null, null, null, null, "내가 적은 것", null, "STUDENT"),
        new LessonView(1L, 4L, null, null, "2026-12-23", null, null, null, null, "워크북 40쪽", null, "MCP"))));
    // when
    at("16:00").tick();
    // then
    verify(sender, times(1)).send(URL);
  }

  @Test
  void givenNewAcademyExamWithoutHomework_whenTicking_thenToldOncePerAssignmentAndNamedInTheMessage() {
    // given: 숙제는 없고 학원이 만든 예상문제만 배정된 학생
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons", List.of()));
    var first = new StudyPackAppExams.Waiting("1과 예상문제", LocalDateTime.parse("2026-12-23T06:00:00"));
    when(packs.waiting(3L, 4L)).thenReturn(List.of(first));
    // when
    at("16:00").tick();
    at("16:10").tick();
    // then
    verify(sender, times(1)).send(URL);
    // when: 하나 더 배정하면 다시 한 번, 밤에는 울리지 않는다
    when(packs.waiting(3L, 4L)).thenReturn(List.of(new StudyPackAppExams.Waiting("2과 예상문제", LocalDateTime.parse("2026-12-23T07:20:00")), first));
    at("22:00").tick();
    verify(sender, times(1)).send(URL);
    at("16:30").tick();
    at("19:00").tick(); // 숙제가 없으므로 수업 전날 알림도 없다
    // then
    verify(sender, times(2)).send(URL);
    when(targets.findByEndpointHash(any())).thenReturn(Optional.of(phone));
    assertThat(at("16:30").message(student, new StudentCodiPush.Phone(URL)).getBody().toString()).contains("풀 문제: 2과 예상문제, 1과 예상문제");
  }

  @Test
  void givenExamAssignedBeforeTurningOn_whenTicking_thenNotTold() {
    // given
    when(lessons.studentBook(3L, 4L)).thenReturn(Map.of("lessons", List.of()));
    when(packs.waiting(3L, 4L)).thenReturn(List.of(new StudyPackAppExams.Waiting("1과 예상문제", LocalDateTime.parse("2026-12-23T06:00:00"))));
    var fresh = new StudentCodiPushTarget(URL, "h", LocalDateTime.now());
    when(targets.findByEndpointHash(any())).thenReturn(Optional.of(fresh));
    when(targets.findAll()).thenReturn(List.of(fresh));
    // when: 켤 때 시험 삼아 한 번 울린 뒤
    at("16:00").on(student, new StudentCodiPush.Phone(URL));
    at("16:10").tick();
    // then
    verify(sender, times(1)).send(URL);
  }

  @Test
  void givenAlreadyOn_whenTurnedOnAgainAndSendFails_thenPhoneIsKept() {
    // given
    homework("워크북 40쪽", "MCP", null);
    when(targets.findByEndpointHash(any())).thenReturn(Optional.of(phone));
    when(sender.send(URL)).thenReturn(0);
    // when / then
    assertThatThrownBy(() -> at("16:00").on(student, new StudentCodiPush.Phone(URL))).hasMessageContaining("다시 눌러");
    verify(targets, never()).delete(any());
  }

  @Test
  void givenNightOrFailedOrGonePhone_whenTicking_thenWaitsRetriesOrForgets() {
    // given
    homework("워크북 40쪽", "MCP", null);
    // when / then
    at("22:00").tick();
    verifyNoInteractions(sender);
    when(sender.send(URL)).thenReturn(0, 410);
    at("16:00").tick();
    verify(targets, never()).delete(any());
    at("16:10").tick();
    verify(targets).delete(phone);
  }

  @Test
  void givenPhone_whenTurnedOnAndOff_thenOnlyPushServersAreKeptAndOwnPhoneIsRemoved() {
    // given
    homework("워크북 40쪽", "MCP", null);
    // when / then
    assertThatThrownBy(() -> at("16:00").on(student, new StudentCodiPush.Phone("https://evil.com/a"))).isInstanceOf(IllegalArgumentException.class);
    assertThat(at("16:00").on(student, new StudentCodiPush.Phone(URL))).containsEntry("on", true);
    verify(targets).save(any());
    when(targets.findByEndpointHash(any())).thenReturn(Optional.of(phone));
    at("16:00").off(student, new StudentCodiPush.Phone(URL));
    verify(targets).delete(phone);
  }

  @Test
  void givenHomework_whenPhoneAsksForWords_thenLearnedAndHomeworkWithoutTeacherMemo() {
    // given
    homework("워크북 40쪽", "MCP", "비밀 메모");
    // when
    when(targets.findByEndpointHash(any())).thenReturn(Optional.of(phone));
    String body = at("16:00").message(student, new StudentCodiPush.Phone(URL)).getBody().toString();
    phone.owner(3L, 5L, null, null); // 다른 학생이 켠 휴대폰
    String other = at("16:00").message(student, new StudentCodiPush.Phone(URL)).getBody().toString();
    // then
    assertThat(body).contains("mine=true", "지난 공부: 대명사", "숙제: 워크북 40쪽").doesNotContain("비밀");
    assertThat(other).contains("mine=false").doesNotContain("40쪽");
  }
}
