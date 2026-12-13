package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** V1233: 「비서들에게 묻기」 때문에만 꺼진 비서방 링크를 다시 켜고, 원장이 끈 링크·만료·닫힌 방은 그대로 둔다(H2 MySQL 모드). */
public class RoomLinkRestoreMigrationTest {

  private static final Path MIGRATION =
      Path.of("src/main/resources/db/migration/V1233__restore_room_links_revoked_by_ask.sql");

  private static final DateTimeFormatter SQL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS");

  private Connection db;
  /** 저장 시각은 UTC 벽시계이고 V1233은 UTC_TIMESTAMP와 비교하므로 기준도 지금(UTC)이다. */
  private final LocalDateTime base = LocalDateTime.now(ZoneOffset.UTC).withNano(0);

  @BeforeEach
  void setUp() throws SQLException {
    db = DriverManager.getConnection("jdbc:h2:mem:v1233_" + System.nanoTime() + ";MODE=MySQL");
    // H2에는 MySQL의 UTC_TIMESTAMP(fsp)가 없어 같은 뜻의 함수를 붙인다.
    exec("CREATE ALIAS UTC_TIMESTAMP FOR \"" + RoomLinkRestoreMigrationTest.class.getName() + ".utcTimestamp\"");
    exec("""
        CREATE TABLE assistant_rooms (id BIGINT PRIMARY KEY, owner_user_id BIGINT NOT NULL, status VARCHAR(10) NOT NULL);
        CREATE TABLE assistant_room_links (id BIGINT PRIMARY KEY, room_id BIGINT NOT NULL, label VARCHAR(20) NOT NULL,
          created_at DATETIME(6) NOT NULL, expires_at DATETIME(6) NOT NULL, revoked_at DATETIME(6) NULL);
        CREATE TABLE codi_ask_runs (id BIGINT AUTO_INCREMENT PRIMARY KEY, owner_user_id BIGINT NOT NULL,
          room_id BIGINT NULL, created_at DATETIME(6) NOT NULL);
        INSERT INTO assistant_rooms VALUES (1, 7, 'OPEN'), (2, 7, 'CLOSED'), (3, 8, 'OPEN');
        """);
  }

  @AfterEach
  void tearDown() throws SQLException {
    db.close();
  }

  @Test
  void givenLinkRevokedWhenAskIssuedReplacement_whenMigrate_thenOldAndNewLinksBothActive() throws Exception {
    // given: 묻기 두 번이 링크 1→2→3으로 바꿨다(묻기 run은 링크를 만든 직후 저장된다)
    link(1, 1, "제미나이", "-48:00", "+720:00", "-47:00");
    link(2, 1, "제미나이", "-47:00", "+720:00", "-46:00");
    link(3, 1, "제미나이", "-46:00", "+720:00", null);
    askRun(7, 1, "-47:00", 400);
    askRun(7, 1, "-46:00", 1000);

    // when
    migrate();

    // then
    assertThat(activeIds()).containsExactly(1L, 2L, 3L);
  }

  @Test
  void givenOwnerRevokedFromMenuOrIssuedNewLinkWithoutAsk_whenMigrate_thenStaysRevoked() throws Exception {
    // given: 그록은 메뉴에서 끄기(새 링크 없음), 피클은 원장이 직접 새 링크(그때 묻기 없음)
    link(4, 1, "그록", "-48:00", "+720:00", "-47:00");
    link(5, 1, "피클", "-48:00", "+720:00", "-43:00");
    link(6, 1, "피클", "-43:00", "+720:00", null);
    askRun(7, 1, "-47:00", 0);

    // when
    migrate();

    // then
    assertThat(activeIds()).containsExactly(6L);
  }

  @Test
  void givenExpiredLinkOrClosedRoomOrOtherOwnersRoom_whenMigrate_thenStaysRevoked() throws Exception {
    // given: 만료된 링크, 닫힌 방의 링크, 다른 원장 방의 링크(묻기 run은 원장 7 것)
    link(9, 1, "Claude", "-960:00", "-240:00", "-47:00");
    link(10, 1, "Claude", "-47:00", "+720:00", null);
    link(7, 2, "제미나이", "-48:00", "+720:00", "-47:00");
    link(8, 2, "제미나이", "-47:00", "+720:00", null);
    link(11, 3, "제미나이", "-48:00", "+720:00", "-47:00");
    link(12, 3, "제미나이", "-47:00", "+720:00", null);
    askRun(7, 1, "-47:00", 0);
    askRun(7, 2, "-47:00", 0);
    askRun(7, 3, "-47:00", 0);

    // when
    migrate();

    // then
    assertThat(activeIds()).containsExactly(8L, 10L, 12L);
  }

  /** 시각은 지금(UTC) 기준 "±시:분". revoked가 null이면 켜진 링크. */
  private void link(long id, long room, String label, String created, String expires, String revoked) throws SQLException {
    exec("INSERT INTO assistant_room_links VALUES (" + id + ", " + room + ", '" + label + "', " + at(created, 0) + ", "
        + at(expires, 0) + ", " + (revoked == null ? "NULL" : at(revoked, 0)) + ")");
  }

  private void askRun(long owner, long room, String created, int plusMillis) throws SQLException {
    exec("INSERT INTO codi_ask_runs (owner_user_id, room_id, created_at) VALUES (" + owner + ", " + room + ", "
        + at(created, plusMillis) + ")");
  }

  private String at(String offset, int plusMillis) {
    String[] hm = offset.substring(1).split(":");
    long minutes = (Long.parseLong(hm[0]) * 60 + Long.parseLong(hm[1])) * (offset.startsWith("-") ? -1 : 1);
    return "TIMESTAMP '" + base.plusMinutes(minutes).plusNanos(plusMillis * 1_000_000L).format(SQL_TIME) + "'";
  }

  private void migrate() throws Exception {
    exec(Files.readString(MIGRATION, StandardCharsets.UTF_8));
  }

  private List<Long> activeIds() throws SQLException {
    var ids = new ArrayList<Long>();
    try (var rs = db.createStatement().executeQuery(
        "SELECT id FROM assistant_room_links WHERE revoked_at IS NULL ORDER BY id")) {
      while (rs.next()) ids.add(rs.getLong(1));
    }
    return ids;
  }

  public static Timestamp utcTimestamp(int fsp) {
    return Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
  }

  private void exec(String sql) throws SQLException {
    try (var st = db.createStatement()) {
      st.execute(sql);
    }
  }
}
