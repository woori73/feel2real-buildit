package f2r.tutor_solution.private_tutor_solution_back.domain.landing.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodiAppDownloadControllerTest {
  private final CodiAppDownloadController controller = new CodiAppDownloadController("https://example.com/codi.apk", "https://example.com/CodiPC.zip",
      "https://example.com/member.apk");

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
  @DisplayName("given PC 코디 when 내려받으면 then 최신 파일로 보내고 화면은 사람이 할 것만 순서대로 알린다")
  void pcCodi() throws Exception {
    // given / when
    var response = controller.pcFile();
    String html = Files.readString(Path.of("src/main/resources/templates/" + controller.pcPage() + ".html"));
    // then
    assertThat(response.getHeaders().getLocation()).hasToString("https://example.com/CodiPC.zip",
      "https://example.com/member.apk");
    assertThat(html).containsSubsequence("href=\"/download/codi-pc.zip\"", "압축 풀기", "추가 정보", "실행", "F2R로 로그인", "그다음은 코디가");
  }

  @Test
  @DisplayName("given 내려받기 화면 when 열면 then 받기 단추·화면 조작 권한 설명·아이폰 안내가 있고 로그인 없이 열린다")
  void pageExplainsInstall() throws Exception {
    // given / when
    String html = Files.readString(Path.of("src/main/resources/templates/" + controller.page() + ".html"));
    String security = Files.readString(
        Path.of("src/main/java/f2r/tutor_solution/private_tutor_solution_back/config/SecurityConfig.java"));
    // then
    assertThat(html).contains("href=\"/download/codi.apk\"", "화면을 읽고", "아이폰", "여기까지만 직접", "업데이트");
    assertThat(security).contains("HttpMethod.GET, \"/download/codi\", \"/download/codi.apk\", \"/download/codi-pc\", \"/download/codi-pc.zip\", \"/download/newstart\", \"/download/newstart.apk\").permitAll()");
  }

  @Test
  @DisplayName("given 카페 회원 when 앱을 받으면 then 운영자앱 코디가 아니라 이름이 다른 채무조정 앱을 받는다")
  void memberApp() throws Exception {
    // given / when
    var response = controller.memberFile();
    String html = Files.readString(Path.of("src/main/resources/templates/" + controller.memberPage() + ".html"));
    String home = Files.readString(Path.of("src/main/resources/templates/codi_member_home.html"));
    String phone = Files.readString(Path.of("src/main/resources/templates/codi_phone.html"));
    // then
    assertThat(response.getHeaders().getLocation()).hasToString("https://example.com/member.apk");
    assertThat(html).contains("F2R 채무조정", "href=\"/download/newstart.apk\"").doesNotContain("/download/codi");
    assertThat(home).contains("<title>F2R 채무조정", "href=\"/download/newstart\"").doesNotContain("/download/codi");
    assertThat(phone).contains("href=\"/download/newstart\"").doesNotContain("/download/codi");
  }
}
