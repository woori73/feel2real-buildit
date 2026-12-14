package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequiredArgsConstructor
class CodiMemoryApi {
  static final String API = "/api/dashboard/codi-agent/memories";
  private final CodiMemories memories;
  private final CodiAppAccess access;

  record Update(Boolean enabled, boolean deleteExisting, String noticeVersion) {}

  @GetMapping("/codi/memories")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse response) {
    access.requireWorkspace(owner);
    response.setHeader("Cache-Control", "private, no-store");
    return "codi_memories";
  }

  @GetMapping(API)
  @ResponseBody
  ResponseEntity<CodiMemories.Settings> settings(
      @AuthenticationPrincipal AuthenticatedPrincipal owner) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(memories.settings(owner));
  }

  @PutMapping(value = API + "/settings/{category}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void configure(
      @AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable CodiMemories.Category category,
      @RequestBody Update change) {
    if (change.enabled() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    memories.configure(
        owner, category, change.enabled(), change.deleteExisting(), change.noticeVersion());
  }

  @GetMapping(API + "/cards/{id}")
  @ResponseBody
  ResponseEntity<CodiMemories.Card> card(
      @AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(memories.reveal(owner, id));
  }

  @PostMapping(value = API + "/cards/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void add(
      @AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable UUID id,
      @RequestBody CodiMemories.Draft draft) {
    memories.save(owner, id, draft, null, false);
  }

  @PutMapping(value = API + "/cards/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void edit(
      @AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable UUID id,
      @RequestBody CodiMemories.Draft draft) {
    memories.save(owner, id, draft, null, true);
  }

  @DeleteMapping({API + "/cards/{category}", API + "/cards/{category}/{id}"})
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void remove(
      @AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable CodiMemories.Category category,
      @PathVariable(required = false) UUID id) {
    memories.erase(owner, category, id);
  }

  @GetMapping(API + "/export/{category}")
  @ResponseBody
  ResponseEntity<List<CodiMemories.Card>> export(
      @AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable CodiMemories.Category category) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .header(
            "Content-Disposition",
            "attachment; filename=\"codi-memory-" + category.name() + ".json\"")
        .body(memories.export(owner, category));
  }
}
