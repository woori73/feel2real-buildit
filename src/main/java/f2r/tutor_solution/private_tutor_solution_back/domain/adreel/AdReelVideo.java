package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 장면을 한 칸씩 그려 ffmpeg로 흘려보내 mp4(세로 1080×1920, 30초)를 만든다. 그림 파일을 디스크에 남기지 않는다. */
@Component
class AdReelVideo {
  static final int FPS = 30;
  /** 한 편에 걸릴 수 있는 가장 긴 시간. 보통은 1분 안쪽이다. */
  private static final int LIMIT_SECONDS = 420;

  private final String ffmpeg;
  private final AdReelVoice voice;

  AdReelVideo(@Value("${app.video.ffmpeg-path:ffmpeg}") String ffmpeg, AdReelVoice voice) {
    this.ffmpeg = ffmpeg;
    this.voice = voice;
  }

  byte[] make(AdReelSpec spec) throws IOException {
    var sound = voice.of(spec);
    Path out = Files.createTempFile("ad-reel-", ".mp4"), said = null, song = null;
    Process process = null;
    try {
      if (sound.wav() != null) Files.write(said = Files.createTempFile("ad-reel-", ".wav"), sound.wav());
      if (spec.music() != AdReelSpec.Music.NONE) {
        try (var in = new ClassPathResource("ad-reel/music/" + spec.music().name().toLowerCase(Locale.ROOT) + ".mp3").getInputStream()) {
          Files.copy(in, song = Files.createTempFile("ad-reel-", ".mp3"), StandardCopyOption.REPLACE_EXISTING);
        }
      }
      process = new ProcessBuilder(command(out, said, song)).redirectOutput(ProcessBuilder.Redirect.DISCARD)
          .redirectError(ProcessBuilder.Redirect.DISCARD).start();
      Process running = process;
      // 그리는 쪽이 막혀도 정해진 시간이 지나면 끝낸다.
      var guard = CompletableFuture.delayedExecutor(LIMIT_SECONDS, TimeUnit.SECONDS);
      CompletableFuture.runAsync(running::destroyForcibly, guard);
      var painter = new AdReelPainter(said == null ? spec.silent() : spec, sound.seconds());
      BufferedImage image = AdReelPainter.canvas();
      byte[] pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
      try (OutputStream in = process.getOutputStream()) {
        for (int i = 0; i < AdReelSpec.SECONDS * FPS; i++) {
          painter.frame(image, (double) i / FPS);
          in.write(pixels);
        }
      }
      if (process.waitFor() != 0) throw new IOException("ad_reel_encode_failed");
      return Files.readAllBytes(out);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("ad_reel_stopped");
    } finally {
      if (process != null) process.destroyForcibly();
      Files.deleteIfExists(out);
      if (said != null) Files.deleteIfExists(said);
      if (song != null) Files.deleteIfExists(song);
    }
  }

  private List<String> command(Path out, Path said, Path song) {
    var command = new ArrayList<>(List.of(ffmpeg, "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", AdReelPainter.WIDTH + "x" + AdReelPainter.HEIGHT,
        "-r", String.valueOf(FPS), "-i", "pipe:0"));
    // 목소리는 휴대폰에서 듣기 알맞은 크기로 맞춘다.
    if (said == null && song == null) command.addAll(List.of("-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo"));
    if (said != null) command.addAll(List.of("-i", said.toString()));
    if (song != null) command.addAll(List.of("-i", song.toString()));
    String loud = "loudnorm=I=-16:TP=-1.5", end = "apad=whole_dur=30,afade=t=out:st=28.3:d=1.7";
    if (said != null && song != null)
      // 말이 나오는 동안 음악을 낮춘다.
      command.addAll(List.of("-filter_complex", "[1:a]" + loud + ",aresample=44100,aformat=channel_layouts=stereo,asplit[v][k];[2:a]loudnorm=I=-24:TP=-3,aresample=44100,aformat=channel_layouts=stereo," + end
          + "[m];[m][k]sidechaincompress=threshold=0.03:ratio=6:attack=80:release=500[low];[v][low]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.85[a]", "-map", "0:v", "-map", "[a]"));
    else if (said != null || song != null) command.addAll(List.of("-af", song == null ? loud : loud + "," + end));
    command.addAll(List.of("-t", "30", "-ar", "44100", "-ac", "2"));
    command.addAll(List.of("-shortest", "-threads", "2",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart", out.toString()));
    return command;
  }

  /** 장면 하나의 미리 보기 그림. 화면에는 작게 보이므로 반으로 줄인다. */
  static byte[] still(AdReelSpec spec, int index) {
    BufferedImage full = AdReelPainter.canvas();
    new AdReelPainter(spec).still(full, index);
    var half = new BufferedImage(AdReelPainter.WIDTH / 2, AdReelPainter.HEIGHT / 2, BufferedImage.TYPE_3BYTE_BGR);
    var g = half.createGraphics();
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(full, 0, 0, half.getWidth(), half.getHeight(), null);
    g.dispose();
    var out = new ByteArrayOutputStream();
    try {
      ImageIO.write(half, "jpg", out);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toByteArray();
  }
}
