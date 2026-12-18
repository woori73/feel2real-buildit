package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class AppTopicsTest {

    private static AppTopics.App app(String pkg, String label) {
        return new AppTopics.App(pkg, pkg + ".Main", label, AppTopics.CATEGORY_UNDEFINED);
    }

    private static List<String> labels(List<AppTopics.App> apps) {
        List<String> out = new ArrayList<>();
        for (AppTopics.App a : apps) out.add(a.label);
        return out;
    }

    @Test
    public void givenCommonKoreanApps_whenClassify_thenEachGoesToItsTopic() {
        // given
        String[][] cases = {
            {"kr.co.feel2real.codi", "코디", AppTopics.AI},
            {"com.anthropic.claude", "Claude", AppTopics.AI},
            {"com.samsung.android.bixby.agent", "빅스비", AppTopics.AI},
            {"com.kakao.talk", "카카오톡", AppTopics.CHAT},
            {"com.kakaobank.channel", "카카오뱅크", AppTopics.MONEY},
            {"viva.republica.toss", "토스", AppTopics.MONEY},
            {"com.coupang.mobile", "쿠팡", AppTopics.SHOP},
            {"com.coupang.mobile.eats", "쿠팡이츠", AppTopics.LIFE},
            {"com.ebay.kr.gmarket", "G마켓", AppTopics.SHOP},
            {"com.elevenst", "11번가", AppTopics.SHOP},
            {"com.sampleapp", "배달의민족", AppTopics.LIFE},
            {"com.skt.tmap.ku", "티맵", AppTopics.MAP},
            {"net.daum.android.map", "카카오맵", AppTopics.MAP},
            {"com.nhn.android.nmap", "네이버 지도", AppTopics.MAP},
            {"com.google.android.apps.maps", "지도", AppTopics.MAP},
            {"com.google.android.youtube", "YouTube", AppTopics.MEDIA},
            {"com.netflix.mediaclient", "넷플릭스", AppTopics.MEDIA},
            {"com.sec.android.gallery3d", "갤러리", AppTopics.MEDIA},
            {"com.sec.android.app.camera", "카메라", AppTopics.MEDIA},
            {"com.android.settings", "설정", AppTopics.TOOLS},
            {"com.samsung.android.calendar", "캘린더", AppTopics.WORK},
            {"com.nhn.android.search", "네이버", AppTopics.LIFE},
        };
        for (String[] c : cases) {
            // when
            String topic = AppTopics.classify(c[0], c[1], AppTopics.CATEGORY_UNDEFINED);
            // then
            assertEquals(c[0], c[2], topic);
        }
    }

    @Test
    public void givenUnknownPackageWithBankLabel_whenClassify_thenFinanceByLabel() {
        // given
        String pkg = "kr.example.smartapp";
        // when
        String topic = AppTopics.classify(pkg, "OO은행 스마트뱅킹", AppTopics.CATEGORY_UNDEFINED);
        // then
        assertEquals(AppTopics.MONEY, topic);
    }

    @Test
    public void givenUnknownPackageWordCard_whenClassify_thenFinanceByPackageWord() {
        // when
        String topic = AppTopics.classify("kr.example.mycard.app", "My", AppTopics.CATEGORY_UNDEFINED);
        // then
        assertEquals(AppTopics.MONEY, topic);
    }

    @Test
    public void givenUnknownAppWithSystemCategory_whenClassify_thenCategoryDecides() {
        // given / when / then
        assertEquals(AppTopics.GAME, AppTopics.classify("kr.example.a", "별", AppTopics.CATEGORY_GAME));
        assertEquals(AppTopics.MEDIA, AppTopics.classify("kr.example.b", "별", AppTopics.CATEGORY_AUDIO));
        assertEquals(AppTopics.CHAT, AppTopics.classify("kr.example.c", "별", AppTopics.CATEGORY_SOCIAL));
        assertEquals(AppTopics.LIFE, AppTopics.classify("kr.example.d", "별", AppTopics.CATEGORY_NEWS));
        assertEquals(AppTopics.MAP, AppTopics.classify("kr.example.e", "별", AppTopics.CATEGORY_MAPS));
        assertEquals(AppTopics.WORK, AppTopics.classify("kr.example.f", "별", AppTopics.CATEGORY_PRODUCTIVITY));
    }

    @Test
    public void givenNothingKnown_whenClassify_thenEtc() {
        // when
        String topic = AppTopics.classify("kr.example.zzz", "별", AppTopics.CATEGORY_UNDEFINED);
        // then
        assertEquals(AppTopics.ETC, topic);
    }

    @Test
    public void givenMixedApps_whenArrange_thenTopicsInFixedOrderAndEmptyTopicsSkipped() {
        // given
        List<AppTopics.App> apps = Arrays.asList(
            app("com.android.settings", "설정"),
            app("com.kakao.talk", "카카오톡"),
            app("com.openai.chatgpt", "ChatGPT"),
            app("viva.republica.toss", "토스"));
        // when
        Map<String, List<AppTopics.App>> arranged = AppTopics.arrange(apps, new HashMap<>());
        // then
        assertEquals(Arrays.asList(AppTopics.AI, AppTopics.CHAT, AppTopics.MONEY, AppTopics.TOOLS),
            new ArrayList<>(arranged.keySet()));
    }

    @Test
    public void givenAiApps_whenArrange_thenCodiFirstThenKnownOrderThenOthersByLabel() {
        // given
        List<AppTopics.App> apps = Arrays.asList(
            app("com.wrtn.app", "뤼튼"),
            app("com.openai.chatgpt", "ChatGPT"),
            app("com.anthropic.claude", "Claude"),
            app("kr.co.feel2real.codi", "코디"),
            app("com.google.android.apps.bard", "Gemini"));
        // when
        List<AppTopics.App> ai = AppTopics.arrange(apps, null).get(AppTopics.AI);
        // then
        assertEquals(Arrays.asList("코디", "Claude", "ChatGPT", "Gemini", "뤼튼"), labels(ai));
    }

    @Test
    public void givenSameTopic_whenArrange_thenKoreanLabelOrder() {
        // given
        List<AppTopics.App> apps = Arrays.asList(
            app("com.shinhan.sbanking", "신한 SOL뱅크"),
            app("com.kbstar.kbbank", "KB스타뱅킹"),
            app("viva.republica.toss", "토스"),
            app("com.kakaobank.channel", "카카오뱅크"));
        // when
        List<AppTopics.App> money = AppTopics.arrange(apps, null).get(AppTopics.MONEY);
        // then
        assertEquals(Arrays.asList("KB스타뱅킹", "신한 SOL뱅크", "카카오뱅크", "토스"), labels(money));
    }

    @Test
    public void givenSameAppsTwice_whenArrangeInDifferentInputOrder_thenSameLayout() {
        // given
        List<AppTopics.App> a = Arrays.asList(app("com.kakao.talk", "카카오톡"), app("com.whatsapp", "WhatsApp"),
            app("com.coupang.mobile", "쿠팡"));
        List<AppTopics.App> b = Arrays.asList(app("com.coupang.mobile", "쿠팡"), app("com.kakao.talk", "카카오톡"),
            app("com.whatsapp", "WhatsApp"));
        // when
        Map<String, List<AppTopics.App>> first = AppTopics.arrange(a, null);
        Map<String, List<AppTopics.App>> second = AppTopics.arrange(b, null);
        // then
        assertEquals(first.keySet(), second.keySet());
        for (String topic : first.keySet()) assertEquals(labels(first.get(topic)), labels(second.get(topic)));
    }

    @Test
    public void givenUserMovedApp_whenArrange_thenOverrideWins() {
        // given
        Map<String, String> overrides = new HashMap<>();
        overrides.put("com.kakao.talk", AppTopics.WORK);
        // when
        Map<String, List<AppTopics.App>> arranged = AppTopics.arrange(
            Arrays.asList(app("com.kakao.talk", "카카오톡")), overrides);
        // then
        assertEquals(Arrays.asList(AppTopics.WORK), new ArrayList<>(arranged.keySet()));
    }

    @Test
    public void givenOverrideToUnknownTopic_whenTopicOf_thenFallsBackToRules() {
        // given
        Map<String, String> overrides = new HashMap<>();
        overrides.put("com.kakao.talk", "없는 주제");
        // when
        String topic = AppTopics.topicOf(app("com.kakao.talk", "카카오톡"), overrides);
        // then
        assertEquals(AppTopics.CHAT, topic);
    }

    @Test
    public void givenOverrides_whenFormatThenParse_thenRoundTripAndBrokenLinesDropped() {
        // given
        Map<String, String> overrides = new LinkedHashMap<>();
        overrides.put("com.kakao.talk", AppTopics.WORK);
        overrides.put("com.coupang.mobile", AppTopics.LIFE);
        // when
        String raw = AppTopics.formatOverrides(overrides);
        Map<String, String> parsed = AppTopics.parseOverrides(raw + "\nbroken line\ncom.x\t없는 주제");
        // then
        assertEquals(overrides, parsed);
    }

    @Test
    public void givenNoSavedOverrides_whenParse_thenEmpty() {
        // when / then
        assertTrue(AppTopics.parseOverrides(null).isEmpty());
        assertTrue(AppTopics.parseOverrides("").isEmpty());
    }

    @Test
    public void givenMuseBirdAndPickle_whenClassify_thenAiAssistantNotLife() {
        // given: 뮤즈·네이버 버드·피클(원장 2026-12-18 「AI 비서」에 넣기)
        String[] pkgs = {"com.facebook.aura", "com.naver.nep", "com.pickle.client"};

        // when / then: 네이버·페이스북 묶음 규칙보다 먼저 AI 비서로 간다
        for (String pkg : pkgs) {
            assertEquals(pkg, AppTopics.AI, AppTopics.classify(pkg, "비서", AppTopics.CATEGORY_UNDEFINED));
        }
    }

  @Test
  public void givenMovedByUserOrCodi_whenUserMoved_thenOnlyUserMarked() {
    // given: 카카오톡은 원장님이, 버드는 코디 손이 옮김(원장 2026-12-19)
    java.util.Map<String, String> moved = new java.util.HashMap<>();
    moved.put("com.kakao.talk", AppTopics.AI);
    moved.put("com.naver.nep", AppTopics.AI);
    java.util.Set<String> byCodi = AppTopics.parsePackages(AppTopics.formatPackages(java.util.Set.of("com.naver.nep")));
    // when / then
    org.junit.Assert.assertTrue(AppTopics.userMoved("com.kakao.talk", moved, byCodi));
    org.junit.Assert.assertFalse(AppTopics.userMoved("com.naver.nep", moved, byCodi));
    org.junit.Assert.assertFalse(AppTopics.userMoved("com.whatsapp", moved, byCodi));
  }

  @Test
  public void givenUserMovedApp_whenCellDescription_thenMarked() {
    // given / when / then
    org.junit.Assert.assertEquals("카카오톡, 직접 옮김", AppTopics.cellDescription("카카오톡", true));
    org.junit.Assert.assertEquals("버드", AppTopics.cellDescription("버드", false));
  }
}
