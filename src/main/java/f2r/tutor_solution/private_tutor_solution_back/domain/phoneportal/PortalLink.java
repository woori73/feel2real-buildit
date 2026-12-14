package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.io.IOException;

/** 휴대폰 한 대와의 살아 있는 연결 하나(WebSocket 세션 또는 시험용 가짜 Portal). */
public interface PortalLink {
  void send(String text) throws IOException;

  void ping() throws IOException;

  void close(int code, String reason);
}
