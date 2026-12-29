package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.OpenExamPoints;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.OpenExamPoints.Wallet;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ToeflAiScores;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/testprep")
@RequiredArgsConstructor
public class TestPrepApiController {

  private final TestPrepService testPrepService;
  private final ToeflAiScores toeflScores;
  private final OpenExamPoints points;

  @GetMapping("/exams")
  public List<ExamListItem> exams(@RequestParam(required = false) String kind) {
    return testPrepService.listExams(kind);
  }

  @PostMapping("/attempts")
  public AttemptView start(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody StartAttemptRequest req) {
    return testPrepService.start(principal, req);
  }

  @GetMapping("/attempts/{attemptId}")
  public AttemptView resume(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable Long attemptId) {
    return testPrepService.resume(principal, attemptId);
  }

  @PutMapping("/attempts/{attemptId}/answers")
  public ResponseEntity<Void> saveAnswer(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable Long attemptId, @RequestBody SaveAnswerRequest req) {
    testPrepService.saveAnswer(principal, attemptId, req);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/attempts/{attemptId}/submit")
  public Scorecard submit(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable Long attemptId, @RequestBody(required = false) SubmitRequest req) {
    Scorecard card = testPrepService.submit(principal, attemptId, req);
    if (ToeflAiScores.handles(card.kind())) toeflScores.attach(testPrepService.review(principal, attemptId));
    return card;
  }

  @GetMapping("/attempts/{attemptId}/review")
  public ReviewView review(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable Long attemptId) {
    return toeflScores.attach(testPrepService.review(principal, attemptId));
  }

  /** 토플 쓰기 답안을 고쳐 다시 낸 점수와 첨삭. 저장된 점수는 바꾸지 않는다. */
  @PostMapping("/attempts/{attemptId}/rewrite/{questionId}")
  public AiScore rewrite(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable Long attemptId, @PathVariable Long questionId, @RequestBody RewriteRequest req) {
    points.requireRewrite(principal, req.price());
    AiScore score = toeflScores.rewrite(testPrepService.review(principal, attemptId), questionId, req.text());
    points.chargeRewrite(principal);
    return score;
  }

  /** 쓰기를 고쳐 다시 채점받는 값과 남은 포인트. */
  @GetMapping("/points")
  public Wallet points(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return points.wallet(principal);
  }

  @GetMapping("/attempts")
  public List<AttemptSummary> history(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPrepService.history(principal);
  }

  @GetMapping("/learning")
  public LearningView learning(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPrepService.learning(principal);
  }

  /** 거절한 까닭(포인트 부족·배정 안 됨 등)을 화면에 그대로 보여 준다. */
  @org.springframework.web.bind.annotation.ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
  public ResponseEntity<java.util.Map<String, Object>> refused(org.springframework.web.server.ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(java.util.Map.of("message", e.getReason() == null ? "열지 못했습니다. 화면을 새로 고쳐 주세요." : e.getReason()));
  }
}
