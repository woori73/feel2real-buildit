package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 회원이 적은 불편한 점·바라는 기능을 운영 비서방에 이름 없이 올린다(원장 지시 2026-12-23). */
@RestController
@RequestMapping("/api/dashboard/codi-agent/member-feedback")
class CodiMemberFeedbackController {
  static final String FROM = "카페 회원 의견";
  static final int LIMIT = 1000;
  private final AssistantRoomService rooms;
  private final long roomId;
  private final List<String> origins;

  CodiMemberFeedbackController(AssistantRoomService rooms, @Value("${buildit.codi-app.feedback-room-id:1}") long roomId,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.rooms = rooms;
    this.roomId = roomId;
    this.origins = origins;
  }

  record Feedback(String text, String requestId) {}

  @PostMapping
  @PreAuthorize("@codiMemberGate.allows(principal)")
  Map<String, Boolean> send(@RequestHeader(value = "Origin", defaultValue = "") String origin, @RequestBody Feedback feedback) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    String text = feedback.text() == null ? "" : feedback.text().strip();
    if (text.isEmpty() || text.length() > LIMIT)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "의견은 1~" + LIMIT + "자로 써 주세요.");
    rooms.postFeedback(roomId, feedback.requestId(), FROM, "[회원 앱 의견]\n" + text);
    return Map.of("sent", true);
  }
}
