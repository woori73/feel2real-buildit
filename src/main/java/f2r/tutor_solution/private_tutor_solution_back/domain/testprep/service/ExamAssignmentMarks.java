package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamAssignmentMarks {
  private final ExamAssignments assignments;
  private final ExamVersions versions;
  private final TpAttemptRepository attempts;
  private final JdbcTemplate jdbc;

  public record Cell(Long questionId, int number, int maxPoints, boolean objective, Integer points) {}
  public record Column(Long attemptId, String name, String status, Integer score, List<Cell> cells) {}
  public record Grid(List<Column> columns) {}
  public record Change(Long questionId, Integer previousPoints, Integer newPoints, Long changedBy,
      LocalDateTime changedAt, String reason) {}
  public record Edit(Long questionId, Integer points, String bulk, String reason) {}
  private record Answer(Boolean correct, boolean overridden, Integer points) {}

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Grid grid(AuthenticatedPrincipal p, Long businessId, Long assignmentId, Long attemptId) {
    var row = assignments.owned(p, businessId, assignmentId);
    var report = assignments.status(p, businessId, assignmentId);
    var version = versions.get(row.getVersionId());
    var answers = answers(assignmentId);
    var submitted = report.students().stream().filter(s -> !s.hidden() && s.attemptId() != null
        && List.of("SUBMITTED", "GRADED").contains(s.status()))
        .filter(s -> attemptId == null || attemptId.equals(s.attemptId())).toList();
    if (attemptId != null && submitted.isEmpty()) throw missingAttempt();
    return new Grid(submitted.stream().map(student -> new Column(student.attemptId(), student.name(), student.status(), student.score(),
        cells(version, answers.getOrDefault(student.attemptId(), Map.of()), false))).toList());
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public void mark(AuthenticatedPrincipal p, Long businessId, Long assignmentId, Long attemptId, Edit edit) {
    var row = assignments.owned(p, businessId, assignmentId);
    var attempt = attempts.findForUpdate(attemptId).filter(a -> assignmentId.equals(a.getAssignmentId())
        && row.getVersionId().equals(a.getExamVersionId()) && "SUBMITTED".equals(a.getStatus())).orElseThrow(ExamAssignmentMarks::missingAttempt);
    if (edit.reason() == null || edit.reason().isBlank() || edit.reason().strip().length() > 500) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "채점 변경 이유(1~500자)가 필요합니다.");
    }
    var version = versions.get(row.getVersionId());
    var saved = answers(assignmentId).getOrDefault(attemptId, Map.of());
    var current = cells(version, saved, false);
    var original = cells(version, saved, true);
    if (edit.bulk() != null && !List.of("ALL_CORRECT", "ALL_WRONG", "RESET").contains(edit.bulk())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "채점 변경 유형을 확인해 주세요.");
    }
    if (edit.bulk() == null && current.stream().noneMatch(cell -> cell.questionId().equals(edit.questionId()))) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "배정 문항을 찾을 수 없습니다.");
    }
    var changes = new ArrayList<Object[]>();
    int total = 0;
    boolean complete = true;
    var now = LocalDateTime.now(ExamVersions.KST);
    for (int i = 0; i < current.size(); i++) {
      var cell = current.get(i);
      Integer next = cell.points();
      if (edit.bulk() != null) {
        next = switch (edit.bulk()) {
          case "ALL_CORRECT" -> cell.maxPoints();
          case "ALL_WRONG" -> 0;
          default -> original.get(i).points();
        };
      } else if (cell.questionId().equals(edit.questionId())) {
        next = edit.points();
        if (next == null || next < 0 || next > cell.maxPoints() || cell.objective() && next != 0 && next != cell.maxPoints()) {
          throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "문항 배점 범위와 객관식 O/X 값을 확인해 주세요.");
        }
      }
      if (!Objects.equals(next, cell.points())) {
        changes.add(new Object[]{attemptId, cell.questionId(), cell.points(), next, p.userId(), now, edit.reason().strip()});
      }
      complete &= next != null;
      total += next == null ? 0 : next;
    }
    if (changes.isEmpty() && !"RESET".equals(edit.bulk())) return;
    jdbc.batchUpdate("""
        insert into tp_attempt_question_marks(attempt_id,question_id,previous_points,new_points,changed_by,changed_at,reason)
        values (?,?,?,?,?,?,?)
        """, changes);
    Integer oldScore = attempt.getTeacherScore();
    Integer newScore = complete ? total : null;
    if ("RESET".equals(edit.bulk())) newScore = null;
    int prior = oldScore == null ? current.stream().map(Cell::points).filter(Objects::nonNull)
        .mapToInt(Integer::intValue).sum() : oldScore;
    int currentTotal = newScore == null ? total : newScore;
    if (!Objects.equals(oldScore, newScore)) {
      jdbc.update("""
          insert into tp_attempt_score_changes(attempt_id,previous_score,new_score,changed_by,changed_at,reason)
          values (?,?,?,?,?,?)
          """, attemptId, prior, currentTotal, p.userId(), now, edit.reason().strip());
    }
    attempt.setTeacherScore(newScore);
  }

  public List<Change> history(AuthenticatedPrincipal p, Long businessId, Long assignmentId, Long attemptId) {
    assignments.owned(p, businessId, assignmentId);
    attempts.findById(attemptId).filter(a -> assignmentId.equals(a.getAssignmentId())).orElseThrow(ExamAssignmentMarks::missingAttempt);
    return jdbc.query("""
        select question_id,previous_points,new_points,changed_by,changed_at,reason from tp_attempt_question_marks
        where attempt_id=? order by mark_id
        """, (rs, i) -> new Change(rs.getLong(1), rs.getObject(2, Integer.class), rs.getObject(3, Integer.class),
            rs.getLong(4), rs.getObject(5, LocalDateTime.class), rs.getString(6)), attemptId);
  }

  private Map<Long, Map<Long, Answer>> answers(Long assignmentId) {
    Map<Long, Map<Long, Answer>> result = new LinkedHashMap<>();
    jdbc.query("""
        with answer_rows as (
          select t.attempt_id,a.question_id,a.is_correct from tp_attempts t
          join tp_attempt_answers a on a.attempt_id=t.attempt_id
          where t.assignment_id=?
        ), mark_rows as (
          select m.*, row_number() over (partition by m.attempt_id,m.question_id order by m.mark_id desc) as rn
          from tp_attempt_question_marks m join tp_attempts t on t.attempt_id=m.attempt_id where t.assignment_id=?
        ), ids as (
          select attempt_id,question_id from answer_rows union select attempt_id,question_id from mark_rows
        )
        select i.attempt_id,i.question_id,a.is_correct,m.mark_id,m.new_points from ids i
        left join answer_rows a on a.attempt_id=i.attempt_id and a.question_id=i.question_id
        left join mark_rows m on m.attempt_id=i.attempt_id and m.question_id=i.question_id and m.rn=1
        """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> result.computeIfAbsent(rs.getLong(1), ignored -> new LinkedHashMap<>())
        .put(rs.getLong(2), new Answer(rs.getObject(3, Boolean.class), rs.getObject(4, Long.class) != null,
            rs.getObject(5, Integer.class))), assignmentId, assignmentId);
    return result;
  }

  private static List<Cell> cells(ExamVersions.Version version, Map<Long, Answer> answers, boolean ignoreOverride) {
    return version.snapshot().questions().stream().map(q -> {
      var a = answers.get(q.id());
      int max = q.points() == null ? 0 : q.points();
      boolean objective = Boolean.TRUE.equals(q.autoScore());
      Integer points = objective ? (a != null && Boolean.TRUE.equals(a.correct()) ? max : 0) : null;
      if (a != null && a.overridden() && !ignoreOverride) points = a.points();
      return new Cell(q.id(), q.order(), max, objective, points);
    }).toList();
  }

  private static ResponseStatusException missingAttempt() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "제출한 응시를 찾을 수 없습니다.");
  }
}
