package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** 지나가는 응답에서 토큰 수만 센다. 글은 남기지 않는다. */
class PcHandUsage {
  private static final Pattern COUNT = Pattern.compile(
      "\"(input_tokens|output_tokens|cache_read_input_tokens|cache_creation_input_tokens)\"\\s*:\\s*(\\d{1,9})");
  /** 사용량 줄은 짧다. 더 긴 줄(글·그림 조각)은 앞부분만 보고 버린다. */
  private static final int MAX_LINE = 64 * 1024;

  private final ByteArrayOutputStream line = new ByteArrayOutputStream();
  long input;
  long output;
  long cacheRead;
  long cacheWrite;

  void accept(byte[] buffer, int length) {
    for (int i = 0; i < length; i++) {
      if (buffer[i] == '\n') finish();
      else if (line.size() < MAX_LINE) line.write(buffer[i]);
    }
  }

  void finish() {
    String text = line.toString(StandardCharsets.UTF_8);
    line.reset();
    int usage = text.indexOf("\"usage\"");
    if (usage < 0) return;
    var found = COUNT.matcher(text).region(usage, text.length());
    while (found.find()) {
      long value = Long.parseLong(found.group(2));
      switch (found.group(1)) {
        case "input_tokens" -> input = Math.max(input, value);
        case "output_tokens" -> output = Math.max(output, value);
        case "cache_read_input_tokens" -> cacheRead = Math.max(cacheRead, value);
        default -> cacheWrite = Math.max(cacheWrite, value);
      }
    }
  }
}
