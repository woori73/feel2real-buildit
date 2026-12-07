package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@ConditionalOnProperty(name = "codi.engine", havingValue = "agent", matchIfMissing = true)
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class CodiMemoryController {
  private final CodiMemory memory;
  private final CodiAppAccess access;

  @Value(
      "${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @GetMapping("/codi/memory")
  String page(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      Model model,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    model.addAttribute("options", memory.options(p.userId(), access.requireAcademy(p)));
    model.addAttribute("notice", CodiMemory.NOTICE);
    return "codi_memory";
  }

  @GetMapping("/api/dashboard/codi-agent/memory")
  @ResponseBody
  List<CodiMemory.Option> options(
      @AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return memory.options(p.userId(), access.requireAcademy(p));
  }

  record Change(boolean enabled, boolean consent, boolean erase) {}

  @PostMapping(value = "/api/dashboard/codi-agent/memory/{kind}", consumes = "application/json")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void change(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable CodiMemory.Category kind,
      @RequestBody Change change,
      @RequestHeader("Origin") String origin) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    memory.update(
        p.userId(),
        access.requireAcademy(p),
        kind,
        change.enabled(),
        change.consent(),
        change.erase());
  }

  @DeleteMapping("/api/dashboard/codi-agent/memory/{kind}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void erase(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable CodiMemory.Category kind,
      @RequestHeader("Origin") String origin) {
    if (!origins.contains(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    memory.erase(p.userId(), access.requireAcademy(p), kind);
  }

  @GetMapping(
      value = "/api/dashboard/codi-agent/memory/{kind}/export",
      produces = "application/json")
  @ResponseBody
  List<CodiMemory.Entry> export(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable CodiMemory.Category kind,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("Content-Disposition", "attachment; filename=codi-memory-" + kind + ".json");
    return memory.export(p.userId(), access.requireAcademy(p), kind);
  }
}
