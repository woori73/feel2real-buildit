package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 코디 지시문 금지어 검사(2026-12-14 원장 지시 「코디 설정에 하지 말라는 거 전부 삭제」·「인위적인 설정 모두 삭제」).
 * 모델에 가는 시스템 머리말·도구 설명에 금지·명령형 제한 문장이 다시 들어오면 테스트가 실패한다.
 * 법·안전 최소 사항(승인 카드·비밀값·외부 비서 개인정보 가림·학원 분리)은 서버 코드가 지키며, 문장으로 꼭 남겨야 하면
 * {@link #ALLOWED}에 그 문장 조각을 원장 승인과 함께(PR에 이유) 넣는다.
 */
public final class CodiPromptGuard {
  private CodiPromptGuard() {}

  /** 금지·명령형 제한 말. */
  public static final Pattern PROHIBITION = Pattern.compile(
      "하지\\s*마|하지\\s*말|지\\s*마세요|지\\s*마라|지\\s*말고|지\\s*말라|지\\s*말 것|마십시오|금지|절대|않도록"
          + "|(?i:\\bnever\\b|\\bdo not\\b|\\bdon'?t\\b|\\bmust not\\b)");

  /** 원장 승인을 받은 keep-list 문장 조각(allowlist.txt). */
  public static final Set<String> ALLOWED = allowed();

  private static Set<String> allowed() {
    try (var in = CodiPromptGuard.class.getResourceAsStream("/codi-guard/allowlist.txt")) {
      if (in == null) throw new IllegalStateException("codi-guard/allowlist.txt missing");
      return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().map(String::strip)
          .filter(l -> !l.isEmpty() && !l.startsWith("#")).collect(java.util.stream.Collectors.toUnmodifiableSet());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  /** 크기 상한(caps.properties). 없는 키는 실패. */
  public static int cap(String key) {
    try (var in = CodiPromptGuard.class.getResourceAsStream("/codi-guard/caps.properties")) {
      if (in == null) throw new IllegalStateException("codi-guard/caps.properties missing");
      var p = new java.util.Properties();
      p.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
      String v = p.getProperty(key);
      if (v == null) throw new IllegalStateException("cap missing: " + key);
      return Integer.parseInt(v.strip());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  /** label: 어디서 온 글인지. 걸린 문장 조각 목록(없으면 빈 목록). */
  public static List<String> violations(String label, String text) {
    var out = new ArrayList<String>();
    if (text == null) return out;
    String checked = text;
    for (String allowed : ALLOWED) checked = checked.replace(allowed, "");
    var m = PROHIBITION.matcher(checked);
    while (m.find()) {
      int from = Math.max(0, m.start() - 30), to = Math.min(checked.length(), m.end() + 10);
      out.add(label + ": …" + checked.substring(from, to).replace('\n', ' ') + "…");
    }
    return out;
  }

  /** 도구 정의(Map) 안의 모든 description 글. */
  @SuppressWarnings("unchecked")
  public static List<String> descriptions(Object node) {
    var out = new ArrayList<String>();
    if (node instanceof Map<?, ?> map) {
      for (var e : map.entrySet()) {
        if ("description".equals(e.getKey()) && e.getValue() instanceof String s) out.add(s);
        else out.addAll(descriptions(e.getValue()));
      }
    } else if (node instanceof Iterable<?> list) {
      for (Object o : list) out.addAll(descriptions(o));
    }
    return out;
  }

  public static int totalChars(List<String> texts) {
    return texts.stream().mapToInt(String::length).sum();
  }
}
