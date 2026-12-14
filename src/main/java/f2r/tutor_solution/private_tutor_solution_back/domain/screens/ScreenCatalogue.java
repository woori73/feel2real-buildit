package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 화면 목록(어디에 무슨 기능이 있는지)의 단일 출처. 데이터는 {@code screens/screen-catalogue.json}.
 * 「전체 기능」 화면과 코디 도구 {@code f2r_screen_find}가 같은 데이터를 쓴다.
 */
@Component
public class ScreenCatalogue {
  public static final String RESOURCE = "screens/screen-catalogue.json";
  static final Set<String> ROLES = Set.of("ADMIN", "TUTOR", "STUDENT");
  private static final Pattern NOT_WORD = Pattern.compile("[^\\p{IsHangul}\\p{L}\\p{N}]+");

  public record Group(String id, String name) {}

  public record Screen(String id, String path, String name, String purpose, List<String> actions,
      List<String> roles, String group, List<String> steps, List<String> related, List<String> keywords,
      String screenshot) {
    public Screen {
      actions = actions == null ? List.of() : List.copyOf(actions);
      roles = roles == null ? List.of() : List.copyOf(roles);
      steps = steps == null ? List.of() : List.copyOf(steps);
      related = related == null ? List.of() : List.copyOf(related);
      keywords = keywords == null ? List.of() : List.copyOf(keywords);
    }

    public boolean openableBy(String role) {
      return role != null && roles.contains(role);
    }
  }

  public record Data(List<Group> groups, List<Screen> screens) {}

  /** 「전체 기능」 화면의 한 묶음. */
  public record Section(Group group, List<Screen> screens) {}

  private final Data data;
  private final Map<String, Group> groups = new LinkedHashMap<>();
  private final Map<String, Screen> byId = new LinkedHashMap<>();
  /** 지금 돌아가는 서버에 처리기가 있는 주소인가. 시작 전·시험에서는 모두 있다고 본다({@link ScreenAvailability}). */
  private volatile Predicate<String> served = path -> true;

  public ScreenCatalogue() {
    this(load());
  }

  ScreenCatalogue(Data data) {
    this.data = data;
    for (Group g : data.groups())
      if (groups.put(g.id(), g) != null) throw new IllegalStateException("duplicate group " + g.id());
    Set<String> paths = new HashSet<>();
    for (Screen s : data.screens()) {
      if (byId.put(s.id(), s) != null) throw new IllegalStateException("duplicate screen " + s.id());
      if (!paths.add(s.path())) throw new IllegalStateException("duplicate path " + s.path());
      if (!s.path().startsWith("/") || s.path().startsWith("//")) throw new IllegalStateException("bad path " + s.path());
      if (!groups.containsKey(s.group())) throw new IllegalStateException("unknown group " + s.id());
      if (s.roles().isEmpty() || !ROLES.containsAll(s.roles())) throw new IllegalStateException("bad roles " + s.id());
      if (blank(s.name()) || blank(s.purpose())) throw new IllegalStateException("name/purpose " + s.id());
      // 학생만 여는 화면은 「전체 기능」 메뉴가 없으므로 가는 길을 반드시 적는다.
      if (!s.openableBy("ADMIN") && !s.openableBy("TUTOR") && s.steps().isEmpty())
        throw new IllegalStateException("student screen needs steps " + s.id());
    }
    for (Screen s : data.screens())
      for (String r : s.related())
        if (!byId.containsKey(r)) throw new IllegalStateException("unknown related " + r + " in " + s.id());
  }

  static Data load() {
    try (InputStream in = ScreenCatalogue.class.getClassLoader().getResourceAsStream(RESOURCE)) {
      if (in == null) throw new IllegalStateException("missing " + RESOURCE);
      return JsonMapper.builder().build().readValue(in, Data.class);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * 이 서버에서 실제로 열리는 화면만 남긴다. 프로필로 꺼진 화면(예: google-accounts가 꺼진 서버의 「재원생 가입 승인」)을
   * 코디·「전체 기능」이 「열기」로 내주면 휴대폰 앱에서 오류 화면만 남기 때문이다.
   */
  void restrictTo(Predicate<String> servedPath) {
    this.served = servedPath == null ? path -> true : servedPath;
  }

  /** 이 화면의 주소를 지금 서버가 처리하는가. */
  public boolean isServed(Screen s) {
    return s != null && served.test(s.path());
  }

  /** 지금 서버에서 열리는 화면. */
  public List<Screen> screens() {
    return data.screens().stream().filter(this::isServed).toList();
  }

  /** 지금 서버에서 열리지 않는 화면도 포함한 목록 전체(목록 검사용). */
  List<Screen> allScreens() {
    return data.screens();
  }

  public Optional<Screen> byId(String id) {
    return Optional.ofNullable(byId.get(id)).filter(this::isServed);
  }

  public String groupName(String groupId) {
    Group g = groups.get(groupId);
    return g == null ? "" : g.name();
  }

  /** 이 역할이 열 수 있는 화면만 묶음 순서대로. */
  public List<Section> sections(String role) {
    List<Section> out = new ArrayList<>();
    for (Group g : groups.values()) {
      var list = data.screens().stream()
          .filter(s -> s.group().equals(g.id()) && s.openableBy(role) && isServed(s)).toList();
      if (!list.isEmpty()) out.add(new Section(g, list));
    }
    return out;
  }

  /** 가는 길. 적어 둔 길이 없으면 「전체 기능」 묶음에서 찾는 길을 만든다. */
  public List<String> steps(Screen s) {
    if (!s.steps().isEmpty()) return s.steps();
    return List.of("화면 위쪽 메뉴에서 「전체 기능」을 누릅니다.",
        "「" + groupName(s.group()) + "」 묶음에서 「" + s.name() + "」을 누릅니다. 위쪽 검색칸에 「"
            + (s.keywords().isEmpty() ? s.name() : s.keywords().getFirst()) + "」을 적어도 바로 나옵니다.");
  }

  /** 역할이 열 수 있는 화면 중 질문과 가장 잘 맞는 순서. 맞는 것이 없으면 빈 목록. */
  public List<Screen> find(String query, String role, int limit) {
    List<String> terms = terms(query);
    if (terms.isEmpty() || limit <= 0) return List.of();
    record Hit(Screen screen, int score, int order) {}
    List<Hit> hits = new ArrayList<>();
    var screens = data.screens();
    for (int i = 0; i < screens.size(); i++) {
      Screen s = screens.get(i);
      if (!s.openableBy(role) || !isServed(s)) continue;
      int score = 0;
      for (String t : terms) score += score(s, t);
      if (score > 0) hits.add(new Hit(s, score, i));
    }
    hits.sort(Comparator.comparingInt(Hit::score).reversed().thenComparingInt(Hit::order));
    return hits.stream().limit(limit).map(Hit::screen).toList();
  }

  static List<String> terms(String query) {
    if (query == null) return List.of();
    List<String> out = new ArrayList<>();
    for (String raw : query.toLowerCase(Locale.ROOT).split("\\s+")) {
      String t = norm(raw);
      if (t.length() >= 2 && !out.contains(t)) out.add(t);
    }
    String whole = norm(query.toLowerCase(Locale.ROOT));
    if (whole.length() >= 2 && !out.contains(whole) && out.size() > 1) out.add(whole);
    return out;
  }

  static String norm(String s) {
    return s == null ? "" : NOT_WORD.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("");
  }

  /** 이름 > 찾는 말 > 하는 일·버튼 > 주소 순으로 가중치를 준다. 조사가 붙어도 맞도록 양쪽 포함을 본다. */
  private static int score(Screen s, String t) {
    int best = 0;
    String name = norm(s.name());
    if (name.equals(t)) best = 10;
    else if (name.contains(t) || (name.length() >= 2 && t.contains(name))) best = 6;
    for (String k : s.keywords()) {
      String kw = norm(k);
      if (kw.isEmpty()) continue;
      if (kw.equals(t)) best = Math.max(best, 8);
      else if (kw.contains(t) || (kw.length() >= 2 && t.contains(kw))) best = Math.max(best, 5);
    }
    int extra = 0;
    if (norm(s.purpose()).contains(t)) extra += 2;
    for (String a : s.actions()) if (norm(a).contains(t)) { extra += 1; break; }
    if (norm(s.path()).contains(t)) extra += 1;
    return best + extra;
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }
}
