package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 지난 턴 답 끝에 붙는 서버 기록 한 줄(모델에만 간다, 화면에는 안 보인다). 그 턴에 F2R·Wiki 도구를 실제로 불렀는지, 각 결과가 완료·실패였는지,
 * 승인 카드·휴대폰 카드를 만들었는지와 그 시각을 저장된 사실(tool_steps·decisions·phone_card)로 적는다.
 *
 * <p>2026-12-13 원장 실사용: 이전 대화가 모델이 쓴 글만으로 가서, 지난 턴의 「열었습니다」「다시 시도했지만」「2건」 같은 말이 사실처럼
 * 남고 오래된 오류(접근성 꺼짐)를 지금 일처럼 되풀이했다. 이 줄은 지시가 아니라 기록이다. 매 턴 같은 값이라 캐시 앞부분을 깨지 않는다.
 */
final class CodiTurnRecord {
  private CodiTurnRecord() {}

  static final String MARK = "〔서버 기록";
  private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(KstTime.ZONE);
  /** 모델이 기록 줄을 흉내 내 답에 쓴 것(저장 전에 뗀다. 기록은 서버만 쓴다). */
  private static final Pattern ECHO = Pattern.compile("\\n*" + Pattern.quote(MARK) + "[^〕]*〕[^\\n]*");

  /**
   * created: 그 턴 시각, tools: 그 턴의 도구 단계(서버 고정 이름·상태·요약), pendingApprovals: 아직 결정하지 않은 승인 카드 수,
   * phoneCard: 휴대폰 카드를 만들었는가.
   */
  static String of(Instant created, List<CodiToolActivity.Step> tools, int pendingApprovals, boolean phoneCard) {
    var line = new StringBuilder("\n\n").append(MARK).append(" · ").append(WHEN.format(created))
        .append(" 턴 — 그때의 결과이며 지금 상태는 다시 확인해야 함〕 F2R·Wiki 도구: ");
    if (tools == null || tools.isEmpty()) line.append("부르지 않음");
    else {
      for (int i = 0; i < tools.size(); i++) {
        var step = tools.get(i);
        if (i > 0) line.append(", ");
        line.append(step.label()).append('(').append(status(step.status()));
        if (step.summary() != null && !step.summary().isBlank()) line.append(": ").append(step.summary());
        line.append(')');
      }
    }
    if (pendingApprovals > 0) line.append(" · 승인 카드 ").append(pendingApprovals).append("건 대기(사용자가 누르기 전에는 기록 안 됨)");
    if (phoneCard) line.append(" · 휴대폰 카드 준비(실행은 사용자가 카드에서 누름, 눌렀는지는 이 기록에 없음)");
    return line.toString();
  }

  private static String status(String status) {
    return switch (status == null ? "" : status) {
      case "done" -> "완료";
      case "failed" -> "실패";
      case "running" -> "끝나지 않음";
      default -> status;
    };
  }

  /**
   * 승인 카드를 누른 턴의 결정 기록(그 턴 글 끝에 저장하고 화면에서는 뗀다). 다음 턴의 모델이 「무엇을 승인·취소했고 결과가 무엇인지」를
   * 지어내지 않고 이 줄대로 말하게 한다(2026-12-13 원장 실사용: 「대기열 취소 승인했습니다」를 근거 없이 말함).
   * approved: 승인(true)·취소(false), title: 카드에 보인 내용, status: 승인 실행 결과의 상태 값(없으면 null), jobId: 관련 작업 id(없으면 null),
   * nextCards: 승인 뒤 새로 올라온 확인 카드 수.
   */
  static String decision(Instant at, boolean approved, String title, String status, String jobId, int nextCards) {
    String card = title == null || title.isBlank() ? "" : " 「" + title.strip().replaceAll("\\s*\\n\\s*", " / ") + "」";
    var line = new StringBuilder("\n\n").append(MARK).append(" · ").append(WHEN.format(at)).append(" 카드 결정〕 ");
    if (!approved) return line.append("사용자가 승인 카드").append(card).append("를 취소함 → 실행·기록하지 않음").toString();
    line.append("사용자가 승인 카드").append(card).append("를 승인함 → 서버가 실행함");
    if (status != null && !status.isBlank()) line.append(" · 결과 상태: ").append(status);
    if (jobId != null && !jobId.isBlank()) line.append(" · jobId: ").append(jobId);
    if (nextCards > 0) line.append(" · 새 확인 카드 ").append(nextCards).append("건 대기(사용자가 누르기 전에는 기록 안 됨)");
    return line.toString();
  }

  /** 승인했지만 서버 오류로 실행하지 못해 카드를 정리한 기록(다음 턴의 모델이 「아직 대기 중」이라 말하지 않게). */
  static String failed(Instant at, String title) {
    String card = title == null || title.isBlank() ? "" : " 「" + title.strip().replaceAll("\\s*\\n\\s*", " / ") + "」";
    return "\n\n" + MARK + " · " + WHEN.format(at) + " 카드 결정〕 사용자가 승인 카드" + card
        + "를 승인했지만 서버 오류로 실행하지 못함 → 실행·기록하지 않았고 카드는 정리함(대기 중인 카드 없음). 다시 하려면 도구를 다시 불러 새 카드를 만듦";
  }

  private static final Pattern RECORD = Pattern.compile("\\n*(" + Pattern.quote(MARK) + "[^〕]*〕[^\\n]*)");

  /** 저장된 글 속 서버 기록 줄(앞 빈 줄 포함). 없으면 빈 글. */
  static String recorded(String reply) {
    if (reply == null) return "";
    var out = new StringBuilder();
    var m = RECORD.matcher(reply);
    while (m.find()) out.append("\n\n").append(m.group(1));
    return out.toString();
  }

  /** 모델 답에 기록 줄을 흉내 낸 부분이 있으면 뗀다. */
  static String withoutEcho(String reply) {
    return reply == null ? null : ECHO.matcher(reply).replaceAll("");
  }
}
