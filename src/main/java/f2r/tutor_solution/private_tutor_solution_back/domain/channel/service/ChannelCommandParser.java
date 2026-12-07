package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 말 한마디(「매주 월·목에 인강 쇼츠 올려 줘」)를 예약 초안으로 바꾸는 빠른 길. 코디 대화에서는 Claude가 직접 구조화한 값을
 * 도구에 넘기므로, 이 파서는 앱의 빠른 버튼·REST 호출에서만 쓴다. 정하지 못한 값은 기본값을 넣고 assumed에 적어 원장이 확인하게 한다.
 */
public final class ChannelCommandParser {

  public static final LocalTime DEFAULT_TIME = LocalTime.of(18, 0);
  public static final String DEFAULT_TOPIC = "중고등 영어 핵심 개념 한 가지";

  public record Draft(Set<DayOfWeek> days, LocalTime time, Set<ChannelPlatform> platforms,
      ChannelSchedule.Format format, String topic, boolean autoPublishAsked, java.util.List<String> assumed) {}

  private static final Map<Character, DayOfWeek> DAY = Map.of(
      '월', DayOfWeek.MONDAY, '화', DayOfWeek.TUESDAY, '수', DayOfWeek.WEDNESDAY, '목', DayOfWeek.THURSDAY,
      '금', DayOfWeek.FRIDAY, '토', DayOfWeek.SATURDAY, '일', DayOfWeek.SUNDAY);
  /** 「월·목」「월,목」「월목」「월요일과 목요일」 같은 요일 묶음. */
  private static final Pattern DAY_RUN = Pattern.compile("([월화수목금토일](?:요일)?(?:\\s*(?:[·,/、와과및]|그리고)?\\s*[월화수목금토일](?:요일)?)*)(?=\\s*(?:요일|마다|에|,|\\s|$))");
  private static final Pattern TIME = Pattern.compile("(오전|오후|아침|저녁|밤)?\\s*(\\d{1,2})\\s*(?:시|:)\\s*(?:(\\d{1,2})\\s*분?|(반))?");
  /** 「주제는 관계대명사」「주제: 관계대명사」 */
  private static final Pattern TOPIC_LABEL = Pattern.compile("주제(?:는|:)\\s*([^,.]{2,80}?)(?:\\s*(?:으로|로))?\\s*(?:,|\\.|$|해\\s*줘|올려)");
  /** 「관계대명사 주제로」「중2 문법으로 인강」 */
  private static final Pattern TOPIC_SUFFIX = Pattern.compile("([가-힣A-Za-z0-9]+(?:\\s[가-힣A-Za-z0-9]+){0,3})\\s*(?:주제로|에 대해)");

  private static final String LEADING_NOT_TOPIC =
      "(매주|매일|평일|주말|오전|오후|아침|저녁|밤|반에?|\\d{1,2}(시|:\\d{2}).*|[월화수목금토일·,]+(요일)?(에|마다)?|.*에)";

  private ChannelCommandParser() {}

  public static Draft parse(String text) {
    if (text == null || text.isBlank()) throw new IllegalArgumentException("무엇을 언제 올릴지 말해 주세요.");
    String t = text.replaceAll("\\s+", " ").trim();
    java.util.List<String> assumed = new java.util.ArrayList<>();

    Set<DayOfWeek> days = days(t);
    if (days.isEmpty()) {
      days = EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY);
      assumed.add("요일을 말하지 않아 월·목으로 정했습니다");
    }
    LocalTime time = time(t);
    if (time == null) {
      time = DEFAULT_TIME;
      assumed.add("시각을 말하지 않아 저녁 6시로 정했습니다");
    }
    Set<ChannelPlatform> platforms = EnumSet.noneOf(ChannelPlatform.class);
    if (t.contains("유튜브") || t.toLowerCase().contains("youtube")) platforms.add(ChannelPlatform.YOUTUBE);
    if (t.contains("인스타") || t.contains("릴스") || t.toLowerCase().contains("instagram")) platforms.add(ChannelPlatform.INSTAGRAM);
    if (platforms.isEmpty()) {
      platforms = EnumSet.allOf(ChannelPlatform.class);
      assumed.add("채널을 말하지 않아 유튜브·인스타 둘 다로 정했습니다");
    }
    ChannelSchedule.Format format = t.contains("쇼츠") || t.contains("릴스") || t.contains("숏폼")
        ? ChannelSchedule.Format.SHORTS
        : t.contains("인강") || t.contains("강의") ? ChannelSchedule.Format.LECTURE : ChannelSchedule.Format.SHORTS;
    String topic = topic(t);
    if (topic == null) {
      topic = DEFAULT_TOPIC;
      assumed.add("주제를 말하지 않아 「" + DEFAULT_TOPIC + "」로 정했습니다");
    }
    boolean auto = t.contains("자동으로 올") || t.contains("바로 올") || t.contains("알아서 올");
    return new Draft(days, time, platforms, format, topic, auto, assumed);
  }

  static Set<DayOfWeek> days(String t) {
    Set<DayOfWeek> out = EnumSet.noneOf(DayOfWeek.class);
    if (t.contains("매일")) return EnumSet.allOf(DayOfWeek.class);
    if (t.contains("평일")) out.addAll(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
    if (t.contains("주말")) out.addAll(EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
    Matcher m = DAY_RUN.matcher(t);
    while (m.find()) {
      String run = m.group(1).replace("요일", "");
      // 「일」은 「매일」「일요일」 외에 「일주일」「하루 일」처럼 흔한 글자 — 요일 표시가 함께 있을 때만 일요일로 본다.
      if (run.equals("일") && !m.group(1).contains("요일")) continue;
      for (char c : run.toCharArray()) {
        DayOfWeek d = DAY.get(c);
        if (d != null) out.add(d);
      }
    }
    return out;
  }

  static LocalTime time(String t) {
    Matcher m = TIME.matcher(t);
    while (m.find()) {
      int h = Integer.parseInt(m.group(2));
      int min = m.group(3) != null ? Integer.parseInt(m.group(3)) : m.group(4) != null ? 30 : 0;
      if (h > 23 || min > 59) continue;
      String ap = m.group(1);
      if (ap != null && (ap.equals("오후") || ap.equals("저녁") || ap.equals("밤")) && h < 12) h += 12;
      if (ap == null && h >= 1 && h <= 6) h += 12; // 「6시」는 학원 맥락에서 저녁 6시
      return LocalTime.of(h, min);
    }
    return null;
  }

  static String topic(String t) {
    Matcher q = Pattern.compile("[「\"]([^」\"]{2,80})[」\"]").matcher(t);
    if (q.find()) return q.group(1).trim();
    Matcher m = TOPIC_LABEL.matcher(t);
    if (m.find()) return m.group(1).trim();
    m = TOPIC_SUFFIX.matcher(t);
    if (m.find()) {
      // 앞에 붙은 때 표현(「평일 오후 5시에」)은 주제가 아니다.
      List<String> words = new ArrayList<>(List.of(m.group(1).trim().split("\\s+")));
      while (!words.isEmpty() && words.getFirst().matches(LEADING_NOT_TOPIC)) words.removeFirst();
      return words.isEmpty() ? null : String.join(" ", words);
    }
    return null;
  }
}
