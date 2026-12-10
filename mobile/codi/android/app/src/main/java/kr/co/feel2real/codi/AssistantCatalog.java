package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 코디와 함께 일할 AI 비서 앱 목록(안드로이드 의존 없음). 비서 고르기 창에는 이 목록에 있고 설치된 앱만, 이 순서로 보인다.
 *
 * <p>화면과 서버에는 한국 사용자가 부르는 한국어 이름(name)을 쓰고, 영문 이름 등은 별칭(aliases)으로 남긴다.
 * 패키지 이름은 공개 앱 목록에서 확인한 것만 적는다. 패키지를 모르는 앱(pkg = null)은 설치된 앱의 런처 아이콘
 * (MAIN/LAUNCHER) 이름이 이름 또는 별칭과 정확히 같을 때만 고른다. 앱 목록과 아이콘 이름은 기기 밖으로 보내지 않는다.
 * 비서를 더하거나 바꾸면 서버 {@code CodiAssistantCatalog}에도 같은 이름·별칭·역할을 넣는다. 패키지로 넣을 때는
 * AndroidManifest {@code <queries>}에도 적어야 Android 11 이상에서 보인다. 한국에서 거의 쓰지 않는 앱은 넣지 않는다.
 */
final class AssistantCatalog {
  /**
   * pkg: 앱 패키지(모르면 null), name: 화면·서버용 한국어 이름, role: 고르기 창의 한 줄 설명, aliases: 영문 이름 등,
   * upcoming: 아직 출시 전이면 true — 설치돼 있지 않을 때 「출시 예정」으로만 보이고 스토어 링크를 열지 않는다.
   */
  record Spec(String name, String pkg, String role, List<String> aliases, boolean upcoming) {
    Spec(String name, String pkg, String role, List<String> aliases) {
      this(name, pkg, role, aliases, false);
    }

    boolean called(String label) {
      if (label == null) return false;
      String l = label.trim();
      return name.equals(l) || aliases.contains(l);
    }
  }

  /** 이 기기에서 찾은 비서 하나: 실제 패키지와 한국어 이름·역할. */
  record Entry(String pkg, String name, String role) {}

  /** 고르기 창의 한 줄: 설치돼 있으면 entry, 아니면 null(설치하기 또는 출시 예정). */
  record Choice(Spec spec, Entry entry) {}

  /** 설치된 앱의 런처 아이콘 하나(패키지와 아이콘 이름). */
  record Launcher(String pkg, String label) {}

  /** 글을 넘기는 길. SHARE: 그 앱의 공식 공유 화면(ACTION_SEND). PASTE: 공유를 받지 않는 앱은 열고 글을 클립보드에 둔다. */
  enum Route {
    SHARE,
    PASTE
  }

  static final List<Spec> SPECS = List.of(
      // Gemini 앱의 패키지는 예전 이름(Bard)을 그대로 쓴다. 공유로 글을 받지 않는 버전이면 PASTE 로 연다.
      new Spec("제미나이", "com.google.android.apps.bard", "구글 검색·지도·유튜브 정보와 함께 찾기", List.of("Gemini")),
      // 패키지 미확인: 홈 화면 아이콘 이름으로 찾는다.
      new Spec("뮤즈", null, "개인 일정·할 일·예약을 챙기는 개인 에이전트(학원 맥락은 코디가 정리해 건넴)", List.of("Muse")),
      new Spec("피클", null, "전화 대행·예약·주문 같은 심부름(학원 맥락은 코디가 정리해 건넴)", List.of("Pickle")),
      // TODO(출시 후): 출시되면 upcoming 을 false 로 바꾸고, 패키지 이름이 확인되면 null 을 그 이름으로 바꾸고
      //  manifest <queries> 에 <package> 한 줄을 더한다. 설치돼 있으면 출시 예정 표시와 상관없이 아이콘 이름으로 보인다.
      new Spec("모두의 AI 비서", null, "공공 서비스·정부 지원 안내", List.of("모두의 AI", "모두의AI"), true),
      new Spec("챗GPT", "com.openai.chatgpt", "폭넓은 질문 답변·아이디어·글 다듬기", List.of("ChatGPT")),
      new Spec("클로드", "com.anthropic.claude", "긴 글 읽기·정리·글쓰기·분석", List.of("Claude")),
      new Spec("코파일럿", "com.microsoft.copilot", "웹 검색 기반 답변·문서 초안", List.of("Copilot")),
      new Spec("퍼플렉시티", "ai.perplexity.app.android", "출처를 붙인 웹 검색 답변", List.of("Perplexity")),
      new Spec("딥시크", "com.deepseek.chat", "수학·코딩·논리 풀이", List.of("DeepSeek")),
      new Spec("그록", "ai.x.grok", "최신 소식·실시간 화제 찾기", List.of("Grok")));

  static final String PASTE_HINT = "붙여넣고 보내기를 누르세요";

  private AssistantCatalog() {}

  /** 패키지가 확인된 비서면 그 항목, 아니면 null(아무 앱이나 AI 비서로 부르지 않는다). */
  static Entry of(String pkg) {
    for (Spec s : SPECS) if (s.pkg() != null && s.pkg().equals(pkg)) return new Entry(pkg, s.name(), s.role());
    return null;
  }

  /** 패키지로 먼저, 없으면 패키지를 모르는 비서 중 런처 아이콘 이름이 정확히 같은 것으로 찾는다. 둘 다 아니면 null. */
  static Entry match(String pkg, String label) {
    Entry known = of(pkg);
    if (known != null || pkg == null) return known;
    for (Spec s : SPECS) if (s.pkg() == null && s.called(label)) return new Entry(pkg, s.name(), s.role());
    return null;
  }

  /** 패키지가 확인된 비서만(런처 아이콘을 보지 않을 때). */
  static List<Entry> available(Predicate<String> usable) {
    return available(usable, List.of());
  }

  /** 목록 순서대로, 설치돼 글을 넘길 수 있는 비서만. 아직 출시·설치 전인 앱은 보이지 않다가 설치되면 저절로 보인다. */
  static List<Entry> available(Predicate<String> usable, List<Launcher> launchers) {
    List<Entry> list = new ArrayList<>();
    for (Spec s : SPECS) {
      if (s.pkg() != null) {
        if (usable.test(s.pkg())) list.add(new Entry(s.pkg(), s.name(), s.role()));
        continue;
      }
      for (Launcher l : launchers) {
        if (of(l.pkg()) != null || !s.called(l.label()) || !usable.test(l.pkg())) continue;
        if (list.stream().noneMatch(x -> x.pkg().equals(l.pkg()))) list.add(new Entry(l.pkg(), s.name(), s.role()));
        break;
      }
    }
    return list;
  }

  /** 고르기 창에서 누른 앱: 지금 설치돼 있는 비서 목록에 있을 때만 그 항목, 아니면 null(아무 패키지나 등록하지 않는다). */
  static Entry pick(List<Entry> available, String pkg) {
    if (pkg == null || pkg.isBlank()) return null;
    for (Entry e : available) if (e.pkg().equals(pkg)) return e;
    return null;
  }

  /** 등록 칸(1~5): 이미 등록한 앱이면 그 칸, 아니면 첫 빈칸, 다 찼으면 0. saved[i] = i+1번 칸의 패키지(빈칸은 ""). */
  static int slot(List<String> saved, String pkg) {
    int free = 0;
    for (int i = 0; i < saved.size() && i < 5; i++) {
      String previous = saved.get(i) == null ? "" : saved.get(i);
      if (previous.equals(pkg)) return i + 1;
      if (free == 0 && previous.isEmpty()) free = i + 1;
    }
    return free;
  }

  /** 목록의 모든 비서를 순서대로: 설치된 것은 등록할 수 있고, 아닌 것은 설치하기(또는 출시 예정)로 보인다. */
  static List<Choice> choices(Predicate<String> usable, List<Launcher> launchers) {
    List<Entry> found = available(usable, launchers);
    List<Choice> list = new ArrayList<>();
    for (Spec s : SPECS) {
      Entry entry = found.stream().filter(e -> e.name().equals(s.name())).findFirst().orElse(null);
      list.add(new Choice(s, entry));
    }
    return list;
  }

  /** 설치 링크: 앞의 것(market://)이 열리지 않으면 다음 것(https://play.google.com)을 연다. 출시 예정이면 빈 목록. */
  static List<String> storeLinks(Spec s) {
    if (s.upcoming()) return List.of();
    if (s.pkg() != null)
      return List.of("market://details?id=" + s.pkg(), "https://play.google.com/store/apps/details?id=" + s.pkg());
    String q = java.net.URLEncoder.encode(s.name() + " AI", java.nio.charset.StandardCharsets.UTF_8);
    return List.of("market://search?q=" + q + "&c=apps", "https://play.google.com/store/search?q=" + q + "&c=apps");
  }

  /** 고르기 창의 한 줄: 「제미나이 — 역할」, 설치 전이면 「— 설치하기」, 출시 전이면 「— 출시 예정」. */
  static String row(Choice c) {
    if (c.entry() != null) return row(c.entry());
    return c.spec().name() + (c.spec().upcoming() ? " — 출시 예정" : " — 설치하기");
  }

  /** 공유를 받으면 공유 화면, 실행만 되면 열고 붙여넣기, 둘 다 안 되면 null(넘길 수 없음). */
  static Route route(boolean acceptsShare, boolean launchable) {
    return acceptsShare ? Route.SHARE : launchable ? Route.PASTE : null;
  }

  /** 고르기 창의 한 줄: 「제미나이 — 역할」. */
  static String row(Entry e) {
    return e.name() + " — " + e.role();
  }
}
