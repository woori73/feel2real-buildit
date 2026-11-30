package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

record CodiGradingPhotos(List<Photo> items, String digest) {
  static final long MAX_BYTES = 6L * 1024 * 1024;
  static final int MAX_NORMALIZED_BYTES = 1024 * 1024;
  static final long MAX_PIXELS = 32_000_000;
  record Photo(String role, byte[] jpeg) {}

  boolean hasKey() { return items.stream().anyMatch(photo -> "정답지".equals(photo.role())); }

  static CodiGradingPhotos read(ImageSanitizer sanitizer, MultipartFile answer, MultipartFile question, MultipartFile key) {
    List<Photo> photos = new ArrayList<>(3);
    photos.add(photo(sanitizer, answer, "학생 답안"));
    if (question != null) photos.add(photo(sanitizer, question, "문제지"));
    if (key != null) photos.add(photo(sanitizer, key, "정답지"));
    try {
      MessageDigest hash = MessageDigest.getInstance("SHA-256");
      for (Photo photo : photos) {
        hash.update(photo.role().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        hash.update(MessageDigest.getInstance("SHA-256").digest(photo.jpeg()));
      }
      return new CodiGradingPhotos(List.copyOf(photos), HexFormat.of().formatHex(hash.digest()));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Photo photo(ImageSanitizer sanitizer, MultipartFile file, String role) {
    if (file == null || file.isEmpty()) throw invalid();
    if (file.getSize() > MAX_BYTES) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "사진은 한 장에 6MB까지 올릴 수 있습니다.");
    }
    try {
      byte[] original = file.getBytes();
      if (!supported(original)) throw invalid();
      var dimension = sanitizer.readDimension(original);
      if (dimension == null || dimension.pixels() > MAX_PIXELS) throw invalid();
      byte[] jpeg = sanitizer.reencodeToJpeg(original, "codi-grading");
      if (jpeg.length > MAX_NORMALIZED_BYTES) throw invalid();
      return new Photo(role, jpeg);
    } catch (IOException | IllegalArgumentException e) {
      throw invalid();
    }
  }

  private static boolean supported(byte[] b) {
    return b.length >= 12 && (
        (b[0] & 255) == 255 && (b[1] & 255) == 216 && (b[2] & 255) == 255
        || (b[0] & 255) == 137 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
        || b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P');
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "이름을 가린 JPG·PNG·WebP 사진을 확인해 주세요.");
  }
}
