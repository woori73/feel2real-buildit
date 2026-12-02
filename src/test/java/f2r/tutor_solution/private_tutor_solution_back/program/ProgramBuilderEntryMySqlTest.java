package f2r.tutor_solution.private_tutor_solution_back.program;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** BuildIt 홈페이지 제작기(/builder) 첫 화면 + 네이버 로그인 복귀 + 권한 안내. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
@DisplayName("프로그램 첫 화면 — BuildIt /builder")
class ProgramBuilderEntryMySqlTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JwtTokenProvider tokenProvider;

  private MvcResult html(String path, String role) throws Exception {
    var req = get(path).accept(MediaType.TEXT_HTML);
    if (role != null) {
      req = req.cookie(new Cookie("ACCESS_TOKEN", tokenProvider.issue(900501L, "pe_builder_" + role, role)));
    }
    return mockMvc.perform(req).andReturn();
  }

  @Test
  @DisplayName("given 비회원 when /builder를 열면 then 공통 로그인 화면으로 이동한다")
  void givenAnonymous_whenOpeningBuilder_thenRedirectsToLogin() throws Exception {
    MvcResult r = html("/builder", null);

    assertThat(r.getResponse().getStatus()).isEqualTo(302);
    assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/?login=required&returnUrl=%2Fbuilder");
  }

  @Test
  @DisplayName("given STUDENT when /builder를 열면 then 403과 서비스 안내를 받는다")
  void givenStudent_whenOpeningBuilder_thenForwardsToProgramNotice() throws Exception {
    MvcResult r = html("/builder", "STUDENT");

    assertThat(r.getResponse().getStatus()).isEqualTo(403);
    assertThat(r.getResponse().getForwardedUrl()).isEqualTo("/program/intro");
  }

  @Test
  @DisplayName("given TUTOR·ADMIN 로그인 when /builder를 열면 then 재로그인 없이 실제 제작기를 렌더한다")
  void tutor_and_admin_get_real_builder() throws Exception {
    for (String role : new String[] {"TUTOR", "ADMIN"}) {
      MvcResult r = html("/builder", role);
      assertThat(r.getResponse().getStatus()).as(role).isEqualTo(200);
      assertThat(r.getResponse().getContentAsString()).as(role).doesNotContain("program-start", "program-forbidden");
    }
  }

  @Test
  @DisplayName("given 비회원·학생·원장 when 샘플 갤러리를 열면 then 로그인 이동·403·200을 반환한다")
  void givenThreeRoles_whenOpeningBuilderGallery_thenAppliesBuilderAccessRules() throws Exception {
    var anon = html("/builder/entry", null).getResponse();
    assertThat(anon.getStatus()).isEqualTo(302);
    assertThat(anon.getRedirectedUrl()).isEqualTo("/?login=required&returnUrl=%2Fbuilder%2Fentry");
    assertThat(html("/builder/entry", "STUDENT").getResponse().getStatus()).isEqualTo(403);
    assertThat(html("/builder/entry", "TUTOR").getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  @DisplayName("given /builder 복귀 URL when 네이버 시작점에 접근하면 then 복귀 쿠키를 심고 네이버 로그인으로 302")
  void naver_start_accepts_builder_return_url() throws Exception {
    MvcResult r = mockMvc.perform(get("/auth/naver/start").param("returnUrl", "/builder")).andReturn();

    assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/oauth2/authorization/naver");
    assertThat(r.getResponse().getHeaders("Set-Cookie").stream()
        .anyMatch(c -> c.startsWith("oauth_return_url=%2Fbuilder;"))).isTrue();
  }

  @Test
  @DisplayName("given 비회원·STUDENT when 학원 편집 API를 호출하면 then 인증·인가는 완화되지 않는다")
  void academy_apis_stay_protected() throws Exception {
    MvcResult anon = mockMvc.perform(get("/api/tutor/academy/me").accept(MediaType.APPLICATION_JSON)).andReturn();
    assertThat(anon.getResponse().getStatus()).isEqualTo(401);
    MvcResult student = mockMvc.perform(get("/api/tutor/academy/me").accept(MediaType.APPLICATION_JSON)
        .cookie(new Cookie("ACCESS_TOKEN", tokenProvider.issue(900502L, "pe_builder_student", "STUDENT")))).andReturn();
    assertThat(student.getResponse().getStatus()).isEqualTo(403);
  }
}
