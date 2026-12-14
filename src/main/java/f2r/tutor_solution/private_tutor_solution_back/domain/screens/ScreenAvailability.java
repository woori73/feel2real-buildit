package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.handler.AbstractUrlHandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * 서버가 다 뜬 뒤, 화면 목록에서 이 서버에 처리기(GET)가 없는 화면을 뺀다.
 *
 * <p>2026-12-13 코디 앱: 화면 찾기 카드가 프로필로 꺼질 수 있는 「재원생 가입 승인」(google-accounts 전용)까지 「열기」로
 * 내주었다. 목록이 실제 처리기와 어긋나면 코디가 없는 화면을 권하게 되므로, 목록은 지금 서버의 처리기로 거른다.
 */
@Component
class ScreenAvailability implements ApplicationListener<ContextRefreshedEvent> {
  private static final Logger log = LoggerFactory.getLogger(ScreenAvailability.class);
  private final ScreenCatalogue catalogue;

  ScreenAvailability(ScreenCatalogue catalogue) {
    this.catalogue = catalogue;
  }

  @Override
  public void onApplicationEvent(ContextRefreshedEvent event) {
    var mappings = event.getApplicationContext().getBeansOfType(HandlerMapping.class).values();
    // 컨트롤러 처리기가 없는 문맥(관리용 자식 문맥 등)에서는 목록을 건드리지 않는다.
    if (mappings.stream().noneMatch(RequestMappingInfoHandlerMapping.class::isInstance)) return;
    Predicate<String> served = servedBy(servedPatterns(mappings));
    catalogue.restrictTo(served);
    var hidden = catalogue.allScreens().stream().filter(s -> !served.test(s.path()))
        .map(ScreenCatalogue.Screen::path).toList();
    if (!hidden.isEmpty()) log.info("화면 목록에서 이 서버에 없는 화면을 뺐습니다: {}", hidden);
  }

  /** 등록된 GET 처리기 주소(컨트롤러·뷰 컨트롤러). 정적 파일 처리기와 모든 주소를 받는 「/**」는 뺀다. */
  static List<PathPattern> servedPatterns(Collection<? extends HandlerMapping> mappings) {
    Stream<String> controllers = mappings.stream()
        .filter(RequestMappingInfoHandlerMapping.class::isInstance)
        .map(RequestMappingInfoHandlerMapping.class::cast)
        .flatMap(m -> m.getHandlerMethods().keySet().stream())
        .filter(info -> {
          var methods = info.getMethodsCondition().getMethods();
          return methods.isEmpty() || methods.contains(RequestMethod.GET);
        })
        .flatMap(info -> info.getPatternValues().stream());
    Stream<String> views = mappings.stream()
        .filter(AbstractUrlHandlerMapping.class::isInstance)
        .map(AbstractUrlHandlerMapping.class::cast)
        .flatMap(m -> m.getHandlerMap().entrySet().stream())
        .filter(e -> !(e.getValue() instanceof ResourceHttpRequestHandler))
        .map(java.util.Map.Entry::getKey);
    return Stream.concat(controllers, views)
        .filter(path -> path.startsWith("/") && !path.equals("/**"))
        .distinct()
        .map(PathPatternParser.defaultInstance::parse)
        .toList();
  }

  /** 주소가 처리기 하나와라도 맞으면 열리는 화면이다. */
  static Predicate<String> servedBy(List<PathPattern> patterns) {
    return path -> {
      var parsed = PathContainer.parsePath(path);
      return patterns.stream().anyMatch(p -> p.matches(parsed));
    };
  }
}
