package f2r.tutor_solution.private_tutor_solution_back.config.security;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.SecurityConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberGate;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = CodiMemberSecurityIntegrationTest.ProbeController.class)
@Import({SecurityConfig.class, JwtTokenProvider.class, CookieUtil.class, CodiMemberSecurityIntegrationTest.ProbeController.class})
@TestPropertySource(properties = {"app.jwt.secret=12345678901234567890123456789012", "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN", "app.jwt.secure-cookie=false"})
class CodiMemberSecurityIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired JwtTokenProvider tokens;
  @MockitoBean AcademyRepository academies;
  @MockitoBean CodiMemberGate gate;

  @RestController
  static class ProbeController {
    @GetMapping({"/codi", "/codi/setup", "/dashboard"}) String page() { return "ok"; }
  }

  @BeforeEach void setUp() {
    when(gate.allows(argThat(p -> p instanceof JwtTokenProvider.AuthenticatedPrincipal a && a.userId() == 70L))).thenReturn(true);
  }

  private int open(String path, long id, String role) throws Exception {
    return mvc.perform(get(path).cookie(new Cookie("ACCESS_TOKEN", tokens.issue(id, "u" + id, role))))
        .andReturn().getResponse().getStatus();
  }

  @Test void givenMember_whenOpeningPages_thenOnlyCodiHomeOpens() throws Exception {
    // given / when / then
    org.assertj.core.api.Assertions.assertThat(open("/codi", 70L, "STUDENT")).isEqualTo(200);
    org.assertj.core.api.Assertions.assertThat(open("/codi/setup", 70L, "STUDENT")).isEqualTo(403);
    org.assertj.core.api.Assertions.assertThat(open("/dashboard", 70L, "STUDENT")).isEqualTo(403);
  }

  @Test void givenOtherAccounts_whenOpeningCodi_thenSameAsBefore() throws Exception {
    // given / when / then
    org.assertj.core.api.Assertions.assertThat(open("/codi", 71L, "STUDENT")).isEqualTo(403);
    org.assertj.core.api.Assertions.assertThat(open("/codi", 5L, "TUTOR")).isEqualTo(200);
    mvc.perform(get("/codi").accept("text/html")).andExpect(status().is3xxRedirection());
  }
}
