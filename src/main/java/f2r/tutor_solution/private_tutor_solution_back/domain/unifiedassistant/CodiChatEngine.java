package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.List;

/** A provider sees only the public messages of one authenticated conversation. */
public interface CodiChatEngine {
  record PublicExchange(String question, String answer) {}
  record SourceLink(String title, String url) {}
  record PublicAnswer(String text, List<SourceLink> sources, String model, CodiMessages.Usage usage) {
    public PublicAnswer(String text, List<SourceLink> sources, String model) { this(text, sources, model, null); }
    public PublicAnswer(String text, List<SourceLink> sources) { this(text, sources, ""); }
  }

  void requireAvailable();
  PublicAnswer reply(List<PublicExchange> history, String question, boolean webSearch);
}
