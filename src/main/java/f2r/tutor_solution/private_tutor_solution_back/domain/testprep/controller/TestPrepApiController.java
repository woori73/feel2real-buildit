package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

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
    if ("PRACTICE".equals(card.kind())) toeflScores.attach(testPrepService.review(principal, attemptId));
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
    return toeflScores.rewrite(testPrepService.review(principal, attemptId), questionId, req.text());
  }

  @GetMapping("/attempts")
  public List<AttemptSummary> history(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPrepService.history(principal);
  }

  @GetMapping("/learning")
  public LearningView learning(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return testPrepService.learning(principal);
  }
}
