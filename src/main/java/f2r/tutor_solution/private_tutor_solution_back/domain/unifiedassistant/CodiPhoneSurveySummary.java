package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 「휴대폰 알아보기」(원장 2026-12-18)의 판단 부품: 휴대폰이 보낸 값 다듬기, Galaxy AI 목록 글 읽기, 두뇌에 줄 짧은 요약(600자 이하).
 * 저장·전송은 {@link CodiPhoneSurveys}가 한다. 요약에는 앱 이름·기능 이름만 들어가고 개인정보는 없다.
 */
final class CodiPhoneSurveySummary {
  private CodiPhoneSurveySummary() {}

  static final int LIMIT = 600;
  static final int MAX_APPS = 500;
  static final int MAX_GALAXY = 30;
  static final int TEXT_LIMIT = 60;
  private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("uuuu-MM-dd").withZone(ZoneId.of("Asia/Seoul"));

  /** 휴대폰이 보내는 값(코디 앱 CodiPhoneSurvey 플러그인). builtIns는 {@link #BUILT_INS}의 열쇠만 쓴다. */
  record Upload(String manufacturer, String brand, String model, String androidVersion, Integer sdk, String oneUi,
      String appVersion, List<App> apps, Map<String, Boolean> builtIns, Boolean scanGalaxyAi) {}

  record App(String label, String pkg) {}

  /** Galaxy AI 기능 하나. on: 켜짐 true, 꺼짐 false, 모르면 null. */
  record Feature(String name, Boolean on) {}

  /** 내장 기능 열쇠 → 사람에게 보이는 이름(순서대로 요약에 나온다). */
  static final Map<String, String> BUILT_INS = linked(
      "samsungNotes", "삼성 노트", "samsungMessages", "삼성 메시지", "contacts", "연락처", "phone", "전화",
      "calendar", "캘린더", "bixby", "빅스비", "gemini", "Gemini", "galaxyAi", "Galaxy AI");

  /** AI 비서·자주 쓰는 앱: 패키지 또는 앱 이름 낱말 → 요약 이름. 「제미나이」처럼 휴대폰 두뇌 요령 낱말과 겹치는 한글은 쓰지 않는다. */
  private static final List<String[]> ASSISTANTS = List.of(
      new String[] {"에이닷", "", "에이닷"},
      new String[] {"카카오톡", "com.kakao.talk", "카카오톡"},
      new String[] {"Gemini", "com.google.android.apps.bard", "Gemini"},
      new String[] {"ChatGPT", "com.openai.chatgpt", "ChatGPT"},
      new String[] {"Claude", "com.anthropic.claude", "Claude"},
      new String[] {"Copilot", "com.microsoft.copilot", "Copilot"},
      new String[] {"Perplexity", "ai.perplexity.app.android", "Perplexity"},
      new String[] {"Grok", "ai.x.grok", "Grok"},
      new String[] {"DeepSeek", "com.deepseek.chat", "DeepSeek"},
      new String[] {"뤼튼", "", "뤼튼"},
      new String[] {"클로바", "", "클로바"},
      new String[] {"빅스비", "com.samsung.android.bixby.agent", "빅스비"});

  private static Map<String, String> linked(String... pairs) {
    var map = new LinkedHashMap<String, String>();
    for (int i = 0; i + 1 < pairs.length; i += 2) map.put(pairs[i], pairs[i + 1]);
    return java.util.Collections.unmodifiableMap(map);
  }

  /** 글 한 칸: 제어 문자 빼고, 공백 하나로, 최대 limit자. 비면 null. */
  static String text(String value, int limit) {
    if (value == null) return null;
    String t = value.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").strip();
    if (t.isEmpty()) return null;
    return t.length() > limit ? t.substring(0, limit).strip() : t;
  }

  /** 받은 값을 다듬는다: 글 길이, 앱은 패키지 꼴만·중복 없이 최대 500개, 내장 열쇠는 아는 것만. 요청 표시(scanGalaxyAi)는 남기지 않는다. */
  static Upload clean(Upload in) {
    if (in == null) throw new IllegalArgumentException("휴대폰 정보가 비었어요.");
    var apps = new ArrayList<App>();
    var seen = new LinkedHashSet<String>();
    if (in.apps() != null)
      for (App app : in.apps()) {
        if (app == null || app.pkg() == null || apps.size() >= MAX_APPS) continue;
        String pkg = app.pkg().strip();
        if (pkg.length() > 150 || !PACKAGE.matcher(pkg).matches() || !seen.add(pkg)) continue;
        String label = text(app.label(), TEXT_LIMIT);
        apps.add(new App(label == null ? pkg : label, pkg));
      }
    var builtIns = new LinkedHashMap<String, Boolean>();
    if (in.builtIns() != null)
      for (String key : BUILT_INS.keySet()) if (Boolean.TRUE.equals(in.builtIns().get(key))) builtIns.put(key, true);
    Integer sdk = in.sdk() == null || in.sdk() < 1 || in.sdk() > 200 ? null : in.sdk();
    return new Upload(text(in.manufacturer(), TEXT_LIMIT), text(in.brand(), TEXT_LIMIT), text(in.model(), TEXT_LIMIT),
        text(in.androidVersion(), 20), sdk, text(in.oneUi(), 20), text(in.appVersion(), 40), List.copyOf(apps),
        java.util.Collections.unmodifiableMap(builtIns), null);
  }

  /** 삼성 휴대폰인가(제조사·브랜드). */
  static boolean samsung(Upload u) {
    return u != null && (contains(u.manufacturer(), "samsung") || contains(u.brand(), "samsung"));
  }

  private static boolean contains(String value, String word) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(word);
  }

  private static final Pattern FEATURE = Pattern.compile(
      "^(?:[-•*·]\\s*|\\d{1,2}[.)]\\s*)?(.{1,40}?)\\s*[:：]\\s*(켜짐|켬|사용 중|on|꺼짐|끔|사용 안 함|off|-|모름)\\s*\\.?$",
      Pattern.CASE_INSENSITIVE);

  /** 휴대폰 작업이 읽어 온 글(한 줄에 「기능 이름: 켜짐/꺼짐」)에서 기능 목록. 같은 이름은 한 번, 최대 30개. 읽을 줄이 없으면 빈 목록. */
  static List<Feature> features(String read) {
    var out = new ArrayList<Feature>();
    if (read == null) return out;
    var names = new LinkedHashSet<String>();
    for (String line : read.split("\\R")) {
      var m = FEATURE.matcher(line.strip());
      if (!m.matches()) continue;
      String name = text(m.group(1), 40);
      if (name == null || !names.add(name)) continue;
      String state = m.group(2).toLowerCase(Locale.ROOT);
      Boolean on = switch (state) {
        case "켜짐", "켬", "사용 중", "on" -> true;
        case "꺼짐", "끔", "사용 안 함", "off" -> false;
        default -> null;
      };
      out.add(new Feature(name, on));
      if (out.size() >= MAX_GALAXY) break;
    }
    return out;
  }

  /** 설치 앱 가운데 AI 비서·자주 쓰는 앱 이름(정한 순서). */
  static List<String> assistants(List<App> apps) {
    var out = new LinkedHashSet<String>();
    if (apps == null) return List.of();
    for (String[] known : ASSISTANTS)
      for (App app : apps) {
        boolean byPkg = !known[1].isEmpty() && known[1].equals(app.pkg());
        boolean byLabel = app.label() != null && app.label().toLowerCase(Locale.ROOT).contains(known[0].toLowerCase(Locale.ROOT));
        if (byPkg || byLabel) {
          out.add(known[2]);
          break;
        }
      }
    return List.copyOf(out);
  }

  /**
   * 두뇌(대화·휴대폰 작업)에 줄 이 휴대폰 요약. 줄 순서: 기종·OS → 내장 앱 → Galaxy AI → 비서 앱 → 설치 앱 수.
   * LIMIT를 넘으면 Galaxy AI·비서 앱 목록을 뒤에서부터 줄이고, 그래도 넘으면 자른다. 알아본 것이 없으면 빈 글.
   */
  static String summary(Upload u, List<Feature> galaxy, Instant collectedAt) {
    if (u == null) return "";
    String head = "\n[이 휴대폰] 사용자가 동의해 알아본 정보" + (collectedAt == null ? "" : "(" + DAY.format(collectedAt) + ")")
        + ". 휴대폰 일은 이 기기 기준으로 하세요.\n";
    var device = new StringBuilder("기종: ");
    device.append(join(" ", u.manufacturer(), u.model()));
    if (u.androidVersion() != null) device.append(" · Android ").append(u.androidVersion());
    if (u.oneUi() != null) device.append(" · One UI ").append(u.oneUi());
    if (samsung(u)) device.append(" · 삼성 휴대폰");
    var lines = new ArrayList<String>();
    lines.add(device.toString());
    var built = new ArrayList<String>();
    if (u.builtIns() != null) for (var e : BUILT_INS.entrySet()) if (Boolean.TRUE.equals(u.builtIns().get(e.getKey()))) built.add(e.getValue());
    if (!built.isEmpty()) lines.add("내장 앱·기능: " + String.join(", ", built));
    var galaxyItems = new ArrayList<String>();
    if (galaxy != null)
      for (Feature f : galaxy) galaxyItems.add(f.name() + (f.on() == null ? "" : f.on() ? " 켜짐" : " 꺼짐"));
    var helpers = new ArrayList<>(assistants(u.apps()));
    int appCount = u.apps() == null ? 0 : u.apps().size();
    String tail = appCount > 0 ? "설치 앱 " + appCount + "개(이름으로 찾아 열 수 있음)" : null;
    while (true) {
      var all = new ArrayList<>(lines);
      if (!galaxyItems.isEmpty()) all.add("Galaxy AI: " + String.join(", ", galaxyItems)
          + (galaxy.size() > galaxyItems.size() ? " 외 " + (galaxy.size() - galaxyItems.size()) + "개" : ""));
      if (!helpers.isEmpty()) all.add("AI 비서·자주 쓰는 앱: " + String.join(", ", helpers));
      if (tail != null) all.add(tail);
      String text = head + String.join("\n", all);
      if (text.length() <= LIMIT) return text;
      if (galaxyItems.size() > 3) galaxyItems.removeLast();
      else if (helpers.size() > 3) helpers.removeLast();
      else return text.substring(0, LIMIT);
    }
  }

  private static String join(String sep, String... parts) {
    var out = new ArrayList<String>();
    for (String p : parts) if (p != null && !p.isBlank()) out.add(p);
    return out.isEmpty() ? "알 수 없음" : String.join(sep, out);
  }
}
