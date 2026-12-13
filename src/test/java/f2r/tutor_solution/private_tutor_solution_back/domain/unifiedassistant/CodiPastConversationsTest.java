package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class CodiPastConversationsTest {
  static final String ROOM = "room-mine", OTHER_ROOM = "room-theirs";
  static final String OLD = "conv-old", PREVIOUS = "conv-previous", NOW_CONV = "conv-now", THEIRS = "conv-theirs";
  static final Instant NOW = Instant.parse("2026-12-14T01:00:00Z");

  final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
      "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
  final CodiPastConversations past = new CodiPastConversations(db);
  final UnaryOperator<String> same = UnaryOperator.identity();

  @BeforeEach
  void givenTables() {
    db.execute("CREATE TABLE codi_agent_turns (id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id VARCHAR(36), conversation_id VARCHAR(36),"
        + " request_id VARCHAR(36), question MEDIUMTEXT, reply MEDIUMTEXT, model VARCHAR(100), decisions MEDIUMTEXT,"
        + " created_at TIMESTAMP(6), tool_steps MEDIUMTEXT, view_cards MEDIUMTEXT, attachment_sources MEDIUMTEXT, phone_card MEDIUMTEXT)");
    db.execute("CREATE TABLE codi_agent_compactions (conversation_id VARCHAR(36) PRIMARY KEY, room_id VARCHAR(36),"
        + " through_turn_id BIGINT, summary MEDIUMTEXT, model VARCHAR(100), updated_at TIMESTAMP(6))");
  }

  long turn(String room, String conversation, String question, String reply, String at) {
    db.update("INSERT INTO codi_agent_turns(room_id,conversation_id,request_id,question,reply,decisions,created_at)"
            + " VALUES (?,?,?,?,?,'[]',?)",
        room, conversation, UUID.randomUUID().toString(), question, reply, Timestamp.from(Instant.parse(at)));
    return db.queryForObject("SELECT MAX(id) FROM codi_agent_turns", Long.class);
  }

  void summary(String room, String conversation, long through, String text, String at) {
    db.update("INSERT INTO codi_agent_compactions(conversation_id,room_id,through_turn_id,summary,updated_at) VALUES (?,?,?,?,?)",
        conversation, room, through, text, Timestamp.from(Instant.parse(at)));
  }

  @Test
  void givenTurnsInOwnAndOtherRooms_whenSearchingPastConversations_thenOnlyOwnRoomWithinDaysAndQuery() {
    // given: 내 방의 앞 대화(업무 사실), 기간 밖 대화, 다른 원장의 방
    turn(ROOM, PREVIOUS, "세무사 자료 묶어 줘", "세무사 자료를 준비했어요.", "2026-12-10T05:00:00Z");
    turn(ROOM, PREVIOUS, "점심 메뉴 추천", "비빔밥 어때요?", "2026-12-11T05:00:00Z");
    turn(ROOM, OLD, "세무사 자료 지난해", "오래된 답", "2026-09-01T05:00:00Z");
    long theirs = turn(OTHER_ROOM, THEIRS, "세무사 자료 남의 것", "남의 답", "2026-12-12T05:00:00Z");
    summary(OTHER_ROOM, THEIRS, theirs, "세무사 남의 요약", "2026-12-12T05:00:00Z");
    summary(ROOM, PREVIOUS, 1, "세무사 자료 준비 결정", "2026-12-11T06:00:00Z");

    // when
    var found = past.search(ROOM, NOW_CONV, "세무사", 30, NOW, same);
    var all = past.search(ROOM, NOW_CONV, null, null, NOW, same);

    // then: 앞 대화의 말과 요약을 찾고, 다른 방·기간 밖은 나오지 않는다
    assertThat(found.get("count")).isEqualTo(1);
    assertThat(found.toString()).contains("세무사 자료를 준비했어요.", "세무사 자료 준비 결정")
        .doesNotContain("남의", "오래된 답", "비빔밥");
    assertThat(all.get("count")).isEqualTo(2);
    assertThat(all.toString()).doesNotContain("남의");
  }

  @Test
  void givenWildcardQuery_whenSearching_thenPercentIsLiteralNotEverything() {
    // given
    turn(ROOM, PREVIOUS, "할인 10% 적용", "적용했어요.", "2026-12-10T05:00:00Z");
    turn(ROOM, PREVIOUS, "다른 말", "다른 답", "2026-12-10T06:00:00Z");

    // when
    var found = past.search(ROOM, NOW_CONV, "%", 30, NOW, same);

    // then
    assertThat(found.get("count")).isEqualTo(1);
  }

  @Test
  void givenPrivacyFilter_whenSearching_thenEveryLineGoesThroughIt() {
    // given
    long id = turn(ROOM, PREVIOUS, "홍길동 출결", "홍길동 등원", "2026-12-10T05:00:00Z");
    summary(ROOM, PREVIOUS, id, "홍길동 상담", "2026-12-10T06:00:00Z");

    // when
    var found = past.search(ROOM, NOW_CONV, null, 30, NOW, text -> text.replace("홍길동", "홍*동"));

    // then
    assertThat(found.toString()).doesNotContain("홍길동").contains("홍*동 출결", "홍*동 상담");
  }
}
