package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Controller
@RequiredArgsConstructor
public class HitReportController {
  static final String DASHBOARD = "/dashboard/hit-reports";
  static final String API = "/api" + DASHBOARD;
  private static final String MANAGER = "hasAnyRole('ADMIN','TUTOR')";
  private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

  private final HitReports reports;

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> allowedOrigins;

  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey;

  @GetMapping(DASHBOARD)
  @PreAuthorize(MANAGER)
  String listPage(@AuthenticationPrincipal AuthenticatedPrincipal actor, Model model, HttpServletResponse response) {
    privateHeaders(response);
    model.addAttribute("reports", reports.list(actor));
    model.addAttribute("businesses", reports.businesses(actor));
    return "hit-reports/list";
  }

  @GetMapping(DASHBOARD + "/{id}")
  @PreAuthorize(MANAGER)
  String detail(@AuthenticationPrincipal AuthenticatedPrincipal actor, @PathVariable Long id,
                Model model, HttpServletResponse response) {
    privateHeaders(response);
    var workspace = reports.get(actor, id);
    model.addAttribute("workspace", workspace);
    model.addAttribute("report", workspace.report());
    model.addAttribute("kakaoKey", kakaoKey);
    return "hit-reports/detail";
  }

  @GetMapping("/hit-reports/share/{token}")
  String share(@PathVariable String token, Model model, HttpServletResponse response) {
    privateHeaders(response);
    model.addAttribute("report", reports.shared(token));
    return "hit-reports/detail";
  }

  /** 원장이 「홈페이지에 공개」한 확정 리포트 목록. 검색에 뜨도록 noindex를 붙이지 않는다. */
  @GetMapping(HitReports.PUBLIC_PATH)
  String publicList(Model model, HttpServletResponse response) {
    publicHeaders(response);
    model.addAttribute("cards", reports.published(50));
    return "hit-reports/public-list";
  }

  @GetMapping(HitReports.PUBLIC_PATH + "/{id:\\d+}")
  String publicDetail(@PathVariable Long id, Model model, HttpServletResponse response) {
    publicHeaders(response);
    model.addAttribute("report", reports.publicReport(id));
    model.addAttribute("publicPage", true);
    return "hit-reports/detail";
  }

  @GetMapping(API)
  @PreAuthorize(MANAGER)
  @ResponseBody
  List<HitReports.Heading> list(@AuthenticationPrincipal AuthenticatedPrincipal actor, HttpServletResponse response) {
    privateHeaders(response);
    return reports.list(actor);
  }

  @GetMapping(API + "/{id}")
  @PreAuthorize(MANAGER)
  @ResponseBody
  HitReports.Workspace get(@AuthenticationPrincipal AuthenticatedPrincipal actor, @PathVariable Long id,
                           HttpServletResponse response) {
    privateHeaders(response);
    return reports.get(actor, id);
  }

  @PostMapping(path = API, consumes = JSON)
  @PreAuthorize(MANAGER)
  @ResponseStatus(HttpStatus.CREATED)
  @ResponseBody
  HitReports.Workspace create(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
                             @RequestBody JsonNode request, HttpServletResponse response) {
    mutation(origin, response);
    return reports.create(actor, HitReports.decode(request, HitReports.Create.class));
  }

  @PutMapping(path = API + "/{id}/items/{number}", consumes = JSON)
  @PreAuthorize(MANAGER)
  @ResponseBody
  HitReports.Workspace decide(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
                             @PathVariable Long id, @PathVariable int number, @RequestBody JsonNode request,
                             HttpServletResponse response) {
    mutation(origin, response);
    return reports.decide(actor, id, number, HitReports.decode(request, HitReports.Decision.class));
  }

  @PutMapping(path = API + "/{id}/basis", consumes = JSON)
  @PreAuthorize(MANAGER)
  @ResponseBody
  HitReports.Workspace basis(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
                            @PathVariable Long id, @RequestBody JsonNode request, HttpServletResponse response) {
    mutation(origin, response);
    return reports.basis(actor, id, HitReports.decode(request, HitReports.Basis.class));
  }

  record Confirmation(Long revision) {}

  @PostMapping(path = API + "/{id}/confirm", consumes = JSON)
  @PreAuthorize(MANAGER)
  @ResponseBody
  HitReports.Workspace confirm(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
                              @PathVariable Long id, @RequestBody JsonNode request, HttpServletResponse response) {
    mutation(origin, response);
    var confirmation = HitReports.decode(request, Confirmation.class);
    if (confirmation.revision() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "revision이 필요합니다.");
    return reports.confirm(actor, id, confirmation.revision());
  }

  record Publication(Boolean publish) {}

  @PutMapping(path = API + "/{id}/publish", consumes = JSON)
  @PreAuthorize(MANAGER)
  @ResponseBody
  HitReports.Workspace publish(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
                              @PathVariable Long id, @RequestBody JsonNode request, HttpServletResponse response) {
    mutation(origin, response);
    var publication = HitReports.decode(request, Publication.class);
    if (publication.publish() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "publish가 필요합니다.");
    return reports.publish(actor, id, publication.publish());
  }

  @DeleteMapping(API + "/{id}/share")
  @PreAuthorize(MANAGER)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void revoke(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
             @PathVariable Long id, HttpServletResponse response) {
    mutation(origin, response);
    reports.revoke(actor, id);
  }

  @DeleteMapping(API + "/{id}")
  @PreAuthorize(MANAGER)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AuthenticatedPrincipal actor, @RequestHeader(name = "Origin", required = false) String origin,
             @PathVariable Long id, HttpServletResponse response) {
    mutation(origin, response);
    reports.delete(actor, id);
  }

  @GetMapping(value = API + "/{id}/preview.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  @PreAuthorize(MANAGER)
  ResponseEntity<byte[]> previewPdf(@AuthenticationPrincipal AuthenticatedPrincipal actor, @PathVariable Long id,
                                    HttpServletResponse response) throws IOException {
    privateHeaders(response);
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
        .header("Content-Disposition", "inline")
        .body(HitReportPdf.render(reports.get(actor, id).report()));
  }

  @GetMapping(value = API + "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  @PreAuthorize(MANAGER)
  ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AuthenticatedPrincipal actor, @PathVariable Long id,
                             HttpServletResponse response) throws IOException {
    privateHeaders(response);
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
        .header("Content-Disposition", "attachment; filename=hit-report-" + id + ".pdf")
        .body(HitReportPdf.render(reports.printable(actor, id)));
  }

  private void mutation(String origin, HttpServletResponse response) {
    privateHeaders(response);
    if (origin == null || !allowedOrigins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }

  private static void publicHeaders(HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-cache");
  }

  private static void privateHeaders(HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("X-Robots-Tag", "noindex");
    response.setHeader("Referrer-Policy", "no-referrer");
  }
}
