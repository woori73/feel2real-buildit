package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 코디 대화에 원장이 첨부한 사진·PDF를 내신 Wiki 학습자료·기출로 올린다(2026-12-12 원장 승인).
 *
 * <p>흐름: 모델이 {@link #TOOL}을 부르면 이 턴의 첨부를 한 PDF로 묶어 서버 메모리에 잠시 두고(40분 — 승인 카드는 30분 유효) 승인 카드
 * 「학교·학년·시험·자료 종류·파일 수」를 만든다. 원장이 카드를 누르면 그때 Wiki의 기존 자료 등록 API
 * ({@code POST /api/exam-materials})로 원장 본인의 Wiki 작업 공간에 올린다. 카드 전에는 Wiki에 아무것도 쓰지 않는다.
 * 서버가 다시 시작되면 잠시 둔 파일은 사라지고, 카드를 누르면 「다시 보내 주세요」로 끝난다.
 */
@Service
class CodiWikiMaterials {
  static final String TOOL = "save_wiki_material";
  /** 기출 시험지를 적중률 리포트 공정(PC 작업 HIT_REPORT)에 맡기는 도구(원장 지시 2026-12-15). 첨부를 묶는 방식은 위와 같다. */
  static final String HIT_TOOL = "hit_report_request";
  static final Map<String, String> TYPES = Map.of("SCHOOL_PRINT", "학습자료", "PAST_EXAM", "기출");
  /** 승인 카드는 30분 동안 누를 수 있다. 조금 더 두고 지운다. */
  static final Duration KEEP = Duration.ofMinutes(40);
  static final long MAX_STAGED_BYTES = 256L * 1024 * 1024;
  static final long MAX_PDF_BYTES = 30L * 1024 * 1024;

  record Staged(long owner, byte[] pdf, int pages, Instant until) {}

  record Draft(ObjectNode arguments, String summary) {}

  private final WikiIdentitySigner signer;
  private final ObjectMapper json;
  private final String base;
  private final Clock clock;
  private final Map<String, Staged> staged = new LinkedHashMap<>();
  private HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  @Autowired(required = false) private f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService inbox;

  @Autowired
  CodiWikiMaterials(WikiIdentitySigner signer, ObjectMapper json,
      @Value("${app.wiki.base-url:http://127.0.0.1:8000}") String base) {
    this(signer, json, base, Clock.systemUTC(), null);
  }

  CodiWikiMaterials(WikiIdentitySigner signer, ObjectMapper json, String base, Clock clock, HttpClient http) {
    this.signer = signer;
    this.json = json;
    this.base = base;
    this.clock = clock;
    if (http != null) this.http = http;
  }

  static Map<String, Object> definition() {
    var text = Map.of("type", "string", "minLength", 1, "maxLength", 100);
    return Map.of(
        "name", TOOL,
        "title", "내신 Wiki에 자료 올리기",
        "description", "원장이 이 대화에 첨부한 사진·PDF 전체를 한 PDF로 묶어 내신 Wiki의 해당 시험 Context(학교·학년·연도·학기·시험)에"
            + " 학습자료(SCHOOL_PRINT) 또는 기출(PAST_EXAM)로 올리는 승인 카드를 만든다. 원장이 카드를 누르면 저장된다.",
        "inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "school", text, "grade", text, "semester", text, "exam", text,
                "year", Map.of("type", "integer", "minimum", 2000, "maximum", 2100),
                "subject", Map.of("type", "string", "maxLength", 80, "default", "영어"),
                "material_type", Map.of("type", "string", "enum", List.copyOf(new TreeSet<>(TYPES.keySet()))),
                "title", Map.of("type", "string", "maxLength", 150)),
            "required", List.of("school", "grade", "year", "semester", "exam", "material_type"),
            "additionalProperties", false),
        "annotations", Map.of("readOnlyHint", false, "destructiveHint", false));
  }

  static Map<String, Object> hitDefinition() {
    var text = Map.of("type", "string", "minLength", 1, "maxLength", 100);
    return Map.of(
        "name", HIT_TOOL,
        "title", "적중률 리포트 맡기기",
        "description", "원장이 이 대화에 첨부한 기출 시험지 사진·PDF 전체를 한 PDF로 묶어 적중률 리포트 공정에 맡기는 승인 카드를 만든다."
            + " 원장이 카드를 누르면 작업자가 내신 Wiki 자료와 대조해 리포트 초안(판정 제안)과 블로그 카드를 만들어 코디로 돌려준다."
            + " 판정 확정은 원장이 하고, 확정되면 기출 원본과 확정 분석이 내신 Wiki에 올라간다.",
        "inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "school", text, "grade", text, "semester", text, "exam", text,
                "year", Map.of("type", "integer", "minimum", 2000, "maximum", 2100),
                "subject", Map.of("type", "string", "maxLength", 80, "default", "영어"),
                "title", Map.of("type", "string", "maxLength", 150)),
            "required", List.of("school", "grade", "year", "semester", "exam"),
            "additionalProperties", false),
        "annotations", Map.of("readOnlyHint", false, "destructiveHint", false));
  }

  /** 적중률 리포트 맡기기: 기출로 묶어 잠시 두고, 카드에는 맡길 시험과 쪽 수를 보인다. */
  Draft stageHitReport(AuthenticatedPrincipal owner, JsonNode args, List<byte[]> pages) {
    var copy = args.isObject() ? ((ObjectNode) args).deepCopy() : json.createObjectNode();
    copy.put("material_type", "PAST_EXAM");
    if (copy.path("title").asText("").isBlank()) copy.put("title", "기출 시험지");
    var staged = stage(owner, copy, pages);
    var draft = staged.arguments();
    draft.put("purpose", HIT_TOOL);
    String context = String.join(" · ", draft.get("school").asText(), draft.get("grade").asText(),
        draft.get("year").asInt() + " " + draft.get("semester").asText() + " " + draft.get("exam").asText(), draft.get("subject").asText());
    return new Draft(draft, "적중률 리포트 맡기기 · " + context + " · 기출 시험지 " + draft.get("files").asInt()
        + "장 · 판정 확정은 원장님, 확정 뒤 기출·분석을 내신 Wiki에 올림");
  }

  /** 원장이 카드를 누른 뒤에만: 잠시 둔 PDF를 자료함에 두고 HIT_REPORT 작업을 대기열에 올린다. */
  Map<String, Object> applyHitReport(AuthenticatedPrincipal owner, JsonNode args) throws Exception {
    if (inbox == null || !HIT_TOOL.equals(args.path("purpose").asText())) throw McpOAuth.error(403, "tool_not_granted");
    Staged file;
    String key = args.path("upload").asText("");
    synchronized (this) {
      expire();
      file = staged.get(key);
    }
    if (file == null || file.owner() != owner.userId()) throw McpOAuth.error(409, "올려 둔 첨부가 만료됐습니다. 사진을 다시 보내 주세요.");
    Map<String, Object> exam = new LinkedHashMap<>();
    for (String field : List.of("school", "grade", "semester", "exam", "subject")) exam.put(field, args.path(field).asText(""));
    exam.put("year", args.path("year").asInt());
    var job = inbox.hitReport(owner, file.pdf(), args.path("title").asText("기출 시험지"), exam);
    synchronized (this) { staged.remove(key); }
    return Map.of("queued", true, "jobId", job.get("jobId"), "pages", file.pages(),
        "message", "적중률 리포트 작업을 맡겼습니다. 끝나면 판정 제안과 카드를 코디로 알려 드립니다.");
  }

  /** 모델 인자를 확인하고 첨부를 한 PDF로 묶어 잠시 둔다. 돌려준 인자(upload 열쇠 포함)가 승인 카드에 저장된다. */
  synchronized Draft stage(AuthenticatedPrincipal owner, JsonNode args, List<byte[]> pages) {
    if (pages == null || pages.isEmpty()) throw McpOAuth.error(400, "attachment_required");
    var draft = json.createObjectNode();
    for (String field : List.of("school", "grade", "semester", "exam")) {
      String value = args.path(field).asText("").strip();
      if (value.isEmpty() || value.length() > 100) throw McpOAuth.error(400, "invalid_exam_context");
      draft.put(field, value);
    }
    int year = args.path("year").asInt(0);
    if (!args.path("year").canConvertToInt() || year < 2000 || year > 2100) throw McpOAuth.error(400, "invalid_exam_context");
    draft.put("year", year);
    String type = args.path("material_type").asText("").strip().toUpperCase(Locale.ROOT);
    if (!TYPES.containsKey(type)) throw McpOAuth.error(400, "invalid_material_type");
    draft.put("material_type", type);
    String subject = args.path("subject").asText("영어").strip();
    if (subject.isEmpty() || subject.length() > 80) throw McpOAuth.error(400, "invalid_exam_context");
    draft.put("subject", subject);
    String title = McpRedaction.text(args.path("title").asText("").strip());
    draft.put("title", title.length() > 150 ? title.substring(0, 150) : title);
    byte[] pdf = pdf(pages);
    expire();
    long used = staged.values().stream().mapToLong(s -> s.pdf().length).sum();
    while (!staged.isEmpty() && used + pdf.length > MAX_STAGED_BYTES) {
      var oldest = staged.keySet().iterator().next();
      used -= staged.remove(oldest).pdf().length;
    }
    String key = UUID.randomUUID().toString();
    staged.put(key, new Staged(owner.userId(), pdf, pages.size(), clock.instant().plus(KEEP)));
    draft.put("upload", key);
    draft.put("files", pages.size());
    String context = String.join(" · ", draft.get("school").asText(), draft.get("grade").asText(),
        year + " " + draft.get("semester").asText() + " " + draft.get("exam").asText(), subject);
    String summary = "내신 Wiki 자료 올리기 · " + context + " · " + TYPES.get(type)
        + (title.isBlank() ? "" : " · " + draft.get("title").asText()) + " · 파일 " + pages.size() + "장";
    return new Draft(draft, summary);
  }

  /** 원장이 카드를 누른 뒤에만: 잠시 둔 PDF를 원장 본인의 Wiki 작업 공간에 자료로 등록한다. */
  Map<String, Object> apply(AuthenticatedPrincipal owner, JsonNode args) throws Exception {
    Staged file;
    String key = args.path("upload").asText("");
    synchronized (this) {
      expire();
      file = staged.get(key);
    }
    if (file == null || file.owner() != owner.userId()) throw McpOAuth.error(409, "올려 둔 첨부가 만료됐습니다. 사진을 다시 보내 주세요.");
    String boundary = "codi-" + UUID.randomUUID();
    var body = new ByteArrayOutputStream();
    field(body, boundary, "core_type", "school_print");
    field(body, boundary, "material_type", args.path("material_type").asText());
    for (String name : List.of("school", "grade", "year", "semester", "exam", "subject", "title"))
      field(body, boundary, name, args.path(name).asText(""));
    body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"original\"; filename=\"codi-material.pdf\"\r\n"
        + "Content-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8));
    body.write(file.pdf());
    body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    var request = HttpRequest.newBuilder(URI.create(base + "/api/exam-materials"))
        .timeout(Duration.ofSeconds(60))
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
    signer.sign(request, owner);
    var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (response.statusCode() != 201) throw McpOAuth.error(409, "wiki_save_failed");
    synchronized (this) { staged.remove(key); }
    var saved = json.readTree(response.body());
    return Map.of("saved", true, "message", "내신 Wiki에 자료를 올렸습니다.", "materialId", saved.path("id").asLong(),
        "pages", file.pages());
  }

  synchronized int stagedCount() { return staged.size(); }

  private void expire() {
    Instant now = clock.instant();
    staged.values().removeIf(s -> !s.until().isAfter(now));
  }

  private static void field(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n")
        .getBytes(StandardCharsets.UTF_8));
    out.write(value.getBytes(StandardCharsets.UTF_8));
    out.write("\r\n".getBytes(StandardCharsets.UTF_8));
  }

  /** 첨부 쪽(사진·PDF를 쪽 그림으로 바꾼 것)을 쪽마다 그림 크기 그대로 한 PDF에 담는다. */
  static byte[] pdf(List<byte[]> pages) {
    try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
      for (byte[] bytes : pages) {
        PDImageXObject image;
        if (bytes.length > 2 && (bytes[0] & 255) == 0xFF && (bytes[1] & 255) == 0xD8) {
          image = JPEGFactory.createFromByteArray(doc, bytes);
        } else {
          var decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
          if (decoded == null) throw McpOAuth.error(400, "invalid_attachment");
          image = LosslessFactory.createFromImage(doc, decoded);
        }
        var page = new PDPage(new PDRectangle(image.getWidth(), image.getHeight()));
        doc.addPage(page);
        try (var content = new PDPageContentStream(doc, page)) {
          content.drawImage(image, 0, 0, image.getWidth(), image.getHeight());
        }
      }
      doc.save(out);
      if (out.size() > MAX_PDF_BYTES) throw McpOAuth.error(413, "wiki_material_too_large");
      return out.toByteArray();
    } catch (IOException e) {
      throw McpOAuth.error(400, "invalid_attachment");
    }
  }
}
