package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

class AssistantCatalogApiTest {
  static final String ORIGIN = "https://feel2real.co.kr";
  final AssistantCatalog catalog = new AssistantCatalog();
  final AssistantInvites invites = mock();
  final AssistantMenu menu = mock();
  final AssistantCatalogApi api = new AssistantCatalogApi(catalog, invites, menu);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  AssistantCatalogApiTest() {
    ReflectionTestUtils.setField(api, "origins", List.of(ORIGIN));
  }

  @Test
  void givenOwner_whenListingCatalog_thenGuideAndEntriesNoStore() {
    // given
    var response = new MockHttpServletResponse();

    // when
    var view = api.list(response);

    // then
    assertThat(view.assistants()).isEqualTo(catalog.entries());
    assertThat(view.loginTitle()).isNotBlank();
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
  }

  @Test
  void givenForeignOrigin_whenInviting_thenForbiddenBeforeService() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", "https://other.example");

    // when / then
    assertThatThrownBy(() -> api.invite(owner, "gemini", request, new MockHttpServletResponse())).hasMessageContaining("403");
    verifyNoInteractions(invites);
  }

  @Test
  void givenSameOrigin_whenInviting_thenDelegatesWithSiteBase() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", ORIGIN);

    // when
    api.invite(owner, "gemini", request, new MockHttpServletResponse());

    // then
    verify(invites).invite(owner, "gemini", "https://feel2real.co.kr");
  }

  @Test
  void givenForeignOrigin_whenInstalling_thenForbiddenBeforeMenu() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", "https://other.example");

    // when / then
    assertThatThrownBy(() -> api.install(owner, "gemini", request, new MockHttpServletResponse())).hasMessageContaining("403");
    verifyNoInteractions(menu);
  }

  @Test
  void givenOwner_whenListingMine_thenDelegatesNoStore() {
    // given
    var response = new MockHttpServletResponse();

    // when
    api.mine(owner, response);

    // then
    verify(menu).mine(owner);
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
  }

  @Test
  void givenSameOrigin_whenRelaying_thenDelegatesBodyAndRequestIdNoStore() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", ORIGIN);
    var response = new MockHttpServletResponse();

    // when
    api.relay(owner, "perplexity", new AssistantCatalogApi.RelayRequest("relay-1", "답"), request, response);

    // then
    verify(invites).relay(owner, "perplexity", "relay-1", "답");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
  }

  @Test
  void givenForeignOrigin_whenRelaying_thenForbiddenBeforeService() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", "https://other.example");

    // when / then
    assertThatThrownBy(() -> api.relay(owner, "perplexity", new AssistantCatalogApi.RelayRequest("r", "답"), request,
        new MockHttpServletResponse())).hasMessageContaining("403");
    verifyNoInteractions(invites);
  }

  @Test
  void givenSameOrigin_whenInviting_thenMenuDecidesHelperDelivery() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", ORIGIN);
    var made = new AssistantInvites.Invite(null, "gemini", "Gemini", AssistantCatalog.Join.LINK, null, null, "한 줄", "p", false);
    when(invites.invite(owner, "gemini", "https://feel2real.co.kr")).thenReturn(made);
    when(menu.deliver(owner, made)).thenReturn(made.withHelper(true));

    // when
    var reply = api.invite(owner, "gemini", request, new MockHttpServletResponse());

    // then
    assertThat(reply.helper()).isTrue();
  }
}
