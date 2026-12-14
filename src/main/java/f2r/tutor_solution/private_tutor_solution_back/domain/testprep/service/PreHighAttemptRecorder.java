package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;

/**
 * 예비고1 모의고사가 끝났을 때(채점 결과가 처음 나올 때) 부른다. 학원에 연결된 학생이면 새 응시 기록에 남기고,
 * 그 밖(공개·연결 없는 회원)은 아무것도 하지 않는다. 같은 응시를 여러 번 알려도 기록은 하나다.
 * 기록이 실패해도 학생의 채점 화면은 막지 않는다(구현이 예외를 삼킨다).
 */
public interface PreHighAttemptRecorder {

  PreHighAttemptRecorder NONE = (principal, sheet) -> { };

  void finished(AuthenticatedPrincipal principal, PreHighSheet sheet);
}
