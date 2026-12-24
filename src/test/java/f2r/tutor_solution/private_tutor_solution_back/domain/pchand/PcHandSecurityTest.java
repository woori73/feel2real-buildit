package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.SecurityConfig;
import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioAccessGuard;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import jakarta.servlet.http.Cookie;
import java.time.InstantSource;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 실제 보안 규칙을 거쳐: 화면은 관리자만, 통로는 로그인 쿠키가 아니라 PC 열쇠만. */
@WebMvcTest(controllers = {PcHandController.class, PcShareController.class})
@AutoConfigureMockMvc
@Import({SecurityConfig.class, JwtTokenProvider.class, CookieUtil.class, StudioAccessGuard.class, PcHandCodes.class})
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class PcHandSecurityTest {
  static final String PAGE = "/codi/pc?port=50123&state=" + "s".repeat(43) + "&challenge=" + PcHandCodesTest.CHALLENGE;

  @Autowired MockMvc mvc;
  @Autowired JwtTokenProvider tokens;
  @MockitoBean AcademyRepository academyRepository;
  @MockitoBean UserRepository userRepository;
  @MockitoBean AdminSessionValidator validator;
  @MockitoBean f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiPcMemory memory;
  @MockitoBean PcHandBrain brain;
  @MockitoBean PcShare share;
  @MockitoBean f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation dictation;
  @MockitoBean InstantSource clock;

  @BeforeEach
  void allowSessions() {
    when(validator.isValid(ArgumentMatchers.any())).thenReturn(true);
    when(clock.instant()).thenReturn(java.time.Instant.now());
  }

  Cookie cookie(String role) {
    return new Cookie("ACCESS_TOKEN", tokens.issue(1L, "boss", role, "stamp"));
  }

  @Test
  void givenNoLogin_whenOpeningPage_thenLoginKeepsTheReturnAddress() throws Exception {
    // given / when / then
    mvc.perform(get(PAGE).accept(MediaType.TEXT_HTML)).andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrlPattern("/?login=required&returnUrl=%2Fcodi%2Fpc%3Fport%3D50123*"));
  }

  @Test
  void givenAdmin_whenOpeningPage_thenOneButton() throws Exception {
    // given / when / then
    mvc.perform(get(PAGE).cookie(cookie("ADMIN"))).andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("이 PC에서 코디 쓰기")));
  }

  @Test
  void givenTutorOrPcKeyAsCookie_whenLinking_thenNotAllowed() throws Exception {
    // given
    String body = "{\"port\":50123,\"state\":\"" + "s".repeat(43) + "\",\"challenge\":\"" + PcHandCodesTest.CHALLENGE + "\"}";
    var pcKey = new Cookie("ACCESS_TOKEN", tokens.issuePcHand(new AuthenticatedPrincipal(1L, "boss", "ADMIN", "stamp"), 60));
    // when / then
    mvc.perform(post("/api/codi/pc/link").cookie(cookie("TUTOR")).header("Origin", "https://feel2real.co.kr")
        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
    mvc.perform(post("/api/codi/pc/link").cookie(pcKey).header("Origin", "https://feel2real.co.kr")
        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/codi/pc/link").cookie(cookie("ADMIN")).header("Origin", "https://feel2real.co.kr")
        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
  }

  @Test
  void givenLoginCookieWithoutKey_whenAskingBrain_thenUnauthorized() throws Exception {
    // given / when / then
    mvc.perform(post("/api/pc-hand/v1/messages").cookie(cookie("ADMIN")).content("{}")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/pc-hand/dictation").cookie(cookie("ADMIN")).contentType("audio/wav").content("x")).andExpect(status().isUnauthorized());
    for (String path : new String[] {"recall", "turns", "notes"})
      mvc.perform(post("/api/pc-hand/memory/" + path).cookie(cookie("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{}"))
          .andExpect(status().isUnauthorized());
    for (String path : new String[] {"next", "answer"})
      mvc.perform(post("/api/pc-hand/share/" + path).cookie(cookie("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{}"))
          .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/pc-hand/memory/turns").cookie(cookie("ADMIN"))).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/pc-hand/token").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
  }
}
