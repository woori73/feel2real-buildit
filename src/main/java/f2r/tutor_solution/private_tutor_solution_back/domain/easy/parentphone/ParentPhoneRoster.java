package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionNameMasker;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.util.*;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParentPhoneRoster {
  private final EasyTutorAccessService access;
  private final ParentPhoneStore phones;
  private final EasyStudentRepository students;
  private final JdbcTemplate db;
  private static final Pattern INPUT = Pattern.compile("^(.+?)\\s+([0-9(][0-9 ()-]*)$");

  public record Student(
      long studentId, String maskedName, int grade, String last4, boolean legacy) {}

  public record Preview(int line, Long studentId, String maskedName, String last4) {
    public boolean ok() {
      return studentId != null;
    }
  }

  record Entry(String name, Student student) {}

  private List<Entry> roster(AuthenticatedPrincipal principal, long business) {
    access.requireAllowedBusiness(principal, business);
    phones.requireAvailable();
    return db.query(
        """
        WITH wanted AS (SELECT student_id FROM easy_students WHERE status='ENROLLED'),
        """
            + CoordIdentityRepository.BUSINESS_LINKS
            + """
SELECT s.student_id,s.name,s.grade,s.parent_phone_last4,s.parent_phone_source
FROM wanted w JOIN easy_students s ON w.student_id=s.student_id
JOIN (SELECT student_id FROM links GROUP BY student_id HAVING MIN(business_id)=? AND MAX(business_id)=?) b
ON b.student_id=s.student_id ORDER BY s.name,s.student_id
""",
        (rs, i) ->
            new Entry(
                rs.getString(2),
                new Student(
                    rs.getLong(1),
                    TuitionNameMasker.mask(rs.getString(2)),
                    rs.getInt(3),
                    rs.getString(4),
                    "LEGACY".equals(rs.getString(5)))),
        business,
        business);
  }

  public List<Student> list(AuthenticatedPrincipal principal, long business) {
    return roster(principal, business).stream().map(Entry::student).toList();
  }

  @Transactional
  public void change(
      AuthenticatedPrincipal principal, long business, long id, String action, String phone) {
    var permitted = list(principal, business).stream().anyMatch(s -> s.studentId() == id);
    if (!permitted) throw new AccessDeniedException("이 학원의 재원생만 관리할 수 있습니다.");
    EasyStudent student = locked(id);
    switch (action) {
      case "SAVE" -> phones.save(student, phone, false);
      case "DELETE" -> phones.erase(student);
      case "CONFIRM" -> phones.confirmLegacy(student);
      default -> throw new IllegalArgumentException("저장 작업을 확인해 주세요.");
    }
  }

  private EasyStudent locked(long id) {
    return students
        .findLockedByStudentId(id)
        .filter(s -> s.getStatus() == EasyStudentStatus.ENROLLED)
        .orElseThrow(() -> new AccessDeniedException("재원생을 확인해 주세요."));
  }

  private String[] lines(String input) {
    if (input == null || input.isBlank() || input.length() > 300 * 100)
      throw new IllegalArgumentException("붙여넣을 명단을 확인해 주세요.");
    String[] lines = input.strip().split("\\R", -1);
    if (lines.length > 300) throw new IllegalArgumentException("한 번에 300줄까지 등록할 수 있습니다.");
    return lines;
  }

  public List<Preview> preview(AuthenticatedPrincipal principal, long business, String input) {
    return classify(roster(principal, business), lines(input));
  }

  static List<Preview> classify(List<Entry> entries, String[] lines) {
    Map<String, List<Student>> byName = new HashMap<>();
    for (var e : entries)
      byName.computeIfAbsent(e.name(), ignored -> new ArrayList<>()).add(e.student());
    List<Preview> result = new ArrayList<>();
    Set<Long> seen = new HashSet<>(), repeated = new HashSet<>();
    for (int i = 0; i < lines.length; i++) {
      Preview row = new Preview(i + 1, null, null, null);
      var match = INPUT.matcher(lines[i].strip());
      if (match.matches()) {
        var candidates = byName.getOrDefault(match.group(1), List.of());
        if (candidates.size() == 1) {
          var student = candidates.getFirst();
          if (!seen.add(student.studentId())) repeated.add(student.studentId());
          try {
            String phone = ParentPhoneCipher.normalize(match.group(2));
            row =
                new Preview(
                    i + 1,
                    student.studentId(),
                    student.maskedName(),
                    phone.substring(phone.length() - 4));
          } catch (IllegalArgumentException ignored) {
            /* The preview reports only the line number. */
          }
        }
      }
      result.add(row);
    }
    return result.stream()
        .map(
            r ->
                r.ok() && repeated.contains(r.studentId())
                    ? new Preview(r.line(), null, null, null)
                    : r)
        .toList();
  }

  @Transactional
  public int save(
      AuthenticatedPrincipal principal, long business, String input, List<Long> expectedIds) {
    var entries = roster(principal, business);
    var lines = lines(input);
    var rows = classify(entries, lines);
    if (!rows.stream().map(Preview::studentId).toList().equals(expectedIds))
      throw new IllegalArgumentException("명단이 바뀌었습니다. 미리보기를 다시 확인해 주세요.");
    var valid =
        rows.stream().filter(Preview::ok).sorted(Comparator.comparing(Preview::studentId)).toList();
    for (var row : valid) {
      var match = INPUT.matcher(lines[row.line() - 1].strip());
      if (match.matches()) phones.save(locked(row.studentId()), match.group(2), false);
    }
    return valid.size();
  }
}
