package f2r.tutor_solution.private_tutor_solution_back.config;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** Keep daily counts for seven KST dates. Keys are configured MVC patterns, never request values. */
@Component
public class LoginRedirectCounts {
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private final ObjectProvider<RequestMappingHandlerMapping> controllers;
  private final ObjectProvider<SimpleUrlHandlerMapping> views;
  private final Clock clock;
  private final Map<LocalDate, Map<String, Long>> days = new HashMap<>();
  private List<PathPattern> patterns;

  @org.springframework.beans.factory.annotation.Autowired
  public LoginRedirectCounts(ObjectProvider<RequestMappingHandlerMapping> controllers,
      ObjectProvider<SimpleUrlHandlerMapping> views) {
    this(controllers, views, Clock.system(KST));
  }

  LoginRedirectCounts(ObjectProvider<RequestMappingHandlerMapping> controllers,
      ObjectProvider<SimpleUrlHandlerMapping> views, Clock clock) {
    this.controllers = controllers;
    this.views = views;
    this.clock = clock;
  }

  synchronized void record(String requestPath) {
    LocalDate today = LocalDate.now(clock);
    prune(today);
    days.computeIfAbsent(today, ignored -> new HashMap<>()).merge(route(requestPath), 1L, Long::sum);
  }

  public synchronized Map<String, Long> counts() {
    prune(LocalDate.now(clock));
    Map<String, Long> result = new HashMap<>();
    days.values().forEach(day -> day.forEach((path, count) -> result.merge(path, count, Long::sum)));
    return Map.copyOf(result);
  }

  private void prune(LocalDate today) {
    days.keySet().removeIf(date -> date.isBefore(today.minusDays(6)));
  }

  private String route(String requestPath) {
    if (patterns == null) {
      var controllerPaths = controllers.stream().flatMap(mapping -> mapping.getHandlerMethods().keySet().stream())
          .flatMap(mapping -> mapping.getPatternValues().stream());
      var viewPaths = views.stream().flatMap(mapping -> mapping.getUrlMap().keySet().stream());
      patterns = Stream.concat(controllerPaths, viewPaths).filter(path -> !path.equals("/**")).distinct()
          .map(PathPatternParser.defaultInstance::parse).sorted(PathPattern.SPECIFICITY_COMPARATOR).toList();
    }
    var parsed = PathContainer.parsePath(requestPath);
    return patterns.stream().filter(pattern -> pattern.matches(parsed)).findFirst()
        .map(PathPattern::getPatternString).orElse("(경로 미등록)");
  }
}
