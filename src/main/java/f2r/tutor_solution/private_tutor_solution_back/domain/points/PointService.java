package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 회원 포인트(1포인트 = 1원). 가입·입금 확인·학교 기출 제공·친구 추천으로 쌓이고 변형 문제, 회원의 코디 대화, 우리 학교 예상문제에 쓴다.
 *
 * <p>잔액은 {@code point_entries}를 차례로 읽어 센, 아직 기한이 남은 포인트다({@link PointLots}). 쓰거나 돌려줄 때는 회원 행을 잠근 뒤 세므로 동시에 눌러도 잔액보다 많이 나가지 않고,
 * {@code ref_key}가 유일해 같은 신청이 두 번 쌓이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class PointService {
  /** 원장 확정 2026-12-30: 미리 만들어 둔 자료는 1문항 100포인트. 우리 학교 예상문제 의뢰 가격은 따로다. */
  static final int PER_QUESTION = 100;
  /** 원장 확정 2026-12-25: 2026년 고1·고2 다섯 과목 시험지, 과목당 1,500포인트. 같은 시험은 한 번만 준다. */
  static final int EXAM_REWARD = 1_500;
  static final int EXAM_YEAR = 2026;
  static final List<String> SUBJECTS = List.of("국어", "영어", "수학", "통합사회", "통합과학");
  static final List<String> TERMS = List.of("1학기 중간", "1학기 기말", "2학기 중간", "2학기 기말");
  /** 원장 확정 2026-12-25: 추천한 친구가 새로 가입해 로그인하면 준다. */
  static final int INVITE_REWARD = 1_500;
  /** 원장 확정 2026-12-30: 새로 가입하면 준다. 추천으로 가입하면 가입한 사람과 추천한 사람이 함께 1,500씩 받는다. */
  static final int SIGNUP_REWARD = 1_500;
  private static final String INVITE_MEMO = "추천";
  static final List<String> AUDIENCES = List.of("STUDENT", "TEACHER");
  static final int MIN_CHARGE = 1_000;
  static final int MAX_CHARGE = 100_000;
  static final int MAX_WAITING = 5;
  static final int MAX_FILES = 10;
  static final long MAX_FILE_BYTES = 10L * 1024 * 1024;

  private final JdbcTemplate jdbc;

  static final String HWPX = "application/hwp+zip";

  /** 파일 한 개. {@code content}는 내려받기에만 쓴다. */
  public record Download(String name, String mediaType, byte[] content) {}

  record Checked(String name, String mediaType, String sha256, byte[] content) {}

  /** 지금 쓸 수 있는 포인트. */
  public int balance(long userId) {
    return lots(userId).balance();
  }

  /** 그대로 돌려줄 수 있는 포인트: 충전한 지 1년이 지나지 않았고 쓰지 않은 만큼이다. */
  public int refundable(long userId) {
    return lots(userId).refundable();
  }

  /** 지금 환불하면 보내야 할 돈(원). 1년이 지난 충전 포인트는 정해진 비율만큼 더한다. */
  public int refundWon(long userId) {
    PointLots lots = lots(userId);
    return lots.refundable() + lots.lateWon();
  }

  private PointLots lots(long userId) {
    return new PointLots(jdbc.query("SELECT kind, amount, ref_key, created_at FROM point_entries WHERE user_id=? ORDER BY entry_id",
        (rs, n) -> new PointLots.Entry(rs.getString(1), rs.getInt(2), rs.getString(3), rs.getTimestamp(4).toLocalDateTime()), userId),
        PointLots.day(now()));
  }

  private static List<Map<String, Object>> periods(List<PointLots.Period> periods) {
    return periods.stream().map(p -> Map.<String, Object>of("until", p.until().toString(), "paid", p.paid(), "amount", p.amount())).toList();
  }

  public Map<String, Object> overview(long userId) {
    PointLots lots = lots(userId);
    return Map.of(
        "balance", lots.balance(),
        "refundable", lots.refundable(),
        "periods", periods(lots.periods()),
        "ended", periods(lots.ended()),
        "late", Map.of("points", lots.latePoints(), "won", lots.lateWon()),
        "products", jdbc.queryForList("""
            SELECT p.product_id AS id, p.title, p.question_count AS questionCount, p.price,
                   EXISTS(SELECT 1 FROM point_entries e WHERE e.ref_key=CONCAT('USE:', ?, ':', p.product_id)) AS owned
            FROM point_products p
            WHERE (p.visible AND p.audience='STUDENT') OR EXISTS(SELECT 1 FROM point_entries e WHERE e.ref_key=CONCAT('USE:', ?, ':', p.product_id))
            ORDER BY p.product_id DESC""", userId, userId),
        "entries", jdbc.queryForList(
            "SELECT kind, amount, memo, created_at AS at FROM point_entries WHERE user_id=? ORDER BY entry_id DESC LIMIT 100", userId),
        "charges", jdbc.queryForList("""
            SELECT charge_id AS id, amount, depositor, status, created_at AS at
            FROM point_charges WHERE user_id=? AND status='WAITING' ORDER BY charge_id DESC""", userId),
        "cards", myCards(userId, lots.refundable()),
        "exams", jdbc.queryForList("""
            SELECT exam_id AS id, school, grade, subject, term, status, reply, created_at AS at
            FROM point_exams WHERE user_id=? ORDER BY exam_id DESC LIMIT 50""", userId));
  }

  /** 가입 선물. 회원이 저장되는 그 순간 한 번 쌓인다({@link User#joined()}). */
  @org.springframework.context.event.EventListener
  public void rewardSignup(User.Joined joined) {
    record(joined.userId(), "REWARD", SIGNUP_REWARD, "SIGNUP:" + joined.userId(), "가입 축하", joined.userId());
  }

  /** 추천 링크로 새로 가입한 친구 한 명당 한 번. 새 가입인지는 CodiInviteService가 가린 뒤 부른다. 회원 번호가 없는 학생 앱(음수)은 쌓을 곳이 없어 지나간다. */
  @Transactional
  public void rewardInvite(long inviterUserId, long inviteeUserId) {
    if (inviterUserId <= 0) return;
    record(inviterUserId, "REWARD", INVITE_REWARD, "INVITE:" + inviteeUserId, INVITE_MEMO, inviterUserId);
  }

  /**
   * 원장·강사가 추천한 사람이 같은 학원에 연결되면 그 추천 포인트를 거둔다(원장 확정 2026-12-26 「우리 학원 사람은 뺀다」). 학원에 연결하는
   * 쪽이 부른다. 이미 쓴 만큼은 그대로 두고, 가입 선물·다른 추천·기출 포인트와 충전한 돈은 건드리지 않는다. 학생의 추천과 이 규칙 전에 준 포인트(메모 「친구 초대」)는 거두지 않는다.
   *
   * @return 거둔 포인트. 거둘 것이 없으면 0
   */
  @Transactional
  public int cancelInviteReward(long inviterUserId, long inviteeUserId) {
    if (!teacher(inviterUserId)) return 0;
    lock(inviterUserId);
    String cancelKey = "INVITE-CANCEL:" + inviteeUserId;
    if (jdbc.queryForList("SELECT entry_id FROM point_entries WHERE user_id=? AND ref_key=? AND memo=?",
            inviterUserId, "INVITE:" + inviteeUserId, INVITE_MEMO).isEmpty()
        || exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", cancelKey)) {
      return 0;
    }
    int unused = lots(inviterUserId).unused("INVITE:" + inviteeUserId);
    record(inviterUserId, "REWARD", -unused, cancelKey, "추천 취소(우리 학원 연결)", inviterUserId);
    return unused;
  }

  @Transactional
  public void requestCharge(long userId, int amount, String depositor, boolean guardianOk) {
    chargeRule(amount, guardianOk);
    String name = text(depositor, 30, "입금하는 분 이름");
    lock(userId);
    waitingLimit("point_charges", userId);
    jdbc.update("INSERT INTO point_charges (user_id, amount, depositor, guardian_ok, status, created_at) VALUES (?, ?, ?, TRUE, 'WAITING', ?)",
        userId, amount, name, now());
  }

  @Transactional
  public void cancelCharge(long userId, long chargeId) {
    changed(jdbc.update("UPDATE point_charges SET status='CANCELED', decided_by=?, decided_at=? WHERE charge_id=? AND user_id=? AND status='WAITING'",
        userId, now(), chargeId, userId));
  }

  /** 입금 확인을 기다리는 충전. */
  public record WaitingCharge(long id, String loginId, int amount, String depositor, LocalDateTime at) {}

  @Transactional(readOnly = true)
  public List<WaitingCharge> waitingCharges() {
    return jdbc.query("""
        SELECT c.charge_id, u.login_id, c.amount, c.depositor, c.created_at
        FROM point_charges c JOIN users u ON u.user_id=c.user_id WHERE c.status='WAITING' ORDER BY c.charge_id""",
        (rs, n) -> new WaitingCharge(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getString(4), rs.getTimestamp(5).toLocalDateTime()));
  }

  @Transactional
  public void decideCharge(long adminId, long chargeId, boolean received) {
    changed(jdbc.update("UPDATE point_charges SET status=?, decided_by=?, decided_at=? WHERE charge_id=? AND status='WAITING'",
        received ? "DONE" : "CANCELED", adminId, now(), chargeId));
    if (!received) return;
    var charge = jdbc.queryForMap("SELECT user_id, amount FROM point_charges WHERE charge_id=?", chargeId);
    record(number(charge, "user_id"), "CHARGE", (int) number(charge, "amount"), "CHARGE:" + chargeId, "포인트 충전", adminId);
  }

  /** 카드로 충전하려고 연 한 건. */
  public record CardCharge(long id, long userId, int amount) {}

  /** {@code contact}가 있으면 회원이 남은 {@code left}원의 환불을 부탁한 것이다. */
  public record PaidCard(long id, String loginId, int amount, LocalDateTime at, int left, String contact, boolean canceling) {}

  /** 카드 충전을 시작한다. 끝내지 않은 같은 금액이 있으면 그것을 이어 써서 두 번 결제되지 않게 한다. */
  @Transactional
  public long startCard(long userId, int amount, boolean guardianOk) {
    chargeRule(amount, guardianOk);
    lock(userId);
    var open = jdbc.queryForList("SELECT charge_id FROM point_charges WHERE user_id=? AND status='CARD' AND amount=? ORDER BY charge_id DESC LIMIT 1",
        Long.class, userId, amount);
    if (!open.isEmpty()) return open.get(0);
    return insert("INSERT INTO point_charges (user_id, amount, depositor, guardian_ok, status, created_at) VALUES (?, ?, '카드', TRUE, 'CARD', ?)",
        userId, amount, now());
  }

  /** 아직 결제하지 않은 카드 충전. 이미 충전했으면 비어 있다. */
  @Transactional(readOnly = true)
  public Optional<CardCharge> openCard(long chargeId) {
    return jdbc.query("SELECT charge_id, user_id, amount FROM point_charges WHERE charge_id=? AND status='CARD'",
        (rs, n) -> new CardCharge(rs.getLong(1), rs.getLong(2), rs.getInt(3)), chargeId).stream().findFirst();
  }

  /** 카드 승인이 끝나면 결제 모듈이 부른다. 금액이 다르거나 이미 충전했으면 예외 — 모듈이 그 결제를 바로 취소한다. */
  @Transactional
  public void cardPaid(long chargeId, long paid) {
    changed(jdbc.update("UPDATE point_charges SET status='DONE', decided_at=? WHERE charge_id=? AND status='CARD' AND amount=?", now(), chargeId, paid));
    long userId = jdbc.queryForObject("SELECT user_id FROM point_charges WHERE charge_id=?", Long.class, chargeId);
    record(userId, "CHARGE", (int) paid, "CHARGE:" + chargeId, "카드 충전", userId);
  }

  /**
   * 카드 결제를 취소하기 바로 전에 부른다. 포인트를 먼저 빼 두어, 돈을 돌려주는 사이에 같은 포인트를 쓰지 못하게 한다. 카드 회사 답을 못 받으면
   * 빼 둔 채(CANCELING)로 남아 회원이나 원장이 다시 누를 수 있다. {@code self}면 1년 안에 충전한 것만 된다.
   */
  @Transactional
  public void holdCard(long owner, long chargeId, boolean self) {
    lock(owner);
    var found = jdbc.queryForList(CARD_CHARGES + " WHERE c.charge_id=? AND c.user_id=? AND c.status IN ('DONE','CANCELING') AND e.created_at>?",
        chargeId, owner, self ? now().minusYears(1) : LocalDateTime.of(2000, 1, 1, 0, 0));
    changed(found.size());
    if ("CANCELING".equals(found.get(0).get("status"))) return;
    int amount = (int) number(found.get(0), "amount");
    int left = refundable(owner);
    if (left < amount) throw bad("이미 쓴 포인트가 있어 바로 취소할 수 없습니다. 남은 충전 포인트는 " + left + "포인트입니다.");
    jdbc.update("UPDATE point_charges SET status='CANCELING', refund_contact=NULL WHERE charge_id=?", chargeId);
    record(owner, "REFUND", -amount, "CARD-CANCEL:" + chargeId, "카드 결제 취소", owner);
  }

  /** 그 충전을 한 회원. 잠그기 전에 따로 읽는다(잠근 뒤 읽어야 그 사이 쓴 포인트가 보인다). */
  public long chargeOwner(long chargeId) {
    var found = jdbc.queryForList("SELECT user_id FROM point_charges WHERE charge_id=?", Long.class, chargeId);
    changed(found.size());
    return found.get(0);
  }

  /** 카드 취소가 끝나면 결제 모듈이 부른다. 아직 빼 두지 않았으면 충전한 만큼 뺀다. */
  @Transactional
  public void cardRefunded(long chargeId) {
    if (jdbc.update("UPDATE point_charges SET status='CANCELED', refund_contact=NULL, decided_at=? WHERE charge_id=? AND status IN ('DONE','CANCELING')", now(), chargeId) == 0) return;
    if (exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", "CARD-CANCEL:" + chargeId)) return;
    var charge = jdbc.queryForMap("SELECT user_id, amount FROM point_charges WHERE charge_id=?", chargeId);
    long userId = number(charge, "user_id");
    record(userId, "REFUND", -(int) number(charge, "amount"), "CARD-CANCEL:" + chargeId, "카드 결제 취소", userId);
  }

  /** 일부를 써서 바로 취소할 수 없는 카드 충전의 환불을 부탁한다. 계좌는 받지 않고 연락받을 번호만 받는다. */
  @Transactional
  public void askCardRefund(long userId, long chargeId, String contact) {
    String phone = text(contact, 20, "연락받을 전화번호");
    if (!phone.matches("[0-9+ -]{9,20}")) throw bad("연락받을 전화번호를 적어 주세요.");
    lock(userId);
    if (refundable(userId) < 1) throw bad("돌려드릴 충전 포인트가 없습니다.");
    changed(jdbc.queryForList(CARD_CHARGES + " WHERE c.charge_id=? AND c.user_id=? AND c.status='DONE' AND e.created_at>?",
        chargeId, userId, now().minusYears(1)).size());
    jdbc.update("UPDATE point_charges SET refund_contact=? WHERE charge_id=?", phone, chargeId);
  }

  /** 부탁받은 환불을 계좌로 보낸 뒤 적는다. 남은 충전 포인트가 화면에서 본 금액 그대로일 때만 빼고, 연락처는 지운다. */
  @Transactional
  public void cardRefundSent(long adminId, long userId, long chargeId, int amount) {
    lock(userId);
    var found = jdbc.queryForList("SELECT amount FROM point_charges WHERE charge_id=? AND user_id=? AND status='DONE' AND refund_contact IS NOT NULL", chargeId, userId);
    changed(found.size());
    if (amount < 1 || amount != Math.min((int) number(found.get(0), "amount"), refundable(userId))) throw bad("남은 포인트가 달라졌습니다. 화면을 새로 고친 뒤 다시 해 주세요.");
    changed(jdbc.update("UPDATE point_charges SET refund_contact=NULL WHERE charge_id=? AND refund_contact IS NOT NULL", chargeId));
    record(userId, "REFUND", -amount, "REFUND:card-" + chargeId + "-" + java.util.UUID.randomUUID(), "충전 포인트 환불", adminId);
  }

  private static final String CARD_CHARGES = """
      SELECT c.amount, c.status FROM point_charges c
      JOIN point_entries e ON e.ref_key=CONCAT('CHARGE:', c.charge_id) AND e.memo='카드 충전'""";

  /** 회원 화면: 1년 안에 카드로 충전해 아직 취소하지 않은 것. {@code left}가 충전한 만큼이면 회원이 바로 취소한다. */
  private List<Map<String, Object>> myCards(long userId, int refundable) {
    return jdbc.query("""
        SELECT c.charge_id, c.amount, c.status, c.refund_contact IS NOT NULL, e.created_at FROM point_charges c
        JOIN point_entries e ON e.ref_key=CONCAT('CHARGE:', c.charge_id) AND e.memo='카드 충전'
        WHERE c.user_id=? AND c.status IN ('DONE','CANCELING') AND e.created_at>? ORDER BY e.entry_id DESC LIMIT 20""",
        (rs, n) -> Map.<String, Object>of("id", rs.getLong(1), "amount", rs.getInt(2), "canceling", "CANCELING".equals(rs.getString(3)),
            "asked", rs.getBoolean(4), "left", Math.min(rs.getInt(2), refundable), "at", rs.getTimestamp(5).toLocalDateTime()),
        userId, now().minusYears(1)).stream().filter(c -> (int) c.get("left") > 0 || (boolean) c.get("canceling")).toList();
  }

  /** 관리자 화면: 카드로 저절로 충전된 최근 20건과, 그보다 오래됐어도 환불을 부탁받았거나 취소가 덜 끝난 것. */
  @Transactional(readOnly = true)
  public List<PaidCard> paidCards() {
    record Row(long id, long userId, String loginId, int amount, LocalDateTime at, String contact, boolean canceling) {}
    List<Row> rows = jdbc.query("""
        SELECT c.charge_id, c.user_id, u.login_id, c.amount, e.created_at, c.refund_contact, c.status FROM point_charges c
        JOIN point_entries e ON e.ref_key=CONCAT('CHARGE:', c.charge_id) AND e.memo='카드 충전'
        JOIN users u ON u.user_id=c.user_id WHERE c.status IN ('DONE','CANCELING')
        ORDER BY (c.refund_contact IS NOT NULL OR c.status='CANCELING') DESC, e.entry_id DESC LIMIT 20""",
        (rs, n) -> new Row(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getInt(4), rs.getTimestamp(5).toLocalDateTime(), rs.getString(6), "CANCELING".equals(rs.getString(7))));
    return rows.stream().map(r -> new PaidCard(r.id(), r.loginId(), r.amount(), r.at(),
        r.contact() == null ? r.amount() : Math.min(r.amount(), refundable(r.userId())), r.contact(), r.canceling())).toList();
  }

  private static void chargeRule(int amount, boolean guardianOk) {
    if (!guardianOk) throw bad("만 19세 이상이거나 보호자의 동의를 받았는지 확인해 주세요.");
    if (amount < MIN_CHARGE || amount > MAX_CHARGE || amount % 1_000 != 0) {
      throw bad("충전은 1,000원부터 100,000원까지 1,000원 단위로 할 수 있습니다.");
    }
  }

  @Transactional
  public void submitExam(long userId, String school, int grade, String subject, String term, List<MultipartFile> files) {
    String schoolName = schoolName(school);
    if (grade != 1 && grade != 2) throw bad("고1과 고2 시험지만 받습니다.");
    if (!SUBJECTS.contains(subject)) throw bad("국어·영어·수학·통합사회·통합과학 시험지만 받습니다.");
    if (!TERMS.contains(term)) throw bad("어느 시험인지 골라 주세요.");
    if (files == null || files.isEmpty() || files.size() > MAX_FILES) throw bad("시험지 사진이나 PDF를 1개부터 10개까지 올려 주세요.");
    List<Checked> checked = new ArrayList<>();
    for (MultipartFile file : files) checked.add(check(file));
    lock(userId);
    waitingLimit("point_exams", userId);
    if (exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", rewardKey(schoolName, grade, subject, term))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 받은 시험입니다. 다른 과목이나 다른 시험을 올려 주세요.");
    }
    for (Checked file : checked) {
      if (exists("""
          SELECT EXISTS(SELECT 1 FROM point_exam_files f JOIN point_exams e ON e.exam_id=f.exam_id
          WHERE f.sha256=? AND e.status<>'REJECTED')""", file.sha256())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 받은 시험지입니다. 다른 시험지를 올려 주세요.");
      }
    }
    long examId = insert("INSERT INTO point_exams (user_id, school, exam_year, grade, subject, term, status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'WAITING', ?)",
        userId, schoolName, EXAM_YEAR, grade, subject, term, Timestamp.valueOf(now()));
    for (Checked file : checked) {
      jdbc.update("INSERT INTO point_exam_files (exam_id, file_name, media_type, sha256, content) VALUES (?, ?, ?, ?, ?)",
          examId, file.name(), file.mediaType(), file.sha256(), file.content());
    }
  }

  @Transactional
  public void acceptExam(long adminId, long examId) {
    changed(jdbc.update("UPDATE point_exams SET status='DONE', decided_by=?, decided_at=? WHERE exam_id=? AND status='WAITING'",
        adminId, now(), examId));
    var exam = jdbc.queryForMap("SELECT user_id, school, grade, subject, term FROM point_exams WHERE exam_id=?", examId);
    String school = (String) exam.get("school");
    int grade = (int) number(exam, "grade");
    String subject = (String) exam.get("subject");
    String term = (String) exam.get("term");
    try {
      record(number(exam, "user_id"), "REWARD", EXAM_REWARD, rewardKey(school, grade, subject, term),
          "기출 제공 · " + school + " " + grade + "학년 " + term + " " + subject, adminId);
    } catch (DuplicateKeyException given) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 시험을 먼저 올린 분께 이미 드렸습니다. 「받지 않기」로 알려 주세요.");
    }
  }

  @Transactional
  public void rejectExam(long adminId, long examId, String reply) {
    changed(jdbc.update("UPDATE point_exams SET status='REJECTED', reply=?, decided_by=?, decided_at=? WHERE exam_id=? AND status='WAITING'",
        text(reply, 200, "알려 줄 내용"), adminId, now(), examId));
  }

  /** 자료를 산다. 원장·강사용은 원장·강사 계정만 산다. 이미 산 것이면 포인트를 다시 빼지 않는다. */
  @Transactional
  public void buy(long userId, long productId) {
    lock(userId);
    if (owns(userId, productId)) return;
    var found = jdbc.queryForList("SELECT title, price, kind FROM point_products WHERE product_id=? AND visible AND (audience='STUDENT' OR ?)",
        productId, teacher(userId));
    if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    int price = (int) number(found.getFirst(), "price");
    if (balance(userId) < price) throw new ResponseStatusException(HttpStatus.CONFLICT, "포인트가 모자랍니다. 충전한 뒤 받아 주세요.");
    record(userId, "USE", -price, useKey(userId, productId), found.getFirst().get("kind") + " · " + found.getFirst().get("title"), userId);
  }

  /** 포인트를 쓴다. 같은 {@code refKey}는 한 번만 빠진다. 모자라면 409. */
  @Transactional
  public void spend(long userId, int amount, String refKey, String memo) {
    lock(userId);
    if (exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", refKey)) return;
    if (balance(userId) < amount) throw new ResponseStatusException(HttpStatus.CONFLICT, "포인트가 모자랍니다. 충전한 뒤 다시 해 주세요.");
    record(userId, "USE", -amount, refKey, memo, userId);
  }

  /** 이 {@code refKey}로 이미 포인트를 썼는가. */
  @Transactional(readOnly = true)
  public boolean used(String refKey) {
    return exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", refKey);
  }

  /** 쓴 포인트를 그대로 되돌린다. 계좌 환불(REFUND)이 아니라 사용 취소라서 USE로 적어 돌려줄 수 있는 금액이 맞게 남는다. */
  @Transactional
  public void unspend(long userId, int amount, String refKey, String memo, long by) {
    lock(userId);
    record(userId, "USE", amount, refKey, memo, by);
  }

  public Download product(long userId, long productId, boolean admin) {
    if (!admin && !owns(userId, productId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return jdbc.query("SELECT title, content FROM point_products WHERE product_id=?",
        (rs, i) -> new Download(rs.getString("title") + ".pdf", "application/pdf", rs.getBytes("content")), productId)
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  /** 따로 둔 정답지. 산 회원과 관리자만 받는다. */
  public Download answer(long userId, long productId, boolean admin) {
    if (!admin && !owns(userId, productId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return jdbc.query("SELECT title, answer FROM point_products WHERE product_id=? AND answer IS NOT NULL",
        (rs, i) -> new Download(rs.getString("title") + " 정답.pdf", "application/pdf", rs.getBytes("answer")), productId)
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  /** 고쳐 쓰는 한글 파일. 산 원장·강사와 관리자만 받는다. */
  public Download hwpx(long userId, long productId, boolean admin) {
    if (!admin && !owns(userId, productId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return jdbc.query("SELECT title, hwpx FROM point_products WHERE product_id=? AND hwpx IS NOT NULL",
        (rs, i) -> new Download(rs.getString("title") + ".hwpx", HWPX, rs.getBytes("hwpx")), productId)
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  /** 첫 쪽 그림. 목록에 보이는 자료와 이미 산 자료만 보여 준다. */
  public byte[] preview(long userId, long productId, boolean admin) {
    return jdbc.query("SELECT preview FROM point_products WHERE product_id=? AND preview IS NOT NULL AND (? OR (visible AND (audience='STUDENT' OR ?)))",
        (rs, i) -> rs.getBytes("preview"), productId, admin || owns(userId, productId), teacher(userId))
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  /** 자료실: 잔액과 이 회원이 고를 수 있거나 이미 산 자료. 원장·강사에게는 강사용이, 학생에게는 학생용이 보인다. */
  public Map<String, Object> library(long userId) {
    boolean teacher = teacher(userId);
    return Map.of("balance", balance(userId), "teacher", teacher, "items", jdbc.queryForList("""
        SELECT p.product_id AS id, p.title, p.kind, p.grade, p.subject, p.book, p.unit, p.question_count AS questionCount, p.price,
               p.preview IS NOT NULL AS preview, p.answer IS NOT NULL AS answer, p.hwpx IS NOT NULL AS hwpx, p.visible AND p.audience=? AS onShelf, e.entry_id IS NOT NULL AS owned
        FROM point_products p LEFT JOIN point_entries e ON e.ref_key=CONCAT('USE:', ?, ':', p.product_id)
        WHERE (p.visible AND p.audience=?) OR e.entry_id IS NOT NULL
        ORDER BY p.grade, p.subject, p.book, p.product_id""", audience(teacher), userId, audience(teacher)));
  }

  /** 학생이 고를 수 있는 자료가 하나라도 있는지. 없으면 학생 앱에 자료실을 보이지 않는다. */
  public boolean libraryOpen() {
    return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM point_products WHERE visible AND audience='STUDENT')", Boolean.class));
  }

  public Download examFile(long fileId) {
    return jdbc.query("SELECT file_name, media_type, content FROM point_exam_files WHERE file_id=?",
        (rs, i) -> new Download(rs.getString("file_name"), rs.getString("media_type"), rs.getBytes("content")), fileId)
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  /** 계좌로 돌려준 만큼 포인트를 뺀다. {@code requestId}는 두 번 눌러도 한 번만 빠지게 한다. */
  @Transactional
  public void refund(long adminId, long userId, int amount, String requestId) {
    if (requestId == null || !requestId.matches("[A-Za-z0-9-]{8,60}")) throw bad("화면을 새로 고친 뒤 다시 해 주세요.");
    lock(userId);
    if (exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", "REFUND:" + requestId)) return;
    if (amount < 1 || amount > refundable(userId)) throw bad("돌려줄 수 있는 포인트는 " + refundable(userId) + "포인트까지입니다.");
    record(userId, "REFUND", -amount, "REFUND:" + requestId, "충전 포인트 환불", adminId);
  }

  /** 1년이 지난 충전 포인트를 계좌로 돌려준 뒤 한 번에 뺀다. {@code won}은 화면에서 본 보낼 돈이고, 그 사이 달라졌으면 기록하지 않는다. */
  @Transactional
  public void refundLate(long adminId, long userId, int won, String requestId) {
    if (requestId == null || !requestId.matches("[A-Za-z0-9-]{8,60}")) throw bad("화면을 새로 고친 뒤 다시 해 주세요.");
    lock(userId);
    if (exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", "REFUND-LATE:" + requestId)) return;
    PointLots lots = lots(userId);
    if (lots.latePoints() == 0 || lots.lateWon() != won) throw bad("돌려줄 금액이 달라졌습니다. 화면을 새로 고친 뒤 다시 해 주세요.");
    record(userId, "REFUND", -lots.latePoints(), "REFUND-LATE:" + requestId, "기간 지난 충전 포인트 환불 · " + String.format("%,d", won) + "원", adminId);
  }

  /** 자료 한 개의 분류. {@code price}가 없으면 문항 수 × 100포인트. */
  public record Item(String title, int questionCount, Integer price, String audience, String kind, Integer grade, String subject,
      String book, String unit) {}

  /** 숨긴 채로 넣는다. 관리자가 「보이기」를 눌러야 회원에게 보인다. */
  @Transactional
  public long addProduct(long adminId, Item item, byte[] pdf, byte[] answer) {
    String name = text(item.title(), 100, "제목");
    if (item.questionCount() < 0 || item.questionCount() > 1_000) throw bad("문항 수를 확인해 주세요.");
    if (item.price() == null && item.questionCount() == 0) throw bad("문항 수나 포인트를 적어 주세요.");
    int price = item.price() == null ? item.questionCount() * PER_QUESTION : price(item.price());
    if (item.grade() != null && (item.grade() < 7 || item.grade() > 12)) throw bad("학년을 확인해 주세요.");
    String audience = item.audience() == null || item.audience().isBlank() ? "STUDENT" : item.audience();
    if (!AUDIENCES.contains(audience)) throw bad("학생용인지 원장·강사용인지 골라 주세요.");
    if (!"application/pdf".equals(mediaType(pdf)) || answer != null && !"application/pdf".equals(mediaType(answer))) throw bad("자료는 PDF로 올려 주세요.");
    return insert("""
        INSERT INTO point_products (title, question_count, price, content, visible, created_by, created_at, audience, kind, grade, subject, book, unit, preview, answer)
        VALUES (?, ?, ?, ?, FALSE, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", name, item.questionCount(), price, pdf, adminId, Timestamp.valueOf(now()),
        audience, optional(item.kind(), 20, "종류") == null ? "변형 문제" : item.kind().strip(), item.grade(), optional(item.subject(), 20, "과목"),
        optional(item.book(), 60, "교재"), optional(item.unit(), 40, "단원"), ProductPreview.firstPage(pdf), answer);
  }

  /** 원장·강사용 자료에 한글 파일을 붙인다. 정답이 함께 들어 있어 학생용에는 붙이지 않는다. 다시 붙이면 새 파일로 바뀐다. */
  @Transactional
  public void attachHwpx(long productId, String title, byte[] hwpx) {
    if (!isHwpx(hwpx)) throw bad("한글(HWPX) 파일로 올려 주세요.");
    // 같은 파일을 다시 보내면 바뀐 줄이 0이라서, 줄 수가 아니라 자료가 있는지로 가린다
    if (!exists("SELECT EXISTS(SELECT 1 FROM point_products WHERE product_id=? AND title=? AND audience='TEACHER')", productId, title)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "제목이 같은 원장·강사용 자료에만 붙일 수 있습니다.");
    }
    jdbc.update("UPDATE point_products SET hwpx=? WHERE product_id=?", hwpx, productId);
  }

  /** 이미 산 회원에게는 영향이 없다. */
  @Transactional
  public void priceProduct(long productId, int price) {
    if (jdbc.queryForObject("SELECT COUNT(*) FROM point_products WHERE product_id=?", Integer.class, productId) == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    jdbc.update("UPDATE point_products SET price=? WHERE product_id=?", price(price), productId);
  }

  @Transactional
  public void showProduct(long productId, boolean visible) {
    if (jdbc.queryForObject("SELECT COUNT(*) FROM point_products WHERE product_id=?", Integer.class, productId) == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    jdbc.update("UPDATE point_products SET visible=? WHERE product_id=?", visible, productId);
  }

  /** 자료실에 있는 자료 전부(숨긴 것 포함). 파일 내용은 넣지 않는다. */
  public List<Map<String, Object>> products() {
    return jdbc.queryForList("""
        SELECT p.product_id AS id, p.title, p.question_count AS questionCount, p.price, p.visible, p.audience, p.kind, p.answer IS NOT NULL AS answer, p.hwpx IS NOT NULL AS hwpx,
               (SELECT COUNT(*) FROM point_entries e WHERE e.kind='USE' AND e.ref_key LIKE CONCAT('USE:%:', p.product_id)) AS sold
        FROM point_products p ORDER BY p.product_id DESC""");
  }

  /** 잘못 올렸거나 새것으로 바꾼 자료를 지운다. 되돌릴 수 없어서 숨겨져 있고, 받은 회원이 없고, 제목이 그대로 맞을 때만 지운다. */
  @Transactional
  public void removeProduct(long productId, String title) {
    int removed = jdbc.update("""
        DELETE FROM point_products WHERE product_id=? AND title=? AND NOT visible
          AND NOT EXISTS (SELECT 1 FROM point_entries e WHERE e.ref_key LIKE CONCAT('USE:%:', ?))""", productId, title, productId);
    if (removed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "숨겨져 있고 받은 회원이 없고 제목이 같은 자료만 지울 수 있습니다.");
  }

  public Map<String, Object> adminOverview() {
    var exams = jdbc.queryForList("""
        SELECT e.exam_id AS id, u.login_id AS loginId, e.school, e.grade, e.subject, e.term, e.created_at AS at
        FROM point_exams e JOIN users u ON u.user_id=e.user_id WHERE e.status='WAITING' ORDER BY e.exam_id""");
    for (var exam : exams) {
      exam.put("files", jdbc.queryForList("SELECT file_id AS id, file_name AS name FROM point_exam_files WHERE exam_id=? ORDER BY file_id", exam.get("id")));
    }
    var members = jdbc.queryForList("""
        SELECT e.user_id AS id, u.login_id AS loginId
        FROM point_entries e JOIN users u ON u.user_id=e.user_id GROUP BY e.user_id, u.login_id ORDER BY MAX(e.entry_id) DESC LIMIT 200""");
    for (var member : members) {
      PointLots lots = lots(number(member, "id"));
      member.put("balance", lots.balance());
      member.put("refundable", lots.refundable());
      member.put("latePoints", lots.latePoints());
      member.put("lateWon", lots.lateWon());
    }
    return Map.of(
        "charges", jdbc.queryForList("""
            SELECT c.charge_id AS id, u.login_id AS loginId, c.amount, c.depositor, c.created_at AS at
            FROM point_charges c JOIN users u ON u.user_id=c.user_id WHERE c.status='WAITING' ORDER BY c.charge_id"""),
        "exams", exams,
        "products", products(),
        "members", members,
        "entries", jdbc.queryForList("""
            SELECT u.login_id AS loginId, e.kind, e.amount, e.memo, e.created_at AS at
            FROM point_entries e JOIN users u ON u.user_id=e.user_id ORDER BY e.entry_id DESC LIMIT 200"""));
  }

  /** 확장자가 아니라 파일 앞부분으로 형식을 가린다. */
  static String mediaType(byte[] b) {
    if (b.length > 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') return "application/pdf";
    if (b.length > 3 && (b[0] & 255) == 0xFF && (b[1] & 255) == 0xD8 && (b[2] & 255) == 0xFF) return "image/jpeg";
    if (b.length > 8 && (b[0] & 255) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
    if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
    return null;
  }

  /** HWPX는 첫 칸에 형식 이름을 압축하지 않고 적어 둔 ZIP이다. */
  static boolean isHwpx(byte[] b) {
    byte[] mark = ("mimetype" + HWPX).getBytes(StandardCharsets.US_ASCII);
    return b.length > 30 + mark.length && b[0] == 'P' && b[1] == 'K' && Arrays.equals(b, 30, 30 + mark.length, mark, 0, mark.length);
  }

  static Checked check(MultipartFile file) {
    if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_BYTES) throw bad("파일 한 개는 10MB까지 올릴 수 있습니다.");
    try {
      byte[] content = file.getBytes();
      String type = mediaType(content);
      if (type == null) throw bad("사진(JPG·PNG·WEBP)이나 PDF만 올릴 수 있습니다.");
      String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().replaceAll("[\\p{Cntrl}/\\\\]", " ").strip();
      if (name.isEmpty()) name = "시험지";
      if (name.length() > 180) name = name.substring(name.length() - 180);
      return new Checked(name, type, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)), content);
    } catch (IOException | NoSuchAlgorithmException e) {
      throw bad("파일을 읽지 못했습니다. 다시 올려 주세요.");
    }
  }

  private void record(long userId, String kind, int amount, String refKey, String memo, long by) {
    jdbc.update("INSERT INTO point_entries (user_id, kind, amount, ref_key, memo, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
        userId, kind, amount, refKey, memo, by, now());
  }

  private static int price(int price) {
    if (price < 0 || price > MAX_CHARGE) throw bad("포인트는 0부터 100,000까지 적어 주세요.");
    return price;
  }

  private static String optional(String value, int max, String label) {
    return value == null || value.isBlank() ? null : text(value, max, label);
  }

  /** 원장·강사(TUTOR)와 관리자. */
  private boolean teacher(long userId) {
    return exists("SELECT EXISTS(SELECT 1 FROM users WHERE user_id=? AND role IN ('TUTOR','ADMIN'))", userId);
  }

  private static String audience(boolean teacher) {
    return teacher ? "TEACHER" : "STUDENT";
  }

  private boolean owns(long userId, long productId) {
    return exists("SELECT EXISTS(SELECT 1 FROM point_entries WHERE ref_key=?)", useKey(userId, productId));
  }

  private boolean exists(String sql, Object... args) {
    return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, args));
  }

  /** 「압구정고등학교」와 「압구정고」를 같은 학교로 센다. */
  static String schoolName(String school) {
    String name = text(school == null ? null : school.replaceAll("\\s+", ""), 30, "학교 이름");
    return name.endsWith("고등학교") ? name.substring(0, name.length() - 3) : name;
  }

  private static String rewardKey(String school, int grade, String subject, String term) {
    return "REWARD:" + EXAM_YEAR + ":" + school + ":" + grade + ":" + subject + ":" + term;
  }

  private static String useKey(long userId, long productId) {
    return "USE:" + userId + ":" + productId;
  }

  void lock(long userId) {
    if (jdbc.queryForList("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", userId).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "회원을 찾지 못했습니다.");
    }
  }

  private void waitingLimit(String table, long userId) {
    int waiting = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE user_id=? AND status='WAITING'", Integer.class, userId);
    if (waiting >= MAX_WAITING) throw new ResponseStatusException(HttpStatus.CONFLICT, "확인을 기다리는 것이 5건 있습니다. 확인이 끝난 뒤 다시 올려 주세요.");
  }

  long insert(String sql, Object... args) {
    var key = new GeneratedKeyHolder();
    jdbc.update(con -> {
      PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
      for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
      return ps;
    }, key);
    return key.getKey().longValue();
  }

  static void changed(int rows) {
    if (rows == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리했거나 없는 신청입니다. 화면을 새로 고쳐 주세요.");
  }

  static long number(Map<String, Object> row, String key) {
    return ((Number) row.get(key)).longValue();
  }

  static String text(String value, int max, String label) {
    String text = value == null ? "" : value.strip();
    if (text.isEmpty() || text.length() > max) throw bad(label + "을(를) " + max + "자 이내로 적어 주세요.");
    return text;
  }

  static LocalDateTime now() {
    return LocalDateTime.now(Clock.systemUTC());
  }

  static ResponseStatusException bad(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
