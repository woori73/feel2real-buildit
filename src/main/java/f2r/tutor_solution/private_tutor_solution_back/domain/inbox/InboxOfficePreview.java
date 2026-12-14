package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import java.io.*;
import java.util.Map;
import javax.xml.stream.*;

final class InboxOfficePreview {
  private static final Map<String, String> PATH =
      Map.of(
          "hwpx",
          "Contents/section0.xml",
          "docx",
          "word/document.xml",
          "xlsx",
          "xl/sharedStrings.xml");
  private static final String NONE = "표시할 텍스트가 없습니다.";

  /** Read a bounded prefix of the first document text; render exclusively as text/plain. */
  static String excerpt(String filename, byte[] bytes) throws IOException {
    String target = PATH.get(InboxFiles.ext(filename));
    if (target == null) throw InboxFiles.invalid();
    // ZipFile uses the central directory; skipping preceding compressed entries must not inflate
    // them.
    var path = java.nio.file.Files.createTempFile("codi-preview-", ".zip");
    try {
      java.nio.file.Files.write(path, bytes);
      try (var zip = new java.util.zip.ZipFile(path.toFile())) {
        var entry = zip.getEntry(target);
        if (entry == null && target.endsWith("sharedStrings.xml"))
          entry = zip.getEntry("xl/worksheets/sheet1.xml");
        if (entry == null) return NONE;
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty("javax.xml.stream.isSupportingExternalEntities", false);
        StringBuilder text = new StringBuilder();
        try (var in = zip.getInputStream(entry)) {
          var r = factory.createXMLStreamReader(new ByteArrayInputStream(in.readNBytes(131072)));
          boolean span = false;
          try {
            while (r.hasNext() && text.length() < 600) {
              int event = r.next();
              if (event == XMLStreamConstants.START_ELEMENT)
                span = "t".equals(r.getLocalName()) || "v".equals(r.getLocalName());
              if (event == XMLStreamConstants.CHARACTERS && span)
                text.append(r.getText(), 0, Math.min(r.getTextLength(), 600 - text.length()));
              if (event == XMLStreamConstants.END_ELEMENT && span) {
                text.append(' ');
                span = false;
              }
            }
          } catch (XMLStreamException truncated) {
            /* The byte limit can split an XML tag. */
          } finally {
            r.close();
          }
        } catch (XMLStreamException malformed) {
          return NONE;
        }
        return text.isEmpty() ? NONE : text.toString().strip();
      }
    } finally {
      java.nio.file.Files.deleteIfExists(path);
    }
  }
}
