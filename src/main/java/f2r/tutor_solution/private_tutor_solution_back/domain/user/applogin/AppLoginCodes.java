package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 크롬 로그인 → 코디 앱으로 넘기는 한 번 쓰는 코드(3분, 한 번만). 서버 한 대라 메모리에 둔다. */
@Component
public class AppLoginCodes {
  static final long TTL_SECONDS = 180;
  private record Entry(long userId, Instant expires) {}

  private final Map<String, Entry> codes = new ConcurrentHashMap<>();
  private final SecureRandom random;
  private final Clock clock;

  @Autowired
  public AppLoginCodes() {
    this(new SecureRandom(), Clock.systemUTC());
  }

  AppLoginCodes(SecureRandom random, Clock clock) {
    this.random = random;
    this.clock = clock;
  }

  /** 이 사용자에게 새 코드를 만든다. */
  public String issue(long userId) {
    Instant now = clock.instant();
    codes.values().removeIf(e -> e.expires().isBefore(now));
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    codes.put(code, new Entry(userId, now.plusSeconds(TTL_SECONDS)));
    return code;
  }

  /** 코드를 한 번 쓰고 지운다. 없거나 지났으면 빈 값. */
  public Optional<Long> consume(String code) {
    if (code == null) return Optional.empty();
    Entry e = codes.remove(code);
    if (e == null || e.expires().isBefore(clock.instant())) return Optional.empty();
    return Optional.of(e.userId());
  }
}
