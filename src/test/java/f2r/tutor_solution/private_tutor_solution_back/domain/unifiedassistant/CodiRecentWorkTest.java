package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class CodiRecentWorkTest {
  static final String ROOM = "room-mine", OTHER_ROOM = "room-theirs";
  static final String OLD = "conv-old", PREVIOUS = "conv-previous", NOW_CONV = "conv-now", THEIRS = "conv-theirs";
  static final long ME = 7L, SOMEONE = 8L;
  static final Instant NOW = Instant.parse("2026-12-14T01:00:00Z");

  final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
      "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
  final CodiRecentWork work = new CodiRecentWork(db);
  final UnaryOperator<String> same = UnaryOperator.identity();

  @BeforeEach
  void givenTables() {
    db.execute("CREATE TABLE codi_agent_turns (id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id VARCHAR(36), conversation_id VARCHAR(36),"
        + " request_id VARCHAR(36), question MEDIUMTEXT, reply MEDIUMTEXT, model VARCHAR(100), decisions MEDIUMTEXT,"
        + " created_at TIMESTAMP(6), tool_steps MEDIUMTEXT, view_cards MEDIUMTEXT, attachment_sources MEDIUMTEXT, phone_card MEDIUMTEXT)");
    db.execute("CREATE TABLE codi_agent_compactions (conversation_id VARCHAR(36) PRIMARY KEY, room_id VARCHAR(36),"
        + " through_turn_id BIGINT, summary MEDIUMTEXT, model VARCHAR(100), updated_at TIMESTAMP(6))");
    db.execute("CREATE TABLE assistant_tasks (id BIGINT PRIMARY KEY AUTO_INCREMENT, owner_user_id BIGINT, assignee VARCHAR(20),"
        + " status VARCHAR(12), instruction VARCHAR(1000), updated_at TIMESTAMP(6))");
    db.execute("CREATE TABLE assistant_rooms (id BIGINT PRIMARY KEY AUTO_INCREMENT, owner_user_id BIGINT, title VARCHAR(100))");
    db.execute("CREATE TABLE assistant_room_posts (id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id BIGINT, author_label VARCHAR(40),"
        + " body VARCHAR(4000), created_at TIMESTAMP(6))");
  }

  long turn(String room, String conversation, String question, String reply, String at, String toolSteps) {
    db.update("INSERT INTO codi_agent_turns(room_id,conversation_id,request_id,question,reply,decisions,created_at,tool_steps)"
            + " VALUES (?,?,?,?,?,'[]',?,?)",
        room, conversation, UUID.randomUUID().toString(), question, reply, Timestamp.from(Instant.parse(at)), toolSteps);
    return db.queryForObject("SELECT MAX(id) FROM codi_agent_turns", Long.class);
  }

  void summary(String room, String conversation, long through, String text, String at) {
    db.update("INSERT INTO codi_agent_compactions(conversation_id,room_id,through_turn_id,summary,updated_at) VALUES (?,?,?,?,?)",
        conversation, room, through, text, Timestamp.from(Instant.parse(at)));
  }

  @Test
  void givenFewEarlierTurns_whenAskingWanted_thenOnlyFirstTurnsOfAConversationGetTheBlock() {
    // given / when / then: 새 대화의 처음 몇 턴만(낱말이 아니라 쌓인 턴 수로 정한다)
    assertThat(CodiRecentWork.wanted(0)).isTrue();
    assertThat(CodiRecentWork.wanted(CodiRecentWork.FEW_TURNS - 1)).isTrue();
    assertThat(CodiRecentWork.wanted(CodiRecentWork.FEW_TURNS)).isFalse();
  }

  @Test
  void givenPreviousConversationWithSummaryAndRecords_whenNewChatFirstTurn_thenBlockHasSummaryLastTurnsAndToolRecords() {
    // given: 앞 대화(요약 + 요약 뒤 한 턴, 그 턴에 출결 도구를 실제로 부름), 지금 막 연 새 대화, 맡긴 일·비서방 글
    long folded = turn(ROOM, PREVIOUS, "12월 수강료 청구해 줘", "청구 초안을 올렸어요.", "2026-12-12T03:00:00Z", null);
    summary(ROOM, PREVIOUS, folded, "결정된 일\n- 12월 수강료 청구 초안 승인", "2026-12-12T03:10:00Z");
    turn(ROOM, PREVIOUS, "오늘 출결 확인해 줘", "3명 등원했어요.", "2026-12-13T05:00:00Z",
        "[{\"index\":1,\"label\":\"출결 확인\",\"status\":\"done\",\"summary\":\"3명\"}]");
    db.update("INSERT INTO assistant_tasks(owner_user_id,assignee,status,instruction,updated_at) VALUES (?,?,?,?,?)",
        ME, "제미나이", "DONE", "정부 지원사업 마감 정리", LocalDateTime.parse("2026-12-13T06:00:00"));
    db.update("INSERT INTO assistant_rooms(id,owner_user_id,title) VALUES (1,?,?)", ME, "내 비서방");
    db.update("INSERT INTO assistant_room_posts(room_id,author_label,body,created_at) VALUES (1,?,?,?)",
        "제미나이", "지원사업 3건 정리했습니다\n상세는 아래", LocalDateTime.parse("2026-12-13T06:05:00"));

    // when
    String block = work.block(ROOM, NOW_CONV, ME, same);

    // then
    assertThat(block).startsWith(CodiRecentWork.HEAD)
        .contains("12월 수강료 청구 초안 승인")
        .contains("오늘 출결 확인해 줘", "3명 등원했어요.")
        .contains(CodiTurnRecord.MARK, "출결 확인(완료: 3명)")
        .contains("제미나이 · DONE · 정부 지원사업 마감 정리")
        .contains("「내 비서방」 제미나이: 지원사업 3건 정리했습니다 / 상세는 아래");
    // 요약에 접힌 앞 턴은 원문으로 다시 넣지 않는다
    assertThat(block).doesNotContain("청구 초안을 올렸어요.");
  }

  @Test
  void givenOtherRoomsAndOtherOwners_whenBuildingBlock_thenTheirTurnsSummariesTasksAndPostsNeverLeak() {
    // given: 다른 원장의 방·요약·맡긴 일·비서방 글, 그리고 지금 대화 자신의 턴
    turn(OTHER_ROOM, THEIRS, "남의 학원 비밀 질문", "남의 답", "2026-12-13T05:00:00Z", null);
    summary(OTHER_ROOM, THEIRS, 1, "남의 요약", "2026-12-13T05:00:00Z");
    turn(ROOM, NOW_CONV, "지금 대화 첫 말", "답", "2026-12-14T00:50:00Z", null);
    db.update("INSERT INTO assistant_tasks(owner_user_id,assignee,status,instruction,updated_at) VALUES (?,?,?,?,?)",
        SOMEONE, "그록", "DONE", "남의 일", LocalDateTime.parse("2026-12-13T06:00:00"));
    db.update("INSERT INTO assistant_rooms(id,owner_user_id,title) VALUES (2,?,?)", SOMEONE, "남의 방");
    db.update("INSERT INTO assistant_room_posts(room_id,author_label,body,created_at) VALUES (2,?,?,?)",
        "그록", "남의 글", LocalDateTime.parse("2026-12-13T06:05:00"));

    // when
    String block = work.block(ROOM, NOW_CONV, ME, same);

    // then: 다른 방·다른 원장 것은 없고, 지금 대화 자신도 다시 넣지 않는다 → 지난 일이 없으면 빈 블록
    assertThat(block).isEmpty();
  }

  @Test
  void givenLongHistory_whenFormatting_thenBlockStaysUnderTokenCapAndSaysTheRestIsSearchable() {
    // given: 긴 요약을 가진 대화 셋 + 긴 턴들
    var conversations = new java.util.ArrayList<CodiRecentWork.Conversation>();
    for (int c = 0; c < 3; c++) {
      var tail = new java.util.ArrayList<CodiRecentWork.TurnRow>();
      for (int t = 0; t < 4; t++)
        tail.add(new CodiRecentWork.TurnRow(t, "c" + c, NOW, "질문".repeat(200), "답".repeat(500), List.of(), 0, false));
      conversations.add(new CodiRecentWork.Conversation(NOW, "요약".repeat(2_000), tail));
    }

    // when
    String block = CodiRecentWork.format(conversations, List.of(), List.of(), same, CodiRecentWork.TOKEN_CAP);

    // then
    assertThat(CodiCompaction.tokens(block)).isLessThanOrEqualTo(CodiRecentWork.TOKEN_CAP);
    assertThat(block).endsWith(CodiRecentWork.CUT).contains("요약: ");
  }

  @Test
  void givenPrivacyFilter_whenFormatting_thenEveryLineGoesThroughIt() {
    // given
    var row = new CodiRecentWork.TurnRow(1, "c", NOW, "김민수 출결", "김민수 등원", List.of(), 0, false);

    // when
    String block = CodiRecentWork.format(List.of(new CodiRecentWork.Conversation(NOW, "김민수 상담", List.of(row))),
        List.of(), List.of(), text -> text.replace("김민수", "김*수"), CodiRecentWork.TOKEN_CAP);

    // then
    assertThat(block).doesNotContain("김민수").contains("김*수 출결", "김*수 상담");
  }

  @Test
  void givenTurnsInOwnAndOtherRooms_whenSearchingPastConversations_thenOnlyOwnRoomWithinDaysAndQuery() {
    // given
    turn(ROOM, PREVIOUS, "세무사 자료 묶어 줘", "세무사 자료를 준비했어요.", "2026-12-10T05:00:00Z", null);
    turn(ROOM, PREVIOUS, "점심 메뉴 추천", "비빔밥 어때요?", "2026-12-11T05:00:00Z", null);
    turn(ROOM, OLD, "세무사 자료 지난해", "오래된 답", "2026-09-01T05:00:00Z", null);
    turn(OTHER_ROOM, THEIRS, "세무사 자료 남의 것", "남의 답", "2026-12-12T05:00:00Z", null);
    summary(OTHER_ROOM, THEIRS, 1, "세무사 남의 요약", "2026-12-12T05:00:00Z");
    summary(ROOM, PREVIOUS, 1, "세무사 자료 준비 결정", "2026-12-11T06:00:00Z");

    // when
    var found = work.search(ROOM, NOW_CONV, "세무사", 30, NOW, same);
    var all = work.search(ROOM, NOW_CONV, null, null, NOW, same);

    // then
    assertThat(found.get("count")).isEqualTo(1);
    assertThat(found.toString()).contains("세무사 자료를 준비했어요.", "세무사 자료 준비 결정")
        .doesNotContain("남의", "오래된 답", "비빔밥");
    assertThat(all.get("count")).isEqualTo(2);
    assertThat(all.toString()).doesNotContain("남의");
  }

  @Test
  void givenWildcardQuery_whenSearching_thenPercentIsLiteralNotEverything() {
    // given
    turn(ROOM, PREVIOUS, "할인 10% 적용", "적용했어요.", "2026-12-10T05:00:00Z", null);
    turn(ROOM, PREVIOUS, "다른 말", "다른 답", "2026-12-10T06:00:00Z", null);

    // when
    var found = work.search(ROOM, NOW_CONV, "%", 30, NOW, same);

    // then
    assertThat(found.get("count")).isEqualTo(1);
  }

  @Test
  void givenNewChatBlock_whenBuildingClaudeRequest_thenBlockIsInDynamicContextAndCachedSystemIsUnchanged() throws Exception {
    // given: 앞 대화의 요약이 있는 새 대화 첫 턴
    long folded = turn(ROOM, PREVIOUS, "12월 수강료 청구해 줘", "청구 초안을 올렸어요.", "2026-12-12T03:00:00Z", null);
    summary(ROOM, PREVIOUS, folded, "결정된 일\n- 12월 수강료 청구 초안 승인", "2026-12-12T03:10:00Z");
    String block = work.block(ROOM, NOW_CONV, ME, same);
    var messages = new CodiMessages(null, "quick", "deep", java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC));

    // when
    var request = new com.fasterxml.jackson.databind.ObjectMapper().readTree(com.anthropic.core.ObjectMappers.jsonMapper()
        .writeValueAsString(CodiMessages.withSituation(block,
            () -> messages.request(List.of(), "지난번 하던 일 이어서 하자", null, null))._body()));

    // then: 캐시되는 시스템 블록은 그대로이고, 매번 바뀌는 블록에만 지난 대화 요약이 들어간다
    var system = request.path("system");
    assertThat(system.get(0).path("text").asText()).doesNotContain("12월 수강료 청구 초안 승인");
    assertThat(system.get(0).path("cache_control").path("type").asText()).isEqualTo("ephemeral");
    assertThat(system.get(1).path("text").asText()).contains(CodiRecentWork.HEAD.strip(), "12월 수강료 청구 초안 승인");
  }
}
