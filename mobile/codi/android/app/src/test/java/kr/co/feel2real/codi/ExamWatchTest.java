package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class ExamWatchTest {

  @Test
  public void givenPhoneHotspotNames_whenWifiKind_thenHotspot() {
    // given / when / then
    assertEquals("hotspot", ExamWatch.wifiKind("홍길동의 iPhone"));
    assertEquals("hotspot", ExamWatch.wifiKind("Galaxy S24 1A2B"));
    assertEquals("hotspot", ExamWatch.wifiKind("AndroidAP_5521"));
    assertEquals("hotspot", ExamWatch.wifiKind("DIRECT-ab-Phone"));
  }

  @Test
  public void givenRouterOrHidden_whenWifiKind_thenRouterOrHidden() {
    // given / when / then
    assertEquals("router", ExamWatch.wifiKind("KT_GiGA_5G_1234"));
    assertEquals("hidden", ExamWatch.wifiKind(""));
    assertEquals("hidden", ExamWatch.wifiKind(null));
  }

  @Test
  public void givenMetaCompanyOrService_whenBleKind_thenGlasses() {
    // given / when / then
    assertEquals("glasses", ExamWatch.bleKind(Collections.singletonList(0x01AB), null));
    assertEquals("glasses", ExamWatch.bleKind(null, Collections.singletonList("0000FD5F-0000-1000-8000-00805F9B34FB")));
    assertEquals("other", ExamWatch.bleKind(Collections.singletonList(0x004C), Arrays.asList("0000180f-0000-1000-8000-00805f9b34fb")));
  }

  @Test
  public void givenSameRawDifferentSalt_whenAnonId_thenStableWithinSaltOnly() {
    // given
    String raw = "AA:BB:CC:DD:EE:FF";
    // when
    String a = ExamWatch.anonId("s1", raw);
    // then: 같은 감시 안에서는 같고, 원래 주소가 드러나지 않으며, 감시가 바뀌면 달라짐
    assertEquals(a, ExamWatch.anonId("s1", raw));
    assertEquals(10, a.length());
    assertNotEquals(a, ExamWatch.anonId("s2", raw));
  }

  @Test
  public void givenSdkLevels_whenNeededAliases_thenMatchAndroidRules() {
    // given / when / then
    assertEquals(Collections.singletonList("location"), ExamWatch.neededAliases(30));
    assertEquals(Arrays.asList("btscan", "location"), ExamWatch.neededAliases(32));
    assertEquals(Arrays.asList("btscan", "wifiscan"), ExamWatch.neededAliases(34));
  }
}
