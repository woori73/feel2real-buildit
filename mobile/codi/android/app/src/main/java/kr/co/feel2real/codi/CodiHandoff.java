package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.List;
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

  private CodiHandoff() {}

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
