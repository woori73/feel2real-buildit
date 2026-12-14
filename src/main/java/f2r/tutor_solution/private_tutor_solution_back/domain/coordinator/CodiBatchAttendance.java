package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class CodiBatchAttendance {
  public static final String KIND = "ATTENDANCE_BATCH";
  public static final int LIMIT = 30;
  private static final Set<String> TYPES = Set.of("CHECK_IN", "ABSENT", "LATE", "EARLY_LEAVE");
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final CoordJobRepository jobs;
  private final CoordJobEventRepository audit;
  private final CoordStudentIdentity identities;
  private final EasyStudentRepository students;
  private final EasyAttendanceService attendance;
  private final EasyTutorAccessService access;
  private final ParentNoticeService owners;
  @Value("${buildit.unified-assistant.write-enabled:false}") private boolean writeEnabled;

  public record Entry(long studentId, String studentRef, String eventType, String occurredAt) {}
  public record Row(long studentId, String displayName, Integer grade, String eventType, String occurredAt, boolean recorded) {}
  public record Plan(List<Row> rows, List<String> missing) {}
  public record Preview(DashboardAttendanceService.Decision decision, Plan plan) {}
  public record Receipt(String status, List<Long> studentIds) {}
  private record Saved(long studentId, long eventId, boolean cancelled) {}

  private void requireAccess(AuthenticatedPrincipal p, long business) {
    if (!writeEnabled) throw new DashboardAttendanceService.WritesDisabled();
    owners.requireOwner(p);
    if (p.codiAcademyId() == null) throw new AccessDeniedException("학원 연결을 확인해 주세요.");
    access.requireAllowedBusiness(p, business);
  }

  @Transactional
  public Preview preview(AuthenticatedPrincipal p, long business, List<Entry> entries, List<String> missing) {
    requireAccess(p, business);
    if (entries.size() > LIMIT || missing.size() > LIMIT)
      throw new IllegalArgumentException("한 번에 30명까지 출결을 요청해 주세요.");
    LocalDateTime now = LocalDateTime.now(KstTime.ZONE).withSecond(0).withNano(0);
    var rows = new ArrayList<Row>();
    var seen = new HashSet<Long>();
    for (var entry : entries) {
      if (!seen.add(entry.studentId()) || !TYPES.contains(entry.eventType()))
        throw new IllegalArgumentException("학생별 출결 구분을 하나씩 확인해 주세요.");
      var student = entry.studentRef() == null ? identities.requireLinkedStudent(business, entry.studentId())
          : identities.requireCurrentSelection(business, entry.studentId(), entry.studentRef(), true);
      LocalDateTime at;
      try {
        at = entry.occurredAt() == null ? now : LocalDateTime.parse(entry.occurredAt()).withSecond(0).withNano(0);
      } catch (java.time.format.DateTimeParseException e) {
        throw new IllegalArgumentException("출결 시각을 확인해 주세요.");
      }
      boolean recorded = attendance.activeEventOn(business, entry.studentId(), entry.eventType(), at.toLocalDate()).isPresent();
      rows.add(new Row(entry.studentId(), student.displayName(), student.grade(), entry.eventType(), at.toString(), recorded));
    }
    var plan = new Plan(List.copyOf(rows), List.copyOf(missing));
    if (rows.stream().allMatch(Row::recorded)) return new Preview(null, plan);
    String json = JSON.writeValueAsString(plan);
    String id = UUID.randomUUID().toString();
    var job = new CoordJob(id, p.userId(), business, id, KIND, "DASHBOARD", null, json,
        CoordinatorService.sha256(json), now, now.plusMinutes(CoordinatorService.APPROVAL_MINUTES));
    jobs.save(job);
    audit(job, p, null, "출결 묶음 초안 생성");
    return new Preview(new DashboardAttendanceService.Decision(id, job.getPlanHash()), plan);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Receipt decide(AuthenticatedPrincipal p, DashboardAttendanceService.Decision decision,
      boolean undo, List<Long> excluded) {
    return decide(p, decision, undo, excluded, null);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Receipt undoOne(AuthenticatedPrincipal p, DashboardAttendanceService.Decision decision, long studentId) {
    return decide(p, decision, true, List.of(), studentId);
  }

  private Receipt decide(AuthenticatedPrincipal p, DashboardAttendanceService.Decision decision,
      boolean undo, List<Long> excluded, Long undoStudent) {
    var job = jobs.findLockedByJobIdAndUserIdAndKindAndSource(decision.jobId(), p.userId(), KIND, "DASHBOARD")
        .orElseThrow(() -> new AccessDeniedException("본인 초안을 확인해 주세요."));
    requireAccess(p, job.getBusinessId());
    if (!job.getPlanHash().equals(decision.planHash())) throw new IllegalStateException("초안이 바뀌었습니다.");
    var now = LocalDateTime.now(KstTime.ZONE);
    List<Saved> saved;
    if (job.getResultJson() != null) {
      saved = List.of(JSON.readValue(job.getResultJson(), Saved[].class));
      if (undo && CoordJob.COMPLETED.equals(job.getStatus())) {
        if (now.isAfter(job.getUpdatedAt().plusMinutes(CoordinatorService.UNDO_MINUTES)))
          throw new IllegalStateException("10분이 지나 출결부에서 정정해 주세요.");
        if (undoStudent != null && saved.stream().noneMatch(event -> event.studentId() == undoStudent))
          throw new IllegalArgumentException("이번에 기록한 학생만 취소할 수 있습니다.");
        var updated = new ArrayList<Saved>();
        for (var event : saved) {
          if (!event.cancelled() && (undoStudent == null || event.studentId() == undoStudent)) {
            attendance.cancel(job.getBusinessId(), event.eventId());
            updated.add(new Saved(event.studentId(), event.eventId(), true));
          } else updated.add(event);
        }
        if (!updated.equals(saved)) {
          // Partial undo must not extend the deadline measured from the original approval.
          job.complete(JSON.writeValueAsString(updated), job.getUpdatedAt());
          if (updated.stream().allMatch(Saved::cancelled)) job.moveTo(CoordJob.CANCELLED, now);
          audit(job, p, CoordJob.COMPLETED, "출결 취소");
        }
        saved = updated;
      }
    } else {
      if (undo || !CoordJob.REVIEW_REQUIRED.equals(job.getStatus()) || job.isExpired(now))
        throw new IllegalStateException("승인할 초안이 만료되었거나 처리되었습니다.");
      var plan = JSON.readValue(job.getPlanJson(), Plan.class);
      var eligible = plan.rows().stream().filter(r -> !r.recorded()).toList();
      var ids = eligible.stream().map(Row::studentId).toList();
      if (!ids.containsAll(excluded)) throw new IllegalArgumentException("제외할 학생을 다시 확인해 주세요.");
      var selected = eligible.stream().filter(r -> !excluded.contains(r.studentId())).toList();
      if (selected.isEmpty()) throw new IllegalArgumentException("기록할 학생을 한 명 이상 선택해 주세요.");
      var locked = students.lockForAttendanceSplit(selected.stream().map(Row::studentId).sorted().toList());
      if (locked.size() != selected.size() || locked.stream().anyMatch(s -> s.getStatus() != EasyStudentStatus.ENROLLED))
        throw new IllegalStateException("재원 상태가 바뀌어 전체를 기록하지 않았습니다.");
      saved = new ArrayList<>();
      for (var row : selected) {
        identities.requireLinkedStudent(job.getBusinessId(), row.studentId());
        var day = LocalDateTime.parse(row.occurredAt()).toLocalDate();
        if (attendance.alreadyRecordedForApproval(job.getBusinessId(), row.studentId(), row.eventType(), day))
          throw new IllegalStateException("승인 전에 같은 출결이 추가되어 전체를 기록하지 않았습니다. 다시 요청해 주세요.");
        var event = attendance.record(job.getBusinessId(), new EasyAttendanceService.RecordForm(null, row.studentId(),
            row.eventType(), row.occurredAt(), "코디 앱 묶음 출결 승인"));
        saved.add(new Saved(row.studentId(), event.eventId(), false));
      }
      job.complete(JSON.writeValueAsString(saved), now);
      audit(job, p, CoordJob.REVIEW_REQUIRED, "출결 묶음 기록 완료");
    }
    if (CoordJob.COMPLETED.equals(job.getStatus()) && saved.stream().anyMatch(Saved::cancelled))
      return new Receipt("partially_cancelled", saved.stream().filter(s -> !s.cancelled()).map(Saved::studentId).toList());
    return new Receipt(job.getStatus(), saved.stream().map(Saved::studentId).toList());
  }

  private void audit(CoordJob job, AuthenticatedPrincipal p, String previous, String message) {
    audit.save(new CoordJobEvent(job.getJobId(), LocalDateTime.now(KstTime.ZONE), "DASHBOARD", p.loginId(), previous, job.getStatus(), message));
  }
}
