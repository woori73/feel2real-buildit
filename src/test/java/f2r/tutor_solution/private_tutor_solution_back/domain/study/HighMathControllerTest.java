package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class HighMathControllerTest {
  private final HighMathController controller = new HighMathController();

  @Test
  @DisplayName("given 단원 목록 when 화면을 그리면 then 세 과목 열 단원의 받기 단추가 있고 첫 단원만 로그인 없는 주소다")
  void rendersList() {
    // given
    var model = new ExtendedModelMap();
    String view = controller.list(model);
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    // when
    var page = Jsoup.parse(engine.process(view, new Context(null, model)));
    // then
    assertThat(page.select("h2").eachText()).containsExactly("대수", "미적분Ⅰ", "확률과 통계");
    var links = page.select(".go a").eachAttr("href");
    assertThat(links).hasSize(30).doesNotHaveDuplicates();
    assertThat(page.select("#first .go a").eachAttr("href")).containsExactly("/study/high/math/explog/question.pdf",
        "/study/high/math/explog/answer.pdf", "/study/high/math/explog/again.pdf");
    assertThat(links.subList(3, 30)).allSatisfy(h -> assertThat(h).startsWith("/wiki/high-math/"));
    assertThat(page.select(".look")).hasSize(1);
    assertThat(page.select("a.vd").eachAttr("href")).containsExactly("/study/high/math/explog/video", "/wiki/high-math/trig/video",
        "/wiki/high-math/seq/video", "/wiki/high-math/limit1/video");
  }

  @Test
  @DisplayName("given 전략 영상이 있는 단원 when 보는 화면을 그리면 then 영상, 첫 그림, 세 자료가 있고 영상 없는 단원은 404")
  void rendersStrategyVideo() throws IOException {
    for (String code : HighMathController.VIDEOS) {
      // given
      var model = new ExtendedModelMap();
      // when
      var page = ZeroMathControllerTest.render(controller.watch(code, model), model);
      // then
      String base = ("explog".equals(code) ? "/study/high/math/" : "/wiki/high-math/") + code;
      assertThat(page.select("video").attr("src")).isEqualTo(base + "/video.mp4");
      assertThat(new org.springframework.core.io.ClassPathResource("static" + page.select("video").attr("poster")).exists()).isTrue();
      assertThat(page.select(".dl a").eachAttr("href")).containsExactly(base + "/question.pdf", base + "/answer.pdf", base + "/again.pdf");
      assertThat(controller.video(code).getBody().contentLength()).isGreaterThan(1_000_000);
    }
    assertThat(controller.freeWatch(new ExtendedModelMap())).isEqualTo("public/study/high_watch");
    assertThat(controller.freeVideo().getBody()).isEqualTo(controller.video("explog").getBody());
    assertThatThrownBy(() -> controller.video("diff")).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
  }

  @Test
  @DisplayName("given 모든 단원 when 세 종류를 받으면 then 한글 이름이 붙은 PDF가 나온다")
  void downloadsEveryFile() throws IOException {
    // given
    for (var group : HighMathController.GROUPS) {
      for (var unit : group.units()) {
        for (var kind : HighMathController.KINDS.entrySet()) {
          // when
          var file = controller.member(unit.code(), kind.getKey());
          // then
          assertThat(file.getBody().contentLength()).as(unit.code() + kind.getKey()).isGreaterThan(50_000);
          assertThat(file.getHeaders().getContentType()).hasToString("application/pdf");
          assertThat(file.getHeaders().getContentDisposition().getFilename())
              .isEqualTo("고3 수학 " + unit.name() + " " + kind.getValue() + ".pdf");
        }
      }
    }
    assertThat(controller.free("again").getHeaders().getContentDisposition().getFilename())
        .isEqualTo("고3 수학 지수함수와 로그함수 비슷한 문제.pdf");
  }

  @ParameterizedTest
  @CsvSource({"unknown,question", "trig,teacher", "../weekly,question"})
  @DisplayName("given 없는 단원이나 종류 when 받으면 then 404")
  void unknownFile(String unit, String kind) {
    // when & then
    assertThatThrownBy(() -> controller.member(unit, kind)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
  }
}
