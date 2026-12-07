package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

/** Bounded extractive memory. Tool payloads and credentials never enter this text. */
final class CodiConversationSummary {
  private CodiConversationSummary() {}

  static String add(String previous, String question, String answer) {
    String line = excerpt(question) + " → " + excerpt(answer);
    String combined = previous.isEmpty() ? line : previous + "\n" + line;
    if (combined.length() <= 1800) return combined;
    return combined.substring(combined.indexOf('\n', combined.length() - 1800) + 1);
  }

  private static String excerpt(String text) {
    String single = text.strip().replaceAll("\\s+", " ");
    return single.length() <= 160 ? single : single.substring(0, 159) + "…";
  }
}
