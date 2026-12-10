package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 연락처 맞추기의 나이 기준(원장 결정 2026-12-10). 만 19세 이상(성인)만 찾고 찾아질 수 있다.
 * <ol>
 *   <li>학원 운영 계정(원장·강사 TUTOR, 관리자 ADMIN)은 성인으로 본다(지금까지 맞추기를 쓰던 계정).</li>
 *   <li>생일·나이 칸은 없다. 학교·학년 기록(학생 프로필, Google 학생 가입)이 있으면 초·중·고 학생이므로 미성년으로 본다.</li>
 *   <li>그 밖에는 나이를 모르므로 미성년으로 본다. 본인이 「만 19세 이상입니다」를 확인하면 성인으로 본다.</li>
 * </ol>
 */
@Service
class CodiContactAge {
  enum Age { ADULT, MINOR, UNKNOWN }

  /** [userId, phone, role, school, adultConfirmed] 한 줄. */
  record Facts(long userId, String phone, String role, boolean school, boolean adultConfirmed) {
    Age age() { return classify(role, school, adultConfirmed); }

    static Facts of(Object[] row) {
      return new Facts(((Number) row[0]).longValue(), (String) row[1], (String) row[2], bool(row[3]), bool(row[4]));
    }
  }

  private final UserRepository users;
  private final Clock clock;
  /** 처리방침 개정 시행일(한국 날짜). 그 전에는 지금처럼 학원 운영 계정만 맞춘다. */
  private final LocalDate adultsFrom;

  @Autowired
  CodiContactAge(UserRepository users, @Value("${codi.contacts.adults-from:2026-12-17}") String adultsFrom) {
    this(users, Clock.system(ZoneId.of("Asia/Seoul")), LocalDate.parse(adultsFrom.strip()));
  }

  CodiContactAge(UserRepository users, Clock clock, LocalDate adultsFrom) {
    this.users = users; this.clock = clock; this.adultsFrom = adultsFrom;
  }

  /** 이 계정을 맞추기에 쓸 수 있는가(찾는 쪽·찾아지는 쪽 같은 기준). 미성년·나이 모름은 쓰지 않는다. */
  boolean matchable(Facts facts) {
    if (facts.age() != Age.ADULT) return false;
    return operator(facts.role()) || !LocalDate.now(clock).isBefore(adultsFrom);
  }

  boolean matchable(long userId) {
    return users.findCodiAgeFacts(userId).stream().findFirst().map(Facts::of).map(this::matchable).orElse(false);
  }

  private static boolean operator(String role) { return "TUTOR".equals(role) || "ADMIN".equals(role); }

  static Age classify(String role, boolean school, boolean adultConfirmed) {
    if (operator(role)) return Age.ADULT;
    if (school) return Age.MINOR;
    return adultConfirmed ? Age.ADULT : Age.UNKNOWN;
  }

  Age of(long userId) {
    return users.findCodiAgeFacts(userId).stream().findFirst().map(Facts::of).map(Facts::age).orElse(Age.UNKNOWN);
  }

  /** 나이를 모르는 계정만 스스로 성인임을 확인할 수 있다. 학교·학년 기록이 있으면 거부한다. */
  @Transactional
  Age confirmAdult(long userId) {
    Age age = of(userId);
    if (age == Age.MINOR)
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "학교·학년 정보가 있는 계정은 만 19세 미만으로 봅니다.");
    if (age == Age.UNKNOWN)
      users.findById(userId).orElseThrow(() -> new IllegalArgumentException("계정을 찾을 수 없습니다."))
          .confirmCodiAdult(LocalDateTime.now(clock));
    return Age.ADULT;
  }

  private static boolean bool(Object value) {
    if (value instanceof Boolean b) return b;
    return value instanceof Number n && n.longValue() != 0;
  }
}
