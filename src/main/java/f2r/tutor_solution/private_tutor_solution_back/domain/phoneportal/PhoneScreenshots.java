package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.InstantSource;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 휴대폰 화면 사진: 상단 알림줄과 비밀번호 칸을 검게 칠하고 줄인 JPEG로 바꾼다. 저장은 본인만, 24시간.
 */
@Component
public class PhoneScreenshots {
  static final Duration KEEP = Duration.ofHours(24);
  static final int MAX_WIDTH = 720;
  /** 상단 알림줄(카톡·문자 미리보기가 뜨는 곳)의 높이 비율. */
  static final double STATUS_BAR = 0.04;

  private final PhonePortalStore store;
  private final InstantSource clock;

  PhoneScreenshots(PhonePortalStore store, InstantSource clock) {
    this.store = store;
    this.clock = clock;
  }

  /** Portal screenshot 결과(base64 PNG)를 가린 JPEG로. 읽을 수 없으면 null. */
  static byte[] masked(String base64Png, int screenWidth, int screenHeight, List<int[]> hide) {
    try {
      BufferedImage source = ImageIO.read(new ByteArrayInputStream(Base64.getMimeDecoder().decode(base64Png)));
      if (source == null) return null;
      int w = source.getWidth(), h = source.getHeight();
      double sx = screenWidth > 0 ? (double) w / screenWidth : 1, sy = screenHeight > 0 ? (double) h / screenHeight : 1;
      double scale = Math.min(1, (double) MAX_WIDTH / w);
      int ow = Math.max(1, (int) Math.round(w * scale)), oh = Math.max(1, (int) Math.round(h * scale));
      var out = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = out.createGraphics();
      try {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, 0, 0, ow, oh, null);
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, ow, (int) Math.ceil(oh * STATUS_BAR));
        for (int[] r : hide)
          g.fillRect((int) (r[0] * sx * scale), (int) (r[1] * sy * scale),
              (int) Math.ceil((r[2] - r[0]) * sx * scale), (int) Math.ceil((r[3] - r[1]) * sy * scale));
      } finally {
        g.dispose();
      }
      return jpeg(out);
    } catch (IOException | IllegalArgumentException unreadable) {
      return null;
    }
  }

  private static byte[] jpeg(BufferedImage image) throws IOException {
    var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    var bytes = new ByteArrayOutputStream();
    try (var stream = ImageIO.createImageOutputStream(bytes)) {
      writer.setOutput(stream);
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(0.7f);
      writer.write(null, new IIOImage(image, null, null), param);
    } finally {
      writer.dispose();
    }
    return bytes.toByteArray();
  }

  /** 가린 사진을 24시간 보관하고 id를 돌려준다. */
  String keep(long userId, String runId, byte[] jpeg) {
    String id = UUID.randomUUID().toString();
    var now = clock.instant();
    store.saveScreen(id, userId, runId, jpeg, now, now.plus(KEEP));
    return id;
  }

  public Optional<byte[]> read(long userId, String id) {
    return store.screen(id, userId, clock.instant());
  }

  @Scheduled(fixedDelay = 3_600_000)
  void purge() {
    store.purgeScreens(clock.instant());
  }
}
