package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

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
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptSummary;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SaveAnswerRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.Scorecard;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SubmitRequest;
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

  public StudentAppController(StudentAppCodeService codes, StudentExamAppService app, StudentAppLoginThrottle throttle,
      JwtTokenProvider tokenProvider, JwtProperties jwtProperties, StudentExamReviewService reviews) {
    this.codes = codes;
    this.app = app;
    this.throttle = throttle;
    this.tokenProvider = tokenProvider;
    this.jwtProperties = jwtProperties;
    this.reviews = reviews;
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
    return app.resume(require(p), attemptId);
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
    return app.submit(require(p), attemptId, req);
  }

  @GetMapping("/attempts/{attemptId}/review")
  public ReviewView review(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId) {
    return app.review(require(p), attemptId);
  }

  /** 강사가 남긴 틀린 문항 점검(오답 이유·메모·점검 완료) — 내 응시만, 읽기 전용. */
  @GetMapping("/attempts/{attemptId}/checks")
  public List<StudentNote> checks(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long attemptId) {
    return reviews.studentNotes(require(p), attemptId);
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
