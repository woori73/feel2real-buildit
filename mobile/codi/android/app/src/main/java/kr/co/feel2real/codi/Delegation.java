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

  record Result(String source, String pkg, String answer, boolean ok, long millis) {}

  static final long OPEN_TIMEOUT = 12000, TYPE_TIMEOUT = 4000, ANSWER_TIMEOUT = 150000;
  static final long STABLE = 4000;

  private enum Phase {
    OPENING,
    TYPED,
    SENT
  }

  private final List<String> pkgs;
  private final Set<String> approved = new HashSet<>();
  private final List<Result> results = new ArrayList<>();
  private int index;
  private Phase phase = Phase.OPENING;
  private long phaseAt, appStartedAt, changedAt;
  private String lastAnswer = "";
  int steps;

  /** 위임 카드 승인으로만 만든다. 승인은 앱마다 그 지시문 1회. */
  Delegation(List<String> pkgs, long now) {
    this.pkgs = List.copyOf(pkgs);
    for (String pkg : pkgs) approved.add(ChiefOfStaff.approvalKey(ChiefOfStaff.INSTRUCTION, pkg));
    phaseAt = appStartedAt = now;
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
          phase = Phase.TYPED;
          phaseAt = now;
          return new Step(Act.TYPE, ChiefOfStaff.INSTRUCTION);
        }
        if (now - phaseAt > OPEN_TIMEOUT) return fail(now, "앱에서 입력칸을 찾지 못했어요.");
        return new Step(Act.WAIT, "");
      case TYPED:
        if (!here) return now - phaseAt > TYPE_TIMEOUT ? fail(now, "앱 화면이 바뀌었어요.") : hold();
        if (!ChiefOfStaff.INSTRUCTION.equals(v.editorText()))
          return now - phaseAt > TYPE_TIMEOUT ? fail(now, "지시문을 넣지 못했어요.") : hold();
        if (!v.sendEnabled()) return now - phaseAt > TYPE_TIMEOUT ? fail(now, "보내기 버튼이 없어요.") : hold();
        if (!ChiefOfStaff.safe(v.editorText())
            || !approved.remove(ChiefOfStaff.approvalKey(v.editorText(), pkg)))
          return fail(now, "승인한 지시문과 달라 보내지 않았어요.");
        phase = Phase.SENT;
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
        boolean working = !here || v.busy() || answer.isEmpty();
        if (!working && now - changedAt >= STABLE) {
          results.add(
              new Result(ChiefOfStaff.SOURCES[index], pkg, answer, true, now - appStartedAt));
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
    results.add(new Result(ChiefOfStaff.SOURCES[index], pkgs.get(index), why, false, now - appStartedAt));
    return advance(now);
  }

  private Step advance(long now) {
    index++;
    phase = Phase.OPENING;
    phaseAt = appStartedAt = now;
    lastAnswer = "";
    return index < pkgs.size() ? new Step(Act.OPEN_NEXT, pkgs.get(index)) : new Step(Act.COMPARE, "");
  }
}
