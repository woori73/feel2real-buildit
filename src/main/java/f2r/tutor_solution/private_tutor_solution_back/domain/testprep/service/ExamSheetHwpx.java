package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import javax.imageio.ImageIO;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.springframework.core.io.ClassPathResource;
import org.w3c.dom.*;

/** Fill the replaceable two-column HWPX form. All content is inserted as XML text nodes. */
public final class ExamSheetHwpx {
  private static final String HP = "http://www.hancom.co.kr/hwpml/2011/paragraph";
  private static final String SECTION = "Contents/section0.xml",
      HEADER = "Contents/header.xml",
      MANIFEST = "Contents/content.hpf";
  private static final Pattern PART =
      Pattern.compile(ExamVersions.IMAGE.pattern() + "|<u>|</u>|\\R");
  private final Map<String, byte[]> parts = new LinkedHashMap<>();
  private final Document section, header, manifest;
  private final Element body, picture;
  private final String keep, last, underline;
  private final Map<String, Element> pictures = new HashMap<>();
  private int shapeId = 100000;

  private ExamSheetHwpx() throws Exception {
    try (var in =
        new ZipInputStream(new ClassPathResource("exam-hwpx/base.hwpx").getInputStream())) {
      for (ZipEntry entry; (entry = in.getNextEntry()) != null; )
        parts.put(entry.getName(), in.readAllBytes());
    }
    section = xml(parts.get(SECTION));
    header = xml(parts.get(HEADER));
    manifest = xml(parts.get(MANIFEST));
    body = section.getDocumentElement();
    picture = first(body, "pic");
    keep = style("paraPr", true);
    last = style("paraPr", false);
    underline = style("charPr", false);
  }

  public static byte[] render(
      ExamVersions.Snapshot exam,
      ExamSheetPdf.Heading heading,
      Map<Integer, ExamSheetPdf.Print> printing,
      List<ExamSheetPdf.Block> blocks) {
    try {
      var form = new ExamSheetHwpx();
      form.fill(exam, heading, printing, blocks);
      return form.archive();
    } catch (Exception e) {
      throw new IllegalStateException("시험지 HWPX 틀과 본문을 확인해 주세요.", e);
    }
  }

  private void fill(
      ExamVersions.Snapshot exam,
      ExamSheetPdf.Heading heading,
      Map<Integer, ExamSheetPdf.Print> printing,
      List<ExamSheetPdf.Block> blocks)
      throws IOException {
    Node anchor = null;
    var texts = body.getElementsByTagNameNS(HP, "t");
    for (int i = 0; i < texts.getLength(); i++) {
      var t = (Element) texts.item(i);
      switch (t.getTextContent()) {
        case "{{course}}" -> t.setTextContent(heading.course());
        case "{{examName}}" -> t.setTextContent(heading.title(exam.title()));
        case "{{body}}" -> anchor = t.getParentNode().getParentNode();
      }
    }
    if (anchor == null || anchor.getParentNode() != body)
      throw new IllegalStateException("본문 자리 {{body}}가 필요합니다.");
    int previous = 0;
    for (int i = 0; i < exam.questions().size(); i++) {
      var q = exam.questions().get(i);
      var print = printing.getOrDefault(q.order(), new ExamSheetPdf.Print(null, 0));
      var block = blocks.get(i);
      int start = 2 * (block.firstPage() - 1) + block.firstColumn();
      int changes = start - previous;
      for (int n = 1; n < changes; n++) paragraph(anchor, true, last);
      Element p = paragraph(anchor, changes > 0, print.answerLines() > 0 ? keep : last);
      var text = new ArrayList<String>();
      if (print.commonPassage() != null && !print.commonPassage().isBlank())
        text.add(print.commonPassage());
      text.add(q.order() + ". " + q.prompt());
      if (q.body() != null && !q.body().isBlank()) text.add(q.body());
      text.addAll(ExamPdfLayout.printedChoices(q));
      appendContent(p, String.join("\n", text), exam.images());
      for (int n = 0; n < print.answerLines(); n++) {
        Element space =
            child(
                run(
                    paragraph(anchor, false, n + 1 == print.answerLines() ? last : keep),
                    underline),
                "t");
        space.setTextContent("\u00a0".repeat(34));
      }
      previous = 2 * (block.lastPage() - 1) + block.lastColumn();
    }
    body.removeChild(anchor);
  }

  private Element paragraph(Node anchor, boolean columnBreak, String paraStyle) {
    var p = section.createElementNS(HP, "hp:p");
    body.insertBefore(p, anchor);
    p.setAttribute("id", "0");
    p.setAttribute("styleIDRef", "0");
    p.setAttribute("paraPrIDRef", paraStyle);
    p.setAttribute("pageBreak", "0");
    p.setAttribute("columnBreak", columnBreak ? "1" : "0");
    p.setAttribute("merged", "0");
    return p;
  }

  private void appendContent(Element p, String content, Map<String, String> images)
      throws IOException {
    boolean under = false;
    int start = 0;
    var matcher = PART.matcher(content);
    while (matcher.find()) {
      if (matcher.start() > start)
        child(run(p, under ? underline : "0"), "t")
            .setTextContent(content.substring(start, matcher.start()));
      if (matcher.group(1) != null) {
        var pic = picture(matcher.group(1), images);
        run(p, "0").appendChild(pic);
      } else if (matcher.group().equals("<u>")) under = true;
      else if (matcher.group().equals("</u>")) under = false;
      else child(child(run(p, "0"), "t"), "lineBreak");
      start = matcher.end();
    }
    if (start < content.length())
      child(run(p, under ? underline : "0"), "t").setTextContent(content.substring(start));
  }

  /** Use the form's inline picture geometry, scaled to the same limits as PDF. */
  private Element picture(String path, Map<String, String> images) throws IOException {
    Element prototype = pictures.get(path);
    if (prototype == null) {
      var raster =
          ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(images.get(path))));
      var bytes = new ByteArrayOutputStream();
      ImageIO.write(raster, "png", bytes);
      String id = "ExamImage" + (pictures.size() + 1);
      String file = "BinData/" + id + ".png";
      parts.put(file, bytes.toByteArray());
      var manifestNode = first(manifest.getDocumentElement(), "manifest");
      var item = manifest.createElementNS(manifestNode.getNamespaceURI(), "opf:item");
      item.setAttribute("id", id);
      item.setAttribute("href", file);
      item.setAttribute("media-type", "image/png");
      item.setAttribute("isEmbeded", "1");
      manifestNode.appendChild(item);
      prototype = (Element) picture.cloneNode(true);
      float scale = Math.min(ExamPdfLayout.WIDTH / raster.getWidth(), 260f / raster.getHeight());
      int w = Math.round(raster.getWidth() * scale * 100),
          h = Math.round(raster.getHeight() * scale * 100);
      for (String tag : List.of("orgSz", "curSz", "sz"))
        dimensions(first(prototype, tag), "width", w, "height", h);
      dimensions(first(prototype, "rotationInfo"), "centerX", w / 2, "centerY", h / 2);
      for (int i = 0; i < 4; i++)
        dimensions(first(prototype, "pt" + i), "x", i == 1 || i == 2 ? w : 0, "y", i >= 2 ? h : 0);
      dimensions(first(prototype, "imgClip"), "right", w, "bottom", h);
      dimensions(first(prototype, "imgDim"), "dimwidth", w, "dimheight", h);
      first(prototype, "img").setAttribute("binaryItemIDRef", id);
      pictures.put(path, prototype);
    }
    var image = (Element) prototype.cloneNode(true);
    image.setAttribute("id", String.valueOf(++shapeId));
    image.setAttribute("instid", String.valueOf(shapeId));
    return image;
  }

  private static void dimensions(Element e, String x, int w, String y, int h) {
    e.setAttribute(x, Integer.toString(w));
    e.setAttribute(y, Integer.toString(h));
  }

  /** Derive protected paragraph and underlined character properties from this particular form. */
  private String style(String type, boolean withNext) {
    var original = first(header.getDocumentElement(), type);
    var list = (Element) original.getParentNode();
    var props = list.getElementsByTagNameNS(original.getNamespaceURI(), type);
    int max = 0;
    for (int i = 0; i < props.getLength(); i++)
      max = Math.max(max, Integer.parseInt(((Element) props.item(i)).getAttribute("id")));
    String id = String.valueOf(max + 1);
    var copy = (Element) original.cloneNode(true);
    copy.setAttribute("id", id);
    if (type.equals("charPr")) first(copy, "underline").setAttribute("type", "BOTTOM");
    else {
      var wrap = first(copy, "breakSetting");
      wrap.setAttribute("keepLines", "1");
      wrap.setAttribute("keepWithNext", withNext ? "1" : "0");
    }
    list.appendChild(copy);
    list.setAttribute("itemCnt", String.valueOf(props.getLength()));
    return id;
  }

  private static Element run(Element p, String style) {
    var r = child(p, "run");
    r.setAttribute("charPrIDRef", style);
    return r;
  }

  private static Element child(Element parent, String name) {
    var e = parent.getOwnerDocument().createElementNS(HP, "hp:" + name);
    parent.appendChild(e);
    return e;
  }

  private static Element first(Element parent, String localName) {
    return (Element) parent.getElementsByTagNameNS("*", localName).item(0);
  }

  private static Document xml(byte[] bytes) throws Exception {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
  }

  private byte[] archive() throws Exception {
    var transformer = TransformerFactory.newInstance().newTransformer();
    for (var entry : Map.of(SECTION, section, HEADER, header, MANIFEST, manifest).entrySet()) {
      var bytes = new ByteArrayOutputStream();
      transformer.transform(new DOMSource(entry.getValue()), new StreamResult(bytes));
      parts.put(entry.getKey(), bytes.toByteArray());
    }
    var bytes = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(bytes)) {
      var mime = new ZipEntry("mimetype");
      byte[] value = parts.remove("mimetype");
      CRC32 crc = new CRC32();
      crc.update(value);
      mime.setMethod(ZipEntry.STORED);
      mime.setSize(value.length);
      mime.setCrc(crc.getValue());
      zip.putNextEntry(mime);
      zip.write(value);
      zip.closeEntry();
      for (var entry : parts.entrySet()) {
        zip.putNextEntry(new ZipEntry(entry.getKey()));
        zip.write(entry.getValue());
        zip.closeEntry();
      }
    }
    return bytes.toByteArray();
  }
}
