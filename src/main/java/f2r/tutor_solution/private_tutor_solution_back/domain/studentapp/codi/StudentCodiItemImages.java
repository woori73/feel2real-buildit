package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighAppExams;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 학생 코디 my_attempt_review의 문항 그림(12/26 파일럿 리허설 2026-12-13: 예비고1 독해 지문이 그림이라 코디가 「읽을 수 없었다」고 함).
 * <ul>
 *   <li>문항의 발문·지문에 있는 그림 표기 {@code [[img:경로]]}를 찾아, 서버 안 저장소에서 바이트를 읽는다(공개 HTTP로 받지 않는다).
 *       ① 해설에 함께 실린 그림(ReviewView.images, 예비고1 응시 기록) ② 재원생 앱 예비고1 그림(/testprep/img/prehigh/, PreHighAppExams)
 *       ③ 사이트 고정 그림(/naesin/·/testprep/img/, classpath static).</li>
 *   <li>한 번에 {@value #MAX_IMAGES}장까지. 모델이 읽을 수 없는 SVG는 넘기지 않는다.</li>
 *   <li>긴 변이 {@value #MAX_EDGE}px를 넘거나 {@value #MAX_BYTES}바이트를 넘으면 비율을 지켜 줄이고 JPEG로 다시 쓴다.</li>
 *   <li>응시 주인 확인은 부르는 쪽(StudentCodiTools → exams.review)이 이미 했다. 여기서는 그 응시의 문항에 적힌 그림만 읽는다.</li>
 * </ul>
 */
@Component
public class StudentCodiItemImages {
  static final int MAX_IMAGES = 2;
  static final int MAX_EDGE = 1600;
  static final int MAX_BYTES = 600 * 1024;
  static final float JPEG_QUALITY = 0.85f;
  /** 그림 표기. 경로는 사이트 안 그림 폴더만. */
  static final Pattern MARK = Pattern.compile("\\[\\[img:([^\\]\\s]+)]]");
  private static final Pattern SAFE_PATH = Pattern.compile("^/(naesin|testprep/img)/[A-Za-z0-9._/-]+\\.(webp|png|jpe?g|gif)$");
  static final String PREHIGH_PREFIX = "/testprep/img/prehigh/";

  private final PreHighAppExams preHigh;
  private final Function<String, byte[]> files;

  @Autowired
  public StudentCodiItemImages(PreHighAppExams preHigh) {
    this(preHigh, StudentCodiItemImages::classpath);
  }

  StudentCodiItemImages(PreHighAppExams preHigh, Function<String, byte[]> files) {
    this.preHigh = preHigh;
    this.files = files;
  }

  /** 이 문항의 그림(발문 → 지문 → 보기 순, 같은 그림은 한 번, 최대 {@value #MAX_IMAGES}장). 읽지 못한 그림은 건너뛴다. */
  public List<CodiStudentModels.Image> load(ReviewView review, ReviewItem item) {
    var shaped = new ArrayList<Shaped>();
    Map<String, String> embedded = review == null || review.images() == null ? Map.of() : review.images();
    for (String path : paths(item)) {
      if (shaped.size() >= MAX_IMAGES) break;
      byte[] raw = read(path, embedded);
      var image = raw == null || raw.length == 0 ? null : forModel(raw, mime(path));
      if (image != null) shaped.add(image);
    }
    var out = new ArrayList<CodiStudentModels.Image>();
    for (int i = 0; i < shaped.size(); i++)
      out.add(new CodiStudentModels.Image(item.orderNo() + "번 문항 그림 " + (i + 1) + "/" + shaped.size(),
          shaped.get(i).mime(), shaped.get(i).bytes()));
    return out;
  }

  /** 문항 글에 적힌 그림 경로(발문·지문·보기 순, 중복 없이). 사이트 그림 폴더 밖의 경로·SVG는 뺀다. */
  static List<String> paths(ReviewItem item) {
    Set<String> found = new LinkedHashSet<>();
    List<String> texts = new ArrayList<>();
    texts.add(item.prompt());
    texts.add(item.bodyText());
    if (item.choices() != null) texts.addAll(item.choices());
    for (String text : texts) {
      if (text == null) continue;
      Matcher m = MARK.matcher(text);
      while (m.find()) {
        String path = m.group(1);
        if (SAFE_PATH.matcher(path).matches() && !path.contains("..")) found.add(path);
      }
    }
    return List.copyOf(found);
  }

  /** 모델에 넘기는 글에서 그림 표기(사이트 안 경로)를 「[그림]」으로 바꾼다. */
  static String withoutMarks(String text) {
    return text == null ? null : MARK.matcher(text).replaceAll("[그림]");
  }

  private byte[] read(String path, Map<String, String> embedded) {
    try {
      String inline = embedded.get(path);
      if (inline != null) return Base64.getDecoder().decode(inline);
      if (path.startsWith(PREHIGH_PREFIX)) return preHigh == null ? null : preHigh.image(path.substring(PREHIGH_PREFIX.length()));
      return files.apply(path);
    } catch (RuntimeException unreadable) {
      return null;
    }
  }

  /** 사이트 고정 그림(static 폴더). 없으면 null. */
  static byte[] classpath(String path) {
    var resource = new ClassPathResource("static" + path);
    if (!resource.exists()) return null;
    try (InputStream in = resource.getInputStream()) {
      return in.readAllBytes();
    } catch (IOException e) {
      return null;
    }
  }

  static String mime(String path) {
    String p = path.toLowerCase(Locale.ROOT);
    if (p.endsWith(".png")) return "image/png";
    if (p.endsWith(".gif")) return "image/gif";
    if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
    return "image/webp";
  }

  record Shaped(String mime, byte[] bytes) {}

  /**
   * 모델에 보낼 크기로 맞춘다. 작고 가벼우면 원래 바이트 그대로, 크거나 무거우면 줄여서 JPEG로. 그림으로 읽을 수 없으면 null.
   */
  static Shaped forModel(byte[] raw, String mime) {
    BufferedImage decoded;
    try {
      decoded = ImageIO.read(new ByteArrayInputStream(raw));
    } catch (IOException | RuntimeException e) {
      return null;
    }
    if (decoded == null) return null;
    try {
      int w = decoded.getWidth(), h = decoded.getHeight(), longest = Math.max(w, h);
      boolean shrink = longest > MAX_EDGE;
      if (!shrink && raw.length <= MAX_BYTES) return new Shaped(mime, raw);
      double scale = shrink ? (double) MAX_EDGE / longest : 1;
      int nw = Math.max(1, (int) Math.round(w * scale)), nh = Math.max(1, (int) Math.round(h * scale));
      var rgb = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
      var g = rgb.createGraphics();
      try {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(decoded, 0, 0, nw, nh, Color.WHITE, null);
      } finally {
        g.dispose();
      }
      byte[] jpeg = jpeg(rgb);
      rgb.flush();
      if (!shrink && jpeg.length >= raw.length) return new Shaped(mime, raw);
      return new Shaped("image/jpeg", jpeg);
    } catch (IOException e) {
      return null;
    } finally {
      decoded.flush();
    }
  }

  private static byte[] jpeg(BufferedImage image) throws IOException {
    var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    var param = writer.getDefaultWriteParam();
    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
    param.setCompressionQuality(JPEG_QUALITY);
    var out = new ByteArrayOutputStream();
    try (var stream = ImageIO.createImageOutputStream(out)) {
      writer.setOutput(stream);
      writer.write(null, new IIOImage(image, null, null), param);
    } finally {
      writer.dispose();
    }
    return out.toByteArray();
  }
}
