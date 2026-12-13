package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    classes = PageNotFoundRedirectIntegrationTest.TestApplication.class
)
@TestPropertySource(properties = {
    "spring.profiles.active=test",
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
@DisplayName("404 missing-route handling for authenticated requests")
class PageNotFoundRedirectIntegrationTest {

  private final HttpClient httpClient = HttpClient.newBuilder()
      .followRedirects(HttpClient.Redirect.NEVER)
      .build();

  @LocalServerPort
  int port;

  @Autowired
  JwtTokenProvider tokenProvider;

  @Test
  @DisplayName("GET missing page route returns 404 (not redirect to /home)")
  void get_missing_page_route_returns_404() throws Exception {
    HttpResponse<Void> response = requestForStudent("GET", "/some-missing-page");

    assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND.value());
  }

  @Test
  @DisplayName("HEAD missing page route returns 404 (not redirect to /home)")
  void head_missing_page_route_returns_404() throws Exception {
    HttpResponse<Void> response = requestForStudent("HEAD", "/some-missing-page");

    assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND.value());
  }

  @Test
  @DisplayName("GET missing API route remains 404")
  void get_missing_api_route_remains_404() throws Exception {
    HttpResponse<Void> response = requestForStudent("GET", "/api/missing");

    assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND.value());
  }

  @Test
  @DisplayName("POST missing page route remains 404")
  void post_missing_page_route_remains_404() throws Exception {
    HttpResponse<Void> response = requestForStudent("POST", "/some-missing-page");

    assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND.value());
  }

  @Test
  @DisplayName("given 원장 화면이 403을 던짐 when 코디 앱 WebView처럼 화면으로 열면 then text/html 한국어 안내와 「코디로 돌아가기」가 온다")
  void forbidden_page_navigation_returns_html_with_way_back() throws Exception {
    // given
    HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + ForbiddenPage.PATH))
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Cookie", "ACCESS_TOKEN=" + tokenProvider.issue(2L, "test-tutor", "TUTOR"))
        .GET().build();

    // when
    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

    // then
    assertThat(response.statusCode()).isEqualTo(HttpStatus.FORBIDDEN.value());
    assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(v -> assertThat(v).startsWith("text/html"));
    assertThat(response.body()).contains("코디로 돌아가기", "href=\"/codi\"", "이 화면을 열 수 있는 권한이 없습니다");
  }

  /** 운영 「재원생 가입 승인」처럼 연결된 학원이 없으면 403을 던지는 화면. */
  @org.springframework.stereotype.Controller
  static class ForbiddenPage {
    static final String PATH = "/academy/enrolled-approvals";

    @org.springframework.web.bind.annotation.GetMapping(PATH)
    String view() {
      throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
    }
  }

  private HttpResponse<Void> requestForStudent(String method, String path) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
        .method(method, HttpRequest.BodyPublishers.noBody())
        .header("Cookie", "ACCESS_TOKEN=" + tokenProvider.issue(1L, "test-student", "STUDENT"))
        .build();
    return httpClient.send(
        request,
        HttpResponse.BodyHandlers.discarding());
  }

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration(exclude = {
      DataSourceAutoConfiguration.class,
      DataSourceTransactionManagerAutoConfiguration.class,
      HibernateJpaAutoConfiguration.class,
      FlywayAutoConfiguration.class
  })
  @Import({
      PageNotFoundRedirectController.class,
      SecurityConfig.class,
      WebMvcConfig.class,
      AcademyPathRedirectInterceptor.class,
      ForbiddenPage.class,
      RoleModelInterceptor.class,
      JwtTokenProvider.class,
      CookieUtil.class
  })
  static class TestApplication {
  }
}
