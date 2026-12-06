package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import static org.assertj.core.api.Assertions.*;

import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "app.jwt.secret=12345678901234567890123456789012",
      "buildit.lesson-summary.enabled=false"
    })
@Transactional
class LessonRetentionMySqlTest {
  @Autowired Sessions sessions;
  @Autowired Chunks chunks;
  @Autowired LessonProcessing processor;
  @Autowired EntityManager em;

  @Test
  void
      givenRecordingDisabled_whenConfirmedRetentionExpires_thenWorkerClearsTranscriptAndLeavesRecordId() {
    Instant old = Instant.now().minus(Duration.ofDays(8));
    var row = new LessonSession();
    row.id = UUID.randomUUID().toString();
    row.academyId = 12L;
    row.businessId = 1L;
    row.studentId = 46L;
    row.ownerId = 3L;
    row.consentId = 1L;
    row.state = "CONFIRMED";
    row.startedAt = old;
    row.finishedAt = old;
    row.confirmedAt = old;
    row.recordId = 77L;
    row.draft = "{}";
    sessions.saveAndFlush(row);
    var part = new LessonChunk();
    part.id = row.id + "-0";
    part.sessionId = row.id;
    part.sha256 = "a".repeat(64);
    part.stage = "CLEAN";
    part.transcript = "합성 수업";
    part.receivedAt = old;
    chunks.saveAndFlush(part);
    em.clear();
    assertThat(sessions.work(Instant.now(), Instant.now().minus(Duration.ofDays(7))))
        .contains(row.id);
    processor.session(row.id);
    em.flush();
    em.clear();
    assertThat(chunks.findById(part.id).orElseThrow().transcript).isNull();
    var retained = sessions.findById(row.id).orElseThrow();
    assertThat(retained.draft).isNull();
    assertThat(retained.recordId).isEqualTo(77L);
  }
}
