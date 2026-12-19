package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 코디 손의 길게 누르기·끌어 옮기기 계획(안드로이드 없이 시험하는 순수 계산). 홈 화면 아이콘 정리(원장 2026-12-18 폴드6): 아이콘을 길게 눌러
 * 들어 올리고 → 옮기고 → 놓을 자리에서 잠깐 머문 뒤 놓아야 런처가 받는다. CodiHands가 이 계획을 이어지는 손가락 한 줄(continueStroke)로 그린다.
 */
final class HandsGesture {
  private HandsGesture() {}

  static final int LONG_PRESS_MS = 1000;
  static final int HOLD_MS = 900;
  static final int MOVE_MS = 700;
  static final int END_HOLD_MS = 400;
  static final int MIN_PRESS_MS = 500;
  static final int MIN_MOVE_MS = 100;
  static final int MAX_MS = 3000;

  /** 손가락이 한 번에 그리는 한 토막(시작점 → 끝점, 걸리는 시간). 시작과 끝이 같으면 그 자리에서 머문다. */
  static final class Segment {
    final int fromX, fromY, toX, toY;
    final long durationMs;

    Segment(int fromX, int fromY, int toX, int toY, long durationMs) {
      this.fromX = fromX;
      this.fromY = fromY;
      this.toX = toX;
      this.toY = toY;
      this.durationMs = durationMs;
    }
  }

  /** 길게 누르는 시간: 없거나 0 이하면 1초, 0.5~3초 사이로. */
  static long longPressMs(int requested) {
    return clamp(requested, LONG_PRESS_MS, MIN_PRESS_MS);
  }

  /** 화면 좌표는 0 아래로 내려가지 않는다. */
  static int coord(int value) {
    return Math.max(0, value);
  }

  /**
   * 끌어 옮기기 계획: ① 시작점에서 머물기(아이콘 들어 올리기) → ② 끝점까지 옮기기 → ③ 끝점에서 머물기(놓을 자리 받기). endHoldMs가 0이면 ③은
   * 없고, 음수면 기본 0.4초. 시간은 0.5(옮기기 0.1)~3초 사이로 맞춘다.
   */
  static List<Segment> drag(int startX, int startY, int endX, int endY, int holdMs, int moveMs, int endHoldMs) {
    int sx = coord(startX), sy = coord(startY), ex = coord(endX), ey = coord(endY);
    List<Segment> plan = new ArrayList<>();
    plan.add(new Segment(sx, sy, sx, sy, clamp(holdMs, HOLD_MS, MIN_PRESS_MS)));
    plan.add(new Segment(sx, sy, ex, ey, clamp(moveMs, MOVE_MS, MIN_MOVE_MS)));
    long end = endHoldMs < 0 ? END_HOLD_MS : Math.min(MAX_MS, endHoldMs);
    if (end > 0) plan.add(new Segment(ex, ey, ex, ey, end));
    return Collections.unmodifiableList(plan);
  }

  /** 한 번의 손놀림으로 그릴 길(점 목록)과 걸리는 시간. */
  static final class Trace {
    final List<int[]> points;
    final long durationMs;

    Trace(List<int[]> points, long durationMs) {
      this.points = points;
      this.durationMs = durationMs;
    }
  }

  static final int WIGGLE_MAX_PX = 8;
  static final int WIGGLE_MAX_POINTS = 400;
  static final double MIN_SPEED = 0.05;

  /**
   * 끌어 옮기기 계획을 손가락을 한 번도 떼지 않는 한 줄로 바꾼다(원장 2026-12-19 폴드6: 토막을 이어 그리면 삼성 홈이 아이콘을 받지 않음). 한 줄은 같은
   * 빠르기로 그려지므로, 머무는 토막은 제자리에서 몇 픽셀씩 오가는 길로 채워 그 시간만큼 머물게 한다(누르기로 인정되는 범위 안).
   */
  static Trace trace(List<Segment> plan) {
    double speed = MIN_SPEED;
    for (Segment s : plan) {
      double len = Math.hypot(s.toX - s.fromX, s.toY - s.fromY);
      if (len > 0) speed = Math.max(speed, len / s.durationMs);
    }
    List<int[]> points = new ArrayList<>();
    points.add(new int[] {plan.get(0).fromX, plan.get(0).fromY});
    double total = 0;
    for (Segment s : plan) {
      double len = Math.hypot(s.toX - s.fromX, s.toY - s.fromY);
      if (len > 0) {
        points.add(new int[] {s.toX, s.toY});
        total += len;
        continue;
      }
      double want = speed * s.durationMs;
      int step = (int) Math.max(2, Math.min(WIGGLE_MAX_PX, Math.ceil(want / WIGGLE_MAX_POINTS)));
      int n = (int) Math.min(WIGGLE_MAX_POINTS, Math.max(2, Math.round(want / step)));
      if (n % 2 == 1) n++;
      int side = s.toX + step <= MAX_X ? step : -step;
      for (int i = 1; i <= n; i++) points.add(new int[] {i % 2 == 1 ? s.toX + side : s.toX, s.toY});
      total += (double) n * step;
    }
    long ms = Math.max(1, Math.round(total / speed));
    return new Trace(Collections.unmodifiableList(points), Math.min(MAX_GESTURE_MS, ms));
  }

  static final int MAX_X = 100_000;
  static final long MAX_GESTURE_MS = 15_000;

  private static long clamp(int requested, int fallback, int min) {
    if (requested <= 0) return fallback;
    return Math.max(min, Math.min(MAX_MS, requested));
  }

  /**
   * 키보드의 엔터(↵) 키 이름인가. 네이버 블로그 편집기(웹뷰)는 IME_ENTER 명령으로는 주소를 링크로 바꾸지 않고, 키보드의 ↵ 키를 눌러야
   * 파란 링크·카드가 생긴다(원장 2026-12-19 블로그 시리즈 1 vs 2-①).
   */
  static boolean enterKey(String label) {
    if (label == null) return false;
    String l = label.strip().toLowerCase(java.util.Locale.ROOT);
    return l.equals("enter") || l.equals("return") || l.equals("↵") || l.equals("엔터") || l.equals("줄 바꿈")
        || l.equals("줄바꿈") || l.equals("새 줄") || l.startsWith("enter ") || l.startsWith("엔터 ");
  }

  /**
   * 찾은 엔터 키 칸이 진짜 키 하나인가: 키보드 오른쪽(가로 60% 넘어)에 있고 키보드의 35% 폭·40% 높이보다 작아야 한다. 삼성 키보드에서 큰 칸
   * (키보드 전체)의 가운데를 눌러 엔터 대신 숫자 5가 들어갔다(원장 2026-12-19 11-⑦·2-①). 좌표는 {왼, 위, 오른, 아래}.
   */
  static boolean enterKeyBox(int[] key, int[] keyboard) {
    if (key == null || keyboard == null || key.length < 4 || keyboard.length < 4) return false;
    int kw = keyboard[2] - keyboard[0], kh = keyboard[3] - keyboard[1];
    int w = key[2] - key[0], h = key[3] - key[1];
    if (kw <= 0 || kh <= 0 || w <= 0 || h <= 0) return false;
    int cx = (key[0] + key[2]) / 2, cy = (key[1] + key[3]) / 2;
    boolean inside = cx >= keyboard[0] && cx <= keyboard[2] && cy >= keyboard[1] && cy <= keyboard[3];
    return inside && w <= kw * 35 / 100 && h <= kh * 40 / 100 && cx >= keyboard[0] + kw * 60 / 100;
  }

  /** 엔터 전후 글을 견줘 새로 들어간 글자(빈칸·줄바꿈 뺌). 없으면 "". 앞뒤 같은 부분을 빼고 남은 가운데만 본다. */
  static String addedText(String before, String after) {
    String b = before == null ? "" : before, a = after == null ? "" : after;
    if (a.length() <= b.length()) return "";
    int p = 0;
    while (p < b.length() && b.charAt(p) == a.charAt(p)) p++;
    int sa = a.length(), sb = b.length();
    while (sb > p && sa > p && b.charAt(sb - 1) == a.charAt(sa - 1)) { sa--; sb--; }
    return a.substring(p, sa).replaceAll("\\s", "");
  }

  /**
   * 엔터 뒤 끼어든 글자(「5」)만 골라 지울 자리 [시작, 끝). 줄 바꿈은 남긴다. 끼어든 글자 사이에 빈칸·줄 바꿈이 섞였거나
   * 끼어든 글자가 없으면 null(키보드로 지우지 않고 사람에게 알린다, 블로그 2-③ 2026-12-19).
   */
  static int[] strayRange(String before, String after) {
    String b = before == null ? "" : before, a = after == null ? "" : after;
    if (a.length() <= b.length()) return null;
    int p = 0;
    while (p < b.length() && b.charAt(p) == a.charAt(p)) p++;
    int sa = a.length(), sb = b.length();
    while (sb > p && sa > p && b.charAt(sb - 1) == a.charAt(sa - 1)) { sa--; sb--; }
    if (sb != p) return null; // 원래 글자가 바뀌었으면(순수 삽입이 아님) 지우지 않는다(GPT 검토 2026-12-19)
    int start = p, end = sa;
    while (start < end && Character.isWhitespace(a.charAt(start))) start++;
    while (end > start && Character.isWhitespace(a.charAt(end - 1))) end--;
    if (start >= end) return null;
    for (int i = start; i < end; i++) if (Character.isWhitespace(a.charAt(i))) return null;
    return new int[] {start, end};
  }
}
