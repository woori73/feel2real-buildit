package kr.co.feel2real.codi;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 비서실장: 원장 휴대폰에 이미 설치된 외부 AI 비서 앱에 일을 맡기는 규칙.
 *
 * <p>언제 맡길지와 지시문은 서버 모델이 phone_action(DELEGATE)으로 정하고, 기기는 지시문 앞에 「[코디 위임]」을 붙여 위임 카드에 전부
 * 보인 뒤 원장 승인 1회에만 보낸다. 학생·학부모·장부·출결·연락처가 든 지시문은 기기에서 다시 막는다. 외부 앱의 이름과 패키지는 공개 저장소에
 * 두지 않고 빌드 설정(-PcodiAssistantAPkg 등)으로만 받는다.
 */
final class ChiefOfStaff {
  static final String[] SOURCES = {"비서 A", "비서 B"};
  static final int ANSWER_LIMIT = 4000;

  /** 넣지 말라는 말(NEGATED)에서 대상 자료로 보는 낱말. */
  private static final String DATA_WORD =
      "(?:실명|이름|명단|개인\\s*정보|정보|기록|연락처|연락|전화\\s*번호|번호|성적|점수|출결|출석|수납)";

  /**
   * 실제 학원·개인 자료가 들어 있으면 외부 비서에 넘기지 않는다. 「고등학생 대상 입시 설명회」처럼 낱말만 같은 공개 검색은 막지 않는다:
   * 학원 기록(출결·수납·장부 등), 우리 학원 학생·학부모 지칭, 「이름 + 학생」, 「…의 점수/성적」, 「85점」 같은 점수 수치만 막는다.
   */
  static final Pattern PRIVATE =
      Pattern.compile(
          "출결|출석부|결석|지각|등원|하원|수납|미납|원비|수강료|장부|매출|입금|계좌|상담\\s*기록|주민등록|성적표"
              + "|(우리|내|학원)\\s*(학생|원생|아이|학부모)|원생|학부모\\s*(연락|번호|전화|이름|명단)|학생\\s*(이름|명단|정보|기록|연락)"
              + "|[가-힣]{2,4}(?<![고며]|는데|지만|니까|해서|하면)\\s+(학생|군|양)(?![가-힣])|(의|이)\\s*(점수|성적|등수)|(학생|아이)\\s*(점수|성적|등수)|\\d{1,3}\\s*점(?![가-힣])");

  /**
   * 「학생 이름·연락처는 쓰지 마세요」처럼 넣지 말라는 말은 자료가 아니므로 PRIVATE를 보기 전에 지운다(서버 CodiPhoneAction.NEGATED와 같은
   * 기준, 2026-12-14). 대상이 「학생」이면 그 낱말은 남겨 「가명 학생 이름은 쓰지 마」 같은 실제 이름 표시는 그대로 막는다.
   */
  static final Pattern NEGATED =
      Pattern.compile(
          "(?:(?:우리|내|저희|학원)\\s*)*(학생|학부모|보호자|원생|아이)?\\s*" + DATA_WORD
              + "(?:\\s*(?:[·,/]|및|와|과|이나|나|랑|이랑)\\s*(?:학생|학부모|보호자)?\\s*" + DATA_WORD + ")*"
              + "[^.!?\\n\\d]{0,12}?"
              + "(?:(?:쓰지|넣지|적지|싣지|담지|포함하지|포함시키지|언급하지|밝히지|남기지|공개하지|노출하지|보내지|드러내지)\\s*(?:마|말|않)"
              + "|빼고|빼\\s*(?:주|줘)|제외|금지|없이|가려|가리고|가린|말고)");

  static String withoutNegatedMentions(String text) {
    var m = NEGATED.matcher(text);
    var out = new StringBuffer(); // minSdk 24: StringBuilder 판은 API 34부터
    while (m.find()) m.appendReplacement(out, "학생".equals(m.group(1)) ? " 학생 " : " ");
    m.appendTail(out);
    return out.toString();
  }

  private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
  private static final Pattern BUSY =
      Pattern.compile(
          "생각\\s*중|검색\\s*중|찾는\\s*중|작성\\s*중|답변\\s*중|생성\\s*중|분석\\s*중|응답\\s*중|중지|멈추기|그만하기|thinking|searching|generating|stop",
          Pattern.CASE_INSENSITIVE);

  private ChiefOfStaff() {}

  /** 지시문 검사: 사적 업무 자료·전화번호·주민번호·메일 주소가 있으면 보내지 않는다. */
  static boolean safe(String instruction) {
    if (instruction == null || instruction.isBlank() || instruction.length() > 500) return false;
    if (PRIVATE.matcher(withoutNegatedMentions(instruction)).find()) return false;
    if (EMAIL.matcher(instruction).find()) return false;
    return instruction.equals(PhoneGuard.redact(instruction));
  }

  /** 승인 대상: 그 지시문 + 그 비서 앱 하나. 지시문이나 앱이 다르면 다른 대상이다. */
  static String approvalKey(String instruction, String pkg) {
    return pkg + "\u0000" + instruction;
  }

  /** 위임 카드: 어느 비서에게 어떤 지시문을 보내는지 전부 보여 준다. */
  static String card(String labels, String instruction) {
    return "다른 비서에게 맡깁니다.\n\n보낼 곳: "
        + labels
        + "\n보낼 지시문(그대로 보냄):\n「"
        + instruction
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
  static String answerAfter(List<String> texts, String instruction) {
    String head = instruction.substring(0, Math.min(30, instruction.length()));
    int mark = -1;
    for (int i = 0; i < texts.size(); i++)
      if (texts.get(i).contains(head)) mark = i;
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
