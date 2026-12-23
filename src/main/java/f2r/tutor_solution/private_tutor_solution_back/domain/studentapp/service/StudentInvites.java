package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteBatch;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteLink.Status;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentInviteBatchRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentInviteLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentInvites {
  private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
  private static final int MAX_TARGETS = 500;
  private final StudentInviteBatchRepository batches;
  private final StudentInviteLinkRepository links;
  private final StudentInviteCipher cipher;
  private final StudentAppCodeService codes;
  private final EasyTutorAccessService access;
  private final EasyStudentRepository students;
  private final CoordIdentityRepository identity;
  private final JdbcTemplate jdbc;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  @Autowired
  public StudentInvites(StudentInviteBatchRepository batches, StudentInviteLinkRepository links,
      StudentInviteCipher cipher, StudentAppCodeService codes, EasyTutorAccessService access,
      EasyStudentRepository students, CoordIdentityRepository identity, JdbcTemplate jdbc) {
    this(batches, links, cipher, codes, access, students, identity, jdbc, Clock.systemUTC());
  }

  StudentInvites(StudentInviteBatchRepository batches, StudentInviteLinkRepository links,
      StudentInviteCipher cipher, StudentAppCodeService codes, EasyTutorAccessService access,
      EasyStudentRepository students, CoordIdentityRepository identity, JdbcTemplate jdbc, Clock clock) {
    this.batches = batches;
    this.links = links;
    this.cipher = cipher;
    this.codes = codes;
    this.access = access;
    this.students = students;
    this.identity = identity;
    this.jdbc = jdbc;
    this.clock = clock;
  }

  /** 카드와 학생 링크를 함께 쓰는 기간(원장 지시 2026-12-23: 한 달 동안 여러 번). */
  static final int LINK_DAYS = 30;

  public enum Mode { MISSING_ONLY, REISSUE }
  public record Counts(int targets, int toCreate, int skippedActive) {}
  public record Draft(Long businessId, Long classId, List<Long> studentIds, Mode mode, Counts counts) {}
  public record Receipt(String inviteCardPath, int created, int skippedActive, String expiresAt) {}
  public record Card(String businessName, String examTitle, LocalDateTime closesAt, boolean assignment,
      boolean expired, List<CardRow> students) {}
  public record CardRow(String maskedName, String status, String invitePath) {}

  @Transactional(readOnly = true)
  public Draft prepare(AuthenticatedPrincipal principal, Long businessId, Long classId, List<Long> studentIds, Mode mode) {
    access.requireAllowedBusiness(principal, businessId);
    var ids = targets(businessId, classId, studentIds);
    return new Draft(businessId, classId, ids, mode, estimate(businessId, ids, mode));
  }

  @Transactional(readOnly = true)
  public Counts estimate(Long businessId, List<Long> ids, Mode mode) {
    int skipped = mode == Mode.REISSUE ? 0 : (int) ids.stream()
        .filter(id -> used(codes.activeCode(businessId, id))).count();
    return new Counts(ids.size(), ids.size() - skipped, skipped);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Receipt confirm(AuthenticatedPrincipal principal, Draft draft) {
    access.requireAllowedBusiness(principal, draft.businessId());
    var current = targets(draft.businessId(), draft.classId(), draft.classId() == null ? draft.studentIds() : List.of());
    if (!current.equals(draft.studentIds())) throw new IllegalArgumentException("대상이 바뀌었습니다. 초안을 다시 만들어 주세요.");
    return create(principal, draft.businessId(), current, draft.mode(), null);
  }

  /** The caller holds the assignment confirm transaction and passes the just-created verified roster. */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Receipt forAssignment(AuthenticatedPrincipal principal, Long businessId, ExamAssignments.Status assignment) {
    access.requireAllowedBusiness(principal, businessId);
    var ids = assignment.students().stream().map(ExamAssignments.StudentStatus::studentId).sorted().toList();
    return create(principal, businessId, ids, Mode.MISSING_ONLY, assignment);
  }

  /** TestPrep 세트 배정 확정과 같은 트랜잭션에서, 방금 확인한 대상에게 학생 링크를 만든다(카드 제목은 세트 이름, 마감 없음). */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Receipt forStudents(AuthenticatedPrincipal principal, Long businessId, List<Long> studentIds, String examTitle) {
    access.requireAllowedBusiness(principal, businessId);
    return create(principal, businessId, studentIds.stream().sorted().toList(), Mode.MISSING_ONLY, null, examTitle);
  }

  private Receipt create(AuthenticatedPrincipal principal, Long businessId, List<Long> ids, Mode mode,
      ExamAssignments.Status assignment) {
    return create(principal, businessId, ids, mode, assignment, assignment == null ? null : assignment.examTitle());
  }

  private Receipt create(AuthenticatedPrincipal principal, Long businessId, List<Long> ids, Mode mode,
      ExamAssignments.Status assignment, String examTitle) {
    String batchId = UUID.randomUUID().toString();
    LocalDateTime now = LocalDateTime.now(clock);
    LocalDateTime expiresAt = now.plusDays(LINK_DAYS);
    batches.saveAndFlush(new StudentInviteBatch(batchId, businessId, assignment == null ? null : assignment.assignmentId(),
        examTitle, assignment == null ? null : assignment.closesAt(),
        expiresAt, expiresAt));
    List<StudentInviteLink> issued = new ArrayList<>();
    int skipped = 0;
    for (Long id : ids) {
      var student = codes.lockEnrolled(id);
      String masked = CoordinatorService.maskName(student.getName());
      var active = codes.activeCode(businessId, id);
      if (mode == Mode.MISSING_ONLY && used(active)) {
        issued.add(new StudentInviteLink(batchId, id, masked, Status.ACTIVE, null, null, null));
        skipped++;
        continue;
      }
      if (active.isEmpty()) {
        codes.issue(businessId, id, principal.userId());
        active = codes.activeCode(businessId, id);
      }
      // A new invite replaces the prior links for this academy and student.
      links.expirePrevious(businessId, id, Status.EXPIRED);
      String token = newToken();
      issued.add(new StudentInviteLink(batchId, id, masked, mode == Mode.REISSUE ? Status.REISSUED : Status.NEW,
          active.orElseThrow().getCodeId(), StudentAppCodeService.hash(token), cipher.encrypt(token, batchId, id)));
    }
    // Flush before the caller completes its approval job, in the same transaction as the exam roster.
    links.saveAllAndFlush(issued);
    return new Receipt("/dashboard/student-invites/" + batchId, issued.size() - skipped, skipped,
        expiresAt.atOffset(ZoneOffset.UTC).toString());
  }

  /** 링크로 입장한다. 한 달 동안 같은 링크로 여러 번 들어올 수 있고, 링크를 다시 만들면 이전 링크는 바로 막힌다. */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Optional<StudentAppCode> redeem(String code) {
    if (code == null || !TOKEN.matcher(code).matches()) return Optional.empty();
    String hash = StudentAppCodeService.hash(code);
    var link = links.findByTokenHash(hash).orElse(null);
    if (link == null) return Optional.empty();

    // Keep the student → link lock order used by issuance. The conditional update rejects replaced or expired links.
    Long studentId = link.getStudentId();
    if (students.findLockedByStudentId(studentId).filter(s -> s.getStatus() == EasyStudentStatus.ENROLLED).isEmpty()) {
      return Optional.empty();
    }
    var active = codes.activeSession(link.getCodeId(), studentId);
    if (active.isEmpty() || links.markEntered(hash, Status.USED, LocalDateTime.now(clock)) == 0) return Optional.empty();
    codes.markFirstUse(link.getCodeId(), studentId);
    return active;
  }

  /** 이 브라우저에 살아 있는 학생 로그인이 있는가(지난 링크를 다시 눌러도 바로 앱으로 보내려고). */
  @Transactional(readOnly = true)
  public boolean signedIn(AuthenticatedPrincipal principal) {
    return StudentAppPrincipals.is(principal) && codes.activeSession(StudentAppPrincipals.codeId(principal),
        StudentAppPrincipals.studentId(principal)).isPresent();
  }

  @Transactional
  public Card card(AuthenticatedPrincipal principal, String batchId, boolean notStarted) {
    var batch = batches.findById(batchId).orElseThrow(StudentInvites::notFound);
    String businessName;
    try {
      businessName = access.requireAllowedBusiness(principal, batch.getBusinessId()).getName();
    } catch (AccessDeniedException e) {
      throw notFound();
    }
    boolean expired = !batch.getExpiresAt().isAfter(LocalDateTime.now(clock));
    if (expired) links.clearBatch(batchId);
    Long assignmentId = batch.getAssignmentId();
    Set<Long> visible = assignmentId == null ? Set.of() : Set.copyOf(jdbc.queryForList("""
        select r.student_id from tp_exam_assignment_students r
        where r.assignment_id=? and r.removed_at is null and r.hidden_at is null
          and (? = false or not exists (select 1 from tp_attempts t
              where t.assignment_id=r.assignment_id and t.user_id=-r.student_id))
        """, Long.class, assignmentId, notStarted));
    var rows = links.findByBatchIdOrderByMaskedNameAscStudentIdAsc(batchId).stream()
        .filter(link -> assignmentId == null || visible.contains(link.getStudentId()))
        .map(link -> cardRow(link, expired)).toList();
    return new Card(businessName, batch.getExamTitle(), batch.getClosesAt(), assignmentId != null, expired, rows);
  }

  private CardRow cardRow(StudentInviteLink link, boolean expired) {
    if (link.getStatus() == Status.ACTIVE || (link.getStatus() == Status.USED && link.getEncryptedToken() == null)) {
      return new CardRow(link.getMaskedName(), link.getStatus().name(), null);
    }
    if (!expired && link.getEncryptedToken() != null && codes.activeSession(link.getCodeId(), link.getStudentId()).isPresent()) {
      try {
        String token = cipher.decrypt(link.getEncryptedToken(), link.getBatchId(), link.getStudentId());
        return new CardRow(link.getMaskedName(), link.getStatus().name(), "/s/" + token);
      } catch (IllegalStateException e) {
        // Key rotation or damaged ciphertext affects only this row.
      }
    }
    return new CardRow(link.getMaskedName(), "EXPIRED", null);
  }

  @Scheduled(fixedDelay = 60_000)
  @Transactional
  public void purgeExpired() {
    LocalDateTime now = LocalDateTime.now(clock);
    links.clearExpired(now);
    links.expireLinks(Status.EXPIRED, now);
  }

  private List<Long> targets(Long businessId, Long classId, List<Long> studentIds) {
    var ids = studentIds == null ? List.<Long>of() : studentIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    if (classId != null) {
      if (!ids.isEmpty()) throw new IllegalArgumentException("반과 학생 목록 중 하나를 선택해 주세요.");
      ids = jdbc.queryForList("""
          select distinct m.student_id from easy_class_members m join easy_classes c on c.class_id=m.class_id
          join easy_students s on s.student_id=m.student_id
          where c.class_id=? and c.business_id=? and c.status='ACTIVE' and m.released_on is null and s.status='ENROLLED'
          order by m.student_id
          """, Long.class, classId, businessId);
    }
    if (ids.isEmpty() || ids.size() > MAX_TARGETS) throw new IllegalArgumentException("초대 대상은 1~500명이어야 합니다.");
    if (identity.rows(businessId, ids, false).stream().map(CoordIdentityRepository.Row::getStudentId).distinct().count() != ids.size()
        || students.findAllById(ids).stream().filter(s -> s.getStatus() == EasyStudentStatus.ENROLLED).count() != ids.size()) {
      throw new AccessDeniedException("이 사업체에 연결된 재원생만 초대할 수 있습니다.");
    }
    return ids;
  }

  private static boolean used(Optional<StudentAppCode> code) {
    return code.filter(c -> c.getLastUsedAt() != null).isPresent();
  }

  private String newToken() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "학생 안내 카드를 찾을 수 없습니다.");
  }
}
