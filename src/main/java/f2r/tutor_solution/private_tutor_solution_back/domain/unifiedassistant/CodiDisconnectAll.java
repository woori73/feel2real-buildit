package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomLinks;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalAccess;
import org.springframework.stereotype.Service;

/**
 * 「모든 연결 끊기」(원장 본인만): 바깥 AI 연결(MCP OAuth) 폐기 + 모든 비서방 글쓰기 링크 끄기 + 내 폰 연결 열쇠 삭제·연결 닫기.
 * 세 가지는 각각 다시 눌러도 같은 결과(이미 끊긴 것은 세지 않음)다. 코디 앱 내부 연결은 바깥 비서가 아니므로 남긴다.
 */
@Service
public class CodiDisconnectAll {
  /** 끊은 개수. phoneHelper는 켜져 있던 내 폰 연결 열쇠를 지웠으면 1, 없었으면 0. */
  public record Result(int mcpConnections, int assistantRoomLinks, int phoneHelper) {}

  private final McpOAuth oauth;
  private final AssistantRoomLinks links;
  private final PhonePortalAccess phone;

  public CodiDisconnectAll(McpOAuth oauth, AssistantRoomLinks links, PhonePortalAccess phone) {
    this.oauth = oauth;
    this.links = links;
    this.phone = phone;
  }

  public Result run(AuthenticatedPrincipal owner) {
    int mcp = oauth.disconnectAll(owner);
    int roomLinks = links.revokeAll(owner);
    boolean helper = phone.revokeActive(owner.userId());
    return new Result(mcp, roomLinks, helper ? 1 : 0);
  }
}
