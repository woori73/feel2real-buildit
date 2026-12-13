package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 화면의 「맡긴 일」: 목록, 보냄 표시(휴대폰 넘기기 카드에서 그 비서 앱을 열었을 때), 그만두기.
 * 맡기기 자체는 코디 대화의 승인 카드(assistant_task_assign)로만 한다.
 */
@RestController
@RequestMapping(AssistantTaskApi.API)
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class AssistantTaskApi {
  static final String API = AssistantRoomApi.API + "/tasks";

  private final AssistantTaskBoard board;

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  @GetMapping
  List<AssistantTaskBoard.TaskView> list(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return board.list(owner);
  }

  @PostMapping("/{taskId}/sent")
  AssistantTaskBoard.TaskView sent(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long taskId,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return board.markSent(owner, taskId);
  }

  @PostMapping("/{taskId}/fail")
  AssistantTaskBoard.TaskView fail(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long taskId,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return board.fail(owner, taskId);
  }

  private void requireOrigin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    String origin = request.getHeader("Origin");
    if (origin == null || !origins.contains(origin))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }
}
