package kr.co.feel2real.codi;

/**
 * 「코디」 켜기 길잡이의 규칙(화면 없이 시험). 사용자가 혼자 설정을 찾게 두지 않는다(원장 2026-12-16):
 * 코디가 설명하고 그 화면을 열고, 그 화면 위에 「어디를 누르세요」를 계속 띄우며, 끝나면 코디로 스스로 돌아온다.
 * 사람이 누르는 것: 「⋮ → 제한된 설정 허용」·지문, 「코디」 스위치·「허용」(안드로이드가 사람에게만 허락한 단추).
 */
final class HandsGuide {
  /** 안드로이드 13+ 「제한된 설정」 잠금(링크로 받은 앱의 접근성·알림 접근 스위치를 회색으로 잠금)의 앱 권한 이름. */
  static final String OP_RESTRICTED = "android:access_restricted_settings";
  static final String RESTRICTED = "restricted";
  static final String ACCESSIBILITY = "accessibility";
  /** 안내 한 줄을 다시 띄우는 간격(긴 토스트 길이와 같다)과 최대 횟수(약 3분). */
  static final long TICK_MS = 3500;
  static final int MAX_TICKS = 50;
  /** 「코디」를 켠 뒤 코디로 돌아오기 표시가 유효한 시간. */
  static final long PENDING_MS = 10 * 60 * 1000L;
  static final String PENDING_FILE = "codi_hands_guide";

  private static final int SDK_TIRAMISU = 33;
  private static final int MODE_IGNORED = 1;
  private static final int MODE_ERRORED = 2;

  private HandsGuide() {}

  /** 알아들을 수 있는 단계인가. */
  static boolean known(String step) {
    return RESTRICTED.equals(step) || ACCESSIBILITY.equals(step);
  }

  /** 잠겨 있는가(13 미만은 잠금 자체가 없다). mode 를 읽지 못했으면(null) 모른다 → null. */
  static Boolean restricted(int sdk, Integer mode) {
    if (sdk < SDK_TIRAMISU) return false;
    if (mode == null) return null;
    return mode == MODE_ERRORED || mode == MODE_IGNORED;
  }

  /** 그 화면 위에 띄울 「어디를 누르세요」 한 줄. */
  static String line(String step) {
    if (RESTRICTED.equals(step)) return "코디 길잡이: 오른쪽 위 ⋮(점 세 개) → 「제한된 설정 허용」을 누르고 지문(화면 잠금)을 확인해 주세요.";
    if (ACCESSIBILITY.equals(step)) return "코디 길잡이: 「설치된 앱」 → 「코디」 → 스위치 켜기 → 「허용」을 눌러 주세요. 켜면 코디로 돌아가요.";
    return "";
  }

  /** 단계를 마쳤을 때 한 줄. 다음 화면을 코디가 바로 열 수 있으면 opened=true. */
  static String done(String step, boolean opened) {
    if (RESTRICTED.equals(step)) {
      return opened ? "잠금이 풀렸어요. 이제 「코디」를 켜는 화면을 열었어요."
          : "잠금이 풀렸어요. 「뒤로」를 누르면 코디가 다음 화면을 열어 드려요.";
    }
    if (ACCESSIBILITY.equals(step)) return "「코디」가 켜졌어요. 코디로 돌아갈게요.";
    return "";
  }

  /** 안내를 계속 띄울까: 아직 안 됐고, 최대 횟수 전. */
  static boolean keepGoing(int tick, boolean satisfied) {
    return !satisfied && tick < MAX_TICKS;
  }

  /** 「코디」가 켜져 손이 붙었을 때 코디로 돌아갈까: 길잡이가 남긴 표시가 있고 10분 안. */
  static boolean shouldReturn(long markedAt, long now) {
    return markedAt > 0 && now >= markedAt && now - markedAt <= PENDING_MS;
  }
}
