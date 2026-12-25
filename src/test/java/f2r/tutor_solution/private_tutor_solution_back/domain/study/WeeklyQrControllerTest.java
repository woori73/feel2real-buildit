package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ExtendedModelMap;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.springframework.web.server.ResponseStatusException;

class WeeklyQrControllerTest {
  private final WeeklyQrController controller = new WeeklyQrController();

  @Test
  @DisplayName("쪽 주소는 그 쪽의 해설을 연다")
  void opensPage() throws Exception {
    // given
    var model = new ExtendedModelMap();
    // when
    String view = controller.page("1-1-ma1", model);
    // then
    assertThat(view).isEqualTo("public/study/weekly_page");
    JsonNode page = (JsonNode) model.get("page");
    assertThat(page.path("subject").asText()).isEqualTo("수학");
    assertThat(page.path("html").asText()).contains("정답 8");
  }

  @Test
  @DisplayName("호 주소는 다섯 과목 × 다섯 요일의 목록을 연다")
  void opensIndex() throws Exception {
    // given
    var model = new ExtendedModelMap();
    // when
    String view = controller.page("1-1", model);
    // then
    assertThat(view).isEqualTo("public/study/weekly_index");
    assertThat(((JsonNode) model.get("issue")).path("pages").size()).isEqualTo(25);
  }

  @ParameterizedTest
  @ValueSource(strings = {"1-99", "1-1-ma9", "1-1-zz1", "..", "1-1-ma1.json", "x"})
  @DisplayName("없는 호·쪽과 이상한 주소는 404")
  void unknownIsNotFound(String code) {
    // given
    var model = new ExtendedModelMap();
    // when & then
    assertThatThrownBy(() -> controller.page(code, model)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
  }

  @Test
  @DisplayName("칠판 인강이 있는 쪽은 문항마다 소리 파일이 있고 글씨 시각이 앞에서 뒤로 간다")
  void lectureFilesExist() throws Exception {
    // given
    var model = new ExtendedModelMap();
    controller.page("1-1", model);
    int lectures = 0;
    // when
    for (var entry : ((JsonNode) model.get("issue")).path("pages").properties()) {
      int no = 0;
      for (JsonNode question : entry.getValue().path("lecture")) {
        no++;
        lectures++;
        // then
        assertThat(new ClassPathResource("static/video/weekly/1-1/" + entry.getKey() + "-" + no + ".m4a").exists()).isTrue();
        double before = -1;
        for (JsonNode line : question) {
          assertThat(line.path("at").asDouble()).isGreaterThan(before);
          before = line.path("at").asDouble();
        }
      }
    }
    assertThat(lectures).isEqualTo(20);
  }

  @Test
  @DisplayName("화면에는 해설이 나오고 인강이 있는 쪽에만 칠판이 나온다")
  void rendersTemplates() throws Exception {
    // given
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    for (String subject : new String[] {"ko", "en", "ma", "so", "sc"}) {
      for (int day = 1; day <= 5; day++) assertThat(render(engine, "1-1-" + subject + day)).contains("정답");
    }
    // when
    String maths = render(engine, "1-1-ma3");
    String korean = render(engine, "1-1-ko1");
    String index = render(engine, "1-1");
    // then
    assertThat(maths).contains("id=\"board\"", "/video/weekly/1-1/ma3-4.m4a", "정답 17", "data-at=");
    assertThat(korean).contains("정답").doesNotContain("id=\"board\"", "weekly_qr.js");
    assertThat(index).contains("href=\"/study/w/1-1-sc5\"", "칠판 인강");
  }

  private String render(SpringTemplateEngine engine, String code) throws Exception {
    var model = new ExtendedModelMap();
    String view = controller.page(code, model);
    var context = new Context();
    context.setVariables(model);
    String html = engine.process(view, context);
    String out = System.getenv("WEEKLY_QR_OUT");
    if (out != null) java.nio.file.Files.writeString(java.nio.file.Path.of(out, code + ".html"), html);
    return html;
  }
}
