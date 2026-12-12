package kr.co.feel2real.codi;

import android.content.Context;
import android.media.AudioManager;
import com.getcapacitor.community.speechrecognition.SpeechRecognition;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 받아쓰기 동안 음성 인식기의 시작·끝 알림음(삐 소리)을 끈다.
 *
 * <p>안드로이드 인식기는 듣기를 시작·끝낼 때마다 알림음을 낸다. 받아쓰기 한 번에도 쉼·긴 침묵·인식기 오류로
 * 여러 번 다시 시작하므로, 그때마다 소리가 났다. 알림음이 나가는 소리 줄기(미디어·시스템·알림)를 받아쓰기 동안만
 * 음소거하고, 끝나면 코디가 끈 줄기만 되돌린다. 사용자가 원래 꺼 둔 줄기는 건드리지 않는다.
 * 알림 줄기를 끄면 벨소리 모드(진동·무음)가 바뀌는 휴대폰에서는 바로 되돌리고 그 줄기는 건너뛴다.
 */
final class SpeechEarcons implements SpeechRecognition.SessionAudio {

    /** 소리 줄기를 읽고 바꾸는 부분. 실제 앱은 AudioManager, 단위 시험은 가짜를 쓴다. */
    interface Volume {
        boolean isMuted(int stream);

        void setMuted(int stream, boolean muted);

        int ringerMode();
    }

    static final int[] STREAMS = { AudioManager.STREAM_MUSIC, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION };

    private final Set<Integer> mutedHere = new LinkedHashSet<>();
    private Volume volume;

    SpeechEarcons() {}

    SpeechEarcons(Volume volume) {
        this.volume = volume;
    }

    @Override
    public synchronized void quiet(Context context) {
        Volume v = volume(context);
        if (v == null) return;
        for (int stream : STREAMS) {
            if (mutedHere.contains(stream)) continue;
            try {
                if (v.isMuted(stream)) continue;
                int ringer = v.ringerMode();
                v.setMuted(stream, true);
                if (v.ringerMode() != ringer) {
                    v.setMuted(stream, false);
                    continue;
                }
                mutedHere.add(stream);
            } catch (RuntimeException ignored) {
                // 방해 금지 권한이 없는 줄기 등: 그 줄기만 건너뛰고 나머지는 계속 끈다.
            }
        }
    }

    @Override
    public synchronized void restore(Context context) {
        Volume v = volume(context);
        if (v == null) {
            mutedHere.clear();
            return;
        }
        for (int stream : mutedHere) {
            try {
                v.setMuted(stream, false);
            } catch (RuntimeException ignored) {}
        }
        mutedHere.clear();
    }

    synchronized boolean quieted() {
        return !mutedHere.isEmpty();
    }

    private Volume volume(Context context) {
        if (volume != null || context == null) return volume;
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) return null;
        volume = new Volume() {
            @Override
            public boolean isMuted(int stream) {
                return audio.isStreamMute(stream);
            }

            @Override
            public void setMuted(int stream, boolean muted) {
                audio.adjustStreamVolume(stream, muted ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
            }

            @Override
            public int ringerMode() {
                return audio.getRingerMode();
            }
        };
        return volume;
    }
}
