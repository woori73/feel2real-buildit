package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ParentNoticePreviewTest {
  @Test void givenRetiredFormPreview_whenOldAppCalls_thenNotFoundAndNoBusinessWrite() throws Exception {
    // given
    var notices = mock(ParentNoticeService.class);
    var mvc = MockMvcBuilders.standaloneSetup(new ParentNoticeController(notices, org.mockito.Mockito.mock(ParentNoticeLinks.class))).build();
    // when / then: M3 generates drafts only through the work agent.
    mvc.perform(post("/api/dashboard/parent-notices/preview").header("Origin","http://localhost:8080")
        .contentType("application/json").content("{\"message\":\"휴원 안내\"}"))
        .andExpect(status().isNotFound());
    verifyNoInteractions(notices);
  }
}
