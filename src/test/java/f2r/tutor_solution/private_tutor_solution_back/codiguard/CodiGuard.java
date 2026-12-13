package f2r.tutor_solution.private_tutor_solution_back.codiguard;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * codi-guard 비교기: base(main) 스냅샷과 PR head 스냅샷을 비교한다. JDK만 쓰므로 CI에서 {@code java CodiGuard.java base head}로 바로 돈다.
 *
 * <ul>
 *   <li>금지어(하지 마·금지·절대·never·do not …)가 하나라도 늘면 실패.
 *   <li>전체 글자 수가 base보다 2% 넘게 늘면 실패.
 * </ul>
 * 우회는 PR 라벨 owner-approved-codi-limit(원장 승인)로만 한다 — 라벨 판단은 워크플로가 한다.
 */
public final class CodiGuard {
  private CodiGuard() {}

  static final String MARK = "@@@@ codi-guard section: ";
  static final double MAX_GROWTH = 0.02;

  /** 금지어 목록(표시 이름 → 정규식). 한국어는 글자 그대로, 영어는 단어 경계·대소문자 무시. */
  static final Map<String, Pattern> PATTERNS = patterns();

  private static Map<String, Pattern> patterns() {
    var p = new LinkedHashMap<String, Pattern>();
    for (String ko : List.of("하지 마", "하지 말", "지 마세요", "지 말고", "금지", "절대", "않도록", "안 됩니다"))
      p.put(ko, Pattern.compile(Pattern.quote(ko)));
    p.put("never", Pattern.compile("\\bnever\\b", Pattern.CASE_INSENSITIVE));
    p.put("do not", Pattern.compile("\\bdo\\s+not\\b", Pattern.CASE_INSENSITIVE));
    p.put("don't", Pattern.compile("\\bdon['’]t\\b", Pattern.CASE_INSENSITIVE));
    p.put("must not", Pattern.compile("\\bmust\\s+not\\b", Pattern.CASE_INSENSITIVE));
    return p;
  }

  record Result(boolean failed, List<String> problems, long baseChars, long headChars,
      Map<String, Integer> baseCounts, Map<String, Integer> headCounts) {}

  /** 스냅샷 글을 섹션(이름 → 본문)으로 나눈다. */
  static Map<String, String> sections(String snapshot) {
    var out = new LinkedHashMap<String, String>();
    String name = "(no section)";
    var body = new StringBuilder();
    for (String line : snapshot.split("\n", -1)) {
      if (line.startsWith(MARK)) {
        if (!body.isEmpty() || !name.equals("(no section)")) out.merge(name, body.toString(), String::concat);
        name = line.substring(MARK.length()).strip();
        body = new StringBuilder();
      } else {
        body.append(line).append('\n');
      }
    }
    if (!body.toString().isBlank()) out.merge(name, body.toString(), String::concat);
    return out;
  }

  static long chars(Map<String, String> sections) {
    return sections.values().stream().mapToLong(s -> s.strip().length()).sum();
  }

  static int count(Pattern p, String text) {
    int n = 0;
    Matcher m = p.matcher(text);
    while (m.find()) n++;
    return n;
  }

  static Map<String, Integer> counts(Map<String, String> sections) {
    var out = new LinkedHashMap<String, Integer>();
    PATTERNS.forEach((name, p) -> out.put(name, sections.values().stream().mapToInt(s -> count(p, s)).sum()));
    return out;
  }

  public static Result compare(String baseSnapshot, String headSnapshot) {
    var base = sections(baseSnapshot);
    var head = sections(headSnapshot);
    var problems = new ArrayList<String>();
    var baseCounts = counts(base);
    var headCounts = counts(head);
    PATTERNS.forEach((name, p) -> {
      int before = baseCounts.get(name);
      int after = headCounts.get(name);
      if (after <= before) return;
      problems.add("금지어 「" + name + "」 " + before + " → " + after + " (+" + (after - before) + ")");
      head.forEach((section, text) -> {
        String old = base.getOrDefault(section, "");
        int added = count(p, text) - count(p, old);
        if (added <= 0) return;
        problems.add("  · " + section + " (+" + added + ")");
        for (String phrase : addedPhrases(p, old, text)) problems.add("      추가된 문구: " + phrase);
      });
    });
    long baseChars = chars(base);
    long headChars = chars(head);
    if (headChars > baseChars * (1 + MAX_GROWTH)) {
      problems.add(String.format("전체 글자 수 %,d → %,d (%+.2f%%, 한도 +%.0f%%)", baseChars, headChars,
          growth(baseChars, headChars), MAX_GROWTH * 100));
      head.entrySet().stream()
          .map(e -> Map.entry(e.getKey(), e.getValue().strip().length() - base.getOrDefault(e.getKey(), "").strip().length()))
          .filter(e -> e.getValue() > 0)
          .sorted((a, b) -> b.getValue() - a.getValue())
          .limit(10)
          .forEach(e -> problems.add("  · " + e.getKey() + " +" + e.getValue() + "자"));
    }
    return new Result(!problems.isEmpty(), problems, baseChars, headChars, baseCounts, headCounts);
  }

  static double growth(long base, long head) {
    return base == 0 ? (head == 0 ? 0 : 100) : (head - base) * 100.0 / base;
  }

  /** head 쪽 금지어 주변 글 중 base 섹션에 그대로 없는 것(= 새로 붙은 문구). */
  static List<String> addedPhrases(Pattern p, String oldText, String newText) {
    var out = new LinkedHashSet<String>();
    Matcher m = p.matcher(newText);
    while (m.find()) {
      String line = lineAround(newText, m.start(), m.end());
      if (!oldText.contains(line)) out.add(line);
    }
    return List.copyOf(out);
  }

  private static String lineAround(String text, int start, int end) {
    int from = Math.max(text.lastIndexOf('\n', start) + 1, start - 60);
    int nl = text.indexOf('\n', end);
    int to = Math.min(nl < 0 ? text.length() : nl, end + 60);
    return text.substring(from, to).strip();
  }

  static String summary(String label, Map<String, String> sections) {
    var sb = new StringBuilder(label).append(": ").append(String.format("%,d", chars(sections))).append("자, ")
        .append(sections.size()).append("개 섹션\n");
    counts(sections).forEach((name, n) -> sb.append("  ").append(name).append(": ").append(n).append('\n'));
    return sb.toString();
  }

  /** 사용법: {@code java CodiGuard.java <base> <head>} — 실패 시 종료 코드 1. 파일 하나만 주면 숫자만 출력한다. */
  public static void main(String[] args) throws Exception {
    if (args.length == 1) {
      System.out.print(summary("snapshot", sections(read(args[0]))));
      return;
    }
    if (args.length != 2) {
      System.err.println("usage: java CodiGuard.java <base-snapshot> [<head-snapshot>]");
      System.exit(2);
    }
    String base = read(args[0]);
    String head = read(args[1]);
    System.out.print(summary("base", sections(base)));
    System.out.print(summary("head", sections(head)));
    Result r = compare(base, head);
    System.out.printf("글자 수 변화: %+.2f%% (한도 +%.0f%%)%n", growth(r.baseChars(), r.headChars()), MAX_GROWTH * 100);
    if (!r.failed()) {
      System.out.println("codi-guard 통과: 금지어 증가 없음, 크기 증가 2% 이하.");
      return;
    }
    System.out.println();
    System.out.println("codi-guard 실패 — 코디가 잘못하면 규칙·금지·대본을 붙이지 말고 원인(데이터·도구·기억)을 고칩니다.");
    r.problems().forEach(System.out::println);
    System.out.println();
    System.out.println("정말 필요한 제한이면 PR에 이유를 쓰고 원장 승인 라벨 owner-approved-codi-limit을 붙이세요.");
    System.exit(1);
  }

  private static String read(String path) throws Exception {
    return Files.readString(Path.of(path), StandardCharsets.UTF_8);
  }
}
