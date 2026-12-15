package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * 공용 앱 사용법(V1236 {@code phone_app_recipes})의 판단 부품: 성공한 휴대폰 작업에서 「길」(앱 열기·누른 단추·글 넣은 칸)만 뽑고,
 * 다음 작업(어느 사용자든)이 그 길을 화면 표지(resource-id·단추 글·칸 안내 글)로 확인하며 따라 할지 정한다.
 *
 * <p>담는 것: 앱 패키지·판, 단계 종류, 단계마다 화면 표지. 넣은 글 자리는 「질문 글」 자리 표시만 남긴다.
 * 담지 않는 것: 넣은 글·답·화면 글·이름·번호·사용자 id. 표지 글은 짧고(30자), 숫자 줄·연락처 꼴·학원 학생 이름·넣은 글 조각이
 * 없을 때만 남기고, 그 밖이면 resource-id만 쓴다. 화면에서 한 요소로 정해지지 않으면 그 작업은 사용법으로 남기지 않는다.
 * 휴대폰을 움직이는 순서와 안전 검사는 {@link PhoneTaskLoop}가 한다(따라 하기도 같은 검사를 거친다).
 */
final class PhoneRecipe {
  private PhoneRecipe() {}

  /** 기기 계열을 나누지 않는 사용법의 기기 열쇠(같은 앱 화면은 기종이 달라도 대개 같고, 표지로 다시 확인한다). */
  static final String ANY_DEVICE = "";
  /** 한 사용법의 단계 상한(넘는 길은 남기지 않는다). */
  static final int MAX_STEPS = 20;
  static final int LABEL_LIMIT = 30;
  static final int ID_LIMIT = 120;
  /** 입력칸 단계의 arg: 표지가 없으면 「첫 대화 입력칸」으로 찾는다. */
  static final String CHAT_FIELD = "chat_field";

  enum Kind { OPEN_APP, TAP, TYPE, SEND, SCROLL, BACK, PANEL, WAIT }

  /** 단계 하나. arg: OPEN_APP=패키지, SCROLL=방향, PANEL=quick·notifications, TYPE=CHAT_FIELD 또는 빈 값. */
  record Step(Kind kind, String resourceId, String label, String hint, String arg) {
    Step {
      resourceId = resourceId == null ? "" : resourceId;
      label = label == null ? "" : label;
      hint = hint == null ? "" : hint;
      arg = arg == null ? "" : arg;
    }

    static Step of(Kind kind, String arg) {
      return new Step(kind, "", "", "", arg);
    }

    boolean onNode() {
      return kind == Kind.TAP || kind == Kind.TYPE || kind == Kind.SEND;
    }

    @Override
    public String toString() {
      return "Step[" + kind + "]";
    }
  }

  /** 따라 해도 되는 사용법인가: 단계가 있고, 한 번 이상 끝냈고, 성공이 실패보다 적지 않다. */
  static boolean replayable(PhoneRecipeStore.Row row) {
    return row != null && row.successCount() >= 1 && row.successCount() >= row.failCount()
        && !decode(row.stepsJson()).isEmpty();
  }

  /* ---------------- 화면에서 단계 찾기 ---------------- */

  /** 이 요소가 단계의 표지와 맞는가(비어 있는 표지는 보지 않는다). */
  static boolean matches(PhoneScreen.Node node, Step step) {
    if (!step.onNode()) return false;
    if (step.kind() == Kind.TYPE ? !node.editable() : !node.clickable()) return false;
    if (!step.resourceId().isEmpty() && !step.resourceId().equals(node.resourceId())) return false;
    if (!step.label().isEmpty() && !step.label().equals(node.label())) return false;
    return step.hint().isEmpty() || step.hint().equals(node.hint());
  }

  /** 화면에서 단계의 요소 하나. 없거나 둘 이상이면(어느 것인지 모름) null. */
  static PhoneScreen.Node find(PhoneScreen screen, Step step) {
    if (screen == null || !step.onNode()) return null;
    if (step.kind() == Kind.TYPE && CHAT_FIELD.equals(step.arg())) return PhoneTaskLoop.chatField(screen);
    PhoneScreen.Node found = null;
    for (var node : screen.nodes()) {
      if (!matches(node, step)) continue;
      if (found != null) return null;
      found = node;
    }
    return found;
  }

  /* ---------------- 표지 글 검사 ---------------- */

  private static final Pattern DIGITS = Pattern.compile("\\d{3,}");

  /**
   * 공용으로 남겨도 되는 표지 글인가: 비지 않고 30자 이하, 세 자리 이상 숫자 없음, 연락처·점수 꼴 없음, 학원 학생 이름 없음,
   * 넣은 글(질문)과 겹치는 조각 없음. names가 null이면(명단 확인 불가) 글은 남기지 않는다.
   */
  static boolean safeText(String text, Collection<String> secrets, Collection<String> names) {
    if (text == null || text.isBlank() || text.length() > LABEL_LIMIT || names == null) return false;
    if (DIGITS.matcher(text).find() || PhoneAiChannels.personal(text)) return false;
    if (PhoneAiChannels.mentionsStudent(text, names)) return false;
    for (String secret : secrets) if (overlaps(text, secret)) return false;
    return true;
  }

  /** 표지 글이 넣은 글의 조각(띄어쓰기 무시 3~6자)을 담는가. */
  static boolean overlaps(String label, String secret) {
    String a = compact(label), b = compact(secret);
    if (a.length() < 3 || b.isEmpty()) return false;
    int n = Math.min(6, a.length());
    for (int i = 0; i + n <= a.length(); i++) if (b.contains(a.substring(i, i + n))) return true;
    return false;
  }

  private static String compact(String text) {
    return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
  }

  private static String safeId(String id, Collection<String> secrets) {
    if (id == null || id.isBlank() || id.length() > ID_LIMIT || !id.matches("[A-Za-z0-9._:/-]+")) return "";
    for (String secret : secrets) if (overlaps(id, secret)) return "";
    return id;
  }

  /**
   * 요소의 표지를 만든다. 입력칸은 글(=넣은 글)을 보지 않고 resource-id·안내 글만, 그것도 없으면 첫 대화 입력칸.
   * 만든 표지가 이 화면에서 바로 그 요소 하나만 가리키지 않으면 null(남기지 않는다).
   */
  static Step anchor(Kind kind, PhoneScreen screen, PhoneScreen.Node node, Collection<String> secrets, Collection<String> names) {
    String id = safeId(node.resourceId(), secrets);
    String label = kind == Kind.TYPE || node.editable() || !safeText(node.label(), secrets, names) ? "" : node.label();
    String hint = safeText(node.hint(), secrets, names) ? node.hint() : "";
    Step step;
    if (kind == Kind.TYPE && id.isEmpty() && hint.isEmpty()) {
      var field = PhoneTaskLoop.chatField(screen);
      if (field == null || !field.equals(node)) return null;
      step = new Step(kind, "", "", "", CHAT_FIELD);
    } else {
      if (id.isEmpty() && label.isEmpty() && hint.isEmpty()) return null;
      step = new Step(kind, id, label, hint, "");
    }
    return node.equals(find(screen, step)) ? step : null;
  }

  /* ---------------- 성공한 작업에서 길 뽑기 ---------------- */

  /**
   * 한 작업 동안 실제로 한 동작을 따라 적는다. 다른 앱 화면을 누름·주소 열기·휴대폰 비서 묻기·질문이 아닌 글 넣기·표지를 못 만든 요소가
   * 하나라도 있으면 그 작업은 사용법으로 남기지 않는다(tainted). 글·화면 내용은 받지 않거나, 받아도 검사에만 쓰고 남기지 않는다.
   */
  static final class Recorder {
    private final String payload;
    private final List<String> secrets;
    private final Collection<String> names;
    private final List<Step> steps = new ArrayList<>();
    private String pkg;
    private String version;
    private String tainted;

    /** hintPackage: 그 앱 패키지(모르면 null — 처음 연 앱으로 정한다). payload: 질문 글(넣는 글 자리에만 쓴다). names: 학원 학생 이름(null=모름). */
    Recorder(String hintPackage, String payload, Collection<String> names) {
      this.pkg = hintPackage == null || hintPackage.isBlank() ? null : hintPackage;
      this.payload = payload == null ? "" : payload.strip();
      this.secrets = this.payload.isEmpty() ? List.of() : List.of(this.payload);
      this.names = names;
    }

    String pkg() {
      return pkg;
    }

    String version() {
      return version;
    }

    String tainted() {
      return tainted;
    }

    /** 공용 사용법을 따라 하기 시작할 때: 그 사용법의 앱으로 맞춘다. */
    void adopt(String appPackage, String appVersion) {
      if (pkg == null) pkg = appPackage;
      if (version == null) version = appVersion;
    }

    void taint(String reason) {
      if (tainted == null) tainted = reason;
    }

    /** 따라 한 단계를 그대로 덧붙인다(이미 검사를 거친 사용법의 단계). */
    void replayed(Step step) {
      add(step);
    }

    void openApp(String appPackage, String appVersion) {
      if (tainted != null) return;
      if (appPackage == null || appPackage.isBlank()) {
        taint("open_unknown");
        return;
      }
      if (pkg != null && !pkg.equals(appPackage)) {
        taint("other_app");
        return;
      }
      pkg = appPackage;
      if (appVersion != null && !appVersion.isBlank() && appVersion.length() <= 60) version = appVersion;
      add(Step.of(Kind.OPEN_APP, appPackage));
    }

    void tap(PhoneScreen screen, PhoneScreen.Node node) {
      node(Kind.TAP, screen, node);
    }

    /** 미리 허용한 AI 비서 채널의 「전송」: 따라 할 때도 서버 검사(채널·글·개인정보)를 다시 거친다. */
    void send(PhoneScreen screen, PhoneScreen.Node node) {
      node(Kind.SEND, screen, node);
    }

    void type(PhoneScreen screen, PhoneScreen.Node node, String value) {
      if (tainted != null) return;
      String typed = value == null ? "" : value.strip();
      if (payload.isEmpty() || !typed.equals(payload)) {
        taint("typed_other");
        return;
      }
      node(Kind.TYPE, screen, node);
    }

    void scroll(String dir) {
      add(Step.of(Kind.SCROLL, dir == null ? "" : dir.strip().toLowerCase(Locale.ROOT)));
    }

    void back() {
      add(Step.of(Kind.BACK, ""));
    }

    void panel(boolean quick) {
      add(Step.of(Kind.PANEL, quick ? "quick" : "notifications"));
    }

    void waitScreen() {
      add(Step.of(Kind.WAIT, ""));
    }

    private void node(Kind kind, PhoneScreen screen, PhoneScreen.Node node) {
      if (tainted != null) return;
      if (screen == null || node == null) {
        taint("no_anchor");
        return;
      }
      if (pkg == null || !pkg.equals(screen.packageName())) {
        taint("other_app");
        return;
      }
      if (kind != Kind.TYPE && (PhoneSafety.passwordField(node) || PhoneSafety.loginField(node))) {
        taint("guarded");
        return;
      }
      var step = anchor(kind, screen, node, secrets, names);
      if (step == null) {
        taint("no_anchor");
        return;
      }
      add(step);
    }

    private void add(Step step) {
      if (tainted != null) return;
      if (steps.size() >= MAX_STEPS) {
        taint("too_long");
        return;
      }
      steps.add(step);
    }

    /**
     * 남길 길: 더럽혀지지 않았고, 앱을 여는 단계로 시작하고, 요소 단계가 하나 이상. 아니면 빈 값.
     * 끝의 기다림·넘기기(답 읽기)는 따라 할 일이 아니라 뺀다.
     */
    Optional<List<Step>> steps() {
      if (tainted != null || pkg == null || steps.isEmpty() || steps.getFirst().kind() != Kind.OPEN_APP) return Optional.empty();
      var out = new ArrayList<>(steps);
      while (!out.isEmpty() && (out.getLast().kind() == Kind.WAIT || out.getLast().kind() == Kind.SCROLL)) out.removeLast();
      if (out.stream().noneMatch(Step::onNode)) return Optional.empty();
      return Optional.of(List.copyOf(out));
    }
  }

  /* ---------------- 저장 모양 ---------------- */

  static String encode(List<Step> steps) {
    var out = new ArrayList<Map<String, String>>();
    for (var step : steps) {
      var map = new LinkedHashMap<String, String>();
      map.put("k", step.kind().name());
      if (!step.resourceId().isEmpty()) map.put("r", step.resourceId());
      if (!step.label().isEmpty()) map.put("l", step.label());
      if (!step.hint().isEmpty()) map.put("h", step.hint());
      if (!step.arg().isEmpty()) map.put("a", step.arg());
      out.add(map);
    }
    return PortalProtocol.JSON.writeValueAsString(out);
  }

  /** 저장된 길을 읽는다. 모양이 틀리면 빈 목록(따라 하지 않는다). */
  static List<Step> decode(String json) {
    if (json == null || json.isBlank()) return List.of();
    try {
      JsonNode root = PortalProtocol.JSON.readTree(json);
      if (!root.isArray() || root.size() > MAX_STEPS) return List.of();
      var out = new ArrayList<Step>();
      for (var item : root) {
        Kind kind = Kind.valueOf(item.path("k").asText(""));
        out.add(new Step(kind, item.path("r").asText(""), item.path("l").asText(""), item.path("h").asText(""),
            item.path("a").asText("")));
      }
      return List.copyOf(out);
    } catch (RuntimeException broken) {
      return List.of();
    }
  }
}
