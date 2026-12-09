package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class CodiWidgetLinesTest {

    @Test
    public void givenFourServerLines_whenFetchSucceeds_thenFirstThreeNonBlankLinesShown() {
        // given
        List<String> server = Arrays.asList(" 오늘 수업 2개 ", "", "출결 기록 3건", "채점 기다리는 답지 1건", "넘치는 줄");
        // when
        List<String> lines = CodiWidgetLines.display(200, server, null);
        // then
        assertEquals(Arrays.asList("오늘 수업 2개", "출결 기록 3건", "채점 기다리는 답지 1건"), lines);
    }

    @Test
    public void givenLoggedOut_whenFetchReturns401_thenLoginHintInsteadOfCachedLines() {
        // given
        List<String> cached = List.of("오늘 수업 2개");
        // when
        List<String> lines = CodiWidgetLines.display(401, List.of(), cached);
        // then
        assertEquals(List.of(CodiWidgetLines.LOGIN), lines);
    }

    @Test
    public void givenNetworkFailure_whenCacheExists_thenKeepLastLines() {
        // given
        List<String> cached = List.of("오늘 수업 2개", "출결 기록 아직 없음");
        // when
        List<String> lines = CodiWidgetLines.display(0, List.of(), cached);
        // then
        assertEquals(cached, lines);
    }

    @Test
    public void givenNetworkFailureWithoutCache_whenDisplaying_thenOfflineHint() {
        // given / when
        List<String> lines = CodiWidgetLines.display(503, List.of(), List.of());
        // then
        assertEquals(List.of(CodiWidgetLines.OFFLINE), lines);
    }

    @Test
    public void givenEmptyServerLines_whenFetchSucceeds_thenInviteToTalk() {
        // given / when
        List<String> lines = CodiWidgetLines.display(200, List.of(" "), null);
        // then
        assertEquals(List.of(CodiWidgetLines.EMPTY), lines);
    }

    @Test
    public void givenWidgetUri_whenCheckingDeepLink_thenOnlyCodiVoiceAccepted() {
        // given / when / then
        assertTrue(CodiWidgetLines.isVoiceLink("codi://voice"));
        assertTrue(CodiWidgetLines.isVoiceLink("codi://voice?from=widget"));
        assertFalse(CodiWidgetLines.isVoiceLink("codi://voicemail"));
        assertFalse(CodiWidgetLines.isVoiceLink("https://evil.example/codi"));
        assertFalse(CodiWidgetLines.isVoiceLink(null));
    }

    @Test
    public void givenBuildAllowNavigation_whenResolvingOrigin_thenHttpsBuildHostAndVoicePath() {
        // given
        String[] staging = { "codi-staging.feel2real.co.kr" };
        // when
        String origin = CodiWidgetLines.origin(staging);
        // then
        assertEquals("https://codi-staging.feel2real.co.kr", origin);
        assertEquals("https://codi-staging.feel2real.co.kr/codi?voice=1", CodiWidgetLines.voiceUrl(origin));
    }

    @Test
    public void givenMissingOrOddHost_whenResolvingOrigin_thenProductionDefault() {
        // given / when / then
        assertEquals(CodiWidgetLines.DEFAULT_ORIGIN, CodiWidgetLines.origin(null));
        assertEquals(CodiWidgetLines.DEFAULT_ORIGIN, CodiWidgetLines.origin(new String[] { "*.example.com" }));
    }

    @Test
    public void givenAssistGestureOrAskShortcut_whenLaunched_thenVoiceConversationOpens() {
        // 기본 디지털 비서 호출(ACTION_ASSIST)
        assertTrue(CodiWidgetLines.opensVoice("android.intent.action.ASSIST", null));
        // 앱 바로가기·위젯(codi://voice)
        assertTrue(CodiWidgetLines.opensVoice("android.intent.action.VIEW", "codi://voice"));
        // 일반 실행·다른 링크는 그대로
        assertFalse(CodiWidgetLines.opensVoice("android.intent.action.MAIN", null));
        assertFalse(CodiWidgetLines.opensVoice("android.intent.action.VIEW", "https://example.com/codi"));
    }
}
