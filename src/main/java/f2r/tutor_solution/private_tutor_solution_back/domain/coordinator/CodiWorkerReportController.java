package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * 클라우드 작업 세션의 마지막 알림(워크플로 마지막 단계). 로그인 대신 그 작업의 작업 열쇠(Bearer f2rj_…)로 부른다.
 * 본문은 {@code {"outcome":"success|failure|cancelled"}} 하나. 계약: docs/codi/WORKER_WORKFLOW_r1.md
 */
@RestController
class CodiWorkerReportController {
  private final CodiWorkerDispatch dispatch;

  CodiWorkerReportController(CodiWorkerDispatch dispatch) {
    this.dispatch = dispatch;
  }

  @PostMapping("/api/codi-worker/report")
  ResponseEntity<Void> report(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth,
      @RequestBody(required = false) Map<String, Object> body) {
    Object outcome = body == null ? null : body.get("outcome");
    dispatch.report(auth, outcome == null ? "" : outcome.toString());
    return ResponseEntity.noContent().build();
  }
}
