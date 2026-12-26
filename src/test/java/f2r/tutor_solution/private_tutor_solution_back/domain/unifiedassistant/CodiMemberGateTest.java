package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartEntitlementService;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

class CodiMemberGateTest {
  private final AuthenticatedPrincipal member = new AuthenticatedPrincipal(70L, "member", "STUDENT");
  private final AuthenticatedPrincipal pupil = new AuthenticatedPrincipal(71L, "pupil", "STUDENT");
  private final NewStartEntitlementService entitlements = mock(NewStartEntitlementService.class);

  @SuppressWarnings("unchecked")
  private CodiMemberGate gate(boolean enabled) {
    ObjectProvider<NewStartEntitlementService> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(entitlements);
    when(entitlements.isThanksMember(any())).thenAnswer(i -> !pupil.equals(i.getArgument(0)));
    return new CodiMemberGate(provider, enabled);
  }

  @Test void givenThanksMember_whenAsked_thenOnlyThatStudentPasses() {
    // given
    var gate = gate(true);
    // when / then
    assertThat(gate.allows(member)).isTrue();
    assertThat(gate.allows(pupil)).isFalse();
    assertThat(gate.allows(new AuthenticatedPrincipal(1L, "admin", "ADMIN"))).isFalse();
    assertThat(gate.allows("anonymousUser")).isFalse();
    assertThat(gate.allows(null)).isFalse();
  }

  @Test void givenOpeningDay_whenGeneralMemberAsks_thenEntersWithoutThanksRights() {
    // given
    var gate = gate(true);
    var opening = java.time.LocalDate.of(2026, 12, 29);
    gate.openGeneral("2026-12-29");
    // when / then
    assertThat(gate.general(pupil, opening.minusDays(1))).isFalse();
    assertThat(gate.general(pupil, opening)).isTrue();
    assertThat(gate.general(new AuthenticatedPrincipal(-5L, "seat", "STUDENT_APP"), opening)).isFalse();
    assertThat(gate.general(new AuthenticatedPrincipal(3L, "tutor", "TUTOR"), opening)).isFalse();
    gate.openGeneral("2020-01-01");
    assertThat(gate.allows(pupil)).isTrue();
    assertThat(gate.thanks(pupil)).isFalse();
    assertThat(gate(false).allows(pupil)).isFalse();
  }

  @Test void givenAdmin_whenComingThroughTheMemberApp_thenSeesWhatMembersSee() throws Exception {
    // given: 회원 앱이 첫 화면을 열어 표시가 남는다
    var admin = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
    var access = new CodiAppAccess(mock(AcademyAssistantAdapter.class), Set.of()).members(gate(true));
    var pages = new CodiAppPageController(access, mock(CodiFirstSetup.class), mock(CodiMemberConsentRepository.class));
    var opened = new org.springframework.mock.web.MockHttpServletRequest();
    opened.addHeader("User-Agent", "Mozilla/5.0 CodiApp/login1");
    var response = new MockHttpServletResponse();
    try {
      org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
          new org.springframework.web.context.request.ServletRequestAttributes(opened));
      pages.enter(null, true, false, "", response, new ExtendedModelMap());
      // when: 로그인하고 돌아온 요청
      var back = new org.springframework.mock.web.MockHttpServletRequest();
      back.setCookies(response.getCookie(CodiMemberGate.VIEW));
      org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
          new org.springframework.web.context.request.ServletRequestAttributes(back));
      // then
      assertThat(pages.enter(admin, false, false, "", new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("codi_member_home");
      assertThat(access.workspace(admin)).isEqualTo(CodiAppAccess.PERSONAL);
      assertThat(gate(true).preview(admin)).isTrue();
      assertThat(gate(true).preview(member)).isFalse();
      // 답은 뒤 작업에서 만든다: 표시가 따라간다
      var jobs = new CodiTurnJobs();
      var seen = new java.util.concurrent.CompletableFuture<Boolean>();
      jobs.start(new CodiTurnJobs.Key(1L, 0L, java.util.UUID.randomUUID()), activity -> {
        seen.complete(gate(true).preview(admin));
        return null;
      });
      assertThat(seen.get(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
    } finally {
      org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }
    // 표시가 없는 곳(코디 앱·웹)에서는 지금처럼 원장용
    assertThat(pages.enter(admin, false, false, "", new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("redirect:/codi");
  }

  @Test void givenSwitchOff_whenMemberAsks_thenClosed() {
    // given / when / then
    assertThat(gate(false).allows(member)).isFalse();
  }

  @Test void givenMember_whenOpeningCodi_thenPersonalOnlyAndAcademyStaysClosed() {
    // given
    var access = new CodiAppAccess(mock(AcademyAssistantAdapter.class), Set.of()).members(gate(true));
    var model = new ExtendedModelMap();
    var consents = mock(CodiMemberConsentRepository.class);
    var answer = new CodiMemberConsent(70L, true, false, false, Instant.EPOCH);
    when(consents.findFirstByUserIdOrderByIdDesc(70L)).thenReturn(Optional.of(answer));
    var pages = new CodiAppPageController(access, mock(CodiFirstSetup.class), consents);
    // when
    String view = pages.page(member, new MockHttpServletResponse(), "", false, model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(model.get("member")).isEqualTo(true);
    assertThat(model.get("personal")).isEqualTo(true);
    assertThat(access.workspace(member)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(member)).isNull();
    assertThat(access.workspace(pupil)).isNull();
  }

  @Test void givenNoAnswerYet_whenOpeningCodi_thenChatOpensAndConsentOnlyWhenAsked() {
    // given
    var access = new CodiAppAccess(mock(AcademyAssistantAdapter.class), Set.of()).members(gate(true));
    var consents = mock(CodiMemberConsentRepository.class);
    var pages = new CodiAppPageController(access, mock(CodiFirstSetup.class), consents);
    var answer = new CodiMemberConsent(70L, false, false, false, Instant.EPOCH);
    // when / then: 답하지 않았어도 바로 대화로 들어간다
    assertThat(pages.page(member, new MockHttpServletResponse(), "", false, new ExtendedModelMap())).isEqualTo("codi_chat");
    // 회원이 열면 동의 화면을 보여 주고, 예전에 고른 것을 되살린다
    when(consents.findFirstByUserIdOrderByIdDesc(70L)).thenReturn(Optional.of(answer));
    var model = new ExtendedModelMap();
    assertThat(pages.page(member, new MockHttpServletResponse(), "", true, model)).isEqualTo("codi_member_consent");
    assertThat(model.get("picked")).isEqualTo(java.util.List.of());
    // 안내문이 바뀌면 예전에 고른 칸을 미리 체크하지 않는다
    answer.noticeVersion = 0;
    var again = new ExtendedModelMap();
    assertThat(pages.page(member, new MockHttpServletResponse(), "", true, again)).isEqualTo("codi_member_consent");
    assertThat(again.get("picked")).isNull();
  }

  @Test void givenMemberLink_whenOpened_thenInstallLoginNicknameOrCodiByState() {
    // given
    var access = new CodiAppAccess(mock(AcademyAssistantAdapter.class), Set.of()).members(gate(true));
    var pages = new CodiAppPageController(access, mock(CodiFirstSetup.class), mock(CodiMemberConsentRepository.class));
    // when / then
    assertThat(pages.enter(null, false, false, "", new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("codi_member_start");
    var toNaver = new MockHttpServletResponse();
    assertThat(pages.enter(null, true, false, "", toNaver, new ExtendedModelMap())).isEqualTo("redirect:/auth/naver/start?returnUrl=%2Fcodi%2Fin");
    assertThat(pages.enter(null, true, false, "Mozilla CodiApp/login1 F2RMember/2", new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("codi_member_login");
    assertThat(toNaver.getHeader("Referrer-Policy")).isEqualTo("no-referrer"); // 앱에서 왔다는 표시가 네이버로 가면 로그인이 막힌다
    assertThat(pages.enter(pupil, false, false, "", new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("codi_member_enter");
    var home = new ExtendedModelMap();
    assertThat(pages.enter(member, false, false, "", new MockHttpServletResponse(), home)).isEqualTo("codi_member_home");
    assertThat(home.get("mcpUrl")).isEqualTo("https://feel2real.co.kr/mcp/jipijigi");
    assertThat(pages.enter(new AuthenticatedPrincipal(1L, "admin", "ADMIN"), false, false, "", new MockHttpServletResponse(), new ExtendedModelMap())).isEqualTo("redirect:/codi");
  }
}
