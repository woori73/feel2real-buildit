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
    return new CodiAppPageController(access, setup, mock(CodiMemberConsentRepository.class));
  }

  @Test void givenEmptyListOrAdmin_whenOpeningApp_thenOriginalStartWithoutAcademyLookup() {
    // given
    var closed = new CodiAppAccess(academy, Set.of());
    var admin = new AuthenticatedPrincipal(2L, "admin", "ADMIN");
    // when / then
    assertThat(pageController(closed).page(tutor, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThat(pageController(closed).page(admin, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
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
      assertThat(page.page(principal, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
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
    assertThat(pageController(pilot).page(admin, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThatThrownBy(() -> pilot.requireAcademy(admin)).isInstanceOf(CodiAppAccess.NotReady.class);
  }

  @Test void givenAdminDefaultMovesOutsideList_whenEnteringOrSubmitting_thenAccessRevoked() {
    // given
    var admin = new AuthenticatedPrincipal(4L, "admin", "ADMIN");
    when(academy.codiOwnerAcademyId(admin)).thenReturn(12L, 12L, 20L, 20L);
    var page = pageController(access);
    // when / then
    assertThat(page.page(admin, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
    assertThat(access.requireAcademy(admin)).isEqualTo(12L);
    assertThatThrownBy(() -> access.requireAcademy(admin)).isInstanceOf(CodiAppAccess.NotReady.class);
    assertThat(page.page(admin, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }

  @Test void givenKakaoShareKey_whenOpeningCodiChat_thenInviteButtonGetsTrimmedKey() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(24L);
    var page = pageController(access);
    org.springframework.test.util.ReflectionTestUtils.setField(page, "kakaoKey", "  public-js-key \n");
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    String view = page.page(tutor, new MockHttpServletResponse(), "", false, model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(model.getAttribute("kakaoKey")).isEqualTo("public-js-key");
  }

  @Test void givenNoKakaoShareKey_whenOpeningCodiChat_thenKeyIsBlankSoInviteFallsBackToShareOrCopy() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(24L);
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    pageController(access).page(tutor, new MockHttpServletResponse(), "", false, model);
    // then
    assertThat(model.getAttribute("kakaoKey")).isEqualTo("");
  }

  @Test void givenOwnerMovesOutsideList_whenSendingAgain_thenAccessRevoked() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(24L, 24L, 30L);
    var response = new MockHttpServletResponse();
    // when / then
    assertThat(pageController(access).page(tutor, response, "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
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
    assertThat(page.page(tutor, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThat(page.page(tutor, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }

  // ── 초대 가입 자동 열기 · 관리자 켜기/끄기 · 개인 비서 ──

  private CodiAppAccess byInvite(java.util.function.LongPredicate invited, Set<Long> on, Set<Long> off) {
    return new CodiAppAccess(academy, invited, on, off);
  }

  @Test void givenAcademyMadeThroughInviteLink_whenNoAdminList_thenCodiOpensWithoutConfigOrRestart() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var access = byInvite(userId -> userId == 54L, Set.of(), Set.of());
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    String view = pageController(access).page(tutor, new MockHttpServletResponse(), "", false, model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(access.requireAcademy(tutor)).isEqualTo(77L);
    assertThat(model.getAttribute("personal")).isEqualTo(false);
  }

  @Test void givenAcademySignedUpWithoutInvite_whenNotOnAdminList_thenCodiStaysClosed() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var access = byInvite(userId -> false, Set.of(12L), Set.of());
    // when / then
    assertThat(pageController(access).page(tutor, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
    assertThat(access.workspace(tutor)).isNull();
    assertThatThrownBy(() -> access.requireWorkspace(tutor)).isInstanceOf(CodiAppAccess.NotReady.class);
  }

  @Test void givenNoInviteAndEmptyAdminList_whenOpening_thenClosedWithoutAcademyLookup() {
    // given
    var access = byInvite(userId -> false, Set.of(), Set.of());
    // when / then
    assertThat(access.workspace(tutor)).isNull();
    verifyNoInteractions(academy);
  }

  @Test void givenInvitedAcademy_whenAdminForcesOff_thenClosedAndNotDowngradedToPersonal() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var access = byInvite(userId -> true, Set.of(77L), Set.of(77L));
    // when / then
    assertThat(access.workspace(tutor)).isNull();
    assertThat(pageController(access).page(tutor, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }

  @Test void givenInvitedPersonWithoutAcademy_whenOpening_thenPersonalAssistantWithoutAcademyTools() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
    var access = byInvite(userId -> userId == 54L, Set.of(), Set.of());
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    String view = pageController(access).page(tutor, new MockHttpServletResponse(), "", false, model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(model.getAttribute("personal")).isEqualTo(true);
    assertThat(model.getAttribute("setupCount")).isNull();
    assertThat(access.requireWorkspace(tutor)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(tutor)).isNull();
    assertThatThrownBy(() -> access.requireAcademy(tutor)).isInstanceOf(CodiAppAccess.NotReady.class);
  }

  @Test void givenPersonWithoutAcademyOrInvite_whenOpening_thenOriginalStart() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    var access = byInvite(userId -> false, Set.of(12L), Set.of());
    // when / then
    assertThat(access.workspace(tutor)).isNull();
  }

  @Test void givenInviteeOfPersonalAssistant_whenOpening_thenOwnWorkspaceZeroNotInvitersAcademy() {
    // given: 학원 77의 원장(초대한 사람, 54)이 아니라 학원이 없는 사람(55)이 초대로 가입했다.
    var invitee = new AuthenticatedPrincipal(55L, "invitee", "TUTOR");
    when(academy.codiOwnerAcademyId(invitee)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var access = byInvite(userId -> userId == 55L, Set.of(77L), Set.of());
    // when
    Long workspace = access.workspace(invitee);
    // then: ② 업무 공간 0(개인 비서). 초대한 사람의 학원(77)은 열리지 않는다.
    assertThat(workspace).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(invitee)).isNull();
    assertThatThrownBy(() -> access.requireAcademy(invitee)).isInstanceOf(CodiAppAccess.NotReady.class);
    assertThat(access.workspace(tutor)).isEqualTo(77L);
  }

  @Test void givenPersonalSwitchOff_whenPersonalAssistantOpens_thenNotReady403() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
    var off = new CodiAppAccess(academy, userId -> true, Set.of(), Set.of(), false, Set.of());
    // when / then: ④ 전체 끄기 → 개인 비서 닫힘(403)
    assertThat(off.workspace(tutor)).isNull();
    assertThatThrownBy(() -> off.requireWorkspace(tutor)).isInstanceOf(AccessDeniedException.class)
        .hasMessage(CodiAppAccess.PREPARING);
    assertThat(pageController(off).page(tutor, new MockHttpServletResponse(), "", false, new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }

  @Test void givenPersonalSwitchOff_whenInvitedAcademyOwnerOpens_thenAcademyStillOpen() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var off = new CodiAppAccess(academy, userId -> true, Set.of(), Set.of(), false, Set.of());
    // when / then: 개인 비서 끄기는 학원 업무 공간에 영향을 주지 않는다.
    assertThat(off.requireAcademy(tutor)).isEqualTo(77L);
  }

  @Test void givenUserOnDisabledList_whenOpeningPersonalOrAcademy_thenClosedWithoutAcademyLookup() {
    // given
    var off = new CodiAppAccess(academy, userId -> true, Set.of(77L), Set.of(), true, Set.of(54L));
    // when / then: ④ 계정별 끄기 → 403, 학원 조회도 하지 않는다
    assertThat(off.workspace(tutor)).isNull();
    assertThatThrownBy(() -> off.requireWorkspace(tutor)).isInstanceOf(CodiAppAccess.NotReady.class);
    verifyNoInteractions(academy);
  }

  @Test void givenInvitedStudentOrParent_whenOpening_thenNotOpenedInThisStage() {
    // given
    var access = byInvite(userId -> true, Set.of(), Set.of());
    // when / then
    for (String role : List.of("STUDENT", "PARENT")) {
      assertThat(access.workspace(new AuthenticatedPrincipal(54L, "member", role))).isNull();
    }
    verifyNoInteractions(academy);
  }

  @Test void givenDemoAcademyTutor_whenNoInviteAndNoAdminList_thenOnlyTheDemoAcademyOpens() {
    // given
    var demo = mock(CodiDemoAcademy.class);
    when(demo.ownedBy(54L)).thenReturn(31L);
    when(demo.ownedBy(55L)).thenReturn(null);
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(31L);
    var access = new CodiAppAccess(academy, userId -> false, Set.of(), Set.of(), true, Set.of(), demo);
    var other = new AuthenticatedPrincipal(55L, "other", "TUTOR");
    // when / then
    assertThat(access.workspace(tutor)).isEqualTo(31L);
    assertThat(access.requireAcademy(tutor)).isEqualTo(31L);
    assertThat(access.workspace(other)).isNull();
    verify(academy, never()).codiOwnerAcademyId(other);
  }

  @Test void givenDemoAcademyDisabledByAdmin_whenOpening_thenStaysClosed() {
    // given
    var demo = mock(CodiDemoAcademy.class);
    when(demo.ownedBy(54L)).thenReturn(31L);
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(31L);
    var access = new CodiAppAccess(academy, userId -> false, Set.of(), Set.of(31L), true, Set.of(), demo);
    // when / then
    assertThat(access.workspace(tutor)).isNull();
  }
}
