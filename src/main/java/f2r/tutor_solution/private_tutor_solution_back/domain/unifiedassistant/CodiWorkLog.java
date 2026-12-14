package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * 「했던 일 기록」과 「할 줄 아는 것」(원장 지시 2026-12-14 「코디가 일을 하면 자동으로 했던 일 기록에 남겨 다음 코디 모델이 읽고 실행하게」).
 *
 * <p>새 저장소를 두지 않는다. 했던 일 기록은 이미 저장된 대화 턴(codi_agent_turns의 질문·tool_steps·승인 카드·결정 기록 줄)에서 읽을 때 만들고,
 * 할 줄 아는 것은 성공한 길을 서버 고정 문구로 적은 OWNER 기억 카드(대상 「할 줄 아는 것 · …」)로 남긴다. 기억 카드는 코디 기억 설정에서
 * 사용자가 보고 지울 수 있고, 매 턴 기억 자료로 모델에 간다(최근 {@link #KNOW_HOW_LIMIT}개). 학생 이름·연락처·성적·계좌는 문구에 넣지 않는다.
 */
final class CodiWorkLog {
  private CodiWorkLog() {}

  /** 할 줄 아는 것 기억 카드의 대상 머리말. */
  static final String KNOW_HOW = "할 줄 아는 것 · ";
  /** 매 턴 기억 자료에 넣는 할 줄 아는 것 줄 수(최근에 쓴 것부터). */
  static final int KNOW_HOW_LIMIT = 10;
  /** 매 턴 넣는 했던 일 기록 줄 수(최근 것부터). */
  static final int RECENT = 8;
  static final int REQUEST_CHARS = 40;
  static final int RESULT_CHARS = 80;

  static final String HEADER = "\n[했던 일 기록] 앞서 요약으로 접힌 대화에서 코디가 실제로 한 일(서버 기록, 최근 것부터)."
      + " 같은 일은 같은 길로 다시 할 수 있고, 「끝나지 않음」은 이어서 할 일이다. 그때의 결과이므로 지금 상태는 도구로 다시 확인한다.\n";

  private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(KstTime.ZONE);

  /** 성공한 길 하나: 기억 카드 대상(머리말 포함)과 내용. */
  record Skill(String subject, String note) {}

  /**
   * 했던 일 한 줄의 재료. request: 사용자 요청(가린 글), steps: 그 턴의 도구 단계(서버 고정 이름·상태), pendingCards: 아직 누르지 않은 승인 카드 수,
   * phoneCard: 휴대폰 카드를 만들었는가, result: 승인·취소 결정이나 휴대폰 작업 결과 같은 서버 기록 한 줄(없으면 null).
   */
  record Entry(Instant at, String request, List<CodiToolActivity.Step> steps, int pendingCards, boolean phoneCard, String result) {
    Entry {
      steps = steps == null ? List.of() : List.copyOf(steps);
    }

    /** 실제로 한 일이 있는 턴인가(도구·카드·결과 중 하나). 잡담 턴은 기록에 넣지 않는다. */
    boolean work() {
      return !steps.isEmpty() || pendingCards > 0 || phoneCard || (result != null && !result.isBlank());
    }

    /** 끝나지 않은 일: 끝나지 않은 단계나 누르지 않은 카드가 남았다. */
    boolean unfinished() {
      return pendingCards > 0 || steps.stream().anyMatch(s -> "running".equals(s.status()));
    }
  }

  /** 한 줄: 「시각 「요청」 → 단계(상태) → … · 결과 · 끝나지 않음」. */
  static String line(Entry e) {
    var out = new StringBuilder("- ").append(e.at() == null ? "" : WHEN.format(e.at()));
    String request = clip(e.request(), REQUEST_CHARS);
    if (!request.isEmpty()) out.append(" 「").append(request).append("」");
    for (var step : e.steps()) out.append(" → ").append(step.label()).append('(').append(status(step.status())).append(')');
    if (e.phoneCard()) out.append(" → 휴대폰 카드 준비");
    String result = clip(e.result(), RESULT_CHARS);
    if (!result.isEmpty()) out.append(" · ").append(result);
    if (e.pendingCards() > 0) out.append(" · 승인 카드 ").append(e.pendingCards()).append("건 누르지 않음");
    if (e.unfinished()) out.append(" · 끝나지 않음");
    return out.toString();
  }

  /** 기록 묶음: 일한 턴만, 최근 {@link #RECENT}개를 최근 것부터. 없으면 빈 글. entries는 오래된 것부터 온다. */
  static String block(List<Entry> entries) {
    var lines = new ArrayList<String>();
    for (int i = entries.size() - 1; i >= 0 && lines.size() < RECENT; i--)
      if (entries.get(i).work()) lines.add(line(entries.get(i)));
    return lines.isEmpty() ? "" : HEADER + String.join("\n", lines) + "\n";
  }

  private static String status(String status) {
    return switch (status == null ? "" : status) {
      case "done" -> "완료";
      case "failed" -> "실패";
      case "running" -> "끝나지 않음";
      default -> status;
    };
  }

  static String clip(String text, int max) {
    if (text == null) return "";
    String one = text.strip().replaceAll("\\s+", " ");
    return one.length() <= max ? one : one.substring(0, max) + "…";
  }

  /** 승인 카드 결정 기록 줄(CodiTurnRecord.decision)에서 「〕」 뒤 사실만. */
  static String decisionFact(String recorded) {
    if (recorded == null || recorded.isBlank()) return null;
    String line = recorded.strip();
    int end = line.indexOf('〕');
    return end < 0 ? line : line.substring(end + 1).strip();
  }

  // ---- 할 줄 아는 것 ----

  private static final String RECORDED = "초안을 만들고 사용자가 승인 카드를 누르면 F2R에 기록됨";

  /**
   * 승인 카드가 성공했을 때 남길 길(없으면 null). tool: 카드가 실행한 도구, receipt: 실행 결과. F2R 기록 카드는 결과의 종류(kind)로 나눈다.
   * 문구는 서버 고정이며 카드 내용(사람 이름·금액)은 넣지 않는다.
   */
  static Skill approved(String tool, JsonNode receipt) {
    if (tool == null || receipt == null || failed(receipt)) return null;
    String status = receipt.path("status").asText("");
    return switch (tool) {
      case "f2r_confirm" -> "completed".equalsIgnoreCase(status) ? recorded(receipt.path("kind").asText("")) : null;
      case "assistant_room_post" -> skill("비서방 글 올리기", "비서방에 올릴 글을 승인 카드로 보여 주고 사용자가 누르면 올림");
      case CodiAgentMcp.ROOM_PHOTOS -> skill("비서방 사진 올리기", "대화에 보낸 사진을 승인 카드로 보여 주고 사용자가 누르면 비서방에 올림");
      case "assistant_task_assign" -> skill("다른 비서에게 일 맡기기", "비서방 작업판에 일을 올려 다른 비서에게 맡기고 결과를 받아 옴");
      case CodiAgentMcp.ASK_START -> skill("비서들에게 묻기", "같은 질문을 여러 비서에게 보내 답을 모아 비교함");
      case "save_parent_notice_draft" -> skill("학부모 안내문", "안내문 초안을 저장하고 사용자가 카톡 공유 화면에서 직접 보내게 함");
      case "f2r_pc_task_request" -> skill("학원 PC에 작업 맡기기", "학원 PC 작업자에게 제작 작업을 맡기고 진행을 확인함");
      case "f2r_lecture_request" -> skill("인강 제작 맡기기", "인강 제작 요청을 맡기고 진행을 확인함");
      case CodiAgentMcp.PHONE_APPROVE -> "DONE".equals(status) ? phone(null) : null;
      default -> null;
    };
  }

  private static boolean failed(JsonNode receipt) {
    String status = receipt.path("status").asText("").toUpperCase(Locale.ROOT);
    return receipt.hasNonNull("error") || status.equals("FAILED") || status.equals("CANCELLED") || status.equals("IDLE");
  }

  /** F2R 기록 종류(kind)별 이름. 모르는 종류는 남기지 않는다. */
  static Skill recorded(String kind) {
    String k = kind == null ? "" : kind.toUpperCase(Locale.ROOT);
    String name;
    if (k.equals("ATTENDANCE")) name = "출결 기록";
    else if (k.startsWith("TUITION")) name = "수강료 청구·납부 기록";
    else if (k.startsWith("STUDENT_INVITE")) name = "학생 앱 초대";
    else if (k.startsWith("STUDENT")) name = "학생 등록·수정";
    else if (k.startsWith("CLASS")) name = "반 만들기·배정";
    else if (k.startsWith("LEDGER")) name = "장부 정리";
    else if (k.equals("GRADING_RECORD")) name = "채점 기록";
    else if (k.equals("LESSON_RECORD")) name = "수업 기록";
    else if (k.equals("EXAM_ASSIGNMENT")) name = "시험 배정";
    else if (k.startsWith("HIT_REPORT")) name = "적중 리포트";
    else return null;
    return skill(name, RECORDED);
  }

  private static final Pattern APP = Pattern.compile("^앱 「([^」]{1,30})」");

  /**
   * 휴대폰 작업이 끝났을 때 남길 길. screen: 작업이 마지막으로 본 화면(「앱 「내 파일」(패키지), 화면 위쪽 글 …」). 앱 이름만 쓰고 화면 글은 버린다.
   * 앱을 모르면 일반 「휴대폰 조작」.
   */
  static Skill phone(String screen) {
    var m = APP.matcher(screen == null ? "" : screen.strip());
    if (m.find()) {
      String app = m.group(1).strip();
      if (!app.isEmpty() && !app.contains("코디"))
        return skill("휴대폰 「" + app + "」 앱", "휴대폰 도우미로 이 앱을 열고 화면을 보고 눌러 일을 끝낼 수 있음");
    }
    return skill("휴대폰 조작", "휴대폰 도우미로 앱을 열고 화면을 보고 눌러 일을 끝낼 수 있음(파일 찾기·설정 등)");
  }

  private static Skill skill(String name, String how) {
    return new Skill(KNOW_HOW + name, how);
  }

  /** 기억 카드 대상이 할 줄 아는 것인가. */
  static boolean knowHow(String subject) {
    return subject != null && subject.startsWith(KNOW_HOW);
  }
}
