package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.ExamType;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Heading;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Report;
import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 원장이 적중 리포트를 확정하면 내신 Wiki의 같은 시험 Context에 두 가지를 올린다(원장 지시 2026-12-15, 「기출+분석 둘 다」).
 *
 * <ol>
 *   <li>기출(PAST_EXAM): 코디에 낸 기출 시험지 PDF(자료함 파일, 적중률 리포트 작업 HIT_REPORT가 가리킨 것). 리포트마다 한 번만.</li>
 *   <li>기출 분석(EXAM_ANALYSIS): 확정된 판정표 요약 HTML. 시험 원문·학생 정보·원가 없이 리포트에 이미 있는 요약만 담는다. 확정할 때마다.</li>
 * </ol>
 *
 * <p>확정 커밋 뒤 따로 돌아 확정 응답을 기다리게 하지 않는다. 실패해도 확정은 그대로이며, 기록(hit_report_events)과 로그만 남긴다.
 */
@Component
public class HitReportWikiSync {
  static final String PAST_EXAM_DONE = "WIKI_PAST_EXAM";
  static final String ANALYSIS_DONE = "WIKI_ANALYSIS";
  private static final Logger log = LoggerFactory.getLogger(HitReportWikiSync.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final HitReports reports;
  private final JdbcTemplate jdbc;
  private final WikiIdentitySigner signer;
  private final InboxService inbox;
  private final String base;
  private final HttpClient http;
  private final Executor executor;

  @Autowired
  HitReportWikiSync(HitReports reports, JdbcTemplate jdbc, WikiIdentitySigner signer, InboxService inbox,
      @Value("${app.wiki.base-url:http://127.0.0.1:8000}") String base) {
    this(reports, jdbc, signer, inbox, base,
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), Executors.newSingleThreadExecutor());
  }

  HitReportWikiSync(HitReports reports, JdbcTemplate jdbc, WikiIdentitySigner signer, InboxService inbox, String base,
      HttpClient http, Executor executor) {
    this.reports = reports;
    this.jdbc = jdbc;
    this.signer = signer;
    this.inbox = inbox;
    this.base = base;
    this.http = http;
    this.executor = executor;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onConfirmed(HitReportConfirmed event) {
    executor.execute(() -> sync(event));
  }

  /** 확정된 리포트의 분석을 올리고, 아직 안 올린 기출 원본이 있으면 함께 올린다. */
  void sync(HitReportConfirmed event) {
    try {
      Report report = reports.printable(event.actor(), event.reportId());
      Map<String, String> ctx = wikiContext(report.heading());
      String title = report.heading().title();
      long analysisId = upload(event.actor(), ctx, "EXAM_ANALYSIS", title + " 적중 분석", "hit-report-analysis.html",
          "text/html; charset=utf-8", analysisHtml(report).getBytes(StandardCharsets.UTF_8));
      record(event, ANALYSIS_DONE, analysisId);
      if (!done(event.reportId(), PAST_EXAM_DONE)) {
        var inboxId = pastExamInbox(report.heading());
        if (inboxId.isPresent()) {
          var file = inbox.file(event.actor(), inboxId.get());
          long pastId = upload(event.actor(), ctx, "PAST_EXAM", title + " 기출", "past-exam.pdf", "application/pdf", file.bytes());
          record(event, PAST_EXAM_DONE, pastId);
        }
      }
    } catch (Exception e) {
      log.warn("적중 리포트 {} 내신 Wiki 등록 실패: {}", event.reportId(), e.toString());
    }
  }

  /** 리포트 머리글을 내신 Wiki 시험 키(학교·「1학년」·연도·「2학기」·「기말고사」·과목)로 바꾼다. */
  static Map<String, String> wikiContext(Heading h) {
    Map<String, String> ctx = new LinkedHashMap<>();
    ctx.put("school", h.school());
    ctx.put("grade", h.grade() + "학년");
    ctx.put("year", String.valueOf(h.examYear()));
    ctx.put("semester", h.semester() + "학기");
    ctx.put("exam", h.examType() == ExamType.MIDTERM ? "중간고사" : "기말고사");
    ctx.put("subject", h.subject());
    return ctx;
  }

  /** 확정 판정표 요약. 리포트 화면에 이미 있는 값(유형·판정·근거 회차·짧은 메모·적중률)만 담는다. */
  static String analysisHtml(Report r) {
    StringBuilder s = new StringBuilder("<!doctype html><html lang=\"ko\"><head><meta charset=\"utf-8\"><title>")
        .append(esc(r.heading().title())).append(" 적중 분석</title></head><body>");
    s.append("<h1>").append(esc(r.heading().title())).append(" 적중 분석</h1>");
    s.append("<p>적중률 ").append(esc(r.rate().display()));
    if (r.overall() != null && r.overall().display() != null && !r.overall().display().equals(r.rate().display()))
      s.append(" · 전체 문항 기준 ").append(esc(r.overall().display()));
    s.append("</p>");
    if (r.basisNote() != null && !r.basisNote().isBlank()) s.append("<p>범위: ").append(esc(r.basisNote())).append("</p>");
    if (r.trendSummary() != null && !r.trendSummary().isBlank()) s.append("<p>출제 경향: ").append(esc(r.trendSummary())).append("</p>");
    s.append("<table><thead><tr><th>번호</th><th>영역</th><th>판정</th><th>근거</th><th>메모</th></tr></thead><tbody>");
    for (var item : r.items()) {
      s.append("<tr><td>").append(item.questionNo()).append("</td><td>").append(esc(item.questionType()))
          .append("</td><td>").append(item.verdict().label()).append(item.inBasis() ? "" : " (범위 밖)")
          .append("</td><td>").append(item.evidence() == null ? "" : "예상문제 " + esc(item.evidence().label()))
          .append("</td><td>").append(esc(item.note())).append("</td></tr>");
    }
    return s.append("</tbody></table></body></html>").toString();
  }

  /** 같은 사업체·같은 시험을 맡긴 가장 최근 적중률 리포트 작업의 자료함 파일. */
  Optional<String> pastExamInbox(Heading h) {
    List<String> plans = jdbc.queryForList(
        "select plan_json from coord_jobs where kind = 'PC_TASK' and business_id = ? and plan_json like ? "
            + "order by created_at desc limit 20", String.class, h.businessId(), "%\"HIT_REPORT\"%");
    for (String raw : plans) {
      JsonNode plan = JSON.readTree(raw);
      if ("HIT_REPORT".equals(plan.path("type").asText()) && plan.hasNonNull("inboxId") && sameExam(plan.path("exam"), h))
        return Optional.of(plan.path("inboxId").asText());
    }
    return Optional.empty();
  }

  static boolean sameExam(JsonNode exam, Heading h) {
    return h.school().equals(exam.path("school").asText().strip())
        && h.examYear() == exam.path("year").asInt()
        && String.valueOf(h.grade()).equals(digits(exam.path("grade").asText()))
        && String.valueOf(h.semester()).equals(digits(exam.path("semester").asText()))
        && exam.path("exam").asText().contains(h.examType() == ExamType.MIDTERM ? "중간" : "기말");
  }

  private static String digits(String text) {
    return text.replaceAll("\\D", "");
  }

  private boolean done(Long reportId, String action) {
    Integer count = jdbc.queryForObject("select count(*) from hit_report_events where report_id = ? and action = ?",
        Integer.class, reportId, action);
    return count != null && count > 0;
  }

  private void record(HitReportConfirmed event, String action, long materialId) {
    jdbc.update("insert into hit_report_events (report_id, actor_id, action, previous_value, created_at) values (?, ?, ?, ?, ?)",
        event.reportId(), event.actor().userId(), action, JSON.writeValueAsString(Map.of("wikiMaterialId", materialId)),
        LocalDateTime.now(KstTime.ZONE));
  }

  /** 내신 Wiki 기존 자료 등록 API({@code POST /api/exam-materials})로 원장 본인의 Wiki 작업 공간에 올린다. */
  private long upload(AuthenticatedPrincipal owner, Map<String, String> ctx, String materialType, String title,
      String filename, String contentType, byte[] bytes) throws IOException, InterruptedException {
    String boundary = "hit-" + UUID.randomUUID();
    var body = new ByteArrayOutputStream();
    field(body, boundary, "core_type", "school_print");
    field(body, boundary, "material_type", materialType);
    for (var entry : ctx.entrySet()) field(body, boundary, entry.getKey(), entry.getValue());
    field(body, boundary, "title", title);
    body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"original\"; filename=\"" + filename + "\"\r\n"
        + "Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
    body.write(bytes);
    body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    var request = HttpRequest.newBuilder(URI.create(base + "/api/exam-materials"))
        .timeout(Duration.ofSeconds(60))
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
    signer.sign(request, owner);
    var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (response.statusCode() != 201) throw new IOException("wiki " + materialType + " " + response.statusCode());
    return JSON.readTree(response.body()).path("id").asLong();
  }

  private static void field(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n")
        .getBytes(StandardCharsets.UTF_8));
    out.write((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    out.write("\r\n".getBytes(StandardCharsets.UTF_8));
  }

  private static String esc(String text) {
    return text == null ? "" : HtmlUtils.htmlEscape(text, "UTF-8");
  }
}
