package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** 저장된 녹음(data URL). 형식은 이름표가 아니라 내용의 첫 바이트로 본다(아이폰 녹음에 다른 이름표가 붙은 적이 있다). */
record RecordedSpeech(byte[] audio, String mediaType) {
  /** 길이(초), 말한 시간의 비율(0~1), 1초 넘는 쉼 횟수. */
  record Measure(double seconds, double speaking, int longPauses) {}

  static RecordedSpeech parse(String dataUrl) {
    int comma = dataUrl == null ? -1 : dataUrl.indexOf(',');
    if (comma < 0 || !dataUrl.startsWith("data:audio/")) return null;
    try {
      byte[] audio = Base64.getDecoder().decode(dataUrl.substring(comma + 1).strip());
      return audio.length < 16 ? null : new RecordedSpeech(audio, sniff(audio));
    } catch (IllegalArgumentException broken) {
      return null;
    }
  }

  private static String sniff(byte[] a) {
    if (ascii(a, 0, "RIFF")) return "audio/wav";
    if (ascii(a, 4, "ftyp")) return "audio/mp4";
    if (ascii(a, 0, "OggS")) return "audio/ogg";
    return "audio/webm";
  }

  private static boolean ascii(byte[] a, int at, String text) {
    return a.length >= at + text.length() && new String(a, at, text.length(), StandardCharsets.US_ASCII).equals(text);
  }

  /** WAV의 1초당 표본 수. */
  int rate() {
    return ByteBuffer.wrap(audio).order(ByteOrder.LITTLE_ENDIAN).getInt(24);
  }

  /** 우리 화면이 만든 WAV(16비트 한 줄, 머리 44바이트)만 잰다. 다른 형식은 null. */
  Measure measure() {
    if (!"audio/wav".equals(mediaType) || audio.length < 46) return null;
    ByteBuffer b = ByteBuffer.wrap(audio).order(ByteOrder.LITTLE_ENDIAN);
    int rate = rate();
    if (rate < 8000 || rate > 48000 || b.getShort(22) != 1 || b.getShort(34) != 16) return null;
    int window = rate / 20, count = (audio.length - 44) / 2 / window;
    if (count == 0) return null;
    double[] level = new double[count];
    double peak = 0;
    for (int w = 0; w < count; w++) {
      double sum = 0;
      for (int i = 0; i < window; i++) {
        double v = b.getShort(44 + 2 * (w * window + i));
        sum += v * v;
      }
      level[w] = Math.sqrt(sum / window);
      peak = Math.max(peak, level[w]);
    }
    double floor = Math.max(120, peak * 0.06);
    int first = -1, last = -1, loud = 0;
    for (int w = 0; w < count; w++) if (level[w] >= floor) { if (first < 0) first = w; last = w; loud++; }
    int pauses = 0;
    for (int w = first, quiet = 0; first >= 0 && w <= last; w++) {
      if (level[w] < floor) { if (++quiet == 20) pauses++; }
      else quiet = 0;
    }
    return new Measure(count / 20.0, 1.0 * loud / count, pauses);
  }
}
