package kr.co.feel2real.codi;

import java.util.Map;

/**
 * 비서 앱 알림 고르기(원장 2026-12-17 「뮤즈·피클·버드 알림을 코디가 캐치해 클로드 두뇌에게 알려 미리 준비」).
 * 정해 둔 비서 앱의 알림만, 짧게 자르고 숫자 덩어리(인증번호·계좌 등)를 가려서 서버로 넘긴다. 카톡은 개인 대화라 받지 않고,
 * 톡톡박사 방 알림만 받는다(원장 2026-12-17 「톡톡박사가 기차표 예약하라고 보낸 메시지를 캐치」).
 */
final class AssistantNotice {
  static final int TEXT_LIMIT = 200;

  /** 패키지 → 비서방에 보일 이름. 서버 비서 목록(assistant-catalog.json)과 같은 앱. */
  private static final Map<String, String> PACKAGES =
      Map.of(
          "com.facebook.aura", "뮤즈",
          "com.pickle.client", "피클",
          "com.anthropic.claude", "Claude",
          "com.openai.chatgpt", "ChatGPT",
          "ai.x.grok", "그록",
          "ai.perplexity.app.android", "퍼플렉시티",
          "com.google.android.apps.bard", "제미나이");

  /** 패키지를 모르는 비서(버드·모두의 AI 등)는 앱 이름으로 찾는다. */
  private static final String[] LABELS = {"버드", "모두의"};

  private AssistantNotice() {}

  static final String KAKAO = "com.kakao.talk";
  static final String TOKTOK = "톡톡박사";
  /** 카카오 개인 AI 에이전트 카나나(카톡 안 대화방, 원장 2026-12-17 「현재 카톡방에 카나나가 있음」). */
  static final String KANANA = "카나나";
  /** 카나나의 바뀔 이름(원장 2026-12-17 「하츠로 변경 예정」). 알림의 비서 이름은 지금 보이는 이름 그대로 쓴다. */
  static final String HARTS = "하츠";

  /** 받을 비서 앱이면 비서 이름, 아니면 null. 카톡은 제목이나 방 이름에 「톡톡박사」·「카나나」가 있을 때만. */
  static String assistant(String pkg, String appLabel, CharSequence title, CharSequence room) {
    if (!KAKAO.equals(pkg)) return assistant(pkg, appLabel);
    if (mentions(title, TOKTOK) || mentions(room, TOKTOK)) return TOKTOK;
    if (mentions(title, KANANA) || mentions(room, KANANA)) return KANANA;
    if (mentions(title, HARTS) || mentions(room, HARTS)) return HARTS;
    return null;
  }

  private static boolean mentions(CharSequence text, String name) {
    if (text == null) return false;
    String t = text.toString();
    // 카톡 방 제목은 영어 「kanana」로 보인다(원장 폰 2026-12-17).
    return t.contains(name) || (KANANA.equals(name) && t.toLowerCase(java.util.Locale.ROOT).contains("kanana"));
  }

  static String assistant(String pkg, String appLabel) {
    if (pkg == null || pkg.equals("kr.co.feel2real.codi") || pkg.equals(KAKAO)) return null;
    String known = PACKAGES.get(pkg);
    if (known != null) return known;
    if (appLabel == null) return null;
    String label = appLabel.trim();
    for (String word : LABELS) if (label.contains(word)) return clip(label, 20);
    return null;
  }

  /** 한 줄로 줄이고 4자리 이상 숫자 덩어리를 가린다. 비면 빈 문자열. */
  static String clean(CharSequence raw) {
    if (raw == null) return "";
    String text = raw.toString().replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ").trim();
    text = text.replaceAll("\\d[\\d\\- ]{2,}\\d", "****");
    return clip(text, TEXT_LIMIT);
  }

  private static String clip(String text, int limit) {
    return text.length() <= limit ? text : text.substring(0, limit - 1) + "…";
  }
}
