package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 멈춤 없는 배포(docs/operations/A1_BLUE_GREEN_DESIGN.md §10)에서 새 접속이 이미 다른 서버로 가고 있을 때, 남은 접속을 놓아 준다.
 *
 * <p>배포 스크립트가 {@code <폴더>/<이 서버의 포트>} 파일을 만들면 답할 때마다 접속을 닫고({@code Connection: close}), 웹소켓을
 * 놓도록 {@link Started}를 알린다. 요청은 끝까지 답한다. 파일이 없으면 아무 일도 하지 않는다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class Draining extends OncePerRequestFilter {
  private static final Logger log = LoggerFactory.getLogger(Draining.class);

  /** 새 접속은 이제 다른 서버로 간다. 붙잡고 있는 연결을 닫아 다시 붙게 한다. */
  public record Started() {}

  private final Path mark;
  private final ApplicationEventPublisher events;
  private volatile boolean draining;

  Draining(@Value("${app.server-drain.dir:/run/f2r-drain}") String dir, @Value("${server.port:8080}") int port,
      ApplicationEventPublisher events) {
    this.mark = Path.of(dir, String.valueOf(port));
    this.events = events;
  }

  @EachServer
  @Scheduled(fixedDelay = 1000)
  void check() {
    boolean before = draining;
    draining = Files.exists(mark);
    if (before == draining) return;
    log.info("[server-drain] {}", draining ? "남은 접속을 놓아 줍니다" : "다시 접속을 받습니다");
    if (draining) events.publishEvent(new Started());
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (draining) response.setHeader(HttpHeaders.CONNECTION, "close");
    chain.doFilter(request, response);
  }
}
