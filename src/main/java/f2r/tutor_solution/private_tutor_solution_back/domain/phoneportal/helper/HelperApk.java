package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * 서버가 내려 주는 「코디 도우미」 APK 한 개(확인을 마친 것). sha256 은 파일 전체의 SHA-256(소문자 16진수, ETag·코디 확인용).
 *
 * <p>{@link #verify} 는 받아들일 조건을 모두 본다: ① 서명(v3/v2)이 끝까지 맞고 서명 인증서 SHA-256 이 설정의 도우미 지문과 같음
 * ② 패키지 이름이 도우미 포크 ③ versionCode 가 설정의 최신 판 이상. 하나라도 어긋나면 {@link ApkException}.
 */
public record HelperApk(Path file, long size, String sha256, long versionCode, String versionName) {
  public static final String PACKAGE = "kr.co.feel2real.codi.helper";

  /** 파일을 확인한다. minVersionCode 가 0 이하면 판 조건은 보지 않는다(디스크에 남은 확인본을 다시 읽을 때). */
  public static HelperApk verify(Path apk, String pinnedCert, long minVersionCode) throws IOException {
    String pin = normalizeCert(pinnedCert);
    if (pin == null) throw new ApkException("도우미 서명 지문 설정이 없음");
    // 서명부터 본다(서명이 맞지 않는 파일의 내용은 읽지 않는다).
    String cert = ApkSigning.verifiedCertSha256(apk);
    if (!pin.equals(cert)) throw new ApkException("서명 지문이 다름");
    ApkManifest manifest = ApkManifest.read(apk);
    if (!PACKAGE.equals(manifest.packageName())) throw new ApkException("패키지 이름이 다름: " + manifest.packageName());
    if (minVersionCode > 0 && manifest.versionCode() < minVersionCode)
      throw new ApkException("판이 낮음: " + manifest.versionCode() + " < " + minVersionCode);
    return new HelperApk(apk, Files.size(apk), fileSha256(apk), manifest.versionCode(), manifest.versionName());
  }

  /** 설정 지문(콜론·소문자 허용)을 대문자 64자로. 꼴이 아니면 null. */
  static String normalizeCert(String pinned) {
    if (pinned == null) return null;
    String hex = pinned.replace(":", "").trim().toUpperCase(Locale.ROOT);
    return hex.matches("[0-9A-F]{64}") ? hex : null;
  }

  static String fileSha256(Path file) throws IOException {
    try (InputStream in = Files.newInputStream(file)) {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] buf = new byte[64 * 1024];
      for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
      return HexFormat.of().formatHex(md.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
