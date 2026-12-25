package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.SchoolOrders;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class TeacherAppPushTest {
  private static final String PHONE = "https://web.push.apple.com/abc";
  private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-24T22:30:00");
  private final AuthenticatedPrincipal teacher = new AuthenticatedPrincipal(7L, "owner", "TUTOR", null);
  private final EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  private final TeacherAppPushTargetRepository targets = mock(TeacherAppPushTargetRepository.class);
  private final StudentCodiPushSender sender = mock(StudentCodiPushSender.class);
  private final StudentCodiMessageRepository messages = mock(StudentCodiMessageRepository.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final TeacherAppNews news = mock(TeacherAppNews.class);
  private final TeacherAppPush api = new TeacherAppPush(access, targets, sender, messages, students, news);

  @BeforeEach
  void teacherOfOneAcademy() {
    when(access.allowedBusinesses(teacher)).thenReturn(List.of(new EasyBusinessResponse(3L, "A", "학원")));
    when(sender.send(anyString())).thenReturn(201);
  }

  private static TeacherAppPushTarget target(long user, long business) {
    return new TeacherAppPushTarget(user, business, PHONE, StudentCodiPush.hash(PHONE), NOW);
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenNewPhone_whenTurningOn_thenRingsOnceAndIsSavedForOwnAcademy() {
    // given
    ArgumentCaptor<List<TeacherAppPushTarget>> saved = ArgumentCaptor.forClass(List.class);
    // when
    api.on(teacher, new TeacherAppPush.Phone(PHONE, true));
    // then
    verify(sender).send(PHONE);
    verify(targets).saveAll(saved.capture());
    assertThat(saved.getValue()).singleElement().satisfies(t -> {
      assertThat(t.getUserId()).isEqualTo(7L);
      assertThat(t.getBusinessId()).isEqualTo(3L);
    });
  }

  @Test
  void givenPhoneAlreadyOn_whenAppOpensAgain_thenNoRingNoDuplicate_andLostAcademyIsRemoved() {
    // given
    var current = target(7L, 3L);
    var lost = target(7L, 9L);
    when(targets.findByEndpointHash(StudentCodiPush.hash(PHONE))).thenReturn(List.of(current, lost));
    // when
    api.on(teacher, new TeacherAppPush.Phone(PHONE, false));
    // then
    verify(sender, never()).send(any());
    verify(targets).deleteAll(List.of(lost));
    verify(targets).saveAll(List.of());
  }

  @Test
  void givenBadAddressOrFailedRingOrNoAcademy_whenTurningOn_thenNothingIsSaved() {
    // given
    var stranger = new AuthenticatedPrincipal(8L, "x", "TUTOR", null);
    when(access.allowedBusinesses(stranger)).thenReturn(List.of());
    when(sender.send(PHONE)).thenReturn(0);
    // when / then
    assertThatThrownBy(() -> api.on(teacher, new TeacherAppPush.Phone("https://evil.example/x", true))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> api.on(teacher, new TeacherAppPush.Phone(PHONE, true))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.on(stranger, new TeacherAppPush.Phone(PHONE, true))).isInstanceOf(ResponseStatusException.class);
    verify(targets, never()).saveAll(any());
  }

  @Test
  void givenStudentWrote_whenTelling_thenOnlyThatAcademysPhonesRing_andGonePhoneIsForgotten() {
    // given
    var gone = target(7L, 3L);
    when(targets.findByBusinessId(3L)).thenReturn(List.of(gone));
    when(sender.send(PHONE)).thenReturn(410);
    // when
    api.tell(new StudentCodiMessages.Written(1L, 3L, 4L, true));
    verify(sender, never()).send(any());
    api.tell(new StudentCodiMessages.Written(2L, 3L, 4L, false));
    // then
    verify(targets).delete(gone);
  }

  @Test
  void givenUnreadLetter_whenPhoneAsksForText_thenStudentNameAndLetter_andFriendlyTextWhenNone() {
    // given
    var student = mock(EasyStudent.class);
    when(student.getName()).thenReturn("하늘");
    when(students.findById(4L)).thenReturn(Optional.of(student));
    when(messages.findFirstByBusinessIdInAndFromAcademyAndReadAtIsNullOrderByMessageIdDesc(List.of(3L), false))
        .thenReturn(Optional.of(new StudentCodiMessage(3L, 4L, false, "내일 10분 늦어요", NOW)), Optional.empty());
    // when
    var phone = new TeacherAppPush.Phone(PHONE, false);
    when(news.pending(7L, PHONE)).thenReturn(Optional.of(Map.of("title", "새 기능")), Optional.empty());
    var told = api.message(teacher, phone).getBody();
    var first = api.message(teacher, phone).getBody();
    var none = api.message(teacher, null).getBody();
    // then
    assertThat(told).containsEntry("title", "새 기능");
    assertThat(first).containsEntry("title", "하늘").containsEntry("body", "내일 10분 늦어요");
    assertThat(none).containsEntry("title", "코디 원장용");
  }

  @Test
  void givenNewSchoolOrder_whenTelling_thenAdminPhoneRingsOnceEvenWithTwoAcademies() {
    // given
    when(targets.findAdmins()).thenReturn(List.of(target(7L, 3L), target(7L, 9L)));
    // when
    api.ordered(new SchoolOrders.Ordered(1L));
    // then
    verify(sender).send(PHONE);
  }

  @Test
  void givenJustOrdered_whenPhoneAsksWhatRang_thenAdminSeesOrder_andTeacherDoesNot() {
    // given
    var orders = mock(SchoolOrders.class);
    when(news.pending(any(), any())).thenReturn(Optional.empty());
    when(orders.newest(any())).thenReturn(Map.of("school", "견본고", "grade", 10, "subject", "영어", "count", 40));
    api.setOrders(orders);
    // when
    var admin = api.message(new AuthenticatedPrincipal(1L, "admin", "ADMIN", null), null).getBody();
    var tutor = api.message(teacher, null).getBody();
    // then
    assertThat(admin).containsEntry("title", "새 예상문제 의뢰").containsEntry("body", "견본고 고1 영어 40문항");
    assertThat(tutor).doesNotContainEntry("title", "새 예상문제 의뢰");
  }
}
