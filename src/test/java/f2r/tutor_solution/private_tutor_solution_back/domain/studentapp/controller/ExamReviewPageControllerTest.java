package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;

class ExamReviewPageControllerTest {

  private final StudentExamReviewService reviews = mock(StudentExamReviewService.class);
  private final ExamReviewPageController controller = new ExamReviewPageController(reviews);
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "ADMIN", null);

  @Test
  @DisplayName("given 내신 응시 기록 when 함께 점검 화면을 열면 then 내신 해설 화면을 강사 모드·응시 기록 API로 쓴다")
  void naesinUsesNaesinReview() {
    // given
    when(reviews.kind(owner, 2L, 9L)).thenReturn("NAESIN");
    var model = new ExtendedModelMap();
    // when
    String view = controller.review(owner, 9L, 2L, model);
    // then
    assertThat(view).isEqualTo("naesintest/review");
    assertThat(model.get("staffReview")).isEqualTo(true);
    assertThat(model.get("reviewApi")).isEqualTo("/api/exam-results/9/review?businessId=2");
    assertThat(model.get("checksApi")).isEqualTo("/api/exam-results/9/checks?businessId=2");
  }

  @Test
  @DisplayName("given TOEIC 응시 기록 when 열면 then TestPrep 해설 화면, 권한이 없으면 거절이 그대로 올라간다")
  void toeicUsesTestPrepReviewAndDeniesOthers() {
    // given
    when(reviews.kind(owner, 2L, 10L)).thenReturn("TOEIC");
    AuthenticatedPrincipal stranger = new AuthenticatedPrincipal(5L, "t", "TUTOR", null);
    when(reviews.kind(stranger, 2L, 10L)).thenThrow(new AccessDeniedException("x"));
    // when
    String view = controller.review(owner, 10L, 2L, new ExtendedModelMap());
    // then
    assertThat(view).isEqualTo("testprep/review");
    assertThatThrownBy(() -> controller.review(stranger, 10L, 2L, new ExtendedModelMap())).isInstanceOf(AccessDeniedException.class);
  }
}
