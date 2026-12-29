package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 화면 함께 보기: PC 코디가 구독 AI의 일을 가져가고 화면을 돌려주는 통로. PC 코디 열쇠로만 연다. */
@RestController
class PcShareController {
  static final Duration POLL = Duration.ofSeconds(25);
  static final int MAX_PICTURE = 6 * 1024 * 1024;

  private final PcHandController hands;
  private final PcShare share;

  PcShareController(PcHandController hands, PcShare share) {
    this.hands = hands;
    this.share = share;
  }

  record Answer(String id, Map<String, Object> report, String picture) {}

  @PostMapping("/api/pc-hand/share/next")
  ResponseEntity<PcShare.Order> next(HttpServletRequest request) throws InterruptedException {
    var order = share.next(user(request), key(request), POLL);
    return order == null ? ResponseEntity.noContent().build() : ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(order);
  }

  @PostMapping("/api/pc-hand/share/answer")
  ResponseEntity<Void> answer(HttpServletRequest request, @RequestBody Answer input) {
    long user = user(request);
    if (input.report() == null || input.picture() != null && input.picture().length() > MAX_PICTURE)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    byte[] picture;
    try {
      picture = input.picture() == null ? null : Base64.getDecoder().decode(input.picture());
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
    share.answer(user, key(request), input.id(), new PcShare.Seen(input.report(), picture));
    return ResponseEntity.noContent().build();
  }

  /** PC마다 로그인 열쇠가 다르다. 열쇠 자체는 남기지 않고 지문만 쓴다. */
  private static String key(HttpServletRequest request) {
    return PcHandCodes.challengeOf(java.util.Objects.toString(request.getHeader("Authorization"), ""));
  }

  private long user(HttpServletRequest request) {
    var owner = hands.owner(request);
    if (owner == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "코디에 다시 로그인해 주세요.");
    return owner.userId();
  }
}
