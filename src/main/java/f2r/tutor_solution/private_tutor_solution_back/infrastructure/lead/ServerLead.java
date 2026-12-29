package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;

/**
 * 새 서버를 먼저 켜고 옮기는 동안(docs/operations/A1_BLUE_GREEN_DESIGN.md §8) 예약 작업을 맡은 서버 한 대.
 *
 * <p>MySQL 잠금(GET_LOCK)을 쥔 쪽이 맡는다. 잠금은 연결에 묶여 있어 서버가 꺼지면 저절로 풀리고, 기다리던 서버가 몇 초 안에
 * 이어받는다. DB가 끊기면 맡지 않은 것으로 본다. 스위치가 꺼져 있으면(기본) 늘 맡은 것으로 보아 한 대일 때와 똑같다.
 */
@Component
public class ServerLead {
  private static final Logger log = LoggerFactory.getLogger(ServerLead.class);
  static final int CHECK_SECONDS = 3;
  /** 서버가 인사 없이 사라져도(호스트 장애) 이 시간 뒤에는 DB가 연결을 끊어 잠금이 풀린다. */
  static final int LOST_SECONDS = 60;

  /** 이 서버가 맡기 시작했다. 앱이 다 켜진 뒤에만 알린다. */
  public record Gained() {}

  private final boolean enabled;
  private final DataSource connections;
  private final String lock;
  private final ApplicationEventPublisher events;
  private final ScheduledExecutorService checker =
      Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("server-lead").factory());

  private Connection held;
  private boolean ready;
  private boolean told;
  private boolean closing;
  private volatile boolean leading;

  @Autowired
  ServerLead(@Value("${app.server-lead.enabled:false}") boolean enabled, ObjectProvider<DataSource> pool,
      ApplicationEventPublisher events) throws SQLException {
    this(enabled, enabled ? alone(pool.getObject()) : null, "f2r-lead", events);
  }

  /** 앱의 연결 묶음(최대 10개)에서 하나를 계속 쥐고 있지 않도록, 같은 주소로 따로 연결한다. */
  private static DataSource alone(DataSource pool) throws SQLException {
    var hikari = pool.unwrap(HikariDataSource.class);
    return new DriverManagerDataSource(hikari.getJdbcUrl(), hikari.getUsername(), hikari.getPassword());
  }

  ServerLead(boolean enabled, DataSource connections, String lock, ApplicationEventPublisher events) {
    this.enabled = enabled;
    this.connections = connections;
    this.lock = lock;
    this.events = events;
    this.leading = !enabled;
  }

  public boolean isLeading() {
    return leading;
  }

  /** 예약 작업이 돌기 전에 먼저 한 번 확인해, 한 대뿐일 때는 첫 실행도 빠지지 않게 한다. */
  @PostConstruct
  void start() {
    if (!enabled) return;
    check();
    checker.scheduleWithFixedDelay(this::check, CHECK_SECONDS, CHECK_SECONDS, TimeUnit.SECONDS);
  }

  @EventListener(ApplicationReadyEvent.class)
  void ready() {
    synchronized (this) {
      ready = true;
    }
    tell();
  }

  void check() {
    synchronized (this) {
      if (closing) return;
      boolean before = leading;
      try {
        if (held == null) {
          held = connections.getConnection();
          try (var s = held.createStatement()) {
            s.execute("SET SESSION wait_timeout=" + LOST_SECONDS);
          }
        }
        leading = before ? ask("SELECT IS_USED_LOCK(?)=CONNECTION_ID()") : ask("SELECT GET_LOCK(?,0)");
      } catch (SQLException e) {
        leading = false;
        drop();
        log.warn("[server-lead] DB 확인 실패, 예약 작업을 쉬고 다시 확인합니다: {}", e.getClass().getSimpleName());
      }
      if (before != leading) log.info("[server-lead] 예약 작업을 {}", leading ? "이 서버가 맡습니다" : "내려놓았습니다");
      if (!leading) told = false;
    }
    tell();
  }

  private boolean ask(String sql) throws SQLException {
    try (PreparedStatement s = held.prepareStatement(sql)) {
      s.setQueryTimeout(5);
      s.setString(1, lock);
      try (var r = s.executeQuery()) {
        return r.next() && r.getInt(1) == 1;
      }
    }
  }

  /** 듣는 쪽이 오래 걸리거나 실패해도 잠금 확인이 밀리지 않게 따로 알린다. */
  private void tell() {
    synchronized (this) {
      if (!ready || !leading || told || closing) return;
      told = true;
    }
    Thread.startVirtualThread(() -> events.publishEvent(new Gained()));
  }

  private void drop() {
    if (held == null) return;
    try {
      held.close();
    } catch (SQLException ignored) {
      // 이미 끊긴 연결
    }
    held = null;
  }

  /** 꺼지기 시작하면 새 예약 작업을 시작하지 않는다. 잠금은 하던 일이 끝난 뒤 {@link #stop}에서 놓는다. */
  @EventListener(ContextClosedEvent.class)
  synchronized void closing() {
    if (!enabled) return;
    closing = true;
    leading = false;
  }

  @PreDestroy
  void stop() {
    checker.shutdownNow();
    synchronized (this) {
      closing = true;
      drop();
    }
  }
}
