package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 광고 영상 한 편의 내용. 대본을 쓰는 쪽과 그리는 쪽이 이것만 주고받는다.
 *
 * @param academy 화면마다 작게 나오는 학원 이름
 * @param theme   {@link AdReelPainter.Theme} 이름
 * @param legal   마지막 장면에 작게 넣을 글(등록번호·교습비 등). 없으면 빈 글
 * @param caption 인스타그램에 붙여 넣을 글
 */
record AdReelSpec(String academy, String theme, List<Scene> scenes, String legal, String caption) {
  static final int MIN_SCENES = 4, MAX_SCENES = 6, MAX_ITEMS = 3;
  /** 한 편은 늘 30초다. */
  static final double SECONDS = 30;

  /** HOOK 첫 장면, LIST 항목, STEPS 차례, BIG 큰 숫자·낱말, CALL 마지막 장면. */
  enum Kind { HOOK, LIST, STEPS, BIG, CALL }

  record Scene(Kind kind, String big, List<String> items, String sub) {
    int letters() {
      return big.length() + sub.length() + items.stream().mapToInt(String::length).sum();
    }
  }

  /** 빈칸·글자 수·장면 차례를 맞춘다. 맞지 않으면 사용자에게 그대로 보일 글로 알린다. */
  static AdReelSpec checked(AdReelSpec s) {
    if (s == null || s.scenes == null || s.scenes.size() < MIN_SCENES || s.scenes.size() > MAX_SCENES) throw new IllegalArgumentException("장면은 4개에서 6개까지예요.");
    var scenes = new ArrayList<Scene>();
    for (int i = 0; i < s.scenes.size(); i++) {
      Scene c = s.scenes.get(i);
      if (c == null || c.kind == null) throw new IllegalArgumentException("장면을 읽지 못했어요.");
      if ((c.kind == Kind.HOOK) != (i == 0) || (c.kind == Kind.CALL) != (i == s.scenes.size() - 1)) throw new IllegalArgumentException("첫 장면과 마지막 장면은 옮길 수 없어요.");
      String name = (i + 1) + "번 장면";
      List<String> items = c.items == null ? List.of() : c.items.stream().map(t -> line(t, 44, name)).filter(t -> !t.isEmpty()).toList();
      if (items.size() > MAX_ITEMS) throw new IllegalArgumentException(name + "의 항목은 3개까지예요.");
      if ((c.kind == Kind.LIST || c.kind == Kind.STEPS) && items.isEmpty()) throw new IllegalArgumentException(name + "에 항목을 하나 넘게 적어 주세요.");
      String big = lines(c.big, 60, name);
      if (big.isEmpty()) throw new IllegalArgumentException(name + "의 큰 글자를 적어 주세요.");
      scenes.add(new Scene(c.kind, big, c.kind == Kind.LIST || c.kind == Kind.STEPS ? items : List.of(), line(c.sub, 60, name)));
    }
    String caption = s.caption == null ? "" : s.caption.strip();
    if (caption.length() > 2000) throw new IllegalArgumentException("인스타그램 글은 2,000자까지예요.");
    return new AdReelSpec(line(s.academy, 30, "학원 이름"), AdReelPainter.Theme.of(s.theme).name(), List.copyOf(scenes), line(s.legal, 80, "맨 끝 작은 글"), caption);
  }

  private static String line(String text, int max, String where) {
    return lines(text, max, where).replace('\n', ' ').strip();
  }

  /** 글꼴에 없는 글자(그림 글자 등)는 화면에 빈 네모로 나오므로 뺀다. */
  private static String lines(String text, int max, String where) {
    String t = AdReelFont.drawable(text == null ? "" : text.replace("\r", "")).replaceAll("[ \\t]+", " ").replaceAll(" ?\n ?", "\n").strip();
    if (t.length() > max) throw new IllegalArgumentException(where + "은 " + max + "자까지예요.");
    return t;
  }

  /** 장면마다 보이는 시간. 첫 장면 4.5초, 마지막 5.5초, 나머지는 글자 수에 맞게 나누고 합은 30초. */
  double[] seconds() {
    int n = scenes.size();
    double[] out = new double[n];
    out[0] = 4.5;
    out[n - 1] = 5.5;
    double each = 3.2, rest = SECONDS - out[0] - out[n - 1] - each * (n - 2);
    double letters = Math.max(1, scenes.subList(1, n - 1).stream().mapToInt(Scene::letters).sum());
    for (int i = 1; i < n - 1; i++) out[i] = each + rest * scenes.get(i).letters() / letters;
    return out;
  }

  /** 화면에 나오는 모든 글. */
  Stream<String> texts() {
    return Stream.concat(Stream.of(academy, legal), scenes.stream().flatMap(c -> Stream.concat(Stream.of(c.big, c.sub), c.items.stream())));
  }
}
