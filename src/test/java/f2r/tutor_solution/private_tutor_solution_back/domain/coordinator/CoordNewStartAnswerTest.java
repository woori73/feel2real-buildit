package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.dto.ConsultationMessageView;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service.NewStartConsultationService;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service.NewStartConsultationService.AdminStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("CoordNewStartAnswer — 코디 도구 NewStart 상담 운영자 답변 초안·실행")
class CoordNewStartAnswerTest {

  private static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
  private static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(2L, "t", "TUTOR");
  private NewStartConsultationService service;
  private CoordNewStartAnswer tool;

  @BeforeEach
  void setUp() {
    service = mock(NewStartConsultationService.class);
    tool = new CoordNewStartAnswer(service);
  }

  @Test
  void givenAwaitingConsultation_whenPrepare_thenTitleShowsNumberStatusLengthAndFirstLine() {
    // given
    when(service.adminStatus(ADMIN, 29L)).thenReturn(new AdminStatus(29L, "AWAITING_ANSWER", "답변 대기"));
    // when
    var d = tool.prepare(ADMIN, 29L, "  안녕하세요.\n\n둘째 줄  ");
    // then
    assertThat(d.kind()).isEqualTo(CoordNewStartAnswer.KIND);
    assertThat(d.plan()).containsEntry("consultationId", 29L).containsEntry("content", "안녕하세요.\n\n둘째 줄")
        .containsEntry("statusBefore", "AWAITING_ANSWER");
    assertThat(d.aiTitle()).contains("상담 29번").contains("답변 대기").contains("12자").contains("「안녕하세요.」");
  }

  @Test
  void givenTutorOrEmptyOrMissingId_whenPrepare_thenRejectedWithoutReading() {
    // given / when / then
    assertThatThrownBy(() -> tool.prepare(TUTOR, 29L, "답")).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> tool.prepare(ADMIN, 29L, " ")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> tool.prepare(ADMIN, 0L, "답")).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(service);
  }

  @Test
  void givenPlan_whenExecute_thenAnswersAndReturnsStatusAfter() {
    // given
    var plan = JsonMapper.builder().build().readTree("{\"consultationId\":29,\"content\":\"답변\"}");
    when(service.adminAnswer(ADMIN, 29L, "답변")).thenReturn(new ConsultationMessageView(501L, "OPERATOR", "답변", null));
    when(service.adminStatus(ADMIN, 29L)).thenReturn(new AdminStatus(29L, "OPERATOR_ANSWERED", "운영자 답변 완료"));
    // when
    var r = tool.execute(ADMIN, plan);
    // then
    verify(service).adminAnswer(ADMIN, 29L, "답변");
    assertThat(r).containsEntry("status", "OPERATOR_ANSWERED").containsEntry("statusLabel", "운영자 답변 완료")
        .containsEntry("messageId", 501L);
  }

  @Test
  void givenTutor_whenExecute_thenNothingSent() {
    // given
    var plan = JsonMapper.builder().build().readTree("{\"consultationId\":29,\"content\":\"답변\"}");
    // when / then
    assertThatThrownBy(() -> tool.execute(TUTOR, plan)).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(service);
  }
}
