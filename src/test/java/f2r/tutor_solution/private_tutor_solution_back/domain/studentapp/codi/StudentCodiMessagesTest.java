package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class StudentCodiMessagesTest {
  private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-24T18:00:00");
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiMessageRepository repository = mock(StudentCodiMessageRepository.class);
  private final org.springframework.context.ApplicationEventPublisher events = mock(org.springframework.context.ApplicationEventPublisher.class);
  private final StudentCodiMessages api = new StudentCodiMessages(codi, repository, events,
      Clock.fixed(Instant.parse("2026-12-24T18:00:00+09:00"), ZoneId.of("Asia/Seoul")));

  @BeforeEach
  void signedInStudent() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    when(codi.consentedMe(student)).thenReturn(new StudentCodiService.Me(code, null, null));
  }

  @org.junit.jupiter.api.BeforeEach
  void savedAsGiven() {
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  @Test
  void givenLetterFromTeacher_whenStudentOpens_thenOldestFirstAndMarkedRead() {
    // given
    var teacher = new StudentCodiMessage(3L, 4L, true, "숙제 했어?", NOW.minusHours(1));
    var mine = new StudentCodiMessage(3L, 4L, false, "네", NOW.minusHours(2));
    when(repository.findByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNullOrderByMessageIdAsc(3L, 4L, true)).thenReturn(List.of(teacher));
    when(repository.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(3L, 4L)).thenReturn(List.of(teacher, mine));
    // when
    var list = api.mine(student).getBody();
    // then
    assertThat(list).extracting(StudentCodiMessages.View::body).containsExactly("네", "숙제 했어?");
    assertThat(list).extracting(StudentCodiMessages.View::mine).containsExactly(true, false);
    assertThat(teacher.getReadAt()).isEqualTo(NOW);
    assertThat(mine.getReadAt()).isNull();
  }

  @Test
  void givenStudentWrites_whenSending_thenSavedAsOwnLetter_andBlankOrTooLongIsRefused() {
    // given
    var saved = ArgumentCaptor.forClass(StudentCodiMessage.class);
    // when
    api.send(student, new StudentCodiMessages.Send("  내일 못 가요 "));
    // then
    verify(repository).save(saved.capture());
    assertThat(saved.getValue().getBody()).isEqualTo("내일 못 가요");
    assertThat(saved.getValue().isFromAcademy()).isFalse();
    assertThat(saved.getValue().getStudentId()).isEqualTo(4L);
    assertThatThrownBy(() -> api.send(student, new StudentCodiMessages.Send(" "))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> api.send(student, new StudentCodiMessages.Send("가".repeat(1001)))).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenTeachersLetter_whenStudentDeletes_thenNotFound() {
    // given: 학생이 보낸 글 가운데 9번은 없다
    // when / then
    assertThatThrownBy(() -> api.remove(student, 9L)).isInstanceOf(ResponseStatusException.class);
    verify(repository).deleteByMessageIdAndBusinessIdAndStudentIdAndFromAcademy(9L, 3L, 4L, false);
    verify(repository, never()).delete(any());
  }

  @Test
  void givenLetterSaved_whenWritten_thenTellsWhoWroteIt() {
    // given / when
    api.write(3L, 4L, true, "내일 봐요");
    api.write(3L, 4L, false, "네");
    // then
    verify(events).publishEvent((Object) new StudentCodiMessages.Written(null, 3L, 4L, true));
    verify(events).publishEvent((Object) new StudentCodiMessages.Written(null, 3L, 4L, false));
  }

  @Test
  void givenCodiLetter_whenEitherSideReads_thenShownAsCodiAndNotAsMine() {
    // given
    when(repository.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(3L, 4L))
        .thenReturn(List.of(StudentCodiMessage.fromCodi(3L, 4L, "주제부터 정해 볼까?", java.time.LocalDateTime.parse("2026-12-24T20:00:00"))));
    // when
    var teacher = api.thread(3L, 4L, true);
    var student = api.thread(3L, 4L, false);
    // then
    assertThat(teacher).singleElement().satisfies(v -> { assertThat(v.codi()).isTrue(); assertThat(v.mine()).isFalse(); });
    assertThat(student).singleElement().satisfies(v -> { assertThat(v.codi()).isTrue(); assertThat(v.mine()).isFalse(); });
  }
}
