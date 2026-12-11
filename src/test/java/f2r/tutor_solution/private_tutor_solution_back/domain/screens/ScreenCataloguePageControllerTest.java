package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

@DisplayName("「전체 기능」 화면 — 화면 목록으로 묶음·검색 칸을 그린다")
class ScreenCataloguePageControllerTest {
  final ScreenCatalogue catalogue = new ScreenCatalogue();
  final ScreenCataloguePageController controller = new ScreenCataloguePageController(catalogue);

  @Test
  @DisplayName("given 강사 when 전체 기능을 열면 then 강사가 열 수 있는 화면만 묶음으로 담고 검색어를 넘긴다")
  void tutorGetsOnlyOpenableScreens() {
    // given
    var model = new ExtendedModelMap();
    // when
    String view = controller.page(new AuthenticatedPrincipal(7L, "t", "TUTOR"), " 오답 ", model);
    // then
    assertThat(view).isEqualTo("dashboard_features");
    assertThat(model.get("query")).isEqualTo("오답");
    @SuppressWarnings("unchecked")
    var sections = (List<ScreenCatalogue.Section>) model.get("sections");
    assertThat(sections).isNotEmpty().allSatisfy(s -> assertThat(s.screens()).allMatch(x -> x.openableBy("TUTOR")));
  }

  @Test
  @DisplayName("given 원장 묶음 when 템플릿을 그리면 then 검색 칸·묶음 제목·열기 링크와 하는 일이 보인다")
  void rendersGroupsSearchAndLinks() {
    // given
    var context = new Context();
    context.setVariable("sections", catalogue.sections("ADMIN"));
    context.setVariable("query", "오답");
    context.setVariable("activeMenu", "features");
    context.setVariable("role", "ADMIN");
    // when
    String html = engine().process("dashboard_features", context);
    // then
    assertThat(html).contains("id=\"featureSearch\"", "value=\"오답\"", ">시험·채점·오답<", ">돈·장부<",
        "href=\"/dashboard/exam-results\"", "학생 시험 결과·오답 (새 응시 기록)", "href=\"/dashboard/features\"",
        "/js/screen_features.js?v=");
    assertThat(html).doesNotContain("th:");
  }

  private static TemplateEngine engine() {
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setTemplateMode(TemplateMode.HTML);
    resolver.setCharacterEncoding("UTF-8");
    var engine = new TemplateEngine();
    engine.setTemplateResolver(resolver);
    engine.addDialect(new LayoutDialect());
    return engine;
  }
}
