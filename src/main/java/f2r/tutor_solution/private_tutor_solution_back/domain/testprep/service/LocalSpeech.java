package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import io.github.givimad.whisperjni.WhisperJNI;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.FileSystemUtils;

/**
 * 학생 녹음을 우리 서버 안에서 글로 바꾼다(Whisper, MIT). 녹음은 밖으로 나가지 않는다.
 * 소리 듣는 외부 AI는 18세 미만이 쓰는 앱에 넣을 수 없어 쓰지 않는다. 한 번에 하나씩, 낮은 순위의 별도 프로그램으로 돌린다.
 */
class LocalSpeech {
  record Model(String file, String sha256, long needMb) {}

  static final Model GOOD = new Model("ggml-small.en-q5_1.bin", "bfdff4894dcb76bbf647d56263ea2a96645423f1669176f4844a1bf8e478ad30", 1100);
  static final Model LIGHT = new Model("ggml-base.en-q5_1.bin", "4baf70dd0d7c4247ba2b81fafd9c01005ac77c2f9ef064e00dcf195d0e2fdd2f", 650);
  private static final String SOURCE = "https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/";
  private static final long TIMEOUT_SECS = 240;
  private static final Logger LOG = LoggerFactory.getLogger(LocalSpeech.class);

  private final Path home;
  private final String source;
  private final ReentrantLock one = new ReentrantLock(true);

  LocalSpeech(String dir) {
    this(dir == null || dir.isBlank() ? Path.of(System.getProperty("java.io.tmpdir"), "f2r-speech") : Path.of(dir), SOURCE);
  }

  LocalSpeech(Path home, String source) {
    this.home = home;
    this.source = source;
  }

  /** 영어로 말한 글. 소리가 없으면 빈 글. */
  String transcribe(RecordedSpeech speech) throws Exception {
    RecordedSpeech.Measure m = speech.measure();
    if (m == null || speech.rate() != 16000) throw new IllegalStateException("listen_not_wav");
    if (m.speaking() == 0) return "";
    one.lockInterruptibly();
    try {
      long started = System.nanoTime();
      Model model = choose(freeMb());
      Path file = ready(model);
      Path work = Files.createTempDirectory("f2r-listen-");
      try {
        Path wav = Files.write(work.resolve("in.wav"), speech.audio()), out = work.resolve("out.txt");
        Process p = new ProcessBuilder(command(program(), file, wav, out, work)).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
          if (!p.waitFor(TIMEOUT_SECS, TimeUnit.SECONDS)) throw new IllegalStateException("listen_timeout");
        } finally {
          p.destroyForcibly();
        }
        if (p.exitValue() != 0 || !Files.exists(out)) throw new IllegalStateException("listen_exit_" + p.exitValue());
        LOG.info("Speech heard model={} audioSeconds={} tookMs={}", model.file(), Math.round(m.seconds()), (System.nanoTime() - started) / 1_000_000);
        return clean(Files.readString(out));
      } finally {
        FileSystemUtils.deleteRecursively(work);
      }
    } finally {
      one.unlock();
    }
  }

  /** 남은 메모리에 맞는 모델. 둘 다 못 돌리면 서버를 지키려고 그만둔다. */
  static Model choose(long freeMb) {
    if (freeMb >= GOOD.needMb()) return GOOD;
    if (freeMb >= LIGHT.needMb()) return LIGHT;
    throw new IllegalStateException("listen_low_memory");
  }

  /** 모델이 소리 대신 적는 [BLANK_AUDIO], (music) 같은 표시를 뺀다. */
  static String clean(String text) {
    return text.replaceAll("\\[[^\\]]*\\]|\\([^)]*\\)|♪", " ").replaceAll("\\s+", " ").strip();
  }

  static List<String> command(Path program, Path model, Path wav, Path out, Path work) {
    var c = new ArrayList<String>();
    if (Files.isExecutable(Path.of("/usr/bin/nice"))) c.addAll(List.of("/usr/bin/nice", "-n", "15"));
    c.addAll(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx96m", "-XX:+UseSerialGC", "-Djava.io.tmpdir=" + work, "-cp",
        program + System.getProperty("path.separator") + program.resolve("whisper.jar"),
        LocalSpeechWorker.class.getName(), model.toString(), wav.toString(), out.toString()));
    return c;
  }

  private static long freeMb() throws IOException {
    Path info = Path.of("/proc/meminfo");
    if (!Files.exists(info)) return Long.MAX_VALUE;
    return Files.readAllLines(info).stream().filter(l -> l.startsWith("MemAvailable:"))
        .mapToLong(l -> Long.parseLong(l.replaceAll("\\D", "")) / 1024).findFirst().orElse(Long.MAX_VALUE);
  }

  /** 서버 꾸러미(jar) 안에 든 받아쓰기 부품을 꺼내 둔다. 서버가 켜질 때마다 새로 꺼내 버전이 섞이지 않는다. */
  private Path unpacked;

  private Path program() throws IOException {
    if (unpacked != null && Files.exists(unpacked.resolve("whisper.jar"))) return unpacked;
    Path dir = home.resolve("program");
    FileSystemUtils.deleteRecursively(dir);
    String worker = LocalSpeechWorker.class.getName().replace('.', '/') + ".class";
    Files.createDirectories(dir.resolve(worker).getParent());
    try (InputStream in = LocalSpeechWorker.class.getClassLoader().getResourceAsStream(worker)) {
      Files.copy(in, dir.resolve(worker));
    }
    try (InputStream in = WhisperJNI.class.getProtectionDomain().getCodeSource().getLocation().openStream()) {
      Files.copy(in, dir.resolve("whisper.jar"));
    }
    return unpacked = dir;
  }

  /** 모델 파일. 없으면 한 번 내려받고, 지문(SHA-256)이 다르면 쓰지 않는다. */
  Path ready(Model model) throws Exception {
    Path file = Files.createDirectories(home).resolve(model.file());
    if (Files.exists(file)) return file;
    Path part = home.resolve(model.file() + ".part");
    try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build()) {
      HttpResponse<InputStream> reply = http.send(HttpRequest.newBuilder(URI.create(source + model.file())).timeout(Duration.ofMinutes(5)).build(),
          HttpResponse.BodyHandlers.ofInputStream());
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      try (InputStream in = new DigestInputStream(reply.body(), sha)) {
        if (reply.statusCode() != 200) throw new IllegalStateException("listen_model_http_" + reply.statusCode());
        Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
      }
      if (!HexFormat.of().formatHex(sha.digest()).equals(model.sha256())) throw new IllegalStateException("listen_model_changed");
      return Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(part);
    }
  }
}
