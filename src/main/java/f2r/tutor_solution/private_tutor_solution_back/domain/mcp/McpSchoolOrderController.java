package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.SchoolOrders;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Claude가 예상문제 의뢰를 읽고 만든 PDF를 넣는 경로. begin_csat_bank_upload 표를 쓰고 관리자 연결만 된다.
 * 학생에게 보내기와 포인트 돌려주기는 여기에 없다 — 원장이 /admin/points에서 누른다.
 */
@RestController
@RequiredArgsConstructor
public class McpSchoolOrderController {
  private final McpOAuth oauth;
  private final McpRateLimit rate;
  private final McpCsatBankTickets tickets;
  private final SchoolOrders orders;
  private final PointService points;

  @GetMapping("/mcp/csat-bank/school-orders")
  public ResponseEntity<List<Map<String, Object>>> list(HttpServletRequest http) {
    admin(http, "school_orders_read");
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(orders.all());
  }

  @GetMapping("/mcp/csat-bank/school-orders/files/{id}")
  public ResponseEntity<byte[]> file(HttpServletRequest http, @PathVariable("id") long id) {
    admin(http, "school_order_file_read");
    var file = orders.anyFile(id);
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.mediaType()))
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(file.content());
  }

  @PostMapping("/mcp/csat-bank/school-orders/{id}/results")
  public Map<String, Object> result(HttpServletRequest http, @PathVariable("id") long id, @RequestParam String kind) throws Exception {
    admin(http, "school_order_result");
    orders.addResult(id, kind, McpCsatBankUploadController.body(http));
    return Map.of("ok", true);
  }

  /** 자료실에 PDF를 숨긴 채로 넣는다. 보이기와 값은 원장이 /admin/points에서 정한다. */
  @PostMapping("/mcp/csat-bank/library")
  public Map<String, Object> library(HttpServletRequest http, @ModelAttribute PointService.Item item,
      @RequestPart("file") MultipartFile file, @RequestPart(value = "answerFile", required = false) MultipartFile answer) throws Exception {
    long id = points.addProduct(admin(http, "library_item"), item, file.getBytes(), answer == null ? null : answer.getBytes());
    return Map.of("id", id);
  }

  /** 자료실 목록(숨긴 것 포함). 지울 자료의 번호와 제목을 확인할 때 쓴다. */
  @GetMapping("/mcp/csat-bank/library")
  public ResponseEntity<List<Map<String, Object>>> products(HttpServletRequest http) {
    admin(http, "library_read");
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(points.products());
  }

  /** 원장·강사용 자료에 한글 파일을 붙인다. 본문은 HWPX 원본 bytes이고, 제목이 같을 때만 붙는다. */
  @PostMapping("/mcp/csat-bank/library/{id}/hwpx")
  public Map<String, Object> hwpx(HttpServletRequest http, @PathVariable("id") long id, @RequestParam String title) throws Exception {
    admin(http, "library_hwpx");
    points.attachHwpx(id, title, McpCsatBankUploadController.body(http));
    return Map.of("ok", true);
  }

  /** 옛 자료 하나를 지운다. 숨겨져 있고 받은 회원이 없고 제목이 같을 때만 지워지고, 아니면 409. */
  @PostMapping("/mcp/csat-bank/library/{id}/remove")
  public Map<String, Object> remove(HttpServletRequest http, @PathVariable("id") long id, @RequestParam String title) {
    admin(http, "library_remove");
    points.removeProduct(id, title);
    return Map.of("ok", true);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, Object>> error(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode()).header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(Map.of("error", e.getReason() == null ? "invalid_request" : e.getReason()));
  }

  private long admin(HttpServletRequest http, String action) {
    var pass = tickets.check(http.getHeader(McpCsatBankUploadController.TICKET_HEADER));
    if (pass == null) throw McpOAuth.error(401, "invalid_or_expired_csat_bank_ticket");
    if (!"ADMIN".equals(pass.identity().principal().role())) throw McpOAuth.error(403, "admin_only");
    rate.check("write:" + pass.identity().grantId(), McpRateLimit.PER_GRANT);
    oauth.audit(pass.identity(), action, "school-orders", "ALLOW", 0);
    return pass.identity().principal().userId();
  }
}
