package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import static f2r.tutor_solution.private_tutor_solution_back.domain.lesson.LessonPolicy.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Controller
@RequiredArgsConstructor
@RequestMapping("/codi/lesson")
class LessonController {
  final LessonService service;

  @Value(
      "${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  List<String> origins;

  @Value("${app.kakao.share.javascript-key:}")
  String kakao;

  @ModelAttribute
  void guard(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      HttpServletRequest req,
      HttpServletResponse res) {
    res.setHeader("Cache-Control", "private, no-store");
    service.actor(p);
    if (!req.getMethod().equals("GET")
        && !origins.contains(Objects.toString(req.getHeader("Origin"), ""))) throw denied();
  }

  @GetMapping
  String page(Model model) {
    model.addAttribute("enabled", service.isEnabled());
    model.addAttribute("kakaoKey", kakao);
    return "codi_lesson";
  }

  @GetMapping("/businesses")
  @ResponseBody
  Object businesses(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return service.businesses(p);
  }

  @PostMapping("/search")
  @ResponseBody
  Object search(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Search search) {
    return service.search(p, search.businessId, search.query);
  }

  record Search(long businessId, String query) {}

  @GetMapping("/consent")
  @ResponseBody
  Object consentInfo(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam long businessId,
      @RequestParam long studentId) {
    return service.consentInfo(p, businessId, studentId);
  }

  record Consent(
      long businessId, long studentId, boolean granted, String signer, boolean verified14) {}

  @PostMapping("/consent")
  @ResponseBody
  Object consent(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Consent c) {
    return service.consent(p, c.businessId, c.studentId, c.granted, c.signer, c.verified14);
  }

  @GetMapping("/sessions")
  @ResponseBody
  Object recent(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return service.recent(p);
  }

  record Start(long businessId, long studentId) {}

  @PostMapping("/sessions")
  @ResponseBody
  Object start(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Start start) {
    return service.start(p, start.businessId, start.studentId);
  }

  @PutMapping(value = "/sessions/{id}/chunks/{sequence}", consumes = "audio/webm")
  @ResponseBody
  void upload(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable String id,
      @PathVariable int sequence,
      HttpServletRequest req)
      throws Exception {
    if (req.getContentLengthLong() > MAX_BYTES) throw invalid();
    service.upload(p, id, sequence, req.getInputStream().readNBytes(MAX_BYTES + 1));
  }

  @PostMapping("/sessions/{id}/finish")
  @ResponseBody
  Object finish(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id) {
    return service.finish(p, id);
  }

  @PostMapping("/sessions/{id}/confirm")
  @ResponseBody
  Object confirm(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable String id,
      @RequestBody JsonNode body) {
    return service.confirm(p, id, body);
  }

  @PostMapping("/sessions/{id}/undo")
  @ResponseBody
  Object undo(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id) {
    return service.undo(p, id);
  }

  @ExceptionHandler(Exception.class)
  @ResponseBody
  ResponseEntity<?> safe(Exception ex) {
    int status =
        ex instanceof ResponseStatusException e
            ? e.getStatusCode().value()
            : ex instanceof org.springframework.security.access.AccessDeniedException
                ? 403
                : ex instanceof IllegalArgumentException ? 400 : 503;
    return ResponseEntity.status(status)
        .body(
            Map.of(
                "message",
                switch (status) {
                  case 403 -> "학생 소속과 녹음 동의를 확인해 주세요.";
                  case 409 -> "진행 중인 수업이나 되돌리기 시간을 확인해 주세요.";
                  case 400 -> "학생 선택과 입력 내용을 확인해 주세요.";
                  default -> "수업 기록을 처리하지 못했습니다. 잠시 후 다시 확인해 주세요.";
                }));
  }
}
