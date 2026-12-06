package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("로그인·가입 화면(/auth/google) — Google·카카오·네이버 세 가지 로그인")
class GoogleEntryLoginOptionsTest {

  @Test
  @DisplayName("given 가입 화면 템플릿 when 읽기 then 네이버 로그인 버튼이 공용 로그인 창과 같은 시작점과 스크립트로 있다")
  void googleEntryOffersNaver() throws Exception {
    // given
    Path template = Path.of("src/main/resources/templates/auth/google-entry.html");

    // when
    String html = Files.readString(template, StandardCharsets.UTF_8);

    // then
    assertThat(html).contains("_google_quick", "_kakao_quick", "href=\"/auth/naver/start\"", "data-naver-login",
        "네이버 로그인", "/js/naver_login.js");
  }
}
