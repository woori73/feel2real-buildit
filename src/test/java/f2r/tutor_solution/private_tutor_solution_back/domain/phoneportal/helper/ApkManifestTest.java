package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApkManifestTest {
  @TempDir Path dir;

  @Test
  void givenBinaryManifest_whenParsing_thenPackageVersionCodeAndNameRead() throws Exception {
    // given
    byte[] xml = TestApks.manifest("kr.co.feel2real.codi.helper", 114, "0.8.12");

    // when
    ApkManifest manifest = ApkManifest.parse(xml);

    // then
    assertThat(manifest).isEqualTo(new ApkManifest("kr.co.feel2real.codi.helper", 114, "0.8.12"));
  }

  @Test
  void givenApkZip_whenReading_thenManifestInsideIsParsed() throws Exception {
    // given
    Path apk = dir.resolve("a.apk");
    Files.write(apk, TestApks.zip(TestApks.manifest("x.y", 7, "1.0")));

    // when / then
    assertThat(ApkManifest.read(apk).versionCode()).isEqualTo(7);
  }

  @Test
  void givenGarbageOrMissingManifest_whenReading_thenApkException() throws Exception {
    // given
    Path noManifest = dir.resolve("b.apk");
    Files.write(noManifest, TestApks.zip(new byte[0]));

    // when / then
    assertThatThrownBy(() -> ApkManifest.parse(new byte[] {1, 2, 3, 4, 5, 6, 7, 8})).isInstanceOf(ApkException.class);
    assertThatThrownBy(() -> ApkManifest.parse(new byte[] {3, 0, 8, 0, 100, 0, 0, 0, 1})).isInstanceOf(ApkException.class);
    assertThatThrownBy(() -> ApkManifest.read(noManifest)).isInstanceOf(ApkException.class);
  }
}
