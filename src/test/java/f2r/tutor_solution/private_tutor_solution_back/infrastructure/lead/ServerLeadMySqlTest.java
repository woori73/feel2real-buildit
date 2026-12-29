package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.sql.Connection;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 진짜 MySQL 잠금으로 두 서버를 흉내 낸다. */
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = "jdbc:mysql:.*")
class ServerLeadMySqlTest {
  private final AtomicReference<Connection> oldLink = new AtomicReference<>();
  private final DriverManagerDataSource db = new DriverManagerDataSource(System.getenv("SPRING_DATASOURCE_URL"),
      System.getenv("SPRING_DATASOURCE_USERNAME"), System.getenv("SPRING_DATASOURCE_PASSWORD"));
  private final DriverManagerDataSource watched = new DriverManagerDataSource(db.getUrl(), db.getUsername(), db.getPassword()) {
    @Override
    public Connection getConnection() throws java.sql.SQLException {
      oldLink.set(super.getConnection());
      return oldLink.get();
    }
  };
  private final String lock = "lead-" + UUID.randomUUID();
  private final ApplicationEventPublisher newEvents = mock(ApplicationEventPublisher.class);
  private final ServerLead old = new ServerLead(true, watched, lock, mock(ApplicationEventPublisher.class));
  private final ServerLead next = new ServerLead(true, db, lock, newEvents);

  @AfterEach
  void close() {
    old.stop();
    next.stop();
  }

  @Test
  void 앞_서버가_꺼지면_기다리던_서버가_이어받고_한_번_알린다() {
    // given 앞 서버가 맡고 있고 새 서버가 켜졌다
    old.check();
    next.check();
    next.ready();
    assertThat(old.isLeading()).isTrue();
    assertThat(next.isLeading()).isFalse();
    // when 앞 서버가 꺼진다. 하던 일을 마치는 동안에는 아직 넘기지 않는다
    old.closing();
    next.check();
    assertThat(old.isLeading()).isFalse();
    assertThat(next.isLeading()).isFalse();
    old.stop();
    next.check();
    next.check();
    // then
    assertThat(next.isLeading()).isTrue();
    verify(newEvents, timeout(2000).times(1)).publishEvent(any(ServerLead.Gained.class));
  }

  @Test
  void 맡은_서버의_DB_연결이_끊기면_내려놓고_두_서버가_함께_맡지_않는다() throws Exception {
    // given
    old.check();
    oldLink.get().close();
    // when 새 서버가 먼저 잠금을 잡는다
    next.check();
    old.check();
    old.check();
    // then
    assertThat(next.isLeading()).isTrue();
    assertThat(old.isLeading()).isFalse();
  }
}
