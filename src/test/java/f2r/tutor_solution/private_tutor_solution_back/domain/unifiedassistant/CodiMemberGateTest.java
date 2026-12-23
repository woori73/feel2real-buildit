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
    assertThat(model.get("mcpUrl")).isEqualTo("https://feel2real.co.kr/mcp/jipijigi");
    assertThat(access.workspace(member)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(member)).isNull();
    assertThat(access.workspace(pupil)).isNull();
  }

  @Test void givenNoAnswerOldNoticeOrChange_whenOpeningCodi_thenConsentPageComesFirst() {
    // given
    var access = new CodiAppAccess(mock(AcademyAssistantAdapter.class), Set.of()).members(gate(true));
    var consents = mock(CodiMemberConsentRepository.class);
    var pages = new CodiAppPageController(access, mock(CodiFirstSetup.class), consents);
    var answer = new CodiMemberConsent(70L, false, false, false, Instant.EPOCH);
    // when / then: 아직 답하지 않음
    assertThat(pages.page(member, new MockHttpServletResponse(), "", false, new ExtendedModelMap())).isEqualTo("codi_member_consent");
    // 모두 고르지 않았어도 답한 것이라 다시 묻지 않고, 바꾸기로 열면 다시 보여 준다
    when(consents.findFirstByUserIdOrderByIdDesc(70L)).thenReturn(Optional.of(answer));
    assertThat(pages.page(member, new MockHttpServletResponse(), "", false, new ExtendedModelMap())).isEqualTo("codi_chat");
    var model = new ExtendedModelMap();
    assertThat(pages.page(member, new MockHttpServletResponse(), "", true, model)).isEqualTo("codi_member_consent");
    assertThat(model.get("picked")).isEqualTo(java.util.List.of());
    // 안내문이 바뀌면 다시 묻는다
    answer.noticeVersion = 0;
    var again = new ExtendedModelMap();
    assertThat(pages.page(member, new MockHttpServletResponse(), "", false, again)).isEqualTo("codi_member_consent");
    assertThat(again.get("picked")).isNull();
  }
}
