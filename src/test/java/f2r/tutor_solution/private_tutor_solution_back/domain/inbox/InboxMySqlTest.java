package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "app.jwt.secret=12345678901234567890123456789012",
      "app.codi-inbox.mail-domain=inbox.example.test",
      "app.file.storage-type=local"
    })
@AutoConfigureMockMvc
@Transactional
class InboxMySqlTest {
  @TempDir static Path folder;

  @DynamicPropertySource
  static void storage(DynamicPropertyRegistry props) {
    props.add("app.file.upload-dir", folder::toString);
  }

  @Autowired InboxService inbox;
  @Autowired InboxMail mail;
  @Autowired UserRepository users;
  @Autowired MockMvc mvc;
  @Autowired JwtTokenProvider jwt;
  @MockitoBean CodiAppAccess access;
  @MockitoBean f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordPcTaskService tasks;
  AuthenticatedPrincipal a, b, student;

  AuthenticatedPrincipal user(Role role) {
    var login = "inbox" + UUID.randomUUID().toString().substring(0, 12);
    var u =
        users.saveAndFlush(
            User.builder().loginId(login).password("encoded").name("테스트").role(role).build());
    return new AuthenticatedPrincipal(u.getUserId(), login, role.name());
  }

  @BeforeEach
  void accounts() {
    a = user(Role.TUTOR);
    b = user(Role.TUTOR);
    student = user(Role.STUDENT);
    when(access.requireAcademy(any()))
        .thenAnswer(
            inv ->
                ((AuthenticatedPrincipal) inv.getArgument(0)).userId().equals(a.userId())
                    ? 12L
                    : 24L);
  }

  byte[] message(String filename) {
    return ("Subject: Practice material\r\n"
            + "MIME-Version: 1.0\r\n"
            + "Content-Type: multipart/mixed; boundary=boundary\r\n\r\n"
            + "--boundary\r\n"
            + "Content-Type: text/plain\r\n\r\n"
            + "Keep as note\r\n"
            + "--boundary\r\n"
            + "Content-Type: application/octet-stream\r\n"
            + "Content-Disposition: attachment; filename=\""
            + filename
            + "\"\r\n\r\n%PDF-1.7\r\n%%EOF\r\n--boundary--\r\n")
        .getBytes(StandardCharsets.US_ASCII);
  }

  Cookie auth(AuthenticatedPrincipal p) {
    return new Cookie("ACCESS_TOKEN", jwt.issue(p.userId(), p.loginId(), p.role()));
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenExamPdfFromCodi_whenHitReport_thenPastExamKeptAndHitReportJobQueuedForThatFile() throws Exception {
    // given
    when(tasks.request(any(), eq("INBOX"), eq("코디"), any())).thenReturn(java.util.Map.of("jobId", "job-hit-1"));
    var exam = new java.util.LinkedHashMap<String, Object>(java.util.Map.of(
        "school", "가상중", "grade", "1학년", "semester", "2학기", "exam", "기말고사", "subject", "영어"));
    exam.put("year", 2026);

    // when
    var job = inbox.hitReport(a, "%PDF-1.7".getBytes(StandardCharsets.ISO_8859_1), "기출 시험지", exam);

    // then
    var principal = org.mockito.ArgumentCaptor.forClass(AuthenticatedPrincipal.class);
    var args = org.mockito.ArgumentCaptor.forClass(tools.jackson.databind.JsonNode.class);
    verify(tasks).request(principal.capture(), eq("INBOX"), eq("코디"), args.capture());
    assertThat(job).containsEntry("jobId", "job-hit-1");
    assertThat(principal.getValue().codiAcademyId()).isEqualTo(12L);
    var sent = args.getValue();
    assertThat(sent.path("type").asText()).isEqualTo("HIT_REPORT");
    assertThat(sent.path("school").asText()).isEqualTo("가상중");
    assertThat(sent.path("year").asInt()).isEqualTo(2026);
    assertThat(sent.path("instructions").asText()).isEqualTo("과목: 영어");
    String inboxId = sent.path("inboxId").asText();
    assertThat(sent.path("requestId").asText()).isEqualTo("hitreport-" + inboxId);
    assertThat(sent.path("pastExamRef").asText()).startsWith("/mcp/inbox/files/" + inboxId);
    assertThat(new String(inbox.file(a, inboxId).bytes(), StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-1.7");
    assertThatThrownBy(() -> inbox.file(b, inboxId))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  void givenRotatedAddress_whenOldRecipientReceives_thenDenied() {
    String first = mail.address(a, false);
    assertThat(mail.address(a, false)).isEqualTo(first);
    assertThat(mail.address(a, true)).isNotEqualTo(first);
    assertThatThrownBy(() -> mail.receive(first, "old", message("scope.pdf")))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    assertThat(inbox.cards(a, 0)).isEmpty();
  }

  @Test
  void givenMailForFirstAcademy_whenDeliveredTwice_thenOnlyItsInboxHasOnePendingItem()
      throws Exception {
    var address = mail.address(a, false);
    mail.receive(address, "msg", message("scope.pdf"));
    mail.receive(address, "msg", message("scope.pdf"));
    assertThat(inbox.cards(b, 0)).isEmpty();
    var card = inbox.cards(a, 0).getFirst();
    assertThat(inbox.cards(a, 0)).hasSize(1);
    assertThat(card.state()).isEqualTo("PENDING");
    assertThat(card.note()).isEqualTo("Keep as note");
    mvc.perform(get("/codi/inbox/" + card.id() + "/file").cookie(auth(b)))
        .andExpect(status().isForbidden());
    inbox.act(a, card.id(), "discard", "", "", 0, "");
    assertThat(inbox.cards(a, 0).getFirst().state()).isEqualTo("DISCARDED");
  }

  @Test
  void givenUnsupportedAttachment_whenDelivered_thenRejectEntireMessage() {
    var address = mail.address(a, false);
    assertThatThrownBy(() -> mail.receive(address, "bad", message("run.exe")))
        .hasMessageContaining("400");
    assertThat(inbox.cards(a, 0)).isEmpty();
  }

  @Test
  void givenStudent_whenUploadingOrReading_thenOnlyOwnScopeAndOtherAreAllowed() throws Exception {
    var own = inbox.owner(student);
    assertThatThrownBy(() -> InboxService.validate(own, "GRADING_PHOTO", "사진", "", "a.png"))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    assertThatThrownBy(() -> InboxService.validate(own, "PAST_EXAM", "시험", "", "a.pdf"))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    InboxService.validate(own, "OTHER", "연습", "", "a.pdf");
    var item =
        inbox.receive(
            own,
            "SCOPE",
            "범위",
            "",
            "AI",
            "scope.pdf",
            new ByteArrayInputStream("%PDF-1.7".getBytes()));
    var other = user(Role.STUDENT);
    assertThat(inbox.statuses(inbox.owner(other), 0)).isEmpty();
    assertThatThrownBy(() -> inbox.file(other, item.id()))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  void givenPendingMaterial_whenOwnerOpensPages_thenRenderActionsAndSetup() throws Exception {
    inbox.receive(
        inbox.owner(a),
        "SCOPE",
        "중간고사 시험 범위",
        "2단원 연습 자료",
        "연습 AI",
        "시험범위.pdf",
        new ByteArrayInputStream("%PDF-1.7".getBytes()));
    // Synthetic exercise used solely to verify the real grading preview and button.
    var paper =
        new java.awt.image.BufferedImage(550, 130, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var g = paper.createGraphics();
    g.setColor(java.awt.Color.WHITE);
    g.fillRect(0, 0, 550, 130);
    g.setColor(java.awt.Color.DARK_GRAY);
    g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 32));
    g.drawString("01.   3 x (4 + 2) = 18", 30, 75);
    g.dispose();
    var bytes = new ByteArrayOutputStream();
    javax.imageio.ImageIO.write(paper, "png", bytes);
    var photo =
        inbox.receive(
            inbox.owner(a),
            "GRADING_PHOTO",
            "연습 문제 풀이",
            "",
            "연습 AI",
            "풀이.png",
            new ByteArrayInputStream(bytes.toByteArray()));
    var captureDir = System.getenv("INBOX_CAPTURE_DIR");
    if (captureDir != null)
      Files.write(Path.of(captureDir, "photo.png"), inbox.file(a, photo.id()).bytes());
    for (String page : new String[] {"inbox", "connect"}) {
      var html =
          mvc.perform(
                  get(page.equals("inbox") ? "/codi/inbox" : "/codi/inbox/connect").cookie(auth(a)))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString(StandardCharsets.UTF_8);
      assertThat(html).contains(page.equals("inbox") ? "문제제작에 쓰기" : "메일로 보내기");
      String capture = System.getenv("INBOX_CAPTURE_DIR");
      if (capture != null) Files.writeString(Path.of(capture, page + ".html"), html);
    }
  }
}
