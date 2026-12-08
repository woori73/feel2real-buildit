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
record CodiGradingPhotos(List<Photo> items, String digest, MultipartFile singleImage) {
  CodiGradingPhotos(List<Photo> items, String digest) { this(items, digest, null); }
  static final long MAX_BYTES = 12L * 1024 * 1024;
  static final int MAX_NORMALIZED_BYTES = 1024 * 1024;
  static final long MAX_PIXELS = 32_000_000;
  static final int MAX_PHOTOS = 20;
  static final int MAX_PDF_PAGES = 8;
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
    MultipartFile singleImage = null;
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
          if (present.size() == 1) singleImage = file;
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
      return new CodiGradingPhotos(List.copyOf(photos), HexFormat.of().formatHex(hash.digest()), singleImage);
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
      if (Math.max(dimension.width(), dimension.height()) > 2000)
        throw tooLarge("사진의 긴 변을 2,000픽셀 이하로 줄여 주세요.");
      var decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(photo.bytes()));
      if (decoded == null) throw invalid();
      decoded.flush();
      return photo;
    } catch (IOException | IllegalArgumentException e) {
      throw invalid();
    }
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "사진(JPG·PNG·WebP) 또는 PDF를 올려 주세요.");
  }
}
