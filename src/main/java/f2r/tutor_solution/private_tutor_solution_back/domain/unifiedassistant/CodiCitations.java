package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 웹 검색 답의 출처 표기(「문장. ([사이트](주소))」)를 앱이 출처 칩으로 그리기 좋게 다듬는다(원장 실사용 2026-12-14).
 *
 * <ul>
 *   <li>출처 이름은 사이트 주소(도메인)로 맞춘다. 제목이 비었거나 길어도 칩은 「ai4all.go.kr」처럼 짧다.
 *   <li>추적용 꼬리(utm_*)는 뗀다. 같은 괄호 안 같은 주소는 하나만 둔다.
 *   <li>쓸 수 없는 주소(http·https가 아님, 아이디·비밀번호가 붙음)만 뺀다. 바깥 뉴스 사이트라서 빼지는 않는다.
 *   <li>출처가 하나도 남지 않으면 괄호까지 지운다. 문장 끝에 빈 「()」를 남기지 않는다.
 * </ul>
 */
final class CodiCitations {
  private CodiCitations() {}

  private static final String TARGET = "(?:[^\\s()]|\\([^\\s()]*\\))*";
  private static final String LINK_TEXT = "\\[[^\\]\\n]*\\]\\(" + TARGET + "\\)";
  /** 괄호 하나에 든 출처 링크 묶음. 링크 사이에는 빈칸·쉼표·가운뎃점만 온다. */
  private static final Pattern GROUP = Pattern.compile(
      "([ \\t]*)\\(\\s*(" + LINK_TEXT + "(?:\\s*[,;·]?\\s*" + LINK_TEXT + ")*)\\s*\\)");
  private static final Pattern LINK = Pattern.compile("\\[([^\\]\\n]*)\\]\\((" + TARGET + ")\\)");
  /** 출처가 빠지고 남은 빈 괄호(앞 빈칸 포함). 「f()」처럼 글자에 붙은 괄호는 건드리지 않는다. */
  private static final Pattern EMPTY =
      Pattern.compile("(?:[ \\t]+|(?<=[.。!?가-힣]))\\(\\s*\\)(?=[\\s.,!?;:)]|$)", Pattern.MULTILINE);
  /** http·https 주소의 머리: 사이트(아이디·비밀번호 없는 호스트). 한글 경로도 받는다. */
  private static final Pattern WEB = Pattern.compile("(?i)^https?://([^/?#@\\s]+)(?:[/?#]\\S*)?$");
  private static final Pattern FENCE = Pattern.compile("^\\s*(`{3,}|~{3,})");

  /** 답 전체를 다듬는다. 코드 블록(```) 안은 그대로 둔다. */
  static String clean(String text) {
    if (text == null || text.isEmpty() || (!text.contains("](") && !text.contains("()"))) return text;
    var out = new StringBuilder(text.length());
    var prose = new StringBuilder();
    boolean code = false;
    for (String line : text.split("(?<=\\n)", -1)) {
      if (FENCE.matcher(line).find()) {
        if (!code) { out.append(cleanProse(prose.toString())); prose.setLength(0); }
        code = !code;
        out.append(line);
        continue;
      }
      if (code) out.append(line); else prose.append(line);
    }
    return out.append(cleanProse(prose.toString())).toString();
  }

  private static String cleanProse(String text) {
    if (text.isEmpty()) return text;
    Matcher group = GROUP.matcher(text);
    var out = new StringBuilder();
    while (group.find()) {
      var kept = new LinkedHashSet<String>();
      var parts = new ArrayList<String>();
      Matcher link = LINK.matcher(group.group(2));
      while (link.find()) {
        String url = usable(link.group(2));
        if (url != null && kept.add(url)) parts.add("[" + domain(url) + "](" + url + ")");
      }
      String replacement = parts.isEmpty() ? "" : group.group(1) + "(" + String.join(", ", parts) + ")";
      group.appendReplacement(out, Matcher.quoteReplacement(replacement));
    }
    group.appendTail(out);
    return EMPTY.matcher(out).replaceAll("");
  }

  /** 링크로 쓸 수 있는 바깥 주소면 추적 꼬리(utm_*)를 뗀 주소, 아니면 null. */
  static String usable(String raw) {
    if (raw == null) return null;
    Matcher web = WEB.matcher(raw.strip());
    if (!web.matches() || !host(web.group(1)).contains(".")) return null;
    return withoutTracking(raw.strip());
  }

  /** utm_* 묻음표 값만 뗀다. 나머지 주소(경로·다른 값·#)는 그대로. */
  static String withoutTracking(String url) {
    int hash = url.indexOf('#');
    String fragment = hash < 0 ? "" : url.substring(hash);
    String head = hash < 0 ? url : url.substring(0, hash);
    int ask = head.indexOf('?');
    if (ask < 0) return url;
    var keep = new ArrayList<String>();
    for (String pair : head.substring(ask + 1).split("&"))
      if (!pair.isEmpty() && !pair.toLowerCase(Locale.ROOT).startsWith("utm_")) keep.add(pair);
    return head.substring(0, ask) + (keep.isEmpty() ? "" : "?" + String.join("&", keep)) + fragment;
  }

  /** 칩에 보일 사이트 이름: 「www.」을 뗀 도메인. */
  static String domain(String url) {
    Matcher web = WEB.matcher(url);
    String host = web.matches() ? host(web.group(1)) : url;
    return host.startsWith("www.") ? host.substring(4) : host;
  }

  private static String host(String authority) {
    int port = authority.lastIndexOf(':');
    return (port > 0 ? authority.substring(0, port) : authority).toLowerCase(Locale.ROOT);
  }
}
