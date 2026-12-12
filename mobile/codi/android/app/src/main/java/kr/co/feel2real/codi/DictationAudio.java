package kr.co.feel2real.codi;

import java.io.ByteArrayOutputStream;

/**
 * 받아쓰기 한 번(마이크 한 번 누름)의 녹음. 안드로이드 기능 없이 계산만 한다(단위 시험용).
 *
 * <p>16kHz·모노·16비트 PCM을 메모리에만 모으고(최대 3분), 끝나면 WAV 한 개로 내보낸 뒤 비운다. 인식기가 한 번
 * 끝나고 다시 듣기까지 사이의 소리(최대 1.5초)는 다음 인식기에 먼저 넣어, 다시 시작하는 틈에 말이 빠지지 않게 한다.
 */
final class DictationAudio {
    static final int RATE = 16000;
    static final int BYTES_PER_SECOND = RATE * 2;
    static final int MAX_BYTES = 180 * BYTES_PER_SECOND;
    static final int BACKLOG_BYTES = BYTES_PER_SECOND * 3 / 2;
    /** 이 크기(최대 32767) 넘는 소리가 있었는데 인식기가 「말 없음」이라 하면, 인식기가 코디의 소리를 읽지 않은 것이다. */
    static final int SPEECH_PEAK = 3000;

    private static final class Pcm extends ByteArrayOutputStream {
        byte[] raw() {
            return buf;
        }
    }

    private Pcm pcm = new Pcm();
    private boolean truncated;
    private int detachedAt = -1;
    private int runPeak;

    void reset() {
        pcm = new Pcm();
        truncated = false;
        detachedAt = -1;
        runPeak = 0;
    }

    /** 읽은 소리 한 토막. 3분을 넘으면 더 담지 않고 이 녹음은 서버로 보내지 않는다. */
    void add(byte[] buffer, int length) {
        runPeak = Math.max(runPeak, peak(buffer, length));
        if (truncated) return;
        if (pcm.size() + length > MAX_BYTES) {
            truncated = true;
            return;
        }
        pcm.write(buffer, 0, length);
    }

    /** 인식기 한 번이 끝났다. 다음 인식기는 여기부터의 소리를 먼저 받는다. */
    void detached() {
        detachedAt = pcm.size();
    }

    /** 새 인식기가 붙었다. 앞 인식기가 끝난 뒤 쌓인 소리(최대 1.5초)를 돌려주고, 이번 인식기의 소리 크기를 새로 잰다. */
    byte[] attached() {
        runPeak = 0;
        int from = detachedAt;
        detachedAt = -1;
        if (from < 0 || truncated) return null;
        int end = pcm.size();
        int start = Math.max(from, end - BACKLOG_BYTES);
        start -= start % 2;
        if (start >= end) return null;
        byte[] backlog = new byte[end - start];
        System.arraycopy(pcm.raw(), start, backlog, 0, backlog.length);
        return backlog;
    }

    int runPeak() {
        return runPeak;
    }

    /** 인식기가 말을 하나도 못 들었는데 코디 녹음에는 말소리가 있었다. */
    static boolean recognizerDeaf(boolean heardNothing, int runPeak) {
        return heardNothing && runPeak >= SPEECH_PEAK;
    }

    /** 녹음 전체를 WAV로. 비었거나 3분을 넘겨 잘렸으면 null. */
    byte[] wav() {
        if (truncated || pcm.size() == 0) return null;
        return wav(pcm.raw(), pcm.size(), RATE);
    }

    static int peak(byte[] buffer, int length) {
        int peak = 0;
        for (int i = 0; i + 1 < length; i += 2) {
            int sample = (short) ((buffer[i] & 0xff) | (buffer[i + 1] << 8));
            peak = Math.max(peak, Math.abs(sample));
        }
        return peak;
    }

    /** 16비트 모노 PCM 앞에 44바이트 WAV 머리를 붙인다. */
    static byte[] wav(byte[] pcm, int length, int rate) {
        byte[] out = new byte[44 + length];
        int byteRate = rate * 2;
        ascii(out, 0, "RIFF");
        int32(out, 4, 36 + length);
        ascii(out, 8, "WAVE");
        ascii(out, 12, "fmt ");
        int32(out, 16, 16);
        int16(out, 20, 1);
        int16(out, 22, 1);
        int32(out, 24, rate);
        int32(out, 28, byteRate);
        int16(out, 32, 2);
        int16(out, 34, 16);
        ascii(out, 36, "data");
        int32(out, 40, length);
        System.arraycopy(pcm, 0, out, 44, length);
        return out;
    }

    private static void ascii(byte[] out, int at, String text) {
        for (int i = 0; i < text.length(); i++) out[at + i] = (byte) text.charAt(i);
    }

    private static void int16(byte[] out, int at, int value) {
        out[at] = (byte) value;
        out[at + 1] = (byte) (value >> 8);
    }

    private static void int32(byte[] out, int at, int value) {
        int16(out, at, value);
        int16(out, at + 2, value >> 16);
    }
}
