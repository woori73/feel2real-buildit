package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HelperDownloadsTest {
  static final Duration EVERY = Duration.ofHours(6);
  static final Duration GAP = Duration.ofMinutes(10);
  static final Instant T0 = Instant.parse("2026-12-13T00:00:00Z");

  @TempDir static Path keys;
  @TempDir Path dir;
  static TestApks.Key helperKey;
  static TestApks.Key otherKey;

  final AtomicReference<Instant> now = new AtomicReference<>(T0);
  final InstantSource clock = () -> now.get();
  /** 다음 받기에서 돌려줄 APK 바이트들(차례대로). null 이면 받기 실패. */
  final List<byte[]> releases = new ArrayList<>();
  int fetches;

  @BeforeAll
  static void keys() throws Exception {
    helperKey = TestApks.newKey(keys, "helper");
    otherKey = TestApks.newKey(keys, "other");
  }

  HelperDownloads downloads(long latestCode) throws Exception {
    HelperDownloads.Source source = (target, max) -> {
      fetches++;
      byte[] next = releases.isEmpty() ? null : releases.remove(0);
      if (next == null) throw new IOException("GitHub 응답 없음");
      Files.write(target, next);
    };
    return new HelperDownloads(true, source, dir, helperKey.certSha256(), latestCode, EVERY, GAP, 10_000_000, clock);
  }

  static byte[] release(TestApks.Key key, long code, String name) throws Exception {
    return TestApks.signedApk(key, HelperApk.PACKAGE, code, name);
  }

  static HelperApk apk(long code) {
    return new HelperApk(Path.of("x.apk"), 1, "aa", code, "0.8." + code);
  }

  long apkFiles() throws IOException {
    try (Stream<Path> files = Files.list(dir)) {
      return files.filter(f -> f.getFileName().toString().endsWith(".apk")).count();
    }
  }

  @Test
  void givenStates_whenDecidingRefresh_thenOnlyMissingOldOrStaleWithoutRecentAttempt() {
    // given / when / then
    assertThat(HelperDownloads.shouldRefresh(null, 114, null, T0, EVERY, GAP)).isTrue();
    assertThat(HelperDownloads.shouldRefresh(apk(114), 114, null, T0, EVERY, GAP)).as("서버가 막 떴을 때 한 번").isTrue();
    assertThat(HelperDownloads.shouldRefresh(apk(113), 114, T0, T0.plus(GAP), EVERY, GAP)).as("설정 판보다 낮음").isTrue();
    assertThat(HelperDownloads.shouldRefresh(apk(113), 114, T0, T0.plus(GAP).minusSeconds(1), EVERY, GAP)).as("실패 직후").isFalse();
    assertThat(HelperDownloads.shouldRefresh(null, 114, T0, T0.plusSeconds(60), EVERY, GAP)).as("없어도 조르지 않음").isFalse();
    assertThat(HelperDownloads.shouldRefresh(apk(114), 114, T0, T0.plus(Duration.ofHours(1)), EVERY, GAP)).isFalse();
    assertThat(HelperDownloads.shouldRefresh(apk(114), 114, T0, T0.plus(EVERY), EVERY, GAP)).isTrue();
  }

  @Test
  void givenVerifiedRelease_whenRefreshing_thenCachedOnDiskAndServed() throws Exception {
    // given
    releases.add(release(helperKey, 114, "0.8.12"));
    var downloads = downloads(114);

    // when
    downloads.refreshIfDue();

    // then
    HelperApk served = downloads.current().orElseThrow();
    assertThat(served.versionCode()).isEqualTo(114);
    assertThat(served.file()).exists().hasParent(dir);
    assertThat(served.sha256()).isEqualTo(HelperApk.fileSha256(served.file()));
    assertThat(apkFiles()).isEqualTo(1);
  }

  @Test
  void givenBadReleaseAfterGoodOne_whenRefreshing_thenPreviousVerifiedFileKept() throws Exception {
    // given
    releases.add(release(helperKey, 114, "0.8.12"));
    var downloads = downloads(114);
    downloads.refreshIfDue();
    HelperApk good = downloads.current().orElseThrow();
    releases.add(release(otherKey, 115, "0.8.13"));      // 다른 서명
    releases.add(release(helperKey, 113, "0.8.11"));     // 판 내림
    releases.add(null);                                  // 받기 실패

    // when
    for (int i = 0; i < 3; i++) {
      now.set(now.get().plus(EVERY));
      downloads.refreshIfDue();
    }

    // then
    assertThat(fetches).isEqualTo(4);
    assertThat(downloads.current()).contains(good);
    assertThat(apkFiles()).isEqualTo(1);
    try (Stream<Path> files = Files.list(dir)) {
      assertThat(files.filter(f -> f.toString().endsWith(".part"))).isEmpty();
    }
  }

  @Test
  void givenNewerRelease_whenRefreshing_thenReplacedAndOnlyCurrentAndPreviousKept() throws Exception {
    // given
    releases.add(release(helperKey, 114, "0.8.12"));
    releases.add(release(helperKey, 115, "0.8.13"));
    releases.add(release(helperKey, 116, "0.8.14"));
    var downloads = downloads(114);

    // when
    for (int i = 0; i < 3; i++) {
      downloads.refreshIfDue();
      now.set(now.get().plus(EVERY));
    }

    // then
    assertThat(downloads.current().orElseThrow().versionName()).isEqualTo("0.8.14");
    assertThat(apkFiles()).isEqualTo(2);
  }

  @Test
  void givenRecentAttempt_whenRefreshingAgain_thenNoSecondFetch() throws Exception {
    // given
    releases.add(release(helperKey, 114, "0.8.12"));
    var downloads = downloads(114);
    downloads.refreshIfDue();

    // when
    now.set(now.get().plus(Duration.ofMinutes(30)));
    downloads.refreshIfDue();

    // then
    assertThat(fetches).isEqualTo(1);
  }

  @Test
  void givenRestart_whenLoadingFromDisk_thenVerifiedFileServedAndBrokenFilesRemoved() throws Exception {
    // given
    releases.add(release(helperKey, 114, "0.8.12"));
    downloads(114).refreshIfDue();
    Files.write(dir.resolve("codi-helper-999-broken.apk"), new byte[] {1, 2, 3});
    Files.write(dir.resolve("download-1.part"), new byte[] {1});
    var restarted = downloads(114);

    // when
    restarted.refreshIfDue(); // 첫 시도는 실패(새 릴리스 없음)

    // then
    assertThat(restarted.current().orElseThrow().versionCode()).isEqualTo(114);
    assertThat(dir.resolve("codi-helper-999-broken.apk")).doesNotExist();
    assertThat(dir.resolve("download-1.part")).doesNotExist();
  }

  @Test
  void givenStreamOverLimit_whenCopying_thenStoppedWithError() throws Exception {
    // given
    Path target = dir.resolve("x.part");

    // when / then
    assertThat(HelperDownloads.copyCapped(new ByteArrayInputStream(new byte[100]), target, 100)).isEqualTo(100);
    assertThatThrownBy(() -> HelperDownloads.copyCapped(new ByteArrayInputStream(new byte[101]), target, 100))
        .isInstanceOf(IOException.class);
  }

  @Test
  void givenDisabled_whenAskingCurrent_thenEmptyAndNothingFetched() throws Exception {
    // given
    var downloads = new HelperDownloads(false, (t, m) -> fetches++, dir, helperKey.certSha256(), 114, EVERY, GAP, 100, clock);

    // when
    var current = downloads.current();
    Thread.sleep(50);

    // then
    assertThat(current).isEmpty();
    assertThat(fetches).isZero();
  }
}
