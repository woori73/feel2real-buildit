package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StudentCodiFeedbackRoomTest {
  private final AssistantRoomService rooms = mock(AssistantRoomService.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final StudentCodiFeedbackRoom room = new StudentCodiFeedbackRoom(rooms, students, 1L);
  private StudentCodiService.Me me;

  @BeforeEach
  void writer() {
    var writer = student("김민수");
    when(writer.getSchool()).thenReturn("가명중");
    when(writer.getGrade()).thenReturn(Byte.valueOf((byte) 2));
    me = new StudentCodiService.Me(null, writer, null);
    var all = List.of(writer, student("박하늘"));
    when(students.findAllByOrderByNameAsc()).thenReturn(all);
  }

  private static EasyStudent student(String name) {
    var s = mock(EasyStudent.class);
    when(s.getName()).thenReturn(name);
    return s;
  }

  @Test
  void givenWrittenIdea_whenPosting_thenOnlyMiddleOfNameIsHiddenAndOtherNamesAndPhoneAreMasked() {
    // given
    var idea = new StudentCodiService.Idea("ISSUE", "박하늘이랑 화면이 달라요 010-1234-5678", null);
    // when
    room.post(me, idea);
    // then
    var body = ArgumentCaptor.forClass(String.class);
    verify(rooms).postFeedback(eq(1L), anyString(), eq("학생 앱 의견"), body.capture());
    assertThat(body.getValue()).startsWith("[학생 앱 · 불편 신고]\n보낸 학생: 김○수(").contains("박○○이랑 화면이 달라요 [번호]")
        .doesNotContain("김민수").doesNotContain("하늘");
  }

  @Test
  void givenOnlyThumb_whenPosting_thenNothingGoesToTheRoom() {
    // given
    var idea = new StudentCodiService.Idea("FEEDBACK", " ", 1);
    // when
    room.post(me, idea);
    // then
    verifyNoInteractions(rooms);
  }

  @Test
  void givenRoomIsClosed_whenPosting_thenStudentSeesNoError() {
    // given
    when(rooms.postFeedback(anyLong(), any(), any(), any())).thenThrow(new IllegalStateException("닫힘"));
    // when / then
    assertThatCode(() -> room.post(me, new StudentCodiService.Idea("SUGGESTION", "글씨를 크게", null))).doesNotThrowAnyException();
  }

  @Test
  void givenIdeaRequest_whenSent_thenSavedInAcademyRecordBeforeTheRoom() {
    // given
    var codi = mock(StudentCodiService.class);
    var feedback = mock(StudentCodiFeedbackRoom.class);
    var api = new StudentCodiController(codi, null, null, null, feedback);
    var principal = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
    var idea = new StudentCodiService.Idea("ISSUE", "글씨가 작아요", null);
    when(codi.consentedMe(principal)).thenReturn(me);
    // when
    api.idea(principal, idea);
    // then
    var order = inOrder(codi, feedback);
    order.verify(codi).contribute(principal, idea);
    order.verify(feedback).post(me, idea);
  }
}
