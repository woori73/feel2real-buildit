package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

/**
 * 휴대폰 작업 중 「이거 기억해 둬」: 지금 화면의 캡처와 요약을 코디 스크랩에 남긴다(원장 2026-12-16).
 * 저장소는 코디 쪽(unifiedassistant)에 있고, 휴대폰 작업은 이 창구로만 부른다.
 */
public interface PhoneKeeper {
  /** 남겼으면 true. image 는 화면 JPEG(캡처를 막는 앱이면 null). */
  boolean keep(long userId, long academyId, String app, String title, String summary, byte[] image);

  PhoneKeeper NONE = (userId, academyId, app, title, summary, image) -> false;
}
