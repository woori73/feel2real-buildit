package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 우리 학교 예상문제 의뢰(원장 확정 2026-12-25). 회원 학생이 시험 범위·기출·필기·강조하신 것을 보내고 포인트를 낸다.
 * 문제지와 해설지는 Claude가 만들어 넣고(서버는 AI를 부르지 않는다), 원장이 「보내기」를 눌러야 학생에게 보인다.
 * 만들 수 없는 의뢰는 낸 포인트를 모두 돌려준다. 올린 자료는 만드는 데만 쓰고 다른 회원에게 보이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SchoolOrders {
  /** 문항 수 → 포인트. */
  static final Map<Integer, Integer> PRICES = Map.of(40, 6_000, 80, 10_000);
  static final List<String> SUBJECTS = List.of("국어", "영어", "수학", "통합사회", "통합과학", "사회", "과학");
  static final int MAX_FILES = 20;
  static final int MAX_WAITING = 5;
  static final String QUESTION = "QUESTION";
  static final String ANSWER = "ANSWER";

  private final JdbcTemplate jdbc;
  private final PointService points;
  private final ApplicationEventPublisher events;

  public record Form(String school, int grade, String subject, String term, String examDate, int count, String range, String tips, boolean rights) {}

  /** 새 의뢰가 들어왔다. 원장용 앱 알림이 듣는다. */
  public record Ordered(long orderId) {}

  /** 포인트를 내고 의뢰한다. 한 가지라도 틀리면 포인트는 빠지지 않는다. */
  @Transactional
  public long order(long userId, Form f, List<MultipartFile> exams, List<MultipartFile> notes) {
    if (!f.rights()) throw PointService.bad("올린 자료를 써도 되는지 확인하고 표시해 줘.");
    String school = PointService.schoolName(f.school());
    if (f.grade() < 7 || f.grade() > 12) throw PointService.bad("학년을 골라 줘.");
    if (!SUBJECTS.contains(f.subject())) throw PointService.bad("과목을 골라 줘.");
    if (!PointService.TERMS.contains(f.term())) throw PointService.bad("어느 시험인지 골라 줘.");
    Integer price = PRICES.get(f.count());
    if (price == null) throw PointService.bad("40문항이나 80문항을 골라 줘.");
    String range = PointService.text(f.range(), 1_000, "시험 범위");
    String tips = f.tips() == null || f.tips().isBlank() ? "" : PointService.text(f.tips(), 2_000, "선생님이 강조하신 것");
    LocalDate examDate = date(f.examDate());
    var examFiles = checked(exams);
    var noteFiles = checked(notes);
    if (examFiles.size() + noteFiles.size() > MAX_FILES) throw PointService.bad("파일은 모두 합쳐 20개까지 올릴 수 있어.");
    points.lock(userId);
    if (jdbc.queryForObject("SELECT COUNT(*) FROM school_orders WHERE user_id=? AND status='PAID'", Integer.class, userId) >= MAX_WAITING) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "만들고 있는 의뢰가 5개 있어. 받은 뒤에 다시 의뢰해 줘.");
    }
    if (points.balance(userId) < price) throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "포인트가 모자라. 충전한 뒤 다시 의뢰해 줘.");
    long id = points.insert("""
        INSERT INTO school_orders (user_id, school, grade, subject, term, exam_date, question_count, price, range_text, tips, status, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PAID', ?)""", userId, school, f.grade(), f.subject(), f.term(),
        examDate == null ? null : Date.valueOf(examDate), f.count(), price, range, tips, Timestamp.valueOf(PointService.now()));
    examFiles.forEach(file -> save(id, "EXAM", file));
    noteFiles.forEach(file -> save(id, "NOTE", file));
    points.spend(userId, price, "ORDER:" + id, "우리 학교 예상문제 · " + school + " " + f.subject() + " " + f.count() + "문항");
    events.publishEvent(new Ordered(id));
    return id;
  }

  /** 학생에게 하는 안내(반말)를 원장·강사에게 보일 때의 말. 그 밖의 안내는 이미 존댓말이다. */
  private static final Map<String, String> POLITE = Map.of(
      "올린 자료를 써도 되는지 확인하고 표시해 줘.", "올린 자료를 써도 되는지 확인하고 표시해 주세요.",
      "학년을 골라 줘.", "학년을 골라 주세요.",
      "과목을 골라 줘.", "과목을 골라 주세요.",
      "어느 시험인지 골라 줘.", "어느 시험인지 골라 주세요.",
      "40문항이나 80문항을 골라 줘.", "40문항이나 80문항을 골라 주세요.",
      "파일은 모두 합쳐 20개까지 올릴 수 있어.", "파일은 모두 합쳐 20개까지 올릴 수 있습니다.",
      "만들고 있는 의뢰가 5개 있어. 받은 뒤에 다시 의뢰해 줘.", "만들고 있는 의뢰가 5개 있습니다. 받은 뒤에 다시 의뢰해 주세요.",
      "포인트가 모자라. 충전한 뒤 다시 의뢰해 줘.", "포인트가 모자랍니다. 충전한 뒤 다시 의뢰해 주세요.",
      "시험 날짜를 다시 골라 줘.", "시험 날짜를 다시 골라 주세요.");

  static String polite(String message) {
    return message == null ? null : POLITE.getOrDefault(message, message);
  }

  /** 내 의뢰. 보낸 것만 문제지·해설지 번호를 붙인다. */
  public List<Map<String, Object>> mine(long userId) {
    var orders = jdbc.queryForList("""
        SELECT order_id AS id, school, subject, term, question_count AS count, price, status, reply, created_at AS at
        FROM school_orders WHERE user_id=? ORDER BY order_id DESC LIMIT 30""", userId);
    for (var order : orders) order.put("files", "SENT".equals(order.get("status")) ? results(PointService.number(order, "id")) : List.of());
    return orders;
  }

  public PointService.Download result(long userId, long fileId) {
    return file("""
        SELECT f.file_name, f.media_type, f.content FROM school_order_files f JOIN school_orders o ON o.order_id=f.order_id
        WHERE f.file_id=? AND f.kind IN ('QUESTION','ANSWER') AND o.status='SENT' AND o.user_id=?""", fileId, userId);
  }

  /** 관리자와 제작 도구가 보는 목록: 만드는 중인 것 전부와 최근에 끝난 30개. 회원 이름·아이디는 넣지 않는다. */
  public List<Map<String, Object>> all() {
    String columns = "SELECT order_id AS id, school, grade, subject, term, CAST(exam_date AS CHAR) AS examDate, question_count AS count, price,"
        + " range_text AS rangeText, tips, status, reply, created_at AS at FROM school_orders WHERE ";
    var orders = new ArrayList<>(jdbc.queryForList(columns + "status='PAID' ORDER BY order_id"));
    orders.addAll(jdbc.queryForList(columns + "status<>'PAID' ORDER BY order_id DESC LIMIT 30"));
    for (var order : orders) {
      order.put("files", jdbc.queryForList("SELECT file_id AS id, kind, file_name AS name, media_type AS mediaType FROM school_order_files WHERE order_id=? ORDER BY file_id",
          order.get("id")));
    }
    return orders;
  }

  public PointService.Download anyFile(long fileId) {
    return file("SELECT file_name, media_type, content FROM school_order_files WHERE file_id=?", fileId);
  }

  /** 만든 문제지(QUESTION)나 해설지(ANSWER) PDF를 넣는다. 보내기 전에는 다시 넣어 바꿀 수 있다. */
  @Transactional
  public void addResult(long orderId, String kind, byte[] pdf) {
    if (!QUESTION.equals(kind) && !ANSWER.equals(kind)) throw PointService.bad("kind는 QUESTION이나 ANSWER입니다.");
    if (!"application/pdf".equals(PointService.mediaType(pdf))) throw PointService.bad("PDF만 넣을 수 있습니다.");
    var order = waiting(orderId);
    jdbc.update("DELETE FROM school_order_files WHERE order_id=? AND kind=?", orderId, kind);
    save(orderId, kind, new PointService.Checked(order.get("school") + " " + order.get("subject") + " " + order.get("term")
        + (QUESTION.equals(kind) ? " 예상문제.pdf" : " 해설.pdf"), "application/pdf", null, pdf));
  }

  @Transactional
  public void send(long adminId, long orderId) {
    waiting(orderId);
    if (results(orderId).size() < 2) throw new ResponseStatusException(HttpStatus.CONFLICT, "문제지와 해설지가 모두 있어야 보낼 수 있습니다.");
    decide(adminId, orderId, "SENT", null);
  }

  @Transactional
  public void giveBack(long adminId, long orderId, String reply) {
    String why = PointService.text(reply, 200, "알려 줄 내용");
    var order = waiting(orderId);
    decide(adminId, orderId, "REFUNDED", why);
    points.unspend(PointService.number(order, "user_id"), (int) PointService.number(order, "price"), "ORDER-BACK:" + orderId,
        "예상문제 의뢰 취소 · 포인트 돌려드림", adminId);
  }

  /** 알림에 보일 한 줄: {@code since} 뒤에 들어온 가장 새 의뢰. 없으면 null. */
  public Map<String, Object> newest(LocalDateTime since) {
    var found = jdbc.queryForList("""
        SELECT school, grade, subject, question_count AS count, created_at AS at FROM school_orders
        WHERE status='PAID' AND created_at>=? ORDER BY order_id DESC LIMIT 1""", since);
    return found.isEmpty() ? null : found.getFirst();
  }

  public int waitingCount() {
    return jdbc.queryForObject("SELECT COUNT(*) FROM school_orders WHERE status='PAID'", Integer.class);
  }

  private List<Map<String, Object>> results(long orderId) {
    return jdbc.queryForList("SELECT file_id AS id, kind FROM school_order_files WHERE order_id=? AND kind IN ('QUESTION','ANSWER') ORDER BY kind DESC", orderId);
  }

  private Map<String, Object> waiting(long orderId) {
    var found = jdbc.queryForList("SELECT user_id, school, subject, term, price FROM school_orders WHERE order_id=? AND status='PAID' FOR UPDATE", orderId);
    if (found.isEmpty()) PointService.changed(0);
    return found.getFirst();
  }

  private void decide(long adminId, long orderId, String status, String reply) {
    jdbc.update("UPDATE school_orders SET status=?, reply=?, decided_by=?, decided_at=? WHERE order_id=?", status, reply, adminId, PointService.now(), orderId);
  }

  private void save(long orderId, String kind, PointService.Checked file) {
    jdbc.update("INSERT INTO school_order_files (order_id, kind, file_name, media_type, content) VALUES (?, ?, ?, ?, ?)",
        orderId, kind, file.name(), file.mediaType(), file.content());
  }

  private PointService.Download file(String sql, Object... args) {
    return jdbc.query(sql, (rs, i) -> new PointService.Download(rs.getString("file_name"), rs.getString("media_type"), rs.getBytes("content")), args)
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  private static List<PointService.Checked> checked(List<MultipartFile> files) {
    return files == null ? List.of() : files.stream().filter(f -> !f.isEmpty()).map(PointService::check).toList();
  }

  private static LocalDate date(String value) {
    if (value == null || value.isBlank()) return null;
    try {
      return LocalDate.parse(value.strip());
    } catch (DateTimeParseException e) {
      throw PointService.bad("시험 날짜를 다시 골라 줘.");
    }
  }
}
