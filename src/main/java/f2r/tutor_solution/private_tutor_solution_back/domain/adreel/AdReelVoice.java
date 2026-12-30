package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Voice;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiVoiceTts;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.stream.IntStream;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import org.springframework.stereotype.Component;

/** 장면마다 「읽어 줄 말」을 읽고, 장면이 시작할 때 말이 나오도록 30초 소리 한 줄로 놓는다. */
@Component
class AdReelVoice {
  /** @param seconds 말 길이에 맞춘 장면 시간. @param wav 30초 소리. 읽을 말이 없으면 null */
  record Sound(double[] seconds, byte[] wav) {}

  private final CodiVoiceTts tts;

  AdReelVoice(CodiVoiceTts tts) {
    this.tts = tts;
  }

  boolean on() {
    return tts.free();
  }

  Sound of(AdReelSpec spec) throws IOException {
    int[] speaking = IntStream.range(0, spec.scenes().size()).filter(i -> !spec.scenes().get(i).say().isBlank()).toArray();
    if (spec.voice() == Voice.NONE || speaking.length == 0 || !on()) return new Sound(spec.seconds(), null);
    List<String> lines = IntStream.of(speaking).mapToObj(i -> spec.scenes().get(i).say()).toList();
    var track = tts.tell(lines, spec.voice() == Voice.MALE);
    double[] spoken = new double[spec.scenes().size()];
    for (int k = 0; k < speaking.length; k++) spoken[speaking[k]] = track.lengths()[k];
    double[] seconds = spec.seconds(spoken);
    return new Sound(seconds, place(track, speaking, seconds));
  }

  private static byte[] place(CodiVoiceTts.Track track, int[] speaking, double[] seconds) throws IOException {
    try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(track.wav()))) {
      AudioFormat f = in.getFormat();
      byte[] from = in.readAllBytes(), to = new byte[at(AdReelSpec.SECONDS, f)];
      for (int k = 0; k < speaking.length; k++) {
        double begin = AdReelSpec.LEAD;
        for (int i = 0; i < speaking[k]; i++) begin += seconds[i];
        int source = at(track.starts()[k], f), target = at(begin, f);
        int length = Math.min(at(track.lengths()[k] + 0.08, f), Math.min(from.length - source, to.length - target));
        if (length > 0) System.arraycopy(from, source, to, target, length);
      }
      var out = new ByteArrayOutputStream();
      AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(to), f, to.length / f.getFrameSize()), AudioFileFormat.Type.WAVE, out);
      return out.toByteArray();
    } catch (UnsupportedAudioFileException e) {
      throw new IOException("ad_reel_voice_unreadable");
    }
  }

  private static int at(double seconds, AudioFormat f) {
    return (int) Math.round(seconds * f.getFrameRate()) * f.getFrameSize();
  }
}
