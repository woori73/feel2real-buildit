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
  @Test void givenApprovedOrigin_whenPost_thenNoStoreAndForeignOriginNeverReachesAgent() throws Exception {
    // given
    var agent = mock(CodiWorkAgent.class); var controller = new CodiWorkAgentController(agent, mock(ImageSanitizer.class));
    ReflectionTestUtils.setField(controller,"origins",List.of("https://codi.example"));
    when(agent.send(any(),any())).thenReturn(new CodiWorkAgent.Answer(UUID.randomUUID(),"승인 전",List.of(),null));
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
    var controller = new CodiWorkAgentController(agent, images);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    var body = new MockMultipartFile("request", "request.json", "application/json",
        ("{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"민수 채점\"}").getBytes(StandardCharsets.UTF_8));
    var photo = new MockMultipartFile("photos", "photo.jpg", "image/jpeg", new byte[]{1});

    // when / then
    mvc.perform(multipart("/api/dashboard/codi-agent/conversation").file(body).file(photo)
        .header("Origin", "https://codi.example"))
        .andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store"));
    verify(agent).requirePhotoOwner(any());
    verifyNoMoreInteractions(agent);
    verifyNoInteractions(images);
  }
}
