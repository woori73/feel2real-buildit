package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStaff;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.QrSvg;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

/** 학생 초대·받기·끊기와 학원 이름 등록(원장 지시 2026-12-26). */
@Controller
@RequiredArgsConstructor
public class AcademyStudentController {
  private static final String CODE = "{code:[A-Za-z0-9_-]{16}}";

  private final AcademyStudents students;
  private final AcademyStaff staff;
  private final AcademyService academies;
  private final MemberStudents members;
  private final McpOAuth oauth;
  private final JwtTokenProvider tokens;
  private final JwtProperties properties;

  public record Link(String url, String qrSvg) {}
  public record Name(String name) {}

  // ---------------------------------------------------------------- 원장

  @GetMapping("/teacher/students")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    headers(response);
    return owner(p) ? "student/teacher_students" : "redirect:/teacher";
  }

  @GetMapping("/teacher/academy")
  public String academyPage(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response, Model model) {
    headers(response);
    if (!owner(p) || !"TUTOR".equals(p.role())) return "redirect:/teacher";
    model.addAttribute("name", academies.ownName(p.userId()));
    return "student/teacher_academy";
  }

  @PutMapping("/api/tutor/easy/academy-name")
  @ResponseBody
  public Map<String, Object> name(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Name form) {
    if (!owner(p) || !"TUTOR".equals(p.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장 계정으로 로그인해 주세요.");
    academies.nameOwn(p.userId(), form.name());
    return Map.of("name", academies.ownName(p.userId()));
  }

  @PostMapping("/api/tutor/easy/student-links/invite")
  @ResponseBody
  public Link invite(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, HttpServletResponse response) {
    headers(response);
    String url = oauth.base() + students.path(p, businessId);
    return new Link(url, QrSvg.of(url));
  }

  @GetMapping("/api/tutor/easy/student-links")
  @ResponseBody
  public List<AcademyStudents.Row> list(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, HttpServletResponse response) {
    headers(response);
    return students.list(p, businessId);
  }

  @PostMapping("/api/tutor/easy/student-links/{linkId}")
  @ResponseBody
  public List<AcademyStudents.Row> accept(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @PathVariable Long linkId, HttpServletResponse response) {
    students.accept(p, businessId, linkId);
    return list(p, businessId, response);
  }

  @DeleteMapping("/api/tutor/easy/student-links/{linkId}")
  @ResponseBody
  public List<AcademyStudents.Row> end(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @PathVariable Long linkId, HttpServletResponse response) {
    students.end(p, businessId, linkId);
    return list(p, businessId, response);
  }

  // ---------------------------------------------------------------- 학생

  @GetMapping("/j/" + CODE)
  public String open(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String code, HttpServletResponse response, Model model) {
    headers(response);
    return offer(p, code, model);
  }

  /** 다른 사이트가 대신 누르지 못하게 하는 일은 로그인 쿠키(SameSite=Lax)가 맡는다. */
  @PostMapping("/j/" + CODE)
  public String request(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String code, @RequestParam String school,
      @RequestParam int grade, @RequestParam(defaultValue = "false") boolean ok, HttpServletResponse response, Model model) {
    headers(response);
    if (member(p) == null) return "redirect:/j/" + code;
    try {
      if (!ok) throw new IllegalArgumentException("만 14세 이상이거나 보호자가 동의했는지 확인해 줘.");
      StudentAppController.startSession(students.request(code, p.userId(), school, grade), tokens, properties, response);
      return "redirect:/j/" + code;
    } catch (ResponseStatusException e) {
      model.addAttribute("problem", e.getReason());
    } catch (IllegalArgumentException e) {
      model.addAttribute("problem", e.getMessage());
    }
    return offer(p, code, model);
  }

  private String offer(AuthenticatedPrincipal p, String code, Model model) {
    Long user = member(p);
    var offer = students.offer(code, user);
    model.addAttribute("code", code);
    model.addAttribute("offer", offer);
    model.addAttribute("signedIn", user != null);
    model.addAttribute("teacher", p != null && List.of("TUTOR", "ADMIN").contains(p.role()));
    return "student/join";
  }

  /** 원장이 받은 뒤 앱을 열면 학원 자리로 옮겨 탄다. */
  @PostMapping("/api/naesintest/app/codi/academy")
  @ResponseBody
  public Map<String, Object> move(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    StudentAppController.startSession(members.start(members.require(p), null, 0), tokens, properties, response);
    return Map.of("ok", true);
  }

  /** 학생이 학원 연결을 끊는다. */
  @DeleteMapping("/api/naesintest/app/codi/academy")
  @ResponseBody
  public Map<String, Object> leave(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    StudentAppController.startSession(students.leave(members.require(p)), tokens, properties, response);
    return Map.of("ok", true);
  }

  private boolean owner(AuthenticatedPrincipal p) {
    return p != null && ("ADMIN".equals(p.role()) || "TUTOR".equals(p.role())) && staff.menu(p).owner();
  }

  private static Long member(AuthenticatedPrincipal p) {
    return p == null || p.userId() == null || p.userId() <= 0 || !"STUDENT".equals(p.role()) ? null : p.userId();
  }

  private static void headers(HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow");
    response.setHeader("Referrer-Policy", "no-referrer");
  }
}
