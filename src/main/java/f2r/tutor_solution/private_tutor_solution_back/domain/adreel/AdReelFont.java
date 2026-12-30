package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;

/** 나눔스퀘어라운드 글자를 선으로 읽어 그린다. 서버에 깔린 글꼴이나 화면 장치가 없어도 어디서나 똑같이 나온다. */
final class AdReelFont {
  static final AdReelFont EXTRA = new AdReelFont("/ad-reel/NanumSquareRoundEB.ttf");
  static final AdReelFont BOLD = new AdReelFont("/ad-reel/NanumSquareRoundB.ttf");

  private record Glyph(GeneralPath path, double advance) {}

  private final TrueTypeFont font;
  private final CmapLookup cmap;
  private final double em;
  private final Map<Integer, Glyph> glyphs = new ConcurrentHashMap<>();

  private AdReelFont(String resource) {
    try (InputStream in = AdReelFont.class.getResourceAsStream(resource)) {
      font = new TTFParser().parse(new RandomAccessReadBuffer(in));
      cmap = font.getUnicodeCmapLookup();
      em = font.getUnitsPerEm();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static String drawable(String text) {
    var out = new StringBuilder();
    text.codePoints().filter(c -> c == '\n' || Character.isWhitespace(c) || EXTRA.cmap.getGlyphId(c) > 0).forEach(out::appendCodePoint);
    return out.toString();
  }

  private Glyph glyph(int code) {
    return glyphs.computeIfAbsent(code, c -> {
      synchronized (font) {
        try {
          int id = cmap.getGlyphId(c);
          var data = font.getGlyph().getGlyph(id);
          return new Glyph(data == null ? new GeneralPath() : data.getPath(), font.getAdvanceWidth(id) / em);
        } catch (IOException e) {
          throw new UncheckedIOException(e);
        }
      }
    });
  }

  double width(String text, double size) {
    return text.codePoints().mapToDouble(c -> glyph(c).advance).sum() * size * TIGHT;
  }

  private static final double TIGHT = 0.975;

  /** (x, y)는 글자 밑선의 왼쪽 끝. */
  void draw(Graphics2D g, String text, double x, double y, double size) {
    AffineTransform before = g.getTransform();
    for (int code : text.codePoints().toArray()) {
      Glyph glyph = glyph(code);
      g.translate(x, y);
      g.scale(size / em, -size / em);
      g.fill(glyph.path);
      g.setTransform(before);
      x += glyph.advance * size * TIGHT;
    }
  }

  /** 폭에 맞게 띄어쓰기에서 줄을 바꾼다. 적힌 줄바꿈은 지킨다. 한 낱말이 폭보다 길면 null. */
  List<String> wrap(String text, double size, double width) {
    var out = new ArrayList<String>();
    for (String given : text.split("\n")) {
      String line = "";
      for (String word : given.strip().split(" ")) {
        if (width(word, size) > width) return null;
        String longer = line.isEmpty() ? word : line + " " + word;
        if (width(longer, size) <= width) line = longer;
        else {
          out.add(line);
          line = word;
        }
      }
      out.add(line);
    }
    return out;
  }

  record Fit(List<String> lines, double size) {}

  /** 폭과 줄 수 안에 들어가는 가장 큰 크기. 아주 긴 낱말은 글자 단위로 나눈다. */
  Fit fit(String text, double max, double min, double width, int maxLines) {
    // 조금만 줄여서 적힌 줄 수대로 들어가면 그쪽이 읽기 좋다(낱말 하나만 다음 줄로 떨어지지 않게).
    int given = text.split("\n").length;
    if (given < maxLines) {
      for (double size = max; size >= Math.max(min, max * 0.76); size -= 2) {
        List<String> lines = wrap(text, size, width);
        if (lines != null && lines.size() == given) return new Fit(lines, size);
      }
    }
    for (double size = max; size >= min; size -= 2) {
      List<String> lines = wrap(text, size, width);
      if (lines != null && lines.size() <= maxLines) return new Fit(lines, size);
    }
    String flat = text.replace('\n', ' ');
    double size = min;
    while (size > 12 && width(flat, size) > width * maxLines * 0.92) size -= 1;
    var lines = new ArrayList<String>();
    String line = "";
    for (int code : flat.codePoints().toArray()) {
      String longer = line + Character.toString(code);
      if (width(longer, size) > width) {
        lines.add(line.strip());
        line = Character.toString(code);
      } else line = longer;
    }
    lines.add(line.strip());
    return new Fit(lines, size);
  }
}
