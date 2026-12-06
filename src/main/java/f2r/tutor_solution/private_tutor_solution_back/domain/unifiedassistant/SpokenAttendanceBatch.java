package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Only complete imperative clauses qualify. Questions and free conversation stay in the agent. */
record SpokenAttendanceBatch(String className, String classEvent, List<Name> names) {
  record Name(String query, String type) {
    String withoutParticle() { return query.replaceFirst("(?<=[가-힣]{2})(?:은|는|만)$", ""); }
  }
  private static final Pattern CLAUSE = Pattern.compile(
      "\\G\\s*(.+?)\\s*(출석|등원|결석|지각|조퇴)(?:하고|하고서|\\s*그리고|\\s*,|해\\s*(?:줘|주세요)[.!]?$|[.!]?$)\\s*");
  private static final Pattern CLASS = Pattern.compile("([가-힣A-Za-z0-9]+반)\\s*전원");
  private static final Set<String> OTHER = Set.of("오늘", "어제", "내일", "누가", "학생", "지금", "마지막", "아직");

  static SpokenAttendanceBatch parse(String message) {
    if (message == null) return null;
    String text = message.strip();
    var names = new ArrayList<Name>();
    String className = null, classEvent = null;
    int end = 0;
    var clauses = CLAUSE.matcher(text);
    while (clauses.find()) {
      String target = clauses.group(1).strip();
      String type = switch (clauses.group(2)) {
        case "결석" -> "ABSENT";
        case "지각" -> "LATE";
        case "조퇴" -> "EARLY_LEAVE";
        default -> "CHECK_IN";
      };
      var roster = CLASS.matcher(target);
      if (roster.matches()) {
        if (end != 0) return null;
        className = roster.group(1);
        classEvent = type;
      } else {
        for (String word : target.split("\\s*(?:,|그리고|하고)\\s*|\\s+")) {
          if (word.isEmpty()) continue;
          if (!word.matches("[가-힣]{2,6}") || OTHER.contains(word)) return null;
          names.add(new Name(word, type));
        }
      }
      end = clauses.end();
    }
    if (end != text.length() || className == null && names.size() < 2) return null;
    return new SpokenAttendanceBatch(className, classEvent, List.copyOf(names));
  }
}
