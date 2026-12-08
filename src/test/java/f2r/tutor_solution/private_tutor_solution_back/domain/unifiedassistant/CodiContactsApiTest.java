package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CodiContactsApiTest {
  private final CodiContactMatch matcher = mock(CodiContactMatch.class);
  private final CodiAppAccess access = mock(CodiAppAccess.class);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(54L, "owner", "TUTOR");
  private final CodiContactsApi api = new CodiContactsApi(matcher, access);

  @Test void givenAllowedOwner_whenMatching_thenReturnsMatchedHashesWithoutCaching() {
    // given
    String hash = CodiContactMatch.hash("01033334444");
    when(matcher.match(54L, List.of(hash))).thenReturn(Set.of(hash));
    // when
    var response = api.match(owner, new CodiContactsApi.MatchRequest(List.of(hash)));
    // then
    verify(access).requireAcademy(owner);
    assertThat(response.getBody().matched()).containsExactly(hash);
    assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
  }

  @Test void givenBadInput_whenMatching_thenBadRequest() {
    // given
    when(matcher.match(eq(54L), any())).thenThrow(new IllegalArgumentException("연락처 값 형식이 올바르지 않습니다."));
    // when / then
    assertThatThrownBy(() -> api.match(owner, new CodiContactsApi.MatchRequest(List.of("x"))))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
  }

  @Test void givenSixRequestsInAnHour_whenMatching_thenSixthIsTooManyRequests() {
    // given
    when(matcher.match(eq(54L), any())).thenReturn(Set.of());
    for (int i = 0; i < 5; i++) api.match(owner, new CodiContactsApi.MatchRequest(List.of()));
    // when / then
    assertThatThrownBy(() -> api.match(owner, new CodiContactsApi.MatchRequest(List.of())))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
  }
}
