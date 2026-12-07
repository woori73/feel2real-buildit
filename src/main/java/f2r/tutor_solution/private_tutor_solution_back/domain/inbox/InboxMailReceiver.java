package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class InboxMailReceiver {
  private final InboxMail mail;
  private final String key;

  InboxMailReceiver(InboxMail mail, @Value("${app.codi-inbox.mail-relay-key:}") String key) {
    this.mail = mail;
    this.key = key;
  }

  @PostMapping(value = "/internal/codi-inbox/mail", consumes = "message/rfc822")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void receive(
      @RequestHeader("X-Inbox-Time") long timestamp,
      @RequestHeader("X-Inbox-Recipient") String recipient,
      @RequestHeader("X-Inbox-Message") String id,
      @RequestHeader("X-Inbox-Signature") String signature,
      @RequestHeader("X-Inbox-SHA256") String sha,
      HttpServletRequest request)
      throws Exception {
    if (key.length() < 32 || !mail.enabled())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    long now = Instant.now().getEpochSecond();
    if (timestamp < now - 300
        || timestamp > now + 300
        || !id.matches("[A-Za-z0-9_-]{1,120}")
        || !sha.matches("[0-9a-f]{64}")
        || !signature.matches("[0-9a-f]{64}")
        || recipient.length() > 254) throw InboxService.denied();
    Mac hmac = Mac.getInstance("HmacSHA256");
    hmac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    var signed = String.join("\n", "inbox-mail-v1", Long.toString(timestamp), recipient, id, sha);
    if (!MessageDigest.isEqual(
        hmac.doFinal(signed.getBytes(StandardCharsets.UTF_8)), HexFormat.of().parseHex(signature)))
      throw InboxService.denied();
    if (request.getContentLengthLong() > InboxMail.MAX_RAW)
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    var body = request.getInputStream().readNBytes(InboxMail.MAX_RAW + 1);
    if (body.length > InboxMail.MAX_RAW)
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    if (!MessageDigest.isEqual(
        MessageDigest.getInstance("SHA-256").digest(body), HexFormat.of().parseHex(sha)))
      throw InboxService.denied();
    mail.receive(recipient, id, body);
  }
}
