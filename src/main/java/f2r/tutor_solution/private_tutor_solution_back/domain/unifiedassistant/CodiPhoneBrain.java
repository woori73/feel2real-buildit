package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneBrain;
import org.springframework.stereotype.Component;

/**
 * 내 폰 연결(Portal) 작업의 두뇌 = 코디가 이미 쓰는 화면 조작 두뇌 그대로(CodiPhonePlanner).
 * 공급자·모델은 CodiBrain(CODI_DEFAULT_BRAIN·자리별 공급자)이 정하고, Claude 쪽 요청은 시스템·도구에 Prompt Caching이 붙어 있다.
 */
@Component
final class CodiPhoneBrain implements PhoneBrain {
  private final CodiPhonePlanner planner;

  CodiPhoneBrain(CodiPhonePlanner planner) {
    this.planner = planner;
  }

  @Override
  public Move next(String goal, String observation, String jpegBase64) {
    return next(goal, observation, jpegBase64, null);
  }

  @Override
  public Move next(String goal, String observation, String jpegBase64, String eye) {
    var move = planner.next(goal, observation, jpegBase64, true, eye);
    return new Move(move.tool(), move.args(), move.note(), spend(move));
  }

  static Spend spend(CodiPhonePlanner.Move move) {
    var u = move.usage();
    if (u == null) return null;
    return new Spend(move.model(), u.input(), u.output(), u.read(), u.write());
  }
}
