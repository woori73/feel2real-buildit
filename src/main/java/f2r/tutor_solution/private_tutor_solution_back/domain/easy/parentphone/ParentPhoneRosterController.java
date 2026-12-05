package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequiredArgsConstructor
@RequestMapping("/codi/parent-phones")
public class ParentPhoneRosterController {
  private final ParentPhoneRoster roster;
  private final EasyTutorAccessService access;
  private final ParentPhoneStore phones;

  public record Change(String action, String phone) {
    @Override
    public String toString() {
      return "ParentPhoneChange";
    }
  }

  public record Paste(String lines, List<Long> ids) {
    @Override
    public String toString() {
      return "ParentPhonePaste";
    }
  }

  @GetMapping
  public String page(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(required = false) Long businessId,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    response.setHeader("Cache-Control", "no-store");
    var businesses = access.allowedBusinesses(principal);
    phones.requireAvailable();
    if (businessId == null && !businesses.isEmpty())
      businessId = businesses.getFirst().businessId();
    model.addAttribute("businesses", businesses);
    model.addAttribute("selected", businessId);
    model.addAttribute("rows", businessId == null ? List.of() : roster.list(principal, businessId));
    model.addAttribute("csrf", ParentPhoneCsrf.token(request));
    return "easy/parent_phones";
  }

  @PostMapping(value = "/{id:[0-9]+}", consumes = "application/json")
  @ResponseBody
  public void change(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable long id,
      @RequestParam long businessId,
      @RequestBody Change body,
      HttpServletRequest request) {
    ParentPhoneCsrf.check(request);
    roster.change(principal, businessId, id, Objects.toString(body.action(), ""), body.phone());
  }

  @PostMapping(value = "/preview", consumes = "application/json")
  @ResponseBody
  public List<ParentPhoneRoster.Preview> preview(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam long businessId,
      @RequestBody Paste body,
      HttpServletRequest request,
      HttpServletResponse response) {
    ParentPhoneCsrf.check(request);
    response.setHeader("Cache-Control", "no-store");
    return roster.preview(principal, businessId, body.lines());
  }

  @PostMapping(value = "/save", consumes = "application/json")
  @ResponseBody
  public Map<String, Integer> save(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam long businessId,
      @RequestBody Paste body,
      HttpServletRequest request) {
    ParentPhoneCsrf.check(request);
    return Map.of("saved", roster.save(principal, businessId, body.lines(), body.ids()));
  }
}
