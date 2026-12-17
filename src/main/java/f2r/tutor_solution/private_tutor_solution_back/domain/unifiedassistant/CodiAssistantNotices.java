package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서 알림 받기(원장 2026-12-17 「뮤즈·피클·버드 등이 알람을 보내면 코디가 캐치해 클로드 두뇌에게 알려 미리 준비」).
 * 코디 앱이 서명된 기기 통로로 넘긴 비서 앱 알림을 내 비서방에 「{비서} · 코디 전달」 글로 남긴다. Claude 두뇌는 비서방을 읽고 먼저 준비해
 * 원장에게 제안하며, 실행은 원장 승인 뒤에만 한다. 같은 알림은 한 번만 남는다.
 */
@Component
class CodiAssistantNotices {
  static final int NAME_LIMIT = 20;
  static final int TEXT_LIMIT = 200;
  private final AssistantRoomService rooms;

  CodiAssistantNotices(AssistantRoomService rooms) {
    this.rooms = rooms;
  }

  AssistantRoomService.PostView post(
      AuthenticatedPrincipal owner, String app, String title, String text, String key) {
    String name = clean(app, NAME_LIMIT);
    String head = clean(title, TEXT_LIMIT), body = clean(text, TEXT_LIMIT);
    if (name.isEmpty() || (head.isEmpty() && body.isEmpty()) || key == null || key.isBlank())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    long room = rooms.ensureDefault(owner).roomId();
    return rooms.postAsRelay(owner, room, requestId(owner.userId(), key), name, body(head, body), null);
  }

  /** 같은 사용자·같은 알림이면 같은 값(다시 보내도 글이 하나). */
  static String requestId(long userId, String key) {
    return UUID.nameUUIDFromBytes(("notice|" + userId + "|" + key).getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  static String body(String title, String text) {
    StringBuilder out = new StringBuilder("[알림] ");
    out.append(title.isEmpty() ? text : title);
    if (!title.isEmpty() && !text.isEmpty()) out.append('\n').append(text);
    return out.toString();
  }

  /** 한 줄로, 4자리 이상 숫자 덩어리(인증번호·계좌)는 가리고, 길면 자른다. */
  static String clean(String raw, int limit) {
    if (raw == null) return "";
    String text = raw.replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ").strip();
    text = text.replaceAll("\\d[\\d\\- ]{2,}\\d", "****");
    return text.length() <= limit ? text : text.substring(0, limit - 1) + "…";
  }
}
