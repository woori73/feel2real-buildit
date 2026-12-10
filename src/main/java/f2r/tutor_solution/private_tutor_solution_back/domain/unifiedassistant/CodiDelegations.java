package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;

/** Only numbered routes and bounded metadata cross the storage boundary. */
@Service
@RequiredArgsConstructor
class CodiDelegations {
  enum Summary { 일정조사, 자료비교, 공개조사 }
  record Start(UUID id, UUID room, UUID card, int slot, Summary summary, Instant openedAt) {
    Start(UUID id, UUID room, UUID card, int slot, Summary summary) { this(id,room,card,slot,summary,null); }
  }
  record Receipt(UUID id, UUID room, UUID card, int slot, Summary summary, Instant sent, String state,
      boolean notified, UUID consentId, List<String> fields) {}
  record Target(UUID id, int slot) {}
  record Consent(UUID id, UUID room, UUID card, Summary summary, String text, List<Target> targets) {
    @Override public String toString() { return "CodiDelegations.Consent[redacted]"; }
  }
  record Peer(UUID id, String text) {
    @Override public String toString() { return "CodiDelegations.Peer[redacted]"; }
  }
  record Material(UUID inputId, String plan, String text, UUID peerId, String peerText, List<Peer> peers) {
    Material(UUID inputId, String plan, String text, UUID peerId, String peerText) {
      this(inputId, plan, text, peerId, peerText, null);
    }
    @Override public String toString() { return "CodiDelegations.Material"; }
  }
  private final JdbcTemplate db;
  private final InstantSource clock;
  private final CodiChiefCompare chief;
  private final AssistantModelBudget budget;
  private static final String SCOPE = "owner_id=? AND academy_id=? AND conversation_id=?";
  private static final String TABLE = "codi_delegations";
  private static final String ACTIVE = " AND dismissed=false";
  private static final Duration WINDOW = Duration.ofMinutes(30);

  @Transactional
  List<String> approve(long owner, long academy, Consent consent) {
    if (consent == null || consent.id == null || consent.room == null || consent.card == null
        || consent.summary == null || consent.text == null || consent.text.isBlank()
        || consent.text.length() > 1000 || consent.targets == null || consent.targets.isEmpty()
        || consent.targets.size() > 3) throw bad();
    String text = consent.text.strip();
    if (CodiPhoneAction.restricted(text) || !text.equals(CodiChiefCompare.redact(text))
        || containsStudentName(academy, text)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, CodiPhoneAction.PRIVATE_NOTICE);
    }
    List<String> fields = disclosedFields(text);
    Set<UUID> ids = new HashSet<>();
    Set<Integer> slots = new HashSet<>();
    var now = Timestamp.from(clock.instant());
    db.queryForList("SELECT user_id FROM users WHERE user_id=? FOR UPDATE", Long.class, owner);
    for (Target target : consent.targets) {
      if (target == null || target.id == null || target.slot < 1 || target.slot > 5
          || !ids.add(target.id) || !slots.add(target.slot)) throw bad();
      Integer existing = db.queryForObject("""
          SELECT COUNT(*) FROM codi_delegations WHERE owner_id=? AND academy_id=? AND conversation_id=?
          AND card_id=? AND assistant_slot=? AND state<>'EXPIRED' AND dismissed=false AND id<>?
          """, Integer.class, owner, academy, consent.room.toString(), consent.card.toString(),
          target.slot, target.id.toString());
      if (existing != null && existing > 0) throw alreadyReturned();
      db.update("""
          INSERT INTO codi_delegations
          (id,owner_id,academy_id,conversation_id,card_id,assistant_slot,plan_summary,sent_at,state,
           approved_at,consent_id,disclosed_fields)
          VALUES (?,?,?,?,?,?,?,?,'APPROVED',?,?,?) ON DUPLICATE KEY UPDATE id=id
          """, target.id.toString(), owner, academy, consent.room.toString(), consent.card.toString(), target.slot,
          consent.summary.name(), now, now, consent.id.toString(), String.join(",", fields));
      var row = receipt(owner, academy, consent.room, target.id);
      if (row.slot != target.slot || !row.card.equals(consent.card) || row.summary != consent.summary
          || !consent.id.equals(row.consentId) || !row.fields.equals(fields)) throw bad();
    }
    return fields;
  }

  private boolean containsStudentName(long academy, String text) {
    if (academy <= 0) return false;
    return Boolean.TRUE.equals(db.queryForObject("""
        SELECT EXISTS(
          SELECT 1 FROM academy_easy_business_links al
          JOIN easy_student_weekday_schedules s USING (business_id)
          JOIN easy_students es USING (student_id)
          WHERE al.academy_id=? AND CHAR_LENGTH(TRIM(es.name))>=2 AND LOCATE(TRIM(es.name), ?) > 0
          UNION ALL
          SELECT 1 FROM academy_easy_business_links al
          JOIN easy_classes c USING (business_id)
          JOIN easy_class_members m USING (class_id)
          JOIN easy_students es USING (student_id)
          WHERE al.academy_id=? AND CHAR_LENGTH(TRIM(es.name))>=2 AND LOCATE(TRIM(es.name), ?) > 0
        )
        """, Boolean.class, academy, text, academy, text));
  }

  static List<String> disclosedFields(String text) {
    text = text.split("\n\n찾기·정리만,", 2)[0];
    var fields = new ArrayList<>(List.of("요청 문장"));
    if (text.matches("(?s).*(날짜|일정|당일|요일|\\d{1,2}월|\\d{1,2}일|오전|오후).*")) fields.add("날짜·시간");
    if (text.matches("(?s).*(인원|\\d+\\s*명|\\d+\\s*인).*")) fields.add("인원");
    if (text.matches("(?s).*(지역|장소|주소|근처|부근|도착|출발|숙소|당일치기).*")) fields.add("지역·장소");
    return List.copyOf(fields);
  }

  @Transactional
  void start(long owner, long academy, Start start) {
    if (start == null || start.room == null || start.id == null || start.card == null ||
        start.slot < 1 || start.slot > 5 || start.summary == null) throw bad();
    Instant now = clock.instant();
    Instant sent = start.openedAt == null || start.openedAt.isAfter(now) ? now : start.openedAt;
    if (sent.isBefore(now.minus(Duration.ofDays(8)))) throw bad();
    db.update("""
        INSERT INTO codi_delegations
        (id,owner_id,academy_id,conversation_id,card_id,assistant_slot,plan_summary,sent_at,state)
        VALUES (?,?,?,?,?,?,?,?,'WAITING') ON DUPLICATE KEY UPDATE id=id
        """, start.id.toString(), owner, academy, start.room.toString(), start.card.toString(), start.slot,
        start.summary.name(), Timestamp.from(sent));
    var saved = receipt(owner, academy, start.room, start.id);
    if (!saved.card.equals(start.card) || start.slot != saved.slot || start.summary != saved.summary) throw bad();
    if ("APPROVED".equals(saved.state)) {
      db.update("""
          UPDATE codi_delegations SET state='WAITING',sent_at=?,shared_at=?
          WHERE owner_id=? AND academy_id=? AND conversation_id=? AND id=? AND state='APPROVED' AND dismissed=false
          """, Timestamp.from(sent), Timestamp.from(sent), owner, academy, start.room.toString(), start.id.toString());
    }
  }

  private static Receipt map(java.sql.ResultSet r, int index) throws java.sql.SQLException {
    String consent = r.getString("consent_id");
    String fields = r.getString("disclosed_fields");
    return new Receipt(UUID.fromString(r.getString("id")), UUID.fromString(r.getString("conversation_id")),
        UUID.fromString(r.getString("card_id")),r.getInt("assistant_slot"),Summary.valueOf(r.getString("plan_summary")),
        r.getTimestamp("sent_at").toInstant(), r.getString("state"),r.getBoolean("notified"),
        consent == null ? null : UUID.fromString(consent), fields == null ? List.of() : List.of(fields.split(",")));
  }

  private Receipt receipt(long owner, long academy, UUID room, UUID id) {
    return db.query("SELECT * FROM " + TABLE + " WHERE " + SCOPE + " AND id=?" + ACTIVE,
        CodiDelegations::map,owner,academy,room.toString(),id.toString()).stream().findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  @Transactional
  List<Receipt> list(long owner, long academy, UUID room) {
    db.update("UPDATE " + TABLE + " SET state='EXPIRED' WHERE " + SCOPE + " AND state='WAITING' AND sent_at<=?",
        owner,academy,room.toString(), Timestamp.from(clock.instant().minus(WINDOW)));
    return db.query("SELECT * FROM " + TABLE + " WHERE " + SCOPE + ACTIVE
        + " ORDER BY sent_at DESC", CodiDelegations::map,owner,academy,room.toString());
  }

  List<Receipt> history(long owner, long academy, UUID room) {
    return db.query("SELECT * FROM " + TABLE + " WHERE " + SCOPE
        + " AND shared_at IS NOT NULL ORDER BY shared_at DESC LIMIT 50",
        CodiDelegations::map, owner, academy, room.toString());
  }

  boolean notifyOnce(long owner,long academy,UUID room,UUID id) {
    return db.update("UPDATE " + TABLE + " SET notified=true WHERE " + SCOPE
        + " AND id=? AND state='EXPIRED' AND notified=false" + ACTIVE,owner,academy,room.toString(),id.toString()) == 1;
  }

  void dismiss(long owner,long academy,UUID room,UUID id) {
    db.update("UPDATE " + TABLE + " SET dismissed=true,state='EXPIRED' WHERE " + SCOPE
        + " AND id=? AND state<>'RETURNED'",owner,academy,room.toString(),id.toString());
  }

  @Transactional
  String review(long owner, long academy, UUID room, UUID id, Material m) {
    if (m == null || m.inputId == null || m.plan == null || m.plan.isBlank() || m.plan.length()>1800) throw bad();
    var target = receipt(owner,academy,room,id);
    if ("RETURNED".equals(target.state)) throw alreadyReturned();
    var answers = new ArrayList<CodiChiefCompare.Answer>();
    List<Peer> peers = m.peers == null
        ? (m.peerId == null ? List.of() : List.of(new Peer(m.peerId, m.peerText))) : m.peers;
    if (peers.size() > 2) throw bad();
    Set<Integer> slots = new HashSet<>(Set.of(target.slot));
    for (Peer input : peers) {
      if (input == null || input.id == null) throw bad();
      var peer = receipt(owner,academy,room,input.id);
      if (!peer.card.equals(target.card) || !slots.add(peer.slot) || !"RETURNED".equals(peer.state)
          || target.consentId != null && !target.consentId.equals(peer.consentId)) throw bad();
      answers.add(answer(peer.slot, input.text));
    }
    if ("APPROVED".equals(target.state)) throw bad();
    answers.add(answer(target.slot,m.text));
    int claimed = db.update("UPDATE " + TABLE + " SET state='RETURNED',return_id=? WHERE " + SCOPE
        + " AND id=? AND state<>'RETURNED'" + ACTIVE,m.inputId.toString(),owner,academy,room.toString(),id.toString());
    if (claimed == 0) throw alreadyReturned();
    if (!budget.tryAcquireCodi(owner)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    // Keep the claim transactional so a failed review can be retried.
    return chief.review(m.plan,answers).text();
  }

  private static ResponseStatusException alreadyReturned() {
    return new ResponseStatusException(HttpStatus.CONFLICT, "이미 검토한 위임 결과입니다.");
  }

  private static CodiChiefCompare.Answer answer(int slot,String text) {
    if (text == null || text.isBlank() || text.length()>CodiChiefCompare.LIMIT) throw bad();
    return new CodiChiefCompare.Answer("비서 " + slot,CodiChiefCompare.redact(text),true);
  }

  private static ResponseStatusException bad() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST,"위임과 공유 자료를 확인해 주세요.");
  }
}
