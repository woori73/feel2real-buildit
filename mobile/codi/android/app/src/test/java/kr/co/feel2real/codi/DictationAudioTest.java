package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class DictationAudioTest {

    private static byte[] samples(int count, short value) {
        byte[] pcm = new byte[count * 2];
        for (int i = 0; i < count; i++) {
            pcm[i * 2] = (byte) value;
            pcm[i * 2 + 1] = (byte) (value >> 8);
        }
        return pcm;
    }

    @Test
    public void givenRecordedSpeech_whenWav_thenHeaderDescribes16kMonoPcm() {
        // given
        DictationAudio audio = new DictationAudio();
        byte[] pcm = samples(1600, (short) 1200);
        audio.add(pcm, pcm.length);
        // when
        byte[] wav = audio.wav();
        // then
        assertEquals(44 + pcm.length, wav.length);
        assertEquals("RIFF", new String(wav, 0, 4));
        assertEquals("WAVE", new String(wav, 8, 4));
        assertEquals("data", new String(wav, 36, 4));
        assertEquals(16000, (wav[24] & 0xff) | (wav[25] & 0xff) << 8 | (wav[26] & 0xff) << 16);
        assertEquals(pcm.length, (wav[40] & 0xff) | (wav[41] & 0xff) << 8 | (wav[42] & 0xff) << 16);
        assertEquals(pcm[0], wav[44]);
    }

    @Test
    public void givenNothingOrMoreThanThreeMinutes_whenWav_thenNoAudioIsSent() {
        // given
        DictationAudio empty = new DictationAudio();
        DictationAudio tooLong = new DictationAudio();
        byte[] second = samples(DictationAudio.RATE, (short) 100);
        for (int i = 0; i <= 180; i++) tooLong.add(second, second.length);
        // when / then
        assertNull(empty.wav());
        assertNull(tooLong.wav());
    }

    @Test
    public void givenRecognizerRestarted_whenNextRunAttaches_thenItGetsTheGapAudioFirst() {
        // given: the first run heard 1s, then 0.2s passed before the next run attached
        DictationAudio audio = new DictationAudio();
        assertNull(audio.attached());
        byte[] first = samples(DictationAudio.RATE, (short) 10);
        audio.add(first, first.length);
        audio.detached();
        byte[] gap = samples(DictationAudio.RATE / 5, (short) 20);
        audio.add(gap, gap.length);
        // when
        byte[] backlog = audio.attached();
        // then
        assertArrayEquals(gap, backlog);
        assertNull(audio.attached());
    }

    @Test
    public void givenLongGap_whenNextRunAttaches_thenOnlyTheLastSecondAndAHalfIsReplayed() {
        // given
        DictationAudio audio = new DictationAudio();
        audio.detached();
        byte[] gap = samples(DictationAudio.RATE * 4, (short) 30);
        audio.add(gap, gap.length);
        // when
        byte[] backlog = audio.attached();
        // then
        assertEquals(DictationAudio.BACKLOG_BYTES, backlog.length);
    }

    @Test
    public void givenRecognizerHeardNothing_whenRecordingHadSpeech_thenRecognizerIsDeaf() {
        // given
        DictationAudio audio = new DictationAudio();
        audio.attached();
        byte[] loud = samples(160, (short) -8000);
        audio.add(loud, loud.length);
        // when / then
        assertEquals(8000, audio.runPeak());
        assertTrue(DictationAudio.recognizerDeaf(true, audio.runPeak()));
        assertFalse(DictationAudio.recognizerDeaf(false, audio.runPeak()));
        assertFalse(DictationAudio.recognizerDeaf(true, 500));
    }
}
