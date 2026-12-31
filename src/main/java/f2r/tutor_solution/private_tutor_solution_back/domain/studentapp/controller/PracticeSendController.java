package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentPracticeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** 「코디와 연습」 보내기: 원장·강사가 문제를 미리 보고, 어느 학생의 앱에 보낼지 정한다(원장 지시 2026-12-24). */
@Controller
@RequiredArgsConstructor
public class PracticeSendController {
  private static final String API = "/api/tutor/easy/practice";
  private final EasyTutorAccessService access;
  private final ExamAssignments assignments;
  private final StudentPracticeService practice;

  public record SendRequest(String unit, List<Long> add, List<Long> remove) {}

  @GetMapping("/dashboard/practice")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal p, Model model) {
    model.addAttribute("businesses", access.allowedBusinesses(p));
    return "dashboard_practice";
  }

  @GetMapping(API)
  @ResponseBody
  public Map<String, Object> options(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId) {
    var targets = assignments.options(p, businessId); // 권한 확인과 재원생·반 목록은 시험 배정과 같다
    return Map.of("units", practice.units(businessId), "students", targets.students(), "classes", targets.classes());
  }

  @GetMapping(API + "/topics/{topicId}")
  @ResponseBody
  public List<Map<String, Object>> preview(@PathVariable String topicId) {
    return practice.preview(topicId);
  }

  @PutMapping(API)
  @ResponseBody
  public List<Map<String, Object>> send(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @RequestBody SendRequest r) {
    access.requireAllowedBusiness(p, businessId);
    var add = r.add() == null ? List.<Long>of() : r.add();
    // 이 학원의 재원생이 아니면 여기서 막힌다.
    if (!add.isEmpty()) assignments.appTarget(p, new ExamAssignments.Request(businessId, null, null, "코디와 연습", add, null, null));
    practice.send(businessId, r.unit(), add, r.remove() == null ? List.of() : r.remove(), p.userId());
    return practice.units(businessId);
  }
}
