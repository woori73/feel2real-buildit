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
 * 코디 대화는 끝나지 않는 한 방이다. 지난 대화 목록은 한국 날짜별 묶음으로 보여 주고, 지울 때도 그 날짜 범위만 지운다.
 */
final class CodiConversationDays {
  static final int TITLE_LIMIT = 40;
  private static final Set<String> CONTROL_QUESTIONS = Set.of("", "승인", "초안 취소");

  record Row(Instant created, String question) {}

  /** day: YYYY-MM-DD(한국 날짜), title: 그날 첫 질문(없으면 기본 제목), turns: 그날 주고받은 수. 최신 날짜가 먼저. */
  record Day(String day, String title, int turns) {}

  record Range(Instant from, Instant until) {}

  private CodiConversationDays() {}

  static List<Day> group(List<Row> rows) {
    var days = new LinkedHashMap<LocalDate, List<Row>>();
    for (var row : rows) days.computeIfAbsent(LocalDate.ofInstant(row.created(), KstTime.ZONE), d -> new ArrayList<>()).add(row);
    var out = new ArrayList<Day>();
    days.forEach((day, list) -> out.add(new Day(day.toString(), title(list), list.size())));
    out.sort((a, b) -> b.day().compareTo(a.day()));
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
