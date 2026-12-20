package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * F2R 학원 전용 코디 학생 API. /api/naesintest/app/** 아래라 재원생 앱 로그인(STUDENT_APP)만 통한다(SecurityConfig·
 * StudentAppTokenFilter). 어느 요청도 학생 번호를 받지 않는다 — 학생은 로그인 코드로만 정해진다.
 */
@RestController
@RequestMapping("/api/naesintest/app/codi")
public class StudentCodiController {
  private final StudentCodiService codi;
  private final StudentCodiInvite invite;
  private final StudentCodiAdmissions admissions;

  public StudentCodiController(StudentCodiService codi, StudentCodiInvite invite, StudentCodiAdmissions admissions) {
    this.codi = codi;
    this.invite = invite;
    this.admissions = admissions;
  }

  /** 입시 뉴스: 「바뀌는 입시」 최신 공개 글 3편. */
  @GetMapping("/admissions/news")
  public ResponseEntity<Map<String, Object>> admissionsNews(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return privateJson(admissions.news(p));
  }

  public record AdmissionsRequest(String message, Integer academicYear) {}

  /** 입시상담: 입시 자료를 찾아 근거와 함께 답한다. 하루 한도는 코디 질문과 같이 센다. */
  @PostMapping("/admissions/ask")
  public ResponseEntity<Map<String, Object>> admissionsAsk(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody AdmissionsRequest r) {
    return privateJson(admissions.ask(p, r == null ? null : r.message(), r == null ? null : r.academicYear()));
  }

  @GetMapping("/home")
  public ResponseEntity<Map<String, Object>> home(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return privateJson(codi.home(p));
  }

  @PostMapping("/consent")
  public ResponseEntity<Map<String, Object>> consent(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody StudentCodiService.Consent c) {
    return privateJson(codi.consent(p, c));
  }

  @PutMapping("/profile")
  public ResponseEntity<Map<String, Object>> profile(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody StudentCodiService.ProfileForm f) {
    return privateJson(codi.updateProfile(p, f));
  }

  /** q·a는 지난 대화(화면에만 있음, 최근 6개)를 순서대로. 서버는 대화를 저장하지 않는다. */
  @PostMapping(value = "/ask", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public StudentCodiService.Answer ask(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam String feature,
      @RequestParam(required = false) String text, @RequestParam(required = false) List<String> q,
      @RequestParam(required = false) List<String> a, @RequestPart(required = false) MultipartFile photo,
      @RequestParam(required = false) Boolean phoneReady) throws IOException {
    List<StudentCodiService.Turn> history = new ArrayList<>();
    if (q != null && a != null) {
      for (int i = 0; i < Math.min(q.size(), a.size()); i++) history.add(new StudentCodiService.Turn(q.get(i), a.get(i)));
    }
    byte[] bytes = photo == null || photo.isEmpty() ? null : photo.getBytes();
    return codi.ask(p, feature, text, history, bytes, Boolean.TRUE.equals(phoneReady));
  }

  /** 학생 비서실장: 내 외부 AI 비서 두 곳의 답 비교. answers=[{source:"비서 A"|"비서 B", text, ok}] 정확히 두 개. */
  @PostMapping("/compare")
  public ResponseEntity<Map<String, Object>> compare(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody tools.jackson.databind.JsonNode body) {
    return privateJson(codi.compare(p, body == null ? null : body.path("answers")));
  }

  public record EventRequest(String feature, String outcome, Integer latencyMs) {}

  @PostMapping("/events")
  public ResponseEntity<Void> event(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody EventRequest e) {
    codi.event(p, e.feature(), e.outcome(), e.latencyMs() == null ? 0 : e.latencyMs());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/ideas")
  public ResponseEntity<Void> idea(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody StudentCodiService.Idea idea) {
    codi.contribute(p, idea);
    return ResponseEntity.noContent().build();
  }

  public record VoteRequest(String candidateKey) {}

  @PostMapping("/votes")
  public ResponseEntity<Void> vote(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody VoteRequest v) {
    codi.vote(p, v.candidateKey());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/contributions")
  public List<Map<String, Object>> contributions(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return codi.myContributions(p);
  }

  @GetMapping("/handoff")
  public ResponseEntity<Map<String, Object>> handoff(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return privateJson(codi.handoff(p));
  }

  /** 친구 초대하기: 내 초대 링크 경로(/i/{code})와 가입 수만. 개인정보 없음. */
  @GetMapping("/invite")
  public ResponseEntity<Map<String, Object>> invite(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return privateJson(invite.mine(p));
  }

  @DeleteMapping("/records")
  public ResponseEntity<Void> deleteMine(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    codi.deleteMine(p);
    return ResponseEntity.noContent().build();
  }

  private static <T> ResponseEntity<T> privateJson(T body) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(body);
  }
}
