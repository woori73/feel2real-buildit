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
  record Receipt(UUID id, UUID room, UUID card, int slot, Summary summary, Instant sent, String state, boolean notified) {}
  record Material(UUID inputId, String plan, String text, UUID peerId, String peerText) {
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
  }

  private static Receipt map(java.sql.ResultSet r, int index) throws java.sql.SQLException {
    return new Receipt(UUID.fromString(r.getString("id")), UUID.fromString(r.getString("conversation_id")),
        UUID.fromString(r.getString("card_id")),r.getInt("assistant_slot"),Summary.valueOf(r.getString("plan_summary")),
        r.getTimestamp("sent_at").toInstant(), r.getString("state"),r.getBoolean("notified"));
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

  boolean notifyOnce(long owner,long academy,UUID room,UUID id) {
    return db.update("UPDATE " + TABLE + " SET notified=true WHERE " + SCOPE
        + " AND id=? AND state='EXPIRED' AND notified=false" + ACTIVE,owner,academy,room.toString(),id.toString()) == 1;
  }

  void dismiss(long owner,long academy,UUID room,UUID id) {
    db.update("UPDATE " + TABLE + " SET dismissed=true,state='EXPIRED' WHERE " + SCOPE
        + " AND id=? AND state<>'RETURNED'",owner,academy,room.toString(),id.toString());
  }

  String review(long owner, long academy, UUID room, UUID id, Material m) {
    if (m == null || m.inputId == null || m.plan == null || m.plan.isBlank() || m.plan.length()>1800) throw bad();
    var target = receipt(owner,academy,room,id);
    if ("RETURNED".equals(target.state) && !sameReturn(owner,academy,room,id,m.inputId)) throw bad();
    var answers = new ArrayList<CodiChiefCompare.Answer>();
    if (m.peerId != null) {
      var peer = receipt(owner,academy,room,m.peerId);
      if (!peer.card.equals(target.card) || peer.slot == target.slot || !"RETURNED".equals(peer.state)) throw bad();
      answers.add(answer(peer.slot, m.peerText));
    }
    answers.add(answer(target.slot,m.text));
    if (!budget.tryAcquireCodi(owner)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    String report = chief.review(m.plan,answers).text();
    int claimed = db.update("UPDATE " + TABLE + " SET state='RETURNED',return_id=? WHERE " + SCOPE
        + " AND id=? AND state<>'RETURNED'" + ACTIVE,m.inputId.toString(),owner,academy,room.toString(),id.toString());
    if (claimed == 0 && !sameReturn(owner,academy,room,id,m.inputId)) throw new ResponseStatusException(HttpStatus.CONFLICT);
    return report;
  }

  private boolean sameReturn(long owner,long academy,UUID room,UUID id,UUID input) {
    return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM " + TABLE + " WHERE " + SCOPE
        + " AND id=? AND return_id=?" + ACTIVE + ")",Boolean.class,owner,academy,room.toString(),id.toString(),input.toString()));
  }

  private static CodiChiefCompare.Answer answer(int slot,String text) {
    if (text == null || text.isBlank() || text.length()>CodiChiefCompare.LIMIT) throw bad();
    return new CodiChiefCompare.Answer("비서 " + slot,CodiChiefCompare.redact(text),true);
  }

  private static ResponseStatusException bad() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST,"위임과 공유 자료를 확인해 주세요.");
  }
}
