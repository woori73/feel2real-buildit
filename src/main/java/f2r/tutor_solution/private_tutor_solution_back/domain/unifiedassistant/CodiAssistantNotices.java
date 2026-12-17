package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneNotice;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서 알림 받기(원장 2026-12-17 「뮤즈·피클·버드 등이 알람을 보내면 코디가 캐치해 클로드 두뇌에게 알려 미리 준비」).
 * 코디 손 연결(내 폰 연결)로 들어온 비서 앱 알림을 내 비서방에 「{비서} · 코디 전달」 글로 남긴다. Claude 두뇌는 비서방을 읽고 먼저 준비해
 * 원장에게 제안하며, 실행은 원장 승인 뒤에만 한다. 같은 알림은 한 번만 남는다.
 */
@Component
class CodiAssistantNotices {
  static final int NAME_LIMIT = 20;
  static final int TEXT_LIMIT = 200;
  private static final Logger LOG = LoggerFactory.getLogger(CodiAssistantNotices.class);
  private final AssistantRoomService rooms;
  private final UserRepository users;

  CodiAssistantNotices(AssistantRoomService rooms, UserRepository users) {
    this.rooms = rooms;
    this.users = users;
  }

  /** 코디 손이 보낸 알림. 그 휴대폰 주인의 비서방에 남긴다. 실패해도 휴대폰 연결은 그대로 둔다. */
  @EventListener
  void received(PhoneNotice event) {
    var owner = users.findById(event.userId())
        .map(u -> new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name())).orElse(null);
    if (owner == null) return;
    var n = event.notice();
    try {
      post(owner, n.app(), n.title(), n.text(), n.key());
    } catch (RuntimeException skipped) {
      LOG.info("assistant notice skipped user={} reason={}", event.userId(), skipped.getClass().getSimpleName());
    }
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
