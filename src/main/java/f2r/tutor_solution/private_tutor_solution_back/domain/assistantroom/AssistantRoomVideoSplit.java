package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.ProcessRunner;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.VideoToolUnavailableException;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.VideoTranscoder;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.VideoTranscoderBusyException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서방 영상 나누기(원장 요청 2026-12-14: 170MB 영상을 다른 AI가 받는 30MB 이하로). 다시 인코딩하지 않고 ffmpeg 구간 나누기
 * ({@code -c copy -f segment})로 자른다. 구간 길이는 「길이 × 목표 크기 ÷ 파일 크기」의 90%에서 시작하고, 한 조각이라도 목표를 넘으면
 * 더 짧게 다시 자른다(키프레임 단위라 조각 크기가 고르지 않다). 조각은 같은 방의 새 글(이름 「코디」)에 붙이며 글 하나에 5개씩이다.
 * 보관은 다른 첨부와 같이 30일. 임시 파일은 영상 작업 임시 폴더(app.video.optimization-temp-dir, 운영 /var/tmp/f2r) 아래에 두고 끝나면 지운다. ffmpeg가 없으면 503.
 */
@Service
public class AssistantRoomVideoSplit {
  public static final int DEFAULT_TARGET_MB = 30;
  public static final int MIN_TARGET_MB = 5;
  public static final int MAX_TARGET_MB = 100;
  /** 조각 수 상한(300MB ÷ 5MB). */
  static final int MAX_PARTS = 60;
  /** 조각은 글 하나에 이만큼씩 붙인다. */
  static final int PARTS_PER_POST = 5;
  /** 목표를 넘는 조각이 있을 때 다시 자르는 횟수. */
  static final int ATTEMPTS = 4;
  static final long MB = 1024L * 1024;

  /** 나눈 결과: 원본 이름, 조각 수, 조각을 붙인 글들. */
  public record Result(String filename, int parts, int targetMb, List<AssistantRoomService.PostView> posts) {}

  private final AssistantRoomAttachments attachments;
  private final AssistantRoomOwnerFiles files;
  private final ProcessRunner runner;
  private final VideoTranscoder slots;
  private final String ffmpeg;
  private final String ffprobe;
  private final int timeoutSec;
  private final Path tempRoot;

  public AssistantRoomVideoSplit(AssistantRoomAttachments attachments, AssistantRoomOwnerFiles files, ProcessRunner runner,
      VideoTranscoder slots, @Value("${app.video.ffmpeg-path:ffmpeg}") String ffmpeg,
      @Value("${app.video.ffprobe-path:ffprobe}") String ffprobe,
      @Value("${app.video.transcode-timeout-sec:120}") int timeoutSec,
      @Value("${app.video.optimization-temp-dir:${java.io.tmpdir}}") String tempRoot) {
    this.attachments = attachments;
    this.files = files;
    this.runner = runner;
    this.slots = slots;
    this.ffmpeg = ffmpeg;
    this.ffprobe = ffprobe;
    this.timeoutSec = timeoutSec;
    this.tempRoot = Path.of(tempRoot);
  }

  /** 목표 크기(MB): 비었으면 30, 5~100만 받는다. */
  static int targetMb(Integer requested) {
    int mb = requested == null ? DEFAULT_TARGET_MB : requested;
    if (mb < MIN_TARGET_MB || mb > MAX_TARGET_MB)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "나눌 크기는 " + MIN_TARGET_MB + "~" + MAX_TARGET_MB + "MB로 정해 주세요.");
    return mb;
  }

  /** 원장의 방에 있는 영상 첨부를 targetMb 이하 조각으로 나눠 같은 방의 새 글에 붙인다. */
  public Result split(AuthenticatedPrincipal owner, long roomId, long attachmentId, Integer requestedMb) {
    int mb = targetMb(requestedMb);
    var stored = attachments.stored(owner, roomId, attachmentId);
    if (!stored.video())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "영상(mp4·mov·webm) 첨부만 나눌 수 있습니다.");
    long target = mb * MB;
    if (stored.size() <= target)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 " + mb + "MB 이하인 영상입니다. 나누지 않아도 됩니다.");
    try {
      return slots.withSlot(() -> cut(owner, stored, mb, target));
    } catch (VideoTranscoderBusyException busy) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "영상 처리가 혼잡합니다. 잠시 후 다시 시도해 주세요.");
    } catch (VideoToolUnavailableException missing) {
      throw unavailable();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Result cut(AuthenticatedPrincipal owner, AssistantRoomAttachments.Stored stored, int mb, long target)
      throws IOException {
    String ext = AssistantRoomFiles.ext(stored.filename());
    Path work = Files.createTempDirectory(Files.createDirectories(tempRoot), "assistant-room-split-");
    try {
      Path input = work.resolve("input." + ext);
      try (InputStream in = attachments.openRange(stored, 0, stored.size() - 1)) {
        Files.copy(in, input);
      }
      double duration = duration(input);
      List<Path> parts = segments(input, work, ext, duration, stored.size(), target);
      return save(owner, stored, mb, parts);
    } finally {
      deleteTree(work);
    }
  }

  /** ffprobe로 길이(초)를 읽는다. */
  double duration(Path input) throws IOException {
    var out = runner.run(List.of(ffprobe, "-v", "error", "-show_entries", "format=duration",
        "-of", "default=noprint_wrappers=1:nokey=1", input.toString()), timeoutSec);
    if (!out.succeeded()) throw unreadable();
    try {
      double seconds = Double.parseDouble(out.stdout().strip());
      if (!(seconds > 0) || Double.isInfinite(seconds)) throw unreadable();
      return seconds;
    } catch (NumberFormatException e) {
      throw unreadable();
    }
  }

  /** 첫 구간 길이(초): 길이 × 목표 ÷ 크기의 90%, 최소 1초. */
  static double firstSegmentSeconds(double duration, long size, long target) {
    return Math.max(1, Math.floor(duration * target * 0.9 / size));
  }

  /** 가장 큰 조각이 목표를 넘었을 때 다음 구간 길이: 비율만큼 줄이고 10% 더 줄인다(적어도 15%는 줄인다). */
  static double nextSegmentSeconds(double current, long largest, long target) {
    double ratio = Math.min(0.85, (double) target / largest * 0.9);
    return Math.floor(current * ratio);
  }

  /** 조각들을 만든다. 모두 목표 이하가 될 때까지 구간을 줄여 다시 자른다. */
  List<Path> segments(Path input, Path work, String ext, double duration, long size, long target) throws IOException {
    double seconds = firstSegmentSeconds(duration, size, target);
    for (int attempt = 1; attempt <= ATTEMPTS && seconds >= 1; attempt++) {
      Path dir = Files.createDirectories(work.resolve("try-" + attempt));
      var out = runner.run(List.of(ffmpeg, "-v", "error", "-y", "-i", input.toString(), "-map", "0", "-c", "copy",
          "-f", "segment", "-segment_time", String.format(Locale.ROOT, "%.0f", seconds), "-reset_timestamps", "1",
          dir.resolve("part-%03d." + ext).toString()), timeoutSec);
      if (!out.succeeded()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "영상을 나누지 못했습니다. 다른 형식으로 다시 올려 주세요.");
      List<Path> parts;
      try (Stream<Path> listed = Files.list(dir)) {
        parts = listed.filter(p -> p.getFileName().toString().startsWith("part-")).sorted(Comparator.naturalOrder()).toList();
      }
      if (parts.isEmpty()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "영상을 나누지 못했습니다.");
      if (parts.size() > MAX_PARTS)
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "조각이 " + MAX_PARTS + "개를 넘습니다. 더 큰 크기로 나눠 주세요.");
      long largest = 0;
      for (Path part : parts) largest = Math.max(largest, Files.size(part));
      if (largest <= target) return parts;
      seconds = nextSegmentSeconds(seconds, largest, target);
    }
    throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
        "장면 사이 간격(키프레임)이 길어 이 크기 이하로 나눌 수 없습니다. 더 큰 크기로 나눠 주세요.");
  }

  /** 조각 이름: 「원본 1of6.mp4」(파일 이름에는 / 를 쓸 수 없다). */
  static String partName(String original, int index, int total) {
    int dot = original.lastIndexOf('.');
    String stem = original.substring(0, dot);
    String suffix = " " + index + "of" + total + original.substring(dot);
    if (stem.length() + suffix.length() > 180) stem = stem.substring(0, 180 - suffix.length());
    return stem + suffix;
  }

  private Result save(AuthenticatedPrincipal owner, AssistantRoomAttachments.Stored stored, int mb, List<Path> parts) {
    int total = parts.size();
    var posts = new ArrayList<AssistantRoomService.PostView>();
    for (int from = 0; from < total; from += PARTS_PER_POST) {
      int to = Math.min(total, from + PARTS_PER_POST);
      var batch = new ArrayList<AssistantRoomOwnerFiles.Source>();
      for (int i = from; i < to; i++) batch.add(new PathSource(partName(stored.filename(), i + 1, total), parts.get(i)));
      String body = "「" + stored.filename() + "」을 " + mb + "MB 이하 " + total + "개로 나눴습니다 ("
          + (from + 1 == to ? String.valueOf(to) : (from + 1) + "~" + to) + "/" + total + "). 원본은 그대로 있습니다.";
      // 같은 첨부·같은 크기·같은 묶음이면 같은 글: 두 번 눌러도 글이 늘지 않는다.
      String requestId = UUID.nameUUIDFromBytes(("split:" + stored.attachmentId() + ":" + mb + ":" + from)
          .getBytes(StandardCharsets.UTF_8)).toString();
      posts.add(files.postAsCodi(owner, stored.roomId(), requestId, body, batch));
    }
    return new Result(stored.filename(), total, mb, posts);
  }

  record PathSource(String filename, Path path) implements AssistantRoomOwnerFiles.Source {
    @Override
    public InputStream open() throws IOException {
      return Files.newInputStream(path);
    }
  }

  private static void deleteTree(Path dir) {
    try (Stream<Path> walk = Files.walk(dir)) {
      walk.sorted(Comparator.reverseOrder()).forEach(p -> {
        try {
          Files.deleteIfExists(p);
        } catch (IOException ignored) {
          // 남은 임시 파일은 OS가 정리한다.
        }
      });
    } catch (IOException ignored) {
      // 이미 없다.
    }
  }

  static ResponseStatusException unavailable() {
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 서버에서 영상을 나눌 수 없습니다(영상 처리 도구 없음).");
  }

  private static ResponseStatusException unreadable() {
    return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "영상 길이를 읽지 못했습니다. 다른 형식으로 다시 올려 주세요.");
  }
}
