package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.WebMvcConfig;
import java.lang.reflect.Method;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;

/**
 * 새 화면(@GetMapping 화면·WebMvcConfig 뷰)을 만들면 화면 목록(screens/screen-catalogue.json)에 넣거나,
 * 아래 ALLOWED에 이유와 함께 적어야 한다. 그래야 「전체 기능」과 코디 화면 찾기에서 빠지지 않는다.
 */
@DisplayName("화면 목록 — 모든 화면은 목록에 있거나 이유가 적힌 예외다")
class ScreenCatalogueCoverageTest {

  /** 목록에 넣지 않는 화면(패턴) → 이유. 공개 홍보·로그인·주소가 바뀌는 상세·옛 화면·리다이렉트만. */
  static final Map<String, String> ALLOWED = new LinkedHashMap<>();

  static {
    String publicPage = "로그인 없이 보는 공개 소개·홍보 화면(관리 기능 아님)";
    String detail = "목록 화면에서 항목을 눌러 여는 상세 화면(주소에 번호·코드가 들어감)";
    String redirect = "다른 화면으로 넘기는 주소";
    String auth = "로그인·가입·연결 절차 화면";
    String legacy = "옛 화면(메뉴에 없음, URL만 유지)";
    for (String p : List.of("/", "/old-home", "/academies", "/academy-posts", "/community", "/community/**", "/analyzes",
        "/analyzes/**", "/academies/**", "/lessons", "/lessons/*/community", "/chart", "/chart/**", "/choonggi", "/choonggi/journey",
        "/choonggi/vlog/**", "/choonggi/{section:vlog|gamer|india|about}", "/newstart", "/newstart/**", "/wemade/**",
        "/csat/**", "/naesintest/pre-high/**", "/exam-analysis", "/exam-security", "/exam-service",
        "/exam-service/**", "/faq", "/policies", "/policies/**", "/privacy", "/study", "/study/**", "/codi/consult",
        "/admissions/guide", "/admissions/articles", "/admissions/articles/**", "/subdomain-home", "/exam",
        "/wiki/learning", "/wiki/learning/**", "/wiki/board/**", "/wiki/posts/**", "/testprep/guide", "/testprep/ibt-info", "/lms/*",
        "/lms/*/courses/*", "/lms/*/cart", "/lms/*/checkout", "/download/codi", "/download/codi-pc", "/download/newstart", "/download/newstart-hands"))
      ALLOWED.put(p, publicPage);
    for (String p : List.of("/register", "/signin/**", "/account/password-change", "/admin/login", "/auth/**",
        "/mcp/oauth/authorize", "/s/**", "/t/*", "/j/*", "/codi/agent/connect", "/codi/agent/**", "/admin/sns/accounts/callback", "/teacher/instagram/connect", "/teacher/instagram/callback",
        "/admin/newstart/cafe/callback", "/pay/**", "/parent-notices/read/*", "/hit-reports/share/*", "/r/*", "/i/*"))
      ALLOWED.put(p, auth);
    for (String p : List.of("/tutor/lesson/*", "/tutor/lessons/*/students", "/tutor/academy/posts/*", "/dashboard/student-invites/*",
        "/dashboard/hit-reports/*", "/easy/billing/send/*", "/easy/billing/demo/*", "/admin/academies/*/builder",
        "/admin/academies/*/preview", "/choonggi/admin/**", "/codi/work-screen/*", "/codi/inbox/*/**", "/wiki/questions/*",
        "/dashboard/worksheets/view", "/naesintest/school/*", "/naesintest/run", "/naesintest/review", "/naesintest/app/run",
        "/naesintest/app/tp-run", "/naesintest/app/sat-run", "/naesintest/app/tp-review", "/testprep/run", "/testprep/sat/run",
        "/testprep/review", "/lms/*/lecture/*", "/lms/*/review/*", "/lms/*/my", "/lms/*/manage", "/lms/*/contents",
        "/lms/*/midterm-live", "/admin/sns/*", "/admin/landing/preview", "/academies/*/preview", "/designcraft",
        "/builder/entry", "/tutor/academy/preview", "/tutor/academy/editor", "/help/academycraft/*"))
      ALLOWED.put(p, detail);
    for (String p : List.of("/naesintest/app/codi", "/easy/student", "/my/profile", "/academycraft", "/academycraft/", "/conversation/dashboard",
        "/conversation/dashboard.html", "/tutor/conversations/*", "/program/intro", "/program/notice", "/grammar-items/",
        "/easy/evidence", "/wemade/login"))
      ALLOWED.put(p, redirect);
    ALLOWED.put("/error", "오류 안내 화면(스프링 기본)");
    ALLOWED.put("/dashboard/exam-results/*/review",
        "시험 결과 한 건의 함께 점검 화면(#1693) — 「학생 시험 결과·오답」 목록에서 오답 번호를 눌러 들어감");
    ALLOWED.put("/easy/exam-security/lens", "시연 전용 화면(시험 보안 검사대 시연)");
    for (String p : List.of("/stdt_dashboard", "/tutor_dashboard", "/exam_review", "/conversation/**", "/wiki/analysis",
        "/wiki/originals", "/wiki/archive", "/wiki/questions", "/admin/analyzes", "/admin/wiki-originals", "/admin/wiki-analysis",
        "/tutor/conversation/chat.html", "/tutor/conversation/materials.html",
        "/testprep/practice", "/testprep/vocab", "/testprep/sat", "/testprep/sat/start", "/testprep/toeic"))
      ALLOWED.put(p, legacy);
  }

  @Test
  @DisplayName("given 모든 컨트롤러 화면과 뷰 주소 when 목록·예외와 맞추면 then 빠진 화면이 없다")
  void everyPageIsCataloguedOrAllowed() throws Exception {
    // given
    Set<String> pages = new TreeSet<>(controllerPages());
    pages.addAll(viewControllerPages());

    // when
    List<String> missing = missing(pages);

    // then
    assertThat(pages).as("scan sanity").contains("/dashboard", "/dashboard/exam-results", "/admin/student-roster");
    assertThat(missing).as("screen-catalogue.json에 넣거나 ScreenCatalogueCoverageTest.ALLOWED에 이유를 적으세요").isEmpty();
  }

  @Test
  @DisplayName("given 화면 목록 when 주소를 보면 then 예외 목록과 겹치지 않는다(목록에 있으면 예외일 필요가 없다)")
  void catalogueAndAllowlistDoNotOverlap() {
    // given
    var paths = new ScreenCatalogue().screens().stream().map(ScreenCatalogue.Screen::path).toList();
    // when / then
    assertThat(paths).doesNotContainAnyElementsOf(ALLOWED.keySet());
  }

  /** 목록에도 예외에도 없는 화면 주소. */
  static List<String> missing(Collection<String> pages) {
    Set<String> catalogued = new HashSet<>();
    new ScreenCatalogue().screens().forEach(s -> catalogued.add(s.path()));
    AntPathMatcher matcher = new AntPathMatcher();
    return pages.stream()
        .filter(p -> !catalogued.contains(p))
        .filter(p -> ALLOWED.keySet().stream().noneMatch(a -> a.equals(p) || matcher.match(a, p.replaceAll("\\{[^/]*}", "x"))))
        .toList();
  }

  static Set<String> controllerPages() throws Exception {
    var scanner = new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
    Set<String> out = new TreeSet<>();
    for (var bean : scanner.findCandidateComponents("f2r.tutor_solution.private_tutor_solution_back")) {
      Class<?> type = Class.forName(bean.getBeanClassName());
      if (AnnotatedElementUtils.hasAnnotation(type, ResponseBody.class)) continue;
      var root = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
      List<String> prefixes = root == null || root.path().length == 0 ? List.of("") : List.of(root.path());
      for (Method m : type.getDeclaredMethods()) {
        var mapping = AnnotatedElementUtils.findMergedAnnotation(m, RequestMapping.class);
        if (mapping == null || AnnotatedElementUtils.hasAnnotation(m, ResponseBody.class)) continue;
        boolean get = mapping.method().length == 0 || Arrays.asList(mapping.method()).contains(RequestMethod.GET);
        if (!get || !isView(m.getReturnType())) continue;
        String[] paths = mapping.path().length == 0 ? new String[] {""} : mapping.path();
        for (String prefix : prefixes) for (String path : paths) out.add(prefix + path);
      }
    }
    return out;
  }

  private static boolean isView(Class<?> type) {
    return type == String.class || type == Object.class || type == ModelAndView.class;
  }

  static Set<String> viewControllerPages() {
    Set<String> out = new TreeSet<>();
    var registry = new ViewControllerRegistry(new org.springframework.context.support.StaticApplicationContext()) {
      @Override
      public ViewControllerRegistration addViewController(String path) {
        out.add(path);
        return super.addViewController(path);
      }
    };
    new WebMvcConfig(null, null).addViewControllers(registry);
    return out;
  }

  @Test
  @DisplayName("given 목록에 없는 새 관리 화면 주소 when 빠진 화면을 찾으면 then 그 주소가 잡힌다")
  void detectsAnUncataloguedPage() {
    // given
    var pages = List.of("/dashboard/exam-results", "/dashboard/brand-new-feature");
    // when
    var missing = missing(pages);
    // then
    assertThat(missing).containsExactly("/dashboard/brand-new-feature");
  }
}
