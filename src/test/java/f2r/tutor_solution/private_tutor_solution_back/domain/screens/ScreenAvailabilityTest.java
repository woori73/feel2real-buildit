package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.stereotype.Controller;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.servlet.mvc.ParameterizableViewController;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * 화면 목록은 지금 서버에 처리기가 있는 화면만 내준다(2026-12-13 코디 앱 「열기」 → 오류 화면 사고).
 */
@DisplayName("화면 목록 — 지금 서버에 처리기가 있는 화면만 코디·전체 기능에 내준다")
class ScreenAvailabilityTest {

  static final String APPROVALS = "/academy/enrolled-approvals";

  @Controller
  static class FakePages {
    @GetMapping("/dashboard/exam-results")
    String results() { return "x"; }

    @PostMapping("/academy/enrolled-approvals")
    String postOnly() { return "x"; }
  }

  @Test
  @DisplayName("given 실제 처리기 매핑(컨트롤러 GET·뷰·정적 /**) when 열리는 주소를 고르면 then GET 처리기와 뷰만 열린다")
  void onlyGetHandlersAndViewsAreServed() {
    // given
    var context = new StaticWebApplicationContext();
    context.registerSingleton("fakePages", FakePages.class);
    var controllers = new RequestMappingHandlerMapping();
    controllers.setApplicationContext(context);
    controllers.afterPropertiesSet();
    var views = new SimpleUrlHandlerMapping(Map.of("/dashboard", new ParameterizableViewController(),
        "/**", new ResourceHttpRequestHandler()));
    views.setApplicationContext(context);

    // when
    var served = ScreenAvailability.servedBy(ScreenAvailability.servedPatterns(List.of(controllers, views)));

    // then
    assertThat(served.test("/dashboard/exam-results")).isTrue();
    assertThat(served.test("/dashboard")).isTrue();
    assertThat(served.test(APPROVALS)).as("POST만 있는 주소는 화면이 아니다").isFalse();
    assertThat(served.test("/no/such/page")).as("정적 파일 /** 는 화면으로 치지 않는다").isFalse();
  }

  @Test
  @DisplayName("given google-accounts가 꺼진 서버 when 원장이 「재원생 가입 승인」을 찾으면 then 목록·찾기·관련 화면에서 빠진다")
  void profileOffScreenIsNotOffered() throws Exception {
    // given
    var catalogue = new ScreenCatalogue();
    catalogue.restrictTo(servedIn("local"));

    // when
    var found = catalogue.find("재원생 가입 승인", "ADMIN", 10);
    var sections = catalogue.sections("ADMIN").stream().flatMap(s -> s.screens().stream()).toList();

    // then
    assertThat(found).extracting(ScreenCatalogue.Screen::path).doesNotContain(APPROVALS);
    assertThat(sections).extracting(ScreenCatalogue.Screen::path).doesNotContain(APPROVALS);
    assertThat(catalogue.byId("enrolled-approvals")).isEmpty();
    assertThat(catalogue.screens()).extracting(ScreenCatalogue.Screen::path).doesNotContain(APPROVALS);
  }

  @Test
  @DisplayName("given 운영 프로필(prd, google-accounts) when 원장이 「재원생 가입 승인」을 찾으면 then 그 화면이 나온다")
  void profileOnScreenIsOffered() throws Exception {
    // given
    var catalogue = new ScreenCatalogue();
    catalogue.restrictTo(servedIn("prd", "google-accounts"));

    // when
    var found = catalogue.find("재원생 가입 승인", "ADMIN", 10);

    // then
    assertThat(found).extracting(ScreenCatalogue.Screen::path).contains(APPROVALS);
  }

  @Test
  @DisplayName("given 프로필마다 등록되는 처리기 when 목록이 내주는 화면을 보면 then 모두 그 프로필의 처리기로 열린다")
  void everyServedEntryResolvesToARegisteredHandler() throws Exception {
    for (String[] profiles : List.of(new String[] {"local"}, new String[] {"prd"}, new String[] {"prd", "google-accounts"})) {
      // given: 목록 거르기와 다른 방식(AntPathMatcher)으로 처리기 주소와 맞춰 본다.
      var handlers = handlerPatterns(environment(profiles));
      var matcher = new AntPathMatcher();
      var catalogue = new ScreenCatalogue();
      catalogue.restrictTo(servedIn(profiles));

      // when
      var unresolved = catalogue.screens().stream().map(ScreenCatalogue.Screen::path)
          .filter(path -> handlers.stream().noneMatch(h -> matcher.match(h, path))).toList();

      // then
      assertThat(unresolved).as("profiles %s", Arrays.toString(profiles)).isEmpty();
    }
  }

  @Test
  @DisplayName("given 선택 기능을 모두 켠 운영 서버 when 목록 전체를 보면 then 처리기 없는(오타·지운) 화면이 하나도 없다")
  void catalogueHasNoDeadEntriesWithEveryFeatureOn() throws Exception {
    // given
    var env = environment("prd", "google-accounts");
    for (String flag : List.of("app.exam-intake.enabled", "app.exam-intake.bank-admin-enabled",
        "app.easy.financial-collector.enabled")) env.setProperty(flag, "true");
    env.setProperty("f2r.kakao.client-id", "x");
    env.setProperty("f2r.kakao.client-secret", "x");
    var served = ScreenAvailability.servedBy(handlerPatterns(env).stream()
        .map(PathPatternParser.defaultInstance::parse).toList());

    // when
    var dead = new ScreenCatalogue().allScreens().stream().map(ScreenCatalogue.Screen::path)
        .filter(path -> !served.test(path)).toList();

    // then
    assertThat(dead).as("screen-catalogue.json의 주소에 처리기가 없습니다").isEmpty();
  }

  /** 이 프로필로 떴을 때 등록되는 GET 처리기 기준의 「열리는 주소」. */
  static java.util.function.Predicate<String> servedIn(String... profiles) throws Exception {
    return ScreenAvailability.servedBy(handlerPatterns(environment(profiles)).stream()
        .map(PathPatternParser.defaultInstance::parse).toList());
  }

  /** @Profile·@ConditionalOnProperty를 이 환경으로 따져 등록되는 컨트롤러의 GET 주소와 WebMvcConfig 뷰 주소. */
  static MockEnvironment environment(String... profiles) {
    var env = new MockEnvironment();
    env.setActiveProfiles(profiles);
    return env;
  }

  static Set<String> handlerPatterns(MockEnvironment env) throws Exception {
    var scanner = new ClassPathScanningCandidateComponentProvider(false, env);
    scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
    Set<String> out = new TreeSet<>();
    for (var bean : scanner.findCandidateComponents("f2r.tutor_solution.private_tutor_solution_back")) {
      Class<?> type = Class.forName(bean.getBeanClassName());
      if (type.getEnclosingClass() != null) continue; // 시험용 가짜 컨트롤러는 뺀다.
      var root = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
      List<String> prefixes = root == null || root.path().length == 0 ? List.of("") : List.of(root.path());
      for (Method m : type.getDeclaredMethods()) {
        var mapping = AnnotatedElementUtils.findMergedAnnotation(m, RequestMapping.class);
        if (mapping == null) continue;
        if (mapping.method().length > 0 && !Arrays.asList(mapping.method()).contains(RequestMethod.GET)) continue;
        String[] paths = mapping.path().length == 0 ? new String[] {""} : mapping.path();
        for (String prefix : prefixes) for (String path : paths) out.add(prefix + path);
      }
    }
    out.addAll(ScreenCatalogueCoverageTest.viewControllerPages());
    out.removeIf(p -> p.isEmpty() || !p.startsWith("/") || p.equals("/**"));
    return out;
  }
}
