package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class CodiPhoneSurveyApiTest {
  final CodiPhoneSurveys surveys = mock(CodiPhoneSurveys.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final CodiPhoneSurveyApi api = new CodiPhoneSurveyApi(surveys, access);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR", null);
  final CodiPhoneSurveySummary.Upload body = new CodiPhoneSurveySummary.Upload("samsung", "samsung", "SM-F956N", "15", 35,
      "7.0", "0.4.47", List.of(), Map.of(), false);

  @Test
  void givenOwner_whenRead_thenOwnSurveyWithoutCaching() {
    // given
    when(surveys.read(7)).thenReturn(CodiPhoneSurveys.View.empty());
    // when
    var response = api.read(owner);
    // then
    verify(access).requireWorkspace(owner);
    assertThat(response.getBody().exists()).isFalse();
    assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
  }

  @Test
  void givenOwner_whenSave_thenStoredUnderOwnUserId() {
    // given
    when(surveys.save(7, body)).thenReturn(CodiPhoneSurveys.View.empty());
    // when
    api.save(owner, body);
    // then
    verify(surveys).save(7, body);
  }

  @Test
  void givenBadBody_whenSave_thenBadRequest() {
    // given
    when(surveys.save(7, null)).thenThrow(new IllegalArgumentException("휴대폰 정보가 비었어요."));
    // when / then
    assertThatThrownBy(() -> api.save(owner, null)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
  }

  @Test
  void givenOwner_whenDelete_thenOwnSurveyDeleted() {
    // given / when
    api.delete(owner);
    // then
    verify(surveys).delete(7);
  }

  @Test
  void givenAccountWithoutCodi_whenAnyCall_thenForbiddenAndNothingTouched() {
    // given
    var student = new AuthenticatedPrincipal(9L, "student", "STUDENT", null);
    when(access.requireWorkspace(student)).thenThrow(new AccessDeniedException("준비 중"));
    // when / then
    assertThatThrownBy(() -> api.read(student)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> api.save(student, body)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> api.delete(student)).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(surveys);
  }
}
