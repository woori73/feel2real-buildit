package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import android.media.AudioManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class SpeechEarconsTest {

    /** 가짜 소리 줄기: 음소거 상태와 벨소리 모드, 바꾼 기록을 남긴다. */
    private static final class FakeVolume implements SpeechEarcons.Volume {
        final Set<Integer> muted = new HashSet<>();
        final Set<Integer> refused = new HashSet<>();
        final List<String> changes = new ArrayList<>();
        int ringer = AudioManager.RINGER_MODE_NORMAL;
        // 알림 줄기를 끄면 벨소리 모드가 바뀌는 휴대폰(알림·벨소리 줄기가 묶인 기종)
        boolean notificationLinkedToRinger;

        @Override
        public boolean isMuted(int stream) {
            return muted.contains(stream);
        }

        @Override
        public void setMuted(int stream, boolean mute) {
            if (refused.contains(stream)) throw new SecurityException("Not allowed to change Do Not Disturb state");
            changes.add((mute ? "mute " : "unmute ") + stream);
            if (mute) muted.add(stream);
            else muted.remove(stream);
            if (notificationLinkedToRinger && stream == AudioManager.STREAM_NOTIFICATION)
                ringer = mute ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL;
        }

        @Override
        public int ringerMode() {
            return ringer;
        }
    }

    @Test
    public void givenDictationStarts_whenQuiet_thenToneStreamsAreMutedUntilRestore() {
        // given
        FakeVolume volume = new FakeVolume();
        SpeechEarcons earcons = new SpeechEarcons(volume);
        // when
        earcons.quiet(null);
        // then
        for (int stream : SpeechEarcons.STREAMS) assertTrue(volume.isMuted(stream));
        assertTrue(earcons.quieted());
        // when
        earcons.restore(null);
        // then
        assertTrue(volume.muted.isEmpty());
        assertFalse(earcons.quieted());
    }

    @Test
    public void givenUserMutedMusicBefore_whenRestore_thenMusicStaysMuted() {
        // given
        FakeVolume volume = new FakeVolume();
        volume.muted.add(AudioManager.STREAM_MUSIC);
        SpeechEarcons earcons = new SpeechEarcons(volume);
        // when
        earcons.quiet(null);
        earcons.restore(null);
        // then
        assertTrue(volume.isMuted(AudioManager.STREAM_MUSIC));
        assertFalse(volume.isMuted(AudioManager.STREAM_SYSTEM));
        assertFalse(volume.changes.contains("mute " + AudioManager.STREAM_MUSIC));
    }

    @Test
    public void givenRestartsInsideOneTap_whenQuietTwice_thenEachStreamMutedOnceAndRestoredOnce() {
        // given
        FakeVolume volume = new FakeVolume();
        SpeechEarcons earcons = new SpeechEarcons(volume);
        // when
        earcons.quiet(null);
        earcons.quiet(null);
        earcons.restore(null);
        earcons.restore(null);
        // then
        assertEquals(2 * SpeechEarcons.STREAMS.length, volume.changes.size());
        assertTrue(volume.muted.isEmpty());
    }

    @Test
    public void givenNotificationTiedToRinger_whenQuiet_thenRingerModeIsKept() {
        // given
        FakeVolume volume = new FakeVolume();
        volume.notificationLinkedToRinger = true;
        SpeechEarcons earcons = new SpeechEarcons(volume);
        // when
        earcons.quiet(null);
        // then
        assertEquals(AudioManager.RINGER_MODE_NORMAL, volume.ringerMode());
        assertFalse(volume.isMuted(AudioManager.STREAM_NOTIFICATION));
        assertTrue(volume.isMuted(AudioManager.STREAM_MUSIC));
        // when
        earcons.restore(null);
        // then
        assertEquals(AudioManager.RINGER_MODE_NORMAL, volume.ringerMode());
        assertTrue(volume.muted.isEmpty());
    }

    @Test
    public void givenStreamRefused_whenQuiet_thenOtherStreamsStillMutedAndNoCrash() {
        // given
        FakeVolume volume = new FakeVolume();
        volume.refused.add(AudioManager.STREAM_SYSTEM);
        SpeechEarcons earcons = new SpeechEarcons(volume);
        // when
        earcons.quiet(null);
        earcons.restore(null);
        // then
        assertTrue(volume.changes.contains("mute " + AudioManager.STREAM_MUSIC));
        assertTrue(volume.changes.contains("unmute " + AudioManager.STREAM_MUSIC));
        assertFalse(volume.isMuted(AudioManager.STREAM_SYSTEM));
        assertTrue(volume.muted.isEmpty());
    }

    @Test
    public void givenNothingQuieted_whenRestore_thenNoStreamChanges() {
        // given
        FakeVolume volume = new FakeVolume();
        volume.muted.add(AudioManager.STREAM_NOTIFICATION);
        SpeechEarcons earcons = new SpeechEarcons(volume);
        // when
        earcons.restore(null);
        // then
        assertTrue(volume.changes.isEmpty());
        assertTrue(volume.isMuted(AudioManager.STREAM_NOTIFICATION));
    }
}
