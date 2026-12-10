package kr.co.feel2real.codi;

import java.util.List;
import java.util.Map;

/**
 * 코디 설명의 [열기] 버튼이 여는 화면. 키는 서버 CodiPhoneCheckup.TARGETS 와 같아야 한다.
 *
 * <p>모두 Android 공식 설정 intent action(Settings.ACTION_* 등)의 값이다. 목록 밖의 키는 열지 않는다. 화면이 없는 기기를 위해 키마다
 * 대신 열 화면 순서를 둔다(마지막은 설정 첫 화면).
 */
final class PhoneCheckupTargets {
  private PhoneCheckupTargets() {}

  static final String SETTINGS = "android.settings.SETTINGS";
  /** StorageManager.ACTION_MANAGE_STORAGE (API 25+). */
  static final String MANAGE_STORAGE = "android.os.storage.action.MANAGE_STORAGE";
  static final String INTERNAL_STORAGE = "android.settings.INTERNAL_STORAGE_SETTINGS";
  /** 삼성 디바이스 케어(설치돼 있으면 저장공간 정리를 이 화면으로). */
  static final String DEVICE_CARE_PACKAGE = "com.samsung.android.lool";
  static final String DEVICE_CARE_ACTION = "com.samsung.android.sm.ACTION_DASHBOARD";

  private static final Map<String, List<String>> ACTIONS = Map.ofEntries(
      Map.entry("STORAGE", List.of(MANAGE_STORAGE, INTERNAL_STORAGE, SETTINGS)),
      Map.entry("BATTERY", List.of("android.intent.action.POWER_USAGE_SUMMARY", "android.settings.BATTERY_SAVER_SETTINGS", SETTINGS)),
      Map.entry("DISPLAY", List.of("android.settings.DISPLAY_SETTINGS", SETTINGS)),
      Map.entry("NIGHT_LIGHT", List.of("android.settings.NIGHT_DISPLAY_SETTINGS", "android.settings.DISPLAY_SETTINGS", SETTINGS)),
      Map.entry("SOUND", List.of("android.settings.SOUND_SETTINGS", SETTINGS)),
      Map.entry("WIFI", List.of("android.settings.WIFI_SETTINGS", SETTINGS)),
      Map.entry("BLUETOOTH", List.of("android.settings.BLUETOOTH_SETTINGS", SETTINGS)),
      Map.entry("NFC", List.of("android.settings.NFC_SETTINGS", "android.settings.WIRELESS_SETTINGS", SETTINGS)),
      Map.entry("CONNECTIONS", List.of("android.settings.WIRELESS_SETTINGS", SETTINGS)),
      Map.entry("DATA_USAGE", List.of("android.settings.DATA_USAGE_SETTINGS", "android.settings.WIRELESS_SETTINGS", SETTINGS)),
      Map.entry("CAST", List.of("android.settings.CAST_SETTINGS", SETTINGS)),
      Map.entry("LOCATION", List.of("android.settings.LOCATION_SOURCE_SETTINGS", SETTINGS)),
      Map.entry("SECURITY", List.of("android.settings.SECURITY_SETTINGS", SETTINGS)),
      Map.entry("PRIVACY", List.of("android.settings.PRIVACY_SETTINGS", SETTINGS)),
      Map.entry("ACCESSIBILITY", List.of("android.settings.ACCESSIBILITY_SETTINGS", SETTINGS)),
      Map.entry("NOTIFICATIONS", List.of("android.settings.ALL_APPS_NOTIFICATION_SETTINGS", "android.settings.APPLICATION_SETTINGS", SETTINGS)),
      Map.entry("APPS", List.of("android.settings.APPLICATION_SETTINGS", SETTINGS)),
      Map.entry("DEFAULT_APPS", List.of("android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "android.settings.APPLICATION_SETTINGS", SETTINGS)),
      Map.entry("LANGUAGE", List.of("android.settings.LOCALE_SETTINGS", SETTINGS)),
      Map.entry("DATE", List.of("android.settings.DATE_SETTINGS", SETTINGS)),
      Map.entry("DEVICE_INFO", List.of("android.settings.DEVICE_INFO_SETTINGS", SETTINGS)),
      Map.entry("USAGE_ACCESS", List.of("android.settings.USAGE_ACCESS_SETTINGS", SETTINGS)),
      Map.entry("SETTINGS", List.of(SETTINGS)));

  /** 키(대소문자 무시)에 맞는 action 들을 먼저 열 순서대로. 모르는 키는 빈 목록. */
  static List<String> actions(String key) {
    if (key == null) return List.of();
    return ACTIONS.getOrDefault(key.strip().toUpperCase(java.util.Locale.ROOT), List.of());
  }

  /** 저장공간 정리: 삼성 디바이스 케어가 있으면 그 화면을 먼저 열어 본다. */
  static boolean prefersDeviceCare(String key, boolean deviceCareInstalled) {
    return deviceCareInstalled && "STORAGE".equalsIgnoreCase(key == null ? "" : key.strip());
  }

  static java.util.Set<String> keys() { return ACTIONS.keySet(); }
}
