package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 전화번호 맞춰 보기(실사용 2026-12-18: 눈 모델이 화면 사진의 010… 번호를 011…로 잘못 읽고 멈춤). 받는 사람 번호는 사진 읽기가 아니라
 * 화면 글(접근성 글)의 숫자로 맞춰 본다. 하이픈·띄어쓰기·+82는 맞춰 없앤다.
 */
final class PhoneNumbers {
  private PhoneNumbers() {}

  /** 전화번호 꼴(+82 10-0000-0000, 010-0000-0000, 01000000000, 02-000-0000). 앞뒤에 다른 숫자가 붙으면 아니다. */
  private static final Pattern NUMBER =
      Pattern.compile("(?<![\\d])(?:\\+?82[\\s.-]?)?0?\\d{1,2}[\\s.)-]{0,2}\\d{3,4}[\\s.-]?\\d{4}(?![\\d])");

  /** 숫자만 남기고, 나라번호 82로 시작하면 0으로 바꾼다(+82 10… → 010…). 숫자가 없으면 빈 글. */
  static String normalize(String raw) {
    if (raw == null) return "";
    String digits = raw.replaceAll("\\D", "");
    if (digits.startsWith("82") && digits.length() >= 11) digits = "0" + digits.substring(2);
    return digits;
  }

  /** 글 속 전화번호들(맞춘 숫자, 나온 차례, 겹침 없음). 9~11자리만. */
  static List<String> in(String text) {
    var found = new LinkedHashSet<String>();
    if (text == null) return List.of();
    var m = NUMBER.matcher(text);
    while (m.find()) {
      String n = normalize(m.group());
      if (n.length() >= 9 && n.length() <= 11 && n.startsWith("0")) found.add(n);
    }
    return List.copyOf(found);
  }

  /** 두 번호가 같은 번호인가(하이픈·띄어쓰기·+82 무시). 빈 번호는 아니다. */
  static boolean same(String a, String b) {
    String x = normalize(a);
    return !x.isEmpty() && x.equals(normalize(b));
  }

  /**
   * 목표에 적힌 번호를 화면 글과 맞춰 본 한 줄(두뇌 관찰 자료). 목표에 번호가 없거나 화면 글에 번호가 하나도 없으면 null
   * (그때만 사진으로 확인).
   */
  static String check(String goal, Collection<String> screenTexts) {
    var wanted = in(goal);
    if (wanted.isEmpty() || screenTexts == null) return null;
    var shown = new ArrayList<String>();
    for (String text : screenTexts) for (String n : in(text)) if (!shown.contains(n)) shown.add(n);
    if (shown.isEmpty()) return null;
    var lines = new ArrayList<String>();
    for (String want : wanted) {
      lines.add(shown.contains(want)
          ? "목표 번호 " + want + "이(가) 화면 글에 있음(받는 사람 맞음)"
          : "목표 번호 " + want + "은(는) 화면 글에 없음(화면 글의 번호: " + String.join(", ", shown) + ")");
    }
    return "번호 확인(사진보다 화면 글이 정확, 하이픈 무시): " + String.join(" / ", lines);
  }
}
