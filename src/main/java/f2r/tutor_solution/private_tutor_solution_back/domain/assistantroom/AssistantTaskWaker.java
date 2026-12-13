package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;

/**
 * 맡긴 비서에게 지시를 보내는 선택 연결점. 빈이 있으면 맡기기 승인 뒤 호출하고(true면 IN_PROGRESS),
 * 없으면 맡기기 결과의 handoffMessage를 휴대폰 넘기기 카드(phone_action DELEGATE, 보내기는 사용자)에 쓴다.
 */
public interface AssistantTaskWaker {
  /** 보냈으면(또는 보내는 중이면) true. 실패해도 맡긴 일은 그대로 남는다. */
  boolean wake(AuthenticatedPrincipal owner, String assignee, String message);
}
