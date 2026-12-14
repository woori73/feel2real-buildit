package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class MorningBriefTest {

    @Test
    public void givenMissingOrBrokenTime_whenNormalizing_thenDefaultSevenThirty() {
        // given / when / then
        assertEquals("07:30", MorningBrief.normalizeTime(null));
        assertEquals("07:30", MorningBrief.normalizeTime("25:00"));
        assertEquals("07:05", MorningBrief.normalizeTime("7:05"));
        assertEquals("21:45", MorningBrief.normalizeTime(" 21:45 "));
    }

    @Test
    public void givenTimeLaterToday_whenScheduling_thenWaitsUntilToday() {
        // given: 06:00:00
        // when
        long delay = MorningBrief.delayMillis(6, 0, 0, "07:30");
        // then
        assertEquals(90L * 60 * 1000, delay);
    }

    @Test
    public void givenTimeAlreadyPassed_whenScheduling_thenWaitsUntilTomorrow() {
        // given: 07:30:00 exactly and 08:00:00
        // when
        long atTime = MorningBrief.delayMillis(7, 30, 0, "07:30");
        long after = MorningBrief.delayMillis(8, 0, 0, "07:30");
        // then
        assertEquals(24L * 60 * 60 * 1000, atTime);
        assertEquals(23L * 60 * 60 * 1000 + 30L * 60 * 1000, after);
    }

    @Test
    public void givenPhoneEvents_whenMakingCalendarLine_thenCountTimeAndShortTitleStayInOneLine() {
        // given / when
        String line = MorningBrief.calendarLine(2, 10, 0, "치과 예약");
        String allDay = MorningBrief.calendarLine(1, -1, -1, "가족 생일");
        // then
        assertEquals("오늘 휴대폰 일정이 2개 있어요. 첫 일정 오전 10시 치과 예약", line);
        assertEquals("오늘 휴대폰 일정이 1개 있어요. 첫 일정 가족 생일", allDay);
        assertEquals("", MorningBrief.calendarLine(0, 9, 0, "없음"));
    }

    @Test
    public void givenServerBriefAndCalendar_whenComposing_thenCalendarFirstAndAtMostFiveLines() {
        // given
        List<String> server = Arrays.asList("첫 수업은 오후 4시 중2반이에요.", "제가 만든 초안 2건이 승인을 기다리고 있어요.",
            "채점 기다리는 답지가 3건 있어요. 먼저 볼까요?", "이번 달 수납 확인할 곳이 1건 있어요.", "넘치는 줄", "");
        // when
        MorningBrief.Note note = MorningBrief.compose("원장님, 좋은 아침이에요. 오늘 수업이 2개 있어요.", server,
            "오늘 휴대폰 일정이 1개 있어요. 첫 일정 오전 10시 치과");
        // then
        assertEquals("원장님, 좋은 아침이에요. 오늘 수업이 2개 있어요.", note.title);
        assertEquals(MorningBrief.MAX_LINES, note.lines.size());
        assertTrue(note.lines.get(0).startsWith("오늘 휴대폰 일정"));
        assertFalse(note.lines.contains("넘치는 줄"));
    }

    @Test
    public void givenServerUnavailable_whenOnlyCalendar_thenWarmFallbackTitle() {
        // given / when
        MorningBrief.Note note = MorningBrief.compose(null, List.of(), "오늘 휴대폰 일정이 1개 있어요.");
        // then
        assertEquals(MorningBrief.FALLBACK_TITLE, note.title);
        assertEquals(List.of("오늘 휴대폰 일정이 1개 있어요."), note.lines);
    }

    @Test
    public void givenNothingAtAll_whenComposing_thenNoNotification() {
        // given / when / then
        assertNull(MorningBrief.compose(null, null, ""));
    }

    @Test
    public void givenBriefingLink_whenOpening_thenGoesToCodiWithBriefingCard() {
        // given / when / then
        assertTrue(MorningBrief.isLink("codi://briefing"));
        assertFalse(MorningBrief.isLink("codi://voice"));
        assertEquals("https://feel2real.co.kr/codi?briefing=1", MorningBrief.briefingUrl("https://feel2real.co.kr"));
    }
}
