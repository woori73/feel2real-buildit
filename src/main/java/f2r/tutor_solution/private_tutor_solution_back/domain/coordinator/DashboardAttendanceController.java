package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/dashboard/attendance")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
public class DashboardAttendanceController {
  private final DashboardAttendanceService attendance;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @ModelAttribute
  void origin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!origins.contains(request.getHeader("Origin") == null ? "" : request.getHeader("Origin"))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    }
  }

  @PostMapping("/search")
  public Map<String, Object> search(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody DashboardAttendanceService.Search request) { return attendance.search(principal, request); }

  @PostMapping("/preview")
  public Map<String, Object> preview(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody CoordinatorService.AttendanceRequest request) { return attendance.preview(principal, request); }

  @PostMapping
  public Map<String, Object> confirm(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody DashboardAttendanceService.Decision request) { return attendance.confirm(principal, request); }

  @PostMapping("/undo")
  public Map<String, Object> undo(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody DashboardAttendanceService.Decision request) { return attendance.undo(principal, request); }

  @ExceptionHandler(CoordStudentIdentity.AmbiguousStudent.class)
  ResponseEntity<Map<String, Object>> ambiguous(CoordStudentIdentity.AmbiguousStudent exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.details());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<Map<String, String>> invalid() {
    return ResponseEntity.badRequest().body(Map.of("message", "학생·출결 구분·시각을 확인해 주세요."));
  }

  @ExceptionHandler(IllegalStateException.class)
  ResponseEntity<Map<String, String>> stale() {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "초안 상태가 달라졌습니다. 다시 확인해 주세요."));
  }
}
