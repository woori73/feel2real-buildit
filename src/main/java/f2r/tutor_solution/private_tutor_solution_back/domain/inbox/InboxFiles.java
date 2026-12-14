package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import static f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles.MAX_BYTES;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class InboxFiles {
  static final Set<String> TYPES =
      Set.of("png", "jpg", "jpeg", "webp", "pdf", "hwpx", "docx", "xlsx");

  static String ext(String name) {
    if (name == null || name.length() > 180 || !name.matches("[^/\\\\\\p{Cntrl}]+\\.[A-Za-z0-9]+"))
      throw invalid();
    String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    if (!TYPES.contains(ext)) throw invalid();
    return ext;
  }

  static boolean photo(String name) {
    return Set.of("png", "jpg", "jpeg", "webp").contains(ext(name));
  }

  static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "허용되는 첨부 파일을 확인해 주세요.");
  }

  static long copy(InputStream in, Path dest) throws IOException {
    try (var out = Files.newOutputStream(dest)) {
      long size = 0;
      byte[] buf = new byte[32768];
      int n;
      while ((n = in.read(buf)) != -1) {
        size += n;
        if (size > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        out.write(buf, 0, n);
      }
      if (size == 0) throw invalid();
      return size;
    }
  }

  static void validate(String name, Path file) throws IOException {
    byte[] h;
    try (var in = Files.newInputStream(file)) {
      h = in.readNBytes(12);
    }
    String magic = new String(h, java.nio.charset.StandardCharsets.ISO_8859_1);
    boolean ok =
        switch (ext(name)) {
          case "jpg", "jpeg" ->
              h.length >= 3 && h[0] == (byte) 255 && h[1] == (byte) 216 && h[2] == (byte) 255;
          case "png" ->
              Arrays.equals(Arrays.copyOf(h, 8), HexFormat.of().parseHex("89504e470d0a1a0a"));
          case "webp" -> magic.startsWith("RIFF") && magic.endsWith("WEBP");
          case "pdf" -> magic.startsWith("%PDF-");
          default -> office(ext(name), file);
        };
    if (!ok) throw invalid();
  }

  static boolean office(String ext, Path file) throws IOException {
    try (var zip = new ZipFile(file.toFile())) {
      String required =
          switch (ext) {
            case "hwpx" -> "Contents/section0.xml";
            case "docx" -> "word/document.xml";
            default -> "xl/workbook.xml";
          };
      if (zip.size() > 5000
          || zip.getEntry(required) == null
          || zip.getEntry(ext.equals("hwpx") ? "Contents/header.xml" : "[Content_Types].xml")
              == null) return false;
      return zip.stream()
          .noneMatch(e -> e.getName().toLowerCase(Locale.ROOT).endsWith("vbaproject.bin"));
    } catch (java.util.zip.ZipException e) {
      return false;
    }
  }
}
