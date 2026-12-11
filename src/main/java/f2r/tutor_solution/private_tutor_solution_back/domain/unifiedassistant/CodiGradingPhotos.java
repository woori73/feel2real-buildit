package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** A batch of grading photos. The user uploads them without labels; Vision decides what each one is. */
record CodiGradingPhotos(List<Photo> items, String digest) {
  static final long MAX_BYTES = 12L * 1024 * 1024;
  static final int MAX_NORMALIZED_BYTES = 1024 * 1024;
  static final long MAX_PIXELS = 32_000_000;
  static final int MAX_PHOTOS = 20;
  static final int MAX_PDF_PAGES = 8;
  /** 모델에 보내는 사진의 긴 변. 시험지 글자가 읽히는 크기이면서 여러 장이 한 요청에 들어가게 한다. */
  static final int MODEL_EDGE = 1600;
  /** 이보다 크면 같은 크기라도 JPEG로 다시 줄인다. */
  static final int MODEL_BYTES = 600 * 1024;
  static final float MODEL_QUALITY = 0.85f;
  record Photo(String role, byte[] bytes, com.anthropic.models.messages.Base64ImageSource.MediaType mediaType) {
    Photo(String role, byte[] jpeg) { this(role, jpeg, com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_JPEG); }
  }

  static CodiGradingPhotos read(ImageSanitizer sanitizer, List<MultipartFile> files) {
    List<MultipartFile> present = files == null ? List.of()
        : files.stream().filter(file -> file != null && !file.isEmpty()).toList();
    if (present.isEmpty()) throw invalid();
    if (present.size() > MAX_PHOTOS) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "사진은 한 번에 " + MAX_PHOTOS + "장까지 올릴 수 있습니다.");
    }
    List<Photo> photos = new ArrayList<>(present.size());
    int index = 1;
    long totalBytes = 0;
    for (MultipartFile file : present) {
      int firstNew = photos.size();
      if (file.getSize() > MAX_BYTES) throw tooLarge("파일은 하나에 12MB까지 올릴 수 있습니다.");
      try {
        byte[] bytes = file.getBytes();
        if (bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-') {
          appendPdf(photos, bytes);
        } else {
          if (photos.size() >= MAX_PHOTOS) throw tooLarge("사진과 PDF 쪽을 합해 20장까지 올려 주세요.");
          photos.add(photo(sanitizer, bytes, "사진 " + index));
        }
        for (int p = firstNew; p < photos.size(); p++) totalBytes += photos.get(p).bytes().length;
        if (totalBytes > 20L * 1024 * 1024) throw tooLarge("첨부 용량을 나누어 보내 주세요.");
        index++;
      } catch (IOException | IllegalArgumentException e) { throw invalid(); }
    }
    try {
      MessageDigest hash = MessageDigest.getInstance("SHA-256");
      for (Photo photo : photos) {
        hash.update(photo.role().getBytes(StandardCharsets.UTF_8));
        hash.update(MessageDigest.getInstance("SHA-256").digest(photo.bytes()));
      }
      return new CodiGradingPhotos(List.copyOf(photos), HexFormat.of().formatHex(hash.digest()));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static ResponseStatusException tooLarge(String text) {
    return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, text);
  }

  private static void appendPdf(List<Photo> photos, byte[] bytes) throws IOException {
    try (var pdf = org.apache.pdfbox.Loader.loadPDF(bytes)) {
      int count = pdf.getNumberOfPages();
      if (pdf.isEncrypted() || count == 0) throw invalid();
      if (count > MAX_PDF_PAGES || count + photos.size() > MAX_PHOTOS)
        throw tooLarge("PDF는 파일당 8쪽, 전체 첨부는 20장까지 올려 주세요.");
      var renderer = new org.apache.pdfbox.rendering.PDFRenderer(pdf);
      renderer.setSubsamplingAllowed(true);
      for (int i = 0; i < count; i++) {
        var box = pdf.getPage(i).getCropBox();
        float edge = Math.max(box.getWidth(), box.getHeight());
        if (!Float.isFinite(edge) || box.getWidth() <= 0 || box.getHeight() <= 0) throw invalid();
        var image = renderer.renderImage(i, Math.min(2f, ImageSanitizer.MAX_DIMENSION / edge),
            org.apache.pdfbox.rendering.ImageType.RGB);
        try (var out = new java.io.ByteArrayOutputStream()) {
          javax.imageio.ImageIO.write(image, "jpeg", out);
          if (out.size() > MAX_NORMALIZED_BYTES) throw tooLarge("PDF 쪽의 크기를 줄여 주세요.");
          photos.add(new Photo("PDF " + (i + 1) + "쪽", out.toByteArray()));
        } finally { image.flush(); }
      }
    }
  }

  private static Photo photo(ImageSanitizer sanitizer, byte[] original, String role) {
    try {
      if (original.length > 5 * 1024 * 1024) throw tooLarge("사진 파일을 5MB 이하로 줄여 주세요.");
      var photo = CodiPhotoPayload.clean(role, original);
      var dimension = sanitizer.readDimension(photo.bytes());
      if (dimension == null || dimension.pixels() > MAX_PIXELS) throw invalid();
      var decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(photo.bytes()));
      if (decoded == null) throw invalid();
      try {
        return forModel(photo, decoded);
      } finally {
        decoded.flush();
      }
    } catch (IOException | IllegalArgumentException e) {
      throw invalid();
    }
  }

  /**
   * 모델에 보낼 크기로 맞춘다: 긴 변이 MODEL_EDGE를 넘으면 비율을 지켜 줄이고, 크거나 무거우면 JPEG(MODEL_QUALITY)로 다시 쓴다.
   * 이미 작고 가벼운 사진은 원래 픽셀 그대로 둔다. 다시 썼는데 더 무거워지면(줄이지 않은 경우) 원래 것을 쓴다.
   */
  static Photo forModel(Photo photo, java.awt.image.BufferedImage image) throws IOException {
    int w = image.getWidth(), h = image.getHeight(), longest = Math.max(w, h);
    boolean shrink = longest > MODEL_EDGE;
    if (!shrink && photo.bytes().length <= MODEL_BYTES) return photo;
    double scale = shrink ? (double) MODEL_EDGE / longest : 1;
    int nw = Math.max(1, (int) Math.round(w * scale)), nh = Math.max(1, (int) Math.round(h * scale));
    var rgb = new java.awt.image.BufferedImage(nw, nh, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var g = rgb.createGraphics();
    try {
      g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(image, 0, 0, nw, nh, java.awt.Color.WHITE, null);
    } finally {
      g.dispose();
    }
    byte[] jpeg = jpeg(rgb, MODEL_QUALITY);
    rgb.flush();
    if (!shrink && jpeg.length >= photo.bytes().length) return photo;
    return new Photo(photo.role(), jpeg);
  }

  private static byte[] jpeg(java.awt.image.BufferedImage image, float quality) throws IOException {
    var writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").next();
    var param = writer.getDefaultWriteParam();
    param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
    param.setCompressionQuality(quality);
    var out = new java.io.ByteArrayOutputStream();
    try (var stream = javax.imageio.ImageIO.createImageOutputStream(out)) {
      writer.setOutput(stream);
      writer.write(null, new javax.imageio.IIOImage(image, null, null), param);
    } finally {
      writer.dispose();
    }
    return out.toByteArray();
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "사진(JPG·PNG·WebP) 또는 PDF를 올려 주세요.");
  }
}
