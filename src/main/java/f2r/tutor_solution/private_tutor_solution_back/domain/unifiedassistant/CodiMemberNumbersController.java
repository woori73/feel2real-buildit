package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 회원 앱 실증 숫자: 화면이 알려 주는 한 걸음을 받고, 운영자에게 날짜별 수를 준다. */
@RestController
class CodiMemberNumbersController {
  static final int MAX_DAYS = 92;
  private final CodiMemberNumbers numbers;
  private final List<String> origins;

  CodiMemberNumbersController(CodiMemberNumbers numbers,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.numbers = numbers;
    this.origins = origins;
  }

  record MemberStep(String kind) {}

  @PostMapping("/api/dashboard/codi-agent/member-step")
  @PreAuthorize("@codiMemberGate.allows(principal)")
  ResponseEntity<Void> step(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestHeader(value = "Origin", defaultValue = "") String origin, @RequestBody MemberStep step) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    if (step.kind() == null || !CodiMemberNumbers.FROM_SCREEN.contains(step.kind()))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "모르는 기록입니다.");
    numbers.record(p.userId(), step.kind());
    return ResponseEntity.noContent().build();
  }

  /** 날짜를 비우면 오늘까지 7일. */
  @GetMapping("/api/admin/newstart/member-numbers")
  @PreAuthorize("hasRole('ADMIN')")
  Map<String, Object> report(@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
    var last = to == null ? LocalDate.now(KstTime.ZONE) : to;
    var start = from == null ? last.minusDays(6) : from;
    if (start.isAfter(last) || start.plusDays(MAX_DAYS).isBefore(last))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "기간은 " + MAX_DAYS + "일 안에서 골라 주세요.");
    return numbers.report(start, last);
  }
}
