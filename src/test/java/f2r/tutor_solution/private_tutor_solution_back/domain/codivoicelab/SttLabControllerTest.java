package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab.SttLabController.Vote;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;

class SttLabControllerTest {
  private final CodiAppAccess access = mock(CodiAppAccess.class);
  private final SttCompare compare = mock(SttCompare.class);
  private final SttLabController controller = new SttLabController(access, compare);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR", null);
  private final AuthenticatedPrincipal stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR", null);

  private static MockHttpServletRequest audio(int bytes, String type) {
    var request = new MockHttpServletRequest("POST", SttLabController.API);
    request.setContentType(type);
    request.setContent(new byte[bytes]);
    return request;
  }

  private static void assertStatus(Throwable e, HttpStatus status) {
    assertThat(e).isInstanceOf(ResponseStatusException.class);
    assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(status);
  }

  @Test
  void given_학원원장_when_화면을_열면_then_비교화면과_엔진수를_준다() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);
    when(compare.availableCount()).thenReturn(3L);
    var model = new ExtendedModelMap();

    // when
    String view = controller.page(owner, new MockHttpServletResponse(), model);

    // then
    assertThat(view).isEqualTo("codi_stt_lab");
    assertThat(model.get("engineCount")).isEqualTo(3L);
  }

  @Test
  void given_학원이_열리지않은_계정_when_화면을_열면_then_코디로_돌려보낸다() {
    // given
    when(access.requireAcademy(stranger)).thenThrow(new AccessDeniedException("no"));

    // when / then
    assertThat(controller.page(stranger, new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("redirect:/codi");
  }

  @Test
  void given_학원이_열리지않은_계정_when_녹음을_보내면_then_403이고_엔진을_부르지_않는다() {
    // given
    when(access.requireAcademy(stranger)).thenThrow(new AccessDeniedException("no"));

    // when / then
    assertThatThrownBy(() -> controller.transcribe(stranger, audio(10, "audio/webm")))
        .satisfies(e -> assertStatus(e, HttpStatus.FORBIDDEN));
    verify(compare, never()).compare(any(), any());
  }

  @Test
  void given_8MB넘는_녹음_when_보내면_then_413이고_엔진을_부르지_않는다() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);

    // when / then
    assertThatThrownBy(() -> controller.transcribe(owner, audio(SttCompare.MAX_BYTES + 1, "audio/webm")))
        .satisfies(e -> assertStatus(e, HttpStatus.PAYLOAD_TOO_LARGE));
    verify(compare, never()).compare(any(), any());
  }

  @Test
  void given_받지않는_형식_when_보내면_then_415() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);

    // when / then
    assertThatThrownBy(() -> controller.transcribe(owner, audio(10, "audio/flac")))
        .satisfies(e -> assertStatus(e, HttpStatus.UNSUPPORTED_MEDIA_TYPE));
  }

  @Test
  void given_빈_녹음_when_보내면_then_400() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);

    // when / then
    assertThatThrownBy(() -> controller.transcribe(owner, audio(0, "audio/webm")))
        .satisfies(e -> assertStatus(e, HttpStatus.BAD_REQUEST));
  }

  @Test
  void given_학원원장의_녹음_when_보내면_then_엔진별_결과를_저장없이_돌려준다() throws Exception {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);
    var result = new SttCompare.Result("엔진 A", "openai", "gpt-transcribe", "ok", "안녕", 1.2, null);
    when(compare.compare(any(), any())).thenReturn(List.of(result));

    // when
    var response = controller.transcribe(owner, audio(10, "audio/webm;codecs=opus"));

    // then
    assertThat(response.getBody()).containsExactly(result);
    assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    verify(compare).compare(any(), any());
  }

  @Test
  void given_모르는_엔진_when_투표하면_then_400() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);
    when(compare.engineIds()).thenReturn(List.of("openai"));

    // when / then
    assertThatThrownBy(() -> controller.vote(owner, new Vote("evil engine", 1.0, 3, 3)))
        .satisfies(e -> assertStatus(e, HttpStatus.BAD_REQUEST));
  }

  @Test
  void given_학원이_열리지않은_계정_when_투표하면_then_403() {
    // given
    when(access.requireAcademy(stranger)).thenThrow(new AccessDeniedException("no"));

    // when / then
    assertThatThrownBy(() -> controller.vote(stranger, new Vote("openai", 1.0, 3, 3)))
        .satisfies(e -> assertStatus(e, HttpStatus.FORBIDDEN));
  }

  @Test
  void given_투표_when_로그한줄을_만들면_then_숫자는_범위로_자르고_글은_없다() {
    // given
    var vote = new Vote("gemini-smart", 1234.567, -5, 99);

    // when
    String line = SttLabController.line(vote);

    // then
    assertThat(line).isEqualTo("Codi stt vote engine=gemini-smart seconds=600.0 chars=0 candidates=10");
  }
}
