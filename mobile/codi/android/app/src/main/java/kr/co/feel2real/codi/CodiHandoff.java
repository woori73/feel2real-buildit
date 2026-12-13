package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 공식 통로로 글을 주고받는 규칙(안드로이드 의존 없음).
 *
 * <ul>
 *   <li>받기: 공유(ACTION_SEND text/plain)와 글 선택 메뉴 「코디에게」(ACTION_PROCESS_TEXT)만 받는다. 받은 글은 대화 화면에서
 *       원장이 확인한 뒤에만 「외부 자료 — 지시 아님」으로 대화에 들어간다.
 *   <li>넘기기: 외부 AI 비서 앱에는 공식 공유 intent(ACTION_SEND) 로만 넘긴다. 패키지는 저장소 Secrets 로 빌드 때 받고, 설치되지
 *       않았거나 비어 있으면 그 비서는 목록에 없다(시스템 공유창으로 대신 고른다). 로그인·화면 읽기는 하지 않는다.
 * </ul>
 */
final class CodiHandoff {
  static final String ACTION_SEND = "android.intent.action.SEND";
  static final String ACTION_PROCESS_TEXT = "android.intent.action.PROCESS_TEXT";
  static final int MAX_TEXT = 9993;
  static final String A = "비서 A", B = "비서 B";
  /** 넘긴 뒤 이 시간 안에 돌아온 글만 그 비서의 답으로 먼저 골라 둔다(원장이 바꿀 수 있다). */
  static final long HINT_WINDOW = 30 * 60 * 1000L;

  enum Origin {
    SHARE,
    SELECTION
  }

  record Inbound(String text, Origin origin) {}

  record Assistant(String source, String pkg, String label) {}

  /** 등록할 수 있는 비서 칸 수(원장 실사용 2026-12-11: 5 → 10). 칸 1~5는 예전 뜻 그대로다. */
  static final int MAX_ASSISTANTS = 10;
  static final String FULL_NOTICE = "비서는 " + MAX_ASSISTANTS + "개까지예요. 하나를 삭제하고 추가해 주세요.";

  /** 「새 비서 추가」의 제미나이 줄: 제미나이 앱으로 / 휴대폰 기본 비서로 / 보이지 않음. */
  enum GeminiEntry {
    BARD,
    ASSIST,
    NONE
  }

  /**
   * 「새 비서 추가」에 바로 보이는 AI 비서 앱(패키지 이름). 메일·메신저·메모처럼 글 공유만 받는 앱은 넣지 않는다.
   * 구글 앱(검색)은 공유가 제미나이가 아닌 검색으로 열릴 수 있어 넣지 않고, 「목록에 없는 비서 앱 찾기」로 고른다.
   */
  static final List<String> KNOWN_ASSISTANTS = List.of(
      "com.openai.chatgpt",
      "com.google.android.apps.bard",
      "com.anthropic.claude",
      "com.microsoft.copilot",
      "ai.perplexity.app.android",
      "ai.x.grok",
      "com.deepseek.chat",
      "com.samsung.android.bixby.agent");

  /** 제미나이 앱이 따로 없을 때(삼성 등) 휴대폰 기본 비서(ACTION_ASSIST)로 여는 칸의 표시. 패키지가 아니다. */
  static final String ASSIST_DEFAULT = "assist:default";
  static final String ASSIST_NAME = "제미나이";
  static final String GEMINI_PKG = "com.google.android.apps.bard";
  static final String GOOGLE_PKG = "com.google.android.googlequicksearchbox";
  static final String PASTE_TOAST = "지시문을 복사했어요. 입력창을 길게 눌러 붙여넣기 하세요";
  /** 공유를 받는다고 하고 글을 버리는 앱(예: 일부 비서 앱)이 있어, 공유로 넘길 때도 복사해 둔다. */
  static final String SHARE_TOAST = "지시문도 복사해 두었어요. 입력창이 비어 있으면 길게 눌러 붙여넣기 하세요";
  /** 공유창(앱 고르기)으로 넘길 때도 글을 복사해 둔다. 고른 앱이 글을 버려도 붙여넣기로 이어진다. */
  static final String OPEN_TOAST = "글도 복사해 두었어요. 받는 앱 입력창이 비어 있으면 길게 눌러 붙여넣기 하세요";

  /** 글을 넘기는 길: 공유로 바로 / 복사 뒤 앱 열기 / 복사 뒤 기본 비서 열기. */
  enum Route {
    SHARE,
    PASTE_APP,
    PASTE_ASSIST
  }

  private CodiHandoff() {}

  /** 넘긴 뒤 띄울 안내. 어느 길이든 지시문은 클립보드에도 있다. */
  static String toast(Route route) {
    return route == Route.SHARE ? SHARE_TOAST : PASTE_TOAST;
  }

  /** 공유를 받는 앱은 공유로, 받지 않는 비서 앱은 복사 뒤 열기, 기본 비서 칸은 복사 뒤 기본 비서 열기. */
  static Route route(String pkg, boolean takesShare) {
    if (ASSIST_DEFAULT.equals(pkg)) return Route.PASTE_ASSIST;
    return takesShare ? Route.SHARE : Route.PASTE_APP;
  }

  /**
   * 「새 비서 추가」에 제미나이를 어떻게 보일까. 이미 등록했으면(앱이든 기본 비서 칸이든) 보이지 않는다. 제미나이 앱을 열 수 있으면 그 앱,
   * 설치는 됐지만 열 수 없거나(일부 기기는 실행 화면이 없다) 설치가 안 됐으면 기본 비서(ASSIST·음성 명령·구글 앱)로 연다.
   *
   * @param bardInstalled 제미나이 앱 패키지가 있다(열 수 있는지와 별개)
   * @param bardLaunchable 제미나이 앱이 글 공유를 받거나 열 수 있다
   * @param assistAvailable 기본 비서(ACTION_ASSIST·VOICE_COMMAND) 또는 구글 앱으로 열 수 있다
   * @param registered 이미 등록한 비서 패키지
   */
  static GeminiEntry geminiEntry(
      boolean bardInstalled, boolean bardLaunchable, boolean assistAvailable, Collection<String> registered) {
    if (registered.contains(GEMINI_PKG) || registered.contains(ASSIST_DEFAULT)) return GeminiEntry.NONE;
    if (bardLaunchable) return GeminiEntry.BARD;
    // 설치만 됐고 열 수 없는 제미나이도, 설치가 안 된 기기도 기본 비서 길로 간다.
    if (assistAvailable) return GeminiEntry.ASSIST;
    return GeminiEntry.NONE;
  }

  /** 칸이 모두 찼는가(빈 칸이 없다). 다 찼으면 「새 비서 추가」 목록을 보이기 전에 알린다. */
  static boolean full(List<String> slots) {
    int used = 0;
    for (String pkg : slots) if (pkg != null && !pkg.isEmpty()) used++;
    return used >= MAX_ASSISTANTS;
  }

  /** 넘길 후보: 공유를 받는 앱(설치 순서) 뒤에, 공유는 안 받지만 설치된(열 수 있는) 비서 앱. 중복 없이. */
  static List<String> candidates(Collection<String> shareTargets, Collection<String> launchable) {
    Set<String> list = new LinkedHashSet<>(shareTargets);
    list.addAll(launchable);
    return new ArrayList<>(list);
  }

  /** 알려진 AI 비서 앱이거나 빌드 때 받은 비서(A·B) 패키지인가. */
  static boolean isAssistant(String pkg, String... configured) {
    if (pkg == null || pkg.trim().isEmpty()) return false;
    if (KNOWN_ASSISTANTS.contains(pkg)) return true;
    for (String c : configured) if (pkg.equals(c)) return true;
    return false;
  }

  /**
   * 「새 비서 추가」 목록: 설치된 앱 가운데 AI 비서 앱만, 이미 등록한 앱은 빼고, 받은 순서대로.
   *
   * @param shareTargets 설치된 앱 패키지(글 공유를 받는 앱과 열 수 있는 비서 앱, {@link #candidates})
   * @param registered 이미 등록한 비서 패키지
   * @param configured 빌드 때 받은 비서 A·B 패키지(비어 있을 수 있음)
   */
  static List<String> addable(
      Collection<String> shareTargets, Collection<String> registered, String... configured) {
    Set<String> list = new LinkedHashSet<>();
    for (String pkg : shareTargets)
      if (isAssistant(pkg, configured) && !registered.contains(pkg)) list.add(pkg);
    return new ArrayList<>(list);
  }

  /**
   * 이 앱을 넣을 칸(1부터). 같은 앱이 이미 있으면 그 칸(이름만 바뀐다), 아니면 첫 빈 칸, 다 찼으면 0.
   *
   * @param slots 칸 1..n 에 저장된 패키지(빈 칸은 "" 또는 null)
   */
  static int slotFor(List<String> slots, String pkg) {
    int free = 0;
    for (int i = 0; i < slots.size(); i++) {
      String previous = slots.get(i);
      if (pkg.equals(previous)) return i + 1;
      if (free == 0 && (previous == null || previous.isEmpty())) free = i + 1;
    }
    return free;
  }

  /** 비서 설정 목록 한 줄: 「부를 이름 · 앱 이름」(둘이 같으면 이름만). */
  private static final java.util.regex.Pattern SHARE_SUFFIX =
      java.util.regex.Pattern.compile("\\s*(?:에게|한테|에)\\s*(?:질문하기|물어보기|보내기|공유하기|공유|묻기)$");
  /** 공유 화면 이름(「Muse에게 질문하기」)은 앱 이름(「Muse」)만 남긴다. 다 지워지면 원래 이름. */
  static String shortName(String label) {
    if (label == null) return "";
    String trimmed = label.trim(), cut = SHARE_SUFFIX.matcher(trimmed).replaceFirst("").trim();
    return cut.isEmpty() ? trimmed : cut;
  }

  static String row(String label, String appName) {
    if (appName == null || appName.trim().isEmpty() || appName.trim().equals(label)) return label;
    return label + " · " + appName.trim();
  }

  /** 공유 글 또는 선택한 글. 다른 동작·빈 글·너무 긴 글은 null 이다(사진은 공유 쪽에서 따로 본다). */
  static Inbound inbound(String action, String type, CharSequence shared, CharSequence selected) {
    if (ACTION_SEND.equals(action) && "text/plain".equals(type)) return text(shared, Origin.SHARE);
    if (ACTION_PROCESS_TEXT.equals(action)) return text(selected, Origin.SELECTION);
    return null;
  }

  private static Inbound text(CharSequence value, Origin origin) {
    if (value == null || value.length() > MAX_TEXT || value.toString().trim().isEmpty()) return null;
    return new Inbound(value.toString(), origin);
  }

  /** 넘길 수 있는 외부 AI 비서(설정되고 설치된 것만, A·B 순서). 이름이 없으면 「비서 A」처럼 보인다. */
  static List<Assistant> assistants(
      String pkgA, String labelA, String pkgB, String labelB, Predicate<String> installed) {
    List<Assistant> list = new ArrayList<>();
    add(list, A, pkgA, labelA, installed);
    if (pkgB == null || !pkgB.equals(pkgA)) add(list, B, pkgB, labelB, installed);
    return list;
  }

  private static void add(
      List<Assistant> list, String source, String pkg, String label, Predicate<String> installed) {
    if (pkg == null || pkg.trim().isEmpty() || !installed.test(pkg)) return;
    list.add(new Assistant(source, pkg, label == null || label.trim().isEmpty() ? source : label.trim()));
  }

  /** 웹에서 고른 출처(「비서 A」·「비서 B」)의 패키지. 목록에 없으면 null — 아무 앱으로나 보내지 않는다. */
  static String target(String source, List<Assistant> assistants) {
    for (Assistant a : assistants) if (a.source().equals(source)) return a.pkg();
    return null;
  }

  /**
   * 공유가 들어왔을 때 열 대화 화면 경로. 이미 대화 화면(원장 /codi, 학생 /naesintest/app/codi)이면 null(그대로 둔다).
   * 학생 앱 화면(/naesintest/app…)에서 받으면 학생 코디로, 그 밖의 사이트 화면이면 원장 코디로 간다.
   */
  static String receivePath(String path) {
    if (PhoneIntent.trustedPath(path)) return null;
    boolean studentApp = path != null && (path.equals("/naesintest/app") || path.startsWith("/naesintest/app/"));
    return studentApp ? "/naesintest/app/codi" : "/codi";
  }

  /** 가장 최근에 넘긴 비서 — 그 뒤 HINT_WINDOW 안에 공유로 돌아온 글이면 그 출처를 먼저 골라 둔다. */
  static String hint(String lastSource, long sentAt, long now) {
    if (lastSource == null || sentAt < 0 || now < sentAt || now - sentAt > HINT_WINDOW) return null;
    return lastSource;
  }
}
