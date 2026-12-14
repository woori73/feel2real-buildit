package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class CoordStudentIdentity {
  public record Candidate(Long studentId, String displayName, Integer grade, List<String> classes, String studentRef) {}
  public static final class AmbiguousStudent extends ResponseStatusException {
    private final List<Candidate> candidates;
    AmbiguousStudent(List<Candidate> candidates) {
      super(HttpStatus.CONFLICT, "동명이인입니다. 후보의 학년·반을 보여 주고 사용자에게 대상 학생을 다시 선택해 달라고 하세요.");
      this.candidates = List.copyOf(candidates);
    }
    public Map<String,Object> details() {
      return Map.of("status", 409, "code", "AMBIGUOUS_STUDENT", "message", getReason(), "candidates", candidates);
    }
  }

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final CoordIdentityRepository repo;
  private final SecretKeySpec key;

  CoordStudentIdentity(CoordIdentityRepository repo, @Value("${app.jwt.secret}") String secret) {
    this.repo = repo;
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  Map<Long,List<String>> classes(Long businessId, Collection<Long> ids) {
    return classes(businessId, ids, currentTutor());
  }

  Map<Long,List<String>> classes(Long businessId, Collection<Long> ids, boolean linkedOnly) {
    if (ids.isEmpty()) return Map.of();
    Map<Long,List<String>> result = new HashMap<>();
    for (var row : linkedOnly ? repo.rows(businessId, ids, false) : repo.rows(businessId, ids)) {
      var names = result.computeIfAbsent(row.getStudentId(), ignored -> new ArrayList<>());
      if (row.getClassName() != null) names.add(row.getClassName());
    }
    result.values().forEach(names -> names.sort(Comparator.naturalOrder()));
    return result;
  }

  Candidate candidate(Long bid, Long id, String name, Integer grade, List<String> classes) {
    Map<String,Object> fields = new LinkedHashMap<>();
    fields.put("purpose", "coord-student-v1");
    fields.put("business", bid);
    fields.put("student", id);
    fields.put("name", name);
    fields.put("grade", grade);
    fields.put("classes", classes);
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      String ref = Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(JSON.writeValueAsBytes(fields)));
      return new Candidate(id, CoordinatorService.maskName(name), grade, List.copyOf(classes), ref);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학생 선택을 확인할 수 없습니다.", e);
    }
  }

  public Candidate describe(Long bid, Long id) {
    return describe(bid, repo.findById(id).orElseThrow(CoordStudentIdentity::missing));
  }

  public Candidate requireLinkedStudent(Long bid, Long studentId) {
    EasyStudent student = repo.findById(studentId).orElseThrow(CoordStudentIdentity::missing);
    var memberships = classes(bid, List.of(studentId), true);
    if (!memberships.containsKey(studentId)) throw missing();
    return candidate(bid, student, memberships.get(studentId));
  }

  /**
   * 학생 원부(이름·학교·학년·상태·메모·기본 수강료)를 원장이 바꾸기 전 학원 간 분리 확인(2026-12-14). 학생 원부는 학원 사이에 공유되므로,
   * 이 학생의 기록이 원장 학원 사업체(allowedBusinessIds) 밖에 하나라도 있으면 다른 학원 화면이 바뀌지 않게 거절한다.
   */
  public void requireOwnedOnly(Long studentId, Collection<Long> allowedBusinessIds) {
    var linked = repo.linkedBusinessIds(studentId);
    if (linked.isEmpty() || !allowedBusinessIds.containsAll(linked))
      throw new org.springframework.security.access.AccessDeniedException(
          "다른 학원에도 기록이 있는 학생이라 학생 정보는 바꿀 수 없습니다. 이 학원의 반·수업 요일·학생부는 그대로 관리할 수 있습니다.");
  }

  Candidate requireCurrentSelection(Long bid, Long studentId, String ref, boolean linkedOnly) {
    EasyStudent student = repo.findById(studentId).orElseThrow(CoordStudentIdentity::missing);
    var memberships = classes(bid, List.of(studentId), linkedOnly);
    if (!memberships.containsKey(studentId)) throw missing();
    Candidate current = candidate(bid, student, memberships.get(studentId));
    if (ref == null || !MessageDigest.isEqual(current.studentRef().getBytes(StandardCharsets.UTF_8),
        ref.getBytes(StandardCharsets.UTF_8))) throw missing();
    return current;
  }

  public Candidate describe(Long bid, EasyStudent student) {
    var classes = classes(bid, List.of(student.getStudentId()));
    if (!classes.containsKey(student.getStudentId())) throw missing();
    return candidate(bid, student, classes.get(student.getStudentId()));
  }

  Candidate require(Long bid, EasyStudent student, JsonNode args) {
    JsonNode grade = args.path("studentGrade");
    Integer gradeValue = grade.isIntegralNumber() && grade.canConvertToInt() ? grade.intValue() : null;
    return require(bid, student.getStudentId(), student.getName(), args.path("studentRef").asString(null),
        gradeValue, args.path("studentClass").asString(null));
  }

  Candidate require(Long bid, Long target, String name, String ref, Integer grade, String className) {
    return require(bid, target, name, ref, grade, className, currentTutor());
  }

  Candidate require(Long bid, Long target, String name, String ref, Integer grade, String className, boolean linkedOnly) {
    return requireAmong(bid, target, ref, grade, className, linkedOnly, repo.findByNameOrderByStudentIdAsc(name));
  }

  Candidate requireAttendance(Long bid, Long target, String name, String ref, Integer grade, String className,
      boolean linkedOnly) {
    var enrolled = repo.findByNameOrderByStudentIdAsc(name).stream()
        .filter(student -> student.getStatus() == EasyStudentStatus.ENROLLED).toList();
    return requireAmong(bid, target, ref, grade, className, linkedOnly || currentTutor(), enrolled);
  }

  private Candidate requireAmong(Long bid, Long target, String ref, Integer grade, String className, boolean linkedOnly,
      List<EasyStudent> peers) {
    var classes = classes(bid, peers.stream().map(EasyStudent::getStudentId).toList(), linkedOnly);
    var candidates = peers.stream().filter(s -> classes.containsKey(s.getStudentId()))
        .map(s -> candidate(bid, s, classes.get(s.getStudentId()))).toList();
    var chosen = candidates.stream().filter(s -> s.studentId().equals(target)).findFirst()
        .orElseThrow(CoordStudentIdentity::missing);
    if (candidates.size() == 1) return chosen;
    if (ref != null && !MessageDigest.isEqual(chosen.studentRef().getBytes(StandardCharsets.UTF_8),
        ref.getBytes(StandardCharsets.UTF_8))) throw new AmbiguousStudent(candidates);
    if (grade != null || className != null || ref == null) {
      if (grade == null || className == null || !grade.equals(chosen.grade()) || !chosen.classes().contains(className)
          || candidates.stream().filter(c -> grade.equals(c.grade()) && c.classes().contains(className)).count() != 1) {
        throw new AmbiguousStudent(candidates);
      }
    }
    return chosen;
  }

  private Candidate candidate(Long bid, EasyStudent s, List<String> classes) {
    return candidate(bid, s.getStudentId(), s.getName(), s.getGrade() == null ? null : s.getGrade().intValue(), classes);
  }

  private static boolean currentTutor() {
    var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
    return auth != null && auth.getPrincipal() instanceof
        f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal p
        && "TUTOR".equals(p.role());
  }

  private static IllegalArgumentException missing() {
    return new IllegalArgumentException("이 사업체에서 대상 학생을 찾을 수 없습니다.");
  }
}
