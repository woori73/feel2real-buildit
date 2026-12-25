package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** 우리 학교 예상문제: 회원 학생 앱의 의뢰(학생 앱 로그인, 회원만)와 관리자의 보내기·돌려주기(/api/admin/** — ADMIN). */
@RestController
@RequiredArgsConstructor
public class SchoolOrderController {
  private final SchoolOrders orders;
  private final MemberStudents members;
  private final PointService points;

  @GetMapping("/api/naesintest/app/orders")
  public ResponseEntity<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    long userId = members.require(p);
    var profile = members.profile(userId);
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(Map.of("school", profile.get("school"),
        "grade", profile.get("grade"), "orders", orders.mine(userId),
        "points", points.balance(userId), "prices", SchoolOrders.PRICES, "subjects", SchoolOrders.SUBJECTS, "terms", PointService.TERMS,
        "library", points.libraryOpen()));
  }

  @PostMapping(value = "/api/naesintest/app/orders", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> order(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam String school, @RequestParam int grade,
      @RequestParam String subject, @RequestParam String term, @RequestParam(required = false) String examDate, @RequestParam int count,
      @RequestParam String range, @RequestParam(required = false) String tips, @RequestParam(defaultValue = "false") boolean rights,
      @RequestParam(required = false) List<MultipartFile> exams, @RequestParam(required = false) List<MultipartFile> notes) {
    long id = orders.order(members.require(p), new SchoolOrders.Form(school, grade, subject, term, examDate, count, range, tips, rights), exams, notes);
    return Map.of("id", id);
  }

  @GetMapping("/api/naesintest/app/orders/files/{id}")
  public ResponseEntity<byte[]> result(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable("id") long id) {
    return PointController.file(orders.result(members.require(p), id));
  }

  @GetMapping("/api/admin/points/orders")
  public ResponseEntity<Map<String, Object>> all() {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(Map.of("orders", orders.all()));
  }

  @GetMapping("/api/admin/points/orders/files/{id}")
  public ResponseEntity<byte[]> anyFile(@PathVariable("id") long id) {
    return PointController.file(orders.anyFile(id));
  }

  @PostMapping("/api/admin/points/orders/{id}/send")
  public Map<String, Object> send(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id) {
    orders.send(me.userId(), id);
    return Map.of("ok", true);
  }

  @PostMapping("/api/admin/points/orders/{id}/give-back")
  public Map<String, Object> giveBack(@AuthenticationPrincipal AuthenticatedPrincipal me, @PathVariable("id") long id,
      @RequestBody PointController.Reply body) {
    orders.giveBack(me.userId(), id, body.reply());
    return Map.of("ok", true);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, Object>> refused(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason() == null ? "찾지 못했습니다. 화면을 새로 고쳐 주세요." : e.getReason()));
  }
}
