package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.charset.StandardCharsets;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CodiWorkAgentControllerTest {
  @Test void givenStreamRequest_whenModelFailsBeforeFirstText_thenReturnUsualJsonError() throws Exception {
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    when(agent.send(any(), anyLong(), any(), isNull(), any()))
        .thenThrow(new CodiMessages.ModelFailure("provider_connection", false));
    MockMvcBuilders.standaloneSetup(controller).build()
        .perform(post("/api/dashboard/codi-agent/conversation?stream").header("Origin","https://codi.example")
            .contentType("application/json").content("{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"질문\"}"))
        .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("provider_connection"));
  }

  @Test void givenHideFromOtherSite_whenPosted_thenRejectedBeforeSaving() throws Exception {
    // given
    var alerts = mock(CodiProactiveAlerts.class);
    var controller = new CodiWorkAgentController(mock(CodiAgentConversation.class), mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    ReflectionTestUtils.setField(controller, "proactiveAlerts", alerts);
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    // when / then
    mvc.perform(post("/api/dashboard/codi-agent/alerts/hide").header("Origin", "https://evil.example")
            .contentType("application/json").content("{\"key\":\"GRADING\",\"scope\":\"TODAY\"}"))
        .andExpect(status().isForbidden());
    verifyNoInteractions(alerts);
  }

  @Test void givenUnknownHideScope_whenPosted_thenBadRequest() throws Exception {
    // given
    var alerts = mock(CodiProactiveAlerts.class);
    doThrow(new IllegalArgumentException("숨기는 방식을 확인해 주세요.")).when(alerts).hide(any(), any(), any());
    var controller = new CodiWorkAgentController(mock(CodiAgentConversation.class), mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    ReflectionTestUtils.setField(controller, "proactiveAlerts", alerts);
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    // when / then
    mvc.perform(post("/api/dashboard/codi-agent/alerts/hide").header("Origin", "https://codi.example")
            .contentType("application/json").content("{\"key\":\"GRADING\",\"scope\":\"FOREVER\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test void givenPhoneInMultipartChat_whenSubmitted_thenReturnOnlyGuidanceBeforeImageProcessing() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var images = mock(ImageSanitizer.class);
    var controller = new CodiWorkAgentController(agent, images, academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new CodiChatPrivacy()).build();
    var body = new MockMultipartFile("request", "request.json", "application/json",
        "{\"message\":\"010.0000.1234\"}".getBytes(StandardCharsets.UTF_8));
    // when / then
    mvc.perform(multipart("/api/dashboard/codi-agent/conversation").file(body)
        .file(new MockMultipartFile("photos", "test.jpg", "image/jpeg", new byte[]{1}))
        .header("Origin","https://codi.example"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(CodiChatPrivacy.NOTICE))
        .andExpect(jsonPath("$.length()").value(1));
    verifyNoInteractions(images, agent);
  }

  @Test void givenForeignInboxFile_whenAttachingReference_thenAccessIsCheckedBeforeImageDecode() throws Exception {
    var agent = mock(CodiAgentConversation.class);
    var images = mock(ImageSanitizer.class);
    var inbox = mock(f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService.class);
    var controller = new CodiWorkAgentController(agent, images, academyAccess());
    ReflectionTestUtils.setField(controller, "inbox", inbox);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var foreignItem = UUID.randomUUID();
    var principal = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var http = new org.springframework.mock.web.MockHttpServletRequest();
    http.addHeader("Origin","https://codi.example");
    var response = new org.springframework.mock.web.MockHttpServletResponse();
    var request = new CodiWorkAgent.Request(UUID.randomUUID(), null, "시험 첨부", null, null, false, List.of(foreignItem));
    var file = new MockMultipartFile("photos", "fixture.jpg", "image/jpeg", new byte[]{1});
    doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN))
        .when(inbox).requireGradingReference(principal,foreignItem.toString());

    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.grade(principal, request, List.of(file), http, response))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
        .hasMessageContaining("403");
    verify(inbox).requireGradingReference(principal,foreignItem.toString());
    verifyNoInteractions(images, agent);
  }

  @Test void givenOwnerDefaultAcademy_whenLoadingSession_thenReturnServerNameAndForbidUnlistedAcademy() {
    // given
    var access = mock(CodiAppAccess.class);
    var academies = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository.class);
    var academy = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy.class);
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "ADMIN");
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkResumeController(access, academies, agent);
    var response = new org.springframework.mock.web.MockHttpServletResponse();
    when(access.requireWorkspace(owner)).thenReturn(12L).thenThrow(new CodiAppAccess.NotReady());
    when(academies.findById(12L)).thenReturn(java.util.Optional.of(academy));
    when(academy.getName()).thenReturn("원장님의 학원");
    // when / then
    var session = controller.session(owner, null, response);
    org.assertj.core.api.Assertions.assertThat(session.academyName()).isEqualTo("원장님의 학원");
    org.assertj.core.api.Assertions.assertThat(session.agentEngine()).isTrue();
    org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.session(owner, null, response)).isInstanceOf(CodiAppAccess.NotReady.class);
    verify(agent).resume(owner, 12, null);
  }

  @Test void givenApprovedOrigin_whenPost_thenNoStoreAndForeignOriginNeverReachesAgent() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class); var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller,"origins",List.of("https://codi.example"));
    when(agent.send(any(), anyLong(), any(), isNull(), any())).thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(),"승인 전",List.of(),null));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    String body = "{\"requestId\":\""+UUID.randomUUID()+"\",\"message\":\"민수 결석\"}";
    // when / then
    mvc.perform(post("/api/dashboard/codi-agent/conversation").header("Origin","https://other.example")
        .contentType("application/json").content(body)).andExpect(status().isForbidden());
    verifyNoInteractions(agent);
    mvc.perform(post("/api/dashboard/codi-agent/conversation").header("Origin","https://codi.example")
        .contentType("application/json").content(body)).andExpect(status().isOk())
        .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.message").value("승인 전"));
  }

  @Test void givenPhotoUpload_whenRedactionIsNotConfirmed_thenNoPhotoDecodeOrAgentWork() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var images = mock(ImageSanitizer.class);
    var controller = new CodiWorkAgentController(agent, images, academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    var body = new MockMultipartFile("request", "request.json", "application/json",
        ("{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"민수 채점\"}").getBytes(StandardCharsets.UTF_8));
    var photo = new MockMultipartFile("photos", "photo.jpg", "image/jpeg", new byte[]{1});

    // when / then
    mvc.perform(multipart("/api/dashboard/codi-agent/conversation").file(body).file(photo)
        .header("Origin", "https://codi.example"))
        .andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store"));
    verifyNoMoreInteractions(agent);
    verifyNoInteractions(images);
  }

  @Test void givenClientSuppliedAcademy_whenSubmitting_thenOnlyTheServerSelectedAcademyReachesAgent() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(any())).thenReturn(12L);
    when(agent.send(any(), eq(12L), any(), isNull(), any()))
        .thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(), "승인 전", List.of(), null));
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), access);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    String body = "{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"출석 확인\",\"academyId\":20}";

    // when / then
    mvc.perform(post("/api/dashboard/codi-agent/conversation").param("academyId","20")
        .header("Origin","https://codi.example").contentType("application/json").content(body))
        .andExpect(status().isOk());
    verify(agent).send(any(), eq(12L), any(), isNull(), any());
    verifyNoMoreInteractions(agent);
  }

  @Test void givenExcludedAcademy_whenTextOrPhotoSubmitted_thenPreparingBeforeAgentOrDecode() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var images = mock(ImageSanitizer.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(any())).thenThrow(new CodiAppAccess.NotReady());
    var controller = new CodiWorkAgentController(agent, images, access);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    String body = "{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"업무\"}";

    // when / then
    for (var request : List.of(post("/api/dashboard/codi-agent/conversation").contentType("application/json").content(body),
        multipart("/api/dashboard/codi-agent/conversation")
            .file(new MockMultipartFile("request", "", "application/json", body.getBytes(StandardCharsets.UTF_8)))
            .file(new MockMultipartFile("photos", "photo.jpg", "image/jpeg", new byte[]{1})))) {
      mvc.perform(request.header("Origin", "https://codi.example")).andExpect(status().isForbidden())
          .andExpect(jsonPath("$.message").value(CodiAppAccess.PREPARING));
    }
    verifyNoInteractions(agent, images);
  }

  @Test void givenInvitedPersonWithoutAcademy_whenLoadingSession_thenPersonalWithoutAcademyNameOrTools() {
    // given
    var access = mock(CodiAppAccess.class);
    var academies = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository.class);
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(8L, "person", "TUTOR");
    var pilot = mock(CodiAgentConversation.class);
    var controller = new CodiWorkResumeController(access, academies, pilot);
    when(access.requireWorkspace(owner)).thenReturn(CodiAppAccess.PERSONAL);
    when(pilot.resume(owner, CodiAppAccess.PERSONAL, null)).thenReturn(List.of());
    // when
    var session = controller.session(owner, null, new org.springframework.mock.web.MockHttpServletResponse());
    // then
    org.assertj.core.api.Assertions.assertThat(session.personal()).isTrue();
    org.assertj.core.api.Assertions.assertThat(session.academyName()).isNull();
    org.assertj.core.api.Assertions.assertThat(session.toolsConnected()).isFalse();
    verifyNoInteractions(academies);
    verify(pilot, never()).connected(any(), anyLong());
  }

  @Test void givenPersonalWorkspace_whenSending_thenSameConversationEngineReceivesPersonalScope() {
    // given
    var access = mock(CodiAppAccess.class);
    var conversation = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(conversation, mock(ImageSanitizer.class), access);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var request = new org.springframework.mock.web.MockHttpServletRequest();
    request.addHeader("Origin", "https://codi.example");
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(8L, "person", "TUTOR");
    when(access.requireWorkspace(owner)).thenReturn(CodiAppAccess.PERSONAL);
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "안녕", null);

    // when
    controller.send(owner, body, request, new org.springframework.mock.web.MockHttpServletResponse());

    // then
    verify(conversation).send(eq(owner), eq(CodiAppAccess.PERSONAL), eq(body), isNull(), any());
  }

  /** 학원 업무 공간(12)이 열린 원장. 대화는 업무 공간 기준으로 연다. */
  @Test void givenOwnConversations_whenListing_thenDaysComeFromServerWithoutCache() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    when(agent.days(any(), eq(12L))).thenReturn(List.of(new CodiConversationDays.Day("2026-12-10", "오늘 출결 보여 줘", 2)));
    // when / then
    MockMvcBuilders.standaloneSetup(controller).build()
        .perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dashboard/codi-agent/conversations"))
        .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.days[0].day").value("2026-12-10"))
        .andExpect(jsonPath("$.days[0].title").value("오늘 출결 보여 줘"))
        .andExpect(jsonPath("$.days[0].turns").value(2));
  }

  @Test void givenSameOrigin_whenDeletingOneDayOrAll_thenOnlyConversationTextIsDeletedForOwnWorkspace() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    when(agent.deleteTurns(any(), eq(12L), eq(java.time.LocalDate.parse("2026-12-10")), isNull())).thenReturn(3);
    when(agent.deleteTurns(any(), eq(12L), isNull())).thenReturn(9);
    // when / then
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/dashboard/codi-agent/conversations/2026-12-10")
            .header("Origin", "https://codi.example"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.deleted").value(3));
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/dashboard/codi-agent/conversations")
            .header("Origin", "https://codi.example"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.deleted").value(9));
  }

  @Test void givenConversationParam_whenDeletingOneListRow_thenOnlyThatConversationOfThatDayIsDeleted() throws Exception {
    // given: 같은 날 「새 대화」로 나뉜 두 대화 중 한 줄의 [지우기]
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    var chat = java.util.UUID.randomUUID();
    when(agent.deleteTurns(any(), eq(12L), eq(java.time.LocalDate.parse("2026-12-10")), eq(chat))).thenReturn(2);
    // when / then
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .delete("/api/dashboard/codi-agent/conversations/2026-12-10").param("conversation", chat.toString())
            .header("Origin", "https://codi.example"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.deleted").value(2));
    verify(agent, never()).deleteTurns(any(), anyLong(), any(), isNull());
  }

  @Test void givenOpenedConversation_whenLoadingSession_thenThatConversationIsResumedForOwnWorkspace() {
    // given: 지난 대화 목록에서 연 대화
    var access = mock(CodiAppAccess.class);
    var academies = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository.class);
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(8L, "person", "TUTOR");
    var pilot = mock(CodiAgentConversation.class);
    var controller = new CodiWorkResumeController(access, academies, pilot);
    var opened = java.util.UUID.randomUUID();
    when(access.requireWorkspace(owner)).thenReturn(CodiAppAccess.PERSONAL);
    when(pilot.resume(owner, CodiAppAccess.PERSONAL, opened)).thenReturn(List.of());
    // when
    controller.session(owner, opened, new org.springframework.mock.web.MockHttpServletResponse());
    // then: 원장·학원은 로그인에서만 정하고, 연 대화 id만 넘긴다
    verify(pilot).resume(owner, CodiAppAccess.PERSONAL, opened);
  }

  @Test void givenForeignOriginOrBadDay_whenDeleting_thenNothingIsDeleted() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    // when / then
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/dashboard/codi-agent/conversations")
            .header("Origin", "https://evil.example"))
        .andExpect(status().isForbidden());
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/dashboard/codi-agent/conversations/12-10")
            .header("Origin", "https://codi.example"))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(agent);
  }

  /** 화면이 떠난 연결: 첫 글을 쓰는 순간 끊긴다(다른 앱으로 넘어감·WebView 멈춤). */
  private static jakarta.servlet.http.HttpServletResponse disconnected() {
    return new jakarta.servlet.http.HttpServletResponseWrapper(new org.springframework.mock.web.MockHttpServletResponse()) {
      @Override public jakarta.servlet.ServletOutputStream getOutputStream() {
        return new jakarta.servlet.ServletOutputStream() {
          @Override public void write(int b) throws java.io.IOException { throw new java.io.IOException("client left"); }
          @Override public boolean isReady() { return true; }
          @Override public void setWriteListener(jakarta.servlet.WriteListener listener) {}
        };
      }
    };
  }

  private static org.springframework.mock.web.MockHttpServletRequest sameOrigin() {
    var request = new org.springframework.mock.web.MockHttpServletRequest();
    request.addHeader("Origin", "https://codi.example");
    return request;
  }

  private static void awaitLatch(java.util.concurrent.CountDownLatch latch) {
    try {
      if (!latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  @Test void givenClientDisconnectsMidTurn_whenWorkFinishes_thenReplyIsStillSavedAndReattachReturnsIt() throws Exception {
    // given: 사진 6장 채점 턴이 진행 글을 보내는 중에 원장이 다른 앱으로 넘어간다
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "6장 채점해 줘", null);
    var release = new java.util.concurrent.CountDownLatch(1);
    var saved = new java.util.concurrent.atomic.AtomicBoolean();
    var room = UUID.randomUUID();
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any())).thenAnswer(call -> {
      CodiToolActivity activity = call.getArgument(4);
      activity.accept("사진 1~3장 읽는 중");
      awaitLatch(release);
      saved.set(true); // 실제 서비스는 여기서 대화에 답을 저장한다
      return new CodiWorkAgent.Answer(room, "6장 채점 끝", List.of(), null);
    });
    // when: 스트림 연결이 첫 글에서 끊긴다
    controller.stream(owner, body, sameOrigin(), disconnected());
    // then: 요청은 돌아왔지만 서버 작업은 계속 돈다
    var running = controller.turn(owner, body.requestId(), new org.springframework.mock.web.MockHttpServletResponse());
    org.assertj.core.api.Assertions.assertThat(running.get("state")).isEqualTo("RUNNING");
    org.assertj.core.api.Assertions.assertThat(running.get("text")).isEqualTo("사진 1~3장 읽는 중");
    org.assertj.core.api.Assertions.assertThat(saved).isFalse();
    // when: 작업이 화면 없이 끝난다
    release.countDown();
    // then: 답은 저장되고, 돌아온 화면이 다시 붙으면 끝난 답을 받는다
    Map<String, Object> done = running;
    for (int i = 0; i < 200 && !"DONE".equals(done.get("state")); i++) {
      Thread.sleep(25);
      done = controller.turn(owner, body.requestId(), new org.springframework.mock.web.MockHttpServletResponse());
    }
    org.assertj.core.api.Assertions.assertThat(done.get("state")).isEqualTo("DONE");
    org.assertj.core.api.Assertions.assertThat(((CodiWorkAgent.Answer) done.get("answer")).message()).isEqualTo("6장 채점 끝");
    org.assertj.core.api.Assertions.assertThat(saved).isTrue();
    verify(agent, times(1)).send(eq(owner), eq(12L), eq(body), isNull(), any());
  }

  @Test void givenMemberAiClosedOrFreeUsedUp_whenAsking_thenTheMemberNoticeReachesTheScreen() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "재산 공제 알려줘", null);
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any())).thenThrow(new CodiMemberChat.DailyFull("오후 7시부터 사용할 수 있어요."));
    var response = new org.springframework.mock.web.MockHttpServletResponse();
    // when
    controller.stream(owner, body, sameOrigin(), response);
    // then
    org.assertj.core.api.Assertions.assertThat(response.getStatus()).isEqualTo(200);
    org.assertj.core.api.Assertions.assertThat(response.getContentAsString()).contains("\"error\":\"오후 7시부터 사용할 수 있어요.\"");
  }

  @Test void givenTurnRunning_whenSameRequestIdIsSubmittedAgain_thenItAttachesInsteadOfRunningTwice() throws Exception {
    // given: 첫 전송이 아직 일하는 중
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "분석해 줘", null);
    var release = new java.util.concurrent.CountDownLatch(1);
    when(agent.send(eq(owner), eq(12L), any(), isNull(), any())).thenAnswer(call -> {
      ((CodiToolActivity) call.getArgument(4)).accept("분석 중");
      awaitLatch(release);
      return new CodiWorkAgent.Answer(UUID.randomUUID(), "분석 끝", List.of(), null);
    });
    controller.stream(owner, body, sameOrigin(), disconnected());
    // when: 같은 턴 id로 다시 보낸다(JSON 요청)
    var again = java.util.concurrent.CompletableFuture.supplyAsync(() ->
        controller.send(owner, body, sameOrigin(), new org.springframework.mock.web.MockHttpServletResponse()));
    release.countDown();
    // then: 같은 답을 받고 모델 작업은 한 번만 돈다
    org.assertj.core.api.Assertions.assertThat(again.get(10, java.util.concurrent.TimeUnit.SECONDS).message()).isEqualTo("분석 끝");
    verify(agent, times(1)).send(any(), anyLong(), any(), any(), any());
  }

  @Test void givenTurnAndPhoneTaskRunning_whenOwnerPressesStop_thenBothStopAndReattachSeesStopped() throws Exception {
    // given: 휴대폰 작업을 시킨 턴이 돌고 있다
    var agent = mock(CodiAgentConversation.class);
    var phone = mock(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.class);
    when(phone.cancel(7L)).thenReturn(true);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    ReflectionTestUtils.setField(controller, "phone", phone);
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "카톡 열어 줘", null);
    var release = new java.util.concurrent.CountDownLatch(1);
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any())).thenAnswer(call -> {
      ((CodiToolActivity) call.getArgument(4)).accept("휴대폰 여는 중");
      awaitLatch(release);
      return new CodiWorkAgent.Answer(UUID.randomUUID(), "나오면 안 되는 답", List.of(), null);
    });
    controller.stream(owner, body, sameOrigin(), disconnected());
    // when: ■ 정지
    var result = controller.stop(owner, body.requestId(), sameOrigin(), new org.springframework.mock.web.MockHttpServletResponse());
    release.countDown();
    // then: 턴과 휴대폰 작업이 함께 멈추고, 다시 붙는 화면은 STOPPED와 멈춤 안내를 받는다
    org.assertj.core.api.Assertions.assertThat(result).containsEntry("stopped", true).containsEntry("phoneStopped", true);
    verify(phone).cancel(7L);
    var turn = controller.turn(owner, body.requestId(), new org.springframework.mock.web.MockHttpServletResponse());
    org.assertj.core.api.Assertions.assertThat(turn).containsEntry("state", "STOPPED")
        .containsEntry("message", CodiWorkAgentController.STOPPED_MESSAGE).doesNotContainKey("answer");
  }

  @Test void givenForeignOrigin_whenStopPosted_thenNothingStops() {
    // given
    var phone = mock(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.class);
    var controller = new CodiWorkAgentController(mock(CodiAgentConversation.class), mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    ReflectionTestUtils.setField(controller, "phone", phone);
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var foreign = new org.springframework.mock.web.MockHttpServletRequest();
    foreign.addHeader("Origin", "https://evil.example");
    // when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.stop(owner, UUID.randomUUID(), foreign,
        new org.springframework.mock.web.MockHttpServletResponse())).hasMessageContaining("403");
    verifyNoInteractions(phone);
  }

  @Test void givenTurnNotInServerMemory_whenReattaching_thenSavedAnswerThenWorkingThenNotFound() {
    // given: 서버가 다시 켜져 메모리에는 없는 턴
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var savedTurn = UUID.randomUUID();
    var otherTurn = UUID.randomUUID();
    var answer = new CodiWorkAgent.Answer(UUID.randomUUID(), "저장된 답", List.of(), null);
    when(agent.savedAnswer(owner, 12L, savedTurn)).thenReturn(answer);
    when(agent.working(owner, 12L)).thenReturn(true, false);
    var response = new org.springframework.mock.web.MockHttpServletResponse();
    // when / then: 대화에 저장된 답
    org.assertj.core.api.Assertions.assertThat(controller.turn(owner, savedTurn, response))
        .containsEntry("state", "DONE").containsEntry("answer", answer);
    org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    // when / then: 저장 전이지만 방이 아직 일하는 중
    org.assertj.core.api.Assertions.assertThat(controller.turn(owner, otherTurn, response)).containsEntry("state", "RUNNING");
    // when / then: 아무도 모르는 턴은 404(화면은 받은 적 없는 턴이면 같은 requestId로 다시 보낸다)
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.turn(owner, otherTurn, response))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("404");
  }

  @Test void givenUploadNeverReachedServer_whenClientResendsSameRequestId_thenTurnRunsOnceAndReattachSeesIt() throws Exception {
    // given: 사진 준비·올리기 중에 앱을 떠나 서버가 이 턴을 모른다
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "6장 채점해 줘", null);
    when(agent.working(owner, 12L)).thenReturn(false);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.turn(owner, body.requestId(),
        new org.springframework.mock.web.MockHttpServletResponse())).hasMessageContaining("404");
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any()))
        .thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(), "6장 채점 끝", List.of(), null));
    // when: 돌아온 화면이 같은 requestId로 다시 보내고, 연결이 다시 끊겨도
    controller.stream(owner, body, sameOrigin(), disconnected());
    // then: 다시 붙는 화면은 그 턴의 답을 받고, 작업은 한 번만 돈다
    Map<String, Object> turn = Map.of();
    for (int i = 0; i < 200 && !"DONE".equals(turn.get("state")); i++) {
      turn = controller.turn(owner, body.requestId(), new org.springframework.mock.web.MockHttpServletResponse());
      if (!"DONE".equals(turn.get("state"))) Thread.sleep(25);
    }
    org.assertj.core.api.Assertions.assertThat(turn.get("state")).isEqualTo("DONE");
    org.assertj.core.api.Assertions.assertThat(((CodiWorkAgent.Answer) turn.get("answer")).message()).isEqualTo("6장 채점 끝");
    verify(agent, times(1)).send(eq(owner), eq(12L), eq(body), isNull(), any());
  }

  @Test void givenAnotherOwnersTurn_whenReattaching_thenTheJobIsNotVisible() throws Exception {
    // given: 원장 7의 턴이 돌고 있다
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var stranger = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(8L, "other", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "질문", null);
    when(agent.send(eq(owner), eq(12L), any(), isNull(), any())).thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(), "답", List.of(), null));
    controller.send(owner, body, sameOrigin(), new org.springframework.mock.web.MockHttpServletResponse());
    // when / then: 다른 원장은 같은 턴 id로 상태를 읽을 수 없다
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.turn(stranger, body.requestId(),
        new org.springframework.mock.web.MockHttpServletResponse())).hasMessageContaining("404");
  }

  /** 이 서버의 실행이 실패로 끝날 때까지 다시 붙기를 읽는다. */
  private static Map<String, Object> afterFailure(CodiWorkAgentController controller,
      f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal owner,
      CodiWorkAgent.Request body) throws Exception {
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
        controller.send(owner, body, sameOrigin(), new org.springframework.mock.web.MockHttpServletResponse()));
    return controller.turn(owner, body.requestId(), new org.springframework.mock.web.MockHttpServletResponse());
  }

  @Test void givenThisRunFailedButTurnWasSaved_whenReattaching_thenSavedAnswerNotError() throws Exception {
    // given: 이 서버의 실행은 실패했지만, 같은 턴의 답은 대화에 저장됐다(다른 실행·다른 서버가 끝냄)
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "비서방에 올려 줘", null);
    var saved = new CodiWorkAgent.Answer(UUID.randomUUID(), "비서방에 올렸어요.", List.of(), null);
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any()))
        .thenThrow(new CodiMessages.ModelFailure("provider_connection", true));
    when(agent.savedAnswer(owner, 12L, body.requestId())).thenReturn(saved);
    // when
    var turn = afterFailure(controller, owner, body);
    // then: 실패 안내가 아니라 저장된 답
    org.assertj.core.api.Assertions.assertThat(turn).containsEntry("state", "DONE").containsEntry("answer", saved)
        .doesNotContainKey("message");
  }

  @Test void givenRunCouldNotTakeRoomWhileSameTurnStillWorks_whenReattaching_thenRunningNotError() throws Exception {
    // given: 이 실행은 방 차례를 얻지 못했다(409). 방은 아직 같은 턴을 처리하는 중(배포 중 다른 서버 등)
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "비서방 정리해 줘", null);
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any()))
        .thenThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "이전 답변을 마친 뒤 다시 보내 주세요."));
    when(agent.working(owner, 12L)).thenReturn(true, false);
    // when
    var running = afterFailure(controller, owner, body);
    var later = controller.turn(owner, body.requestId(), new org.springframework.mock.web.MockHttpServletResponse());
    // then: 방이 일하는 동안은 일하는 중, 방이 비었는데 답이 없으면 그때 실패
    org.assertj.core.api.Assertions.assertThat(running).containsEntry("state", "RUNNING").doesNotContainKey("message");
    org.assertj.core.api.Assertions.assertThat(later).containsEntry("state", "FAILED");
  }

  @Test void givenModelReallyFailedAndNothingSaved_whenReattaching_thenFailedWithMessage() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "정리해 줘", null);
    when(agent.send(eq(owner), eq(12L), eq(body), isNull(), any()))
        .thenThrow(new CodiMessages.ModelFailure("provider_connection", true));
    when(agent.working(owner, 12L)).thenReturn(true);
    // when
    var turn = afterFailure(controller, owner, body);
    // then: 서버가 실제로 실패했을 때만 실패 안내
    org.assertj.core.api.Assertions.assertThat(turn).containsEntry("state", "FAILED")
        .containsEntry("message", "답변을 완료하지 못했습니다.");
  }

  @Test void givenTwoHeldCards_whenHandsScreenAsks_thenCountWithoutCache() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class);
    var card = new f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.PendingCard("c1", "f2r_confirm", "학생 링크",
        java.time.Instant.EPOCH, java.time.Instant.EPOCH.plusSeconds(1800), "j1");
    when(agent.pendingCards(any(), eq(12L))).thenReturn(List.of(card, card));
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    // when / then
    MockMvcBuilders.standaloneSetup(controller).build()
        .perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/dashboard/codi-agent/pending-cards"))
        .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.count").value(2));
  }

  private static CodiAppAccess academyAccess() {
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(any())).thenReturn(12L);
    return access;
  }
}
