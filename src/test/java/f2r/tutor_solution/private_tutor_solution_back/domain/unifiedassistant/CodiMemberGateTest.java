package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartEntitlementService;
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
    // when
    String view = new CodiAppPageController(access, mock(CodiFirstSetup.class))
        .page(member, new MockHttpServletResponse(), "", model);
    // then
    assertThat(view).isEqualTo("codi_chat");
    assertThat(model.get("member")).isEqualTo(true);
    assertThat(model.get("personal")).isEqualTo(true);
    assertThat(model.get("mcpUrl")).isEqualTo("https://feel2real.co.kr/mcp");
    assertThat(access.workspace(member)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.enabledAcademy(member)).isNull();
    assertThat(access.workspace(pupil)).isNull();
  }
}
