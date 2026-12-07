package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.Duration;
import org.springframework.stereotype.Component;

@Component("codiLimits")
public class CodiLimits {
  public static final int INPUT = 100_000;
  static final int OUTPUT_TOKENS = 4096;
  static final int OUTPUT_CHARS = 24_576;
  static final int HISTORY = 20;
  static final int CONTEXTS = 32;
  static final Duration MEMORY = Duration.ofHours(24);
  @org.springframework.context.annotation.Bean
  static java.time.InstantSource codiAgentTime() { return java.time.InstantSource.system(); }

  public int getInputChars() { return INPUT; }
}
