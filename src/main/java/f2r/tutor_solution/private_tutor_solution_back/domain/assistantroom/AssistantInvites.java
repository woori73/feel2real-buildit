package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「비서 모으기」 [방에 초대](원장 지시 2026-12-12). 사용자의 기본 방 「내 비서방」을 (없으면 만들고) 그 방에 비서를 부르는 한 줄 지시문을 만든다.
 * 링크로 들어오는 비서는 그 방 하나에만 쓰는 비서 전용 링크를 새로 만들고, F2R 연결(MCP)로 들어오는 비서는 방 번호만 알려 준다.
 * 지시문은 코디 앱이 그 비서 앱의 공유 화면에 채워 열고, 사용자는 보내기만 누른다. 지시문에는 링크 외의 열쇠·비밀번호·개인정보를 넣지 않는다.
 */
@Service
public class AssistantInvites {
  /** 공유 화면에 채울 지시문 최대 길이(안드로이드 공유 글 한도보다 충분히 작게). */
  static final int SHARE_LIMIT = 600;

  /** url·expiresAt은 링크로 들어오는 비서만 있다(MCP는 null). androidPackage는 코디 앱이 공유 화면을 열 앱. */
  /** helper: 코디 도우미가 그 앱에 지시문을 넣고 보내기까지 맡았는가(연결돼 있을 때만). */
  public record Invite(AssistantRoomService.RoomView room, String assistantId, String assistantName,
      AssistantCatalog.Join join, String url, String expiresAt, String shareText, String androidPackage, boolean helper) {
    public Invite withHelper(boolean started) {
      return new Invite(room, assistantId, assistantName, join, url, expiresAt, shareText, androidPackage, started);
    }
  }

  /** 링크로 읽기만 하는 비서(READ)의 답을 사용자가 붙여 넣어 올릴 때 한 번에 받는 최대 길이. */
  static final int RELAY_LIMIT = 4000;

  private final AssistantRoomService rooms;
  private final AssistantRoomLinks links;
  private final AssistantCatalog catalog;

  public AssistantInvites(AssistantRoomService rooms, AssistantRoomLinks links, AssistantCatalog catalog) {
    this.rooms = rooms;
    this.links = links;
    this.catalog = catalog;
  }

  /** base: 링크 앞에 붙일 사이트 주소(예: https://feel2real.co.kr). */
  public Invite invite(AuthenticatedPrincipal owner, String assistantId, String base) {
    return invite(owner, assistantId, null, base);
  }

  /**
   * roomId: 링크를 만들 비서방(내 방이어야 한다, 없으면 404). null이면 기본 방 「내 비서방」(없으면 만든다).
   * 링크로 들어오는 비서는 같은 이름의 이전 링크를 끄고 새 링크를 만든다(원장이 직접 「새 링크」를 원할 때만 부른다).
   */
  public Invite invite(AuthenticatedPrincipal owner, String assistantId, Long roomId, String base) {
    var entry = catalog.find(assistantId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "비서 목록에 없는 비서입니다."));
    if (entry.status() != AssistantCatalog.Status.AVAILABLE)
      throw new ResponseStatusException(HttpStatus.CONFLICT, entry.name() + "는 아직 나오지 않았어요. 나오면 알려 드릴게요.");
    var room = roomId == null ? rooms.ensureDefault(owner) : AssistantRoomService.view(rooms.room(owner, roomId));
    if (entry.join() == AssistantCatalog.Join.MCP) {
      String text = shareText(mcpInstruction(entry, room));
      return new Invite(room, entry.id(), entry.name(), entry.join(), null, null, text, entry.androidPackage(), false);
    }
    var issued = links.issue(owner, room.roomId(), entry.roomLabel());
    String url = base + issued.path();
    return new Invite(room, entry.id(), entry.name(), entry.join(), url, issued.expiresAt(),
        shareText(entry.join() == AssistantCatalog.Join.READ ? readInstruction(entry, url) : linkInstruction(entry, url)),
        entry.androidPackage(), false);
  }

  /** 비서 id·이름·비서방 이름 중 하나로 목록의 비서를 찾는다(대소문자·앞뒤 빈칸 무시). */
  public java.util.Optional<AssistantCatalog.Entry> resolve(String idOrName) {
    if (idOrName == null || idOrName.isBlank()) return java.util.Optional.empty();
    var byId = catalog.find(idOrName);
    if (byId.isPresent()) return byId;
    String key = idOrName.strip();
    return catalog.entries().stream()
        .filter(e -> e.name().equalsIgnoreCase(key) || (e.roomLabel() != null && e.roomLabel().equalsIgnoreCase(key)))
        .findFirst();
  }

  /** 지금 초대할 수 있는 비서들의 id(모르는 이름을 받았을 때 알려 준다). */
  public java.util.List<String> availableIds() {
    return catalog.entries().stream().filter(e -> e.status() == AssistantCatalog.Status.AVAILABLE)
        .map(AssistantCatalog.Entry::id).toList();
  }

  /**
   * 읽기만 하는 비서(READ)의 답 가져오기: 사용자가 그 앱의 답을 붙여 넣고 누르면 내 비서방에 「{방 이름} · 코디 전달」(RELAYED)로 올린다.
   * 사용자가 누른 것이 승인이다. 같은 requestId 재전송은 한 글.
   */
  public AssistantRoomService.PostView relay(AuthenticatedPrincipal owner, String assistantId, String requestId, String body) {
    var entry = catalog.find(assistantId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "비서 목록에 없는 비서입니다."));
    if (entry.join() != AssistantCatalog.Join.READ)
      throw new ResponseStatusException(HttpStatus.CONFLICT, entry.name() + "는 비서방에 직접 글을 써요.");
    if (body == null || body.isBlank() || body.length() > RELAY_LIMIT)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "붙여 넣은 답이 비었거나 너무 길어요(" + RELAY_LIMIT + "자 이내).");
    var room = rooms.ensureDefault(owner);
    return rooms.postAsRelay(owner, room.roomId(), requestId, entry.roomLabel(), body, null);
  }

  /** 링크로 읽기만 하는 비서에게 보낼 한 줄: 읽고 이 대화에 답하면 사용자가 코디로 옮긴다. */
  static String readInstruction(AssistantCatalog.Entry entry, String url) {
    return url + " 이 링크는 내 F2R 비서방이야. 열어서 글을 끝까지 읽고 「" + entry.roomLabel()
        + "」로서 네가 맡을 수 있는 일과 의견을 이 대화에 답해 줘. 글이 없으면 인사와 맡을 수 있는 일만 답해 줘."
        + " 비서방에는 내가 코디로 옮길게. 학생 이름·연락처·비밀번호는 쓰지 마.";
  }

  /** 링크로 들어오는 비서에게 보낼 한 줄. 링크 하나가 그 방 하나에만 글을 쓰게 한다. */
  static String linkInstruction(AssistantCatalog.Entry entry, String url) {
    return url + " 이 링크는 내 F2R 비서방이야. 열어서 글을 끝까지 읽고 「" + entry.roomLabel()
        + "」 이름으로 네가 맡을 수 있는 일과 의견을 남겨 줘. 새 글이 없으면 올리지 마. 학생 이름·연락처·비밀번호는 쓰지 마.";
  }

  /** F2R 연결(MCP)로 들어오는 비서에게 보낼 한 줄. 링크 없이 방 번호만. */
  static String mcpInstruction(AssistantCatalog.Entry entry, AssistantRoomService.RoomView room) {
    return "F2R 연결로 「" + room.title() + "」(roomId " + room.roomId() + ")을 assistant_room_read로 끝까지 읽고 「"
        + entry.roomLabel() + "」 이름으로 네가 맡을 수 있는 일과 의견을 assistant_room_post로 올려 줘."
        + " F2R 연결이 아직 없으면 연결하는 방법만 알려 줘. 학생 이름·연락처·비밀번호는 쓰지 마.";
  }

  /** 공유 지시문 마지막 확인: 한 줄·길이·비밀 모양(열쇠·비밀번호 값)이 없어야 한다. 있으면 보내지 않는다. */
  static String shareText(String text) {
    String line = text.replaceAll("[\\r\\n]+", " ").strip();
    if (line.isEmpty() || line.length() > SHARE_LIMIT || !McpRedaction.withoutCredentials(line).equals(line))
      throw new IllegalStateException("초대 지시문을 만들지 못했습니다.");
    return line;
  }
}
