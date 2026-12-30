package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Kind;
import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Scene;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Locale;

/**
 * 광고 영상의 한 순간을 그린다(세로 1080×1920). 같은 내용과 시각이면 늘 같은 그림이라 미리 보기와 영상이 똑같다.
 *
 * <p>글은 인스타그램 릴스의 단추와 계정 이름이 가리지 않는 자리(위 14%, 아래 35%, 양옆 6% 안쪽)에만 둔다.
 */
final class AdReelPainter {
  static final int WIDTH = 1080, HEIGHT = 1920;
  static final double TOP = HEIGHT * 0.14, BOTTOM = HEIGHT * 0.65, LEFT = 90, SPAN = WIDTH - LEFT * 2;
  /** 앞 장면을 덮으며 다음 장면이 올라오는 시간. */
  private static final double SWAP = 0.5;

  enum Theme {
    BLUE(0x16337A, 0x2F6BFF, 0xEDF3FF, 0xFFD23F), GREEN(0x0E4B3C, 0x12946F, 0xEBF7F2, 0xFFC93C),
    CORAL(0x8C2F2A, 0xF2664B, 0xFFF1EC, 0xFFD166), NIGHT(0x141B2D, 0x3C4C74, 0xF1F3F8, 0x5EE0C1);

    final Color deep, main, soft, accent;

    Theme(int deep, int main, int soft, int accent) {
      this.deep = new Color(deep);
      this.main = new Color(main);
      this.soft = new Color(soft);
      this.accent = new Color(accent);
    }

    static Theme of(String name) {
      try {
        return valueOf(name == null ? "" : name.toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
        return BLUE;
      }
    }
  }

  private static final Color INK = new Color(0x16202E), QUIET = new Color(0x5B6675);

  private final AdReelSpec spec;
  private final Theme theme;
  private final double[] seconds;
  private final BufferedImage dark;

  AdReelPainter(AdReelSpec spec) {
    this(spec, spec.seconds());
  }

  AdReelPainter(AdReelSpec spec, double[] seconds) {
    this.spec = spec;
    this.theme = Theme.of(spec.theme());
    this.seconds = seconds;
    dark = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D g = dark.createGraphics();
    g.setPaint(new LinearGradientPaint(0, 0, WIDTH * 0.6f, HEIGHT, new float[] {0, 1}, new Color[] {theme.main, theme.deep}));
    g.fillRect(0, 0, WIDTH, HEIGHT);
    g.dispose();
  }

  static BufferedImage canvas() {
    return new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
  }

  /** 영상의 {@code t}초 화면. */
  void frame(BufferedImage image, double t) {
    int at = 0;
    double begin = 0;
    while (at < seconds.length - 1 && t >= begin + seconds[at]) begin += seconds[at++];
    double local = t - begin;
    Graphics2D g = graphics(image);
    if (at > 0 && local < SWAP) {
      scene(g, at - 1, seconds[at - 1] + local);
      double top = HEIGHT * (1 - ease(local / SWAP));
      g.setClip(new Rectangle2D.Double(0, top, WIDTH, HEIGHT));
    }
    scene(g, at, local);
    g.dispose();
  }

  /** 미리 보기: 글이 모두 나온 뒤의 장면. */
  void still(BufferedImage image, int index) {
    Graphics2D g = graphics(image);
    scene(g, index, seconds[index]);
    g.dispose();
  }

  private static Graphics2D graphics(BufferedImage image) {
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    return g;
  }

  /** 글이 들어갈 자리의 아래 끝. 시험에서 넘치지 않는지 본다. */
  double lowest;

  private void scene(Graphics2D g, int index, double t) {
    Scene c = spec.scenes().get(index);
    lowest = 0;
    boolean isDark = c.kind() == Kind.HOOK || c.kind() == Kind.CALL;
    if (isDark) {
      g.drawImage(dark, 0, 0, null);
      shapes(g, t);
    } else {
      g.setColor(theme.soft);
      g.fillRect(0, 0, WIDTH, HEIGHT);
      g.setColor(alpha(theme.main, 0.10));
      double r = 420 + 40 * Math.sin(t * 0.8);
      g.fill(new Ellipse2D.Double(WIDTH - r * 0.8, HEIGHT * 0.72 - 30 * t, r * 1.5, r * 1.5));
      g.fill(new Ellipse2D.Double(-r * 0.7, HEIGHT * 0.80 + 16 * t, r, r));
    }
    double y = TOP + 40;
    if (!spec.academy().isEmpty()) {
      reveal(g, t, 0, 0, () -> {
        g.setColor(isDark ? theme.accent : theme.main);
        g.fill(new RoundRectangle2D.Double(LEFT, TOP + 12, 12, 40, 6, 6));
        g.setColor(isDark ? Color.WHITE : QUIET);
        AdReelFont.BOLD.draw(g, spec.academy(), LEFT + 30, TOP + 46, AdReelFont.BOLD.fit(spec.academy(), 38, 24, SPAN - 30, 1).size());
      });
      y = TOP + 110;
    }
    switch (c.kind()) {
      case HOOK -> hook(g, c, t, y + 30);
      case LIST -> list(g, c, t, y, false);
      case STEPS -> list(g, c, t, y, true);
      case BIG -> big(g, c, t, y);
      case CALL -> call(g, c, t, y + 10);
    }
  }

  private void shapes(Graphics2D g, double t) {
    g.setColor(alpha(Color.WHITE, 0.09));
    double s = 1 + 0.05 * Math.sin(t * 1.1), r = 760 * s;
    g.fill(new Ellipse2D.Double(WIDTH - r * 0.62, HEIGHT * 0.60 - 26 * t, r, r));
    g.fill(new Ellipse2D.Double(-260 + 20 * t, HEIGHT * 0.76, 620, 620));
    // 펼친 책: 책장이 천천히 벌어진다.
    double open = ease(t / 1.4), cx = WIDTH / 2.0, cy = HEIGHT * 0.80, w = 330 * open, h = 250;
    for (int side = -1; side <= 1; side += 2) {
      for (int page = 2; page >= 0; page--) {
        double lift = page * 16 + 6 * Math.sin(t * 1.6 + page);
        var p = new Path2D.Double();
        p.moveTo(cx, cy - lift * 0.4);
        p.curveTo(cx + side * w * 0.35, cy - 70 - lift, cx + side * w * 0.8, cy - 46 - lift, cx + side * w, cy - 20 - lift);
        p.lineTo(cx + side * w, cy - 20 - lift + h);
        p.curveTo(cx + side * w * 0.8, cy - 46 - lift + h, cx + side * w * 0.35, cy - 70 - lift + h, cx, cy - lift * 0.4 + h);
        p.closePath();
        g.setColor(page == 0 ? Color.WHITE : alpha(Color.WHITE, page == 1 ? 0.85 : 0.55));
        g.fill(p);
        g.setColor(alpha(theme.deep, 0.16));
        g.setStroke(new BasicStroke(3));
        g.draw(p);
      }
      g.setColor(alpha(theme.main, 0.35));
      for (int row = 0; row < 4; row++) {
        double grow = ease((t - 0.9 - row * 0.18) / 0.5), y = cy + 30 + row * 44;
        double x0 = side < 0 ? cx - w * 0.86 : cx + w * 0.14;
        g.fill(new RoundRectangle2D.Double(x0, y - 30, w * 0.7 * grow * (row == 3 ? 0.6 : 1), 14, 14, 14));
      }
    }
  }

  private void hook(Graphics2D g, Scene c, double t, double y) {
    var fit = AdReelFont.EXTRA.fit(c.big(), 116, 60, SPAN, 4);
    y = title(g, fit, t, y, 0.15, Color.WHITE);
    double under = y + 58, w = 210 * ease((t - 0.7) / 0.5);
    g.setColor(theme.accent);
    g.fill(new RoundRectangle2D.Double(LEFT, under, w, 14, 14, 14));
    if (!c.sub().isEmpty()) small(g, c.sub(), t, 0.9, under + 100, 50, Color.WHITE);
  }

  private void list(Graphics2D g, Scene c, double t, double y, boolean steps) {
    double top = title(g, AdReelFont.EXTRA.fit(c.big(), 88, 50, SPAN, 2), t, y + 20, 0.2, INK) + 84;
    int n = c.items().size();
    double gap = 24, room = BOTTOM - top - (c.sub().isEmpty() ? 0 : 146), box = Math.min(164, (room - gap * (n - 1)) / n);
    for (int i = 0; i < n; i++) {
      double yy = top + i * (box + gap), start = 0.65 + i * 0.55;
      int no = i + 1;
      String item = c.items().get(i);
      if (steps && i > 0) {
        g.setColor(alpha(theme.main, 0.5));
        g.fill(new Rectangle2D.Double(LEFT + 78, yy - gap, 6, gap * ease((t - start + 0.2) / 0.3)));
      }
      slide(g, t, start, () -> {
        g.setColor(alpha(theme.deep, 0.08));
        g.fill(new RoundRectangle2D.Double(LEFT, yy + 8, SPAN, box, 40, 40));
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Double(LEFT, yy, SPAN, box, 40, 40));
        double r = 38, cx = LEFT + 81, cy = yy + box / 2;
        g.setColor(theme.main);
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(Color.WHITE);
        if (steps) {
          String num = String.valueOf(no);
          AdReelFont.EXTRA.draw(g, num, cx - AdReelFont.EXTRA.width(num, 46) / 2, cy + 16, 46);
        } else check(g, cx, cy, ease((t - start - 0.25) / 0.35));
        g.setColor(INK);
        var fit = AdReelFont.BOLD.fit(item, 50, 32, SPAN - 180, 2);
        double line = fit.size() * 1.26, first = cy - line * fit.lines().size() / 2 + fit.size() * 0.98;
        for (int k = 0; k < fit.lines().size(); k++) AdReelFont.BOLD.draw(g, fit.lines().get(k), LEFT + 146, first + k * line, fit.size());
      });
      lowest = Math.max(lowest, yy + box);
    }
    if (!c.sub().isEmpty()) small(g, c.sub(), t, 0.8 + n * 0.55, top + n * (box + gap) + 50, 44, QUIET);
  }

  private static void check(Graphics2D g, double cx, double cy, double p) {
    if (p <= 0) return;
    g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    var path = new Path2D.Double();
    path.moveTo(cx - 17, cy + 1);
    double a = Math.min(1, p / 0.4), b = Math.max(0, (p - 0.4) / 0.6);
    path.lineTo(cx - 17 + 12 * a, cy + 1 + 13 * a);
    if (b > 0) path.lineTo(cx - 5 + 23 * b, cy + 14 - 28 * b);
    g.draw(path);
  }

  /** 글 덩어리의 네 귀퉁이까지 동그라미 안에 들어오는 가장 큰 글자. */
  static AdReelFont.Fit inCircle(String text, double radius) {
    AdReelFont.Fit fit = null;
    for (double size = 210; size >= 30; size -= 4) {
      fit = AdReelFont.EXTRA.fit(text, size, Math.min(size, 54), radius * 2 - 40, 3);
      double at = fit.size(), wide = fit.lines().stream().mapToDouble(l -> AdReelFont.EXTRA.width(l, at)).max().orElse(0);
      double tall = at * (1.16 * (fit.lines().size() - 1) + 0.86);
      if (Math.hypot(wide, tall) <= radius * 2) return fit;
    }
    return fit;
  }

  private void big(Graphics2D g, Scene c, double t, double y) {
    double d = 560, cx = WIDTH / 2.0, cy = y + 40 + d / 2;
    g.setColor(Color.WHITE);
    double grow = back((t - 0.1) / 0.6);
    g.fill(new Ellipse2D.Double(cx - d / 2 * grow, cy - d / 2 * grow, d * grow, d * grow));
    g.setStroke(new BasicStroke(26, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(alpha(theme.main, 0.14));
    if (grow > 0.9) g.draw(new Ellipse2D.Double(cx - d / 2 + 13, cy - d / 2 + 13, d - 26, d - 26));
    g.setColor(theme.main);
    double sweep = 360 * ease((t - 0.45) / 1.3);
    if (sweep > 0) g.draw(new Arc2D.Double(cx - d / 2 + 13, cy - d / 2 + 13, d - 26, d - 26, 90, -sweep, Arc2D.OPEN));
    var fit = inCircle(c.big(), d / 2 - 46);
    double line = fit.size() * 1.16, first = cy - line * fit.lines().size() / 2 + fit.size() * 0.93;
    reveal(g, t, 0.35, 30, () -> {
      g.setColor(theme.deep);
      for (int i = 0; i < fit.lines().size(); i++) {
        String text = fit.lines().get(i);
        AdReelFont.EXTRA.draw(g, text, cx - AdReelFont.EXTRA.width(text, fit.size()) / 2, first + i * line, fit.size());
      }
    });
    lowest = cy + d / 2;
    if (c.sub().isEmpty()) return;
    var sub = AdReelFont.BOLD.fit(c.sub(), 54, 34, SPAN, 2);
    reveal(g, t, 1.0, 30, () -> {
      g.setColor(INK);
      for (int i = 0; i < sub.lines().size(); i++) {
        String text = sub.lines().get(i);
        AdReelFont.BOLD.draw(g, text, cx - AdReelFont.BOLD.width(text, sub.size()) / 2, cy + d / 2 + 96 + i * sub.size() * 1.3, sub.size());
      }
    });
    lowest += 96 + (sub.lines().size() - 1) * sub.size() * 1.3 + 12;
  }

  private void call(Graphics2D g, Scene c, double t, double y) {
    y = title(g, AdReelFont.EXTRA.fit(c.big(), 104, 56, SPAN, 3), t, y + 20, 0.35, Color.WHITE) + 96;
    if (!c.sub().isEmpty()) {
      double top = y, h = 150, pulse = 1 + 0.018 * Math.sin(Math.max(0, t - 1.4) * 4.2);
      reveal(g, t, 0.9, 40, () -> {
        AffineTransform before = g.getTransform();
        g.translate(WIDTH / 2.0, top + h / 2);
        g.scale(pulse, pulse);
        g.translate(-WIDTH / 2.0, -top - h / 2);
        g.setColor(theme.accent);
        g.fill(new RoundRectangle2D.Double(LEFT, top, SPAN, h, 48, 48));
        g.setColor(INK);
        var fit = AdReelFont.EXTRA.fit(c.sub(), 54, 30, SPAN - 80, 2);
        double line = fit.size() * 1.2, first = top + h / 2 - line * fit.lines().size() / 2 + fit.size() * 0.96;
        for (int i = 0; i < fit.lines().size(); i++) {
          String text = fit.lines().get(i);
          AdReelFont.EXTRA.draw(g, text, WIDTH / 2.0 - AdReelFont.EXTRA.width(text, fit.size()) / 2, first + i * line, fit.size());
        }
        g.setTransform(before);
      });
      y += h;
      lowest = y;
    }
    if (!spec.fine().isEmpty()) small(g, spec.fine(), t, 1.3, y + 80, 36, Color.WHITE);
  }

  /** 줄마다 아래에서 올라오는 큰 글자. 마지막 줄의 밑선을 돌려준다. */
  private double title(Graphics2D g, AdReelFont.Fit fit, double t, double y, double start, Color color) {
    double line = fit.size() * 1.24;
    for (int i = 0; i < fit.lines().size(); i++) {
      double base = y + fit.size() * 0.92 + i * line;
      String text = fit.lines().get(i);
      reveal(g, t, start + i * 0.16, 46, () -> {
        g.setColor(color);
        AdReelFont.EXTRA.draw(g, text, LEFT, base, fit.size());
      });
      lowest = Math.max(lowest, base + fit.size() * 0.24);
    }
    return y + fit.size() * 0.92 + (fit.lines().size() - 1) * line;
  }

  private void small(Graphics2D g, String text, double t, double start, double y, double size, Color color) {
    var fit = AdReelFont.BOLD.fit(text, size, size * 0.6, SPAN, 2);
    reveal(g, t, start, 24, () -> {
      g.setColor(color);
      for (int i = 0; i < fit.lines().size(); i++) AdReelFont.BOLD.draw(g, fit.lines().get(i), LEFT, y + i * fit.size() * 1.36, fit.size());
    });
    lowest = Math.max(lowest, y + (fit.lines().size() - 1) * fit.size() * 1.36 + fit.size() * 0.24);
  }

  private static void reveal(Graphics2D g, double t, double start, double rise, Runnable draw) {
    double p = ease((t - start) / 0.5);
    if (p > 0) moved(g, 0, rise * (1 - p), p, draw);
  }

  private static void slide(Graphics2D g, double t, double start, Runnable draw) {
    double p = ease((t - start) / 0.5);
    if (p > 0) moved(g, 140 * (1 - p), 0, p, draw);
  }

  private static void moved(Graphics2D g, double dx, double dy, double alpha, Runnable draw) {
    AffineTransform place = g.getTransform();
    Composite ink = g.getComposite();
    g.translate(dx, dy);
    if (alpha < 1) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    draw.run();
    g.setTransform(place);
    g.setComposite(ink);
  }

  private static Color alpha(Color c, double a) {
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(a * 255));
  }

  private static double ease(double p) {
    double q = 1 - Math.clamp(p, 0, 1);
    return 1 - q * q * q;
  }

  /** 살짝 넘쳤다가 제자리로 온다. */
  private static double back(double p) {
    double q = Math.clamp(p, 0, 1) - 1;
    return Math.max(0, 1 + 2.2 * q * q * q + 1.2 * q * q);
  }
}
