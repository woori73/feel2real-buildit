package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class StudentCodiPushSenderTest {
  @Test
  void givenSavedKey_whenSigning_thenPushServerCanVerifyAudienceAndExpiry() throws Exception {
    // given
    var saved = new AtomicReference<StudentCodiPushKey>();
    var keys = mock(StudentCodiPushKeyRepository.class);
    when(keys.findById(1)).thenAnswer(i -> Optional.ofNullable(saved.get()));
    when(keys.saveAndFlush(any())).thenAnswer(i -> { saved.set(i.getArgument(0)); return saved.get(); });
    var cipher = mock(StudentInviteCipher.class);
    when(cipher.encrypt(anyString(), anyString(), anyLong())).thenAnswer(i -> i.<String>getArgument(0).getBytes(StandardCharsets.UTF_8));
    when(cipher.decrypt(any(), anyString(), anyLong())).thenAnswer(i -> new String(i.<byte[]>getArgument(0), StandardCharsets.UTF_8));
    var sender = new StudentCodiPushSender(keys, cipher);
    // when
    String header = sender.authorization("https://fcm.googleapis.com/fcm/send/abc", Instant.now());
    // then
    String token = header.substring("vapid t=".length(), header.indexOf(", k="));
    assertThat(header.substring(header.indexOf(", k=") + 4)).isEqualTo(sender.publicKey());
    String[] part = token.split("\\.");
    var url = Base64.getUrlDecoder();
    assertThat(new String(url.decode(part[1]), StandardCharsets.UTF_8)).contains("\"aud\":\"https://fcm.googleapis.com\"", "\"exp\":", "\"sub\":\"https://");
    byte[] raw = url.decode(sender.publicKey());
    assertThat(raw).hasSize(65);
    var params = AlgorithmParameters.getInstance("EC");
    params.init(new ECGenParameterSpec("secp256r1"));
    var publicKey = KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(
        new BigInteger(1, Arrays.copyOfRange(raw, 1, 33)), new BigInteger(1, Arrays.copyOfRange(raw, 33, 65))),
        params.getParameterSpec(ECParameterSpec.class)));
    var verify = Signature.getInstance("SHA256withECDSAinP1363Format");
    verify.initVerify(publicKey);
    verify.update((part[0] + "." + part[1]).getBytes(StandardCharsets.US_ASCII));
    assertThat(verify.verify(url.decode(part[2]))).isTrue();
  }

  @Test
  void givenAddresses_whenChecked_thenOnlyBrowserPushServersAreAllowed() {
    // given / when / then
    assertThat(StudentCodiPushSender.allowed("https://fcm.googleapis.com/fcm/send/a")).isTrue();
    assertThat(StudentCodiPushSender.allowed("https://web.push.apple.com/a")).isTrue();
    for (String bad : new String[] {"http://fcm.googleapis.com/a", "https://evil.com/a", "https://fcm.googleapis.com.evil.com/a",
        "https://fcm.googleapis.com:8443/a", "https://a@fcm.googleapis.com/a", "https://169.254.169.254/", "not a url", null}) {
      assertThat(StudentCodiPushSender.allowed(bad)).as(String.valueOf(bad)).isFalse();
    }
  }
}
