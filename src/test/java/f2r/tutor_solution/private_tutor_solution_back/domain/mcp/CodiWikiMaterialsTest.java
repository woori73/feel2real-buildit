package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiWikiMaterialsTest {
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final HttpClient http = mock(HttpClient.class);
  final Instant now = Instant.parse("2026-12-12T00:00:00Z");

  CodiWikiMaterials materials(Clock clock) {
    return new CodiWikiMaterials(new WikiIdentitySigner("unit-test-signing-secret-0123456789"), json,
        "http://wiki.invalid", clock, http);
  }

  static byte[] jpeg(int w, int h) throws Exception {
    var image = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var out = new ByteArrayOutputStream();
    javax.imageio.ImageIO.write(image, "jpeg", out);
    return out.toByteArray();
  }

  static byte[] png(int w, int h) throws Exception {
    var image = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var out = new ByteArrayOutputStream();
    javax.imageio.ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  tools.jackson.databind.node.ObjectNode args() {
    return json.createObjectNode().put("school", "가상고").put("grade", "고2").put("year", 2026)
        .put("semester", "1학기").put("exam", "기말").put("material_type", "past_exam").put("title", "기출 사진");
  }

  static byte[] body(HttpRequest request) throws Exception {
    var out = new ByteArrayOutputStream();
    var done = new java.util.concurrent.CompletableFuture<Void>();
    request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
      public void onSubscribe(Flow.Subscription s) { s.request(Long.MAX_VALUE); }
      public void onNext(ByteBuffer b) { byte[] a = new byte[b.remaining()]; b.get(a); out.writeBytes(a); }
      public void onError(Throwable t) { done.completeExceptionally(t); }
      public void onComplete() { done.complete(null); }
    });
    done.get();
    return out.toByteArray();
  }

  @Test
  void givenAttachedJpegAndPng_whenStaging_thenOnePdfPerPageAndSummaryShowsContextTypeAndCount() throws Exception {
    // given
    var materials = materials(Clock.fixed(now, ZoneOffset.UTC));
    // when
    var draft = materials.stage(owner, args(), List.of(jpeg(40, 60), png(30, 20)));
    // then
    assertThat(draft.summary()).isEqualTo("내신 Wiki 자료 올리기 · 가상고 · 고2 · 2026 1학기 기말 · 영어 · 기출 · 기출 사진 · 파일 2장");
    assertThat(draft.arguments().path("material_type").asText()).isEqualTo("PAST_EXAM");
    assertThat(draft.arguments().path("files").asInt()).isEqualTo(2);
    assertThat(draft.arguments().path("upload").asText()).isNotBlank();
    assertThat(materials.stagedCount()).isEqualTo(1);
    try (var pdf = org.apache.pdfbox.Loader.loadPDF(CodiWikiMaterials.pdf(List.of(jpeg(40, 60), png(30, 20))))) {
      assertThat(pdf.getNumberOfPages()).isEqualTo(2);
      assertThat(pdf.getPage(0).getMediaBox().getWidth()).isEqualTo(40f);
    }
  }

  @Test
  void givenMissingContextOrUnknownTypeOrNoAttachment_whenStaging_thenRejectedAndNothingKept() throws Exception {
    // given
    var materials = materials(Clock.fixed(now, ZoneOffset.UTC));
    var noSchool = args().put("school", " ");
    var badType = args().put("material_type", "STUDENT_WRONG_NOTE");
    var badYear = args().put("year", 1999);
    // when / then
    for (var bad : List.of(noSchool, badType, badYear))
      assertThatThrownBy(() -> materials.stage(owner, bad, List.of(jpeg(10, 10))))
          .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> materials.stage(owner, args(), List.of())).isInstanceOf(ResponseStatusException.class);
    assertThat(materials.stagedCount()).isZero();
    verifyNoInteractions(http);
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenStagedMaterial_whenOwnerApproves_thenSignedMultipartGoesToWikiOnceAndStagingIsCleared() throws Exception {
    // given
    var materials = materials(Clock.fixed(now, ZoneOffset.UTC));
    var draft = materials.stage(owner, args(), List.of(jpeg(20, 20)));
    HttpResponse<Object> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(201);
    when(response.body()).thenReturn("{\"id\":41}");
    when(http.send(any(), any())).thenReturn(response);

    // when
    var saved = materials.apply(owner, draft.arguments());

    // then
    var sent = ArgumentCaptor.forClass(HttpRequest.class);
    verify(http).send(sent.capture(), any());
    var request = sent.getValue();
    assertThat(request.uri().toString()).isEqualTo("http://wiki.invalid/api/exam-materials");
    assertThat(request.headers().firstValue("X-BuildIt-User-Id")).contains("7");
    assertThat(request.headers().firstValue("Content-Type").orElseThrow()).startsWith("multipart/form-data; boundary=");
    String text = new String(body(request), StandardCharsets.ISO_8859_1);
    assertThat(text).contains("name=\"core_type\"\r\n\r\nschool_print", "name=\"material_type\"\r\n\r\nPAST_EXAM",
        "filename=\"codi-material.pdf\"", "%PDF-");
    assertThat(new String(body(request), StandardCharsets.UTF_8)).contains("name=\"school\"\r\n\r\n가상고");
    assertThat(saved).containsEntry("saved", true).containsEntry("materialId", 41L);
    assertThat(materials.stagedCount()).isZero();
  }

  @Test
  void givenOtherOwnerOrExpiredStaging_whenApproving_thenNothingIsUploaded() throws Exception {
    // given
    var clock = mock(Clock.class);
    when(clock.instant()).thenReturn(now);
    var materials = materials(clock);
    var draft = materials.stage(owner, args(), List.of(jpeg(10, 10)));
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");

    // when / then: 다른 원장은 쓸 수 없다
    assertThatThrownBy(() -> materials.apply(stranger, draft.arguments()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    // when / then: 카드 유효 시간이 지나면 지운다
    when(clock.instant()).thenReturn(now.plus(CodiWikiMaterials.KEEP).plus(Duration.ofSeconds(1)));
    assertThatThrownBy(() -> materials.apply(owner, draft.arguments()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("다시 보내");
    assertThat(materials.stagedCount()).isZero();
    verifyNoInteractions(http);
  }

  @Test
  void givenAttachedExamPhotos_whenStagingHitReport_thenPastExamDraftWithHitPurposeAndSummary() throws Exception {
    // given
    var materials = materials(Clock.fixed(now, ZoneOffset.UTC));
    var args = json.createObjectNode().put("school", "가상중").put("grade", "1학년").put("year", 2026)
        .put("semester", "2학기").put("exam", "기말고사");

    // when
    var draft = materials.stageHitReport(owner, args, List.of(jpeg(20, 20), jpeg(20, 20)));

    // then
    assertThat(draft.arguments().path("purpose").asText()).isEqualTo(CodiWikiMaterials.HIT_TOOL);
    assertThat(draft.arguments().path("material_type").asText()).isEqualTo("PAST_EXAM");
    assertThat(draft.arguments().path("title").asText()).isEqualTo("기출 시험지");
    assertThat(draft.summary()).startsWith("적중률 리포트 맡기기 · 가상중 · 1학년 · 2026 2학기 기말고사 · 영어 · 기출 시험지 2장");
    assertThat(materials.stagedCount()).isEqualTo(1);
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenStagedHitReport_whenOwnerApproves_thenInboxQueuesJobWithPdfAndNothingGoesToWiki() throws Exception {
    // given
    var materials = materials(Clock.fixed(now, ZoneOffset.UTC));
    var inbox = mock(f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService.class);
    org.springframework.test.util.ReflectionTestUtils.setField(materials, "inbox", inbox);
    when(inbox.hitReport(any(), any(), any(), any())).thenReturn(java.util.Map.of("jobId", "job-1"));
    var draft = materials.stageHitReport(owner, json.createObjectNode().put("school", "가상중").put("grade", "1학년")
        .put("year", 2026).put("semester", "2학기").put("exam", "기말고사"), List.of(jpeg(20, 20)));

    // when
    var queued = materials.applyHitReport(owner, draft.arguments());

    // then
    var pdf = ArgumentCaptor.forClass(byte[].class);
    var exam = ArgumentCaptor.forClass(java.util.Map.class);
    verify(inbox).hitReport(eq(owner), pdf.capture(), eq("기출 시험지"), exam.capture());
    assertThat(new String(pdf.getValue(), 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
    assertThat(exam.getValue()).containsEntry("school", "가상중").containsEntry("year", 2026).containsEntry("subject", "영어");
    assertThat(queued).containsEntry("queued", true).containsEntry("jobId", "job-1");
    verifyNoInteractions(http);
    assertThat(materials.stagedCount()).isZero();
  }

  @Test
  void givenPlainWikiDraft_whenApplyingAsHitReport_thenRejected() throws Exception {
    // given
    var materials = materials(Clock.fixed(now, ZoneOffset.UTC));
    org.springframework.test.util.ReflectionTestUtils.setField(materials, "inbox",
        mock(f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService.class));
    var draft = materials.stage(owner, args(), List.of(jpeg(20, 20)));

    // when & then
    assertThatThrownBy(() -> materials.applyHitReport(owner, draft.arguments())).isInstanceOf(ResponseStatusException.class);
    assertThat(materials.stagedCount()).isEqualTo(1);
  }
}
