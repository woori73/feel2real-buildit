package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 코디 문서를 한글(HWPX) 파일로 만든다(원장 2026-12-16 「요약을 한글 프로그램 문서로」).
 * 시험지 틀(exam-hwpx/base.hwpx)의 글꼴·문단 모양만 빌리고, 본문은 제목 + 문단으로 새로 쓴다.
 * 「# 」·「■ 」로 시작하는 줄은 굵은 소제목, 「- 」·「• 」는 그대로 한 문단.
 */
final class CodiHwpx {
  static final String MIME = "application/hwp+zip";
  private static final String TEMPLATE = "/exam-hwpx/base.hwpx";
  private static final String SECTION = "Contents/section0.xml";
  private static final String PREVIEW = "Preview/PrvText.txt";
  private static final String MANIFEST = "Contents/content.hpf";
  /** 제목 줄: 가운데(문단 20)·16pt(글자 5). 소제목: 굵게(글자 7). 본문: 양쪽(문단 0)·10pt(글자 0). */
  private static final String TITLE = "<hp:p id=\"%d\" paraPrIDRef=\"20\" styleIDRef=\"0\" pageBreak=\"0\" columnBreak=\"0\" merged=\"0\"><hp:run charPrIDRef=\"5\"><hp:t>%s</hp:t></hp:run></hp:p>";
  private static final String HEAD = "<hp:p id=\"%d\" paraPrIDRef=\"0\" styleIDRef=\"0\" pageBreak=\"0\" columnBreak=\"0\" merged=\"0\"><hp:run charPrIDRef=\"7\"><hp:t>%s</hp:t></hp:run></hp:p>";
  private static final String BODY = "<hp:p id=\"%d\" paraPrIDRef=\"0\" styleIDRef=\"0\" pageBreak=\"0\" columnBreak=\"0\" merged=\"0\"><hp:run charPrIDRef=\"0\"><hp:t>%s</hp:t></hp:run></hp:p>";

  private CodiHwpx() {}

  /** 제목과 본문으로 HWPX 파일 바이트를 만든다. */
  static byte[] build(String title, String body) {
    Map<String, byte[]> parts = template();
    String section = new String(parts.get(SECTION), StandardCharsets.UTF_8);
    parts.put(SECTION, section(section, title, body).getBytes(StandardCharsets.UTF_8));
    parts.put(PREVIEW, preview(title, body).getBytes(StandardCharsets.UTF_8));
    String manifest = new String(parts.get(MANIFEST), StandardCharsets.UTF_8)
        .replaceAll("<opf:item id=\"image1\"[^>]*/>", "");
    parts.put(MANIFEST, manifest.getBytes(StandardCharsets.UTF_8));
    parts.keySet().removeIf(name -> name.startsWith("BinData/") || name.equals("Preview/PrvImage.png")
        || name.equals("META-INF/rhwp-hwp5-origin"));
    return zip(parts);
  }

  /** 틀의 쪽 설정(secPr)만 남기고 머리말·꼬리말·표·두 단을 빼고 제목·문단을 넣는다. */
  static String section(String template, String title, String body) {
    int open = template.indexOf("<hp:secPr");
    int close = template.indexOf("</hp:secPr>");
    int root = template.indexOf("<hp:p ");
    if (open < 0 || close < 0 || root < 0) throw new IllegalStateException("hwpx template");
    String secPr = template.substring(open, close + "</hp:secPr>".length())
        .replace("type=\"BOTH\" borderFillIDRef=\"5\"", "type=\"BOTH\" borderFillIDRef=\"1\"");
    var out = new StringBuilder(template.substring(0, root));
    out.append("<hp:p id=\"0\" paraPrIDRef=\"0\" styleIDRef=\"0\" pageBreak=\"0\" columnBreak=\"0\" merged=\"0\">")
        .append("<hp:run charPrIDRef=\"0\">").append(secPr)
        .append("<hp:ctrl><hp:colPr id=\"\" type=\"NEWSPAPER\" layout=\"LEFT\" colCount=\"1\" sameSz=\"1\" sameGap=\"0\"/></hp:ctrl>")
        .append("</hp:run></hp:p>");
    int id = 1;
    out.append(String.format(TITLE, id++, escape(title == null ? "" : title.strip())));
    out.append(String.format(BODY, id++, ""));
    for (String line : lines(body)) {
      String t = line.strip();
      boolean head = t.startsWith("# ") || t.startsWith("## ") || t.startsWith("■");
      if (head) t = t.replaceFirst("^#+\\s*", "");
      out.append(String.format(head ? HEAD : BODY, id++, escape(t)));
    }
    out.append("</hs:sec>");
    return out.toString();
  }

  static List<String> lines(String body) {
    var out = new ArrayList<String>();
    if (body == null) return out;
    for (String line : body.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) out.add(line);
    while (!out.isEmpty() && out.getLast().isBlank()) out.removeLast();
    return out;
  }

  /** XML 글자 안전하게(제어 문자는 뺀다). */
  static String escape(String text) {
    var out = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '&' -> out.append("&amp;");
        case '<' -> out.append("&lt;");
        case '>' -> out.append("&gt;");
        case '"' -> out.append("&quot;");
        case '\t' -> out.append(' ');
        default -> { if (c >= 0x20 || c == '\n') out.append(c); }
      }
    }
    return out.toString();
  }

  static String preview(String title, String body) {
    String all = (title == null ? "" : title.strip()) + "\n" + (body == null ? "" : body.strip());
    return all.length() <= 1000 ? all : all.substring(0, 1000);
  }

  private static Map<String, byte[]> template() {
    var parts = new LinkedHashMap<String, byte[]>();
    try (InputStream in = CodiHwpx.class.getResourceAsStream(TEMPLATE)) {
      if (in == null) throw new IllegalStateException("hwpx template missing");
      try (var zip = new ZipInputStream(in)) {
        for (ZipEntry e; (e = zip.getNextEntry()) != null; ) if (!e.isDirectory()) parts.put(e.getName(), zip.readAllBytes());
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return parts;
  }

  /** mimetype은 맨 앞에 압축 없이 둔다(한글 앱이 이것으로 형식을 알아본다). */
  private static byte[] zip(Map<String, byte[]> parts) {
    var bytes = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(bytes)) {
      byte[] mimetype = parts.remove("mimetype");
      if (mimetype != null) {
        var e = new ZipEntry("mimetype");
        e.setMethod(ZipEntry.STORED);
        e.setSize(mimetype.length);
        var crc = new CRC32();
        crc.update(mimetype);
        e.setCrc(crc.getValue());
        zip.putNextEntry(e);
        zip.write(mimetype);
        zip.closeEntry();
      }
      for (var part : parts.entrySet()) {
        zip.putNextEntry(new ZipEntry(part.getKey()));
        zip.write(part.getValue());
        zip.closeEntry();
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return bytes.toByteArray();
  }
}
