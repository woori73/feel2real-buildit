package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * 휴대폰 자체 비서에게 사용법 묻기({@code phone_ask_device_assistant})의 판단 부품: 어느 비서를 열지, 기억의 기기·기능 열쇠,
 * 키보드(글 입력) 단추, 화면 글에서 답 줄만 고르기, 번호 단계 나누기. 휴대폰을 움직이는 순서는 {@link PhoneTaskLoop}가 한다.
 */
final class PhoneHowTo {
  private PhoneHowTo() {}

  /** 여는 순서: 제조사 비서 → OS 회사 비서 앱 → 검색 앱(목록은 {@link PhoneAiChannels#DEVICE_ASSISTANTS}와 같은 패키지). */
  static final List<String> ASSISTANT_ORDER = List.of("com.samsung.android.bixby.agent", "com.google.android.apps.bard",
      "com.google.android.googlequicksearchbox");

  /** 설치된 앱 목록에서 열 비서 패키지(없으면 null). */
  static String assistant(Collection<JsonNode> apps) {
    var installed = new LinkedHashSet<String>();
    for (var app : apps) installed.add(app.path("packageName").asText(""));
    for (String pkg : ASSISTANT_ORDER) if (installed.contains(pkg) && PhoneAiChannels.DEVICE_ASSISTANTS.containsKey(pkg)) return pkg;
    return null;
  }

  /** 결과에 적는 출처 낱말. */
  static String source(String pkg) {
    if (pkg == null) return "unknown";
    return switch (pkg) {
      case "com.samsung.android.bixby.agent" -> "bixby";
      case "com.google.android.apps.bard" -> "gemini";
      case "com.google.android.googlequicksearchbox" -> "google";
      default -> "assistant";
    };
  }

  /** 사람에게 보이는 비서 이름. */
  static String sourceName(String source) {
    return switch (source == null ? "" : source) {
      case "bixby" -> "빅스비";
      case "gemini" -> "제미나이";
      case "google" -> "구글 앱";
      default -> "휴대폰 비서";
    };
  }

  /**
   * 기억의 기기 열쇠: 도우미가 state에 기기 모델을 주면 그 값(예: SM-F956N), 아니면 비서 계열(samsung·google·android).
   * 지금 도우미(0.8.x)는 모델을 주지 않을 수 있어 계열로 묶인다(같은 사용자의 같은 계열 휴대폰은 같은 기억을 쓴다).
   */
  static String deviceKey(JsonNode state, String assistantPkg) {
    for (var path : List.of(List.of("device_context", "model"), List.of("device_context", "device_model"),
        List.of("device_context", "deviceModel"), List.of("phone_state", "model"), List.of("phone_state", "deviceModel"),
        List.of("device_info", "model"))) {
      JsonNode node = state;
      for (String key : path) node = node == null ? null : node.path(key);
      String value = node == null ? "" : node.asText("").strip();
      if (!value.isEmpty() && value.length() <= 60 && value.matches("[\\p{L}\\p{N} ._()+-]+")) return "model:" + value;
    }
    String family = assistantPkg == null ? "android" : assistantPkg.startsWith("com.samsung") ? "samsung" : "google";
    return "family:" + family;
  }

  /** 질문에서 빼고 보는 말(기능 이름만 남긴다). 긴 말부터. */
  private static final Pattern FILLER = Pattern.compile(
      "이휴대폰에서|이폰에서|휴대폰에서|핸드폰에서|폰에서|갤럭시에서|하는방법|방법을|방법|알려주세요|알려줘요|알려줘|알려줄래|어떻게해|어떻게|"
          + "하나요|해줘|해요|좀|요$");

  /**
   * 기억의 기능 열쇠: 모델이 준 짧은 기능 이름(없으면 질문)을 소문자·글자와 숫자만·군말 빼기로 맞춘다. 최대 100자.
   * 「화면 녹화 시작」과 「화면녹화 시작하는 방법 알려 줘」가 같은 열쇠가 되게 한다.
   */
  static String featureKey(String feature, String question) {
    String raw = feature != null && !feature.isBlank() ? feature : question == null ? "" : question;
    String compact = raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    String key = FILLER.matcher(compact).replaceAll("");
    if (key.isEmpty()) key = compact;
    return key.length() > 100 ? key.substring(0, 100) : key;
  }

  private static final Pattern KEYBOARD = Pattern.compile(
      "(?i)키보드|글자\\s*입력|텍스트\\s*입력|입력\\s*모드|문자로\\s*입력|keyboard|type\\s*(a\\s*)?(message|request|instead)|text[_ ]?input|ic_keyboard");

  /** 말하기 화면에서 글 입력으로 바꾸는 단추(키보드 그림 단추 등). */
  static boolean keyboardButton(PhoneScreen.Node node) {
    if (!node.clickable() || node.editable()) return false;
    return KEYBOARD.matcher(node.label() + " " + node.hint() + " " + node.resourceId().replace('_', ' ') + " "
        + node.resourceId()).find();
  }

  private static final Pattern LOADING = Pattern.compile(
      "(?i)^(\\.{2,}|…+|잠시만.*|생각\\s*중.*|찾고\\s*있.*|답변을?\\s*준비.*|loading.*|thinking.*)$");

  /**
   * 답 줄: 화면 글(위→아래)에서 마지막으로 보이는 내 질문 다음 줄들. 질문 줄이 안 보이면(넘겨서 사라짐) 전체 줄.
   * 보내기 전 화면에 있던 줄(단추·안내, chrome)과 입력칸 줄, 「잠시만요」 같은 기다림 줄은 뺀다.
   */
  static List<String> answerLines(List<String> lines, String question, Set<String> chrome) {
    String want = compact(question);
    int start = 0;
    if (!want.isEmpty()) {
      String head = want.substring(0, Math.min(20, want.length()));
      for (int i = 0; i < lines.size(); i++) if (!lines.get(i).startsWith("[입력칸]") && compact(lines.get(i)).contains(head)) start = i + 1;
    }
    var out = new ArrayList<String>();
    for (int i = start; i < lines.size(); i++) {
      String line = lines.get(i).strip();
      if (line.isEmpty() || line.startsWith("[입력칸]") || chrome.contains(line) || LOADING.matcher(line).matches()) continue;
      out.add(line);
    }
    return out;
  }

  private static String compact(String text) {
    return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
  }

  private static final Pattern NUMBERED = Pattern.compile("^\\s*(?:(\\d{1,2})\\s*[.)]|([①-⑳])|(첫째|둘째|셋째|넷째|다섯째|여섯째)[,.]?|[-•·*]\\s*\\d{1,2}[.)])\\s*(.+)$");
  private static final Pattern INLINE = Pattern.compile("(?:^|\\s)(\\d{1,2})[.)]\\s+");
  private static final Pattern ARROW = Pattern.compile("\\s*(?:→|->|⇒|>)\\s*");
  static final int MAX_STEPS = 12;
  static final int STEP_LIMIT = 200;

  /**
   * 답 글의 단계: 번호 줄(「1.」「1)」「①」「첫째」), 한 줄 안의 번호(「1. … 2. …」), 그것도 없으면 화살표(「빠른 설정창 → 화면 녹화」).
   * 단계가 없으면 빈 목록(답 글 그대로 쓴다).
   */
  static List<String> steps(String answer) {
    var out = new ArrayList<String>();
    if (answer == null || answer.isBlank()) return out;
    for (String line : answer.split("\n")) {
      String plain = line.replaceFirst("^\\[버튼\\]\\s*", "");
      Matcher numbered = NUMBERED.matcher(plain);
      if (countInline(plain) >= 2) {
        for (String part : INLINE.split(plain)) add(out, part);
      } else if (numbered.matches()) add(out, numbered.group(4));
    }
    if (out.size() >= 2) return out.subList(0, Math.min(out.size(), MAX_STEPS));
    out.clear();
    for (String line : answer.split("\n")) {
      String[] parts = ARROW.split(line);
      if (parts.length >= 2) {
        for (String part : parts) add(out, part);
        break;
      }
    }
    return out.size() >= 2 ? out.subList(0, Math.min(out.size(), MAX_STEPS)) : List.of();
  }

  private static int countInline(String line) {
    var m = INLINE.matcher(line);
    int count = 0;
    while (m.find()) count++;
    return count;
  }

  private static void add(List<String> out, String part) {
    String step = part == null ? "" : part.strip().replaceAll("\\s+", " ");
    if (step.isEmpty()) return;
    out.add(step.length() > STEP_LIMIT ? step.substring(0, STEP_LIMIT) : step);
  }

  /** 답이 화면 아래로 이어질 것 같은가: 마지막 줄이 번호 단계이거나 「:」「…」로 끝난다. 그때만 넘겨 더 읽는다. */
  static boolean continues(List<String> answer) {
    if (answer.isEmpty()) return false;
    String last = answer.getLast().strip();
    return NUMBERED.matcher(last).matches() || last.endsWith(":") || last.endsWith("…") || last.endsWith("...");
  }
}
