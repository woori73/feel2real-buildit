package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab.DuplexVoiceLabController.Report;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab.DuplexVoiceLabController.Start;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab.DuplexVoiceSessions.Backchannel;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;

class DuplexVoiceLabControllerTest {
  private final CodiAppAccess access = mock(CodiAppAccess.class);
  private final DuplexVoiceSessions sessions = mock(DuplexVoiceSessions.class);
  private final DuplexVoiceLabController controller = new DuplexVoiceLabController(access, sessions);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR", null);
  private final AuthenticatedPrincipal stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR", null);
  private final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "admin", "ADMIN", null);

  @Test
  void given_학원원장_when_화면을_열면_then_시험화면과_사용가능_여부를_준다() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);
    when(sessions.available()).thenReturn(true);
    ExtendedModelMap model = new ExtendedModelMap();

    // when
    String view = controller.page(owner, new MockHttpServletResponse(), model);

    // then
    assertThat(view).isEqualTo("codi_voice_lab");
    assertThat(model.get("available")).isEqualTo(true);
  }

  @Test
  void given_학원이_열리지않은_계정_when_화면을_열면_then_코디로_돌려보낸다() {
    // given
    when(access.requireAcademy(stranger)).thenThrow(new AccessDeniedException("no"));

    // when
    String view = controller.page(stranger, new MockHttpServletResponse(), new ExtendedModelMap());

    // then
    assertThat(view).isEqualTo("redirect:/codi");
  }

  @Test
  void given_학원이_열리지않은_계정_when_대화를_시작하면_then_403이고_대화를_만들지_않는다() {
    // given
    when(access.requireAcademy(stranger)).thenThrow(new AccessDeniedException("no"));

    // when / then
    assertThatThrownBy(() -> controller.start(stranger, new Start(Backchannel.NORMAL)))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    verify(sessions, never()).open(any());
  }

  @Test
  void given_로그인하지_않음_when_대화를_시작하면_then_403이다() {
    // given / when / then
    assertThatThrownBy(() -> controller.start(null, null)).isInstanceOf(ResponseStatusException.class);
    verify(sessions, never()).open(any());
  }

  @Test
  void given_학원원장_when_대화를_시작하면_then_대화id와_짧은열쇠를_저장하지_않게_돌려준다() {
    // given
    when(access.requireAcademy(owner)).thenReturn(3L);
    DuplexVoiceSessions.Session session = new DuplexVoiceSessions.Session("int-1", "auth_tokens/abc", "t");
    when(sessions.open(Backchannel.LOW)).thenReturn(session);

    // when
    var response = controller.start(owner, new Start(Backchannel.LOW));

    // then
    assertThat(response.getBody()).isEqualTo(session);
    assertThat(response.getHeaders().getCacheControl()).contains("no-store");
  }

  @Test
  void given_관리자_when_대화를_시작하면_then_학원확인_없이_연다() {
    // given
    when(sessions.open(null)).thenReturn(new DuplexVoiceSessions.Session("i", "auth_tokens/x", "t"));

    // when
    var response = controller.start(admin, null);

    // then
    assertThat(response.getBody().interactionId()).isEqualTo("i");
    verify(access, never()).requireAcademy(any());
  }

  @Test
  void given_학원이_열리지않은_계정_when_요약을_보내면_then_403이다() {
    // given
    when(access.requireAcademy(stranger)).thenThrow(new AccessDeniedException("no"));

    // when / then
    assertThatThrownBy(() -> controller.report(stranger, new Report(1, 1, 1, 0, 0, 1, false, null)))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void given_요약값_when_로그줄을_만들면_then_숫자는_범위로_자르고_오류는_고정분류만_남긴다() {
    // given
    Report report = new Report(125, 6, 7, 2, -3, 999_999, true, "원장님 말씀 내용");

    // when
    String line = DuplexVoiceLabController.line(report);

    // then
    assertThat(line).isEqualTo("Codi duplex voice session seconds=125 user_turns=6 model_turns=7 user_over_model=2"
        + " model_over_user=0 billed_seconds=86400 camera=true error=other");
  }

  @Test
  void given_빈요약_when_로그줄을_만들면_then_0과_대시로_채운다() {
    // given
    Report report = new Report(null, null, null, null, null, null, null, null);

    // when
    String line = DuplexVoiceLabController.line(report);

    // then
    assertThat(line).endsWith("billed_seconds=0 camera=false error=-");
  }
}
