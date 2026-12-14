package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class FactoryUploadController {
  static final String PATH = "/mcp/factory/uploads";
  static final String TICKET_HEADER = "X-Factory-Upload-Ticket";

  private final FactoryUploadTickets tickets;
  private final FactoryFiles files;
  private final McpOAuth oauth;
  private final McpRateLimit rate;

  @PostMapping(value = PATH, consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
  public ResponseEntity<?> upload(HttpServletRequest http) throws IOException {
    var ticket = tickets.redeem(http.getHeader(TICKET_HEADER));
    if (ticket == null) throw McpOAuth.error(401, "invalid_or_expired_upload_ticket");
    var upload = ticket.upload();
    long start = System.nanoTime();
    Path temp = null;
    try {
      var identity = oauth.refreshTicketIdentity(ticket.identity().grantId());
      if (!identity.scopes().contains(McpOAuth.COORD_DRAFT)
          || !"ADMIN".equals(identity.principal().role()) || !oauth.coordinatorAllowed(identity.principal())) {
        throw McpOAuth.error(403, "coordinator_scope_required");
      }
      rate.check("factory-upload:" + identity.grantId(), McpRateLimit.PER_GRANT);
      long declared = http.getContentLengthLong();
      if (declared == 0 || declared > FactoryFiles.MAX_BYTES) throw sizeError();
      temp = Files.createTempFile("factory-upload-", ".tmp");
      MessageDigest digest = sha256();
      long size;
      try (var in = new DigestInputStream(
          new McpStudioUploadController.Limited(http.getInputStream(), FactoryFiles.MAX_BYTES), digest)) {
        size = Files.copy(in, temp, REPLACE_EXISTING);
      }
      if (size == 0) throw sizeError();
      FactoryFiles.validateSignature(temp, upload.filename());
      var file = files.store(upload, temp, size, digest.digest());
      oauth.audit(identity, "factory_ticket_upload", upload.jobId(), "ALLOW", elapsed(start));
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("fileId", file.fileId(), "url", file.url()));
    } catch (RuntimeException | IOException e) {
      oauth.audit(ticket.identity(), "factory_ticket_upload", upload.jobId(), "DENY", elapsed(start));
      if (e instanceof McpStudioUploadController.Limited.TooLarge) throw sizeError();
      throw e;
    } finally {
      if (temp != null) Files.deleteIfExists(temp);
    }
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<?> error(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode()).cacheControl(CacheControl.noStore())
        .body(Map.of("error", e.getReason() == null ? "invalid_request" : e.getReason()));
  }

  private static ResponseStatusException sizeError() {
    return McpOAuth.error(413, "file_size_1B_to_50MiB");
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static long elapsed(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }
}
