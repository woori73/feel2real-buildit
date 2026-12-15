package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.BasisType;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Evidence;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.ExamType;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Heading;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Rate;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Report;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Status;
import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports.Verdict;
import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("HitReportWikiSync — 확정된 적중 리포트의 기출·분석을 내신 Wiki에 올린다")
class HitReportWikiSyncTest {
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
  static final JsonMapper JSON = JsonMapper.builder().build();

  final HitReports reports = mock(HitReports.class);
  final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  final InboxService inbox = mock(InboxService.class);
  final HttpClient http = mock(HttpClient.class);
  final HitReportWikiSync sync = new HitReportWikiSync(reports, jdbc,
      new WikiIdentitySigner("unit-test-signing-secret-0123456789"), inbox, "http://wiki.invalid", http, Runnable::run);

  static Heading heading() {
    return new Heading(1L, 5L, "가상중", 1, 2026, 2, ExamType.FINAL, "영어", 3, Status.CONFIRMED);
  }

  static Report report() {
    var items = List.of(
        new Item(1, "어휘", "<b>문맥 어휘</b>", true, Verdict.SAME, new Evidence(6, 6, "어휘")),
        new Item(2, "문법", "관계대명사", true, Verdict.SIMILAR, new Evidence(3, 12, null)),
        new Item(3, "서술형", "조건 영작", false, Verdict.MISS, null));
    return new Report(heading(), "가상 학원", "본문 중심 출제", "예상문제 7회", 7, 140, null, BasisType.RANGE, "서술형 제외",
        new Rate(2, 2, "2/2 · 100.0%"), new Rate(2, 3, "2/3 · 66.7%"), 0, items, LocalDateTime.of(2026, 12, 15, 10, 0));
  }

  static String plan(String school, String exam, String inboxId) {
    return JSON.createObjectNode().put("type", "HIT_REPORT").put("inboxId", inboxId)
        .set("exam", JSON.createObjectNode().put("school", school).put("grade", "1학년").put("year", 2026)
            .put("semester", "2학기").put("exam", exam)).toString();
  }

  @SuppressWarnings("unchecked")
  HttpResponse<Object> created(long id) {
    HttpResponse<Object> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(201);
    when(response.body()).thenReturn("{\"id\":" + id + "}");
    return response;
  }

  static String body(HttpRequest request) throws Exception {
    var out = new ByteArrayOutputStream();
    var done = new CompletableFuture<Void>();
    request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
      public void onSubscribe(Flow.Subscription s) { s.request(Long.MAX_VALUE); }
      public void onNext(ByteBuffer b) { byte[] a = new byte[b.remaining()]; b.get(a); out.writeBytes(a); }
      public void onError(Throwable t) { done.completeExceptionally(t); }
      public void onComplete() { done.complete(null); }
    });
    done.get();
    return out.toString(StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("given 1학년 2학기 기말 리포트 when wikiContext then 내신 Wiki 시험 키 형식")
  void wikiContextUsesWikiKeys() {
    // given
    var heading = heading();

    // when
    var ctx = HitReportWikiSync.wikiContext(heading);

    // then
    assertThat(ctx).containsEntry("school", "가상중").containsEntry("grade", "1학년").containsEntry("year", "2026")
        .containsEntry("semester", "2학기").containsEntry("exam", "기말고사").containsEntry("subject", "영어");
  }

  @Test
  @DisplayName("given 확정 리포트 when analysisHtml then 판정·근거·범위 밖 표시만 담고 메모는 이스케이프한다")
  void analysisHtmlHasSummaryOnly() {
    // given
    var report = report();

    // when
    String html = HitReportWikiSync.analysisHtml(report);

    // then
    assertThat(html).contains("가상중 1학년 2026년 2학기 기말 영어 적중 분석").contains("적중률 2/2 · 100.0%")
        .contains("전체 문항 기준 2/3 · 66.7%").contains("범위: 서술형 제외").contains("예상문제 6회 6번 · 어휘")
        .contains("비슷함").contains("안 나옴 (범위 밖)").contains("&lt;b&gt;문맥 어휘&lt;/b&gt;");
    assertThat(html).doesNotContain("<b>").doesNotContain("가상 학원");
  }

  @Test
  @DisplayName("given 같은 시험·다른 시험 계획 when sameExam then 학교·연도·학년·학기·중간/기말이 모두 맞을 때만 같다")
  void sameExamMatchesAllKeys() {
    // given
    var heading = heading();

    // when & then
    assertThat(HitReportWikiSync.sameExam(JSON.readTree(plan("가상중", "기말", "i")).path("exam"), heading)).isTrue();
    assertThat(HitReportWikiSync.sameExam(JSON.readTree(plan("가상중", "중간고사", "i")).path("exam"), heading)).isFalse();
    assertThat(HitReportWikiSync.sameExam(JSON.readTree(plan("다른중", "기말고사", "i")).path("exam"), heading)).isFalse();
  }

  @Test
  @DisplayName("given 처음 확정 when sync then 분석 HTML과 자료함 기출 PDF를 서명해 올리고 둘 다 기록한다")
  void firstConfirmUploadsAnalysisAndPastExam() throws Exception {
    // given
    when(reports.printable(OWNER, 1L)).thenReturn(report());
    when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(1L), eq(HitReportWikiSync.PAST_EXAM_DONE))).thenReturn(0);
    when(jdbc.queryForList(anyString(), eq(String.class), eq(5L), anyString()))
        .thenReturn(List.of(plan("다른중", "기말고사", "other"), plan("가상중", "기말고사", "inbox-9")));
    when(inbox.file(OWNER, "inbox-9")).thenReturn(new InboxService.Download("기출시험지.pdf", "%PDF-1.7".getBytes(StandardCharsets.ISO_8859_1)));
    var analysis = created(41);
    var past = created(42);
    when(http.send(any(), any())).thenReturn(analysis, past);

    // when
    sync.sync(new HitReportConfirmed(1L, OWNER));

    // then
    var sent = ArgumentCaptor.forClass(HttpRequest.class);
    verify(http, times(2)).send(sent.capture(), any());
    String first = body(sent.getAllValues().get(0));
    String second = body(sent.getAllValues().get(1));
    assertThat(sent.getValue().uri().toString()).isEqualTo("http://wiki.invalid/api/exam-materials");
    assertThat(sent.getValue().headers().firstValue("X-BuildIt-User-Id")).contains("7");
    assertThat(first).contains("name=\"material_type\"\r\n\r\nEXAM_ANALYSIS", "name=\"grade\"\r\n\r\n1학년",
        "name=\"exam\"\r\n\r\n기말고사", "filename=\"hit-report-analysis.html\"");
    assertThat(second).contains("name=\"material_type\"\r\n\r\nPAST_EXAM", "filename=\"past-exam.pdf\"", "%PDF-1.7");
    verify(jdbc).update(anyString(), eq(1L), eq(7L), eq(HitReportWikiSync.ANALYSIS_DONE), eq("{\"wikiMaterialId\":41}"), any());
    verify(jdbc).update(anyString(), eq(1L), eq(7L), eq(HitReportWikiSync.PAST_EXAM_DONE), eq("{\"wikiMaterialId\":42}"), any());
  }

  @Test
  @DisplayName("given 기출을 이미 올린 리포트를 다시 확정 when sync then 분석만 새로 올린다")
  void reconfirmUploadsAnalysisOnly() throws Exception {
    // given
    when(reports.printable(OWNER, 1L)).thenReturn(report());
    when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(1L), eq(HitReportWikiSync.PAST_EXAM_DONE))).thenReturn(1);
    var analysis = created(43);
    when(http.send(any(), any())).thenReturn(analysis);

    // when
    sync.sync(new HitReportConfirmed(1L, OWNER));

    // then
    verify(http, times(1)).send(any(), any());
    verify(inbox, never()).file(any(), anyString());
  }

  @Test
  @DisplayName("given Wiki가 실패 when sync then 예외를 밖으로 내지 않고 기록도 남기지 않는다")
  void wikiFailureIsSwallowed() throws Exception {
    // given
    when(reports.printable(OWNER, 1L)).thenReturn(report());
    @SuppressWarnings("unchecked")
    HttpResponse<Object> failed = mock(HttpResponse.class);
    when(failed.statusCode()).thenReturn(500);
    when(http.send(any(), any())).thenReturn(failed);

    // when
    sync.sync(new HitReportConfirmed(1L, OWNER));

    // then
    verify(jdbc, never()).update(anyString(), any(), any(), any(), any(), any());
  }
}
