package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentAppCodeRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class TeacherAppControllerTest {
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR", null);
  private final EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  private final StudentAppCodeRepository codes = mock(StudentAppCodeRepository.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final StudentCodiMessageRepository repository = mock(StudentCodiMessageRepository.class);
  private final StudentCodiMessages messages = mock(StudentCodiMessages.class);
  private final StudentCodiPush push = mock(StudentCodiPush.class);
  private final StudentInvites invites = mock(StudentInvites.class);
  private final AssistantRoomService rooms = mock(AssistantRoomService.class);
  private final StudentCodiHomework homework = mock(StudentCodiHomework.class);
  private final AcademyStaff staff = mock(AcademyStaff.class);
  private final StudentCodiStuck stuck = mock(StudentCodiStuck.class);
  private final TeacherAppController api = new TeacherAppController(access, codes, students, repository, messages, push, invites, 50L, rooms, 1L, homework, staff, stuck);

  @BeforeEach
  void academyWithTwoAppStudents() {
    when(access.allowedBusinesses(owner)).thenReturn(List.of(new EasyBusinessResponse(3L, "A", "학원")));
    when(staff.places(org.mockito.ArgumentMatchers.eq(owner), any())).thenReturn(List.of(new AcademyStaff.Place(3L, "학원", true)));
    var codeList = List.of(code(4L), code(50L));
    when(codes.findByBusinessIdAndStatus(3L, "ACTIVE")).thenReturn(codeList);
    for (long id : List.of(4L, 50L)) when(codes.findByBusinessIdAndStudentIdAndStatus(3L, id, "ACTIVE")).thenReturn(List.of(codeList.getFirst()));
    var list = List.of(student(50L, "가상"), student(4L, "하늘"));
    when(students.findAllById(any())).thenReturn(list);
    when(repository.findFirstByBusinessIdAndStudentIdOrderByMessageIdDesc(anyLong(), anyLong())).thenReturn(Optional.empty());
  }

  private static StudentAppCode code(long studentId) {
    var code = mock(StudentAppCode.class);
    when(code.getStudentId()).thenReturn(studentId);
    return code;
  }

  private static EasyStudent student(long id, String name) {
    var student = mock(EasyStudent.class);
    when(student.getStudentId()).thenReturn(id);
    when(student.getName()).thenReturn(name);
    return student;
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenStudentWroteLast_whenListing_thenThatStudentIsFirstWithUnreadCount() {
    // given
    when(repository.findFirstByBusinessIdAndStudentIdOrderByMessageIdDesc(3L, 4L)).thenReturn(Optional.of(
        new StudentCodiMessage(3L, 4L, false, "질문 있어요", LocalDateTime.parse("2026-12-24T18:00:00"))));
    when(repository.countByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNull(3L, 4L, false)).thenReturn(1L);
    // when
    var body = api.list(owner).getBody();
    // then
    var rows = (List<TeacherAppController.Row>) body.get("students");
    assertThat(rows).extracting(TeacherAppController.Row::name).containsExactly("하늘", "가상");
    assertThat(rows.getFirst().unread()).isEqualTo(1);
    assertThat(body).containsEntry("preview", true);
  }

  @Test
  void givenOwnStudent_whenSending_thenSavedBeforePhoneRings() {
    // given
    var order = inOrder(messages, push);
    // when
    api.send(owner, 4L, 3L, new StudentCodiMessages.Send("숙제 했어?"));
    // then
    order.verify(messages).write(3L, 4L, true, "숙제 했어?");
    order.verify(push).tellMessage(3L, 4L);
    order.verify(messages).thread(3L, 4L, true);
  }

  @Test
  void givenOtherAcademyOrUnknownStudent_whenReadingOrSending_thenRefused() {
    // given
    doThrow(new AccessDeniedException("no")).when(staff).require(owner, 9L, AcademyStaff.Right.TALK);
    // when / then
    assertThatThrownBy(() -> api.thread(owner, 4L, 9L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> api.send(owner, 77L, 3L, new StudentCodiMessages.Send("x"))).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(messages, push);
  }

  @Test
  void givenRoster_whenListingLinks_thenNotYetEnteredFirstAndPractiseStudentHidden() {
    // given
    when(invites.linkable(owner, 3L)).thenReturn(List.of(new StudentInvites.Linkable(3L, 4L, "가을", "신구중", 8, true),
        new StudentInvites.Linkable(3L, 5L, "하늘", null, null, false), new StudentInvites.Linkable(3L, 50L, "가상", null, null, true)));
    // when
    var rows = api.links(owner).getBody();
    // then
    assertThat(rows).extracting(TeacherAppController.LinkRow::name).containsExactly("하늘", "가을");
    assertThat(rows.getLast().grade()).contains("2");
  }

  @Test
  void givenPractiseStudent_whenPreviewing_thenOnlyThatStudentsLinkIsGiven() {
    // given
    when(invites.linkFor(owner, 3L, 50L)).thenReturn("/s/abc");
    // when / then
    assertThat(api.preview(owner)).containsEntry("path", "/s/abc");
  }

  @Test
  void givenOwner_whenSendingFeedback_thenPostedWithoutStudentNames() {
    // given
    var feedback = new TeacherAppController.Feedback("  김하늘 화면, 하늘이 글씨가 작아요 ", "r-1");
    var named = List.of(student(4L, "김하늘"));
    when(students.findAllByOrderByNameAsc()).thenReturn(named);
    // when
    var sent = api.feedback(owner, feedback);
    // then
    assertThat(sent).containsEntry("sent", true);
    verify(rooms).postFeedback(1L, "r-1", "원장용 앱 의견", "[학생 앱·원장용 앱 사용 의견]\n김○○ 화면, 하○이 글씨가 작아요");
  }

  @Test
  void givenEmptyTextOrNoAcademy_whenSendingFeedback_thenRefused() {
    // given
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR", null);
    // when / then
    assertThatThrownBy(() -> api.feedback(owner, new TeacherAppController.Feedback(" ", "r-2"))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.feedback(stranger, new TeacherAppController.Feedback("글", "r-3"))).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(rooms);
  }

  @Test
  void givenToldHomework_whenChecking_thenOnlyOwnStudentIsRecorded() {
    // given
    var done = new TeacherAppController.Check("DONE");
    // when
    api.checkHomework(owner, 4L, 9L, 3L, done);
    // then
    verify(homework).check(3L, 4L, 9L, "DONE");
    assertThatThrownBy(() -> api.checkHomework(owner, 77L, 9L, 3L, done)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.glance(owner, 77L, 3L)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenReadButUncheckedHomework_whenListing_thenStudentStaysWaiting() {
    // given
    when(repository.countByBusinessIdAndStudentIdAndTaskKindIsNotNullAndTaskResultIsNull(3L, 4L)).thenReturn(1L);
    // when
    var rows = (List<TeacherAppController.Row>) api.list(owner).getBody().get("students");
    // then
    assertThat(rows).filteredOn(TeacherAppController.Row::waiting).extracting(TeacherAppController.Row::studentId).containsExactly(4L);
  }

  @Test
  void givenTeacherWithoutAttendanceRight_whenGlancing_thenTodayAttendanceIsLeftOut() {
    // given
    when(homework.glance(3L, 4L)).thenReturn(java.util.Map.of("homework", java.util.Map.of(), "attendance", List.of("등원")));
    when(staff.places(owner, AcademyStaff.Right.ATTENDANCE)).thenReturn(List.of());
    // when / then
    assertThat(api.glance(owner, 4L, 3L).getBody()).containsOnlyKeys("homework", "prep");
  }
}
