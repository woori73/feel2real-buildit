package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * F2R 홈페이지에서 내려 주는 「코디 도우미」 APK(원장 결정 2026-12-13: 사용자는 코디만 먼저 설치하고, 도우미는 코디가 승인 후
 * F2R 홈페이지에서 받아 설치한다). 서버가 도우미 공개 릴리스(GitHub)의 최신 APK 를 받아 {@link HelperApk#verify}(패키지 이름·서명
 * 지문·판)를 통과한 것만 디스크에 두고, 요청에는 디스크에서 흘려보낸다. 확인에 실패하면 이전 확인본을 그대로 내려 주고 WARN 을 남긴다.
 *
 * <p>새로 받는 때({@link #shouldRefresh}): 확인본이 없을 때, 확인본이 설정의 최신 판(helper-latest)보다 낮을 때, 마지막 시도 뒤
 * refresh-hours 가 지났을 때. 실패해도 retry-minutes 안에는 다시 받지 않는다(GitHub 을 조르지 않게). 받기는 요청 스레드가 아니라
 * 전용 스레드 하나에서만 한다.
 */
@Service
public class HelperDownloads {
  private static final Logger log = LoggerFactory.getLogger(HelperDownloads.class);
  static final String PREFIX = "codi-helper-";

  /** 최신 APK 를 target 에 받아 둔다(크기 상한을 넘으면 IOException). */
  @FunctionalInterface
  interface Source {
    void fetch(Path target, long maxBytes) throws IOException;
  }

  private final boolean enabled;
  private final Source source;
  private final Path dir;
  private final String pinnedCert;
  private final long latestCode;
  private final Duration refreshEvery;
  private final Duration retryGap;
  private final long maxBytes;
  private final InstantSource clock;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "codi-helper-download");
    t.setDaemon(true);
    return t;
  });
  private final AtomicBoolean queued = new AtomicBoolean();
  private final Object lock = new Object();

  private volatile HelperApk current;
  private volatile HelperApk previous;
  private volatile Instant lastAttempt;
  private boolean loaded;

  @Autowired
  HelperDownloads(
      @Value("${codi.phone-portal.helper-download.enabled:true}") boolean enabled,
      @Value("${codi.phone-portal.helper-download.source-url:https://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk}") String sourceUrl,
      @Value("${codi.phone-portal.helper-download.dir:${java.io.tmpdir}/codi-helper}") String dir,
      @Value("${codi.phone-portal.helper-download.cert-sha256:}") String pinnedCert,
      @Value("${codi.phone-portal.helper-latest.version-code:0}") long latestCode,
      @Value("${codi.phone-portal.helper-download.refresh-hours:6}") long refreshHours,
      @Value("${codi.phone-portal.helper-download.retry-minutes:10}") long retryMinutes,
      @Value("${codi.phone-portal.helper-download.max-mb:120}") long maxMb) {
    this(enabled, new HttpSource(URI.create(sourceUrl)), Path.of(dir), pinnedCert, latestCode,
        Duration.ofHours(refreshHours), Duration.ofMinutes(retryMinutes), maxMb * 1024 * 1024, InstantSource.system());
  }

  HelperDownloads(boolean enabled, Source source, Path dir, String pinnedCert, long latestCode, Duration refreshEvery, Duration retryGap,
      long maxBytes, InstantSource clock) {
    this.enabled = enabled;
    this.source = source;
    this.dir = dir;
    this.pinnedCert = pinnedCert;
    this.latestCode = latestCode;
    this.refreshEvery = refreshEvery;
    this.retryGap = retryGap;
    this.maxBytes = maxBytes;
    this.clock = clock;
  }

  /** 지금 내려 줄 확인본. 없으면 비어 있고, 받기를 뒤에서 한 번 깨운다(요청은 기다리지 않는다). */
  public Optional<HelperApk> current() {
    HelperApk now = current;
    if (now == null) kick();
    return Optional.ofNullable(now);
  }

  /** 서버가 뜬 뒤 잠시 있다가, 그 뒤로 5분마다 「받을 때인가」만 본다(대부분 아무 일도 하지 않음). */
  @EachServer
  @Scheduled(initialDelayString = "${codi.phone-portal.helper-download.initial-delay-ms:20000}", fixedDelay = 300_000)
  void tick() {
    kick();
  }

  void kick() {
    if (!enabled || !queued.compareAndSet(false, true)) return;
    try {
      worker.execute(() -> {
        try {
          refreshIfDue();
        } finally {
          queued.set(false);
        }
      });
    } catch (RejectedExecutionException closing) {
      queued.set(false);
    }
  }

  @PreDestroy
  void close() {
    worker.shutdownNow();
  }

  /**
   * 새로 받을 때인가(순수 함수). 마지막 시도 뒤 retryGap 안이면 늘 아니다. 그 밖에는 확인본이 없거나, 확인본 판이 설정의 최신 판보다
   * 낮거나, 시도한 적이 없거나, 마지막 시도 뒤 refreshEvery 가 지났으면 받는다.
   */
  static boolean shouldRefresh(HelperApk current, long latestCode, Instant lastAttempt, Instant now, Duration refreshEvery,
      Duration retryGap) {
    if (lastAttempt != null && now.isBefore(lastAttempt.plus(retryGap))) return false;
    if (current == null || current.versionCode() < latestCode || lastAttempt == null) return true;
    return !now.isBefore(lastAttempt.plus(refreshEvery));
  }

  /** 받을 때면 받아서 확인하고 바꾼다. 같은 스레드에서만 돈다(시험에서는 직접 부른다). */
  void refreshIfDue() {
    synchronized (lock) {
      if (!loaded) {
        loaded = true;
        loadFromDisk();
      }
      Instant now = clock.instant();
      if (!shouldRefresh(current, latestCode, lastAttempt, now, refreshEvery, retryGap)) return;
      lastAttempt = now;
      refresh();
    }
  }

  private void refresh() {
    Path part = null;
    try {
      Files.createDirectories(dir);
      part = Files.createTempFile(dir, "download-", ".part");
      source.fetch(part, maxBytes);
      HelperApk was = current;
      long min = Math.max(latestCode, was == null ? 0 : was.versionCode());
      HelperApk checked = HelperApk.verify(part, pinnedCert, min);
      if (was != null && checked.sha256().equals(was.sha256())) return; // 그대로
      Path kept = dir.resolve(PREFIX + checked.versionCode() + "-" + checked.sha256().substring(0, 12) + ".apk");
      Files.move(part, kept, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      part = null;
      previous = was;
      current = new HelperApk(kept, checked.size(), checked.sha256(), checked.versionCode(), checked.versionName());
      log.info("[codi-helper] 새 도우미 APK 를 내려 줌: {} ({}) sha256={}", checked.versionName(), checked.versionCode(),
          checked.sha256());
      removeOld();
    } catch (IOException | RuntimeException failed) {
      log.warn("[codi-helper] 도우미 APK 를 바꾸지 않음(이전 확인본 유지: {}): {}",
          current == null ? "없음" : current.versionName(), failed.getMessage());
    } finally {
      if (part != null) deleteQuietly(part);
    }
  }

  /** 서버가 다시 떠도 디스크에 남은 확인본을 다시 확인해 쓴다(판 조건 없이 서명·패키지만). 남은 .part 는 지운다. */
  private void loadFromDisk() {
    if (!Files.isDirectory(dir)) return;
    List<HelperApk> ok = new ArrayList<>();
    try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
      for (Path f : files) {
        String name = f.getFileName().toString();
        if (name.endsWith(".part")) {
          deleteQuietly(f);
        } else if (name.startsWith(PREFIX) && name.endsWith(".apk")) {
          try {
            ok.add(HelperApk.verify(f, pinnedCert, 0));
          } catch (IOException | RuntimeException bad) {
            log.warn("[codi-helper] 디스크의 도우미 APK 를 쓰지 않음({}): {}", name, bad.getMessage());
            deleteQuietly(f);
          }
        }
      }
    } catch (IOException e) {
      log.warn("[codi-helper] 도우미 APK 폴더를 읽지 못함: {}", e.getMessage());
    }
    ok.sort(Comparator.comparingLong(HelperApk::versionCode));
    if (!ok.isEmpty()) current = ok.get(ok.size() - 1);
    if (ok.size() > 1) previous = ok.get(ok.size() - 2);
    removeOld();
  }

  /** 지금 것과 바로 앞 것만 남긴다(내려받는 중인 사람이 있어도 리눅스는 열린 파일을 끝까지 읽는다). */
  private void removeOld() {
    try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, PREFIX + "*.apk")) {
      for (Path f : files) {
        if (!same(f, current) && !same(f, previous)) deleteQuietly(f);
      }
    } catch (IOException e) {
      log.warn("[codi-helper] 옛 도우미 APK 를 지우지 못함: {}", e.getMessage());
    }
  }

  private static boolean same(Path f, HelperApk apk) {
    return apk != null && apk.file().getFileName().equals(f.getFileName());
  }

  private static void deleteQuietly(Path f) {
    try {
      Files.deleteIfExists(f);
    } catch (IOException ignored) {
      // 다음 정리 때 다시 지운다
    }
  }

  /** 입력을 target 에 쓰되 maxBytes 를 넘으면 멈추고 IOException. */
  static long copyCapped(InputStream in, Path target, long maxBytes) throws IOException {
    long total = 0;
    try (OutputStream out = Files.newOutputStream(target)) {
      byte[] buf = new byte[64 * 1024];
      for (int n; (n = in.read(buf)) > 0; ) {
        total += n;
        if (total > maxBytes) throw new IOException("도우미 파일이 너무 큼");
        out.write(buf, 0, n);
      }
    }
    return total;
  }

  /** 도우미 공개 릴리스의 고정 주소(GitHub 은 파일 저장소로 넘겨준다 — https 끼리만 따라감). */
  static final class HttpSource implements Source {
    private final URI uri;
    private final HttpClient client = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(15))
        .build();

    HttpSource(URI uri) {
      this.uri = uri;
    }

    @Override
    public void fetch(Path target, long maxBytes) throws IOException {
      HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(5)).GET().build();
      HttpResponse<InputStream> response;
      try {
        response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException("받기가 중단됨");
      }
      try (InputStream body = response.body()) {
        if (response.statusCode() != 200) throw new IOException("릴리스 응답 " + response.statusCode());
        if (!"https".equals(response.uri().getScheme())) throw new IOException("https 가 아닌 주소로 넘어감");
        long declared = response.headers().firstValueAsLong("Content-Length").orElse(-1);
        if (declared > maxBytes) throw new IOException("도우미 파일이 너무 큼");
        copyCapped(body, target, maxBytes);
      }
    }
  }
}
