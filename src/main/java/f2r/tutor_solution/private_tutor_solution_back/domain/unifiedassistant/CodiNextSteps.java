package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * 같은 모델 답의 끝에 붙은 「다음 지시 추천」 줄을 화면 글에서 떼어 입력창 위 버튼 목록으로 바꾼다(모델 추가 호출 없음).
 * 계좌를 대화로 묻는 문장은 설정 화면 링크로 바꾼다.
 */
final class CodiNextSteps {
  static final String ACCOUNT_SETUP_LINK = "[수납 계좌 설정](/codi/setup#billing-account)";
  static final String ACCOUNT_SETUP_LINE = "수납 계좌는 학원 설정 화면에서 직접 입력해 주세요.";
  static final int MAX = 3;

  /** 추천 버튼 기능이 어떻게 움직이는지(사실만). 시스템 머리말에 들어간다. */
  static final String INSTRUCTION = """
      답 맨 마지막 줄의 [[다음: 할 일1 | 할 일2 | 할 일3]](1~3개)은 글에서 지워지고 입력창 위 추천 버튼으로 보이며, 누르면 그 글이 그대로 보내집니다.
      """;

  record Split(String text, List<String> suggestions) {}

  private static final Pattern BLOCK = Pattern.compile("\\[\\[\\s*다음\\s*[:：]([^\\]\\n]*)\\]\\]");
  private static final Pattern MASKED = Pattern.compile("[○●•*＊]|\\[[^\\]]*\\]|\\d{6,}");
  private static final Pattern ACCOUNT_ASK = Pattern.compile(
      "(?:은행|계좌|예금주)[^.?!。\\n]{0,40}(?:알려|말씀해|입력해|보내|적어|불러)\\s*주");

  private CodiNextSteps() {}

  /** 답에서 추천 줄을 모두 지우고, 마지막 추천 줄의 항목만 안전한 것으로 골라 돌려준다. */
  static Split split(String reply, UnaryOperator<String> privacy) {
    if (reply == null || reply.isEmpty()) return new Split(reply == null ? "" : reply, List.of());
    var matcher = BLOCK.matcher(reply);
    String last = null;
    while (matcher.find()) last = matcher.group(1);
    if (last == null) return new Split(reply, List.of());
    String text = BLOCK.matcher(reply).replaceAll("").replaceAll("[ \\t]+(\\r?\\n)", "$1").strip();
    return new Split(text, clean(List.of(last.split("[|｜]")), privacy));
  }

  /** 버튼이 될 수 있는 항목만 남긴다: 이름·가린 이름·긴 숫자 없음, 결석·미납으로 시작하지 않음, 최대 3개. */
  static List<String> clean(List<String> items, UnaryOperator<String> privacy) {
    var kept = new LinkedHashSet<String>();
    for (String raw : items) {
      if (kept.size() == MAX) break;
      String item = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
      if (item.isEmpty() || item.length() > 40) continue;
      if (item.startsWith("결석") || item.startsWith("미납")) continue;
      if (MASKED.matcher(item).find()) continue;
      if (privacy != null && !item.equals(privacy.apply(item))) continue;
      kept.add(item);
    }
    return List.copyOf(kept);
  }

  /** 수납 계좌는 학원 업무 공간에만 있다. 개인 공간(회원 앱)의 「은행 이름을 알려 주세요」는 채권사를 묻는 말이므로 그대로 둔다(2026-12-27 실사용). */
  static String finished(String text, boolean academy, boolean accountMissing) {
    return academy ? withAccountSetup(text, accountMissing) : text == null ? "" : text;
  }

  /** 계좌를 대화로 묻는 줄은 설정 안내로 바꾸고, 계좌 설정이 필요하면 설정 링크를 한 번 붙인다. */
  static String withAccountSetup(String text, boolean accountMissing) {
    if (text == null) return "";
    var lines = new ArrayList<String>();
    boolean asked = false;
    for (String line : text.split("\n", -1)) {
      if (ACCOUNT_ASK.matcher(line).find()) {
        asked = true;
        if (!lines.contains(ACCOUNT_SETUP_LINE)) lines.add(ACCOUNT_SETUP_LINE);
      } else lines.add(line);
    }
    String out = String.join("\n", lines);
    if ((asked || accountMissing) && !out.contains("/codi/setup#billing-account"))
      out = out.isBlank() ? ACCOUNT_SETUP_LINK : out.stripTrailing() + "\n\n" + ACCOUNT_SETUP_LINK;
    return out;
  }
}
