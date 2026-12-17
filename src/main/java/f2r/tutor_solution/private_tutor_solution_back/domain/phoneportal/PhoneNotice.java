package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

/** 코디 손 연결로 들어온 비서 알림(원장 2026-12-17 「비서 앱 알림을 코디가 캐치」). 받는 쪽이 비서방에 남긴다. */
public record PhoneNotice(long userId, PortalProtocol.Notice notice) {}
