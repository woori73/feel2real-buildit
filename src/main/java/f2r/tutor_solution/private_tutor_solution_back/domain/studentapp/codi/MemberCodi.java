package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 회원 학생의 코디 대화 값(원장 확정 2026-12-25): 한 주에 10번 무료(한국 시간 월요일 0시에 새로 시작, 이월 없음), 그 뒤 한 번에 50포인트.
 * 답을 받은 뒤에만 센다. 재원생은 여기를 지나지 않는다.
 */
@Service
public class MemberCodi {
  static final int FREE = 10;
  static final int COST = 50;
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  private final JdbcTemplate jdbc;
  private final MemberStudents members;
  private final PointService points;
  private final Clock clock;

  @Autowired
  public MemberCodi(JdbcTemplate jdbc, MemberStudents members, PointService points) {
    this(jdbc, members, points, Clock.systemUTC());
  }

  MemberCodi(JdbcTemplate jdbc, MemberStudents members, PointService points, Clock clock) {
    this.jdbc = jdbc;
    this.members = members;
    this.points = points;
    this.clock = clock;
  }

  /** 화면에 보일 것: 이번 주 남은 무료 횟수와 포인트 잔액. member는 회원 번호(같은 기기에서 회원이 바뀌었는지 확인). */
  public record Status(int freeLeft, int freeLimit, int cost, int points, long member) {}

  public Status status(long studentId) {
    long userId = user(studentId);
    return new Status(Math.max(0, FREE - freeUsed(userId)), FREE, COST, points.balance(userId), userId);
  }

  /** 답을 만들기 전에 본다. 무료도 포인트도 없으면 402. */
  public void require(long studentId) {
    var now = status(studentId);
    if (now.freeLeft() == 0 && now.points() < COST) {
      throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "이번 주 무료 대화 " + FREE + "번을 다 썼어. 포인트가 있으면 계속 물어볼 수 있어.");
    }
  }

  /** 답을 준 뒤 한 번 센다. 동시에 물어 포인트가 모자라게 됐으면 이미 준 답은 그냥 준다. */
  @Transactional
  public Status charge(long studentId) {
    long userId = user(studentId);
    jdbc.queryForList("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", userId);
    boolean free = freeUsed(userId) < FREE;
    if (free || points.balance(userId) >= COST) {
      if (!free) points.spend(userId, COST, "CODI:" + UUID.randomUUID(), "코디 대화");
      jdbc.update("INSERT INTO member_codi_uses (user_id, week_start, paid, created_at) VALUES (?, ?, ?, ?)", userId, week(), !free,
          LocalDateTime.now(clock.withZone(ZoneOffset.UTC)));
    }
    return status(studentId);
  }

  private int freeUsed(long userId) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM member_codi_uses WHERE user_id=? AND week_start=? AND NOT paid", Integer.class, userId, week());
  }

  /** 한국 시간으로 이번 주 월요일. */
  private LocalDate week() {
    return LocalDate.now(clock.withZone(KST)).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }

  private long user(long studentId) {
    Long userId = members.userOf(studentId);
    if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "다시 로그인해 줘.");
    return userId;
  }
}
