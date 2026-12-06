package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class McpInboxHttp {
  private final McpInbox intake;
  private final McpOAuth oauth;
  private final InboxService inbox;

  @PostMapping(value = "/mcp/inbox/uploads", consumes = "application/octet-stream")
  ResponseEntity<?> upload(@RequestHeader("X-Inbox-Ticket") String ticket, HttpServletRequest req)
      throws IOException {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(intake.redeem(ticket, req.getInputStream()));
  }

  @GetMapping("/mcp/inbox/files/{id}")
  ResponseEntity<byte[]> worker(
      @PathVariable String id,
      @RequestHeader("Authorization") String bearer,
      @RequestHeader("X-Factory-Session") String session)
      throws IOException {
    var who = oauth.authenticate(bearer);
    if (!who.scopes().contains(McpOAuth.COORD_DRAFT))
      throw McpOAuth.error(403, "coordinator_scope_required");
    var file = inbox.workerFile(who.principal(), who.grantId(), session, id);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .header(
            "Content-Disposition",
            ContentDisposition.attachment()
                .filename(file.name(), java.nio.charset.StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(file.bytes());
  }
}
