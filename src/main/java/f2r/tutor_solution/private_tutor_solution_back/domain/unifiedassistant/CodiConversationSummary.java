package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

/** Bounded extractive memory. Tool payloads and credentials never enter this text. */
final class CodiConversationSummary {
  private CodiConversationSummary() {}

  static String add(String previous, String question, String answer) {
    String line = excerpt(question) + " → " + excerpt(answer);
    String combined = previous.isEmpty() ? line : previous + "\n" + line;
    if (combined.length() <= 8192) return combined;
    // Keep the opening goal when newer facts push older exchanges out of the summary.
    int firstEnd = combined.indexOf('\n');
    String opening = combined.substring(0, firstEnd + 1);
    int start = combined.indexOf('\n', combined.length() - (8192 - opening.length()));
    return opening + combined.substring(start + 1);
  }

  private static String excerpt(String text) {
    String single = text.strip().replaceAll("\\s+", " ");
    return single.length() <= 160 ? single : single.substring(0, 159) + "…";
  }
}
