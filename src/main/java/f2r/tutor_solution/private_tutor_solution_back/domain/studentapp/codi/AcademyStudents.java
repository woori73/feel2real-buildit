package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 학원 초대 링크로 회원 학생을 연결한다(원장 지시 2026-12-26). 학생이 신청하고 원장이 받아야 연결된다.
 *
 * <p>연결되면 학생은 그 학원 학생부의 자리로 들어간다. 연결 전 대화와 기록은 회원 자리({@link MemberStudents})에 남으므로
 * 학원에서는 읽을 길이 없다. 포인트와 하루 무료 횟수는 회원 번호로 세어 그대로 이어진다.
 */
@Service
@RequiredArgsConstructor
public class AcademyStudents {
  /** 신청하거나 연결된 학생. match = 받으면 이어질, 이미 명단에 있는 학생이 있는가. */
  public record Row(Long linkId, String name, String school, String gradeLabel, boolean joined, boolean match) {}
  public enum State { OPEN, WAITING, CONNECTED, ELSEWHERE, GONE }
  /** school·grade = 이미 시작한 회원의 값. 처음이면 null이고 신청할 때 받는다. */
  public record Offer(State state, String academy, String school, Integer grade) {}
  private record Link(long id, long business, long user, Long student, String status, String name, String school, Integer grade) {}

  private static final String LINKS = """
      SELECT l.link_id, l.business_id, l.user_id, l.student_id, l.status, COALESCE(a.name, u.name) name,
        COALESCE(a.school, s.school) school, COALESCE(a.grade, s.grade) grade
      FROM academy_student_links l JOIN users u ON u.user_id=l.user_id
      LEFT JOIN member_students m ON m.user_id=l.user_id LEFT JOIN easy_students s ON s.student_id=m.student_id
      LEFT JOIN easy_students a ON a.student_id=l.student_id
      WHERE (l.status='REQUESTED' OR (l.status='ACTIVE' AND a.status='ENROLLED')) AND\s""";

  private final JdbcTemplate jdbc;
  private final EasyTutorAccessService access;
  private final MemberStudents members;
  private final StudentAppCodeService codes;
  private final StudentInvites roster;
  private final AcademyDay day;
  private final AcademyStaff staff;
  private final StudentCodiProfileRepository profiles;
  private final StudentCodiService codi;
  private final SecureRandom random = new SecureRandom();

  // ---------------------------------------------------------------- 원장

  /** 학원마다 하나인 초대 링크. 원장이 받아야 연결되므로 단체방에 올려도 된다. */
  @Transactional
  public String path(AuthenticatedPrincipal p, Long businessId) {
    access.requireAllowedBusiness(p, businessId);
    byte[] bytes = new byte[12];
    random.nextBytes(bytes);
    jdbc.update("INSERT IGNORE INTO academy_join_codes (business_id, code, created_at) VALUES (?, ?, ?)", businessId,
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes), now());
    return "/j/" + jdbc.queryForObject("SELECT code FROM academy_join_codes WHERE business_id=?", String.class, businessId);
  }

  @Transactional(readOnly = true)
  public List<Row> list(AuthenticatedPrincipal p, Long businessId) {
    access.requireAllowedBusiness(p, businessId);
    var enrolled = roster.enrolled(businessId);
    return links("l.business_id=? ORDER BY l.status DESC, l.link_id", businessId).stream().map(l -> new Row(l.id(), l.name(), l.school(),
        StudentCodiAdmissions.gradeLabel(l.school(), l.grade()), "ACTIVE".equals(l.status()),
        !"ACTIVE".equals(l.status()) && match(l, enrolled) != null)).toList();
  }

  /** 첫 화면에 보일 새 신청 수(내 학원 모두). 학원을 아직 등록하지 않은 원장은 0. 막힘을 여기서 받으므로 트랜잭션으로 묶지 않는다. */
  public int waiting(AuthenticatedPrincipal p) {
    try {
      return access.allowedBusinesses(p).stream().mapToInt(b -> jdbc.queryForObject(
          "SELECT COUNT(*) FROM academy_student_links WHERE business_id=? AND status='REQUESTED'", Integer.class, b.businessId())).sum();
    } catch (AccessDeniedException e) {
      return 0;
    }
  }

  /** 받기: 명단에 같은 이름·학년의 학생이 한 명 있으면 그 학생과 잇고, 없으면 새로 등록한다. */
  @Transactional
  public void accept(AuthenticatedPrincipal p, Long businessId, Long linkId) {
    Link l = mine(p, businessId, linkId);
    if ("ACTIVE".equals(l.status())) return;
    Long student = match(l, roster.enrolled(businessId));
    if (student == null) student = day.add(p, businessId, new AcademyDay.NewStudent(l.name(), l.school(), l.grade(), null));
    jdbc.update("UPDATE academy_student_links SET status='ACTIVE', student_id=?, joined_at=? WHERE link_id=?", student, now(), linkId);
    keepSettings(businessId, student, l.user());
    staff.takeBackReward(businessId, p.userId(), l.user());
  }

  /** 끊기(또는 신청 받지 않기). 학생은 회원으로 계속 쓰고, 학원에 남긴 출결·수납·대화는 그대로다. */
  @Transactional
  public void end(AuthenticatedPrincipal p, Long businessId, Long linkId) {
    end(mine(p, businessId, linkId));
  }

  private void end(Link l) {
    jdbc.update("UPDATE academy_student_links SET status='ENDED', ended_at=? WHERE link_id=?", now(), l.id());
    if ("ACTIVE".equals(l.status())) codes.revoke(l.business(), l.student());
  }

  private Link mine(AuthenticatedPrincipal p, Long businessId, Long linkId) {
    access.requireAllowedBusiness(p, businessId);
    jdbc.queryForList("SELECT link_id FROM academy_student_links WHERE link_id=? FOR UPDATE", linkId);
    return links("l.link_id=?", linkId).stream().filter(l -> l.business() == businessId).findFirst()
        .orElseThrow(() -> problem(HttpStatus.NOT_FOUND, "이미 끊겼거나 신청을 거둔 학생이에요."));
  }

  private Long match(Link l, List<StudentInvites.Linkable> enrolled) {
    var same = enrolled.stream().filter(s -> s.name().equals(l.name()) && Objects.equals(s.grade(), l.grade())
        && members.connectedSeat(s.studentId()).isEmpty()).toList();
    return same.size() == 1 ? same.getFirst().studentId() : null;
  }

  /** 별명과 시험 날짜는 학생이 앱에 적어 둔 설정이라 학원 자리에서도 이어 쓴다. 대화와 기록은 옮기지 않는다. */
  private void keepSettings(Long businessId, Long student, long user) {
    if (profiles.findByBusinessIdAndStudentId(businessId, student).isPresent()) return;
    profiles.findByBusinessIdAndStudentId(members.businessId(), members.studentOf(user)).ifPresent(before -> {
      var next = new StudentCodiProfile(businessId, student, codi.newAnonId(), now());
      next.update(before.getNickname(), before.isCreditOk(), before.isBetaOk(), before.isPromoOk(), before.getExamTitle(), before.getExamDate());
      profiles.save(next);
    });
  }

  // ---------------------------------------------------------------- 학생

  @Transactional(readOnly = true)
  public Offer offer(String code, Long userId) {
    var business = business(code);
    if (business == null) return new Offer(State.GONE, null, null, null);
    String academy = jdbc.queryForObject("SELECT name FROM easy_businesses WHERE business_id=?", String.class, business);
    if (userId == null) return new Offer(State.OPEN, academy, null, null);
    var connected = members.connected(userId);
    if (connected.isPresent()) {
      return new Offer(connected.get().businessId() == business ? State.CONNECTED : State.ELSEWHERE,
          connected.get().businessId() == business ? academy : connected.get().academy(), null, null);
    }
    boolean waiting = links("l.user_id=? AND l.business_id=? AND l.status='REQUESTED'", userId, business).size() > 0;
    var profile = members.profile(userId);
    boolean started = Boolean.TRUE.equals(profile.get("started"));
    return new Offer(waiting ? State.WAITING : State.OPEN, academy, started ? (String) profile.get("school") : null,
        started ? ((Number) profile.get("grade")).intValue() : null);
  }

  /** 연결을 신청한다. 처음 온 학생이면 회원 자리도 만든다. 신청은 한 번에 한 학원이다. @return 앱에 바로 들어갈 자리 */
  @Transactional
  public StudentAppCode request(String code, long userId, String school, int grade) {
    Long business = business(code);
    if (business == null) throw problem(HttpStatus.NOT_FOUND, "열 수 없는 초대야.");
    jdbc.queryForList("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", userId);
    var connected = members.connected(userId);
    if (connected.isPresent() && connected.get().businessId() != business) {
      throw problem(HttpStatus.CONFLICT, "지금 " + connected.get().academy() + "에 연결돼 있어. 앱의 「더보기」에서 끊은 뒤 다시 눌러 줘.");
    }
    var seat = members.start(userId, school, grade);
    if (connected.isPresent()) return seat;
    if (links("l.user_id=? AND l.business_id=? AND l.status='REQUESTED'", userId, business).isEmpty()) {
      jdbc.update("UPDATE academy_student_links SET status='ENDED', ended_at=? WHERE user_id=? AND status<>'ENDED'", now(), userId);
      jdbc.update("INSERT INTO academy_student_links (business_id, user_id, status, requested_at) VALUES (?, ?, 'REQUESTED', ?)", business, userId, now());
    }
    return seat;
  }

  /** 학생이 스스로 끊는다. @return 다시 쓸 회원 자리 */
  @Transactional
  public StudentAppCode leave(long userId) {
    jdbc.queryForList("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", userId);
    links("l.user_id=? AND l.status='ACTIVE'", userId).forEach(this::end);
    return members.memberSeat(userId);
  }

  private Long business(String code) {
    return jdbc.queryForList("SELECT c.business_id FROM academy_join_codes c JOIN easy_businesses b ON b.business_id=c.business_id AND b.active WHERE c.code=?",
        Long.class, code).stream().findFirst().orElse(null);
  }

  private List<Link> links(String where, Object... args) {
    return jdbc.query(LINKS + where, (rs, n) -> new Link(rs.getLong("link_id"), rs.getLong("business_id"), rs.getLong("user_id"),
        rs.getObject("student_id", Long.class), rs.getString("status"), rs.getString("name"), rs.getString("school"),
        rs.getObject("grade") == null ? null : rs.getInt("grade")), args);
  }

  private static LocalDateTime now() { return LocalDateTime.now(KstTime.ZONE); }

  private static ResponseStatusException problem(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }
}
