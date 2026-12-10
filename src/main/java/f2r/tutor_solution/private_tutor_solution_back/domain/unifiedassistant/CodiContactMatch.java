package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 코디 연락처 맞추기. 휴대폰이 주소록 번호를 정규화·SHA-256 해시로 바꿔 보내면, 「나를 찾을 수 있게 하기」를 켠
 * 만 19세 이상 코디 사용자({@link CodiContactAge}) 계정의 번호 해시와 맞춰 본 해시만 돌려준다. 미성년·나이 모름 계정은 맞추지 않는다. 받은 해시는 저장하지 않는다(이 클래스는 요청 값을 어디에도 남기지 않는다).
 */
@Service
class CodiContactMatch {
  static final int MAX_HASHES = 3000;
  private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");
  private static final long CACHE_MILLIS = 10 * 60 * 1000L;

  private final UserRepository users;
  private final CodiContactAge ages;
  private final Clock clock;
  private volatile Map<String, Long> cached = Map.of();
  private volatile long cachedAt = Long.MIN_VALUE;

  @Autowired
  CodiContactMatch(UserRepository users, CodiContactAge ages) { this(users, ages, Clock.systemUTC()); }

  CodiContactMatch(UserRepository users, CodiContactAge ages, Clock clock) { this.users = users; this.ages = ages; this.clock = clock; }

  /** 한국 휴대폰 번호만 「010xxxxxxxx」 꼴로 맞춘다. +82·하이픈·공백을 지우고, 휴대폰이 아니면 null. 휴대폰 앱 JS와 같은 규칙. */
  static String normalize(String raw) {
    if (raw == null) return null;
    String digits = raw.replaceAll("[^0-9]", "");
    if (digits.startsWith("82")) digits = "0" + digits.substring(2);
    return digits.matches("01[016789][0-9]{7,8}") ? digits : null;
  }

  static String hash(String normalized) {
    try {
      byte[] bytes = MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(bytes);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** 보낸 해시 중 코디 사용자(본인 제외)의 해시만 돌려준다. 형식이 틀리거나 너무 많으면 IllegalArgumentException. */
  Set<String> match(long ownerUserId, Collection<String> hashes) {
    if (hashes == null || hashes.size() > MAX_HASHES) throw new IllegalArgumentException("연락처는 한 번에 " + MAX_HASHES + "개까지 맞춰 볼 수 있습니다.");
    Map<String, Long> known = known();
    Set<String> matched = new TreeSet<>();
    for (String value : hashes) {
      if (value == null || !HASH.matcher(value).matches()) throw new IllegalArgumentException("연락처 값 형식이 올바르지 않습니다.");
      Long user = known.get(value);
      if (user != null && user != ownerUserId) matched.add(value);
    }
    return matched;
  }

  /** 설정이 바뀌면 번호 표를 다음 요청에서 다시 읽는다. */
  void forget() { cachedAt = Long.MIN_VALUE; }

  private Map<String, Long> known() {
    long now = clock.millis();
    if (cachedAt != Long.MIN_VALUE && now - cachedAt < CACHE_MILLIS) return cached;
    Map<String, Long> next = new HashMap<>();
    for (Object[] row : users.findCodiContactCandidates()) {
      var facts = CodiContactAge.Facts.of(row);
      if (!ages.matchable(facts)) continue;
      String phone = normalize(facts.phone());
      if (phone != null) next.putIfAbsent(hash(phone), facts.userId());
    }
    cached = Map.copyOf(next);
    cachedAt = now;
    return cached;
  }
}
