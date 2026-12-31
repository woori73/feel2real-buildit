package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 「코디 지문 해설서」 제작 도구(.claude/skills/codi-passage-guide)를 서버에서 돌린다. 검사와 조판만 하고 AI는 부르지 않는다.
 * 같은 파일을 JAR에 넣어 쓰므로 양식은 스킬 한 곳에서만 고친다(build.gradle processResources).
 */
@Component
public class StudyPackRenderer {
  private static final String ROOT = "/codi/study-pack/";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final String python;

  StudyPackRenderer(@Value("${codi.study-pack.python:python3}") String python) {
    this.python = python;
  }

  /** 작성 설명서와 견본. */
  String resource(String name) {
    return new String(bytes(name), java.nio.charset.StandardCharsets.UTF_8);
  }

  private byte[] bytes(String name) {
    return read(ROOT + name);
  }

  private byte[] read(String name) {
    try (var in = getClass().getResourceAsStream(name)) {
      if (in == null) throw new IOException(name);
      return in.readAllBytes();
    } catch (IOException e) {
      throw new IllegalStateException("해설서 양식 파일을 읽지 못했습니다.", e);
    }
  }

  /** {problems[], changed[], guideHtml, workbookHtml}. 과목 판(sheet)은 guideHtml 한 화면에 모두 담긴다. problems가 있으면 만들지 않은 것이다. */
  JsonNode render(JsonNode input) {
    Path dir = null;
    Process process = null;
    try {
      dir = Files.createTempDirectory("study-pack-");
      for (String name : List.of("render.py", "workbook.py", "sheet.py", "serve.py", "subject.py", "tex.py", "hwpx.py", "preset.py", "stix-math.woff2")) {
        Files.write(dir.resolve(name), bytes(name));
      }
      if (input.has("hwpx")) Files.write(dir.resolve("base.hwpx"), read("/exam-hwpx/base.hwpx"));
      Path in = dir.resolve("in.json");
      Path out = dir.resolve("out.json");
      Files.write(in, JSON.writeValueAsBytes(input));
      var builder = new ProcessBuilder(python, "-B", dir.resolve("serve.py").toString()).directory(dir.toFile())
          .redirectInput(in.toFile()).redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
      // 서버의 비밀값을 조판 프로그램에 넘기지 않는다.
      builder.environment().keySet().removeIf(key -> !Set.of("PATH", "LANG", "LC_ALL").contains(key));
      builder.environment().put("PYTHONUTF8", "1");
      process = builder.start();
      if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0) throw new IOException("render failed");
      return JSON.readTree(Files.readAllBytes(out));
    } catch (IOException e) {
      throw new IllegalStateException("해설서를 만들지 못했습니다. 잠시 뒤 다시 해 주세요.", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("해설서를 만들지 못했습니다. 잠시 뒤 다시 해 주세요.", e);
    } finally {
      if (process != null) process.destroyForcibly();
      if (dir != null) org.springframework.util.FileSystemUtils.deleteRecursively(dir.toFile());
    }
  }
}
