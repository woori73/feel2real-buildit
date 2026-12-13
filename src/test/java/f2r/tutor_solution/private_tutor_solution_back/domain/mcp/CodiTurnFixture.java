package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Set;

/** 다른 패키지 테스트가 코디 턴을 열 수 있게, 패키지 전용 연결 허가 조회를 대신 맞춰 준다. */
public final class CodiTurnFixture {
  private CodiTurnFixture() {}

  public static void grant(McpOAuth oauth, String grant, AuthenticatedPrincipal owner) {
    when(oauth.refreshTicketIdentity(grant)).thenReturn(new McpOAuth.Identity(grant, owner, Set.of(McpOAuth.COORD_DRAFT)));
  }
}
