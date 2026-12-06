package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequiredArgsConstructor
@RequestMapping("/codi/inbox")
class InboxPages {
  private final InboxService inbox;
  private final InboxMail mail;

  @Value(
      "${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  List<String> origins;

  @ModelAttribute
  void privatePage(
      @AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    if (inbox.owner(p).academyId() == null) throw InboxService.denied();
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("Referrer-Policy", "no-referrer");
  }

  @GetMapping
  String list(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam(defaultValue = "0") int page,
      Model model) {
    model.addAttribute("items", inbox.cards(p, page));
    model.addAttribute("page", page);
    return "codi_inbox";
  }

  @GetMapping("/connect")
  String connect(@AuthenticationPrincipal AuthenticatedPrincipal p, Model model) {
    model.addAttribute("address", mail.address(p, false));
    return "codi_inbox_connect";
  }

  @PostMapping("/address")
  String rotate(
      @AuthenticationPrincipal AuthenticatedPrincipal p, @RequestHeader("Origin") String origin) {
    sameOrigin(origin);
    mail.address(p, true);
    return "redirect:/codi/inbox/connect";
  }

  @PostMapping("/{id}/use")
  String use(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable String id,
      @RequestHeader("Origin") String origin,
      @RequestParam String action,
      @RequestParam(defaultValue = "") String school,
      @RequestParam(defaultValue = "") String grade,
      @RequestParam(defaultValue = "0") int year,
      @RequestParam(defaultValue = "") String subject) {
    sameOrigin(origin);
    inbox.act(p, id, action, school, grade, year, subject);
    return "grade".equals(action)
        ? "redirect:/codi?gradingAttachment=" + id
        : "redirect:/codi/inbox";
  }

  @GetMapping("/{id}/preview")
  ResponseEntity<?> preview(
      @AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String id)
      throws IOException {
    var file = inbox.file(p, id);
    var response =
        ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options", "nosniff")
            .header("Content-Security-Policy", "sandbox; default-src 'none'");
    if ("pdf".equals(InboxFiles.ext(file.name())))
      return response.contentType(MediaType.IMAGE_PNG).body(InboxPdfPreview.firstPage(file.bytes()));
    return response
        .contentType(new MediaType("text", "plain", java.nio.charset.StandardCharsets.UTF_8))
        .body(InboxOfficePreview.excerpt(file.name(), file.bytes()));
  }

  @GetMapping("/{id}/file")
  ResponseEntity<byte[]> download(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable String id,
      @RequestParam(defaultValue = "false") boolean grading)
      throws IOException {
    var d = grading ? inbox.gradingFile(p, id) : inbox.file(p, id);
    String type =
        switch (InboxFiles.ext(d.name())) {
          case "jpg", "jpeg" -> "image/jpeg";
          case "png" -> "image/png";
          case "webp" -> "image/webp";
          default -> "application/octet-stream";
        };
    return ResponseEntity.ok()
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "sandbox")
        .header(
            "Content-Disposition",
            (type.startsWith("image/")
                    ? ContentDisposition.inline()
                    : ContentDisposition.attachment())
                .filename(d.name(), java.nio.charset.StandardCharsets.UTF_8)
                .build()
                .toString())
        .contentType(MediaType.parseMediaType(type))
        .body(d.bytes());
  }

  private void sameOrigin(String origin) {
    if (!origins.contains(origin)) throw InboxService.denied();
  }
}
