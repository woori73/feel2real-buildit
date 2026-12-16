package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.Map;

/**
 * 다음 동작 하나를 고르는 두뇌. 코디가 이미 쓰는 화면 조작 두뇌(CodiPhonePlanner, CODI_DEFAULT_BRAIN·자리별 공급자를 따르고
 * Claude 쪽은 Prompt Caching)를 그대로 감싼다. 도구 이름: phone_screen·phone_tap·phone_type·phone_scroll·phone_back·
 * phone_open_app·phone_open_link(도우미 두뇌만: 앱 딥링크·웹 주소 바로 열기)·phone_ask_approval·phone_done.
 */
public interface PhoneBrain {
  /** note: 모델이 이 동작 앞에 적은 계획 글(없으면 null). 고리는 다음 걸음 관찰 자료의 plan으로 돌려준다. */
  record Move(String tool, Map<String, Object> args, String note, Spend spend) {
    public Move(String tool, Map<String, Object> args) {
      this(tool, args, null, null);
    }

    public Move(String tool, Map<String, Object> args, String note) {
      this(tool, args, note, null);
    }
  }

  /** 한 걸음에 쓴 모델과 토큰(비용 기록용, 원장 2026-12-17 「일마다 비용」). 모르면 null. */
  record Spend(String model, long input, long output, long cacheRead, long cacheWrite) {}

  Move next(String goal, String observation, String jpegBase64);

  /** eye: 이번 작업의 눈 모델(haiku·sonnet·terra). null이면 서버 기본. */
  default Move next(String goal, String observation, String jpegBase64, String eye) {
    return next(goal, observation, jpegBase64);
  }
}
