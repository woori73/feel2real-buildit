package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * 코디 대화방(원장+업무 공간) 하나에 대화가 여럿 있다(「새 대화」, V1216~V1218). 지난 대화 목록은 대화마다 한국 날짜별로 묶어 보여 주고,
 * 지울 때도 그 대화의 그 날짜 범위만 지운다. 예전 대화(방 id)는 지금까지처럼 날짜별로 나뉘어 보인다.
 */
final class CodiConversationDays {
  static final int TITLE_LIMIT = 40;
  private static final Set<String> CONTROL_QUESTIONS = Set.of("", "승인", "초안 취소");

  /** conversation: 턴이 속한 대화 id. */
  record Row(Instant created, String question, String conversation) {
    Row(Instant created, String question) { this(created, question, ""); }
  }

  /**
   * day: YYYY-MM-DD(한국 날짜), title: 그 대화의 그날 첫 질문(없으면 기본 제목), turns: 주고받은 수,
   * conversationId: 열기·지우기에 쓰는 대화 id, current: 지금 이어 가는 대화인가. 최신 날짜가 먼저, 같은 날은 최근 대화가 먼저.
   */
  record Day(String day, String title, int turns, String conversationId, boolean current) {
    Day(String day, String title, int turns) { this(day, title, turns, "", false); }
  }

  record Range(Instant from, Instant until) {}

  private record Key(LocalDate day, String conversation) {}

  private CodiConversationDays() {}

  static List<Day> group(List<Row> rows) {
    return group(rows, "");
  }

  /** rows는 턴 순서(id 오름차순). current: 지금 대화 id. */
  static List<Day> group(List<Row> rows, String current) {
    var groups = new LinkedHashMap<Key, List<Row>>();
    var last = new java.util.HashMap<Key, Integer>();
    for (int i = 0; i < rows.size(); i++) {
      var row = rows.get(i);
      var key = new Key(LocalDate.ofInstant(row.created(), KstTime.ZONE), row.conversation());
      groups.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
      last.put(key, i);
    }
    var keys = new ArrayList<>(groups.keySet());
    keys.sort(java.util.Comparator.comparing(Key::day).thenComparing(last::get).reversed());
    var out = new ArrayList<Day>();
    for (var key : keys)
      out.add(new Day(key.day().toString(), title(groups.get(key)), groups.get(key).size(), key.conversation(),
          !key.conversation().isEmpty() && key.conversation().equals(current)));
    return List.copyOf(out);
  }

  static String title(List<Row> rows) {
    for (var row : rows) {
      String q = row.question() == null ? "" : row.question().strip().replaceAll("\\s+", " ");
      if (CONTROL_QUESTIONS.contains(q)) continue;
      String safe = McpRedaction.text(q);
      return safe.codePointCount(0, safe.length()) <= TITLE_LIMIT ? safe
          : safe.substring(0, safe.offsetByCodePoints(0, TITLE_LIMIT)) + "…";
    }
    return "승인·첨부 대화";
  }

  /** 한국 날짜 하루의 [시작, 다음 날 시작) 범위. */
  static Range range(LocalDate day) {
    return new Range(day.atStartOfDay(KstTime.ZONE).toInstant(), day.plusDays(1).atStartOfDay(KstTime.ZONE).toInstant());
  }
}
