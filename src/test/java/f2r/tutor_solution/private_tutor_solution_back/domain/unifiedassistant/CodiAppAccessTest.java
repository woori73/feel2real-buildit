package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class CodiAppAccessTest {
  private final ParentNoticeService owners = mock(ParentNoticeService.class);
  private final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  private final CodiAppAccess access = new CodiAppAccess(owners, Set.of(12L, 24L));

  @Test void givenEmptyListOrAdmin_whenOpeningApp_thenOriginalStartWithoutAcademyLookup() {
    // given
    var closed = new CodiAppAccess(owners, Set.of());
    var admin = new AuthenticatedPrincipal(2L, "admin", "ADMIN");
    // when / then
    assertThat(new CodiAppPageController(closed).page(tutor, new MockHttpServletResponse())).isEqualTo("codi_start");
    assertThat(new CodiAppPageController(closed).page(admin, new MockHttpServletResponse())).isEqualTo("codi_start");
    verifyNoInteractions(owners);
  }

  @Test void givenAdminWithListedDefaultAcademy_whenEnteringOrSubmitting_thenOnlyOwnedDefaultPasses() {
    // given
    var admin = new AuthenticatedPrincipal(2L, "admin", "ADMIN");
    when(owners.appOwnerAcademyId(admin)).thenReturn(12L, 12L, 77L, null);
    var page = new CodiAppPageController(access);
    // when / then
    assertThat(page.page(admin, new MockHttpServletResponse())).isEqualTo("codi_chat");
    assertThat(access.requireAcademy(admin)).isEqualTo(12L);
    assertThatThrownBy(() -> access.requireAcademy(admin)).isInstanceOf(CodiAppAccess.NotReady.class);
    assertThat(page.page(admin, new MockHttpServletResponse())).isEqualTo("codi_start");
  }

  @Test void givenOwnerMovesOutsideList_whenSendingAgain_thenAccessRevoked() {
    // given
    when(owners.appOwnerAcademyId(tutor)).thenReturn(24L, 24L, 30L);
    var response = new MockHttpServletResponse();
    // when / then
    assertThat(new CodiAppPageController(access).page(tutor, response)).isEqualTo("codi_chat");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    assertThat(access.requireAcademy(tutor)).isEqualTo(24L);
    assertThatThrownBy(() -> access.requireAcademy(tutor)).isInstanceOf(AccessDeniedException.class)
        .hasMessage(CodiAppAccess.PREPARING);
  }

  @Test void givenNonOwnerOrMissingAcademy_whenOpeningApp_thenOriginalStart() {
    // given
    when(owners.appOwnerAcademyId(tutor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    var page = new CodiAppPageController(access);
    // when / then
    assertThat(page.page(tutor, new MockHttpServletResponse())).isEqualTo("codi_start");
    assertThat(page.page(tutor, new MockHttpServletResponse())).isEqualTo("codi_start");
  }
}
