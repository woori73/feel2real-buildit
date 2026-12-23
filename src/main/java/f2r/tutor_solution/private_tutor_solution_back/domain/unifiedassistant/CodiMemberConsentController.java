package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 회원의 사용 기록 이용 동의를 저장한다. 언제나 로그인한 회원 본인 것만 쓴다. 운영자는 합계만 본다. */
@RestController
@RequestMapping("/api/dashboard/codi-agent/member-consent")
class CodiMemberConsentController {
  private final CodiMemberConsentRepository consents;
  private final JipijigiRecords records;
  private final List<String> origins;

  CodiMemberConsentController(CodiMemberConsentRepository consents, JipijigiRecords records,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.consents = consents;
    this.records = records;
    this.origins = origins;
  }

  /** 체크하지 않은 칸은 폼에 실려 오지 않으므로 기본값이 false다. */
  @PostMapping
  @PreAuthorize("@codiMemberGate.allows(principal)")
  ResponseEntity<Void> answer(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestHeader(value = "Origin", defaultValue = "") String origin,
      @RequestParam int version, @RequestParam(defaultValue = "false") boolean improve, @RequestParam(defaultValue = "false") boolean report,
      @RequestParam(defaultValue = "false") boolean train) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    // 예전 안내문을 띄워 둔 채 보낸 답은 저장하지 않는다. /codi가 새 안내문을 다시 보여 준다.
    if (version == CodiMemberConsent.NOTICE_VERSION) {
      consents.save(new CodiMemberConsent(p.userId(), improve, report, train, Instant.now()));
      if (!improve) records.forget(p.userId());
    }
    return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/codi")).build();
  }

  @GetMapping("/summary")
  @PreAuthorize("hasRole('ADMIN')")
  Map<String, Long> summary() {
    var now = consents.summary();
    return Map.of("answered", now.getAnswered(), "improve", now.getImprove(), "report", now.getReport(), "train", now.getTrain());
  }
}
