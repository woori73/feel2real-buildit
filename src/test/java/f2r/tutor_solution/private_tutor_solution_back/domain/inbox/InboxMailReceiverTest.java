package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class InboxMailReceiverTest {
  final InboxMail mail = mock();
  final String key = "test-only-relay-key-32-bytes-minimum",
      id = "example",
      recipient = "inbox@example.test";
  final byte[] body = "test".getBytes(StandardCharsets.UTF_8);
  final long now = Instant.now().getEpochSecond();

  String digest() throws Exception {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
  }

  String sign(String digest) throws Exception {
    var hmac = Mac.getInstance("HmacSHA256");
    hmac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return HexFormat.of()
        .formatHex(
            hmac.doFinal(
                String.join("\n", "inbox-mail-v1", Long.toString(now), recipient, id, digest)
                    .getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void givenAuthenticReceipt_whenForwarded_thenOnlySignedRecipientAndBodyReachIntake()
      throws Exception {
    when(mail.enabled()).thenReturn(true);
    var req = new MockHttpServletRequest();
    req.setContent(body);
    new InboxMailReceiver(mail, key).receive(now, recipient, id, sign(digest()), digest(), req);
    verify(mail).receive(recipient, id, body);
  }

  @Test
  void givenForwardedReceipt_whenRecipientBodyOrTimeChanges_thenRefuseBeforeStorage()
      throws Exception {
    when(mail.enabled()).thenReturn(true);
    var receiver = new InboxMailReceiver(mail, key);
    var req = new MockHttpServletRequest();
    req.setContent("other".getBytes());
    String sha = digest(), signature = sign(sha);
    assertThatThrownBy(() -> receiver.receive(now, "other@example.test", id, signature, sha, req))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    assertThatThrownBy(() -> receiver.receive(now - 400, recipient, id, signature, sha, req))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    assertThatThrownBy(() -> receiver.receive(now, recipient, id, signature, sha, req))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    verify(mail, never()).receive(any(), any(), any());
  }
}
