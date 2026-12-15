package f2r.tutor_solution.private_tutor_solution_back.config.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 비서방 링크(/r/토큰)는 웹 읽기 도구가 먼저 보내는 HEAD도 로그인 없이 받는다(에이닷올 「페이지를 열지 못함」, 2026-12-15). */
@WebMvcTest(controllers = RoomLinkHeadSecurityIntegrationTest.ProbeController.class)
@AutoConfigureMockMvc
@Import({SecurityConfig.class, JwtTokenProvider.class, CookieUtil.class, StudioAccessGuard.class,
    RoomLinkHeadSecurityIntegrationTest.ProbeController.class})
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class RoomLinkHeadSecurityIntegrationTest {

  @Autowired MockMvc mockMvc;
  @MockitoBean AcademyRepository academyRepository;
  @MockitoBean UserRepository userRepository;

  @RestController
  static class ProbeController {
    @GetMapping("/r/{token}")
    String page(@PathVariable String token) {
      return "room";
    }
  }

  @Test
  void givenNoLogin_whenHeadOrGetRoomLink_thenServedWithoutLoginRedirect() throws Exception {
    // given: 로그인 쿠키 없는 비서의 웹 읽기 도구
    String path = "/r/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
    // when / then
    mockMvc.perform(head(path)).andExpect(status().isOk());
    mockMvc.perform(get(path)).andExpect(status().isOk());
  }
}
