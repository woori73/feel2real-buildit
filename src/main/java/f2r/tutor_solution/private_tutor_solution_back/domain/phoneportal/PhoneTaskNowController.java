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

  /**
   * 떠 있는 코디에 말한 것을 보내기 없이 바로 코디 손에게 맡긴다(원장 2026-12-17 「말하면 바로 실행」, 코디 = 코디 손).
   * 휴대폰 작업이 원장에게 묻는 중이면 그 말을 답으로 넘긴다. 결제·송금·삭제·보내기 같은 마지막 단추는 지금처럼 말풍선에서 묻는다.
   */
  @PostMapping("/api/codi/phone/now/start")
  ResponseEntity<Map<String, Object>> start(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam("text") String text) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(begin(tasks, principal.userId(), text,
        java.util.Set.of("ADMIN", "TUTOR").contains(principal.role())));
  }

  static final java.time.Duration START_WAIT = java.time.Duration.ofSeconds(2);

  /** 말 한마디로 휴대폰 작업 시작. staff(원장·강사)면 모델 판단 스위치가 꺼져 있어도 하이쿠로 스스로 판단한다(하루 횟수 있음). started: 코디 손이 받았는가. line: 말풍선에 보일 한 줄. */
  static Map<String, Object> begin(PhoneTaskRunner tasks, long userId, String text, boolean staff) {
    Map<String, Object> body = new LinkedHashMap<>();
    String said = text == null ? "" : text.strip();
    if (said.length() < 2) {
      body.put("started", false);
      body.put("line", "못 들었어요. 다시 말씀해 주세요.");
      return body;
    }
    if (tasks.asking(userId) != null && tasks.reply(userId, said)) {
      body.put("started", true);
      body.put("line", "답을 넘겼어요: " + said);
      return body;
    }
    var result = tasks.start(userId, said, (staff ? PhoneTaskRunner.SPOKEN : "floating-") + java.util.UUID.randomUUID(), START_WAIT, null);
    var status = result.status();
    boolean started = switch (status) {
      case DONE, RUNNING, NEEDS_APPROVAL, HUMAN_INPUT, STEP_LIMIT, TIMEOUT -> true;
      default -> false;
    };
    body.put("started", started);
    body.put("status", status.name());
    String summary = result.summary() == null ? "" : result.summary().strip();
    body.put("line", status == PhoneTaskRunner.Status.RUNNING ? "코디 손이 시작했어요: " + said
        : summary.isEmpty() ? (started ? "코디 손이 시작했어요: " + said : "지금은 휴대폰을 움직일 수 없어요.") : summary);
    return body;
  }

  /** 말풍선 한 줄: 진행 중이면 목표와 마지막 진행, 원장님이 할 단계면 yourTurn. */
  static Map<String, Object> view(PhoneTaskRunner.Snapshot snap) {
    Map<String, Object> body = new LinkedHashMap<>();
    boolean running = snap != null && snap.runningGoal() != null
        && !PhoneTaskLoop.DIRECT_GOAL.equals(snap.runningGoal());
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
