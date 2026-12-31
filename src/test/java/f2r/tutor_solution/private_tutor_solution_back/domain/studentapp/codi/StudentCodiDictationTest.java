package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

class StudentCodiDictationTest {
  final StudentCodiService codi = mock(StudentCodiService.class);
  final CodiDictation dictation = mock(CodiDictation.class);
  final StudentCodiDictation api = new StudentCodiDictation(codi, dictation);

  static MockHttpServletRequest recording(int bytes) {
    var request = new MockHttpServletRequest();
    request.setContentType("audio/mp4");
    request.setContent(new byte[bytes]);
    return request;
  }

  @Test
  @DisplayName("given 동의한 학생의 아이패드 녹음 when 보내면 then 받아쓴 글만 돌려준다")
  void givenRecording_whenSending_thenReturnsText() throws Exception {
    // given
    when(dictation.transcribe(any(), any())).thenReturn("오늘 숙제 뭐야");
    // when
    var reply = api.dictation(StudentCodiServiceTest.student(7L, 3L), recording(10));
    // then
    assertThat(reply.getBody()).containsOnly(java.util.Map.entry("text", "오늘 숙제 뭐야"));
    assertThat(reply.getHeaders().getCacheControl()).contains("no-store");
  }

  @Test
  @DisplayName("given 동의 전이거나 오늘 몫을 다 쓴 학생 when 녹음을 보내면 then 받아쓰기를 부르지 않는다")
  void givenBlockedStudent_whenSending_thenNoTranscription() {
    // given
    when(codi.consentedMe(any())).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "먼저 동의"));
    // when / then
    assertThatThrownBy(() -> api.dictation(StudentCodiServiceTest.student(7L, 3L), recording(10))).hasMessageContaining("403");
    verifyNoInteractions(dictation);
  }

  @Test
  @DisplayName("given 너무 큰 녹음 when 보내면 then 413")
  void givenHugeRecording_whenSending_thenTooLarge() {
    // given
    var request = recording(StudentCodiDictation.MAX_BYTES + 1);
    // when / then
    assertThatThrownBy(() -> api.dictation(StudentCodiServiceTest.student(7L, 3L), request)).hasMessageContaining("413");
    verifyNoInteractions(dictation);
  }
}
