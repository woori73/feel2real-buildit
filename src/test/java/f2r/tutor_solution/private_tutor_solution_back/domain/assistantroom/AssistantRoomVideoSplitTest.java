package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.DefaultProcessRunner;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.ProcessRunner;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.VideoToolUnavailableException;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.video.VideoTranscoder;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomVideoSplitTest {
  static final long MB = 1024L * 1024;

  @TempDir Path temp;
  final AssistantRoomAttachments attachments = mock();
  final AssistantRoomOwnerFiles files = mock();
  final ProcessRunner runner = mock();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final List<String> segmentTimes = new ArrayList<>();
  final List<List<String>> postedNames = new ArrayList<>();
  final List<String> postedBodies = new ArrayList<>();
  AssistantRoomVideoSplit sut;

  AssistantRoomVideoSplit split(ProcessRunner runner, int slots) {
    return new AssistantRoomVideoSplit(attachments, files, runner,
        new VideoTranscoder(runner, "ffmpeg", "ffprobe", 120, slots), "ffmpeg", "ffprobe", 120, temp.toString());
  }

  void storedVideo(long size) throws IOException {
    var stored = new AssistantRoomAttachments.Stored(5L, 1L, 20L, "수업 녹화.mp4", "video/mp4", size, "k");
    when(attachments.stored(owner, 1L, 5L)).thenReturn(stored);
    when(attachments.openRange(eq(stored), anyLong(), anyLong())).thenAnswer(call -> new ByteArrayInputStream(new byte[16]));
  }

  /** ffprobe는 길이 60초, ffmpeg는 구간 길이에 맞춰 조각 파일(크기는 sizes가 정함)을 만든다. */
  void fakeTools(java.util.function.IntFunction<long[]> sizesForSeconds) throws IOException {
    when(runner.run(anyList(), anyInt())).thenAnswer(call -> {
      List<String> command = call.getArgument(0);
      if (command.getFirst().equals("ffprobe")) return new ProcessRunner.ProcessOutput(0, "60.000000\n", "");
      String seconds = command.get(command.indexOf("-segment_time") + 1);
      segmentTimes.add(seconds);
      String pattern = command.getLast();
      long[] sizes = sizesForSeconds.apply(Integer.parseInt(seconds));
      for (int i = 0; i < sizes.length; i++) {
        Path part = Path.of(String.format(pattern, i));
        try (var channel = java.nio.channels.FileChannel.open(part, java.nio.file.StandardOpenOption.CREATE_NEW,
            java.nio.file.StandardOpenOption.WRITE)) {
          channel.position(sizes[i] - 1);
          channel.write(java.nio.ByteBuffer.wrap(new byte[] {0}));
        }
      }
      return new ProcessRunner.ProcessOutput(0, "", "");
    });
  }

  @BeforeEach
  void givenSplitterWithMockedTools() {
    sut = split(runner, 2);
    when(files.postAsCodi(eq(owner), eq(1L), anyString(), anyString(), anyList())).thenAnswer(call -> {
      List<AssistantRoomOwnerFiles.Source> sources = call.getArgument(4);
      postedNames.add(sources.stream().map(AssistantRoomOwnerFiles.Source::filename).toList());
      postedBodies.add(call.getArgument(3));
      return new AssistantRoomService.PostView(100L + postedNames.size(), "코디", "CODI", null, call.getArgument(3), null, "t");
    });
  }

  long[] even(int count, long size) {
    long[] sizes = new long[count];
    java.util.Arrays.fill(sizes, size);
    return sizes;
  }

  @Test
  void given170MbVideo_whenSplitInto30Mb_thenSixPartsPostedFivePerPostWithoutReencoding() throws Exception {
    // given
    storedVideo(170 * MB);
    fakeTools(seconds -> even(6, 28 * MB));

    // when
    var result = sut.split(owner, 1L, 5L, null);

    // then
    assertThat(result.parts()).isEqualTo(6);
    assertThat(result.targetMb()).isEqualTo(30);
    assertThat(postedNames).containsExactly(
        List.of("수업 녹화 1of6.mp4", "수업 녹화 2of6.mp4", "수업 녹화 3of6.mp4", "수업 녹화 4of6.mp4", "수업 녹화 5of6.mp4"),
        List.of("수업 녹화 6of6.mp4"));
    assertThat(postedBodies.getFirst()).contains("30MB 이하 6개", "1~5/6");
    assertThat(postedBodies.getLast()).contains("6/6");
    assertThat(segmentTimes).containsExactly("9"); // floor(60 × 30 × 0.9 ÷ 170)
    var ffmpeg = org.mockito.ArgumentCaptor.forClass(List.class);
    verify(runner, times(2)).run(ffmpeg.capture(), eq(120));
    assertThat((List<String>) ffmpeg.getAllValues().getLast()).contains("-c", "copy", "-f", "segment", "-reset_timestamps", "1");
    try (Stream<Path> left = Files.list(temp)) {
      assertThat(left).isEmpty();
    }
  }

  @Test
  void givenOnePartStillTooBig_whenSplit_thenRetriedWithShorterSegments() throws Exception {
    // given: 첫 시도(9초)에는 40MB 조각이 하나 생긴다
    storedVideo(170 * MB);
    fakeTools(seconds -> seconds >= 9 ? new long[] {40 * MB, 20 * MB} : even(8, 25 * MB));

    // when
    var result = sut.split(owner, 1L, 5L, 30);

    // then
    assertThat(segmentTimes).hasSize(2);
    assertThat(Integer.parseInt(segmentTimes.get(1))).isLessThan(9);
    assertThat(result.parts()).isEqualTo(8);
  }

  @Test
  void givenKeyframesTooSparse_whenEveryAttemptTooBig_then422() throws Exception {
    // given
    storedVideo(170 * MB);
    fakeTools(seconds -> new long[] {50 * MB});

    // when / then
    assertThatThrownBy(() -> sut.split(owner, 1L, 5L, 30))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("422");
    verifyNoInteractions(files);
  }

  @Test
  void givenFfmpegMissing_whenSplit_then503WithPlainMessage() throws Exception {
    // given
    storedVideo(170 * MB);
    when(runner.run(anyList(), anyInt())).thenThrow(new VideoToolUnavailableException("x", new IOException()));

    // when / then
    assertThatThrownBy(() -> sut.split(owner, 1L, 5L, null))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(503))
        .hasMessageContaining("영상을 나눌 수 없습니다");
  }

  @Test
  void givenAllVideoSlotsBusy_whenSplit_then503() throws Exception {
    // given
    sut = split(runner, 0);
    storedVideo(170 * MB);

    // when / then
    assertThatThrownBy(() -> sut.split(owner, 1L, 5L, null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("혼잡");
    verifyNoInteractions(runner);
  }

  @Test
  void givenNonVideoOrSmallVideoOrBadTarget_whenSplit_thenRejectedBeforeTools() throws Exception {
    // given
    when(attachments.stored(owner, 1L, 6L)).thenReturn(
        new AssistantRoomAttachments.Stored(6L, 1L, 20L, "카드.csv", "text/csv", 100 * MB, "k"));
    storedVideo(20 * MB);

    // when / then
    assertThatThrownBy(() -> sut.split(owner, 1L, 6L, null)).hasMessageContaining("영상");
    assertThatThrownBy(() -> sut.split(owner, 1L, 5L, null)).hasMessageContaining("이미 30MB 이하");
    assertThatThrownBy(() -> sut.split(owner, 1L, 5L, 4)).hasMessageContaining("5~100MB");
    assertThatThrownBy(() -> sut.split(owner, 1L, 5L, 101)).hasMessageContaining("5~100MB");
    verifyNoInteractions(runner);
  }

  @Test
  void givenDurationSizeTarget_whenSegmentLengthComputed_thenNinetyPercentAndShrinksOnRetry() {
    // given / when / then
    assertThat(AssistantRoomVideoSplit.firstSegmentSeconds(60, 170 * MB, 30 * MB)).isEqualTo(9);
    assertThat(AssistantRoomVideoSplit.firstSegmentSeconds(2, 300 * MB, 5 * MB)).isEqualTo(1);
    assertThat(AssistantRoomVideoSplit.nextSegmentSeconds(10, 40 * MB, 30 * MB)).isEqualTo(6);
    assertThat(AssistantRoomVideoSplit.nextSegmentSeconds(10, 31 * MB, 30 * MB)).isEqualTo(8);
  }

  @Test
  void givenLongName_whenPartNamed_thenSuffixKeptWithin180Chars() {
    // given
    String longName = "가".repeat(178) + ".mp4";

    // when
    String part = AssistantRoomVideoSplit.partName(longName, 3, 12);

    // then
    assertThat(part).endsWith(" 3of12.mp4").hasSizeLessThanOrEqualTo(180);
    assertThat(AssistantRoomVideoSplit.partName("a.webm", 1, 2)).isEqualTo("a 1of2.webm");
    assertThat(AssistantRoomFiles.filename(part)).isEqualTo(part);
  }

  @Test
  void givenRealFfmpeg_whenSegmenting_thenEveryPartWithinTarget() throws Exception {
    // given: 이 기계에 ffmpeg가 있을 때만(없으면 건너뜀)
    Assumptions.assumeTrue(tool("ffmpeg") && tool("ffprobe"), "ffmpeg not installed");
    var real = split(new DefaultProcessRunner(), 1);
    Path input = temp.resolve("in.mp4");
    var made = new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc=duration=12:size=640x360:rate=25",
        "-c:v", "mpeg4", "-b:v", "2M", "-g", "25", input.toString()).redirectErrorStream(true).start();
    Assumptions.assumeTrue(made.waitFor() == 0 && Files.size(input) > 0, "test video not made");
    long size = Files.size(input);
    long target = size / 3;
    Path work = Files.createDirectories(temp.resolve("work"));

    // when
    var parts = real.segments(input, work, "mp4", real.duration(input), size, target);

    // then
    assertThat(parts.size()).isGreaterThanOrEqualTo(3);
    for (Path part : parts) assertThat(Files.size(part)).isLessThanOrEqualTo(target);
    try (var in = Files.newInputStream(parts.getFirst())) {
      assertThat(AssistantRoomFiles.isoMedia(in.readNBytes(16), false)).isTrue();
    }
  }

  private static boolean tool(String name) {
    try {
      return new ProcessBuilder(name, "-version").redirectErrorStream(true).start().waitFor() == 0;
    } catch (IOException | InterruptedException e) {
      return false;
    }
  }
}
