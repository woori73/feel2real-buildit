package f2r.tutor_solution.private_tutor_solution_back.codiguard;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * codi-guard: 모델이 읽는 코디 글(지시문·도구 설명) 전체를 한 텍스트로 모은다.
 *
 * <p>복사본이 아니라 실제 상수·빌더를 리플렉션으로 읽는다. 같은 이 클래스를 PR head와 merge-base(main) 양쪽 코드에 돌려
 * 두 결과를 {@link CodiGuard}로 비교한다. base 코드에 아직 없는 클래스·메서드는 건너뛴다(missing 목록에만 남김).
 *
 * <p>섹션 머리는 {@link CodiGuard#MARK}로 시작하고 「대상 | 이름」 꼴이다. 대상: owner(원장 코디), student(학생 코디), parent(학부모 코디).
 */
public final class CodiPromptSnapshot {
  private CodiPromptSnapshot() {}

  static final String PKG = "f2r.tutor_solution.private_tutor_solution_back.domain.";

  /** 정적 상수(String·Map·List·record)를 통째로 훑는 원장 코디 클래스. 새 지시문 클래스가 생기면 여기에 더한다. */
  static final List<String> OWNER_CLASSES = List.of(
      "unifiedassistant.CodiMessages",
      "unifiedassistant.CodiScreens",
      "unifiedassistant.CodiNextSteps",
      "unifiedassistant.CodiPhoneAction",
      "unifiedassistant.CodiAgentPrompt",
      "unifiedassistant.CodiPhonePlanner",
      "unifiedassistant.CodiGradingVision",
      "unifiedassistant.CodiChiefCompare",
      "unifiedassistant.CodiCompaction",
      "unifiedassistant.CodiWorkAgent",
      "unifiedassistant.ClaudeCodiChatEngine",
      "mcp.CodiAgentMcp",
      "mcp.McpServerGuide",
      "assistantroom.CodiAsk");

  /** 학생 코디 클래스. */
  static final List<String> STUDENT_CLASSES = List.of(
      "studentapp.codi.StudentCodiPrompt",
      "studentapp.codi.StudentCodiFeatures",
      "studentapp.codi.StudentCodiTools",
      "unifiedassistant.CodiStudentPhone");

  /** 학부모 코디 클래스. 지금 main에는 학부모 전용 코디 지시문이 없다(학부모 안내 도구 설명은 owner 도구 목록에 있다). 생기면 여기에 더한다. */
  static final List<String> PARENT_CLASSES = List.of();

  /** 상수만으로는 안 보이는, 실행 중에 조립되는 지시문·도구 정의. 사용자 자료가 들어가는 자리는 고정된 예시 값을 넣는다. */
  record Call(String audience, String cls, String method, Object... args) {
    String label() {
      return cls + "." + method + "(" + (args.length == 0 ? "" : "…") + ")";
    }
  }

  static List<Call> calls() {
    return List.of(
        new Call("owner", "unifiedassistant.CodiMessages", "system", new Const("unifiedassistant.CodiMessages", "CLAUDE"), true),
        new Call("owner", "mcp.McpServerGuide", "forCodi"),
        new Call("owner", "unifiedassistant.CodiAgentPrompt", "tools"),
        new Call("owner", "unifiedassistant.CodiPhoneAction", "schema"),
        new Call("owner", "unifiedassistant.CodiPhonePlanner", "functions"),
        new Call("owner", "mcp.CodiAgentMcp", "phoneTaskDefinition"),
        new Call("owner", "mcp.CodiAgentMcp", "phoneScreenReadDefinition"),
        new Call("owner", "mcp.CodiAgentMcp", "askAssistantsDefinition"),
        new Call("owner", "mcp.CodiAgentMcp", "phoneAskAssistantDefinition"),
        new Call("owner", "mcp.CodiAgentMcp", "recentAttachmentViewDefinition"),
        new Call("owner", "mcp.CodiAgentMcp", "pendingApprovalsDefinition"),
        new Call("owner", "unifiedassistant.CodiMemories", "definition"),
        new Call("owner", "unifiedassistant.CodiScheduledAbsences", "definition"),
        new Call("owner", "mcp.CodiWikiMaterials", "definition"),
        new Call("owner", "mcp.McpAssistantRoomTools", "fetchDefinition"),
        new Call("owner", "mcp.CodiDemoTools", "definition", "f2r_demo_exam_prepare"),
        new Call("owner", "mcp.CodiDemoTools", "definition", "f2r_demo_hometax_prepare"),
        new Call("owner", "mcp.CodiDemoTools", "definition", "f2r_demo_payment_prepare"),
        new Call("student", "studentapp.codi.StudentCodiPrompt", "instructions",
            new Construct("studentapp.codi.StudentCodiPrompt$Context", "민지", 2, "예시고", "2학기 기말고사", 7L,
                "교과서 3과", "학습지 12쪽", List.of("관계대명사"), List.of("교과서 3과 본문"))));
  }

  /** 빌더 인자로 쓸 객체(패키지 전용 record 등)를 리플렉션으로 만든다. */
  record Construct(String cls, Object... args) {}

  /** 빌더 인자로 넘길 실제 상수. */
  record Const(String cls, String field) {}

  record Snapshot(String text, List<String> missing) {}

  public static Snapshot build() {
    var out = new StringBuilder();
    var missing = new ArrayList<String>();
    constants("owner", OWNER_CLASSES, out, missing);
    constants("student", STUDENT_CLASSES, out, missing);
    constants("parent", PARENT_CLASSES, out, missing);
    for (Call c : calls()) {
      try {
        Object value = invoke(c.cls(), c.method(), c.args());
        section(out, c.audience(), c.label() + suffix(c.args()), value);
      } catch (ReflectiveOperationException | LinkageError e) {
        missing.add(c.label() + " (" + e.getClass().getSimpleName() + ")");
      }
    }
    toolList(out, missing);
    return new Snapshot(out.toString(), missing);
  }

  private static String suffix(Object[] args) {
    return args.length == 1 && args[0] instanceof String s ? " " + s : "";
  }

  /** F2R MCP 도구(원장 코디 대화 턴의 기본 도구 목록). 서버 연결 없이 도구 정의만 만든다. */
  private static void toolList(StringBuilder out, List<String> missing) {
    try {
      Object gateway = instance(Class.forName(PKG + "mcp.McpGateway"));
      Method collect = gateway.getClass().getDeclaredMethod("collectTools", List.class);
      collect.setAccessible(true);
      List<Map<String, Object>> tools = new ArrayList<>();
      collect.invoke(gateway, tools);
      tools.sort(Comparator.comparing(t -> String.valueOf(t.get("name"))));
      for (var t : tools) section(out, "owner", "tool " + t.get("name"), t);
    } catch (ReflectiveOperationException | LinkageError e) {
      missing.add("mcp.McpGateway.collectTools (" + e.getClass().getSimpleName() + ")");
    }
  }

  private static void constants(String audience, List<String> classes, StringBuilder out, List<String> missing) {
    for (String name : classes) {
      Class<?> cls;
      try {
        cls = Class.forName(PKG + name);
      } catch (ClassNotFoundException | LinkageError e) {
        missing.add(name);
        continue;
      }
      Field[] fields = cls.getDeclaredFields();
      Arrays.sort(fields, Comparator.comparing(Field::getName));
      for (Field f : fields) {
        int m = f.getModifiers();
        if (!Modifier.isStatic(m) || !Modifier.isFinal(m) || f.isSynthetic()) continue;
        try {
          f.setAccessible(true);
          section(out, audience, name + "." + f.getName(), f.get(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
          missing.add(name + "." + f.getName() + " (" + e.getClass().getSimpleName() + ")");
        }
      }
    }
  }

  private static void section(StringBuilder out, String audience, String label, Object value) {
    String text = render(value);
    if (text.isBlank()) return;
    out.append(CodiGuard.MARK).append(audience).append(" | ").append(label).append('\n').append(text);
    if (!text.endsWith("\n")) out.append('\n');
  }

  /** 글만 모은다. Map은 키 순서로 값만, Set은 글 순서로 정렬해 실행마다 같은 결과를 낸다. 알 수 없는 객체(로거 등)는 건너뛴다. */
  static String render(Object v) {
    if (v == null) return "";
    if (v instanceof CharSequence s) return s.toString().isBlank() ? "" : s + "\n";
    if (v instanceof Optional<?> o) return o.map(CodiPromptSnapshot::render).orElse("");
    if (v instanceof Map<?, ?> map) {
      var sb = new StringBuilder();
      map.entrySet().stream()
          .sorted(Comparator.comparing(e -> String.valueOf(e.getKey())))
          .forEach(e -> sb.append(render(e.getValue())));
      return sb.toString();
    }
    if (v instanceof Collection<?> c) {
      var parts = c.stream().map(CodiPromptSnapshot::render);
      if (!(c instanceof List<?>)) parts = parts.sorted();
      return String.join("", parts.toList());
    }
    if (v instanceof Object[] array) return render(Arrays.asList(array));
    Class<?> type = v.getClass();
    if (type.isRecord()) {
      var sb = new StringBuilder();
      for (RecordComponent rc : type.getRecordComponents()) {
        try {
          Method accessor = rc.getAccessor();
          accessor.setAccessible(true);
          sb.append(render(accessor.invoke(v)));
        } catch (ReflectiveOperationException e) {
          // 읽을 수 없는 칸은 건너뛴다.
        }
      }
      return sb.toString();
    }
    // Anthropic·OpenAI SDK 객체(Tool 등)는 toString에 설명이 그대로 들어 있다.
    String pkg = type.getPackageName();
    if (pkg.startsWith("com.anthropic.") || pkg.startsWith("com.openai.")) return v + "\n";
    return "";
  }

  static Object invoke(String cls, String method, Object... args) throws ReflectiveOperationException {
    Class<?> type = Class.forName(PKG + cls);
    Object[] real = new Object[args.length];
    for (int i = 0; i < args.length; i++) real[i] = argument(args[i]);
    for (Method m : type.getDeclaredMethods()) {
      if (!m.getName().equals(method) || m.getParameterCount() != real.length || !accepts(m.getParameterTypes(), real))
        continue;
      m.setAccessible(true);
      return m.invoke(Modifier.isStatic(m.getModifiers()) ? null : instance(type), real);
    }
    throw new NoSuchMethodException(cls + "." + method);
  }

  private static Object argument(Object arg) throws ReflectiveOperationException {
    if (arg instanceof Construct c) return construct(c);
    if (arg instanceof Const c) {
      Field f = Class.forName(PKG + c.cls()).getDeclaredField(c.field());
      f.setAccessible(true);
      return f.get(null);
    }
    return arg;
  }

  private static Object construct(Construct c) throws ReflectiveOperationException {
    Class<?> type = Class.forName(PKG + c.cls());
    for (Constructor<?> k : type.getDeclaredConstructors()) {
      if (k.getParameterCount() != c.args().length || !accepts(k.getParameterTypes(), c.args())) continue;
      k.setAccessible(true);
      return k.newInstance(c.args());
    }
    throw new NoSuchMethodException(c.cls() + "(…)");
  }

  private static boolean accepts(Class<?>[] params, Object[] args) {
    for (int i = 0; i < params.length; i++) {
      Class<?> p = params[i].isPrimitive() ? boxed(params[i]) : params[i];
      if (args[i] != null && !p.isInstance(args[i])) return false;
    }
    return true;
  }

  private static Class<?> boxed(Class<?> p) {
    if (p == boolean.class) return Boolean.class;
    if (p == int.class) return Integer.class;
    if (p == long.class) return Long.class;
    if (p == double.class) return Double.class;
    return Object.class;
  }

  /** 스프링 빈은 생성자 없이 만든다(도구 정의는 필드를 쓰지 않는다). */
  private static Object instance(Class<?> type) throws ReflectiveOperationException {
    Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
    Field theUnsafe = unsafeType.getDeclaredField("theUnsafe");
    theUnsafe.setAccessible(true);
    return unsafeType.getMethod("allocateInstance", Class.class).invoke(theUnsafe.get(null), type);
  }
}
