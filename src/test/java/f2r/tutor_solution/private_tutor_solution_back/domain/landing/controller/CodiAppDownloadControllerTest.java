package f2r.tutor_solution.private_tutor_solution_back.domain.landing.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodiAppDownloadControllerTest {
  private final CodiAppDownloadController controller = new CodiAppDownloadController("https://example.com/codi.apk");

  @Test
  @DisplayName("given 설치 파일 주소 when F2R 주소로 받으면 then 최신 파일로 보내고 옛 주소를 기억하지 않게 한다")
  void redirectsToLatestFile() {
    // given / when
    var response = controller.file();
    // then
    assertThat(response.getStatusCode().value()).isEqualTo(302);
    assertThat(response.getHeaders().getLocation()).hasToString("https://example.com/codi.apk");
    assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
  }

  @Test
  @DisplayName("given 내려받기 화면 when 열면 then 받기 단추·화면 조작 권한 설명·아이폰 안내가 있고 로그인 없이 열린다")
  void pageExplainsInstall() throws Exception {
    // given / when
    String html = Files.readString(Path.of("src/main/resources/templates/" + controller.page() + ".html"));
    String security = Files.readString(
        Path.of("src/main/java/f2r/tutor_solution/private_tutor_solution_back/config/SecurityConfig.java"));
    // then
    assertThat(html).contains("href=\"/download/codi.apk\"", "화면을 읽고", "아이폰");
    assertThat(security).contains("HttpMethod.GET, \"/download/codi\", \"/download/codi.apk\").permitAll()");
  }
}
