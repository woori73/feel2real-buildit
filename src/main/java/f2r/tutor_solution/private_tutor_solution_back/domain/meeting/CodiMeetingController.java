package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** 코디 화상 만남 화면·API. 참여자는 개인 링크(t)로 들어오고, 로그인한 사용자는 내 만남 카드 목록을 본다. */
@Controller
@RequiredArgsConstructor
public class CodiMeetingController {
  private final CodiMeetingService meetings;

  public record ConsentBody(String t, Boolean agree) {}

  public record TokenBody(String t) {}

  /** 참여자 화면: 초대 카드 → 동의 카드 → 받아쓰기 → 요약 카드. */
  @GetMapping("/codi/meetings/{id}")
  public String page(@PathVariable String id, @RequestParam("t") String token, Model model) {
    model.addAttribute("meeting", meetings.view(id, token, base()));
    model.addAttribute("token", token);
    return "codi_meeting";
  }

  @GetMapping("/api/codi/meetings/{id}")
  @ResponseBody
  public Map<String, Object> view(@PathVariable String id, @RequestParam("t") String token) {
    return meetings.view(id, token, base());
  }

  @PostMapping("/api/codi/meetings/{id}/consent")
  @ResponseBody
  public Map<String, Object> consent(@PathVariable String id, @RequestBody ConsentBody body) {
    if (body == null || body.agree() == null) throw new IllegalArgumentException("agree(true/false)가 필요합니다.");
    return meetings.consent(id, body.t(), body.agree(), base());
  }

  @PostMapping("/api/codi/meetings/{id}/finish")
  @ResponseBody
  public Map<String, Object> finish(@PathVariable String id, @RequestBody TokenBody body) {
    return meetings.finish(id, body == null ? null : body.t(), base());
  }

  /** 로그인한 사용자의 만남 카드(주최·초대 모두). */
  @GetMapping("/api/codi/meetings")
  @ResponseBody
  public Map<String, List<Map<String, Object>>> mine(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return Map.of("meetings", meetings.mine(p.userId(), base()));
  }

  private static String base() {
    return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
  }
}
