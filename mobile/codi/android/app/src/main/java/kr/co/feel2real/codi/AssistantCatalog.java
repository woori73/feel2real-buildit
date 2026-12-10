package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 코디와 함께 일할 AI 비서 앱 목록(안드로이드 의존 없음). 비서 고르기 창에는 이 목록에 있고 설치된 앱만 보인다.
 *
 * <p>패키지 이름은 공개 앱 목록에서 확인한 것만 적는다. 확인하지 못한 앱(예: Meta Muse, 국내 AI 비서 앱)은 넣지 않았다 —
 * 기기에서 {@code adb shell pm list packages}로 이름을 확인한 뒤 한 줄 추가하고, 서버 {@code CodiAssistantCatalog}에도 같은
 * 이름과 역할을 넣는다. AndroidManifest {@code <queries>}에도 같은 패키지를 적어야 Android 11 이상에서 보인다.
 */
final class AssistantCatalog {
  /** pkg: 앱 패키지, name: 서버로 보내는 앱 종류 이름(서버 허용 목록과 같아야 함), role: 고르기 창의 한 줄 설명. */
  record Entry(String pkg, String name, String role) {}

  /** 글을 넘기는 길. SHARE: 그 앱의 공식 공유 화면(ACTION_SEND). PASTE: 공유를 받지 않는 앱은 열고 글을 클립보드에 둔다. */
  enum Route {
    SHARE,
    PASTE
  }

  static final List<Entry> ALL = List.of(
      new Entry("com.anthropic.claude", "Claude", "긴 글 읽기·정리·글쓰기·분석"),
      new Entry("com.openai.chatgpt", "ChatGPT", "폭넓은 질문 답변·아이디어·글 다듬기"),
      // Gemini 앱의 패키지는 예전 이름(Bard)을 그대로 쓴다. 공유로 글을 받지 않는 버전이면 PASTE 로 연다.
      new Entry("com.google.android.apps.bard", "Gemini", "구글 검색·지도·유튜브 정보와 함께 찾기"),
      new Entry("com.microsoft.copilot", "Copilot", "웹 검색 기반 답변·문서 초안"),
      new Entry("ai.perplexity.app.android", "Perplexity", "출처를 붙인 웹 검색 답변"),
      new Entry("com.deepseek.chat", "DeepSeek", "수학·코딩·논리 풀이"),
      new Entry("ai.x.grok", "Grok", "최신 소식·실시간 화제 찾기"));

  static final String PASTE_HINT = "붙여넣고 보내기를 누르세요";

  private AssistantCatalog() {}

  /** 목록에 있는 앱이면 그 항목, 아니면 null(아무 앱이나 AI 비서로 부르지 않는다). */
  static Entry of(String pkg) {
    for (Entry e : ALL) if (e.pkg().equals(pkg)) return e;
    return null;
  }

  /** 목록 순서대로, 설치돼 글을 넘길 수 있는 비서만. */
  static List<Entry> available(Predicate<String> usable) {
    List<Entry> list = new ArrayList<>();
    for (Entry e : ALL) if (usable.test(e.pkg())) list.add(e);
    return list;
  }

  /** 공유를 받으면 공유 화면, 실행만 되면 열고 붙여넣기, 둘 다 안 되면 null(넘길 수 없음). */
  static Route route(boolean acceptsShare, boolean launchable) {
    return acceptsShare ? Route.SHARE : launchable ? Route.PASTE : null;
  }

  /** 고르기 창의 한 줄: 앱 이름과 역할. */
  static String row(Entry e) {
    return e.name() + "\n" + e.role();
  }
}
