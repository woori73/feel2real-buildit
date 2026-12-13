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
  /**
   * 한 턴(질문 → 답)에 모델이 쓸 수 있는 시간. 턴은 HTTP 연결과 떨어져 서버 작업(CodiTurnJobs)으로 돌고 방 차례(lease)도
   * 계속 늘리므로, 화면 연결 시간(예전 240초)에 맞출 까닭이 없다. 긴 일(비서방 정리·올리기)이 도구를 다 쓰고도 4분에서
   * 잘려 「답변을 완료하지 못했습니다」가 되던 일(2026-12-12 실사용)을 막는다. 끝없이 도는 것만 막는 바깥 한계다.
   */
  static final Duration TURN_BUDGET = Duration.ofMinutes(15);
  @org.springframework.context.annotation.Bean
  static java.time.InstantSource codiAgentTime() { return java.time.InstantSource.system(); }


}
