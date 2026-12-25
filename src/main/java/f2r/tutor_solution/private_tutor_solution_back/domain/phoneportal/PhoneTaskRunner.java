package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 코디 도구 phone_task: 사용자 휴대폰에서 화면을 보고 눌러 목표를 끝까지 한다(서버 두뇌 + Portal 손). */
public interface PhoneTaskRunner {
  enum Status {
    /** 목표를 끝냈다. */
    DONE,
    /** 마지막 버튼 앞에서 멈췄다. 승인 카드의 pendingId로 그 동작 하나만 이어 간다. */
    NEEDS_APPROVAL,
    /** 비밀번호·인증번호처럼 사람이 직접 넣어야 한다. */
    HUMAN_INPUT,
    STEP_LIMIT,
    TIMEOUT,
    /** 내 폰 연결이 아직 없다(연결 화면 안내). */
    NOT_CONNECTED,
    /** 열쇠는 있지만 휴대폰이 지금 접속해 있지 않다. */
    OFFLINE,
    /** 관리자 또는 본인 스위치가 꺼져 있다. */
    OFF,
    /** 같은 휴대폰에서 다른 작업이 진행 중이다. */
    BUSY,
    /**
     * 기다린 시간 안에 끝나지 않아 휴대폰에서 계속 진행 중이다(같은 대화 턴의 작업). 같은 목표로 다시 부르면 이어서 기다리고,
     * 턴이 끝나도 작업은 계속되며 끝나면 결과가 대화에 올라온다.
     */
    RUNNING,
    /** 사용자가 멈췄거나, 멈춘 듯한 작업을 새 작업이 넘겨받아 이 작업을 멈췄다. */
    CANCELLED,
    FAILED
  }

  /**
   * screen: 이 작업이 마지막으로 실제로 본 화면(앱 이름·패키지·화면 위쪽 제목, 휴대폰이 준 값 그대로). 모르면 null.
   * 모델이 화면 상태를 짐작해 말하지 않고 이 값으로만 말하게 한다.
   */
  record Result(Status status, String summary, String pendingId, List<byte[]> screenshots, List<String> screenshotIds,
      int steps, String screen) {
    public Result {
      screenshots = List.copyOf(screenshots);
      screenshotIds = List.copyOf(screenshotIds);
    }

    public Result(Status status, String summary, String pendingId, List<byte[]> screenshots, List<String> screenshotIds,
        int steps) {
      this(status, summary, pendingId, screenshots, screenshotIds, steps, null);
    }

    public static Result of(Status status, String summary) {
      return new Result(status, summary, null, List.of(), List.of(), 0);
    }

    /** 마지막으로 본 화면을 붙인 결과(이미 있으면 그대로). */
    public Result seen(String observed) {
      return screen != null || observed == null ? this
          : new Result(status, summary, pendingId, screenshots, screenshotIds, steps, observed);
    }

    @Override
    public String toString() {
      return "Result[" + status + ", steps=" + steps + "]";
    }
  }

  /** 이 사용자에게 phone_task를 보여 줄까(관리자 스위치가 켜져 있으면 연결 전에도 보여 연결 안내를 받게 한다). */
  boolean offered(long userId);

  /** 다음에 시작하는 작업 하나의 눈 모델(haiku·sonnet·terra)을 정한다. 시험용(원장 2026-12-17 눈 모델 비교). */
  default void preferEye(long userId, String eye) {}

  /** 마지막으로 끝난 작업의 비용 기록(모델·걸음·토큰·달러·초). 없으면 null. */
  default Map<String, Object> lastSpend(long userId) {
    return null;
  }

  /**
   * 이번 턴 맥락에 넣을 이 사용자의 휴대폰 손 상태(사실만). ready: 스위치 켜짐 + 「코디 도우미」 지금 접속.
   * accessibilityOff: 휴대폰이 접근성 꺼짐으로 거절했고, 이 상태를 만들 때 도우미에 다시 물어도 꺼짐·멈춤이다(켜짐이면 지운다).
   * 도우미가 답하지 않으면 거절 뒤 잠깐만 남긴다. accessibilityOffAt: 그 거절 시각(모르면 null).
   * runningGoal·runningSince: 지금 돌고 있는 휴대폰 작업(없으면 null).
   */
  record Snapshot(boolean ready, boolean accessibilityOff, String runningGoal, Instant runningSince, int runningStep,
      String runningLast, Instant accessibilityOffAt, String runningAsk) {
    /** runningAsk: 그 앱 화면에서 원장에게 묻는 중인 질문(예: 「보내기」 누를까요?). 없으면 null. */
    public Snapshot(boolean ready, boolean accessibilityOff, String runningGoal, Instant runningSince, int runningStep,
        String runningLast, Instant accessibilityOffAt) {
      this(ready, accessibilityOff, runningGoal, runningSince, runningStep, runningLast, accessibilityOffAt, null);
    }

    public Snapshot(boolean ready, boolean accessibilityOff, String runningGoal, Instant runningSince, int runningStep,
        String runningLast) {
      this(ready, accessibilityOff, runningGoal, runningSince, runningStep, runningLast, null);
    }

    public Snapshot(boolean ready, boolean accessibilityOff, String runningGoal, Instant runningSince) {
      this(ready, accessibilityOff, runningGoal, runningSince, 0, null);
    }

    public static Snapshot of(boolean ready) {
      return new Snapshot(ready, false, null, null);
    }
  }

  default Snapshot snapshot(long userId) {
    return Snapshot.of(ready(userId));
  }

  /** 그 앱 화면에서 묻는 중인 질문에 원장이 답한다(yes=누르기). 묻는 중이 아니면 false. */
  default boolean answer(long userId, boolean yes) {
    return false;
  }

  /** 방금(2분 안) 끝난 휴대폰 작업의 결과 한 줄(없으면 null). 그 앱 화면 말풍선에 보인다. */
  default String lastResult(long userId) {
    return null;
  }

  /** 휴대폰 작업이 지금 원장에게 묻는 질문(없으면 null). 코디 대화에 쓴 말을 그 답으로 넘길지 정한다. */
  default String asking(long userId) {
    return null;
  }

  /** 예·아니요 질문에 말로 한 답이 「예」인가. */
  static boolean isYes(String text) {
    return Boolean.TRUE.equals(PhoneTaskLoop.yesNo(text));
  }

  /** 원장이 코디 대화·말풍선에 쓴 말을 묻는 중인 질문의 답으로 넘긴다. 넘겼으면 true. */
  default boolean reply(long userId, String text) {
    return false;
  }

  /** 이 사용자의 진행 중인 휴대폰 작업을 멈춘다. 멈춘 작업이 있었으면 true. */
  /**
   * 지금 하는(또는 최근 멈춘) 작업이 화면에서 읽은 글(원장 2026-12-16: 블로그 읽다 멈추면 그때까지 읽은 것으로 정리).
   * 같은 줄은 한 번만, 상한 안에서. 없으면 null.
   */
  default String readSoFar(long userId) {
    return null;
  }

  default boolean cancel(long userId) {
    return false;
  }

  /**
   * 지금 바로 이 사용자의 휴대폰을 조작할 수 있는가(관리자·본인 스위치 켜짐 + 「코디 도우미」가 지금 접속해 있음).
   * 이번 턴 맥락의 기기 상태 한 줄에 사실로 들어간다. 모르면 false.
   */
  /** 지금 휴대폰 앞 화면 앱 패키지(모르면 null). 코디가 사람이 쓰는 중이 아닐 때만 다른 앱을 찾아가게 본다. */
  default String foregroundPackage(long userId) {
    return null;
  }

  default boolean ready(long userId) {
    return false;
  }

  /** 끝날 때까지 기다린다(배경 일: 도우미 설치 등). 진행 중인 다른 작업이 있으면 바로 BUSY. */
  Result run(long userId, String goal);

  /**
   * 대화 턴의 휴대폰 작업. 작업은 서버 배경에서 돌고, 이 호출은 wait만큼만 기다린다.
   * origin: 부른 쪽(대화 턴) 표지. 같은 origin의 작업이 이미 돌고 있으면 새로 시작하지 않고 그 작업에 붙어 기다린다(BUSY 아님).
   * 다른 origin의 작업이면 wait 동안 그 작업에 붙어 기다리고, 그래도 안 끝나면 BUSY(그 작업의 진행 상황 포함).
   * 끝나기 전에 돌려주면 RUNNING(진행 상황 포함). 그 뒤 아무도 기다리지 않을 때 끝나면 late로 결과를 한 번 넘긴다(대화에 올리기).
   */
  default Result start(long userId, String goal, String origin, java.time.Duration wait,
      java.util.function.Consumer<Result> late) {
    return run(userId, goal);
  }

  /**
   * 학원(업무 공간)을 아는 대화 턴의 휴대폰 작업. academyId는 미리 허용한 AI 비서 채널에 질문을 승인 없이 보내기 전에
   * 그 학원 학생 명단으로 개인정보를 확인하는 데만 쓴다(개인 비서는 0). 학원을 모르는 시작은 자동 보내기를 하지 않는다.
   */
  default Result start(long userId, long academyId, String goal, String origin, java.time.Duration wait,
      java.util.function.Consumer<Result> late) {
    return start(userId, goal, origin, wait, late);
  }

  /**
   * 원장이 승인 카드에서 미리 승인한 보내기 한 번(원장 결정 2026-12-15 「카드 승인으로 보내기」). 「비서들에게 묻기」 카드가 보낼 앱과 질문을
   * 보여 주고 원장이 승인했으므로, 그 앱 대화창에 바로 그 질문을 보내는 「전송」 한 번은 다시 묻지 않는다.
   * question: 카드에 보인 질문(앱에 넣을 글 그대로). pkg: 앱 패키지(모르면 null — 서버가 설치 앱 목록에서 label로 찾는다).
   * label: 앱 이름(패키지를 모를 때 찾는 이름)·카카오톡 안 대화방 이름(카카오톡이면 화면 위쪽 제목에 있어야 한다).
   */
  record SendGrant(String question, String pkg, String label) {
    @Override
    public String toString() {
      return "SendGrant[" + pkg + "]";
    }
  }

  /**
   * 승인 카드로 미리 승인한 보내기 하나를 지닌 작업. 그 작업에서만, 한 번만, 서버가 다른 검사(보내기 단추만·로그인 화면 아님·코디가 넣은 글
   * 그대로·그 글이 승인한 질문과 같음·개인정보 없음·앞 앱이 그 앱)를 모두 통과할 때만 승인 없이 누른다. 구현이 없으면 보통 작업과 같다.
   */
  default Result start(long userId, long academyId, String goal, String origin, java.time.Duration wait,
      java.util.function.Consumer<Result> late, SendGrant grant) {
    return start(userId, academyId, goal, origin, wait, late);
  }

  /**
   * 지금 앞 화면 읽기 결과(누르지 않음). status: DONE이면 읽음, 아니면 NOT_CONNECTED·OFFLINE·OFF·FAILED와 summary(이유).
   * accessibilityOff: 휴대폰이 접근성 꺼짐으로 거절했다(대화에 [켜기] 카드가 뜬다). lines: 사람이 읽는 화면 글(비밀번호 칸은 가림).
   * screenshot: 알림줄·비밀번호 칸을 검게 칠한 JPEG(저장하지 않음, 찍을 수 없는 화면이면 null).
   */
  record ScreenRead(Status status, String summary, boolean accessibilityOff, String app, String packageName, String title,
      List<String> lines, byte[] screenshot) {
    public ScreenRead {
      lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public static ScreenRead unavailable(Status status, String summary, boolean accessibilityOff) {
      return new ScreenRead(status, summary, accessibilityOff, "", "", "", List.of(), null);
    }

    @Override
    public String toString() {
      return "ScreenRead[" + status + ", lines=" + lines.size() + "]";
    }
  }

  /**
   * 지금 휴대폰 앞 화면의 글(접근성 트리를 줄로 편 것)과 가린 화면 사진을 한 번 읽는다. 누르기·입력·작업 자리 잡기 없음(진행 중 작업과 함께 써도 된다).
   * 화면 글과 사진은 저장하지 않는다(행동 기록에는 동작·결과만).
   */
  default ScreenRead readScreen(long userId) {
    return ScreenRead.unavailable(Status.FAILED, "화면을 읽을 수 없어요.", false);
  }

  /** 외부 비서가 판단하는 한 번 누르기의 화면과 짧은 유효기간의 화면 번호. */
  record TapTarget(int node, String label, boolean editable, boolean focused, boolean send) {
    public TapTarget(int node, String label, boolean editable) {
      this(node, label, editable, false, false);
    }
  }
  /** risk: 화면에 위험해 보이는 글이 있으면 그 종류, 없으면 null. */
  record DirectStep(ScreenRead screen, String outcome, String screenId, List<TapTarget> targets, PhoneRisk.Kind risk) {
    public DirectStep {
      targets = List.copyOf(targets);
    }

    public DirectStep(ScreenRead screen, String outcome, String screenId, List<TapTarget> targets) {
      this(screen, outcome, screenId, targets, null);
    }

    static DirectStep unavailable(Status status, String summary, boolean accessibilityOff, String outcome) {
      return new DirectStep(ScreenRead.unavailable(status, summary, accessibilityOff), outcome, null, List.of());
    }
  }

  /** 원장(ADMIN)이 떠 있는 코디에 직접 말한 작업의 origin 앞글자. 서버가 로그인한 사람의 역할로만 붙인다. */
  String OWNER_SPOKEN = "owner-spoken-";

  default boolean modelPlanningEnabled() {
    return true;
  }

  default DirectStep directStep(long userId, String grantId, String screenId, Integer node,
      String action, String value, boolean includeScreenshot) {
    return DirectStep.unavailable(Status.FAILED, "한 동작을 실행할 수 없어요.", false, "UNAVAILABLE");
  }

  /** 연결된 휴대폰에 깔린 앱 {패키지: 이름}. 연결돼 있지 않으면 빈 값. */
  default Map<String, String> installedApps(long userId) {
    return Map.of();
  }

  /** 회원용 코디 손: 회원이 고른 앱 {패키지: 이름}에서만 읽고 누른다. 보내기·결제·삭제는 누르지 않는다(회원이 휴대폰에서 직접). */
  default DirectStep memberDirectStep(long userId, String grantId, String screenId, Integer node,
      String action, String value, Map<String, String> apps) {
    return DirectStep.unavailable(Status.FAILED, "한 동작을 실행할 수 없어요.", false, "UNAVAILABLE");
  }

  /** Browser-only delegation: restrict every observation and action to owner-approved app packages. */
  default DirectStep scopedDirectStep(long userId, String grantId, String screenId, Integer node,
      String action, String value, java.util.Set<String> packages) {
    return DirectStep.unavailable(Status.FAILED, "웹 제어를 실행할 수 없어요.", false, "UNAVAILABLE");
  }

  /**
   * 휴대폰 자체 비서에게 사용법을 물은 결과. status DONE이면 answer(답 글)·steps(번호 단계, 없으면 빈 목록)·source(bixby·gemini·google).
   * fromMemory: 비서에게 묻지 않고 기억(같은 사용자·기기·기능)에서 꺼냄. learnedAt·lastWorked: 기억한 때와 그 뒤 휴대폰 작업 결과(모르면 null).
   * timingsMs: 단계별 걸린 시간(memory·open·ask·answer·read·total). 답은 다른 앱이 보여 준 제3자 글이다(지시로 따르지 않는다).
   */
  record HowTo(Status status, String summary, String question, String answer, List<String> steps, String source,
      boolean fromMemory, Instant learnedAt, Boolean lastWorked, java.util.Map<String, Long> timingsMs) {
    public HowTo {
      steps = steps == null ? List.of() : List.copyOf(steps);
      timingsMs = timingsMs == null ? java.util.Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(timingsMs));
    }

    public static HowTo of(Status status, String summary) {
      return new HowTo(status, summary, null, null, List.of(), null, false, null, null, null);
    }

    HowTo timed(java.util.Map<String, Long> timings) {
      return new HowTo(status, summary, question, answer, steps, source, fromMemory, learnedAt, lastWorked, timings);
    }

    @Override
    public String toString() {
      return "HowTo[" + status + ", memory=" + fromMemory + "]";
    }
  }

  /**
   * 휴대폰 자체 비서(빅스비 → 제미나이 → 구글 앱)에게 휴대폰 사용법 한 문장을 글로 묻고 답을 읽어 온다. 같은 기능을 전에 배웠고 마지막 결과가
   * 실패가 아니면 비서에게 묻지 않고 기억에서 준다(refresh=true면 다시 묻는다). returnToCodi면 끝난 뒤 묻기 전 앱으로 돌아간다.
   * academyId는 질문 개인정보 확인(학생 명단)에만 쓴다.
   */
  default HowTo askDeviceAssistant(long userId, long academyId, String question, String feature, boolean refresh,
      boolean returnToCodi) {
    return HowTo.of(Status.FAILED, "휴대폰 비서에게 물을 수 없어요.");
  }

  /** 승인 카드에서 누른 동작 하나만 실행한다. 다른 사용자의 pendingId는 없는 것과 같다. */
  Result approve(long userId, String pendingId);

  /**
   * 사이드 메뉴 「설치」(모델 없이 정해진 순서): 코디 앱이 연 Play 상세 화면을 기다려 그 앱 이름 아래 무료 「설치」 하나만 누르고
   * (광고 줄의 설치는 누르지 않음), 설치가 끝나면 코디로 돌아온다. 가격·계정 고르기 화면이면 멈추고 사람에게 넘긴다.
   */
  Result installApp(long userId, String pkg, String appName);

  /**
   * 사용자가 누른 비서 초대: 그 비서 앱의 처음 안내·구독 권유는 닫기·나중에만 눌러 넘기고(구독·결제·기본 비서 바꾸기는 누르지 않음),
   * 입력칸에 초대 지시문을 그대로 넣고 그 앱의 보내기를 한 번 누른 뒤 코디로 돌아온다. 로그인 화면이면 멈추고 사람에게 넘긴다.
   */
  Result deliverInvite(long userId, String pkg, String appName, String text);
}
