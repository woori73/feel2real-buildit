package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class StudentCodiRoomTest {
  private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-24T20:00:00");
  private final StudentCodiMessageRepository messages = mock(StudentCodiMessageRepository.class);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiRoom room = new StudentCodiRoom(messages, codi);

  private static StudentCodiMessage said(long id, StudentCodiMessage m) {
    ReflectionTestUtils.setField(m, "messageId", id);
    return m;
  }

  private static StudentCodiMessage student(long id, String body, LocalDateTime at) {
    return said(id, new StudentCodiMessage(3L, 4L, false, body, at));
  }

  private static StudentCodiMessage teacher(long id, String body) {
    return said(id, new StudentCodiMessage(3L, 4L, true, body, NOW));
  }

  private static StudentCodiMessage codi(long id) {
    return said(id, StudentCodiMessage.fromCodi(3L, 4L, "주제는 정했어?", NOW));
  }

  @Test
  void givenAssessmentTalk_whenStudentWrites_thenCodiReadsTheRoomAndAnswersThere() {
    // given
    when(messages.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(3L, 4L))
        .thenReturn(List.of(student(2, "수행평가 뭐부터 해요?", NOW), teacher(1, "환경 주제로 하자")));
    when(codi.roomReply(3L, 4L, "선생님: 환경 주제로 하자\n학생: 수행평가 뭐부터 해요?")).thenReturn(Optional.of("환경에서 뭐가 궁금해?"));
    var saved = ArgumentCaptor.forClass(StudentCodiMessage.class);
    // when
    room.listen(new StudentCodiMessages.Written(2L, 3L, 4L, false));
    // then
    verify(messages).save(saved.capture());
    assertThat(saved.getValue().isByCodi()).isTrue();
    assertThat(saved.getValue().getBody()).isEqualTo("환경에서 뭐가 궁금해?");
    assertThat(saved.getValue().getNotifiedAt()).isNotNull();
  }

  @Test
  void givenOrdinaryTalk_whenWritten_thenNoAiIsCalled() {
    // given
    when(messages.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(3L, 4L))
        .thenReturn(List.of(student(2, "내일 10분 늦어요", NOW), teacher(1, "내일 봐요")));
    // when
    room.listen(new StudentCodiMessages.Written(2L, 3L, 4L, false));
    // then
    verify(codi, never()).roomReply(anyLong(), anyLong(), anyString());
  }

  @Test
  void givenDifferentLastLetters_whenDecidingToJoin_thenOnlyCallsAndQuickFollowUps() {
    // given / when / then
    assertThat(StudentCodiRoom.called(List.of(teacher(1, "코디야, 개요 질문 해 줘")), 1L)).isTrue();
    assertThat(StudentCodiRoom.called(List.of(student(2, "플라스틱이요", NOW.plusMinutes(3)), codi(1)), 2L)).isTrue();
    assertThat(StudentCodiRoom.called(List.of(student(2, "플라스틱이요", NOW.plusHours(3)), codi(1)), 2L)).isFalse();
    assertThat(StudentCodiRoom.called(List.of(teacher(2, "좋은데?"), codi(1)), 2L)).isFalse();
    assertThat(StudentCodiRoom.called(List.of(student(1, "숙제 다 했어요: 수행평가 개요", NOW).about("HOMEWORK", 9L)), 1L)).isFalse();
    assertThat(StudentCodiRoom.called(List.of(teacher(1, "코디")), 2L)).isFalse();
  }

  @Test
  void givenCodiStaysQuietOrFails_whenListening_thenNothingIsWritten() {
    // given
    when(messages.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(3L, 4L)).thenReturn(List.of(student(2, "수행평가요", NOW)));
    when(codi.roomReply(anyLong(), anyLong(), anyString())).thenReturn(Optional.empty()).thenThrow(new IllegalStateException("x"));
    // when
    room.listen(new StudentCodiMessages.Written(2L, 3L, 4L, false));
    room.listen(new StudentCodiMessages.Written(2L, 3L, 4L, false));
    // then
    verify(messages, never()).save(any());
  }
}
