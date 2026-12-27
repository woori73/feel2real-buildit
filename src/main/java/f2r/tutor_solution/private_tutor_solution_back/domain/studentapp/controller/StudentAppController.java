package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ToeflAiScores;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.config.security.StudentAppTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppLoginThrottle;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService.AppMe;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService.StudentNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AiScore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptSummary;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.RewriteRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SaveAnswerRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.Scorecard;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SubmitRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * 재원생 앱 API(/api/naesintest/app). 이름·연락처는 받지 않고 원장이 발급한 접속 코드로만 학생을 알아본다.
 * 응시 API 모양은 /api/testprep/attempts와 같아서 시험·해설 화면(naesin_run.js·naesin_review.js)을 그대로 쓴다.
 */
@RestController
@RequestMapping("/api/naesintest/app")
public class StudentAppController {

  static final long SESSION_SECONDS = 180L * 24 * 3600; // 한 번 로그인하면 180일 유지(코드를 폐기하면 바로 끊긴다)

  private final StudentAppCodeService codes;
  private final StudentExamAppService app;
  private final StudentAppLoginThrottle throttle;
  private final JwtTokenProvider tokenProvider;
  private final JwtProperties jwtProperties;
  private final StudentExamReviewService reviews;
  private final ToeflAiScores toeflScores;

  public StudentAppController(StudentAppCodeService codes, StudentExamAppService app, StudentAppLoginThrottle throttle,
      JwtTokenProvider tokenProvider, JwtProperties jwtProperties, StudentExamReviewService reviews,
      ToeflAiScores toeflScores) {
    this.codes = codes;
    this.app = app;
    this.throttle = throttle;
    this.tokenProvider = tokenProvider;
    this.jwtProperties = jwtProperties;
    this.reviews = reviews;
    this.toeflScores = toeflScores;
  }

  public record LoginRequest(String code) {}

  @PostMapping("/login")
  public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest req, HttpServletRequest request,
      HttpServletResponse response) {
    var attempt = throttle.authenticate(request.getRemoteAddr(), System.currentTimeMillis(),
        () -> codes.login(req == null ? null : req.code()));
    if (attempt.limited()) {
      return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
          .body(Map.of("message", "시도에 여러 번 실패했습니다. 잠시 뒤에 다시 시도해 주세요."));
    }
    var code = attempt.value();
    if (code.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("message", "코드가 맞지 않거나 사용할 수 없는 코드입니다. 원장님께 확인해 주세요."));
    }
    startSession(code.get(), tokenProvider, jwtProperties, response);
    return ResponseEntity.ok(Map.of("ok", true));
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("", 0, jwtProperties.secureCookie()).toString());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me")
  public AppMe me(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = app.me(require(p));
    codes.markFirstUse(StudentAppPrincipals.codeId(p), StudentAppPrincipals.studentId(p));
    return me;
  }

  /** 배정 없이 골라 푸는 토플·SAT 세트와 내 마지막 결과. */
  @GetMapping("/open-exams")
  public List<StudentExamAppService.OpenExam> openExams(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return app.openExams(require(p));
  }

  public record StartRequest(String examCode, Long assignmentId) {
    public StartRequest(String examCode) { this(examCode, null); }
  }

  @PostMapping("/attempts")
  public AttemptView start(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody StartRequest req) {
    if (req != null && req.assignmentId() != null) return app.startAssigned(require(p), req.assignmentId());
    return app.start(require(p), req == null ? null : req.examCode());
  }

  @GetMapping("/attempts")
  public List<AttemptSummary> history(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return app.history(require(p));
  }

  @GetMapping("/attempts/{attemptId}")
  public AttemptView resume(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId) {
    closeIfExpired(require(p), attemptId);
    return app.resume(p, attemptId);
  }

  @PutMapping("/attempts/{attemptId}/answers")
  public ResponseEntity<Void> save(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId,
      @RequestBody SaveAnswerRequest req) {
    app.saveAnswer(require(p), attemptId, req);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/attempts/{attemptId}/submit")
  public Scorecard submit(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId,
      @RequestBody(required = false) SubmitRequest req) {
    closeIfExpired(require(p), attemptId);
    Scorecard card = app.submit(p, attemptId, req);
    if (card != null && "PRACTICE".equals(card.kind())) toeflScores.attach(app.review(p, attemptId));
    return card;
  }

  @GetMapping("/attempts/{attemptId}/review")
  public ReviewView review(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId) {
    return toeflScores.attach(app.review(require(p), attemptId));
  }

  /** 토플 쓰기 답안을 고쳐 다시 낸 점수와 첨삭. 저장된 점수는 바꾸지 않는다. */
  @PostMapping("/attempts/{attemptId}/rewrite/{questionId}")
  public AiScore rewrite(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId,
      @PathVariable Long questionId, @RequestBody RewriteRequest req) {
    return toeflScores.rewrite(app.review(require(p), attemptId), questionId, req.text());
  }

  /** 강사가 남긴 틀린 문항 점검(오답 이유·메모·점검 완료) — 내 응시만, 읽기 전용. */
  @GetMapping("/attempts/{attemptId}/checks")
  public List<StudentNote> checks(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId) {
    return reviews.studentNotes(require(p), attemptId);
  }

  /**
   * 개인 배정 응시가 시간이 지나 다시 열리거나 자동 제출될 때(예: 5일 뒤 「이어 풀기」) 빈 답안을 0점으로 채점하지 않는다.
   * 정리는 따로 커밋되고, 답이 없어 끝낸 응시면 410으로 알린다(학생은 앱 첫 화면에서 새로 시작).
   */
  void closeIfExpired(AuthenticatedPrincipal p, Long attemptId) {
    if (TestPrepService.CLOSED_ABANDONED.equals(app.closeExpiredAttempt(p, attemptId))) throw new AttemptExpiredException();
  }

  /** 답 없이 시간이 끝난 응시. 운영은 오류 이유를 본문에 싣지 않으므로 안내 문구를 직접 보낸다(화면이 그대로 보여 준다). */
  static final class AttemptExpiredException extends RuntimeException {
    AttemptExpiredException() { super(StudentExamAppService.EXPIRED_MESSAGE); }
  }

  @ExceptionHandler(AttemptExpiredException.class)
  ResponseEntity<Map<String, String>> expired(AttemptExpiredException e) {
    return ResponseEntity.status(HttpStatus.GONE).body(Map.of("message", e.getMessage()));
  }

  private static AuthenticatedPrincipal require(AuthenticatedPrincipal p) {
    if (!StudentAppPrincipals.is(p)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "접속 코드로 로그인해 주세요.");
    return p;
  }

  static void startSession(StudentAppCode code, JwtTokenProvider tokenProvider, JwtProperties properties,
      HttpServletResponse response) {
    var principal = StudentAppPrincipals.of(code);
    String token = tokenProvider.issue(principal.userId(), principal.loginId(), principal.role(), null, false, SESSION_SECONDS);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie(token, SESSION_SECONDS, properties.secureCookie()).toString());
  }

  private static ResponseCookie cookie(String value, long maxAge, boolean secure) {
    return ResponseCookie.from(StudentAppTokenFilter.COOKIE, value).httpOnly(true).secure(secure)
        .sameSite("Lax").path("/").maxAge(maxAge).build();
  }
}
