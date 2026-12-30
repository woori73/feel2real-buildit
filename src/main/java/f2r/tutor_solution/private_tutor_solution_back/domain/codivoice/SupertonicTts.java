package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 평소 목소리: 무료 CPU 모델 Supertonic — 여성 F1, 남성 M1(인강 칠판과 같은 목소리, 원장 결정 12-07).
 *
 * <p>서버에 설치된 {@code scripts/lecture/tts_free.py}를 명령으로 실행해 wav를 받는다(운영 서버에 ffmpeg가 없어 mp3 변환을 하지 않는다).
 * jar에는 스크립트가 없으므로 실행 명령은 {@code codi.voice.supertonic.command}로 받는다(예: {@code python3 /opt/f2r/tts_free.py}).
 * {@code codi.voice.supertonic.enabled=false}(기본)거나 명령이 비면 503.
 */
@Component
class SupertonicTts {
  static final String FEMALE = "F1", MALE = "M1";
  static final long TIMEOUT_SECS = 90;

  /** 외부 프로세스 경계. 단위 테스트에서 mock으로 바꾼다. 성공하면 종료 코드 0. */
  interface Runner {
    int run(List<String> command, long timeoutSecs) throws IOException, InterruptedException;
  }

  private final boolean enabled;
  private final List<String> command;
  private final Runner runner;
  private final ObjectMapper json = new ObjectMapper();

  @Autowired
  SupertonicTts(
      @Value("${codi.voice.supertonic.enabled:false}") boolean enabled,
      @Value("${codi.voice.supertonic.command:}") String command) {
    this(enabled, command, SupertonicTts::runProcess);
  }

  SupertonicTts(boolean enabled, String command, Runner runner) {
    this.enabled = enabled;
    this.command = command == null || command.isBlank() ? List.of() : Arrays.asList(command.trim().split("\\s+"));
    this.runner = runner;
  }

  boolean enabled() {
    return enabled && !command.isEmpty();
  }

  /** 글을 Supertonic 목소리(F1·M1) wav로 만든다. 글은 이미 정리된(1~5000자) 상태로 받는다. */
  byte[] speak(String text, String voiceId) {
    if (!enabled()) throw new DemoFeatureDisabledException(CodiVoiceTts.DISABLED);
    Path dir = null;
    try {
      dir = Files.createTempDirectory("codi-tts-");
      Path conti = dir.resolve("conti.json"), out = dir.resolve("voice.wav");
      Files.writeString(conti, json.writeValueAsString(Map.of("voice", voiceId,
          "scenes", List.of(Map.of("no", 1, "narration", narration(text))))));
      List<String> full = new ArrayList<>(command);
      full.addAll(List.of("--conti", conti.toString(), "--out", out.toString(), "--voice", voiceId));
      int exit = runner.run(full, TIMEOUT_SECS);
      if (exit != 0 || !Files.isRegularFile(out) || Files.size(out) == 0) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 목소리를 만들지 못했습니다. 잠시 뒤 다시 눌러 주세요.");
      }
      return Files.readAllBytes(out);
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 목소리를 만들지 못했습니다.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 목소리 요청이 중단됐습니다.");
    } finally {
      delete(dir);
    }
  }

  /** 여러 줄을 한 번에 읽는다. 줄마다 어디서 시작해 얼마나 말하는지 함께 돌려준다. 빈 줄은 넣지 않는다. */
  CodiVoiceTts.Track tell(List<String> lines, String voiceId) {
    if (!enabled()) throw new DemoFeatureDisabledException(CodiVoiceTts.DISABLED);
    Path dir = null;
    try {
      dir = Files.createTempDirectory("codi-tts-");
      Path conti = dir.resolve("conti.json"), out = dir.resolve("voice.wav"), times = dir.resolve("times.json");
      List<Map<String, Object>> scenes = new ArrayList<>();
      for (String line : lines) scenes.add(Map.of("no", scenes.size() + 1, "narration", narration(line)));
      Files.writeString(conti, json.writeValueAsString(Map.of("voice", voiceId, "scenes", scenes)));
      List<String> full = new ArrayList<>(command);
      full.addAll(List.of("--conti", conti.toString(), "--out", out.toString(), "--timeline", times.toString(), "--voice", voiceId));
      if (runner.run(full, TIMEOUT_SECS) != 0 || !Files.isRegularFile(out) || !Files.isRegularFile(times)) throw new IOException("codi_voice_failed");
      var segs = json.readTree(Files.readString(times)).path("segs");
      if (segs.size() != lines.size()) throw new IOException("codi_voice_lines_missing");
      double[] starts = new double[segs.size()], lengths = new double[segs.size()];
      for (int i = 0; i < starts.length; i++) {
        starts[i] = segs.get(i).path("start").asDouble();
        lengths[i] = segs.get(i).path("dur").asDouble();
      }
      return new CodiVoiceTts.Track(Files.readAllBytes(out), starts, lengths);
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "목소리를 만들지 못했습니다.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "목소리 요청이 중단됐습니다.");
    } finally {
      delete(dir);
    }
  }

  /** tts_free.py 표시법(|·*·@)이 일반 글에서 잘못 먹지 않게 지운다. */
  static String narration(String text) {
    return text.replace('|', ' ').replaceAll("(^|\\s)[*@]+", "$1").replaceAll("\\s+", " ").trim();
  }

  private static int runProcess(List<String> command, long timeoutSecs) throws IOException, InterruptedException {
    Process process = new ProcessBuilder(command).redirectErrorStream(true)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    if (!process.waitFor(timeoutSecs, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      return -1;
    }
    return process.exitValue();
  }

  private static void delete(Path dir) {
    if (dir == null) return;
    try (Stream<Path> paths = Files.walk(dir)) {
      paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
    } catch (IOException ignored) {
      // 임시 폴더 정리 실패는 응답에 영향을 주지 않는다.
    }
  }
}
