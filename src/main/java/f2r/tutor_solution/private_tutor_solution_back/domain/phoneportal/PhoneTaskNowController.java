package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 「작업 화면 위 코디」(원장 2026-12-16): 코디 앱이 다른 앱 위에 띄우는 작은 말풍선이 읽는 지금 휴대폰 작업.
 * 코디가 무엇을 하는지, 원장님이 지금 할 일이 있는지만 준다. 로그인하려고 코디 대화로 돌아가 카드를 찾지 않게 한다.
 */
@RestController
class PhoneTaskNowController {
  static final String YOUR_TURN = "원장님 차례";
  private final PhoneTaskRunner tasks;

  PhoneTaskNowController(PhoneTaskRunner tasks) {
    this.tasks = tasks;
  }

  @GetMapping("/api/codi/phone/now")
  ResponseEntity<Map<String, Object>> now(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    var body = view(tasks.snapshot(principal.userId()));
    if (!Boolean.TRUE.equals(body.get("running"))) {
      String result = tasks.lastResult(principal.userId());
      if (result != null) body.put("result", result);
    }
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  @PostMapping("/api/codi/phone/now/stop")
  ResponseEntity<Map<String, Object>> stop(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("stopped", tasks.cancel(principal.userId())));
  }

  /** 말풍선의 [예]·[아니요](원장 2026-12-16 「앱 화면에서 요청하고 승인받도록」). 묻는 중이 아니면 answered=false. */
  @PostMapping("/api/codi/phone/now/answer")
  ResponseEntity<Map<String, Object>> answer(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam("yes") boolean yes) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("answered", tasks.answer(principal.userId(), yes)));
  }

  /** 말풍선에 쓴 답(phone_ask_user). 묻는 중이 아니면 answered=false. */
  @PostMapping("/api/codi/phone/now/reply")
  ResponseEntity<Map<String, Object>> reply(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam("text") String text) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("answered", tasks.reply(principal.userId(), text)));
  }

  /** 말풍선 한 줄: 진행 중이면 목표와 마지막 진행, 원장님이 할 단계면 yourTurn. */
  static Map<String, Object> view(PhoneTaskRunner.Snapshot snap) {
    Map<String, Object> body = new LinkedHashMap<>();
    boolean running = snap != null && snap.runningGoal() != null;
    body.put("running", running);
    if (!running) return body;
    String last = snap.runningLast();
    boolean yourTurn = last != null && last.startsWith(YOUR_TURN);
    body.put("goal", snap.runningGoal());
    body.put("step", snap.runningStep());
    body.put("yourTurn", yourTurn);
    if (snap.runningAsk() != null) {
      body.put("ask", snap.runningAsk());
      body.put("askFree", !snap.runningAsk().endsWith(" 누를까요?"));
    }
    body.put("line", yourTurn ? last : last == null ? "코디가 하는 중: " + snap.runningGoal() : "코디가 하는 중: " + readable(last));
    return body;
  }

  /** 진행 줄을 사람 말로: 내부 기록 「눌렀음: X」는 「「X」 누름」으로(원장 실사용 2026-12-16: 「눌렀음: 31 파일 등 추가」가 그대로 보임). */
  static String readable(String last) {
    if (last == null) return null;
    String prefix = "눌렀음: ";
    return last.startsWith(prefix) ? "「" + last.substring(prefix.length()).strip() + "」 누름" : last;
  }
}
