package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DashboardAttendanceControllerTest {
  @Test void givenAmbiguousStudent_whenPreviewOverHttp_then409WithMaskedCandidatesAndNoStore() throws Exception {
    // given
    var service = mock(DashboardAttendanceService.class);
    var controller = new DashboardAttendanceController(service);
    ReflectionTestUtils.setField(controller, "origins", List.of("https://codi.example"));
    when(service.preview(any(), any())).thenThrow(new CoordStudentIdentity.AmbiguousStudent(
        List.of(new CoordStudentIdentity.Candidate(11L, "김○수", 2, List.of("A반"), "ref"))));
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    // when / then
    mvc.perform(post("/api/dashboard/attendance/preview").header("Origin", "https://codi.example")
        .contentType("application/json").content("{\"requestId\":\"request-0001\",\"studentId\":11,\"eventType\":\"ABSENT\"}"))
        .andExpect(status().isConflict()).andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.code").value("AMBIGUOUS_STUDENT"))
        .andExpect(jsonPath("$.candidates[0].displayName").value("김○수"));
    mvc.perform(post("/api/dashboard/attendance/search").header("Origin", "https://other.example")
        .contentType("application/json").content("{\"query\":\"가명\"}")).andExpect(status().isForbidden());
    verify(service, never()).search(any(), any());
  }
}
