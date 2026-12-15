package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.hitreport.HitReports;
import java.util.List;
import nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** 홈 「적중 리포트」 칸(원장 확정 2026-12-15): 공개한 리포트가 1건 이상일 때만 쇼츠 아래에 보인다. */
class LandingCodiHitReportTemplateTest {

  private static final HitReports.PublicCard CARD = new HitReports.PublicCard(
      7L, "가나중 1학년 2026년 2학기 기말 영어", "가나 학원", "18/20 · 90.0%", "/hit-reports/7");

  @Test
  @DisplayName("given 공개 리포트 1건 when 홈을 그리면 then 쇼츠 칸 뒤에 적중 리포트 칸이 학교·적중률·링크와 함께 보인다")
  void givenPublished_whenRendered_thenSectionAfterShorts() {
    // given
    var cards = List.of(CARD);
    // when
    String html = render("public/landing_codi", "hitReports", cards);
    // then
    assertThat(html).contains("id=\"hit-reports\"", "가나중 1학년 2026년 2학기 기말 영어", "가나 학원", "18/20 · 90.0%",
        "href=\"/hit-reports/7\"", "href=\"/hit-reports\"");
    assertThat(html.indexOf("id=\"how\"")).isLessThan(html.indexOf("id=\"hit-reports\""));
    assertThat(html.indexOf("id=\"hit-reports\"")).isLessThan(html.indexOf("id=\"tech\""));
  }

  @Test
  @DisplayName("given 공개 리포트 없음 when 홈을 그리면 then 적중 리포트 칸을 숨긴다")
  void givenNone_whenRendered_thenSectionHidden() {
    // given / when
    String empty = render("public/landing_codi", "hitReports", List.of());
    String missing = render("public/landing_codi", "unused", null);
    // then
    assertThat(empty).doesNotContain("id=\"hit-reports\"");
    assertThat(missing).doesNotContain("id=\"hit-reports\"");
  }

  @Test
  @DisplayName("given 공개 목록 when 목록 화면을 그리면 then 색인 가능(noindex 없음)한 제목·설명과 카드가 보이고, 비면 안내만 보인다")
  void givenPublicList_whenRendered_thenIndexableCards() {
    // given / when
    String html = render("hit-reports/public-list", "cards", List.of(CARD));
    String empty = render("hit-reports/public-list", "cards", List.of());
    // then
    assertThat(html).contains("<title>학교별 적중 리포트", "name=\"description\"", "href=\"/hit-reports/7\"", "18/20 · 90.0%")
        .doesNotContain("noindex");
    assertThat(empty).contains("아직 공개된 적중 리포트가 없습니다.").doesNotContain("/hit-reports/7");
  }

  private static String render(String template, String name, Object value) {
    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setTemplateMode(TemplateMode.HTML);
    resolver.setCharacterEncoding("UTF-8");
    TemplateEngine engine = new TemplateEngine();
    engine.setTemplateResolver(resolver);
    engine.addDialect(new LayoutDialect());
    Context context = new Context();
    context.setVariable(name, value);
    return engine.process(template, context);
  }
}
