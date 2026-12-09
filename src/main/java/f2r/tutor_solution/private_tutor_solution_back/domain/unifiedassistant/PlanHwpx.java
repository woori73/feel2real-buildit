package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.*;

/**
 * Edit only text cells in the owner's original package. Archive and line cache conventions follow
 * ExamSheetHwpx (#1421).
 */
final class PlanHwpx {
  static final int MAX_UPLOAD = 12 << 20;
  static final String HP = "http://www.hancom.co.kr/hwpml/2011/paragraph";
  private static final Pattern LIMIT = Pattern.compile("(\\d{1,6})\\s*자\\s*(?:이내|이하)");

  record Cell(String id, String title, String guide, Integer limit, boolean editable) {}

  record Block(String id, String kind, String text, int rowSpan, int colSpan) {}

  boolean hasStyles() {
    return header != null;
  }

  private final Map<String, Element> blocks = new LinkedHashMap<>();
  private final List<Block> structure = new ArrayList<>();

  List<Block> structure() {
    return structure.stream()
        .sorted(
            (a, b) -> {
              Element x = blocks.get(a.id()), y = blocks.get(b.id());
              if (x.getOwnerDocument() != y.getOwnerDocument())
                return Integer.compare(sectionNumber(a.id()), sectionNumber(b.id()));
              if (x == y) return 0;
              return (x.compareDocumentPosition(y) & Node.DOCUMENT_POSITION_FOLLOWING) != 0
                  ? -1
                  : 1;
            })
        .toList();
  }

  private static int sectionNumber(String id) {
    return Integer.parseInt(id.substring(7, id.indexOf('-')));
  }

  private void block(String id, String kind, Element node, String text) {
    if (structure.size() >= 10000) throw invalid();
    blocks.put(id, node);
    var span = children(node, "cellSpan");
    structure.add(
        new Block(
            id,
            kind,
            text.strip(),
            span.isEmpty() ? 1 : Integer.parseInt(span.getFirst().getAttribute("rowSpan")),
            span.isEmpty() ? 1 : Integer.parseInt(span.getFirst().getAttribute("colSpan"))));
  }

  private final Map<String, byte[]> parts = new LinkedHashMap<>();
  private final Map<String, Element> slots = new LinkedHashMap<>();
  private final List<Cell> cells = new ArrayList<>();
  private Document header;
  private final Map<String, String> styles = new HashMap<>();
  private final Map<String, Document> sections = new LinkedHashMap<>();

  PlanHwpx(byte[] source) {
    try (var zip = new ZipInputStream(new ByteArrayInputStream(source))) {
      int remaining = 32 << 20;
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
        if (parts.size() >= 800
            || e.getName().startsWith("/")
            || e.getName().contains("..")
            || e.getName().contains("\\")
            || parts.containsKey(e.getName())) throw invalid();
        byte[] bytes = zip.readNBytes(Math.min(remaining, MAX_UPLOAD) + 1);
        if (bytes.length > Math.min(remaining, MAX_UPLOAD)) throw invalid();
        remaining -= bytes.length;
        parts.put(e.getName(), bytes);
      }
      if (!Arrays.equals(
          parts.get("mimetype"),
          "application/hwp+zip".getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
        throw invalid();
      var factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      var parser = factory.newDocumentBuilder();
      for (var part : parts.entrySet()) {
        if (part.getKey().equals("Contents/header.xml"))
          header = parser.parse(new ByteArrayInputStream(part.getValue()));
        if (!part.getKey().matches("Contents/section[0-9]+\\.xml")) continue;
        Document doc = parser.parse(new ByteArrayInputStream(part.getValue()));
        sections.put(part.getKey(), doc);
        index(part.getKey().substring(9, part.getKey().length() - 4), doc);
      }
      if (cells.isEmpty()) throw invalid();
    } catch (Exception e) {
      throw invalid();
    }
  }

  private static List<Element> children(Element parent, String name) {
    var result = new ArrayList<Element>();
    for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling())
      if (n instanceof Element e && HP.equals(e.getNamespaceURI()) && e.getLocalName().equals(name))
        result.add(e);
    return result;
  }

  private void index(String section, Document doc) {
    var outer = children(doc.getDocumentElement(), "p");
    String previous = "";
    for (int n = 0; n < outer.size(); n++) {
      Element p = outer.get(n);
      String id = section + "-p" + n;
      String text =
          children(p, "run").stream()
              .flatMap(run -> children(run, "t").stream())
              .map(Node::getTextContent)
              .collect(java.util.stream.Collectors.joining())
              .strip();
      if (!children(p, "run").isEmpty() && p.getElementsByTagNameNS(HP, "tbl").getLength() == 0) {
        block(id, "paragraph", p, text);
        slots.put(id, p);
        cells.add(new Cell(id, abbreviate(previous), abbreviate(text), null, true));
      }
      if (!text.isBlank()) previous = text;
    }
    NodeList tables = doc.getElementsByTagNameNS(HP, "tbl");
    for (int i = 0; i < tables.getLength(); i++) {
      Element table = (Element) tables.item(i);
      block(section + "-t" + i, "table", table, "");
      var rows = children(table, "tr");
      var above = new HashMap<Integer, String>();
      for (int r = 0; r < rows.size(); r++) {
        var row = children(rows.get(r), "tc");
        String left = "";
        for (int c = 0; c < row.size(); c++) {
          Element cell = row.get(c);
          var addr = children(cell, "cellAddr");
          int col = addr.isEmpty() ? c : Integer.parseInt(addr.getFirst().getAttribute("colAddr"));
          int rowNo =
              addr.isEmpty() ? r : Integer.parseInt(addr.getFirst().getAttribute("rowAddr"));
          String id = section + "-t" + i + "-r" + rowNo + "-c" + col;
          var paragraphs = cellParagraphs(cell);
          String content =
              paragraphs.stream()
                  .flatMap(p -> children(p, "run").stream())
                  .flatMap(run -> children(run, "t").stream())
                  .map(Node::getTextContent)
                  .collect(java.util.stream.Collectors.joining(" "))
                  .strip();
          block(id, "cell", cell, content);
          String title = left.isBlank() ? above.getOrDefault(col, "") : left;
          String guide = content.startsWith("※") || LIMIT.matcher(content).find() ? content : "";
          var match = LIMIT.matcher(guide);
          boolean editable =
              !paragraphs.isEmpty()
                  && cell.getElementsByTagNameNS(HP, "tbl").getLength() == 0
                  && paragraphs.stream()
                      .flatMap(p -> children(p, "run").stream())
                      .anyMatch(run -> !children(run, "t").isEmpty() || !run.hasChildNodes());
          if (slots.putIfAbsent(id, cell) != null || cells.size() >= 4096) throw invalid();
          cells.add(
              new Cell(
                  id,
                  abbreviate(title),
                  abbreviate(guide),
                  match.find() ? Integer.valueOf(match.group(1)) : null,
                  editable));
          left = content;
          if (!content.isBlank()) above.put(col, content);
        }
      }
    }
  }

  private static String abbreviate(String text) {
    return text.substring(0, Math.min(text.length(), 160));
  }

  private static List<Element> cellParagraphs(Element cell) {
    return children(cell, "subList").stream().flatMap(sub -> children(sub, "p").stream()).toList();
  }

  List<Cell> cells() {
    return List.copyOf(cells);
  }

  byte[] fill(Map<String, String> changes) {
    return fill(changes, List.of());
  }

  byte[] fill(Map<String, String> changes, List<String> omitted) {
    return fill(changes, omitted, null);
  }

  byte[] fill(Map<String, String> changes, List<String> omitted, AnnouncementProfile rules) {
    var dirty = new HashSet<Document>();
    for (var id : changes.keySet()) {
      if (cells.stream().noneMatch(c -> c.id().equals(id) && c.editable())) throw invalid();
      Element cell = slots.get(id);
      String value = changes.get(id);
      if (value == null
          || value.length() > 32000
          || value.codePoints().anyMatch(n -> n < 32 && n != 10 && n != 13 && n != 9))
        throw invalid();
      var ps = "p".equals(cell.getLocalName()) ? List.of(cell) : cellParagraphs(cell);
      if (rules != null && header != null)
        for (var p : ps) {
          if (rules.leadingPercent() != null)
            p.setAttribute(
                "paraPrIDRef",
                style("paraPr", p.getAttribute("paraPrIDRef"), null, null, rules.leadingPercent()));
          Double size = "tc".equals(cell.getLocalName()) ? rules.tablePt() : rules.bodyPt();
          for (var r : children(p, "run"))
            if (size != null || rules.bodyFont() != null)
              r.setAttribute(
                  "charPrIDRef",
                  style("charPr", r.getAttribute("charPrIDRef"), rules.bodyFont(), size, null));
          sections.put("Contents/header.xml", header);
          dirty.add(header);
        }
      var primary = ps.getFirst();
      var runs = children(primary, "run");
      if (runs.isEmpty()) throw invalid();
      // Keep non-text objects, XML attributes, styles and the form's paragraph layout.
      for (var p : ps)
        for (var run : children(p, "run")) for (var t : children(run, "t")) t.setTextContent("");
      var run = runs.getFirst();
      var ts = children(run, "t");
      var t = ts.isEmpty() ? child(run, "t") : ts.getFirst();
      String[] lines = value.split("\\R", -1);
      t.setTextContent(lines[0]);
      Element previous = primary;
      for (int i = 1; i < lines.length; i++) {
        var paragraph = (Element) primary.cloneNode(false);
        var newRun = (Element) run.cloneNode(false);
        paragraph.appendChild(newRun);
        child(newRun, "t").setTextContent(lines[i]);
        previous.getParentNode().insertBefore(paragraph, previous.getNextSibling());
        previous = paragraph;
      }
      for (var p : ps)
        for (Node n = p; n instanceof Element e; n = n.getParentNode())
          if ("p".equals(e.getLocalName()))
            for (var cache : children(e, "linesegarray")) e.removeChild(cache);
      dirty.add(cell.getOwnerDocument());
    }
    removeGuideRows(new HashSet<>(omitted), dirty);
    for (String id : omitted) {
      Element node = blocks.get(id);
      if (node == null) throw invalid();
      if ((node.getOwnerDocument().compareDocumentPosition(node)
              & Node.DOCUMENT_POSITION_DISCONNECTED)
          != 0) continue;
      dirty.add(node.getOwnerDocument());
      if ("tc".equals(node.getLocalName())) {
        // Absorb a side guide into its adjacent cell; keep the original table grid and all other
        // rows.
        var row = (Element) node.getParentNode();
        var siblings = children(row, "tc");
        int index = siblings.indexOf(node);
        Element neighbor = siblings.get(index == 0 ? 1 : index - 1);
        if (number(node, "cellSpan", "rowSpan", 1) != number(neighbor, "cellSpan", "rowSpan", 1))
          throw invalid();
        if (index == 0)
          setNumber(neighbor, "cellAddr", "colAddr", number(node, "cellAddr", "colAddr", 0));
        setNumber(
            neighbor,
            "cellSpan",
            "colSpan",
            number(neighbor, "cellSpan", "colSpan", 1) + number(node, "cellSpan", "colSpan", 1));
        setNumber(
            neighbor,
            "cellSz",
            "width",
            number(neighbor, "cellSz", "width", 0) + number(node, "cellSz", "width", 0));
        row.removeChild(node);
      } else if (node.getParentNode() != null) {
        if ("p".equals(node.getLocalName())
            && node.getElementsByTagNameNS(HP, "secPr").getLength() > 0) {
          var texts = node.getElementsByTagNameNS(HP, "t");
          for (int n = 0; n < texts.getLength(); n++) texts.item(n).setTextContent("");
        } else node.getParentNode().removeChild(node);
      }
    }
    try {
      var transform = TransformerFactory.newInstance().newTransformer();
      transform.setOutputProperty(OutputKeys.STANDALONE, "yes");
      for (var section : sections.entrySet())
        if (dirty.contains(section.getValue())) {
          var out = new ByteArrayOutputStream();
          transform.transform(new DOMSource(section.getValue()), new StreamResult(out));
          parts.put(section.getKey(), out.toByteArray());
        }
      var bytes = new ByteArrayOutputStream();
      try (var zip = new ZipOutputStream(bytes)) {
        var mime = new ZipEntry("mimetype");
        byte[] value = parts.get("mimetype");
        CRC32 crc = new CRC32();
        crc.update(value);
        mime.setMethod(ZipEntry.STORED);
        mime.setSize(value.length);
        mime.setCrc(crc.getValue());
        zip.putNextEntry(mime);
        zip.write(value);
        zip.closeEntry();
        for (var part : parts.entrySet())
          if (!part.getKey().equals("mimetype")) {
            // The source previews describe the unedited form and can contain removed instructions.
            if (part.getKey().startsWith("Preview/") && (!changes.isEmpty() || !omitted.isEmpty()))
              continue;
            // HWPX office filters read local ZIP headers before the central directory.
            // Write known sizes instead of trailing ZIP data descriptors.
            byte[] data = part.getValue();
            var entry = new ZipEntry(part.getKey());
            crc.reset();
            crc.update(data);
            entry.setCrc(crc.getValue());
            entry.setSize(data.length);
            var deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
            try (var counter =
                new DeflaterOutputStream(OutputStream.nullOutputStream(), deflater)) {
              counter.write(data);
              counter.finish();
              entry.setCompressedSize(deflater.getBytesWritten());
            } finally {
              deflater.end();
            }
            zip.putNextEntry(entry);
            zip.write(part.getValue());
            zip.closeEntry();
          }
      }
      return bytes.toByteArray();
    } catch (Exception e) {
      throw invalid();
    }
  }

  private void removeGuideRows(Set<String> omitted, Set<Document> dirty) {
    var selected = new HashSet<Element>();
    omitted.stream().map(blocks::get).filter(Objects::nonNull).forEach(selected::add);
    for (var table : blocks.values())
      if ("tbl".equals(table.getLocalName()) && !selected.contains(table)) {
        var rows = children(table, "tr");
        for (int i = rows.size() - 1; i >= 0; i--) {
          var row = rows.get(i);
          var cells = children(row, "tc");
          if (cells.isEmpty() || !selected.containsAll(cells)) continue;
          // A vertically merged cell may originate in another row; retain its remaining span.
          if (cells.stream().anyMatch(c -> number(c, "cellSpan", "rowSpan", 1) > 1))
            throw invalid();
          for (var remain : children(table, "tr"))
            for (var c : children(remain, "tc")) {
              int start = number(c, "cellAddr", "rowAddr", 0),
                  span = number(c, "cellSpan", "rowSpan", 1);
              if (start > i) setNumber(c, "cellAddr", "rowAddr", start - 1);
              else if (start < i && start + span > i) setNumber(c, "cellSpan", "rowSpan", span - 1);
            }
          table.removeChild(row);
          dirty.add(table.getOwnerDocument());
        }
        int left = children(table, "tr").size();
        if (left == 0 && !rows.isEmpty()) table.getParentNode().removeChild(table);
        else if (left != rows.size()) table.setAttribute("rowCnt", Integer.toString(left));
      }
  }

  private static int number(Element parent, String element, String attr, int fallback) {
    var nodes = children(parent, element);
    return nodes.isEmpty() || !nodes.getFirst().hasAttribute(attr)
        ? fallback
        : Integer.parseInt(nodes.getFirst().getAttribute(attr));
  }

  private static void setNumber(Element parent, String element, String attr, int value) {
    var nodes = children(parent, element);
    if (!nodes.isEmpty()) nodes.getFirst().setAttribute(attr, Integer.toString(value));
  }

  private String style(String kind, String original, String face, Double pt, Integer leading) {
    String key =
        List.of(kind, original, String.valueOf(face), String.valueOf(pt), String.valueOf(leading))
            .toString();
    if (styles.containsKey(key)) return styles.get(key);
    var nodes = header.getElementsByTagNameNS("*", kind);
    Element source = null;
    int highest = -1;
    for (int i = 0; i < nodes.getLength(); i++) {
      Element e = (Element) nodes.item(i);
      int id = Integer.parseInt(e.getAttribute("id"));
      highest = Math.max(id, highest);
      if (e.getAttribute("id").equals(original)) source = e;
    }
    if (source == null) throw invalid();
    var copy = (Element) source.cloneNode(true);
    String id = Integer.toString(highest + 1);
    copy.setAttribute("id", id);
    if (pt != null) copy.setAttribute("height", Long.toString(Math.round(pt * 100)));
    if (leading != null) {
      var spacing = copy.getElementsByTagNameNS("*", "lineSpacing");
      if (spacing.getLength() == 0) throw invalid();
      for (int i = 0; i < spacing.getLength(); i++) {
        Element e = (Element) spacing.item(i);
        e.setAttribute("type", "PERCENT");
        e.setAttribute("value", leading.toString());
      }
    }
    if (face != null && !face.isBlank()) {
      var refs = (Element) copy.getElementsByTagNameNS("*", "fontRef").item(0);
      var groups = header.getElementsByTagNameNS("*", "fontface");
      if (refs == null || groups.getLength() == 0) throw invalid();
      for (int i = 0; i < groups.getLength(); i++) {
        Element group = (Element) groups.item(i);
        var fonts = group.getElementsByTagNameNS("*", "font");
        String fontId = null;
        int max = -1;
        for (int f = 0; f < fonts.getLength(); f++) {
          Element font = (Element) fonts.item(f);
          max = Math.max(max, Integer.parseInt(font.getAttribute("id")));
          if (face.equals(font.getAttribute("face"))) fontId = font.getAttribute("id");
        }
        if (fontId == null) {
          var font = header.createElementNS(group.getNamespaceURI(), group.getPrefix() + ":font");
          fontId = Integer.toString(max + 1);
          font.setAttribute("id", fontId);
          font.setAttribute("face", face);
          font.setAttribute("type", "TTF");
          font.setAttribute("isEmbedded", "0");
          group.appendChild(font);
          group.setAttribute("fontCnt", Integer.toString(fonts.getLength()));
        }
        refs.setAttribute(group.getAttribute("lang").toLowerCase(Locale.ROOT), fontId);
      }
    }
    var parent = (Element) source.getParentNode();
    parent.appendChild(copy);
    parent.setAttribute("itemCnt", Integer.toString(nodes.getLength()));
    styles.put(key, id);
    return id;
  }

  private static Element child(Element parent, String name) {
    Element child = parent.getOwnerDocument().createElementNS(HP, "hp:" + name);
    parent.appendChild(child);
    return child;
  }

  static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "HWPX 양식과 선택한 칸을 확인해 주세요.");
  }
}
