package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** 「휴대폰 알아보기」 값 만들기 검사. 패키지·이름은 공개된 기본 앱 것만 쓴다. */
public class PhoneSurveyTest {
  @Test
  public void givenSamsungSystemValue_whenOneUi_thenMajorDotMinor() {
    // given / when / then
    assertEquals("7.0", PhoneSurvey.oneUi("70000"));
    assertEquals("6.1", PhoneSurvey.oneUi("60100"));
    assertEquals("8.5", PhoneSurvey.oneUi(" 80500 "));
    assertNull(PhoneSurvey.oneUi(""));
    assertNull(PhoneSurvey.oneUi(null));
    assertNull(PhoneSurvey.oneUi("abc"));
  }

  @Test
  public void givenOneUiVersions_whenGalaxyAi_thenFromSixPointOneOnSamsungOnly() {
    // given / when / then
    assertTrue(PhoneSurvey.galaxyAi(true, "6.1"));
    assertTrue(PhoneSurvey.galaxyAi(true, "7.0"));
    assertFalse(PhoneSurvey.galaxyAi(true, "6.0"));
    assertFalse(PhoneSurvey.galaxyAi(true, null));
    assertFalse(PhoneSurvey.galaxyAi(false, "7.0"));
  }

  @Test
  public void givenManufacturerOrBrand_whenSamsung_thenCaseInsensitive() {
    // given / when / then
    assertTrue(PhoneSurvey.samsung("samsung", null));
    assertTrue(PhoneSurvey.samsung(null, "Samsung"));
    assertFalse(PhoneSurvey.samsung("Google", "google"));
  }

  @Test
  public void givenInstalledPackages_whenBuiltIns_thenOnlyPresentKeys() {
    // given
    var installed = new HashSet<>(Arrays.asList("com.samsung.android.app.notes", "com.google.android.dialer",
        "com.samsung.android.bixby.agent"));
    // when
    Map<String, Boolean> flags = PhoneSurvey.builtIns(installed, true, "7.0");
    // then
    assertEquals(Arrays.asList("samsungNotes", "phone", "bixby", "galaxyAi"), List.copyOf(flags.keySet()));
    assertFalse(flags.containsKey("gemini"));
  }

  @Test
  public void givenLauncherEntries_whenApps_thenDedupedSortedWithoutSelf() {
    // given
    var launcher = Arrays.asList(new String[] {"카카오톡", "com.kakao.talk"}, new String[] {"코디", "kr.co.feel2real.codi"},
        new String[] {"Calendar", "com.google.android.calendar"}, new String[] {"카카오톡 2", "com.kakao.talk"},
        new String[] {" ", "com.example.blank"}, new String[] {"x", ""});
    // when
    List<String[]> apps = PhoneSurvey.apps(launcher, "kr.co.feel2real.codi");
    // then
    assertEquals(3, apps.size());
    assertEquals("Calendar", apps.get(0)[0]);
    assertEquals("com.example.blank", apps.get(1)[0]);
    assertEquals("카카오톡", apps.get(2)[0]);
  }
}
