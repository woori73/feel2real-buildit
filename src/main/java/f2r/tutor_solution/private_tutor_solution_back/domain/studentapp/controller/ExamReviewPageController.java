package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 틀린 문항 함께 점검 화면(2026-12-11): /dashboard/exam-results/{resultId}/review?businessId=&q=문항번호.
 * 그 시험을 푼 해설 화면(내신 → naesintest/review, TOEIC·iBT·어휘·SAT → testprep/review)을 그대로 쓰고,
 * 해설 API만 /api/exam-results/{resultId}/review로 바꾸며 문항마다 강사 점검 칸을 붙인다(data-staff-review).
 * 권한은 새 응시 기록과 같다(원장·지정 강사, 다른 사업체 기록은 찾을 수 없음).
 */
@Controller
public class ExamReviewPageController {

  private final StudentExamReviewService reviews;

  public ExamReviewPageController(StudentExamReviewService reviews) {
    this.reviews = reviews;
  }

  @GetMapping("/dashboard/exam-results/{resultId}/review")
  public String review(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long resultId,
      @RequestParam Long businessId, Model model) {
    String kind = reviews.kind(p, businessId, resultId);
    String q = "?businessId=" + businessId;
    model.addAttribute("staffReview", true);
    model.addAttribute("reviewApi", "/api/exam-results/" + resultId + "/review" + q);
    model.addAttribute("checksApi", "/api/exam-results/" + resultId + "/checks" + q);
    model.addAttribute("backUrl", "/dashboard/exam-results");
    return TestPrepService.KIND_NAESIN.equals(kind) || TestPrepService.KIND_STUDYPACK.equals(kind) ? "naesintest/review" : "testprep/review";
  }
}
