package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.academycraft.AcademyCraftGateway;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class CodiAppAccessTest {
  private final AcademyAssistantAdapter academy = mock(AcademyAssistantAdapter.class);
  private final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(54L, "owner", "TUTOR");
  private final CodiAppAccess access = new CodiAppAccess(academy, Set.of(12L, 24L));

  private CodiAppPageController pageController(CodiAppAccess access) {
    var setup = mock(CodiFirstSetup.class);
    when(setup.progress(any())).thenReturn(new CodiFirstSetup.Progress(true, false, true));
    return new CodiAppPageController(access, setup);
  }

  @Test void givenEmptyListOrAdmin_whenOpeningApp_thenOriginalStartWithoutAcademyLookup() {
    // given
    var closed = new CodiAppAccess(academy, Set.of());
    var admin = new AuthenticatedPrincipal(2L, "admin", "ADMIN");
    // when / then
    assertThat(pageController(closed).page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThat(pageController(closed).page(admin, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    verifyNoInteractions(academy);
  }

  @Test void givenDifferentAcademyIds_whenDashboardAndCodiLoad_thenBothUseTheSameDefaultBinding() throws Exception {
    // given
    var admin = new AuthenticatedPrincipal(4L, "admin", "ADMIN");
    var gateway = mock(AcademyCraftGateway.class);
    var adapter = new AcademyAssistantAdapter(gateway);
    var pilot = new CodiAppAccess(adapter, Set.of(12L));
    var page = pageController(pilot);
    byte[] context = """
        {"academyId":1,"builditAcademyId":12,"role":"ACADEMY_OWNER",
         "academyOptions":[{"id":1,"name":"F2R"},{"id":2,"name":"다른 학원"}]}
        """.getBytes(StandardCharsets.UTF_8);
    // when / then
    for (var principal : List.of(admin, tutor)) {
      when(gateway.exchange(eq(principal), eq("GET"), eq("/api/rea/integration/context"), any()))
          .thenReturn(ResponseEntity.ok(context));
      assertThat(adapter.context(principal).path("academyId").longValue()).isEqualTo(1L);
      assertThat(page.page(principal, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
      assertThat(pilot.requireAcademy(principal)).isEqualTo(12L);
    }
  }

  @Test void givenDefaultAdminBindingHasNoF2rId_whenOpeningCodi_thenEvenMatchingReaIdDoesNotGrantAccess() throws Exception {
    // given
    var admin = new AuthenticatedPrincipal(4L, "admin", "ADMIN");
    var gateway = mock(AcademyCraftGateway.class);
    var pilot = new CodiAppAccess(new AcademyAssistantAdapter(gateway), Set.of(12L));
    when(gateway.exchange(eq(admin), eq("GET"), eq("/api/rea/integration/context"), any()))
        .thenReturn(ResponseEntity.ok("{\"academyId\":12,\"role\":\"ACADEMY_OWNER\"}".getBytes(StandardCharsets.UTF_8)));
    // when / then
    assertThat(pageController(pilot).page(admin, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThatThrownBy(() -> pilot.requireAcademy(admin)).isInstanceOf(CodiAppAccess.NotReady.class);
  }

  @Test void givenAdminDefaultMovesOutsideList_whenEnteringOrSubmitting_thenAccessRevoked() {
    // given
    var admin = new AuthenticatedPrincipal(4L, "admin", "ADMIN");
    when(academy.codiOwnerAcademyId(admin)).thenReturn(12L, 12L, 20L, 20L);
    var page = pageController(access);
    // when / then
    assertThat(page.page(admin, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
    assertThat(access.requireAcademy(admin)).isEqualTo(12L);
    assertThatThrownBy(() -> access.requireAcademy(admin)).isInstanceOf(CodiAppAccess.NotReady.class);
    assertThat(page.page(admin, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }

  @Test void givenKakaoShareKey_whenOpeningCodiChat_thenInviteButtonGetsTrimmedKey() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(24L);
    var page = pageController(access);
    org.springframework.test.util.ReflectionTestUtils.setField(page, "kakaoKey", "  public-js-key \n");
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    String view = page.page(tutor, new MockHttpServletResponse(), "", model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(model.getAttribute("kakaoKey")).isEqualTo("public-js-key");
  }

  @Test void givenNoKakaoShareKey_whenOpeningCodiChat_thenKeyIsBlankSoInviteFallsBackToShareOrCopy() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(24L);
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    pageController(access).page(tutor, new MockHttpServletResponse(), "", model);
    // then
    assertThat(model.getAttribute("kakaoKey")).isEqualTo("");
  }

  @Test void givenOwnerMovesOutsideList_whenSendingAgain_thenAccessRevoked() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(24L, 24L, 30L);
    var response = new MockHttpServletResponse();
    // when / then
    assertThat(pageController(access).page(tutor, response, "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    assertThat(access.requireAcademy(tutor)).isEqualTo(24L);
    assertThatThrownBy(() -> access.requireAcademy(tutor)).isInstanceOf(AccessDeniedException.class)
        .hasMessage(CodiAppAccess.PREPARING);
  }

  @Test void givenNonOwnerOrMissingAcademy_whenOpeningApp_thenOriginalStart() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    var page = pageController(access);
    // when / then
    assertThat(page.page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThat(page.page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }
}
