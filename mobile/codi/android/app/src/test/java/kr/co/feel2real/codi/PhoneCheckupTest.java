package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** 휴대폰 점검 순수 로직(오래 안 쓴 앱·요약·개인정보 필터·열기 키). 시험 값은 모두 가짜다. */
public class PhoneCheckupTest {
  static final long NOW = 1_800_000_000_000L;
  static final long DAY = PhoneCheckup.DAY_MILLIS;
  static final long MB = PhoneCheckup.MB;

  static final PhoneCheckup.Device FOLD = new PhoneCheckup.Device("samsung", "SM-F000N", "15", 35, "7.0");
  static final PhoneCheckup.Storage STORAGE = new PhoneCheckup.Storage(512L * 1024 * MB, 128L * 1024 * MB);
  static final PhoneCheckup.Battery BATTERY = new PhoneCheckup.Battery(80, false, "양호");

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
  public void givenFullScan_whenSummary_thenOnlyDeviceStorageBatteryAndAppNames() {
    // given
    var apps = List.of(new PhoneCheckup.App("메모", "example.memo", NOW - 400 * DAY, NOW - DAY),
        new PhoneCheckup.App("나침반", "example.compass", NOW - 400 * DAY, NOW - 60 * DAY));
    var stale = PhoneCheckup.staleApps(apps, NOW, "kr.co.feel2real.codi");
    // when
    String summary = PhoneCheckup.summary(FOLD, STORAGE, BATTERY, apps, stale);
    // then
    assertEquals(String.join("\n", PhoneCheckup.HEADER,
        "기기: samsung SM-F000N · Android 15 (API 35) · One UI 7.0",
        "저장공간: 전체 512.0GB · 남은 공간 128.0GB (25%)",
        "배터리: 80% · 충전 중 아님 · 상태 양호",
        "설치 앱(홈 화면 아이콘 있는 앱 2개): 나침반, 메모",
        "30일 이상 안 쓴 앱(1개): 나침반"), summary);
    assertFalse(summary.contains("example."));
  }

  @Test
  public void givenNoUsageAccessAndUnknownBattery_whenSummary_thenThoseItemsSkipped() {
    // given
    var apps = List.of(new PhoneCheckup.App("메모", "example.memo", 0, -1));
    // when
    String summary = PhoneCheckup.summary(FOLD, STORAGE, new PhoneCheckup.Battery(-1, false, ""), apps, null);
    // then
    assertTrue(summary.contains("30일 이상 안 쓴 앱: 사용 기록 권한을 허용하지 않아 건너뜀"));
    assertFalse(summary.contains("배터리:"));
    assertFalse(summary.contains("사진"));
  }

  @Test
  public void givenTooManyApps_whenSummary_thenNamesCapped() {
    // given
    var apps = new ArrayList<PhoneCheckup.App>();
    for (int i = 0; i < 160; i++) apps.add(new PhoneCheckup.App(String.format("앱%03d", i), "example.a" + i, 0, -1));
    // when
    String summary = PhoneCheckup.summary(FOLD, STORAGE, BATTERY, apps, null);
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
