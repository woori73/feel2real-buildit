package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.models.messages.Base64ImageSource.MediaType;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

// Copy the coded pixels without forwarding filenames, thumbnails, EXIF, text chunks or trailing bytes.
public final class CodiPhotoPayload {
  private CodiPhotoPayload() {}

  /** 메타데이터를 뺀 사진(학원 전용 코디 학생 사진 풀이도 같은 정리를 쓴다). */
  public record Clean(byte[] bytes, MediaType mediaType) {}

  public static Clean clean(byte[] bytes) throws IOException {
    var photo = clean("PHOTO", bytes);
    return new Clean(photo.bytes(), photo.mediaType());
  }
  private static final Set<String> PNG_CHUNKS = Set.of("IHDR","PLTE","IDAT","IEND","tRNS","gAMA","cHRM","sRGB");

  static CodiGradingPhotos.Photo clean(String role, byte[] bytes) throws IOException {
    if (bytes.length < 12) throw invalid();
    if ((bytes[0] & 255) == 255 && (bytes[1] & 255) == 216)
      return new CodiGradingPhotos.Photo(role, jpeg(bytes), MediaType.IMAGE_JPEG);
    if ((bytes[0] & 255) == 137 && tag(bytes,1).startsWith("PNG"))
      return new CodiGradingPhotos.Photo(role, png(bytes), MediaType.IMAGE_PNG);
    if (tag(bytes,0).equals("RIFF") && tag(bytes,8).equals("WEBP"))
      return new CodiGradingPhotos.Photo(role, webp(bytes), MediaType.IMAGE_WEBP);
    throw invalid();
  }

  private static byte[] jpeg(byte[] b) throws IOException {
    var out = new ByteArrayOutputStream();
    out.write(b,0,2);
    int pos = 2;
    while (pos < b.length) {
      if ((b[pos++] & 255) != 255) throw invalid();
      while (pos < b.length && (b[pos] & 255) == 255) pos++;
      if (pos >= b.length) throw invalid();
      int marker = b[pos++] & 255;
      if (marker == 0xd9) {
        out.write(255); out.write(marker);
        return out.toByteArray();
      }
      if (pos + 2 > b.length) throw invalid();
      int size = ((b[pos] & 255) << 8) | (b[pos + 1] & 255);
      if (size < 2 || size > b.length - pos) throw invalid();
      if ((marker < 0xe0 || marker > 0xef) && marker != 0xfe) {
        out.write(255); out.write(marker); out.write(b,pos,size);
      }
      pos += size;
      if (marker == 0xda) {
        int start = pos;
        while (pos + 1 < b.length) {
          if ((b[pos] & 255) != 255) { pos++; continue; }
          int next = b[pos + 1] & 255;
          if (next == 255) { pos++; continue; }
          if (next != 0 && (next < 0xd0 || next > 0xd7)) break;
          pos += 2;
        }
        out.write(b,start,pos-start);
      }
    }
    throw invalid();
  }

  private static byte[] png(byte[] b) throws IOException {
    var out = new ByteArrayOutputStream();
    out.write(b,0,8);
    for (int p=8; p<=b.length-12;) {
      int len = ByteBuffer.wrap(b,p,4).getInt();
      if (len < 0 || len > b.length-p-12) throw invalid();
      String type = tag(b,p+4);
      if (PNG_CHUNKS.contains(type)) out.write(b,p,len+12);
      if (type.equals("IEND")) return out.toByteArray();
      p += len+12;
    }
    throw invalid();
  }

  private static byte[] webp(byte[] b) throws IOException {
    var out = new ByteArrayOutputStream();
    out.write(b,0,12);
    int end = ByteBuffer.wrap(b,4,4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    if (end < 4 || end > b.length-8) throw invalid();
    end += 8;
    for (int p=12; p<end;) {
      if (p > end-8) throw invalid();
      String type = tag(b,p);
      int len = ByteBuffer.wrap(b,p+4,4).order(ByteOrder.LITTLE_ENDIAN).getInt();
      if (len < 0 || len > end-p-8 || len+(len&1) > end-p-8) throw invalid();
      int size = 8+len+(len&1);
      if (type.equals("VP8X")) {
        if (len != 10 || (b[p+8]&2) != 0) throw invalid();
        out.write(b,p,8); out.write(b[p+8]&0x10); out.write(b,p+9,9);
      } else if (type.equals("ALPH") || type.equals("VP8 ") || type.equals("VP8L")) {
        out.write(b,p,size);
      }
      p += size;
    }
    byte[] result = out.toByteArray();
    ByteBuffer.wrap(result,4,4).order(ByteOrder.LITTLE_ENDIAN).putInt(result.length-8);
    return result;
  }

  private static String tag(byte[] bytes, int offset) {
    return new String(bytes,offset,4,StandardCharsets.US_ASCII);
  }

  private static IOException invalid() { return new IOException("지원하지 않는 사진입니다."); }
}
