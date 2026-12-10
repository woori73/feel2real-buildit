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

  @Test void givenEmptyListOrAdmin_whenOpeningApp_thenPersonalAssistantWithoutAcademyLookup() {
    // given
    var closed = new CodiAppAccess(academy, Set.of());
    var admin = new AuthenticatedPrincipal(2L, "admin", "ADMIN");
    // when / then: 학원 업무 공간은 열리지 않지만 개인 비서는 연다(원장 결정 2026-12-10).
    for (var principal : List.of(tutor, admin)) {
      var model = new org.springframework.ui.ExtendedModelMap();
      assertThat(pageController(closed).page(principal, new MockHttpServletResponse(), "", model)).isEqualTo("codi_chat");
      assertThat(model.getAttribute("personal")).isEqualTo(true);
    }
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
    // when / then: 학원은 열리지 않고 개인 비서만.
    assertThat(pilot.workspace(admin)).isEqualTo(CodiAppAccess.PERSONAL);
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
    var model = new org.springframework.ui.ExtendedModelMap();
    assertThat(page.page(admin, new MockHttpServletResponse(), "", model)).isEqualTo("codi_chat");
    assertThat(model.getAttribute("personal")).isEqualTo(true);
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

  @Test void givenNonOwnerOrMissingAcademy_whenOpeningApp_thenPersonalAssistant() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    var page = pageController(access);
    // when / then
    assertThat(page.page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
    assertThat(page.page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_chat");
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
    String view = pageController(access).page(tutor, new MockHttpServletResponse(), "", model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(access.requireAcademy(tutor)).isEqualTo(77L);
    assertThat(model.getAttribute("personal")).isEqualTo(false);
  }

  @Test void givenAcademySignedUpWithoutInvite_whenNotOnAdminList_thenAcademyStaysClosedButPersonalOpens() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var access = byInvite(userId -> false, Set.of(12L), Set.of());
    // when / then: 학원 77의 업무 공간(학원 데이터)은 닫힌 채 개인 비서만 열린다.
    assertThat(access.workspace(tutor)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(tutor)).isNull();
    assertThatThrownBy(() -> access.requireAcademy(tutor)).isInstanceOf(CodiAppAccess.NotReady.class);
  }

  @Test void givenNoInviteAndEmptyAdminList_whenOpening_thenPersonalWithoutAcademyLookup() {
    // given
    var access = byInvite(userId -> false, Set.of(), Set.of());
    // when / then
    assertThat(access.workspace(tutor)).isEqualTo(CodiAppAccess.PERSONAL);
    verifyNoInteractions(academy);
  }

  @Test void givenInvitedAcademy_whenAdminForcesOff_thenClosedAndNotDowngradedToPersonal() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenReturn(77L);
    var access = byInvite(userId -> true, Set.of(77L), Set.of(77L));
    // when / then
    assertThat(access.workspace(tutor)).isNull();
    assertThat(pageController(access).page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
  }

  @Test void givenInvitedPersonWithoutAcademy_whenOpening_thenPersonalAssistantWithoutAcademyTools() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
    var access = byInvite(userId -> userId == 54L, Set.of(), Set.of());
    var model = new org.springframework.ui.ExtendedModelMap();
    // when
    String view = pageController(access).page(tutor, new MockHttpServletResponse(), "", model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(model.getAttribute("personal")).isEqualTo(true);
    assertThat(model.getAttribute("setupCount")).isNull();
    assertThat(access.requireWorkspace(tutor)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(tutor)).isNull();
    assertThatThrownBy(() -> access.requireAcademy(tutor)).isInstanceOf(CodiAppAccess.NotReady.class);
  }

  @Test void givenPersonWithoutAcademyOrInvite_whenOpening_thenPersonalAssistant() {
    // given
    when(academy.codiOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    var access = byInvite(userId -> false, Set.of(12L), Set.of());
    // when / then
    assertThat(access.workspace(tutor)).isEqualTo(CodiAppAccess.PERSONAL);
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
    assertThat(pageController(off).page(tutor, new MockHttpServletResponse(), "", new org.springframework.ui.ExtendedModelMap())).isEqualTo("codi_start");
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

  @Test void givenStudentGeneralOrCreatorAccount_whenOpening_thenPersonalAssistantWithoutAcademyLookup() {
    // given: 역할과 코디 사용을 나눈다. 초대·목록이 있어도 학원 업무 공간은 원장 역할에만.
    var access = byInvite(userId -> true, Set.of(77L), Set.of());
    // when / then
    for (String role : List.of("STUDENT", "CREATOR", "PARENT")) {
      var member = new AuthenticatedPrincipal(54L, "member", role);
      assertThat(access.workspace(member)).isEqualTo(CodiAppAccess.PERSONAL);
      assertThatThrownBy(() -> access.requireAcademy(member)).isInstanceOf(CodiAppAccess.NotReady.class);
    }
    verifyNoInteractions(academy);
  }

  @Test void givenNoLogin_whenOpening_thenClosed() {
    // given
    var access = byInvite(userId -> true, Set.of(), Set.of());
    // when / then
    assertThat(access.workspace(null)).isNull();
    assertThat(access.workspace(new AuthenticatedPrincipal(null, "x", "STUDENT"))).isNull();
  }

  @Test void givenAcademyCraftTeacher_whenOpeningCodi_thenPersonalOnlyAndAcademyToolsDenied() throws Exception {
    // given: 학원 77 소속 강사(TEACHER). 반·학생 연결 자료가 없어 학원 도구는 열지 않는다.
    var teacher = new AuthenticatedPrincipal(60L, "teacher", "TUTOR");
    var gateway = mock(AcademyCraftGateway.class);
    when(gateway.exchange(eq(teacher), eq("GET"), eq("/api/rea/integration/context"), any()))
        .thenReturn(ResponseEntity.ok("{\"academyId\":7,\"builditAcademyId\":77,\"role\":\"TEACHER\"}".getBytes(StandardCharsets.UTF_8)));
    var access = new CodiAppAccess(new AcademyAssistantAdapter(gateway), userId -> true, Set.of(77L), Set.of());
    // when / then
    assertThat(access.workspace(teacher)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(teacher)).isNull();
    assertThatThrownBy(() -> access.requireAcademy(teacher)).isInstanceOf(CodiAppAccess.NotReady.class);
  }
}
