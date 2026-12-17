package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class CodiAssistantNoticesTest {
  private final AssistantRoomService rooms = mock(AssistantRoomService.class);
  private final CodiAssistantNotices notices = new CodiAssistantNotices(rooms);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "tester", "TUTOR", "s");

  @Test
  void givenToktokNotice_whenPost_thenRelayedToDefaultRoomOnce() {
    // given
    when(rooms.ensureDefault(owner)).thenReturn(new AssistantRoomService.RoomView(3L, "내 비서방", "", "OPEN", "", ""));
    // when
    notices.post(owner, "톡톡박사", "카카오 톡톡박사", "내일 기차표 예약하세요", "k1");
    // then
    verify(rooms).postAsRelay(eq(owner), eq(3L), eq(CodiAssistantNotices.requestId(7L, "k1")), eq("톡톡박사"),
        eq("[알림] 카카오 톡톡박사\n내일 기차표 예약하세요"), isNull());
  }

  @Test
  void givenSameKey_whenRequestId_thenSameValueAndUserScoped() {
    // given / when / then
    assertThat(CodiAssistantNotices.requestId(7L, "k")).isEqualTo(CodiAssistantNotices.requestId(7L, "k"));
    assertThat(CodiAssistantNotices.requestId(7L, "k")).isNotEqualTo(CodiAssistantNotices.requestId(8L, "k"));
  }

  @Test
  void givenEmptyNotice_whenPost_thenBadRequestAndNothingPosted() {
    // given / when / then
    assertThatThrownBy(() -> notices.post(owner, "뮤즈", " ", null, "k")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> notices.post(owner, "", "제목", "본문", "k")).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(rooms);
  }

  @Test
  void givenDigitsAndLongText_whenClean_thenMaskedAndClipped() {
    // given / when / then
    assertThat(CodiAssistantNotices.clean("인증번호 123456\n확인", 200)).isEqualTo("인증번호 **** 확인");
    assertThat(CodiAssistantNotices.clean("가".repeat(300), 200)).hasSize(200);
    assertThat(CodiAssistantNotices.clean(null, 20)).isEmpty();
  }

  @Test
  void givenTitleOnlyOrTextOnly_whenBody_thenOneLine() {
    // given / when / then
    assertThat(CodiAssistantNotices.body("제목", "")).isEqualTo("[알림] 제목");
    assertThat(CodiAssistantNotices.body("", "본문")).isEqualTo("[알림] 본문");
  }
}
