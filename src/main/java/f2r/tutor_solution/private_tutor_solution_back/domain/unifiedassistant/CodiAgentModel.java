package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.List;
import java.util.Map;

/** Work-only model port. Neither these messages nor F2R tool results enter public conversation memory. */
public interface CodiAgentModel {
  record Part(String type, String text, String id, String name, Map<String, Object> input, boolean error) {
    public static Part text(String text) { return new Part("text", text, null, null, Map.of(), false); }
    public static Part call(String id, String name, Map<String, Object> input) {
      return new Part("tool_use", null, id, name, Map.copyOf(input), false);
    }
    public static Part result(String id, String text, boolean error) {
      return new Part("tool_result", text, id, null, Map.of(), error);
    }
  }
  record Turn(String role, List<Part> parts) {
    public Turn { parts = List.copyOf(parts); }
    public static Turn text(String role, String text) { return new Turn(role, List.of(Part.text(text))); }
  }
  void requireAvailable();
  /** cachePrefix is the last completed history message, before the current human turn. */
  List<Part> workReply(List<Turn> messages, int cachePrefix, String forcedTool);
}
