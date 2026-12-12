package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.Map;

/**
 * 다음 동작 하나를 고르는 두뇌. 코디가 이미 쓰는 화면 조작 두뇌(CodiPhonePlanner, CODI_DEFAULT_BRAIN·자리별 공급자를 따르고
 * Claude 쪽은 Prompt Caching)를 그대로 감싼다. 도구 이름: phone_screen·phone_tap·phone_type·phone_scroll·phone_back·
 * phone_open_app·phone_open_link(도우미 두뇌만: 앱 딥링크·웹 주소 바로 열기)·phone_ask_approval·phone_done.
 */
public interface PhoneBrain {
  record Move(String tool, Map<String, Object> args) {}

  Move next(String goal, String observation, String jpegBase64);
}
