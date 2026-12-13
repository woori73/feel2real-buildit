package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * codi_past_conversations(2026-12-14): 이 방(사용자+업무 공간)의 지난 대화 원문·요약·일 기록을 찾는다(읽기 전용).
 * 「새 대화」는 화면만 새로 연 것이라 지난 대화는 그대로 남아 있다. 이 방만 읽는다.
 */
@Component
class CodiPastConversations {
  static final int SEARCH_TURNS = 30;
  static final int SEARCH_SUMMARIES = 5;
  static final int SEARCH_CHARS = 14_000;
  static final int SUMMARY_CHARS = 2_400;
  static final int MAX_DAYS = 365;
  static final int DEFAULT_DAYS = 30;
  static final int QUERY_CHARS = 100;

  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(KstTime.ZONE);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String TURN_COLUMNS =
      "SELECT id,conversation_id,created_at,question,reply,tool_steps,decisions,phone_card FROM codi_agent_turns WHERE room_id=?";

  private final JdbcTemplate db;

  CodiPastConversations(JdbcTemplate db) {
    this.db = db;
  }

  record TurnRow(long id, String conversation, Instant at, String question, String reply,
      List<CodiToolActivity.Step> tools, int pendingCards, boolean phoneCard) {}

  private static TurnRow turn(java.sql.ResultSet r) throws java.sql.SQLException {
    String steps = r.getString(6), decisions = r.getString(7);
    List<CodiToolActivity.Step> tools = steps == null || steps.isBlank() ? List.of()
        : List.of(JSON.readValue(steps, CodiToolActivity.Step[].class));
    int cards = decisions == null || decisions.isBlank() ? 0 : JSON.readTree(decisions).size();
    return new TurnRow(r.getLong(1), r.getString(2), r.getTimestamp(3).toInstant(), r.getString(4), r.getString(5),
        tools, cards, r.getString(8) != null);
  }

  /** 그 턴에 실제로 한 일(도구·카드 기록 줄). 없으면 빈 글. */
  static String record(TurnRow t) {
    if (t.tools().isEmpty() && t.pendingCards() == 0 && !t.phoneCard()) return "";
    return CodiTurnRecord.of(t.at(), t.tools(), t.pendingCards(), t.phoneCard()).strip();
  }

  /** 한 줄로 펴고 max자에서 자른다(oneLine=false면 줄바꿈을 남긴다). */
  static String clip(String text, int max, boolean oneLine) {
    if (text == null) return "";
    String value = oneLine ? text.replaceAll("\\s*\\n\\s*", " / ").strip() : text.strip();
    return value.length() <= max ? value : value.substring(0, max) + "…";
  }

  /**
   * 이 방의 지난 대화에서 찾기. query가 있으면 질문·답·요약에 그 글이 든 것만, days일 안(기본 30, 1~365).
   * 결과 글은 privacy로 가리고 SEARCH_CHARS 안에서 자른다. 최근 것부터.
   */
  Map<String, Object> search(String roomId, String currentConversation, String query, Integer days, Instant now,
      UnaryOperator<String> privacy) {
    int window = days == null ? DEFAULT_DAYS : Math.max(1, Math.min(MAX_DAYS, days));
    String text = query == null ? "" : query.strip();
    if (text.length() > QUERY_CHARS) text = text.substring(0, QUERY_CHARS);
    var since = Timestamp.from(now.minus(java.time.Duration.ofDays(window)));
    String like = "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    List<Object[]> summaries = text.isEmpty()
        ? db.query("SELECT conversation_id,summary,updated_at FROM codi_agent_compactions WHERE room_id=? AND updated_at>=?"
                + " ORDER BY updated_at DESC LIMIT " + SEARCH_SUMMARIES,
            (r, n) -> new Object[] {r.getString(1), r.getString(2), r.getTimestamp(3).toInstant()}, roomId, since)
        : db.query("SELECT conversation_id,summary,updated_at FROM codi_agent_compactions WHERE room_id=? AND updated_at>=?"
                + " AND summary LIKE ? ESCAPE '!' ORDER BY updated_at DESC LIMIT " + SEARCH_SUMMARIES,
            (r, n) -> new Object[] {r.getString(1), r.getString(2), r.getTimestamp(3).toInstant()}, roomId, since, like);
    List<TurnRow> turns = text.isEmpty()
        ? db.query(TURN_COLUMNS + " AND created_at>=? ORDER BY id DESC LIMIT " + SEARCH_TURNS, (r, n) -> turn(r), roomId, since)
        : db.query(TURN_COLUMNS + " AND created_at>=? AND (question LIKE ? ESCAPE '!' OR reply LIKE ? ESCAPE '!')"
            + " ORDER BY id DESC LIMIT " + SEARCH_TURNS, (r, n) -> turn(r), roomId, since, like, like);
    var out = new LinkedHashMap<String, Object>();
    out.put("days", window);
    if (!text.isEmpty()) out.put("query", text);
    int budget = SEARCH_CHARS;
    boolean truncated = false;
    var summaryItems = new ArrayList<Map<String, Object>>();
    for (var s : summaries) {
      String summary = privacy.apply(clip((String) s[1], SUMMARY_CHARS, false));
      if (budget - summary.length() < 0) { truncated = true; break; }
      budget -= summary.length();
      var item = new LinkedHashMap<String, Object>();
      item.put("updatedAt", DAY.format((Instant) s[2]));
      item.put("summary", summary);
      summaryItems.add(item);
    }
    var turnItems = new ArrayList<Map<String, Object>>();
    for (var t : turns) {
      var item = new LinkedHashMap<String, Object>();
      item.put("at", DAY.format(t.at()));
      item.put("currentConversation", currentConversation.equals(t.conversation()));
      item.put("question", privacy.apply(clip(t.question(), 300, true)));
      item.put("answer", privacy.apply(clip(CodiTurnRecord.withoutEcho(t.reply()), 600, true)));
      String record = record(t);
      if (!record.isEmpty()) item.put("record", privacy.apply(record));
      int size = item.toString().length();
      if (budget - size < 0) { truncated = true; break; }
      budget -= size;
      turnItems.add(item);
    }
    out.put("summaries", summaryItems);
    out.put("turns", turnItems);
    out.put("count", turnItems.size());
    if (truncated || turns.size() == SEARCH_TURNS) out.put("truncated", true);
    out.put("note", turnItems.isEmpty() && summaryItems.isEmpty()
        ? "이 기간에 맞는 지난 대화가 없습니다. days를 늘리거나 다른 말로 찾아볼 수 있습니다."
        : "저장된 지난 대화 기록입니다(최근 것부터). 그때의 결과이므로 지금 상태는 해당 도구로 다시 확인합니다.");
    return out;
  }
}
