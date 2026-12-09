package kr.co.feel2real.codi;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 비서실장 시연의 고정 시나리오(#1555 PhoneScenario 와 같은 방식).
 *
 * <p>원장이 「다른 비서에게 이번 주 설명회 일정 찾아 달라고 해 줘」라고 말하면, 위임 카드 승인 뒤 코디가 휴대폰에 이미 설치된 외부 AI 비서
 * 앱 두 개에 같은 지시문을 넣고 답을 읽어 와 비교한다. 지시문은 공개 정보 검색만 담는 고정 문장이고 모델 출력으로 바꿀 수 없다. 외부 앱의
 * 이름과 패키지는 공개 저장소에 두지 않고 빌드 설정(-PcodiAssistantAPkg 등)으로만 받는다.
 */
final class ChiefOfStaff {
  static final String INSTRUCTION =
      "[코디 위임] 이번 주에 열리는 공개 입시·교육 설명회 일정을 찾아서 날짜, 시간, 장소, 주최를 목록으로 알려 줘. 공개된 정보만 찾아 줘.";
  static final String[] SOURCES = {"비서 A", "비서 B"};
  static final int ANSWER_LIMIT = 4000;

  private static final Pattern REQUEST =
      Pattern.compile("(다른\\s*비서|비서들?에게|비서한테).*(설명회)|(설명회).*(다른\\s*비서|비서들?에게|비서한테)");

  /** 학생·학부모·장부·출결 정보는 어떤 외부 비서에도 넘기지 않는다. */
  private static final Pattern PRIVATE =
      Pattern.compile(
          "학생|원생|학부모|어머니|아버지|보호자|장부|매출|수납|원비|수강료|입금|출결|출석|결석|지각|등원|하원|성적|점수|등수|상담 기록|주민|계좌");

  private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
  private static final Pattern BUSY =
      Pattern.compile(
          "생각\\s*중|검색\\s*중|찾는\\s*중|작성\\s*중|답변\\s*중|생성\\s*중|분석\\s*중|응답\\s*중|중지|멈추기|그만하기|thinking|searching|generating|stop",
          Pattern.CASE_INSENSITIVE);

  private ChiefOfStaff() {}

  static boolean matches(String goal) {
    return goal != null && REQUEST.matcher(goal).find();
  }

  /** 지시문 검사: 사적 업무 자료·전화번호·주민번호·메일 주소가 있으면 보내지 않는다. */
  static boolean safe(String instruction) {
    if (instruction == null || instruction.isBlank() || instruction.length() > 500) return false;
    if (PRIVATE.matcher(instruction).find()) return false;
    if (EMAIL.matcher(instruction).find()) return false;
    return instruction.equals(PhoneGuard.redact(instruction));
  }

  /** 승인 대상: 그 지시문 + 그 비서 앱 하나. 지시문이나 앱이 다르면 다른 대상이다. */
  static String approvalKey(String instruction, String pkg) {
    return pkg + "\u0000" + instruction;
  }

  /** 위임 카드: 어느 비서에게 어떤 지시문을 보내는지 전부 보여 준다. */
  static String card(String labelA, String labelB) {
    return "다른 비서에게 맡깁니다.\n\n보낼 곳: "
        + labelA
        + ", "
        + labelB
        + "\n보낼 지시문(그대로 보냄):\n「"
        + INSTRUCTION
        + "」\n\n공개 정보 검색만 맡깁니다. 학생·학부모·장부·출결 정보는 보내지 않습니다. 로그인·결제는 코디가 하지 않습니다.";
  }

  /** 외부 비서의 작업 중 표시(진행 문구·중지 버튼)가 보이는가. */
  static boolean busy(List<String> labels) {
    for (String label : labels) {
      String t = label.trim();
      if (!t.isEmpty() && t.length() <= 40 && BUSY.matcher(t).find()) return true;
    }
    return false;
  }

  /**
   * 화면 글을 읽는 순서대로 받아, 원장이 보낸 지시문 말풍선 뒤의 글만 답으로 모은다. 지시문이 화면에 없으면 답을 만들지 않는다(다른 대화를 읽지
   * 않기 위해). 전화번호·메일 주소는 가린다.
   */
  static String answerAfter(List<String> texts) {
    int mark = -1;
    for (int i = 0; i < texts.size(); i++)
      if (texts.get(i).contains(INSTRUCTION.substring(0, 30))) mark = i;
    if (mark < 0) return "";
    StringBuilder out = new StringBuilder();
    for (int i = mark + 1; i < texts.size(); i++) {
      String t = texts.get(i).trim();
      if (t.length() < 2 || busy(List.of(t)) || SendApproval.sendButton(t, "")) continue;
      if (out.length() > 0) out.append('\n');
      out.append(t);
      if (out.length() >= ANSWER_LIMIT) break;
    }
    return clean(out.toString());
  }

  static String clean(String text) {
    String redacted = PhoneGuard.redact(EMAIL.matcher(text).replaceAll("가림"));
    return redacted.length() > ANSWER_LIMIT ? redacted.substring(0, ANSWER_LIMIT) : redacted;
  }

  /** 서버·Claude 에는 앱 이름 대신 「비서 A/B」만 보낸다. 보고를 화면에 띄울 때만 기기 안에서 이름으로 바꾼다. */
  static String localize(String report, String labelA, String labelB) {
    return report.replace(SOURCES[0], labelA).replace(SOURCES[1], labelB);
  }

  static String label(String configured, int index) {
    String l = configured == null ? "" : configured.trim();
    return l.isEmpty() ? "외부 AI 비서 " + (char) ('A' + index) : l;
  }

  private static final Pattern SEND_CONTROL =
      Pattern.compile("(메시지\\s*)?(보내기|전송)|send(\\s+message)?", Pattern.CASE_INSENSITIVE);

  /** 외부 비서 앱의 보내기 버튼. 결제·주문·신청·삭제 성격이면 제외(SendApproval 규칙을 그대로 따른다). */
  static boolean sendControl(String label, String id) {
    if (SendApproval.sendButton(label, id)) return true;
    return !SendApproval.excluded(label + " " + id) && SEND_CONTROL.matcher(label.trim()).matches();
  }

  static boolean configured(String pkgA, String pkgB) {
    return pkgA != null
        && pkgB != null
        && !pkgA.isEmpty()
        && !pkgB.isEmpty()
        && !pkgA.toLowerCase(Locale.ROOT).equals(pkgB.toLowerCase(Locale.ROOT));
  }
}
