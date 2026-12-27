package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import io.github.givimad.whisperjni.WhisperFullParams;
import io.github.givimad.whisperjni.WhisperJNI;
import io.github.givimad.whisperjni.WhisperSamplingStrategy;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 녹음 하나를 글로 바꾸고 끝나는 별도 프로그램. 서버 본체와 떼어 놓아 여기서 멈추거나 메모리를 써도 서버는 그대로다. 인자: 모델, WAV, 결과 파일. */
public final class LocalSpeechWorker {
  /** 말더듬과 틀린 문법을 고치지 않고 적게 하는 예시 글. */
  private static final String AS_SPOKEN = "Um, so, uh, I think, I think he don't like it, and, um, my friends was happy.";

  private LocalSpeechWorker() {}

  public static void main(String[] args) throws Exception {
    byte[] wav = Files.readAllBytes(Path.of(args[1]));
    ByteBuffer b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
    float[] samples = new float[(wav.length - 44) / 2];
    for (int i = 0; i < samples.length; i++) samples[i] = b.getShort(44 + 2 * i) / 32768f;
    WhisperJNI.loadLibrary();
    WhisperJNI.setLibraryLogger(null);
    var whisper = new WhisperJNI();
    try (var context = whisper.init(Path.of(args[0]))) {
      var params = new WhisperFullParams(WhisperSamplingStrategy.GREEDY);
      params.nThreads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
      params.language = "en";
      params.initialPrompt = AS_SPOKEN;
      params.printProgress = params.printTimestamps = params.printRealtime = false;
      if (whisper.full(context, params, samples, samples.length) != 0) System.exit(3);
      var text = new StringBuilder();
      for (int i = 0; i < whisper.fullNSegments(context); i++) text.append(whisper.fullGetSegmentText(context, i));
      try (var out = new PrintStream(args[2], StandardCharsets.UTF_8)) { out.print(text); }
    }
  }
}
