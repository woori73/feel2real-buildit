package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskService;

/**
 * 서버 작업자의 작업별 설정(지시문·도구 범위)을 한곳에 둔다. 구현을 바꿔 끼울 수 있다.
 * 확정·되돌리기 도구는 구현과 관계없이 {@link ServerWorker}가 막는다.
 */
public interface ServerTaskPlaybook {
  /** 작업 종류의 시스템 지시문. */
  String system(String type);

  /** 작업 하나의 첫 메시지. */
  String brief(ServerTaskService.Claimed job);

  /** 이 작업 종류에서 부를 수 있는 도구인지. */
  boolean allowed(String type, String tool);
}
