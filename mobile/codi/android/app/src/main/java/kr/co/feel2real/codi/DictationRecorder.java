package kr.co.feel2real.codi;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import com.getcapacitor.community.speechrecognition.SpeechRecognition;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.OutputStream;

/**
 * 받아쓰기 녹음(Android 13+). 코디가 마이크를 직접 녹음하고 같은 소리를 인식기에 파이프로 넣는다
 * (RecognizerIntent.EXTRA_AUDIO_SOURCE). 화면의 실시간 글은 인식기가, 끝난 뒤 고쳐 쓰는 정확한 글은 서버가 만든다.
 *
 * <ul>
 *   <li>녹음은 메모리에만 있고, 받아쓰기를 마칠 때 한 번 꺼내 가거나(take) 앱을 떠나면 버린다. 파일로 남기지 않는다.
 *   <li>인식기가 파이프를 읽지 않고 자기 마이크를 열면(그런 인식기) 둘 중 하나는 소리를 못 받는다. 코디 녹음이 막히거나
 *       인식기가 「말 없음」인데 코디 녹음에는 말소리가 있으면, 이 앱이 켜져 있는 동안 녹음을 그만두고 예전처럼 인식기만 쓴다.
 * </ul>
 */
final class DictationRecorder implements SpeechRecognition.AudioTap {
    private static final int CHUNK = DictationAudio.BYTES_PER_SECOND / 10;

    private final DictationAudio audio = new DictationAudio();
    private AudioRecord record;
    private ParcelFileDescriptor reader;
    private OutputStream writer;
    private byte[] backlog;
    private boolean refused;
    private boolean silenced;

    @Override
    public synchronized ParcelFileDescriptor attach(Context context) {
        if (refused) return null;
        if (record == null && !start()) return null;
        closePipe();
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            // 읽지 않는 인식기 때문에 녹음이 멈추지 않게: 꽉 찬 파이프는 기다리지 않고 그 인식기에 넣기만 그만둔다.
            FileDescriptor out = pipe[1].getFileDescriptor();
            Os.fcntlInt(out, OsConstants.F_SETFL, Os.fcntlInt(out, OsConstants.F_GETFL, 0) | OsConstants.O_NONBLOCK);
            reader = pipe[0];
            writer = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
            backlog = audio.attached();
            return pipe[0];
        } catch (Exception error) {
            closePipe();
            return null;
        }
    }

    @Override
    public synchronized void detach(boolean heardNothing) {
        if (writer == null && reader == null) return;
        boolean deaf = DictationAudio.recognizerDeaf(heardNothing, audio.runPeak());
        closePipe();
        audio.detached();
        if (deaf) refuse();
    }

    @Override
    public synchronized void stop() {
        stopCapture();
    }

    @Override
    public synchronized void discard() {
        stopCapture();
        audio.reset();
    }

    @Override
    public synchronized byte[] take() {
        stopCapture();
        byte[] wav = silenced ? null : audio.wav();
        audio.reset();
        silenced = false;
        return wav;
    }

    @SuppressLint("MissingPermission") // The plugin starts only after the microphone permission is granted.
    private boolean start() {
        int min = AudioRecord.getMinBufferSize(DictationAudio.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) return false;
        AudioRecord created = null;
        try {
            created = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, DictationAudio.RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, DictationAudio.BYTES_PER_SECOND));
            if (created.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("not initialized");
            created.startRecording();
        } catch (RuntimeException error) {
            if (created != null) created.release();
            return false;
        }
        audio.reset();
        silenced = false;
        record = created;
        final AudioRecord owned = created;
        new Thread(() -> capture(owned), "codi-dictation").start();
        return true;
    }

    private void capture(AudioRecord owned) {
        byte[] chunk = new byte[CHUNK];
        int reads = 0;
        try {
            while (true) {
                int length = owned.read(chunk, 0, chunk.length);
                OutputStream out;
                byte[] pending;
                synchronized (this) {
                    if (record != owned) return;
                    if (length < 0) {
                        silenced = true;
                        stopCapture();
                        return;
                    }
                    if (length == 0) continue;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ++reads % 5 == 0) {
                        AudioRecordingConfiguration config = owned.getActiveRecordingConfiguration();
                        if (config != null && config.isClientSilenced()) {
                            // The recognizer opened the microphone itself and took it: this recording would be empty.
                            silenced = true;
                            refuse();
                            return;
                        }
                    }
                    audio.add(chunk, length);
                    out = writer;
                    pending = backlog;
                    backlog = null;
                }
                if (out == null) continue;
                try {
                    if (pending != null) out.write(pending);
                    out.write(chunk, 0, length);
                } catch (IOException full) {
                    synchronized (this) {
                        if (writer == out) closePipe();
                    }
                }
            }
        } finally {
            owned.release();
        }
    }

    private void refuse() {
        refused = true;
        stopCapture();
    }

    private void stopCapture() {
        closePipe();
        AudioRecord current = record;
        record = null;
        if (current == null) return;
        try {
            current.stop(); // The capture thread wakes up, sees it no longer owns the recorder and releases it.
        } catch (RuntimeException ignored) {}
    }

    private void closePipe() {
        OutputStream out = writer;
        ParcelFileDescriptor in = reader;
        writer = null;
        reader = null;
        backlog = null;
        try {
            if (out != null) out.close();
        } catch (IOException ignored) {}
        try {
            if (in != null) in.close();
        } catch (IOException ignored) {}
    }
}
