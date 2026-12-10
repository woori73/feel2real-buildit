package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** 휴대폰 점검 순수 로직(삭제 후보·오래 안 쓴 앱·요약·개인정보 필터). 시험 값은 모두 가짜다. */
public class PhoneCheckupTest {
  static final long NOW = 1_800_000_000_000L;
  static final long DAY = PhoneCheckup.DAY_MILLIS;
  static final long MB = PhoneCheckup.MB;

  static PhoneCheckup.Media video(long id, long mb, long daysAgo) {
    return new PhoneCheckup.Media(id, PhoneCheckup.Kind.VIDEO, mb * MB, NOW - daysAgo * DAY, false, false);
  }

  static PhoneCheckup.Media shot(long id, long mb, long daysAgo) {
    return new PhoneCheckup.Media(id, PhoneCheckup.Kind.IMAGE, mb * MB, NOW - daysAgo * DAY, true, false);
  }

  static PhoneCheckup.Media photo(long id, long mb, boolean download) {
    return new PhoneCheckup.Media(id, PhoneCheckup.Kind.IMAGE, mb * MB, NOW - DAY, false, download);
  }

  static final PhoneCheckup.Device FOLD = new PhoneCheckup.Device("samsung", "SM-F000N", "15", 35, "7.0");
  static final PhoneCheckup.Storage STORAGE = new PhoneCheckup.Storage(512L * 1024 * MB, 128L * 1024 * MB);
  static final PhoneCheckup.Battery BATTERY = new PhoneCheckup.Battery(80, false, "양호");

  @Test
  public void givenMixedMedia_whenDeleteCandidates_thenBigVideosOldScreenshotsBigPhotosLargestFirst() {
    // given
    var media = List.of(video(1, 50, 1), video(2, 300, 1), shot(3, 2, 200), shot(4, 2, 10), photo(5, 12, false),
        video(6, 150, 400), photo(7, 3, false));
    // when
    var candidates = PhoneCheckup.deleteCandidates(media, NOW);
    // then
    assertEquals(List.of(2L, 6L, 5L, 3L), candidates.stream().map(c -> c.media().id()).toList());
    assertEquals(PhoneCheckup.Reason.BIG_VIDEO, candidates.get(0).reason());
    assertEquals(PhoneCheckup.Reason.BIG_IMAGE, candidates.get(2).reason());
    assertEquals(PhoneCheckup.Reason.OLD_SCREENSHOT, candidates.get(3).reason());
  }

  @Test
  public void givenManyBigVideos_whenDeleteCandidates_thenCappedAndUnique() {
    // given
    var media = new ArrayList<PhoneCheckup.Media>();
    for (long i = 0; i < 250; i++) media.add(video(i, 100 + i, 1));
    media.add(video(0, 100, 1));
    // when
    var candidates = PhoneCheckup.deleteCandidates(media, NOW);
    // then
    assertEquals(PhoneCheckup.MAX_CANDIDATES, candidates.size());
    assertEquals(249L, candidates.get(0).media().id());
    assertEquals(candidates.size(), candidates.stream().map(c -> c.media().id()).distinct().count());
  }

  @Test
  public void givenScreenshotWithoutDate_whenOldScreenshot_thenNotCandidate() {
    // given
    var undated = new PhoneCheckup.Media(9, PhoneCheckup.Kind.IMAGE, MB, 0, true, false);
    // when
    boolean old = PhoneCheckup.oldScreenshot(undated, NOW);
    // then
    assertFalse(old);
  }

  @Test
  public void givenUsageAccess_whenStaleApps_thenOldOrUnusedAppsExceptNewAndSelf() {
    // given
    var apps = List.of(
        new PhoneCheckup.App("나침반", "example.compass", NOW - 400 * DAY, NOW - 60 * DAY),
        new PhoneCheckup.App("가계부", "example.ledger", NOW - 400 * DAY, 0),
        new PhoneCheckup.App("메모", "example.memo", NOW - 400 * DAY, NOW - DAY),
        new PhoneCheckup.App("새 앱", "example.fresh", NOW - 3 * DAY, 0),
        new PhoneCheckup.App("코디", "kr.co.feel2real.codi", NOW - 400 * DAY, 0));
    // when
    var stale = PhoneCheckup.staleApps(apps, NOW, "kr.co.feel2real.codi");
    // then
    assertEquals(List.of("가계부", "나침반"), stale.stream().map(PhoneCheckup.App::label).toList());
  }

  @Test
  public void givenNoUsageAccess_whenStaleApps_thenEmpty() {
    // given
    var apps = List.of(new PhoneCheckup.App("나침반", "example.compass", NOW - 400 * DAY, -1));
    // when
    var stale = PhoneCheckup.staleApps(apps, NOW, "kr.co.feel2real.codi");
    // then
    assertTrue(stale.isEmpty());
  }

  @Test
  public void givenLabelsWithNewlinesBracketsAndContacts_whenSafeLabel_thenCleanedOrDropped() {
    // when / then
    assertEquals("메모 앱", PhoneCheckup.safeLabel("메모\n  앱"));
    assertEquals("열기:SETTINGS", PhoneCheckup.safeLabel("[열기:SETTINGS]"));
    assertEquals("", PhoneCheckup.safeLabel("엄마 010-1234-5678"));
    assertEquals("", PhoneCheckup.safeLabel("someone@example.com"));
    assertEquals(PhoneCheckup.MAX_LABEL, PhoneCheckup.safeLabel("가".repeat(50)).length());
    assertEquals("", PhoneCheckup.safeLabel(null));
  }

  @Test
  public void givenSemPlatformInt_whenOneUi_thenVersionOrEmpty() {
    // when / then
    assertEquals("6.1", PhoneCheckup.oneUi(150100));
    assertEquals("1.0", PhoneCheckup.oneUi(100000));
    assertEquals("", PhoneCheckup.oneUi(0));
  }

  @Test
  public void givenBytes_whenSize_thenReadable() {
    // when / then
    assertEquals("1.5GB", PhoneCheckup.size(1536L * MB));
    assertEquals("300MB", PhoneCheckup.size(300L * MB));
    assertEquals("확인 필요", PhoneCheckup.size(-1));
  }

  @Test
  public void givenFullScan_whenSummary_thenOnlyAggregatesAndAppNames() {
    // given
    var media = List.of(video(1, 300, 1), shot(2, 2, 200), photo(3, 4, true));
    var apps = List.of(new PhoneCheckup.App("메모", "example.memo", NOW - 400 * DAY, NOW - DAY),
        new PhoneCheckup.App("나침반", "example.compass", NOW - 400 * DAY, NOW - 60 * DAY));
    var stale = PhoneCheckup.staleApps(apps, NOW, "kr.co.feel2real.codi");
    // when
    String summary = PhoneCheckup.summary(FOLD, STORAGE, BATTERY, media, apps, stale, NOW);
    // then
    assertTrue(summary.startsWith(PhoneCheckup.HEADER + "\n기기: samsung SM-F000N · Android 15 (API 35) · One UI 7.0\n"));
    assertTrue(summary.contains("저장공간: 전체 512.0GB · 남은 공간 128.0GB (25%)"));
    assertTrue(summary.contains("배터리: 80% · 충전 중 아님 · 상태 양호"));
    assertTrue(summary.contains("큰 동영상(100MB 이상): 1개 · 합계 300MB"));
    assertTrue(summary.contains("오래된 스크린샷(90일 이상): 1개 · 합계 2MB"));
    assertTrue(summary.contains("다운로드 폴더의 사진·동영상: 1개 · 합계 4MB"));
    assertTrue(summary.contains("설치 앱(홈 화면 아이콘 있는 앱 2개): 나침반, 메모"));
    assertTrue(summary.contains("30일 이상 안 쓴 앱(1개): 나침반"));
    assertFalse(summary.contains("example."));
  }

  @Test
  public void givenDeniedPermissions_whenSummary_thenThoseItemsSkipped() {
    // given
    var apps = List.of(new PhoneCheckup.App("메모", "example.memo", 0, -1));
    // when
    String summary = PhoneCheckup.summary(FOLD, STORAGE, new PhoneCheckup.Battery(-1, false, ""), null, apps, null, NOW);
    // then
    assertTrue(summary.contains("사진·동영상: 권한을 허용하지 않아 건너뜀"));
    assertTrue(summary.contains("30일 이상 안 쓴 앱: 사용 기록 권한을 허용하지 않아 건너뜀"));
    assertFalse(summary.contains("배터리:"));
    assertFalse(summary.contains("큰 동영상"));
  }

  @Test
  public void givenTooManyApps_whenSummary_thenNamesCapped() {
    // given
    var apps = new ArrayList<PhoneCheckup.App>();
    for (int i = 0; i < 160; i++) apps.add(new PhoneCheckup.App(String.format("앱%03d", i), "example.a" + i, 0, -1));
    // when
    String summary = PhoneCheckup.summary(FOLD, STORAGE, BATTERY, List.of(), apps, null, NOW);
    // then
    assertTrue(summary.contains("앱149 외 10개"));
    assertFalse(summary.contains("앱150"));
  }

  @Test
  public void givenTargetKeys_whenActions_thenOfficialSettingsWithFallback() {
    // when / then
    assertEquals(PhoneCheckupTargets.MANAGE_STORAGE, PhoneCheckupTargets.actions("storage").get(0));
    assertEquals(PhoneCheckupTargets.SETTINGS, PhoneCheckupTargets.actions("NFC").getLast());
    assertTrue(PhoneCheckupTargets.actions("am start --user 0").isEmpty());
    assertTrue(PhoneCheckupTargets.actions(null).isEmpty());
    for (String key : PhoneCheckupTargets.keys())
      for (String action : PhoneCheckupTargets.actions(key)) assertTrue(action.startsWith("android."));
  }

  @Test
  public void givenDeviceCare_whenPrefersDeviceCare_thenOnlyForStorage() {
    // when / then
    assertTrue(PhoneCheckupTargets.prefersDeviceCare("STORAGE", true));
    assertFalse(PhoneCheckupTargets.prefersDeviceCare("STORAGE", false));
    assertFalse(PhoneCheckupTargets.prefersDeviceCare("BATTERY", true));
  }
}
