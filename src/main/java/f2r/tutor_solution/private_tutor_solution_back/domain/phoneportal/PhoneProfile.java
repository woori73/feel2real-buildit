package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

/**
 * 「휴대폰 알아보기」로 사용자가 동의해 알아 둔 이 휴대폰 요약(기종·OS·내장 앱·Galaxy AI·비서 앱, 원장 2026-12-18).
 * 저장소는 코디 쪽(unifiedassistant)에 있고, 휴대폰 작업 두뇌는 이 창구로만 읽는다. 알아본 것이 없으면 빈 글.
 */
public interface PhoneProfile {
  String note(long userId);

  PhoneProfile NONE = userId -> "";
}
