package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.List;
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
            .contentType("application/json").content("{\"message\":\"질문\"}"))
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
    var session = controller.session(owner, response);
    org.assertj.core.api.Assertions.assertThat(session.academyName()).isEqualTo("원장님의 학원");
    org.assertj.core.api.Assertions.assertThat(session.agentEngine()).isTrue();
    org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.session(owner, response)).isInstanceOf(CodiAppAccess.NotReady.class);
    verify(agent).resume(owner, 12);
  }

  @Test void givenApprovedOrigin_whenPost_thenNoStoreAndForeignOriginNeverReachesAgent() throws Exception {
    // given
    var agent = mock(CodiAgentConversation.class); var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), academyAccess());
    ReflectionTestUtils.setField(controller,"origins",List.of("https://codi.example"));
    when(agent.send(any(), anyLong(), any(), isNull())).thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(),"승인 전",List.of(),null));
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
    when(agent.send(any(), eq(12L), any(), isNull()))
        .thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(), "승인 전", List.of(), null));
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), access);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    String body = "{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"출석 확인\",\"academyId\":20}";

    // when / then
    mvc.perform(post("/api/dashboard/codi-agent/conversation").param("academyId","20")
        .header("Origin","https://codi.example").contentType("application/json").content(body))
        .andExpect(status().isOk());
    verify(agent).send(any(), eq(12L), any(), isNull());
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
    when(pilot.resume(owner, CodiAppAccess.PERSONAL)).thenReturn(List.of());
    // when
    var session = controller.session(owner, new org.springframework.mock.web.MockHttpServletResponse());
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
    verify(conversation).send(owner, CodiAppAccess.PERSONAL, body, null);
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
    when(agent.deleteTurns(any(), eq(12L), eq(java.time.LocalDate.parse("2026-12-10")))).thenReturn(3);
    when(agent.deleteTurns(any(), eq(12L), isNull())).thenReturn(9);
    // when / then
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/dashboard/codi-agent/conversations/2026-12-10")
            .header("Origin", "https://codi.example"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.deleted").value(3));
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/dashboard/codi-agent/conversations")
            .header("Origin", "https://codi.example"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.deleted").value(9));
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

  private static CodiAppAccess academyAccess() {
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(any())).thenReturn(12L);
    return access;
  }
}
