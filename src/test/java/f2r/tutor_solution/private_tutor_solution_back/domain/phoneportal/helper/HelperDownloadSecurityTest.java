package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.SecurityConfig;
import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 공개 내려받기 두 주소는 로그인 없이 GET·HEAD 로 열리고, 그 밖의 /download 주소·쓰기는 열리지 않는다. */
@SpringBootTest(classes = HelperDownloadSecurityTest.TestApplication.class)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.profiles.active=test",
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "app.security.allowed-origins[0]=feel2real.co.kr"
})
class HelperDownloadSecurityTest {
  @Autowired MockMvc mvc;

  @Test
  void givenAnonymousVisitor_whenFetchingHelperApkOrInfo_thenOpenForGetAndHead() throws Exception {
    // given / when / then
    mvc.perform(get("/download/codi-helper.apk")).andExpect(status().isOk());
    mvc.perform(head("/download/codi-helper.apk")).andExpect(status().isOk());
    mvc.perform(get("/download/codi-helper.json")).andExpect(status().isOk());
  }

  @Test
  void givenAnonymousVisitor_whenOtherDownloadPathOrPost_thenNotOpened() throws Exception {
    // given / when
    int other = mvc.perform(get("/download/other.apk")).andReturn().getResponse().getStatus();
    int write = mvc.perform(post("/download/codi-helper.apk")).andReturn().getResponse().getStatus();

    // then
    assertThat(other).isNotEqualTo(200);
    assertThat(write).isNotEqualTo(200);
  }

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration(exclude = {
      DataSourceAutoConfiguration.class,
      DataSourceTransactionManagerAutoConfiguration.class,
      HibernateJpaAutoConfiguration.class,
      FlywayAutoConfiguration.class
  })
  @Import({SecurityConfig.class, JwtTokenProvider.class, CookieUtil.class, Probe.class})
  static class TestApplication {
  }

  @RestController
  static class Probe {
    @GetMapping({"/download/codi-helper.apk", "/download/codi-helper.json", "/download/other.apk"})
    String ok() {
      return "ok";
    }

    @PostMapping("/download/codi-helper.apk")
    String write() {
      return "written";
    }
  }
}
