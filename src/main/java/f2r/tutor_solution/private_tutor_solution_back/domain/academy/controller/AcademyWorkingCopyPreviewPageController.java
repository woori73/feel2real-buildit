package f2r.tutor_solution.private_tutor_solution_back.domain.academy.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 작업본 비공개 미리보기 페이지. 공개 홈페이지와 같은 템플릿·렌더러를 쓰되,
 * 데이터는 작업본 미리보기 API에서 읽고 방문 통계는 기록하지 않는다.
 * 본인(TUTOR) 홈페이지만 열리며 검색엔진·캐시에 남지 않게 한다.
 */
@Controller
@RequiredArgsConstructor
public class AcademyWorkingCopyPreviewPageController {

  private final AcademyService academyService;

  @GetMapping("/tutor/academy/preview")
  public String preview(
      @AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal,
      HttpServletResponse response,
      Model model) {
    var academy = academyService.getMine(principal);
    if (academy.isEmpty()) {
      return "redirect:/builder";
    }
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow");
    model.addAttribute("slug", academy.get().slug());
    model.addAttribute("previewMode", "working-copy");
    return "public/academy_public";
  }

  /**
   * 코디 사진 넣기 화면: 코디가 준 링크(academy_homepage_photo)로 원장이 사진을 골라 작업본에 넣는다. 공개 홈페이지는 게시 전까지 그대로.
   * 모르는 자리면 원장 사진으로 연다.
   */
  @GetMapping("/tutor/academy/photo")
  public String photo(
      @AuthenticationPrincipal JwtTokenProvider.AuthenticatedPrincipal principal,
      @RequestParam(name = "slot", defaultValue = "principal") String slot,
      HttpServletResponse response,
      Model model) {
    if (academyService.getMine(principal).isEmpty()) {
      return "redirect:/builder";
    }
    var slots = f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService.photoSlots();
    String chosen = slots.containsKey(slot) ? slot : "principal";
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow");
    model.addAttribute("slot", chosen);
    model.addAttribute("slotLabel", slots.get(chosen));
    model.addAttribute("slots", slots);
    return "academy_photo_upload";
  }
}
