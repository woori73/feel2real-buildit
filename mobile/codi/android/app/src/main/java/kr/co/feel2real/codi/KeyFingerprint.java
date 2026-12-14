package kr.co.feel2real.codi;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * 공개키 전체를 채팅에 붙이지 않고도 등록을 대조하는 확인 번호.
 *
 * <p>SPKI 원문 바이트(Base64 를 풀어 낸 값)의 SHA-256 앞 8자리 16진수를 4-4로 끊는다. 서버 쪽은 {@code printf %s "$KEY" | base64 -d |
 * sha256sum | cut -c1-8} 로 같은 값을 얻는다.
 */
final class KeyFingerprint {
  private KeyFingerprint() {}

  static String of(byte[] spki) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(spki);
      StringBuilder hex = new StringBuilder();
      for (int i = 0; i < 4; i++) hex.append(String.format(Locale.ROOT, "%02X", digest[i]));
      return hex.substring(0, 4) + "-" + hex.substring(4);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
