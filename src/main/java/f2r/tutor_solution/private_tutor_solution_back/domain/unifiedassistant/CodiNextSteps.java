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

  /** 두 모델(Claude·ChatGPT)이 같이 쓰는 시스템 지시. 캐시되는 시스템 블록에 들어간다. */
  static final String INSTRUCTION = """
      답 끝에서 사용자에게 다음 할 일을 고르게 할 때(예: 「어느 것부터 할까요?」)는 맨 마지막 줄에 [[다음: 할 일1 | 할 일2 | 할 일3]]을 붙입니다.
      할 일은 1~3개이며 사용자가 그대로 보낼 짧은 지시문(25자 안팎)입니다. 긍정적이고 할 일 중심으로 쓰고, 「결석」「미납」으로 시작하지 않으며 학생·학부모 이름을 넣지 않습니다.
      이 줄은 화면 글에서 지워지고 입력창 위 추천 버튼으로만 보입니다. 고를 일이 없으면 붙이지 않습니다.
      비밀번호·계좌번호·카드번호는 대화에서 묻거나 받지 않습니다. 수납 계좌가 없거나 필요하면 은행·계좌·예금주를 묻지 말고
      [수납 계좌 설정](/codi/setup#billing-account) 링크를 주어 사용자가 설정 화면에서 직접 입력하게 합니다. 청구 안내에는 계좌를 적지 않고 청구 도구의 안내 링크를 씁니다.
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
