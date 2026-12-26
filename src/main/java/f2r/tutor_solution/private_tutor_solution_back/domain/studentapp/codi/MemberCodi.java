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
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 회원 학생의 코디 값(원장 확정 2026-12-26): 대화는 하루에 10번 무료(한국 시간 0시에 새로 시작, 이월 없음), 그 뒤 포인트({@link Kind}).
 * 답을 받은 뒤에만 센다. 재원생은 여기를 지나지 않는다.
 */
@Service
public class MemberCodi {
  static final int FREE = 10;
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  /** 한 번 값. 무료 10번은 TALK·STRONG에만 쓰고, 문제 만들기(MAKE)는 처음부터 포인트다. */
  public enum Kind {
    /** 글로 묻는 보통 대화. */
    TALK(10),
    /** 센 모델이 답하는 것: 사진 풀이, 「더 깊게」, 어려워서 넘긴 질문, 입시상담, 답 비교. */
    STRONG(50),
    /** 비슷한 문제 만들기. */
    MAKE(100);

    final int cost;

    Kind(int cost) {
      this.cost = cost;
    }
  }

  private final JdbcTemplate jdbc;
  private final MemberStudents members;
  private final PointService points;
  private final Clock clock;
  /** 연결된 회원도 재원생으로 보고 회원 값을 받지 않는 학원(F2R 교습소). */
  private Set<Long> freeAcademies = Set.of();

  @Value("${buildit.student-codi.free-academy-ids:1}")
  void setFreeAcademies(Set<Long> ids) {
    this.freeAcademies = ids;
  }

  /** 이 학생의 코디 값을 회원으로 세는가: 회원 학생과, 학원에 연결된 회원. 재원생은 아니다. */
  public boolean covers(long studentId) {
    return members.userOf(studentId) != null
        && members.connectedSeat(studentId).filter(a -> freeAcademies.contains(a.businessId())).isEmpty();
  }

  /** 회원으로 연결된 학원 이름. 아니면 null. */
  public String academyOf(long studentId) {
    return members.connectedSeat(studentId).map(MemberStudents.Connected::academy).orElse(null);
  }

  /** 학원에 연결됐는데 아직 회원 자리로 들어와 있는가. */
  public boolean moved(long studentId) {
    Long user = members.userOf(studentId);
    return user != null && members.connected(user).filter(a -> a.studentId() != studentId).isPresent();
  }

  /** 학원에 연결된 회원의 회원 자리(학생 번호). 아니면 null. */
  Long memberSeatOf(long studentId) {
    if (members.connectedSeat(studentId).isEmpty()) return null;
    return members.studentOf(members.userOf(studentId));
  }

  long memberBusinessId() {
    return members.businessId();
  }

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

  /**
   * 화면에 보일 것: 오늘 남은 무료 횟수, 한 번 값(대화·센 모델), 포인트 잔액, 방금 답에 쓴 포인트(없으면 0).
   * member는 회원 번호(같은 기기에서 회원이 바뀌었는지 확인).
   */
  public record Status(int freeLeft, int freeLimit, int talkCost, int strongCost, int points, int spent, long member) {}

  public Status status(long studentId) {
    return status(user(studentId), 0);
  }

  private Status status(long userId, int spent) {
    return new Status(Math.max(0, FREE - freeUsed(userId)), FREE, Kind.TALK.cost, Kind.STRONG.cost, points.balance(userId), spent, userId);
  }

  /** 답을 만들기 전에 본다. 무료도 포인트도 모자라면 402. */
  public void require(long studentId, Kind kind) {
    long userId = user(studentId);
    if (!free(userId, kind) && points.balance(userId) < kind.cost) {
      throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "포인트가 모자라. " + kind.cost + "포인트가 필요해.");
    }
  }

  /** 답을 준 뒤 한 번 센다. 동시에 물어 포인트가 모자라게 됐으면 이미 준 답은 그냥 준다. */
  @Transactional
  public Status charge(long studentId, Kind kind) {
    long userId = user(studentId);
    jdbc.queryForList("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", userId);
    boolean free = free(userId, kind);
    if (!free && points.balance(userId) < kind.cost) return status(userId, 0);
    if (!free) points.spend(userId, kind.cost, "CODI:" + UUID.randomUUID(), kind == Kind.MAKE ? "비슷한 문제 만들기" : "코디 대화");
    jdbc.update("INSERT INTO member_codi_uses (user_id, week_start, paid, created_at) VALUES (?, ?, ?, ?)", userId, week(), !free,
        LocalDateTime.now(clock.withZone(ZoneOffset.UTC)));
    return status(userId, free ? 0 : kind.cost);
  }

  private boolean free(long userId, Kind kind) {
    return kind != Kind.MAKE && freeUsed(userId) < FREE;
  }

  private int freeUsed(long userId) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM member_codi_uses WHERE user_id=? AND week_start=? AND created_at>=? AND NOT paid", Integer.class, userId, week(), today());
  }

  /** 한국 시간으로 오늘 0시(표에 적는 것과 같은 UTC 시각). */
  private LocalDateTime today() {
    return LocalDate.now(clock.withZone(KST)).atStartOfDay(KST).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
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
