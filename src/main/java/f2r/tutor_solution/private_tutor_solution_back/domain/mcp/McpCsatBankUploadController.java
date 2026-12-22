package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.studio.CsatBankWiki;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * begin_csat_bank_upload 표로 수능영어 Wiki ⑥ 유형별 문제은행에 문항 묶음·mp3를, 내신 Wiki에 기출·기출 분석을 넣는
 * 경로(원장 지시 2026-12-19, 2026-12-22 「내신 위키에 등록하기」).
 *
 * <p>표를 받은 연결의 사람 신원으로 Wiki 쓰기 경로만 부른다. 쓰기 권한(원장 작업 공간)은 Wiki가 판단한다. 요청 하나는
 * 20 MiB까지(문항 500개 묶음·mp3 한 개 기준). mp3는 원본 bytes(audio/mpeg) 그대로 보내는 것을 권한다.
 */
@RestController
@RequiredArgsConstructor
public class McpCsatBankUploadController {
  public static final String TICKET_HEADER = "X-Csat-Bank-Ticket";
  static final long MAX_BYTES = 20L * 1024 * 1024;

  private final McpOAuth oauth;
  private final McpRateLimit rate;
  private final McpCsatBankTickets tickets;
  private final CsatBankWiki wiki;

  @PostMapping("/mcp/csat-bank/items")
  public ResponseEntity<byte[]> items(HttpServletRequest http) throws Exception {
    var pass = pass(http);
    var out = wiki.items(body(http), pass.identity().principal());
    oauth.audit(pass.identity(), "csat_bank_items", "csat-bank", out.getStatusCode().is2xxSuccessful() ? "ALLOW" : "DENY", 0);
    return out;
  }

  @PostMapping("/mcp/csat-bank/variants")
  public ResponseEntity<byte[]> variants(HttpServletRequest http) throws Exception {
    var pass = pass(http);
    var out = wiki.variants(body(http), pass.identity().principal());
    oauth.audit(pass.identity(), "csat_bank_variants", "csat-bank", out.getStatusCode().is2xxSuccessful() ? "ALLOW" : "DENY", 0);
    return out;
  }

  @PostMapping("/mcp/csat-bank/audio")
  public ResponseEntity<byte[]> audio(HttpServletRequest http) throws Exception {
    // bank_key는 쿼리 문자열에서 직접 읽는다(@RequestParam은 multipart 본문을 먼저 소비한다).
    var pass = pass(http);
    byte[] bytes = body(http);
    return wiki.audio(CsatBankWiki.bankKey(http.getQueryString()), http.getContentType(), bytes, pass.identity().principal());
  }

  /** 기출(PAST_EXAM)·기출 분석(EXAM_ANALYSIS)·학습자료(SCHOOL_PRINT) 파일 원본 하나를 내신 Wiki에 새 자료로 등록한다. */
  @PostMapping("/mcp/csat-bank/exam-materials")
  public ResponseEntity<byte[]> examMaterial(
      HttpServletRequest http,
      @RequestParam("material_type") String type,
      @RequestParam String school,
      @RequestParam String grade,
      @RequestParam int year,
      @RequestParam String semester,
      @RequestParam String exam,
      @RequestParam(defaultValue = "영어") String subject,
      @RequestParam(defaultValue = "") String title,
      @RequestParam String filename)
      throws Exception {
    var pass = pass(http);
    var material = new CsatBankWiki.ExamMaterial(type, school, grade, year, semester, exam, subject, title, filename);
    var out = wiki.examMaterial(material, body(http), pass.identity().principal());
    oauth.audit(pass.identity(), "wiki_exam_material", "exam-materials", out.getStatusCode().is2xxSuccessful() ? "ALLOW" : "DENY", 0);
    return out;
  }

  private McpCsatBankTickets.Pass pass(HttpServletRequest http) {
    var pass = tickets.check(http.getHeader(TICKET_HEADER));
    if (pass == null) throw McpOAuth.error(401, "invalid_or_expired_csat_bank_ticket");
    rate.check("write:" + pass.identity().grantId(), McpRateLimit.PER_GRANT);
    return pass;
  }

  private static byte[] body(HttpServletRequest http) throws Exception {
    long declared = http.getContentLengthLong();
    if (declared == 0 || declared > MAX_BYTES) throw McpOAuth.error(413, "body_size_1B_to_20MiB");
    byte[] bytes = http.getInputStream().readNBytes((int) MAX_BYTES + 1);
    if (bytes.length == 0 || bytes.length > MAX_BYTES) throw McpOAuth.error(413, "body_size_1B_to_20MiB");
    return bytes;
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<?> error(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .cacheControl(CacheControl.noStore())
        .body(Map.of("error", e.getReason() == null ? "invalid_request" : e.getReason()));
  }
}
