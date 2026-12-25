package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.studio.CsatBankWiki;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.DocumentUploadValidator;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikioriginal.service.WikiExamOriginalService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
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
  private final WikiExamOriginalService originals;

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

  /** 모의고사 위키 자료(문제지·정답지·해설) 파일 하나를 등록한다. 관리자 화면의 등록과 같고, 관리자 연결만 쓴다. */
  @PostMapping("/mcp/csat-bank/exam-originals")
  public ResponseEntity<?> examOriginal(
      HttpServletRequest http,
      @RequestParam String title,
      @RequestParam int grade,
      @RequestParam("doc_type") String docType,
      @RequestParam String subject,
      @RequestParam int year,
      @RequestParam int month,
      @RequestParam String filename)
      throws Exception {
    var pass = pass(http);
    if (!"ADMIN".equals(pass.identity().principal().role())) throw McpOAuth.error(403, "admin_only");
    var file = new RawFile(filename, body(http));
    var saved = originals.create(title, grade, null, docType, true, file, year, month, subject);
    oauth.audit(pass.identity(), "wiki_exam_original", "wiki-originals", "ALLOW", 0);
    return ResponseEntity.ok(saved);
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

  /** 요청 본문을 관리자 등록과 같은 서비스에 넘기기 위한 파일. */
  record RawFile(String filename, byte[] bytes) implements MultipartFile {
    @Override
    public String getName() {
      return "file";
    }

    @Override
    public String getOriginalFilename() {
      return filename;
    }

    @Override
    public String getContentType() {
      return DocumentUploadValidator.contentType(filename);
    }

    @Override
    public boolean isEmpty() {
      return bytes.length == 0;
    }

    @Override
    public long getSize() {
      return bytes.length;
    }

    @Override
    public byte[] getBytes() {
      return bytes;
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(bytes);
    }

    @Override
    public void transferTo(File dest) throws IOException {
      Files.write(dest.toPath(), bytes);
    }
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<?> error(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .cacheControl(CacheControl.noStore())
        .body(Map.of("error", e.getReason() == null ? "invalid_request" : e.getReason()));
  }
}
