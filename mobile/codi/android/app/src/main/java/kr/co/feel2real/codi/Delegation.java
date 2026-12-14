package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 외부 비서 앱 차례대로: 열기 → 지시 입력 → 보내기 → 작업 중 감지 → 완료 감지 → 답 읽기. 모델을 부르지 않는 기기 안 상태 기계다.
 *
 * <p>보내기는 위임 카드에서 승인한 「그 지시문 · 그 앱」 한 번에만 허용한다. 입력칸 문장이 지시문과 다르면 보내지 않는다.
 */
final class Delegation {
  enum Act {
    WAIT,
    TYPE,
    SEND,
    OPEN_NEXT,
    COMPARE,
    HANDOFF
  }

  record Step(Act act, String message) {}

  /** 한 번 관찰한 화면에서 필요한 것만 추린 값(접근성 트리에서 기기 안에서 만든다). */
  record View(
      String pkg,
      boolean protectedScreen,
      boolean editorFound,
      String editorText,
      boolean sendEnabled,
      boolean busy,
      String answer) {}

  /**
   * Fold6 실측표 한 줄: 앱을 연 때부터 각 단계에 닿은 시각(ms). 닿지 못한 단계는 -1. 숫자만 남기고 화면 글은 담지 않는다.
   */
  record Measure(long editor, long typed, long sent, long busy, long done, int answerChars) {
    static final Measure NONE = new Measure(-1, -1, -1, -1, -1, 0);

    /** 실측표 열 순서: 입력칸 찾음 · 지시문 입력 · 보내기 · 작업 중 감지 · 완료 감지 · 답 글자 수. */
    String line() {
      return mark("입력칸", editor)
          + " · "
          + mark("입력", typed)
          + " · "
          + mark("보내기", sent)
          + " · "
          + mark("작업 중", busy)
          + " · "
          + mark("완료", done)
          + " · 답 "
          + answerChars
          + "자";
    }

    private static String mark(String name, long at) {
      return at < 0 ? name + " ✗" : name + " ✓ " + String.format(java.util.Locale.ROOT, "%.1f초", at / 1000.0);
    }
  }

  record Result(String source, String pkg, String answer, boolean ok, long millis, Measure measure) {}

  static final long OPEN_TIMEOUT = 12000, TYPE_TIMEOUT = 4000, ANSWER_TIMEOUT = 150000;
  static final long STABLE = 4000;

  private enum Phase {
    OPENING,
    TYPED,
    SENT
  }

  private final List<String> pkgs;
  /** 위임 카드에서 승인한 지시문(「[코디 위임]」 포함). 실행 중 바뀌지 않는다. */
  final String instruction;
  private final Set<String> approved = new HashSet<>();
  private final List<Result> results = new ArrayList<>();
  private int index;
  private Phase phase = Phase.OPENING;
  private long phaseAt, appStartedAt, changedAt;
  private String lastAnswer = "";
  private long editorAt, typedAt, sentAt, busyAt;
  int steps;

  /** 위임 카드 승인으로만 만든다. 승인은 앱마다 그 지시문 1회. */
  Delegation(List<String> pkgs, String instruction, long now) {
    this.pkgs = List.copyOf(pkgs);
    this.instruction = instruction;
    for (String pkg : pkgs) approved.add(ChiefOfStaff.approvalKey(instruction, pkg));
    phaseAt = appStartedAt = now;
    resetMeasure();
  }

  private void resetMeasure() {
    editorAt = typedAt = sentAt = busyAt = -1;
  }

  private Measure measure(long now, boolean done, String answer) {
    return new Measure(
        editorAt, typedAt, sentAt, busyAt, done ? now - appStartedAt : -1, done ? answer.length() : 0);
  }

  String currentPkg() {
    return index < pkgs.size() ? pkgs.get(index) : null;
  }

  List<Result> results() {
    return List.copyOf(results);
  }

  Step next(View v, long now) {
    steps++;
    if (index >= pkgs.size()) return new Step(Act.COMPARE, "");
    String pkg = pkgs.get(index);
    if (v != null && v.protectedScreen() && pkg.equals(v.pkg()))
      return new Step(Act.HANDOFF, "로그인·인증 화면입니다. 원장님이 직접 진행해 주세요.");
    boolean here = v != null && pkg.equals(v.pkg());
    switch (phase) {
      case OPENING:
        if (here && v.editorFound()) {
          editorAt = now - appStartedAt;
          phase = Phase.TYPED;
          phaseAt = now;
          return new Step(Act.TYPE, instruction);
        }
        if (now - phaseAt > OPEN_TIMEOUT) return fail(now, "앱에서 입력칸을 찾지 못했어요.");
        return new Step(Act.WAIT, "");
      case TYPED:
        if (!here) return now - phaseAt > TYPE_TIMEOUT ? fail(now, "앱 화면이 바뀌었어요.") : hold();
        if (!instruction.equals(v.editorText()))
          return now - phaseAt > TYPE_TIMEOUT ? fail(now, "지시문을 넣지 못했어요.") : hold();
        if (typedAt < 0) typedAt = now - appStartedAt;
        if (!v.sendEnabled()) return now - phaseAt > TYPE_TIMEOUT ? fail(now, "보내기 버튼이 없어요.") : hold();
        if (!ChiefOfStaff.safe(v.editorText())
            || !approved.remove(ChiefOfStaff.approvalKey(v.editorText(), pkg)))
          return fail(now, "승인한 지시문과 달라 보내지 않았어요.");
        phase = Phase.SENT;
        sentAt = now - appStartedAt;
        phaseAt = changedAt = now;
        lastAnswer = "";
        return new Step(Act.SEND, "");
      case SENT:
      default:
        String answer = here ? v.answer() : lastAnswer;
        if (!answer.equals(lastAnswer)) {
          lastAnswer = answer;
          changedAt = now;
        }
        if (here && v.busy() && busyAt < 0) busyAt = now - appStartedAt;
        boolean working = !here || v.busy() || answer.isEmpty();
        if (!working && now - changedAt >= STABLE) {
          results.add(
              new Result(
                  ChiefOfStaff.SOURCES[index],
                  pkg,
                  answer,
                  true,
                  now - appStartedAt,
                  measure(now, true, answer)));
          return advance(now);
        }
        if (now - phaseAt > ANSWER_TIMEOUT) return fail(now, "답을 기다리다 시간이 지났어요.");
        return hold();
    }
  }

  private Step hold() {
    return new Step(Act.WAIT, "");
  }

  private Step fail(long now, String why) {
    results.add(
        new Result(
            ChiefOfStaff.SOURCES[index],
            pkgs.get(index),
            why,
            false,
            now - appStartedAt,
            measure(now, false, "")));
    return advance(now);
  }

  private Step advance(long now) {
    index++;
    phase = Phase.OPENING;
    phaseAt = appStartedAt = now;
    lastAnswer = "";
    resetMeasure();
    return index < pkgs.size() ? new Step(Act.OPEN_NEXT, pkgs.get(index)) : new Step(Act.COMPARE, "");
  }
}
