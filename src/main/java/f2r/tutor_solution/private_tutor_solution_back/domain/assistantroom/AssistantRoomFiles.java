package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서방 첨부 파일 받기 규칙. 형식은 확장자와 첫 바이트(매직 넘버)를 함께 본다 — 브라우저·비서가 보낸 Content-Type은 믿지 않는다.
 * 서버는 파일을 열어 실행하거나 변환하지 않고 그대로 비공개 저장소에 둔다.
 */
final class AssistantRoomFiles {
  /** 영상이 아닌 파일 하나의 상한. */
  static final long MAX_BYTES = 10L * 1024 * 1024;
  /** 영상(mp4·mov·webm) 파일 하나의 상한(원장 결정 2026-12-14: 화면 녹화 영상). */
  static final long MAX_VIDEO_BYTES = 300L * 1024 * 1024;
  static final int MAX_PER_POST = 5;
  static final String ACCEPT = ".xlsx,.xls,.csv,.pdf,.jpg,.jpeg,.png,.mp4,.mov,.webm";
  static final Map<String, String> TYPES = Map.ofEntries(
      Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
      Map.entry("xls", "application/vnd.ms-excel"),
      Map.entry("csv", "text/csv"),
      Map.entry("pdf", "application/pdf"),
      Map.entry("jpg", "image/jpeg"),
      Map.entry("jpeg", "image/jpeg"),
      Map.entry("png", "image/png"),
      Map.entry("mp4", "video/mp4"),
      Map.entry("mov", "video/quicktime"),
      Map.entry("webm", "video/webm"));
  private static final Pattern NAME = Pattern.compile("[^/\\\\\\p{Cntrl}]{1,180}");
  /** 카드·계좌 번호처럼 숫자가 10개 이상 이어진 부분(공백·하이픈 포함). 날짜(8자리)는 남는다. */
  private static final Pattern LONG_NUMBER = Pattern.compile("\\d[\\d -]{8,}\\d");
  private static final byte[] OLE = HexFormat.of().parseHex("d0cf11e0a1b11ae1");
  private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a");
  private static final byte[] EBML = HexFormat.of().parseHex("1a45dfa3");

  /** 서버에 잠시 받아 둔 검사 끝난 파일. 닫으면 임시 파일을 지운다. */
  record Staged(Path path, String filename, String contentType, long size, String sha256) implements AutoCloseable {
    @Override
    public void close() throws IOException {
      Files.deleteIfExists(path);
    }
  }

  private AssistantRoomFiles() {}

  /** 파일 이름: 경로를 떼고 1~180자 한 줄, 허용 확장자, 긴 숫자(카드·계좌 번호 형태)는 가린다. */
  static String filename(String raw) {
    String name = raw == null ? "" : raw.strip();
    name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).strip();
    if (!NAME.matcher(name).matches() || name.lastIndexOf('.') <= 0) throw unsupported();
    ext(name);
    Matcher m = LONG_NUMBER.matcher(name);
    StringBuilder out = new StringBuilder();
    while (m.find()) {
      long digits = m.group().chars().filter(Character::isDigit).count();
      m.appendReplacement(out, digits >= 10 ? "****" : Matcher.quoteReplacement(m.group()));
    }
    m.appendTail(out);
    return out.toString();
  }

  static String ext(String name) {
    String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    if (!TYPES.containsKey(ext)) throw unsupported();
    return ext;
  }

  static String contentType(String filename) {
    return TYPES.get(ext(filename));
  }

  /** 영상 형식(mp4·mov·webm)인가. */
  static boolean video(String filename) {
    return TYPES.get(ext(filename)).startsWith("video/");
  }

  /** 이 파일 이름의 크기 상한: 영상 300MB, 그 밖 10MB. */
  static long maxBytes(String filename) {
    return video(filename) ? MAX_VIDEO_BYTES : MAX_BYTES;
  }

  /**
   * 받아서 크기(영상 300MB·그 밖 10MB)·형식(첫 바이트)을 확인한 뒤 임시 파일로 둔다. 받는 동안 임시 파일에 흘려 쓰며 해시를 함께 구하므로
   * 큰 영상도 메모리에 올리지 않는다. 실패하면 임시 파일은 남지 않는다.
   */
  static Staged stage(String rawName, InputStream in) throws IOException {
    return stage(rawName, in, maxBytes(filename(rawName)));
  }

  /** {@link #stage(String, InputStream)}를 정한 상한(max)으로. */
  static Staged stage(String rawName, InputStream in, long max) throws IOException {
    String name = filename(rawName);
    Path temp = Files.createTempFile("assistant-room-", ".upload");
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      long size = 0;
      try (var out = new DigestOutputStream(Files.newOutputStream(temp), sha)) {
        byte[] buf = new byte[32768];
        int n;
        while ((n = in.read(buf)) != -1) {
          size += n;
          if (size > max) throw tooLarge();
          out.write(buf, 0, n);
        }
      }
      if (size == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "빈 파일은 올릴 수 없습니다.");
      if (!sniff(ext(name), temp))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "파일 내용이 확장자와 맞지 않습니다: " + name);
      return new Staged(temp, name, contentType(name), size, HexFormat.of().formatHex(sha.digest()));
    } catch (NoSuchAlgorithmException e) {
      Files.deleteIfExists(temp);
      throw new IllegalStateException(e);
    } catch (IOException | RuntimeException e) {
      Files.deleteIfExists(temp);
      throw e;
    }
  }

  /** 확장자와 실제 내용이 맞는지 첫 바이트로 본다. 매크로가 든 xlsx와 HTML·NUL이 섞인 csv는 거절한다. */
  static boolean sniff(String ext, Path file) throws IOException {
    byte[] head;
    try (var in = Files.newInputStream(file)) {
      head = in.readNBytes(65536);
    }
    return switch (ext) {
      case "jpg", "jpeg" -> head.length >= 3 && head[0] == (byte) 0xFF && head[1] == (byte) 0xD8 && head[2] == (byte) 0xFF;
      case "png" -> head.length >= 8 && Arrays.equals(Arrays.copyOf(head, 8), PNG);
      case "pdf" -> new String(head, 0, Math.min(5, head.length), StandardCharsets.ISO_8859_1).equals("%PDF-");
      case "xls" -> head.length >= 8 && Arrays.equals(Arrays.copyOf(head, 8), OLE);
      case "xlsx" -> workbook(file);
      case "csv" -> text(head);
      case "mp4" -> isoMedia(head, false);
      case "mov" -> isoMedia(head, true);
      case "webm" -> head.length >= 4 && Arrays.equals(Arrays.copyOf(head, 4), EBML);
      default -> false;
    };
  }

  /**
   * ISO 기반 미디어(mp4·mov): 4번째 바이트부터 「ftyp」 상자. mov는 「qt  」 상표만 쓰는 옛 파일도 있어 첫 상자가 moov·mdat·wide·free인 것도 받는다.
   */
  static boolean isoMedia(byte[] head, boolean quickTime) {
    if (head.length < 12) return false;
    String box = new String(head, 4, 4, StandardCharsets.ISO_8859_1);
    if ("ftyp".equals(box)) return true;
    return quickTime && List.of("moov", "mdat", "wide", "free").contains(box);
  }

  private static boolean workbook(Path file) throws IOException {
    try (var zip = new ZipFile(file.toFile())) {
      if (zip.size() > 5000 || zip.getEntry("xl/workbook.xml") == null || zip.getEntry("[Content_Types].xml") == null)
        return false;
      return zip.stream().noneMatch(e -> e.getName().toLowerCase(Locale.ROOT).endsWith("vbaproject.bin"));
    } catch (ZipException e) {
      return false;
    }
  }

  private static boolean text(byte[] head) {
    for (byte b : head) if (b == 0) return false;
    String start = new String(head, 0, Math.min(64, head.length), StandardCharsets.ISO_8859_1)
        .replace("﻿", "").replace("ï»¿", "").stripLeading().toLowerCase(Locale.ROOT);
    return !start.startsWith("<");
  }

  static ResponseStatusException unsupported() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "xlsx·xls·csv·pdf·jpg·png·mp4·mov·webm 파일만 올릴 수 있습니다.");
  }

  static ResponseStatusException tooLarge() {
    return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "파일 하나는 10MB(영상 mp4·mov·webm은 300MB)까지 올릴 수 있습니다.");
  }

  static ResponseStatusException tooMany() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "글 하나에 파일은 " + MAX_PER_POST + "개까지 올릴 수 있습니다.");
  }
}
