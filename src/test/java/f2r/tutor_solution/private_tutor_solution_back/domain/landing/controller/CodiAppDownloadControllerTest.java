package f2r.tutor_solution.private_tutor_solution_back.domain.landing.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodiAppDownloadControllerTest {
  private final CodiAppDownloadController controller = new CodiAppDownloadController("https://example.com/codi.apk", "https://example.com/CodiPC.zip",
      "https://example.com/member.apk", "https://example.com/hands.apk");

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
    assertThat(security).contains("HttpMethod.GET, \"/download/codi\", \"/download/codi.apk\", \"/download/codi-pc\", \"/download/codi-pc.zip\", \"/download/newstart\", \"/download/newstart.apk\", \"/download/newstart-hands\", \"/download/newstart-hands.apk\").permitAll()");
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
    assertThat(phone).contains("href=\"/download/newstart-hands\"").doesNotContain("/download/codi");
  }

  @Test
  @DisplayName("given 구글이 설치를 막는 휴대폰 when 설치 안내를 보면 then 앱 검사를 일시중지하는 단계가 설치 앞에 있고 다음 날 다시 켜진다고 알려 준다")
  void playProtectSteps() throws Exception {
    // given / when
    for (String page : new String[] {"newstart_hands_download", "codi_download"}) {
      String html = Files.readString(Path.of("src/main/resources/templates/public/" + page + ".html"));
      // then
      assertThat(html).containsSubsequence("<b>일시중지</b>를 고릅니다", "다음 날 저절로 다시 켜집니다", "<b>설치</b>를 누릅니다", "로그인합니다");
    }
  }

  @Test
  @DisplayName("given 코디 손을 원하는 회원 when 받으면 then 기본 앱과 다른 파일이고 기본 앱에는 접근성 권한이 없다")
  void handsAppIsSeparate() throws Exception {
    // given / when
    String basic = Files.readString(Path.of("src/main/resources/templates/" + controller.memberPage() + ".html"));
    String hands = Files.readString(Path.of("src/main/resources/templates/" + controller.memberHandsPage() + ".html"));
    String manifest = Files.readString(Path.of("mobile/codi/android/app/src/member/AndroidManifest.xml"));
    // then
    assertThat(controller.memberHandsFile().getHeaders().getLocation()).hasToString("https://example.com/hands.apk");
    assertThat(basic).contains("href=\"/download/newstart-hands\"", "<b>앱 검사</b>", "켜 둔 채로").doesNotContain("일시중지", "화면 조작 권한", "newstart-hands.apk");
    assertThat(hands).contains("href=\"/download/newstart-hands.apk\"", "화면 조작 권한", "위에 그대로 설치").doesNotContain("/download/newstart.apk");
    assertThat(manifest).contains("android:name=\".CodiHands\" tools:node=\"remove\"");
  }

  @Test
  @DisplayName("세 앱의 설치 안내가 삼성 「보안 위험 자동 차단」을 끄고 다시 켜는 법을 알려 준다")
  void samsungAutoBlocker() throws Exception {
    for (String page : new String[] {"newstart_download", "newstart_hands_download", "codi_download"}) {
      // given
      Path file = Path.of("src/main/resources/templates/public/" + page + ".html");

      // when
      String html = Files.readString(file);

      // then: 설치할 때와 업데이트할 때 모두 알려 주고, 끝나면 다시 켜게 한다.
      assertThat(html).as(page).containsSubsequence(
          "출처를 알 수 없는 앱", "보안 및 개인정보 보호", "보안 위험 자동 차단", "다시 켜세요", "로그인합니다", "업데이트가 막히면", "다시 켜세요");
    }
  }
}
