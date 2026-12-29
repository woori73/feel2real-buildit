package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class ZeroMathControllerTest {
  private final ZeroMathController controller = new ZeroMathController();

  static Document render(String view, ExtendedModelMap model) {
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    return Jsoup.parse(engine.process(view, new Context(null, model)));
  }

  @Test
  @DisplayName("given 처음부터 수학 화면 when 그리면 then 시작 확인 20문항, 열 회의 단추, 60회 커리큘럼이 있고 1회만 로그인 없는 주소다")
  void rendersList() {
    // given & when
    var page = render(controller.list(), new ExtendedModelMap());
    // then
    assertThat(page.select(".qz > li").eachAttr("data-no")).hasSize(20).doesNotHaveDuplicates();
    assertThat(page.select(".pl ol li")).hasSize(50);
    var names = page.select(".hm b").stream().map(b -> b.ownText()).toList();
    assertThat(names).containsExactlyElementsOf(ZeroMathController.LESSONS);
    var links = page.select(".hm .go a").eachAttr("href");
    assertThat(links).hasSize(20).doesNotHaveDuplicates();
    assertThat(links.subList(0, 2)).containsExactly("/study/high/zero/1", "/study/high/zero/1/sheet.pdf");
    assertThat(links.subList(2, 20)).allSatisfy(h -> assertThat(h).startsWith("/wiki/high-zero/"));
    assertThat(page.text()).doesNotContain("예시", "노베", "포인트");
  }

  @Test
  @DisplayName("given 열 회 when 보는 화면을 그리면 then 영상, 첫 그림, 학습지 파일이 모두 있고 다음 회로 이어진다")
  void rendersEveryWatchPage() throws Exception {
    for (int no = 1; no <= ZeroMathController.LESSONS.size(); no++) {
      // given
      var model = new ExtendedModelMap();
      // when
      var page = render(controller.watch(no, model), model);
      // then
      String base = (no == 1 ? "/study/high/zero/" : "/wiki/high-zero/") + no;
      assertThat(page.select("h1").text()).isEqualTo("처음부터 수학 " + no + "회 " + ZeroMathController.LESSONS.get(no - 1));
      assertThat(page.select("video").attr("src")).isEqualTo(base + "/video.mp4");
      assertThat(new ClassPathResource("static" + page.select("video").attr("poster")).exists()).isTrue();
      assertThat(page.select(".dl a").eachAttr("href")).containsExactly(base + "/sheet.pdf");
      assertThat(page.select(".nx a").eachAttr("href")).hasSize(no == 10 ? 1 : 2).contains("/study/high/zero#lessons");
      if (no < 10) assertThat(page.select(".nx a").eachAttr("href")).contains("/wiki/high-zero/" + (no + 1));
      assertThat(controller.video(no).getBody().contentLength()).isGreaterThan(1_000_000);
      var sheet = controller.sheet(no);
      assertThat(sheet.getBody().contentLength()).isGreaterThan(100_000);
      assertThat(sheet.getHeaders().getContentDisposition().getFilename())
          .isEqualTo("처음부터 수학 " + no + "회 " + ZeroMathController.LESSONS.get(no - 1) + ".pdf");
    }
    assertThat(controller.start().getBody().contentLength()).isGreaterThan(100_000);
    assertThat(controller.firstWatch(new ExtendedModelMap())).isEqualTo("public/study/high_watch");
    assertThat(controller.firstSheet().getBody()).isEqualTo(controller.sheet(1).getBody());
  }

  @Test
  @DisplayName("given 휴대폰 재생기의 부분 요청 when 영상을 받으면 then 206으로 요청한 부분만 보낸다")
  void servesVideoRange() throws Exception {
    // given
    var mvc = MockMvcBuilders.standaloneSetup(controller).build();
    long size = new ClassPathResource("highzero/1.mp4").contentLength();
    // when & then
    mvc.perform(get("/study/high/zero/1/video.mp4").header("Range", "bytes=1000-1999"))
        .andExpect(status().isPartialContent())
        .andExpect(content().contentType("video/mp4"))
        .andExpect(header().string("Content-Range", "bytes 1000-1999/" + size))
        .andExpect(header().longValue("Content-Length", 1000));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 11, 99})
  @DisplayName("given 없는 회 when 열면 then 404")
  void unknownLesson(int no) {
    // when & then
    assertThatThrownBy(() -> controller.watch(no, new ExtendedModelMap())).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.video(no)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.sheet(no)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
  }
}
