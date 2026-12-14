package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;

/**
 * 내신 문항 그림(2회부터)을 전 회차 권한이 없는 사람에게 예외로 보여 줄지 정한다(2026-12-11).
 * 원장이 지정한 응시 기록 열람자(강사)가 학생과 함께 틀린 문항을 점검할 때, 그 학원 응시 기록의 시험 그림만 연다.
 * 구현은 재원생 앱 쪽(StudentExamImageAccess)에 있다.
 */
public interface NaesinImageViewerAccess {
  boolean canView(AuthenticatedPrincipal principal, String imagePath);
}
