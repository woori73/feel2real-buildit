package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

final class CodiBrowserProcess {
  static void run(ProcessBuilder command, String phase, int timeoutSeconds) throws Exception {
    Path folder = Path.of("build/verification/codi-browser");
    Files.createDirectories(folder);
    Path log = folder.resolve(phase + ".log");
    // Write directly to disk so a full pipe cannot stall Node while the parent waits.
    Process browser = command.redirectErrorStream(true).redirectOutput(log.toFile()).start();
    try {
      if (!browser.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
        browser.descendants().forEach(ProcessHandle::destroyForcibly);
        browser.destroyForcibly().waitFor();
        throw new AssertionError(phase + " timed out after " + timeoutSeconds + "s\n" + Files.readString(log));
      }
      if (browser.exitValue() != 0) {
        throw new AssertionError(phase + " exited " + browser.exitValue() + "\n" + Files.readString(log));
      }
    } finally {
      if (browser.isAlive()) browser.destroyForcibly();
    }
  }

  private CodiBrowserProcess() {}
}
