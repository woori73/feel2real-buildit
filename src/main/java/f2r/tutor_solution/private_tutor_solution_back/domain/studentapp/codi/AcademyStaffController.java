package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.QrSvg;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao.SocialLoginTtl;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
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

/** 선생님 초대와 권한: 원장 화면(/teacher/staff)과 API, 선생님이 여는 초대 링크(/t/{code}). */
@Controller
@RequiredArgsConstructor
public class AcademyStaffController {
  static final String CODE = "{code:[A-Za-z0-9_-]{43}}";
  private final AcademyStaff staff;
  private final McpOAuth oauth;
  private final JwtTokenProvider tokens;
  private final CookieUtil cookies;

  public record Name(String name) {}
  public record Rights(boolean attendance, boolean tuition) {}
  public record Link(Long staffId, String name, String url, String qrSvg) {}

  // ---------------------------------------------------------------- 원장

  @GetMapping("/teacher/staff")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    headers(response);
    if (p == null || !("ADMIN".equals(p.role()) || "TUTOR".equals(p.role())) || !staff.menu(p).owner()) return "redirect:/teacher";
    return "student/teacher_staff";
  }

  @GetMapping("/api/tutor/easy/staff")
  @ResponseBody
  public ResponseEntity<List<AcademyStaff.Row>> list(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(staff.list(p, businessId));
  }

  @PostMapping("/api/tutor/easy/staff")
  @ResponseBody
  public Link invite(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @RequestBody Name form, HttpServletResponse response) {
    return link(staff.invite(p, businessId, form.name()), response);
  }

  @PostMapping("/api/tutor/easy/staff/{staffId}/link")
  @ResponseBody
  public Link again(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @PathVariable Long staffId, HttpServletResponse response) {
    return link(staff.again(p, businessId, staffId), response);
  }

  @PutMapping("/api/tutor/easy/staff/{staffId}/rights")
  @ResponseBody
  public ResponseEntity<List<AcademyStaff.Row>> allow(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId,
      @PathVariable Long staffId, @RequestBody Rights rights) {
    staff.allow(p, businessId, staffId, rights.attendance(), rights.tuition());
    return list(p, businessId);
  }

  @DeleteMapping("/api/tutor/easy/staff/{staffId}")
  @ResponseBody
  public ResponseEntity<List<AcademyStaff.Row>> end(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestParam Long businessId, @PathVariable Long staffId) {
    staff.end(p, businessId, staffId);
    return list(p, businessId);
  }

  private Link link(AcademyStaff.Invite invite, HttpServletResponse response) {
    headers(response);
    String url = oauth.base() + invite.path();
    return new Link(invite.staffId(), invite.name(), url, QrSvg.of(url));
  }

  // ---------------------------------------------------------------- 선생님

  @GetMapping("/t/" + CODE)
  public String open(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String code, HttpServletResponse response, Model model) {
    headers(response);
    return offer(p, code, model);
  }

  /** 다른 사이트가 대신 누르지 못하게 하는 일은 로그인 쿠키(SameSite=Lax)가 맡는다. */
  @PostMapping("/t/" + CODE)
  public String accept(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String code, HttpServletResponse response, Model model) {
    headers(response);
    if (person(p) == null) return "redirect:/t/" + code;
    try {
      var user = staff.accept(code, p.userId());
      if (user.isPresent() && !"TUTOR".equals(p.role())) {
        // 학생으로 로그인해 둔 휴대폰도 다시 로그인하지 않고 바로 들어가게 한다.
        cookies.writeAccessToken(response, tokens.issue(p.userId(), p.loginId(), "TUTOR", null, false, SocialLoginTtl.SECONDS), SocialLoginTtl.SECONDS);
      }
      if (user.isPresent()) return "redirect:/teacher";
    } catch (ResponseStatusException e) {
      model.addAttribute("problem", e.getReason());
    }
    return offer(p, code, model);
  }

  private String offer(AuthenticatedPrincipal p, String code, Model model) {
    Long user = person(p);
    var offer = staff.offer(code, user);
    if (offer.state() == AcademyStaff.State.MINE) return "redirect:/teacher";
    model.addAttribute("code", code);
    model.addAttribute("open", offer.state() == AcademyStaff.State.OPEN);
    model.addAttribute("academy", offer.academy());
    model.addAttribute("signedIn", user != null);
    model.addAttribute("student", user != null && "STUDENT".equals(p.role()));
    return "student/teacher_join";
  }

  /** 회원 계정만. 재원생 앱 링크로 들어온 학생(계정 없음)은 로그인하지 않은 것으로 본다. */
  private static Long person(AuthenticatedPrincipal p) {
    return p == null || p.userId() == null || p.userId() <= 0 || !List.of("STUDENT", "TUTOR", "ADMIN").contains(p.role()) ? null : p.userId();
  }

  private static void headers(HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow");
    response.setHeader("Referrer-Policy", "no-referrer");
  }
}
