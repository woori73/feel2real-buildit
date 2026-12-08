package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiSettingsService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CodiContactsApiTest {
  private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
  private static final LocalDate START = LocalDate.of(2026, 12, 15);
  private final CodiContactMatch matcher = mock(CodiContactMatch.class);
  private final CodiAppAccess access = mock(CodiAppAccess.class);
  private final CodiSettingsService settings = mock(CodiSettingsService.class);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(54L, "owner", "TUTOR");
  private final CodiContactsApi api = apiAt("2026-12-15T00:00:00+09:00");

  private CodiContactsApi apiAt(String instant) {
    return new CodiContactsApi(matcher, access, settings, START, Clock.fixed(Instant.parse(instant), KOREA));
  }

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

  @Test void givenKoreanDateBeforeStart_whenMatching_thenServiceUnavailableAndNothingMatched() {
    // given: 2026-12-14 23:59 한국 시간(UTC로는 14일 14:59)
    var early = apiAt("2026-12-14T14:59:59Z");
    // when / then
    assertThat(early.matchOpen()).isFalse();
    assertThatThrownBy(() -> early.match(owner, new CodiContactsApi.MatchRequest(List.of())))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    verifyNoInteractions(matcher);
  }

  @Test void givenKoreanStartDateWhileUtcIsStillTheDayBefore_whenCheckingSwitch_thenOpen() {
    // given: 2026-12-15 00:00 한국 시간 = UTC 14일 15:00
    var midnight = apiAt("2026-12-14T15:00:00Z");
    // when
    boolean open = midnight.matchOpen();
    // then
    assertThat(open).isTrue();
  }

  @Test void givenOwner_whenTurningDiscoverableOn_thenSavesThenClearsMatchCache() {
    // given
    when(settings.updateContactDiscoverable(54L, true)).thenReturn(true);
    // when
    var response = api.discoverable(owner, new CodiContactsApi.DiscoverableRequest(true));
    // then
    assertThat(response.getBody()).containsEntry("discoverable", true);
    InOrder order = inOrder(access, settings, matcher);
    order.verify(access).requireAcademy(owner);
    order.verify(settings).updateContactDiscoverable(54L, true);
    order.verify(matcher).forget();
  }

  @Test void givenMissingEnabled_whenChangingDiscoverable_thenBadRequestAndNothingSaved() {
    // given
    var request = new CodiContactsApi.DiscoverableRequest(null);
    // when / then
    assertThatThrownBy(() -> api.discoverable(owner, request))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    verifyNoInteractions(settings);
  }
}
