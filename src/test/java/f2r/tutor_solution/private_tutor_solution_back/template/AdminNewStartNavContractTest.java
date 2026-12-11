package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * ADMIN topnav "새출발" 메뉴 + 새출발 관리 화면 계약. 관리자 화면 전체가 공유하는
 * {@code _admin_topnav} fragment에 새 메뉴가 기존 패턴(admin-nav-link + activeMenu)으로
 * 추가됐는지, 새출발 관리 화면이 기존 ADMIN 레이아웃을 재사용하는지 실제 Thymeleaf 렌더로 검증한다.
 */
@DisplayName("ADMIN 새출발 진입 계약")
class AdminNewStartNavContractTest {

  private static TemplateEngine engine() {
    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setTemplateMode(TemplateMode.HTML);
    resolver.setCharacterEncoding("UTF-8");
    TemplateEngine engine = new TemplateEngine();
    engine.setTemplateResolver(resolver);
    engine.addDialect(new LayoutDialect());
    return engine;
  }

  private static String render(String view, String activeMenu) {
    Context context = new Context();
    context.setVariable("activeMenu", activeMenu);
    return engine().process(view, context);
  }

  @Test
  @DisplayName("ADMIN topnav의 「전체 기능」과 화면 목록에 새출발 관리(/admin/newstart)와 기존 ADMIN 화면이 모두 있다")
  void topnavHasNewStartMenu() {
    String html = render("admin/dashboard", "dashboard");

    // 상단에는 「전체 기능」 버튼, 새출발·학생·회원·랜딩은 그 화면(화면 목록)에서 연다.
    assertThat(html).contains("href=\"/dashboard/features\"");
    assertThat(html).contains("admin-nav-link");
    assertThat(html).contains("href=\"/easy\"");
    var paths = new f2r.tutor_solution.private_tutor_solution_back.domain.screens.ScreenCatalogue().screens().stream()
        .map(s -> s.path()).toList();
    assertThat(paths).contains("/admin/newstart", "/admin/students", "/admin/members", "/admin/landing");
  }

  @Test
  @DisplayName("새출발 관리 화면이 기존 ADMIN 레이아웃으로 렌더되고 최소 구성을 갖는다")
  void newstartAdminPageRenders() {
    String html = render("admin/newstart", "newstart");

    assertThat(html).contains("새출발 관리");
    assertThat(html).contains("href=\"/newstart/chat\"");
    assertThat(html).contains("회원 채팅");
    assertThat(html).contains("href=\"/newstart\"");
    assertThat(html).contains("서비스 화면 보기");
    assertThat(html).contains("admin-nav");           // 공통 topnav 재사용
    assertThat(html).doesNotContain("th:replace");    // fragment 치환 완료
  }
}
