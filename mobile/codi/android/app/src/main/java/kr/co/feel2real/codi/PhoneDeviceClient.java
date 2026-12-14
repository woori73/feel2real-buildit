package kr.co.feel2real.codi;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.webkit.CookieManager;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.util.UUID;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Possession of this installation's signing key is checked again on every server step. */
final class PhoneDeviceClient {
  private static final String ALIAS = "codi-phone-demo-v1";
  private final String origin;

  PhoneDeviceClient(String origin) {
    this.origin = origin;
  }

  private static synchronized KeyStore keys() throws GeneralSecurityException, IOException {
    KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
    keys.load(null);
    if (!keys.containsAlias(ALIAS)) {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC", "AndroidKeyStore");
      generator.initialize(
          new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
              .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
              .setDigests(KeyProperties.DIGEST_SHA256)
              .build());
      generator.generateKeyPair();
    }
    return keys;
  }

  static String publicKey() throws GeneralSecurityException, IOException {
    return Base64.encodeToString(
        keys().getCertificate(ALIAS).getPublicKey().getEncoded(), Base64.NO_WRAP);
  }

  /** 채팅에 키를 붙이지 않고 등록을 대조하는 8자리 확인 번호. */
  static String fingerprint() throws GeneralSecurityException, IOException {
    return KeyFingerprint.of(keys().getCertificate(ALIAS).getPublicKey().getEncoded());
  }

  JSONObject send(JSONObject data) throws Exception {
    String body = data.toString(), nonce = UUID.randomUUID().toString();
    long timestamp = System.currentTimeMillis() / 1000;
    Signature signer = Signature.getInstance("SHA256withECDSA");
    signer.initSign((PrivateKey) keys().getKey(ALIAS, null));
    signer.update(
        ("codi-phone-v1\n" + timestamp + "\n" + nonce + "\n" + body)
            .getBytes(StandardCharsets.UTF_8));
    HttpsURLConnection connection =
        (HttpsURLConnection) new URL(origin + "/api/dashboard/codi-agent/phone").openConnection();
    try {
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(45000);
      connection.setDoOutput(true);
      connection.setRequestMethod("POST");
      connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
      String cookie = CookieManager.getInstance().getCookie(origin);
      if (cookie != null) connection.setRequestProperty("Cookie", cookie);
      connection.setRequestProperty("X-Codi-Time", Long.toString(timestamp));
      connection.setRequestProperty("X-Codi-Nonce", nonce);
      connection.setRequestProperty(
          "X-Codi-Signature", Base64.encodeToString(signer.sign(), Base64.NO_WRAP));
      try (OutputStream out = connection.getOutputStream()) {
        out.write(body.getBytes(StandardCharsets.UTF_8));
      }
      if (connection.getResponseCode() != 200) throw new IOException("시연 연결을 확인해 주세요.");
      try (BufferedReader reader =
          new BufferedReader(
              new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
        StringBuilder result = new StringBuilder();
        char[] part = new char[1024];
        for (int n; (n = reader.read(part)) != -1; ) {
          if (result.length() + n > 16000) throw new IOException("응답이 너무 큽니다.");
          result.append(part, 0, n);
        }
        return new JSONObject(result.toString());
      }
    } finally {
      connection.disconnect();
    }
  }
}
