package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AssistantModelBudget;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class ParentNoticePreviewTest {
  private final ParentNoticeService notices = mock(ParentNoticeService.class);
  private final ParentNoticeComposer composer = mock(ParentNoticeComposer.class);
  private final AssistantModelBudget budget = mock(AssistantModelBudget.class);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(41L, "owner", "TUTOR");
  private final ParentNoticeController controller = new ParentNoticeController(notices, composer, budget);

  @BeforeEach void setup() {
    ReflectionTestUtils.setField(controller, "allowedOrigins", List.of("https://codi.example"));
    when(budget.tryAcquire(41L)).thenReturn(true);
  }

  @Test void givenOwner_whenPreview_thenNoSaveOrMeteringAndFreshRequestForApproval() {
    // given
    when(composer.compose("금요일 휴원 안내")).thenReturn(new ParentNoticeComposer.Content("휴원 안내", "금요일은 휴원합니다."));
    // when
    var first = controller.preview(owner, "https://codi.example", new ParentNoticeController.ComposeRequest("금요일 휴원 안내"));
    var second = controller.preview(owner, "https://codi.example", new ParentNoticeController.ComposeRequest("금요일 휴원 안내"));
    // then
    assertThat(first.getBody().body()).isEqualTo("금요일은 휴원합니다.");
    assertThat(first.getBody().kind()).isEqualTo("NOTICE");
    assertThat(first.getBody().requestId()).isNotEqualTo(second.getBody().requestId());
    assertThat(first.getHeaders().getCacheControl()).isEqualTo("no-store");
    verify(notices, times(2)).requireOwner(owner);
    verifyNoMoreInteractions(notices);
  }

  @Test void givenForbiddenOwnerOrOrigin_whenPreview_thenNeverCallModel() {
    // given
    var request = new ParentNoticeController.ComposeRequest("휴원 안내");
    // when / then
    assertThatThrownBy(() -> controller.preview(owner, "https://foreign.example", request))
        .isInstanceOf(ResponseStatusException.class);
    doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN)).when(notices).requireOwner(owner);
    assertThatThrownBy(() -> controller.preview(owner, "https://codi.example", request))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(composer);
  }

  @Test void givenEmptyInstructionOrExhaustedBudget_whenPreview_thenNoModelOrSave() {
    // given / when / then
    assertThatThrownBy(() -> controller.preview(owner, "https://codi.example", new ParentNoticeController.ComposeRequest(" ")))
        .isInstanceOf(ResponseStatusException.class);
    when(budget.tryAcquire(41L)).thenReturn(false);
    assertThatThrownBy(() -> controller.preview(owner, "https://codi.example", new ParentNoticeController.ComposeRequest("휴원 안내")))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(composer);
    verify(notices, never()).save(any(), any(), any());
  }
}
