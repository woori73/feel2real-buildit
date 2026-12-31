package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryCrossReview;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikianalysis.service.WikiAnalysisMaterialService;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikioriginal.service.WikiExamOriginalService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.CsatBankWiki;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioAiService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** begin_csat_bank_upload 표 → /mcp/csat-bank/items·audio. 가짜 문항·가짜 mp3만 사용한다. */
class McpCsatBankUploadTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final AuthenticatedPrincipal MODU = new AuthenticatedPrincipal(4L, "modu", "TUTOR");
  private static final McpOAuth.Identity CLAUDE =
      new McpOAuth.Identity("grant-1", MODU, Set.of("studio:read", "studio:propose"));
  private static final McpOAuth.Identity ADMIN =
      new McpOAuth.Identity("grant-1", new AuthenticatedPrincipal(1L, "admin", "ADMIN"), Set.of("studio:read", "studio:propose"));
  private static final McpOAuth.Identity READ_ONLY =
      new McpOAuth.Identity("grant-2", MODU, Set.of("studio:read"));

  private final McpOAuth oauth = mock(McpOAuth.class);
  private final CsatBankWiki wiki = mock(CsatBankWiki.class);
  private final McpCsatBankTickets tickets = new McpCsatBankTickets();

  @AfterEach
  void clearRequest() {
    RequestContextHolder.resetRequestAttributes();
  }

  @SuppressWarnings("unchecked")
  private McpGateway gateway() {
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest("POST", "/mcp")));
    when(oauth.scopeAllowed(anyString())).thenReturn(true);
    when(oauth.clientName(anyString())).thenReturn("Claude");
    when(oauth.base()).thenReturn("https://feel2real.co.kr");
    var gateway = new McpGateway(null, oauth, null, null, JSON, mock(StudioAiService.class), mock(McpRateLimit.class));
    ObjectProvider<McpCsatBankTickets> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(tickets);
    ReflectionTestUtils.setField(gateway, "csatBankTickets", provider);
    return gateway;
  }

  private final WikiExamOriginalService originals = mock(WikiExamOriginalService.class);

  private final WikiAnalysisMaterialService materials = mock(WikiAnalysisMaterialService.class);

  private final FactoryCrossReview crossReview = mock(FactoryCrossReview.class);

  private final f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyPassages passages =
      mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyPassages.class);

  private final f2r.tutor_solution.private_tutor_solution_back.domain.points.QuestionPicks picks =
      mock(f2r.tutor_solution.private_tutor_solution_back.domain.points.QuestionPicks.class);
  private final f2r.tutor_solution.private_tutor_solution_back.domain.study.StudyClips clips =
      mock(f2r.tutor_solution.private_tutor_solution_back.domain.study.StudyClips.class);

  private McpCsatBankUploadController controller() {
    return new McpCsatBankUploadController(oauth, mock(McpRateLimit.class), tickets, wiki, originals, materials, crossReview, passages, clips, picks);
  }

  private static MockHttpServletRequest request(String path, String ticket, String contentType, byte[] body) {
    var req = new MockHttpServletRequest("POST", path);
    if (ticket != null) req.addHeader(McpCsatBankUploadController.TICKET_HEADER, ticket);
    req.setContentType(contentType);
    req.setContent(body);
    return req;
  }

  @SuppressWarnings("unchecked")
  private String begin() throws Exception {
    var out = (Map<String, Object>) gateway().execute(CLAUDE, "begin_csat_bank_upload", JSON.readTree("{}"));
    assertEquals("upload_ready", out.get("status"));
    assertEquals("https://feel2real.co.kr/mcp/csat-bank/items", out.get("items_url"));
    return (String) out.get("ticket");
  }

  @Test
  void givenToolSets_whenChecked_thenBankUploadNeedsProposeConsent() {
    // given / when / then: studio:propose 동의 도구 묶음에 들어 있다
    assertTrue(McpGateway.PROPOSE_TOOLS.contains("begin_csat_bank_upload"));
    assertTrue(McpGateway.STUDIO_TOOLS.contains("begin_csat_bank_upload"));
  }

  @Test
  void givenReadOnlyConsent_whenBegin_thenForbidden() {
    // given: 읽기 동의만 있는 연결
    // when / then: 표를 받지 못한다
    var e = assertThrows(ResponseStatusException.class,
        () -> gateway().execute(READ_ONLY, "begin_csat_bank_upload", JSON.readTree("{}")));
    assertEquals(403, e.getStatusCode().value());
  }

  @Test
  void givenTicket_whenItemsTwice_thenBothForwardedAsCaller() throws Exception {
    // given: 표 하나와 문항 묶음
    String ticket = begin();
    byte[] json = "{\"items\":[{\"bank_key\":\"k1\"}]}".getBytes();
    when(wiki.items(any(), any())).thenReturn(ResponseEntity.ok("{\"created\":1}".getBytes()));
    // when: 같은 표로 두 번 보낸다
    var first = controller().items(request("/mcp/csat-bank/items", ticket, "application/json", json));
    var second = controller().items(request("/mcp/csat-bank/items", ticket, "application/json", json));
    // then: 둘 다 표를 받은 사람 신원으로 Wiki에 전달된다
    assertEquals(200, first.getStatusCode().value());
    assertEquals(200, second.getStatusCode().value());
    verify(wiki, times(2)).items(eq(json), eq(MODU));
  }

  @Test
  void givenTicket_whenVariants_thenForwardedAsCaller() throws Exception {
    // given: 표 하나와 변형·해설 묶음
    String ticket = begin();
    byte[] json = "{\"items\":[{\"bank_key\":\"k1\",\"variant\":{\"answer\":\"②\"}}]}".getBytes();
    when(wiki.variants(any(), any())).thenReturn(ResponseEntity.ok("{\"saved\":1,\"missing\":[]}".getBytes()));
    // when: 변형 경로로 보낸다
    var out = controller().variants(request("/mcp/csat-bank/variants", ticket, "application/json", json));
    // then: 표를 받은 사람 신원으로 Wiki 변형 경로에 그대로 전달된다
    assertEquals(200, out.getStatusCode().value());
    verify(wiki).variants(eq(json), eq(MODU));
  }

  @Test
  void givenTicket_whenRawMp3Audio_thenForwardedWithQueryKey() throws Exception {
    // given
    String ticket = begin();
    byte[] body = {9, 8, 7};
    when(wiki.audio(anyString(), anyString(), any(), any())).thenReturn(ResponseEntity.ok("{}".getBytes()));
    var req = request("/mcp/csat-bank/audio", ticket, "audio/mpeg", body);
    req.setQueryString("bank_key=" + java.net.URLEncoder.encode("서바이벌 12쪽 1번", java.nio.charset.StandardCharsets.UTF_8));
    // when
    controller().audio(req);
    // then: 쿼리의 key와 mp3 원본이 그대로 전달된다
    verify(wiki).audio("서바이벌 12쪽 1번", "audio/mpeg", body, MODU);
  }

  @Test
  void givenTicket_whenExamMaterial_thenForwardedAsCaller() throws Exception {
    // given: 표 하나와 기출 PDF
    String ticket = begin();
    byte[] pdf = "%PDF-fake".getBytes();
    when(wiki.examMaterial(any(), any(), any())).thenReturn(ResponseEntity.status(201).body("{\"id\":1}".getBytes()));
    // when
    var out = controller().examMaterial(
        request("/mcp/csat-bank/exam-materials", ticket, "application/octet-stream", pdf),
        "PAST_EXAM", "가상고", "3학년", 2026, "1학기", "중간고사", "영어", "기출", "exam.pdf");
    // then: 시험 Context와 원본이 표를 받은 사람 신원으로 전달된다
    assertEquals(201, out.getStatusCode().value());
    verify(wiki).examMaterial(
        new CsatBankWiki.ExamMaterial("PAST_EXAM", "가상고", "3학년", 2026, "1학기", "중간고사", "영어", "기출", "exam.pdf"),
        pdf, MODU);
  }

  @Test
  void givenAdminTicket_whenRemoveExamMaterial_thenForwardedWithTitle() throws Exception {
    // given
    String ticket = tickets.issue(ADMIN);
    when(wiki.removeExamMaterial(anyLong(), any(), any())).thenReturn(ResponseEntity.noContent().build());
    // when
    var out = controller().removeExamMaterial(request("/mcp/csat-bank/exam-materials/7/remove", ticket, null, new byte[0]), 7L, "옛 해설서");
    // then
    assertEquals(204, out.getStatusCode().value());
    verify(wiki).removeExamMaterial(7L, "옛 해설서", ADMIN.principal());
  }

  @Test
  void givenTutorTicket_whenRemoveExamMaterial_thenForbidden() {
    // given: 관리자가 아닌 연결의 표
    String ticket = tickets.issue(CLAUDE);
    // when / then
    var e = assertThrows(ResponseStatusException.class, () -> controller().removeExamMaterial(
        request("/mcp/csat-bank/exam-materials/7/remove", ticket, null, new byte[0]), 7L, "옛 해설서"));
    assertEquals(403, e.getStatusCode().value());
    verifyNoInteractions(wiki);
  }

  @Test
  void givenAdminTicket_whenExamOriginal_thenRegisteredWithSubject() throws Exception {
    // given: 관리자 연결의 표와 문제지 PDF
    String ticket = tickets.issue(ADMIN);
    byte[] pdf = "%PDF-fake".getBytes();
    // when
    var out = controller().examOriginal(request("/mcp/csat-bank/exam-originals", ticket, "application/octet-stream", pdf),
        "2026 고1 3월 수학 문제지", 1, "QUESTION", "MATH", 2026, 3, "2026-1-3-math.pdf");
    // then: 관리자 화면의 등록과 같은 서비스로 과목까지 넘어간다
    assertEquals(200, out.getStatusCode().value());
    verify(originals).create(eq("2026 고1 3월 수학 문제지"), eq(1), isNull(), eq("QUESTION"), eq(true),
        argThat(file -> "2026-1-3-math.pdf".equals(file.getOriginalFilename()) && file.getSize() == pdf.length
            && "application/pdf".equals(file.getContentType())),
        eq(2026), eq(3), eq("MATH"));
  }

  @Test
  void givenTutorTicket_whenExamOriginal_thenForbidden() {
    // given: 관리자가 아닌 연결의 표
    String ticket = tickets.issue(CLAUDE);
    // when / then
    var e = assertThrows(ResponseStatusException.class, () -> controller().examOriginal(
        request("/mcp/csat-bank/exam-originals", ticket, "application/octet-stream", new byte[] {1}),
        "t", 1, "QUESTION", "MATH", 2026, 3, "a.pdf"));
    assertEquals(403, e.getStatusCode().value());
    verifyNoInteractions(originals);
  }

  @Test
  void givenAdminTicket_whenReadWikiMaterial_thenOriginalBytes() {
    // given: 관리자 연결의 표와 위키에 있는 HTML 워크북
    String ticket = tickets.issue(ADMIN);
    byte[] html = "<html>workbook</html>".getBytes();
    when(materials.getPublicDownload(80L))
        .thenReturn(new WikiAnalysisMaterialService.DownloadFile(html, "workbook.html", "text/html"));
    // when
    var out = controller().wikiMaterial(request("/mcp/csat-bank/wiki-materials/80", ticket, null, new byte[0]), 80L);
    // then: 화면으로 열리지 않는 형태로 원본 bytes 그대로 온다
    assertEquals(200, out.getStatusCode().value());
    assertArrayEquals(html, out.getBody());
    assertEquals("application/octet-stream", String.valueOf(out.getHeaders().getContentType()));
    assertEquals("attachment", out.getHeaders().getFirst("Content-Disposition"));
  }

  @Test
  void givenAdminTicket_whenSaveWikiMaterial_thenHidden() throws Exception {
    // given
    String ticket = tickets.issue(ADMIN);
    byte[] pdf = "%PDF-fake".getBytes();
    // when
    var out = controller().saveWikiMaterial(request("/mcp/csat-bank/wiki-materials", ticket, "application/octet-stream", pdf),
        "2026 고1 3월 워크북", "설명", 1, 2026, "1학기", "3월 전국연합학력평가", "영어", "g1-03.pdf");
    // then: 숨김(visible=false)으로 등록된다
    assertEquals(200, out.getStatusCode().value());
    verify(materials).create(eq("2026 고1 3월 워크북"), eq("설명"), isNull(), eq(1), eq(2026), eq("1학기"),
        eq("3월 전국연합학력평가"), eq("영어"), eq(false),
        argThat(file -> "g1-03.pdf".equals(file.getOriginalFilename()) && file.getSize() == pdf.length));
  }

  @Test
  void givenTutorOrWrongTicket_whenWikiMaterial_thenRejected() {
    // given: 관리자가 아닌 표와 틀린 표
    String tutor = tickets.issue(CLAUDE);
    // when
    var forbidden = assertThrows(ResponseStatusException.class, () -> controller().wikiMaterial(
        request("/mcp/csat-bank/wiki-materials/80", tutor, null, new byte[0]), 80L));
    var unauthorized = assertThrows(ResponseStatusException.class, () -> controller().wikiMaterial(
        request("/mcp/csat-bank/wiki-materials/80", "wrong", null, new byte[0]), 80L));
    // then
    assertEquals(403, forbidden.getStatusCode().value());
    assertEquals(401, unauthorized.getStatusCode().value());
    verifyNoInteractions(materials);
  }

  @Test
  void givenWrongTicket_whenExamMaterial_thenUnauthorizedAndWikiNotCalled() {
    // given / when / then
    var e = assertThrows(ResponseStatusException.class, () -> controller().examMaterial(
        request("/mcp/csat-bank/exam-materials", "wrong", "application/octet-stream", new byte[] {1}),
        "PAST_EXAM", "가상고", "3학년", 2026, "1학기", "중간고사", "영어", "", "exam.pdf"));
    assertEquals(401, e.getStatusCode().value());
    verifyNoInteractions(wiki);
  }

  @Test
  void givenNoOrWrongTicket_whenItems_thenUnauthorizedAndWikiNotCalled() throws Exception {
    // given / when / then
    for (String bad : new String[] {null, "wrong"}) {
      var e = assertThrows(ResponseStatusException.class,
          () -> controller().items(request("/mcp/csat-bank/items", bad, "application/json", "{}".getBytes())));
      assertEquals(401, e.getStatusCode().value());
    }
    verifyNoInteractions(wiki);
  }

  @Test
  void givenEmptyBody_whenItems_thenTooLarge413() {
    // given
    String ticket = tickets.issue(CLAUDE);
    // when / then: 빈 본문은 거부
    var e = assertThrows(ResponseStatusException.class,
        () -> controller().items(request("/mcp/csat-bank/items", ticket, "application/json", new byte[0])));
    assertEquals(413, e.getStatusCode().value());
  }

  @Test
  void givenExpiredTicket_whenCheck_thenNull() {
    // given: 30분이 지난 시계
    var start = Instant.parse("2026-12-19T00:00:00Z");
    var now = new Instant[] {start};
    var clock = mock(Clock.class);
    when(clock.instant()).thenAnswer(i -> now[0]);
    var t = new McpCsatBankTickets(clock);
    String ticket = t.issue(CLAUDE);
    now[0] = start.plusSeconds(31 * 60);
    // when / then
    assertNull(t.check(ticket));
    assertEquals(0, t.size());
  }

  @Test
  void givenTwoLiveTickets_whenIssueThird_thenTooMany() {
    // given: 같은 연결에 표 두 개
    var t = new McpCsatBankTickets(Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), ZoneOffset.UTC));
    t.issue(CLAUDE);
    t.issue(CLAUDE);
    // when / then
    var e = assertThrows(ResponseStatusException.class, () -> t.issue(CLAUDE));
    assertEquals(429, e.getStatusCode().value());
  }

  @Test
  void givenAdminTicket_whenCrossReview_thenFindingsReturned() throws Exception {
    // given: 관리자 표와 한글이 든 긴 글
    String ticket = tickets.issue(ADMIN);
    String text = "1번 정답 ② ".repeat(3000);
    when(crossReview.review("고1 3월", text)).thenReturn("이상 없음");
    // when
    var out = controller().crossReview(
        request("/mcp/csat-bank/cross-review", ticket, "text/plain", text.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "고1 3월");
    // then: 글이 그대로 전달되고 지적을 돌려준다
    assertEquals(Map.of("findings", "이상 없음"), out.getBody());
  }

  @Test
  void givenTutorTicket_whenCrossReview_thenForbidden() {
    // given: 관리자가 아닌 연결의 표
    String ticket = tickets.issue(CLAUDE);
    // when / then
    var e = assertThrows(ResponseStatusException.class,
        () -> controller().crossReview(request("/mcp/csat-bank/cross-review", ticket, "text/plain", new byte[] {65}), "t"));
    assertEquals(403, e.getStatusCode().value());
    verifyNoInteractions(crossReview);
  }

  @Test
  void givenReviewUnavailable_whenCrossReview_then503() {
    // given: 교차 검토 연결이 없음
    String ticket = tickets.issue(ADMIN);
    when(crossReview.review(any(), any())).thenThrow(new IllegalStateException("연결 없음"));
    // when / then
    var e = assertThrows(ResponseStatusException.class,
        () -> controller().crossReview(request("/mcp/csat-bank/cross-review", ticket, "text/plain", new byte[] {65}), "t"));
    assertEquals(503, e.getStatusCode().value());
  }

  @Test
  void givenPassages_whenUploaded_thenOnlyAdminConnectionSaves() throws Exception {
    // given
    byte[] body = "[]".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    when(passages.save(any())).thenReturn(3).thenThrow(new IllegalArgumentException("missing_no"));
    String admin = tickets.issue(ADMIN);
    // when / then
    assertEquals(Map.of("saved", 3), controller().passages(request("/mcp/csat-bank/passages", admin, "application/json", body)).getBody());
    var bad = assertThrows(ResponseStatusException.class,
        () -> controller().passages(request("/mcp/csat-bank/passages", admin, "application/json", body)));
    assertEquals(400, bad.getStatusCode().value());
    var denied = assertThrows(ResponseStatusException.class,
        () -> controller().passages(request("/mcp/csat-bank/passages", tickets.issue(CLAUDE), "application/json", body)));
    assertEquals(403, denied.getStatusCode().value());
    verify(passages, times(2)).save(any());
  }

  @Test
  void givenToolArguments_whenMaxLength_thenCrossReviewTextIsLong() {
    // given / when / then: 교차 검토 글만 20만 자, 나머지 글 인자는 그대로 8천 자
    assertEquals(200_000, McpGateway.maxArgumentLength("f2r_pc_task_cross_review", "text"));
    assertEquals(8000, McpGateway.maxArgumentLength("f2r_pc_task_cross_review", "jobId"));
    assertEquals(8000, McpGateway.maxArgumentLength("f2r_pc_task_review", "text"));
  }

  @Test
  void givenAdminAndTutorTickets_whenUploadClip_thenOnlyAdminIsSaved() throws Exception {
    // given
    byte[] video = {0, 0, 0, 24, 'f', 't', 'y', 'p'};
    String path = "/mcp/csat-bank/clips/a.mp4";
    // when
    controller().clip(request(path, tickets.issue(ADMIN), "video/mp4", video), "a.mp4");
    var refused = assertThrows(ResponseStatusException.class,
        () -> controller().clip(request(path, tickets.issue(CLAUDE), "video/mp4", video), "b.mp4"));
    // then
    verify(clips).save("a.mp4", video);
    assertEquals(403, refused.getStatusCode().value());
    verify(clips, never()).save(eq("b.mp4"), any());
  }

  @Test
  void givenAdminAndTutorTickets_whenUploadPicks_thenOnlyAdminIsSaved() throws Exception {
    // given
    byte[] pdf = "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    var keys = java.util.List.of("1-ORDER");
    String path = "/mcp/csat-bank/picks";
    String ofAdmin = tickets.issue(ADMIN);
    String ofTutor = tickets.issue(CLAUDE);
    // when
    controller().picks(request(path, ofAdmin, "application/pdf", pdf), 12, "견본 교재", 1, 100, keys);
    controller().showPicks(request(path, ofAdmin, "application/pdf", pdf), 7L, true);
    var refused = assertThrows(ResponseStatusException.class,
        () -> controller().picks(request(path, ofTutor, "application/pdf", pdf), 12, "견본 교재", 2, 100, keys));
    var hidden = assertThrows(ResponseStatusException.class,
        () -> controller().showPicks(request(path, ofTutor, "application/pdf", pdf), 7L, false));
    // then
    verify(picks).save(1L, 12, "견본 교재", 1, 100, keys, pdf);
    verify(picks).show(7L, true);
    assertEquals(403, refused.getStatusCode().value());
    assertEquals(403, hidden.getStatusCode().value());
  }
}
