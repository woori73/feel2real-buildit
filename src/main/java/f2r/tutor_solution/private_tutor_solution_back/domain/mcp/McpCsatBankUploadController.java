package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryCrossReview;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyPassages;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.CsatBankWiki;
import f2r.tutor_solution.private_tutor_solution_back.domain.study.StudyClips;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.DocumentUploadValidator;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikianalysis.service.WikiAnalysisMaterialService;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikioriginal.service.WikiExamOriginalService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
  private final WikiAnalysisMaterialService materials;
  private final FactoryCrossReview crossReview;
  private final StudyPassages passages;
  private final StudyClips clips;
  private final f2r.tutor_solution.private_tutor_solution_back.domain.points.QuestionPicks picks;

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

  /** 내신 Wiki의 옛 학습자료(SCHOOL_PRINT) 하나를 지운다. 제목이 같을 때만 지워지고, 기출은 지우지 않는다. */
  @PostMapping("/mcp/csat-bank/exam-materials/{id}/remove")
  public ResponseEntity<byte[]> removeExamMaterial(HttpServletRequest http, @PathVariable("id") long id, @RequestParam String title)
      throws Exception {
    var pass = adminPass(http);
    var out = wiki.removeExamMaterial(id, title, pass.identity().principal());
    oauth.audit(pass.identity(), "wiki_exam_material_remove", "exam-materials", out.getStatusCode().is2xxSuccessful() ? "ALLOW" : "DENY", 0);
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

  /** 모의고사 위키 분석 자료(워크북·예상문제 등) 파일 하나를 원본 그대로 읽는다. 다운로드 통계에는 넣지 않는다. */
  @GetMapping("/mcp/csat-bank/wiki-materials/{id}")
  public ResponseEntity<byte[]> wikiMaterial(HttpServletRequest http, @PathVariable Long id) {
    var pass = adminPass(http);
    var file = materials.getPublicDownload(id);
    oauth.audit(pass.identity(), "wiki_analysis_material_read", "wiki-materials", "ALLOW", 0);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .cacheControl(CacheControl.noStore())
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
        .header("X-Content-Type-Options", "nosniff")
        .body(file.bytes());
  }

  /** 다듬은 자료를 모의고사 위키에 넣는다. 먼저 숨김으로 들어가고, 공개는 관리자 화면에서 켠다. */
  @PostMapping("/mcp/csat-bank/wiki-materials")
  public ResponseEntity<?> saveWikiMaterial(
      HttpServletRequest http,
      @RequestParam String title,
      @RequestParam(required = false) String description,
      @RequestParam int grade,
      @RequestParam int year,
      @RequestParam String semester,
      @RequestParam String exam,
      @RequestParam String subject,
      @RequestParam String filename)
      throws Exception {
    var pass = adminPass(http);
    var file = new RawFile(filename, body(http));
    var saved = materials.create(title, description, null, grade, year, semester, exam, subject, false, file);
    oauth.audit(pass.identity(), "wiki_analysis_material", "wiki-materials", "ALLOW", 0);
    return ResponseEntity.ok(saved);
  }

  /** 만든 문제지·해설 글 파일 하나(UTF-8, 20만 자 이내)를 다른 AI에게 읽혀 지적을 받는다. 관리자 연결만, 글은 저장하지 않는다. */
  @PostMapping("/mcp/csat-bank/cross-review")
  public ResponseEntity<?> crossReview(HttpServletRequest http, @RequestParam String title) throws Exception {
    var pass = adminPass(http);
    try {
      String findings = crossReview.review(title, new String(body(http), StandardCharsets.UTF_8));
      oauth.audit(pass.identity(), "factory_cross_review", "csat-bank", "ALLOW", 0);
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("findings", findings));
    } catch (IllegalArgumentException e) {
      throw McpOAuth.error(400, e.getMessage());
    } catch (IllegalStateException e) {
      throw McpOAuth.error(503, e.getMessage());
    }
  }

  /** 영어 지문 해설 묶음(JSON 배열)을 학생 코디가 찾아 쓰는 자료에 넣는다. 같은 책·문항은 새 내용으로 바꾼다. */
  @PostMapping("/mcp/csat-bank/passages")
  public ResponseEntity<?> passages(HttpServletRequest http) throws Exception {
    var pass = adminPass(http);
    try {
      int saved = passages.save(body(http));
      oauth.audit(pass.identity(), "study_passages", "csat-bank", "ALLOW", 0);
      return ResponseEntity.ok(Map.of("saved", saved));
    } catch (IllegalArgumentException e) {
      throw McpOAuth.error(400, e.getMessage());
    }
  }

  /** 회원만 보는 영상(mp4)·요약본(pdf) 하나를 서버 폴더에 넣는다. 관리자 연결만. 같은 이름은 새 파일로 바뀐다. */
  @PostMapping("/mcp/csat-bank/clips/{name}")
  public Map<String, Object> clip(HttpServletRequest http, @PathVariable("name") String name) throws Exception {
    var pass = adminPass(http);
    clips.save(name, body(http));
    oauth.audit(pass.identity(), "study_clip", "csat-bank", "ALLOW", 0);
    return Map.of("ok", true);
  }

  /** 변형문제 골라 받기의 한 강(PDF 하나, 문항마다 문제·해설 두 쪽)을 숨긴 채로 넣는다. 관리자 연결만. */
  @PostMapping("/mcp/csat-bank/picks")
  public Map<String, Object> picks(HttpServletRequest http, @RequestParam("grade") int grade, @RequestParam("book") String book,
      @RequestParam("unit") int unit, @RequestParam(name = "price", defaultValue = "100") int price,
      @RequestParam("items") java.util.List<String> items) throws Exception {
    var pass = adminPass(http);
    var saved = picks.save(pass.identity().principal().userId(), grade, book, unit, price, items, body(http));
    oauth.audit(pass.identity(), "question_picks", "csat-bank", "ALLOW", 0);
    return saved;
  }

  /** 원장이 확인한 강을 회원에게 보이거나 다시 숨긴다. */
  @PostMapping("/mcp/csat-bank/picks/{unitId}/visible")
  public Map<String, Object> showPicks(HttpServletRequest http, @PathVariable("unitId") long unitId, @RequestParam("value") boolean value) {
    var pass = adminPass(http);
    picks.show(unitId, value);
    oauth.audit(pass.identity(), "question_picks_visible", "csat-bank", "ALLOW", 0);
    return Map.of("ok", true, "visible", value);
  }

  private McpCsatBankTickets.Pass adminPass(HttpServletRequest http) {
    var pass = pass(http);
    if (!"ADMIN".equals(pass.identity().principal().role())) throw McpOAuth.error(403, "admin_only");
    return pass;
  }

  private McpCsatBankTickets.Pass pass(HttpServletRequest http) {
    var pass = tickets.check(http.getHeader(TICKET_HEADER));
    if (pass == null) throw McpOAuth.error(401, "invalid_or_expired_csat_bank_ticket");
    rate.check("write:" + pass.identity().grantId(), McpRateLimit.PER_GRANT);
    return pass;
  }

  static byte[] body(HttpServletRequest http) throws Exception {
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
