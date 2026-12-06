package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import static f2r.tutor_solution.private_tutor_solution_back.domain.lesson.LessonPolicy.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
class LessonService {
  final Sessions sessions;
  final Consents consents;
  final Chunks chunks;
  final CodiAppAccess app;
  final EasyTutorAccessService access;
  final CoordStudentIdentity identity;
  final EasyStudentRepository students;
  final DashboardAttendanceService attendance;
  final EasyLessonRecordService records;
  final ObjectProvider<LessonCloud> cloud;
  final EasyAttendanceService roster;
  final CoordJobRepository jobs;

  @Value("${buildit.lesson-summary.enabled:false}")
  boolean enabled;

  boolean isEnabled() {
    return enabled;
  }

  void requireOn() {
    if (!enabled)
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "수업 기록 준비 중입니다.");
  }

  AuthenticatedPrincipal actor(AuthenticatedPrincipal p) {
    return p.forCodiAcademy(app.requireAcademy(p));
  }

  void student(AuthenticatedPrincipal p, long bid, long sid) {
    access.requireAllowedBusiness(p, bid);
    try {
      identity.requireLinkedStudent(bid, sid);
    } catch (IllegalArgumentException e) {
      throw denied();
    }
  }

  List<?> businesses(AuthenticatedPrincipal p) {
    return access.allowedBusinesses(actor(p));
  }

  Object search(AuthenticatedPrincipal p, long bid, String q) {
    return attendance.search(actor(p), new DashboardAttendanceService.Search(bid, q));
  }

  LessonConsent latest(long academy, long sid) {
    return consents.findFirstByAcademyIdAndStudentIdOrderByIdDesc(academy, sid).orElse(null);
  }

  record ConsentInfo(boolean granted, String signer, Instant recordedAt) {}

  ConsentInfo consentInfo(AuthenticatedPrincipal p, long bid, long sid) {
    var owner = actor(p);
    student(owner, bid, sid);
    var c = latest(owner.codiAcademyId(), sid);
    return c == null
        ? new ConsentInfo(false, "", null)
        : new ConsentInfo(c.granted, c.signer, c.recordedAt);
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public ConsentInfo consent(
      AuthenticatedPrincipal p,
      long bid,
      long sid,
      boolean grant,
      String signer,
      boolean verified14) {
    var owner = actor(p);
    student(owner, bid, sid);
    students.findLockedByStudentId(sid).orElseThrow(LessonPolicy::denied);
    if (grant) {
      requireOn();
      LessonPolicy.consent(signer, verified14);
    }
    var old = latest(owner.codiAcademyId(), sid);
    if (grant && old != null && old.granted)
      return new ConsentInfo(true, old.signer, old.recordedAt);
    if (!grant && (old == null || !old.granted)) return new ConsentInfo(false, "", null);
    var c = new LessonConsent();
    c.academyId = owner.codiAcademyId();
    c.studentId = sid;
    c.operatorId = owner.userId();
    c.granted = grant;
    c.signer = grant ? signer : old.signer;
    c.adultStudentAge = grant ? verified14 : old.adultStudentAge;
    c.recordedAt = Instant.now();
    consents.save(c);
    if (!grant) {
      for (var active : sessions.findByAcademyIdAndStudentIdAndStateIn(c.academyId, sid, ACTIVE)) {
        var session = sessions.locked(active.id).orElseThrow();
        if (ACTIVE.contains(session.state)) {
          session.state = "REVOKED";
          session.finishedAt = c.recordedAt;
          session.draft = null;
          for (var chunk : chunks.findBySessionIdOrderBySeqNo(session.id)) {
            chunk.stage = "DISCARD";
            chunk.transcript = null;
          }
        }
      }
    }
    return new ConsentInfo(grant, c.signer, c.recordedAt);
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public Object start(AuthenticatedPrincipal p, long bid, long sid) {
    requireOn();
    var owner = actor(p);
    student(owner, bid, sid);
    jobs.lockDraftOwner(owner.userId());
    students.findLockedByStudentId(sid).orElseThrow(LessonPolicy::denied);
    var c = latest(owner.codiAcademyId(), sid);
    if (c == null || !c.granted) throw denied();
    if (!sessions.findByOwnerIdAndState(owner.userId(), "RECORDING").isEmpty()) throw conflict();
    var s = new LessonSession();
    s.id = UUID.randomUUID().toString();
    s.ownerId = p.userId();
    s.academyId = owner.codiAcademyId();
    s.businessId = bid;
    s.studentId = sid;
    s.consentId = c.id;
    s.startedAt = Instant.now();
    s.state = "RECORDING";
    sessions.save(s);
    return view(s);
  }

  LessonSession owned(AuthenticatedPrincipal p, String id) {
    var owner = actor(p);
    var s = sessions.locked(id).orElseThrow(LessonPolicy::denied);
    if (!s.ownerId.equals(p.userId()) || !s.academyId.equals(owner.codiAcademyId())) throw denied();
    student(owner, s.businessId, s.studentId);
    return s;
  }

  boolean hasConsent(LessonSession s) {
    var c = latest(s.academyId, s.studentId);
    return c != null && c.granted && c.id.equals(s.consentId);
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public void upload(AuthenticatedPrincipal p, String id, int sequence, byte[] bytes)
      throws Exception {
    requireOn();
    var s = owned(p, id);
    if (!hasConsent(s)) throw denied();
    if (bytes.length < 4
        || bytes.length > MAX_BYTES
        || bytes[0] != 0x1a
        || bytes[1] != 0x45
        || bytes[2] != (byte) 0xdf
        || bytes[3] != (byte) 0xa3
        || sequence < 0
        || sequence >= MAX_CHUNKS) throw invalid();
    String key = id + "-" + sequence,
        hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    var previous = chunks.findById(key);
    if (previous.isPresent()) {
      if (!hash.equals(previous.get().sha256)) throw conflict();
      return;
    }
    if (!"RECORDING".equals(s.state)
        || s.chunkCount != sequence
        || Instant.now().isAfter(s.startedAt.plusSeconds(7200 + 60))) throw conflict();
    cloud.getObject().upload(key, bytes);
    var c = new LessonChunk();
    c.id = key;
    c.sessionId = id;
    c.seqNo = sequence;
    c.receivedAt = Instant.now();
    c.sha256 = hash;
    c.stage = "UPLOADED";
    chunks.save(c);
    s.chunkCount++;
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public Object finish(AuthenticatedPrincipal p, String id) {
    var s = owned(p, id);
    if ("RECORDING".equals(s.state)) seal(s);
    return view(s);
  }

  static void seal(LessonSession s) {
    s.finishedAt = Instant.now();
    s.state = s.chunkCount > 0 ? "PROCESSING" : "EMPTY";
  }

  record View(
      String id,
      String studentName,
      String state,
      Instant startedAt,
      int chunks,
      JsonNode summary,
      Instant undoUntil) {}

  View view(LessonSession s) {
    return new View(
        s.id,
        identity.requireLinkedStudent(s.businessId, s.studentId).displayName(),
        s.state,
        s.startedAt,
        s.chunkCount,
        s.draft == null ? null : JSON.readTree(s.draft),
        s.confirmedAt == null ? null : s.confirmedAt.plusSeconds(600));
  }

  List<View> recent(AuthenticatedPrincipal p) {
    var owner = actor(p);
    var out = new ArrayList<View>();
    for (var s :
        sessions.findTop20ByAcademyIdAndOwnerIdOrderByStartedAtDesc(
            owner.codiAcademyId(), owner.userId())) {
      try {
        student(owner, s.businessId, s.studentId);
        out.add(view(s));
      } catch (org.springframework.security.access.AccessDeniedException e) {
        /* detached business */
      } catch (ResponseStatusException e) {
        if (e.getStatusCode().value() != 403) throw e;
      }
    }
    return out;
  }

  List<String> names(long bid) {
    return roster.studentOverview(bid).stream()
        .map(EasyAttendanceService.StudentOverviewRow::name)
        .filter(Objects::nonNull)
        .flatMap(
            n ->
                n.matches("[가-힣]{3}")
                    ? java.util.stream.Stream.of(n, n.substring(1))
                    : java.util.stream.Stream.of(n))
        .toList();
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public Object confirm(AuthenticatedPrincipal p, String id, JsonNode body) {
    requireOn();
    var s = owned(p, id);
    if ("CONFIRMED".equals(s.state)) return view(s);
    if (!"DRAFT".equals(s.state) || !hasConsent(s)) throw conflict();
    var f = fields(body);
    var names = names(s.businessId);
    f.replaceAll((k, v) -> mask(v, names));
    if (f.values().stream().allMatch(String::isBlank)) throw invalid();
    String note =
        String.join(
            "\n",
            List.of(
                "설명한 개념 · " + f.get("concepts"),
                "막힌 곳 · " + f.get("difficulty"),
                "다음 수업 · " + f.get("next")));
    var form =
        new EasyLessonRecordService.LessonForm(
            null,
            s.startedAt.atZone(ZoneId.of("Asia/Seoul")).toLocalDate().toString(),
            f.get("scope"),
            null,
            null,
            f.get("homework"),
            note);
    s.recordId = records.createLesson(s.businessId, s.studentId, form, "CODI").lessonRecordId();
    s.draft = JSON.writeValueAsString(f);
    s.confirmedAt = Instant.now();
    s.state = "CONFIRMED";
    return view(s);
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public Object undo(AuthenticatedPrincipal p, String id) {
    var s = owned(p, id);
    if ("UNDONE".equals(s.state)) return view(s);
    if (!"CONFIRMED".equals(s.state)
        || Instant.now().isAfter(s.confirmedAt.plusSeconds(CoordinatorService.UNDO_MINUTES * 60L)))
      throw conflict();
    records.deleteLesson(s.businessId, s.recordId);
    s.recordId = null;
    s.state = "UNDONE";
    return view(s);
  }
}
