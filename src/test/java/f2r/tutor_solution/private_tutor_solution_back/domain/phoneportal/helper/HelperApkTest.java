package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HelperApkTest {
  @TempDir static Path keys;
  @TempDir Path dir;
  static TestApks.Key helperKey;
  static TestApks.Key otherKey;

  @BeforeAll
  static void keys() throws Exception {
    helperKey = TestApks.newKey(keys, "helper");
    otherKey = TestApks.newKey(keys, "other");
  }

  Path write(String name, byte[] bytes) throws Exception {
    Path p = dir.resolve(name);
    Files.write(p, bytes);
    return p;
  }

  static String colons(String hex) {
    return hex.replaceAll("(..)(?!$)", "$1:").toLowerCase();
  }

  @Test
  void givenHelperSignedApk_whenVerifying_thenAcceptedWithVersionAndFileSha256() throws Exception {
    // given
    Path apk = write("ok.apk", TestApks.signedApk(helperKey, HelperApk.PACKAGE, 114, "0.8.12"));

    // when
    HelperApk checked = HelperApk.verify(apk, colons(helperKey.certSha256()), 114);

    // then
    assertThat(checked.versionCode()).isEqualTo(114);
    assertThat(checked.versionName()).isEqualTo("0.8.12");
    assertThat(checked.size()).isEqualTo(Files.size(apk));
    assertThat(checked.sha256()).isEqualTo(HelperApk.fileSha256(apk)).hasSize(64);
    assertThat(ApkSigning.verifiedCertSha256(apk)).isEqualTo(helperKey.certSha256());
  }

  @Test
  void givenOtherSignerOrPackageOrLowVersion_whenVerifying_thenRejected() throws Exception {
    // given
    String pin = helperKey.certSha256();
    Path otherSigner = write("a.apk", TestApks.signedApk(otherKey, HelperApk.PACKAGE, 114, "0.8.12"));
    Path otherPackage = write("b.apk", TestApks.signedApk(helperKey, "com.mobilerun.portal", 114, "0.8.12"));
    Path old = write("c.apk", TestApks.signedApk(helperKey, HelperApk.PACKAGE, 113, "0.8.11"));

    // when / then
    assertThatThrownBy(() -> HelperApk.verify(otherSigner, pin, 114)).isInstanceOf(ApkException.class).hasMessageContaining("지문");
    assertThatThrownBy(() -> HelperApk.verify(otherPackage, pin, 114)).isInstanceOf(ApkException.class).hasMessageContaining("패키지");
    assertThatThrownBy(() -> HelperApk.verify(old, pin, 114)).isInstanceOf(ApkException.class).hasMessageContaining("판이 낮음");
    assertThat(HelperApk.verify(old, pin, 0).versionCode()).isEqualTo(113);
  }

  @Test
  void givenTamperedOrUnsignedApk_whenVerifying_thenRejected() throws Exception {
    // given
    byte[] signed = TestApks.signedApk(helperKey, HelperApk.PACKAGE, 114, "0.8.12");
    byte[] tampered = signed.clone();
    tampered[tampered.length / 3] ^= 0x01;
    Path changed = write("t.apk", tampered);
    Path unsigned = write("u.apk", TestApks.zip(TestApks.manifest(HelperApk.PACKAGE, 114, "0.8.12")));
    String pin = helperKey.certSha256();

    // when / then
    assertThatThrownBy(() -> HelperApk.verify(changed, pin, 114)).isInstanceOf(ApkException.class);
    assertThatThrownBy(() -> HelperApk.verify(unsigned, pin, 114)).isInstanceOf(ApkException.class).hasMessageContaining("서명 블록");
  }

  @Test
  void givenMissingOrMalformedPin_whenVerifying_thenRejectedBeforeReading() throws Exception {
    // given
    Path apk = write("ok.apk", TestApks.signedApk(helperKey, HelperApk.PACKAGE, 114, "0.8.12"));

    // when / then
    assertThatThrownBy(() -> HelperApk.verify(apk, "", 0)).isInstanceOf(ApkException.class).hasMessageContaining("설정");
    assertThatThrownBy(() -> HelperApk.verify(apk, "AB:CD", 0)).isInstanceOf(ApkException.class);
    assertThat(HelperApk.normalizeCert(colons(helperKey.certSha256()))).isEqualTo(helperKey.certSha256());
    assertThat(HelperApk.normalizeCert(null)).isNull();
  }
}
