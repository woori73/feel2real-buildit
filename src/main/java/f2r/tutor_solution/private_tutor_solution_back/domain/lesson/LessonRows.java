package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.jpa.repository.Query;

@Entity
@Table(name = "codi_lesson_consents")
class LessonConsent {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  Long academyId, studentId, operatorId;
  String signer;
  boolean adultStudentAge, granted;
  Instant recordedAt;
}

@Entity
@Table(name = "codi_lesson_sessions")
class LessonSession {
  @Id String id;
  Long academyId, businessId, studentId, ownerId, consentId, recordId;
  String state;
  Instant startedAt, finishedAt, confirmedAt;

  @Column(columnDefinition = "text")
  String draft;

  int chunkCount;
}

@Entity
@Table(name = "codi_lesson_chunks")
class LessonChunk {
  @Id String id;
  String sessionId, sha256, stage;
  int seqNo;
  Instant receivedAt;

  @Column(columnDefinition = "mediumtext")
  String transcript;
}

interface Consents extends JpaRepository<LessonConsent, Long> {
  Optional<LessonConsent> findFirstByAcademyIdAndStudentIdOrderByIdDesc(Long academy, Long student);
}

interface Sessions extends JpaRepository<LessonSession, String> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("from LessonSession where id=:id")
  Optional<LessonSession> locked(String id);

  List<LessonSession> findTop20ByAcademyIdAndOwnerIdOrderByStartedAtDesc(Long academy, Long owner);

  List<LessonSession> findByAcademyIdAndStudentIdAndStateIn(
      Long academy, Long student, List<String> states);

  List<LessonSession> findByOwnerIdAndState(Long owner, String state);

  @Query(
      "select s.id from LessonSession s where s.state='PROCESSING' or (s.state='RECORDING' and"
          + " s.startedAt<:deadline) or (s.state in ('CONFIRMED','UNDONE') and"
          + " s.confirmedAt<:expiry and s.draft is not null) or (s.state in ('DRAFT','FAILED') and"
          + " s.finishedAt<:expiry) order by s.startedAt")
  List<String> work(Instant deadline, Instant expiry);
}

interface Chunks extends JpaRepository<LessonChunk, String> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("from LessonChunk where id=:id")
  Optional<LessonChunk> locked(String id);

  @Query("select c.sessionId from LessonChunk c where c.id=:id")
  Optional<String> sessionFor(String id);

  List<LessonChunk> findBySessionIdOrderBySeqNo(String session);

  @Query(
      "select c.id from LessonChunk c where c.stage not in ('CLEAN','PURGED') order by"
          + " c.receivedAt")
  List<String> work();
}
