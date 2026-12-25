package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 원장용 학원 전용 코디 관리(/api/admin/** = ROLE_ADMIN, 사업체 권한 확인). 주간 리포트·제안 반영·보호자 서면 동의. */
@RestController
@RequestMapping("/api/admin/easy/student-codi")
public class StudentCodiAdminController {
  private final EasyTutorAccessService access;
  private final StudentCodiReport report;
  private final StudentCodiService codi;

  public StudentCodiAdminController(EasyTutorAccessService access, StudentCodiReport report, StudentCodiService codi) {
    this.access = access;
    this.report = report;
    this.codi = codi;
  }

  @GetMapping("/report")
  public Map<String, Object> report(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestParam(required = false) String week) {
    access.requireAllowedBusiness(p, businessId);
    return report.weekly(businessId, week == null || week.isBlank() ? null : LocalDate.parse(week));
  }

  /** 하루 실증 숫자(이름·글 내용 없음). date는 한국 날짜, 없으면 오늘. */
  @GetMapping("/daily")
  public Map<String, Object> daily(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @RequestParam(required = false) String date) {
    access.requireAllowedBusiness(p, businessId);
    return report.daily(businessId, date == null || date.isBlank() ? null : LocalDate.parse(date));
  }

  @PostMapping("/contributions/{id}")
  public ResponseEntity<Void> decide(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long id, @RequestBody StudentCodiReport.Decision d) {
    access.requireAllowedBusiness(p, businessId);
    report.decide(businessId, id, d);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/consents")
  public List<Map<String, Object>> consents(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId) {
    access.requireAllowedBusiness(p, businessId);
    return report.consents(businessId);
  }

  @PostMapping("/consents/{studentId}")
  public ResponseEntity<Void> paperConsent(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId) {
    access.requireAllowedBusiness(p, businessId);
    codi.academyConsent(businessId, studentId);
    return ResponseEntity.noContent().build();
  }

  public record FeatureSwitch(String feature, Boolean on) {}

  /** 학생별 기능 켜기·끄기(기능 이름은 GET /features 목록). */
  @PostMapping("/features/{studentId}")
  public ResponseEntity<Void> feature(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long studentId, @RequestBody FeatureSwitch f) {
    access.requireAllowedBusiness(p, businessId);
    if (f == null || f.on() == null) throw new IllegalArgumentException("켜기·끄기 값을 보내 주세요.");
    codi.setFeature(businessId, studentId, f.feature(), f.on());
    return ResponseEntity.noContent().build();
  }

  /** 켜고 끌 수 있는 기능 목록(키 → 이름). */
  @GetMapping("/features")
  public Map<String, String> features() {
    return StudentCodiFeatures.SWITCHES;
  }
}
