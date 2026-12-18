package kr.co.feel2real.codi;

/**
 * 말 한 번 동안 알아들은 글을 모은다(원장 실사용 2026-12-18 「코디 말하기 — 길어지면 앞 부분은 없어짐」). 안드로이드 기능 없이 계산만 한다.
 *
 * <p>휴대폰 인식기는 길게 말하면 쉼에서 회차를 끝내고 다음 중간 글을 처음부터 새로 보낸다. 그 글로 말풍선 글을 바꿔 끼우면 앞부분이
 * 사라졌다. 끝난 회차의 글은 모은 글에 붙여 두고, 화면에는 모은 글 + 지금 듣는 글을 보인다. 오류·끊김으로는 비우지 않고 보내거나
 * 취소할 때만 비운다. 웹 코디(codi_voice_input.js speechJoin)와 같은 규칙이다.
 */
final class SpeechJoin {
  private String kept = "";
  private String run = "";

  /** 중간 글. 처음부터 다시 시작한 글이면(첫 낱말이 다르고 더 짧다) 앞 회차 글을 모은 글에 붙인다. */
  void partial(String text) {
    String next = words(text);
    if (next.isEmpty()) return;
    if (run.isEmpty() && kept.endsWith(next)) return; // 끝난 구간을 중간 글로 한 번 더 보낸 것
    if (restarted(run, next)) kept = join(kept, run);
    run = next;
  }

  /**
   * 회차(또는 구간)가 끝난 글. 비었으면 마지막 중간 글을 쓴다. 최종 글이 중간 글의 뒷부분만 담았으면(긴 말에서 앞을 빼고 준
   * 인식기) 중간 글 뒤에 잇는다.
   */
  void finalText(String text) {
    String got = words(text);
    if (got.isEmpty()) got = run;
    else if (restarted(run, got)) got = join(run, got);
    kept = join(kept, got);
    run = "";
  }

  /** 지금까지 알아들은 글 전체. */
  String text() {
    return join(kept, run);
  }

  void clear() {
    kept = "";
    run = "";
  }

  static String words(String text) {
    return text == null ? "" : text.replaceAll("\\s+", " ").trim();
  }

  private static String firstWord(String text) {
    int space = text.indexOf(' ');
    return space < 0 ? text : text.substring(0, space);
  }

  static boolean restarted(String previous, String next) {
    return !previous.isEmpty() && !firstWord(next).equals(firstWord(previous)) && next.length() < previous.length();
  }

  /** head 뒤에 tail을 잇는다. tail이 이미 head를 담고 있거나 head 끝과 같으면 겹치지 않게. */
  static String join(String head, String tail) {
    if (head.isEmpty()) return tail;
    if (tail.isEmpty()) return head;
    if (tail.startsWith(head) || (firstWord(tail).equals(firstWord(head)) && tail.length() >= head.length())) return tail;
    if (head.endsWith(tail)) return head;
    return head + " " + tail;
  }
}
