package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 원장·강사 앱 출결·수납 API(ADMIN·TUTOR). 바꾼 뒤에는 새 목록을 돌려준다. */
@RestController
@RequestMapping("/api/tutor/easy/day")
@RequiredArgsConstructor
public class AcademyDayController {
  private final AcademyDay day;

  public record Type(String type) {}
  public record Fee(Long amount) {}

  private static <T> ResponseEntity<T> fresh(T body) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(body);
  }

  @GetMapping("/businesses")
  public ResponseEntity<List<AcademyStaff.Place>> businesses(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam(defaultValue = "false") boolean tuition) {
    return fresh(day.businesses(p, tuition));
  }

  @GetMapping("/attendance")
  public ResponseEntity<List<AcademyDay.AttendanceRow>> attendance(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId) {
    return fresh(day.attendance(p, businessId));
  }

  @PostMapping("/attendance/{studentId}")
  public ResponseEntity<List<AcademyDay.AttendanceRow>> mark(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId, @RequestBody Type type) {
    day.mark(p, businessId, studentId, type.type());
    return attendance(p, businessId);
  }

  @DeleteMapping("/attendance/events/{eventId}")
  public ResponseEntity<List<AcademyDay.AttendanceRow>> unmark(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long eventId) {
    day.unmark(p, businessId, eventId);
    return attendance(p, businessId);
  }

  @GetMapping("/tuition")
  public ResponseEntity<List<AcademyDay.TuitionRow>> tuition(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestParam(required = false) String month) {
    return fresh(day.tuition(p, businessId, month));
  }

  @PostMapping("/tuition/{studentId}/paid")
  public ResponseEntity<List<AcademyDay.TuitionRow>> paid(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId, @RequestParam(required = false) String month) {
    day.paid(p, businessId, studentId, month);
    return tuition(p, businessId, month);
  }

  @DeleteMapping("/tuition/{studentId}/paid")
  public ResponseEntity<List<AcademyDay.TuitionRow>> unpaid(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId, @RequestParam(required = false) String month) {
    day.unpaid(p, businessId, studentId, month);
    return tuition(p, businessId, month);
  }

  @PutMapping("/tuition/{studentId}/fee")
  public ResponseEntity<List<AcademyDay.TuitionRow>> fee(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId, @RequestParam(required = false) String month, @RequestBody Fee fee) {
    day.fee(p, businessId, studentId, fee.amount());
    return tuition(p, businessId, month);
  }

  @PostMapping("/students")
  public Map<String, Long> add(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestBody AcademyDay.NewStudent form) {
    return Map.of("studentId", day.add(p, businessId, form));
  }

  @PutMapping("/students/{studentId}")
  public Map<String, Long> edit(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId, @RequestBody AcademyDay.NewStudent form) {
    day.edit(p, businessId, studentId, form);
    return Map.of("studentId", studentId);
  }

  @PostMapping("/students/{studentId}/leave")
  public Map<String, Long> leave(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @PathVariable Long studentId) {
    day.leave(p, businessId, studentId);
    return Map.of("studentId", studentId);
  }
}
