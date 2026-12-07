package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.Duration;
import org.springframework.stereotype.Component;

@Component("codiLimits")
public class CodiLimits {
  static final int OUTPUT_TOKENS = 16_384;
  static final int DEEP_OUTPUT_TOKENS = 32_768;
  static final int WEB_USES = 25;
  static final int HISTORY = 64;
  static final int CONTEXTS = 32;
  static final Duration MEMORY = Duration.ofHours(24);
  @org.springframework.context.annotation.Bean
  static java.time.InstantSource codiAgentTime() { return java.time.InstantSource.system(); }


}
