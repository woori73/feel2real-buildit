package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ExtendedModelMap;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.springframework.web.server.ResponseStatusException;

class WeeklyQrControllerTest {
  private final f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudySheets sheets =
      org.mockito.Mockito.mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudySheets.class);
  private final WeeklyQrController controller = new WeeklyQrController(sheets);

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
    assertThat(page.path("items").size()).isEqualTo(6);
    assertThat(model.get("first")).isEqualTo(0);
  }

  @Test
  @DisplayName("문항 QR을 찍어도 채점표가 있는 쪽이면 그 쪽 채점으로 이어진다")
  void linksToMarking() throws Exception {
    // given
    org.mockito.Mockito.when(sheets.has("1-1-so2")).thenReturn(true);
    var ready = new ExtendedModelMap();
    var none = new ExtendedModelMap();
    // when
    controller.page("1-1-so2-5", ready);
    controller.page("1-1-ma1", none);
    // then
    assertThat(ready.get("sheet")).isEqualTo("1-1-so2");
    assertThat(none.get("sheet")).isNull();
  }

  @Test
  @DisplayName("문항 QR은 그 문항부터 연다")
  void opensQuestion() throws Exception {
    // given
    var model = new ExtendedModelMap();
    // when
    controller.page("1-1-so2-5", model);
    // then
    assertThat(model.get("first")).isEqualTo(3);
  }

  @Test
  @DisplayName("문제지와 해설지를 이름이 붙은 PDF로 내려 준다")
  void downloadsPdf() throws Exception {
    // when
    var question = controller.download("1-1", "question");
    var answer = controller.download("1-1", "answer");
    // then
    assertThat(question.getBody().contentLength()).isGreaterThan(100_000);
    assertThat(question.getHeaders().getContentType()).hasToString("application/pdf");
    assertThat(question.getHeaders().getContentDisposition().getFilename()).isEqualTo("F2R 주간지 예비 고1 시즌 1 · 1호 문제지.pdf");
    assertThat(answer.getHeaders().getContentDisposition().getFilename()).endsWith("정답과 해설.pdf");
  }

  @ParameterizedTest
  @ValueSource(strings = {"1-99/question", "1-1/teacher", "1-1-ma1/question", "../question"})
  @DisplayName("없는 PDF는 404")
  void unknownPdf(String path) {
    // given
    String[] p = path.split("/(?=[^/]+$)");
    // when & then
    assertThatThrownBy(() -> controller.download(p[0], p[1])).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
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
  @ValueSource(strings = {"1-99", "1-1-ma9", "1-1-zz1", "1-1-ma1-9", "1-1-so1-4", "..", "1-1-ma1.json", "x"})
  @DisplayName("없는 호·쪽과 이상한 주소는 404")
  void unknownIsNotFound(String code) {
    // given
    var model = new ExtendedModelMap();
    // when & then
    assertThatThrownBy(() -> controller.page(code, model)).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
  }

  @ParameterizedTest
  @CsvSource({"1-1,140", "1-2,110", "1-3,110", "1-4,110", "1-5,110", "1-6,110"})
  @DisplayName("모든 문항에 장면과 소리 파일이 있고 시각이 앞에서 뒤로 간다")
  void lectureFilesExist(String issue, int count) throws Exception {
    // given
    var model = new ExtendedModelMap();
    controller.page(issue, model);
    int lectures = 0;
    // when
    for (var entry : ((JsonNode) model.get("issue")).path("pages").properties()) {
      for (JsonNode question : entry.getValue().path("items")) {
        String no = question.path("no").asText();
        assertThat(question.path("html").asText()).as(entry.getKey() + "-" + no).isNotBlank();
        lectures++;
        // then
        assertThat(new ClassPathResource("static/video/weekly/" + issue + "/" + entry.getKey() + "-" + no + ".m4a").exists()).isTrue();
        double before = -1;
        assertThat(question.path("lecture").size()).as(entry.getKey() + "-" + no).isGreaterThan(2);
        for (JsonNode line : question.path("lecture")) {
          assertThat(line.path("at").asDouble()).isGreaterThan(before);
          before = line.path("at").asDouble();
          assertThat(line.path("show").asText()).as(entry.getKey() + "-" + no).isNotBlank();
        }
      }
    }
    assertThat(lectures).isEqualTo(count);
  }

  @Test
  @DisplayName("쪽 화면에는 인강과 해설이, 호 화면에는 미리 보기와 내려받기가 나온다")
  void rendersTemplates() throws Exception {
    // given
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    for (String subject : new String[] {"ko", "en", "ma", "so", "sc"}) {
      for (int day = 1; day <= 5; day++) {
        assertThat(render(engine, "1-1-" + subject + day)).contains("정답", "id=\"stage\"", "id=\"steps\"", "F2R_logo_pure.svg");
      }
    }
    // when
    String third = render(engine, "1-1-en1-3");
    String index = render(engine, "1-1");
    // then
    assertThat(third).contains("data-first=\"2\"", "/video/weekly/1-1/en1-3.m4a", "data-at=", "data-show=\"", "인강 보기", "풀이 순서");
    assertThat(index).contains("href=\"/study/w/1-1-sc5\"", "href=\"/wiki/weekly/1-1/question.pdf\"", "href=\"/wiki/weekly/1-1/answer.pdf\"",
        "/images/weekly/1-1/p9.webp", "로그인하면 문제지와 해설지 전체를 무료로 받습니다", "샘플");
    for (int page = 1; page <= 9; page++) {
      assertThat(new ClassPathResource("static/images/weekly/1-1/p" + page + ".webp").exists()).isTrue();
    }
  }

  @ParameterizedTest
  @CsvSource({"1-2,2호,1월 11일 ~ 1월 16일", "1-3,3호,1월 18일 ~ 1월 23일", "1-4,4호,1월 25일 ~ 1월 30일", "1-5,5호,2월 1일 ~ 2월 6일",
      "1-6,6호,2월 8일 ~ 2월 13일"})
  @DisplayName("2호부터 6호까지 스물다섯 쪽과 미리 보기, 문제지와 해설지가 모두 열린다")
  void rendersLaterIssues(String issue, String name, String period) throws Exception {
    // given
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    // when
    String index = render(engine, issue);
    String combined = render(engine, issue + "-so1-3");
    // then
    for (String subject : new String[] {"ko", "en", "ma", "so", "sc"}) {
      for (int day = 1; day <= 5; day++) {
        assertThat(index).contains("href=\"/study/w/" + issue + "-" + subject + day + "\"");
        assertThat(render(engine, issue + "-" + subject + day)).contains("정답과 해설", "풀이 순서");
      }
    }
    assertThat(index).contains(name, period);
    assertThat(combined).contains("3·4번", "data-first=\"2\"");
    for (int page = 1; page <= 10; page++) {
      assertThat(index).contains("/images/weekly/" + issue + "/p" + page + ".webp");
      assertThat(new ClassPathResource("static/images/weekly/" + issue + "/p" + page + ".webp").exists()).isTrue();
    }
    assertThat(controller.download(issue, "question").getBody().contentLength()).isGreaterThan(100_000);
    assertThat(controller.download(issue, "answer").getBody().contentLength()).isGreaterThan(100_000);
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
