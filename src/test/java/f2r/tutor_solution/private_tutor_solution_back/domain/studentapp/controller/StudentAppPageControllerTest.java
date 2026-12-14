package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class StudentAppPageControllerTest {

  @Test
  @DisplayName("given 카카오 공유 키 when 학생 코디 화면을 열면 then 친구 초대용 키(앞뒤 공백 없이)를 넘긴다")
  void studentCodiPageCarriesKakaoKey() {
    // given
    var controller = new StudentAppPageController(" js-key ");
    var model = new ExtendedModelMap();
    // when
    String view = controller.codi(model);
    // then
    assertThat(view).isEqualTo("naesintest/codi");
    assertThat(model.get("kakaoKey")).isEqualTo("js-key");
  }

  @Test
  @DisplayName("given 키 없음 when 학생 코디 화면을 열면 then 빈 키(카카오 SDK를 싣지 않고 공유·복사로 대신)")
  void studentCodiPageWithoutKey() {
    // given
    var controller = new StudentAppPageController(null);
    var model = new ExtendedModelMap();
    // when
    controller.codi(model);
    // then
    assertThat(model.get("kakaoKey")).isEqualTo("");
  }

  @Test
  @DisplayName("given 학생 코디 화면 템플릿 when 바로 시작 버튼을 보면 then 「수능 해설·자료」가 수능 영어 해설 화면으로 연결된다")
  void studentCodiPageLinksCsatExplanation() throws Exception {
    // given
    String html;
    try (InputStream in = getClass().getClassLoader().getResourceAsStream("templates/naesintest/codi.html")) {
      html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    // when
    var link = Jsoup.parse(html).getElementById("scCsat");
    // then
    assertThat(link).isNotNull();
    assertThat(link.attr("href")).isEqualTo("/csat/2027-english");
    assertThat(link.text()).isEqualTo("수능 해설·자료");
  }
}
