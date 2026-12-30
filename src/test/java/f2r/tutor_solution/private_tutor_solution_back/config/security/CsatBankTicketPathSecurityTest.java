package f2r.tutor_solution.private_tutor_solution_back.config.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.SecurityConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioAccessGuard;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 업로드 표로 자료를 넣는 경로는 로그인 쿠키 없이 컨트롤러까지 간다(표는 컨트롤러가 확인한다). */
@WebMvcTest(controllers = CsatBankTicketPathSecurityTest.ProbeController.class)
@AutoConfigureMockMvc
@Import({SecurityConfig.class, JwtTokenProvider.class, CookieUtil.class, StudioAccessGuard.class,
    CsatBankTicketPathSecurityTest.ProbeController.class})
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class CsatBankTicketPathSecurityTest {

  @Autowired MockMvc mockMvc;
  @MockitoBean AcademyRepository academyRepository;
  @MockitoBean UserRepository userRepository;

  @RestController
  static class ProbeController {
    @PostMapping("/mcp/csat-bank/{kind}")
    String page(@PathVariable String kind) {
      return kind;
    }

    @GetMapping({"/mcp/csat-bank/school-orders", "/mcp/csat-bank/school-orders/files/{id}"})
    String orders() {
      return "orders";
    }

    @GetMapping("/mcp/csat-bank/library")
    String library() {
      return "library";
    }

    @PostMapping({"/mcp/csat-bank/library/{id}/remove", "/mcp/csat-bank/exam-materials/{id}/remove"})
    String remove(@PathVariable long id) {
      return "remove";
    }

    @PostMapping("/mcp/csat-bank/clips/{name}")
    String clip(@PathVariable String name) {
      return name;
    }

    @PostMapping("/mcp/csat-bank/school-orders/{id}/results")
    String results(@PathVariable long id) {
      return "results";
    }
  }

  @Test
  void givenNoLogin_whenTicketUploadPaths_thenReachController() throws Exception {
    // given: 로그인 쿠키 없이 업로드 표만 가진 요청
    for (String kind : new String[] {"items", "variants", "audio", "exam-materials", "exam-originals"}) {
      // when / then
      mockMvc.perform(post("/mcp/csat-bank/" + kind)).andExpect(status().isOk());
    }
  }

  @Test
  void givenNoLogin_whenRemovePaths_thenReachController() throws Exception {
    // given: 로그인 쿠키 없이 업로드 표만 가진 목록 보기·지우기
    // when / then
    mockMvc.perform(get("/mcp/csat-bank/library")).andExpect(status().isOk());
    mockMvc.perform(post("/mcp/csat-bank/library/3/remove")).andExpect(status().isOk());
    mockMvc.perform(post("/mcp/csat-bank/exam-materials/3/remove")).andExpect(status().isOk());
  }

  @Test
  void givenNoLogin_whenSchoolOrderPaths_thenReachController() throws Exception {
    // given: 로그인 쿠키 없이 업로드 표만 가진 의뢰 읽기·결과 올리기
    // when / then
    mockMvc.perform(get("/mcp/csat-bank/school-orders")).andExpect(status().isOk());
    mockMvc.perform(get("/mcp/csat-bank/school-orders/files/3")).andExpect(status().isOk());
    mockMvc.perform(post("/mcp/csat-bank/school-orders/3/results")).andExpect(status().isOk());
    mockMvc.perform(post("/mcp/csat-bank/library")).andExpect(status().isOk());
    mockMvc.perform(post("/mcp/csat-bank/clips/a.mp4")).andExpect(status().isOk());
  }
}
