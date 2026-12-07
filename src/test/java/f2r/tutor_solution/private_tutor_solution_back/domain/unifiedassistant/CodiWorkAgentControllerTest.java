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
    var agent = mock(CodiWorkAgent.class);
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), mock(CodiAppAccess.class));
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    when(agent.sendInAcademy(any(), anyLong(), any(), isNull()))
        .thenThrow(new CodiMessages.ModelFailure("provider_connection", false));
    MockMvcBuilders.standaloneSetup(controller).build()
        .perform(post("/api/dashboard/codi-agent/conversation?stream").header("Origin","https://codi.example")
            .contentType("application/json").content("{\"message\":\"질문\"}"))
        .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("provider_connection"));
  }

  @Test void givenPhoneInMultipartChat_whenSubmitted_thenReturnOnlyGuidanceBeforeImageProcessing() throws Exception {
    // given
    var agent = mock(CodiWorkAgent.class);
    var images = mock(ImageSanitizer.class);
    var controller = new CodiWorkAgentController(agent, images, mock(CodiAppAccess.class));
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

  @Test void givenOwnerDefaultAcademy_whenLoadingSession_thenReturnServerNameAndForbidUnlistedAcademy() {
    // given
    var access = mock(CodiAppAccess.class);
    var academies = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository.class);
    var academy = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy.class);
    var owner = new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(7L, "owner", "ADMIN");
    var agent = mock(CodiWorkAgent.class);
    var controller = new CodiWorkResumeController(access, academies, agent);
    var response = new org.springframework.mock.web.MockHttpServletResponse();
    when(access.requireAcademy(owner)).thenReturn(12L).thenThrow(new CodiAppAccess.NotReady());
    when(academies.findById(12L)).thenReturn(java.util.Optional.of(academy));
    when(academy.getName()).thenReturn("원장님의 학원");
    // when / then
    org.assertj.core.api.Assertions.assertThat(controller.session(owner, response).academyName()).isEqualTo("원장님의 학원");
    org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.session(owner, response)).isInstanceOf(CodiAppAccess.NotReady.class);
    verify(agent).resume(owner, 12);
  }

  @Test void givenApprovedOrigin_whenPost_thenNoStoreAndForeignOriginNeverReachesAgent() throws Exception {
    // given
    var agent = mock(CodiWorkAgent.class); var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), mock(CodiAppAccess.class));
    ReflectionTestUtils.setField(controller,"origins",List.of("https://codi.example"));
    when(agent.sendInAcademy(any(), anyLong(), any(), isNull())).thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(),"승인 전",List.of(),null));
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
    var agent = mock(CodiWorkAgent.class);
    var images = mock(ImageSanitizer.class);
    var controller = new CodiWorkAgentController(agent, images, mock(CodiAppAccess.class));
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
    var agent = mock(CodiWorkAgent.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireAcademy(any())).thenReturn(12L);
    when(agent.sendInAcademy(any(), eq(12L), any(), isNull()))
        .thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(), "승인 전", List.of(), null));
    var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class), access);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    String body = "{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"출석 확인\",\"academyId\":20}";

    // when / then
    mvc.perform(post("/api/dashboard/codi-agent/conversation").param("academyId","20")
        .header("Origin","https://codi.example").contentType("application/json").content(body))
        .andExpect(status().isOk());
    verify(agent).sendInAcademy(any(), eq(12L), any(), isNull());
    verifyNoMoreInteractions(agent);
  }

  @Test void givenExcludedAcademy_whenTextOrPhotoSubmitted_thenPreparingBeforeAgentOrDecode() throws Exception {
    // given
    var agent = mock(CodiWorkAgent.class);
    var images = mock(ImageSanitizer.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireAcademy(any())).thenThrow(new CodiAppAccess.NotReady());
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
}
