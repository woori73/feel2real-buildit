package kr.co.feel2real.codi;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** An explicitly started foreground rehearsal. No observation occurs in the idle service. */
public final class PhoneDemoService extends AccessibilityService {
  static PhoneDemoService connected;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final PhoneGuard guard = new PhoneGuard();
  private PhoneDeviceClient client;
  private PhoneScenario scenario;
  private String run, last;
  private RobotCommand robot;
  private boolean robotSelected, robotIssued;
  private long robotIssuedAt;

  private final Set<String> mapResults = new HashSet<>();
  private int generation, step;
  private LinearLayout panel;
  private TextView label;
  private Button proceed, edit;
  private WindowManager windows;
  private boolean busy, paused;
  private String jpeg, imageScreen;
  private android.widget.ImageView preview;
  private boolean awaitingTap, videoSelected;
  private Delegation delegation;
  /** 서버 모델의 phone_action 값. 실행 중 바뀌지 않는다(방 이름·보낼 문장·검색어). */
  private PhoneTask task;
  private DemoRecording recording;
  private long startedAt, inputTokens, outputTokens, cacheReads, cacheWrites;

  @Override
  protected void onServiceConnected() {
    connected = this;
    windows = getSystemService(WindowManager.class);
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (awaitingTap
        && event.getPackageName() != null
        && scenario.pkg.contentEquals(event.getPackageName())) {
      awaitingTap = false;
      handoff("화면이 바뀌어 승인이 취소됐습니다.");
    }
  }

  @Override
  public void onInterrupt() {
    stop();
  }

  @Override
  public void onDestroy() {
    endRecording(DemoRecording.End.SERVICE_GONE, 0);
    stop();
    closeDiagnosis();
    connected = null;
    worker.shutdown();
    super.onDestroy();
  }

  /** recording: 원장이 동의해 이미 녹화 중일 때만 넘어온다. 끝나는 모든 경로에서 멈춘다. */
  void start(PhoneDeviceClient client, PhoneTask task, String run, DemoRecording recording) {
    stop();
    this.recording = recording;
    this.client = client;
    this.task = task;
    this.scenario = task.scenario;
    this.robot = task.robot;
    robotSelected = robotIssued = false;
    this.run = run;
    this.step = 0;
    this.startedAt = SystemClock.elapsedRealtime();
    inputTokens = outputTokens = cacheReads = cacheWrites = 0;
    videoSelected = false;
    // 비서실장: 플러그인의 위임 카드 승인 뒤에만 여기 온다. 승인은 앱마다 그 지시문 1회.
    if (scenario.assistant()) {
      var pkgs = new java.util.ArrayList<String>();
      for (PhoneScenario app : task.assistants) pkgs.add(app.pkg);
      delegation = new Delegation(pkgs, task.message, SystemClock.elapsedRealtime());
    } else delegation = null;
    this.last = "시연 시작";
    guard.start();
    try {
      panel = new LinearLayout(this);
      panel.setOrientation(LinearLayout.VERTICAL);
      panel.setBackgroundColor(0xffeeeeee);
      panel.setPadding(8, 4, 8, 4);
      label = new TextView(this);
      label.setTextColor(0xff222222);
      label.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * .86));
      panel.addView(label);
      LinearLayout actions = new LinearLayout(this);
      panel.addView(actions);
      Button halt = new Button(this);
      halt.setText("멈춤");
      halt.setOnClickListener(v -> finish("원장이 시연을 멈췄습니다."));
      actions.addView(halt);
      edit = new Button(this);
      edit.setText("고치기");
      edit.setVisibility(View.GONE);
      edit.setOnClickListener(v -> finish("전송 승인을 취소했습니다. 카톡 입력창에서 문안을 고쳐 주세요."));
      actions.addView(edit);
      proceed = new Button(this);
      proceed.setFilterTouchesWhenObscured(true);
      actions.addView(proceed);
      proceed.setVisibility(View.GONE);
      var params =
          new WindowManager.LayoutParams(
              -2,
              -2,
              WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
              WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
              PixelFormat.TRANSLUCENT);
      params.gravity = Gravity.TOP | Gravity.END;
      windows.addView(panel, params);
      launch();
    } catch (RuntimeException failed) {
      stop();
      Toast.makeText(this, "앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show();
    }
  }

  private LinearLayout diagnosisPanel;

  /**
   * 「카톡 화면 진단」: 카톡을 열고 화면 위에 [진단]·[닫기]만 띄운다. [진단]을 누른 그 순간의 제목 줄 노드만 읽어 이 패널에 보인다. 서버로
   * 보내지 않고 저장하지 않으며, 다른 앱 화면·대화 내용은 읽지 않는다.
   */
  void startDiagnosis() {
    stop();
    closeDiagnosis();
    var box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setBackgroundColor(0xfffff8dc);
    box.setPadding(12, 8, 12, 8);
    var text = new TextView(this);
    text.setTextColor(0xff222222);
    text.setTextSize(12);
    text.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * .9));
    text.setText("카톡 방을 연 다음 [진단]을 누르세요. 결과는 이 화면에만 보입니다.");
    var scroll = new ScrollView(this);
    scroll.addView(text);
    box.addView(scroll, new LinearLayout.LayoutParams(-2, -2));
    var actions = new LinearLayout(this);
    var run = new Button(this);
    run.setText("진단");
    run.setOnClickListener(v -> text.setText(diagnose()));
    var close = new Button(this);
    close.setText("닫기");
    close.setOnClickListener(v -> closeDiagnosis());
    actions.addView(run);
    actions.addView(close);
    box.addView(actions);
    var params =
        new WindowManager.LayoutParams(
            -2,
            -2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    params.y = (int) (getResources().getDisplayMetrics().heightPixels * .12);
    try {
      windows.addView(box, params);
      diagnosisPanel = box;
      Intent open = PhoneScenario.CHAT.launch(this, "");
      if (open != null) startActivity(open);
    } catch (RuntimeException failed) {
      closeDiagnosis();
      Toast.makeText(this, "카톡을 열 수 없습니다.", Toast.LENGTH_SHORT).show();
    }
  }

  private void closeDiagnosis() {
    if (diagnosisPanel != null && diagnosisPanel.isAttachedToWindow())
      windows.removeViewImmediate(diagnosisPanel);
    diagnosisPanel = null;
  }

  private String diagnose() {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || !PhoneScenario.CHAT.pkg.contentEquals(Objects.toString(root.getPackageName(), "")))
      return "카톡 화면이 아닙니다. 카톡 방을 연 다음 [진단]을 누르세요.";
    var rows = new ArrayList<KakaoDiagnosis.Row>();
    var queue = new ArrayDeque<AccessibilityNodeInfo>();
    queue.add(root);
    int height = getResources().getDisplayMetrics().heightPixels, limit = (int) (height * KakaoDiagnosis.TITLE_BAND);
    while (!queue.isEmpty() && rows.size() < 400) {
      var node = queue.remove();
      var box = new android.graphics.Rect();
      node.getBoundsInScreen(box);
      // 제목 줄 띠 아래(대화 내용)는 자식까지 내려가지 않는다. 비밀번호 칸은 읽지 않는다.
      if (box.top > limit || node.isPassword()) continue;
      if (node.isVisibleToUser())
        rows.add(
            new KakaoDiagnosis.Row(
                node.getViewIdResourceName(),
                Objects.toString(node.getClassName(), ""),
                node.isEditable() ? "" : Objects.toString(node.getText(), ""),
                Objects.toString(node.getContentDescription(), ""),
                box.top,
                box.bottom,
                node.isEditable()));
      for (int i = 0; i < node.getChildCount(); i++) {
        var child = node.getChild(i);
        if (child != null) queue.add(child);
      }
    }
    return KakaoDiagnosis.report(KakaoDiagnosis.titleBand(rows, height));
  }

  private void launch() {
    Intent i = scenario.launch(this, task.target);
    if (i == null) throw new ActivityNotFoundException();
    startActivity(i);
    last = "요청한 앱을 열었습니다.";
    schedule(1000);
  }

  /** 녹화 중이면 멈추고 파일을 닫는다(사용자 중지·실패·시간 초과·보고 모두 stop() 을 지난다). */
  private void endRecording(DemoRecording.End why, long delayMs) {
    DemoRecording r = recording;
    recording = null;
    if (r != null && r.end(why)) ScreenRecordService.end(delayMs);
  }

  private void stop() {
    endRecording(DemoRecording.End.USER_STOP, 0);
    generation++;
    main.removeCallbacksAndMessages(null);
    guard.stop();
    mapResults.clear();
    delegation = null;
    String previous = run;
    PhoneDeviceClient api = client;
    run = null;
    busy = false;
    paused = false;
    awaitingTap = false;
    jpeg = null;
    imageScreen = null;
    preview = null;
    if (panel != null && panel.isAttachedToWindow()) windows.removeViewImmediate(panel);
    panel = null;
    if (previous != null && api != null && !worker.isShutdown())
      worker.execute(
          () -> {
            try {
              api.send(new JSONObject().put("op", "stop").put("run", previous));
            } catch (Exception ignored) {
            }
          });
  }

  private void schedule(long delay) {
    if (run == null) return;
    paused = false;
    awaitingTap = false;
    if (preview != null) {
      panel.removeView(preview);
      preview = null;
    }
    edit.setVisibility(View.GONE);
    proceed.setVisibility(View.GONE);
    label.setText("코디 · " + scenario.label + " · " + step + "걸음");
    main.postDelayed(this::observe, delay);
  }

  private void hold(String text, String button, Runnable action) {
    paused = true;
    edit.setVisibility(View.GONE);
    guard.await(null);
    label.setText(text);
    proceed.setText(button);
    proceed.setVisibility(View.VISIBLE);
    proceed.setOnClickListener(
        v -> {
          proceed.setVisibility(View.GONE);
          action.run();
        });
  }

  private void handoff(String reason) {
    hold(reason, "계속", () -> schedule(300));
  }

  private PhoneTree tree() throws Exception {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || !scenario.pkg.contentEquals(Objects.toString(root.getPackageName(), "")))
      return null;
    return new PhoneTree(scenario, task, root);
  }

  private void observe() {
    if (run == null || busy || paused) return;
    if (delegation != null) {
      delegate();
      return;
    }
    try {
      var snapshot = tree();
      if (snapshot == null) {
        handoff("선택한 앱을 연 뒤 계속해 주세요.");
        return;
      }
      if (snapshot.protectedScreen) {
        handoff("여기는 원장님이 직접 진행해 주세요.");
        return;
      }
      if (scenario == PhoneScenario.MAP) {
        for (var item : snapshot.items) {
          if (mapResults.size() >= 1600) break;
          if (!item.node.isVisibleToUser() || item.node.isEditable()) continue;
          String text = Objects.toString(item.node.getText(), "").trim();
          if (text.length() >= 2 && text.length() <= 100 && text.equals(PhoneGuard.redact(text)))
            mapResults.add(text);
        }
      }
      if (scenario == PhoneScenario.ROBOT && robotIssued) {
        if (snapshot.reports(robot)) finish(robot.success);
        else if (SystemClock.elapsedRealtime() - robotIssuedAt >= 18000)
          finish("버튼을 한 번 눌렀지만 청소기 상태를 확인하지 못했어요.");
        else schedule(650);
        return;
      }
      if (!guard.next()) {
        finish("40걸음에 도달했습니다.");
        return;
      }
      String original = snapshot.fingerprint;
      int epoch = generation;
      var observation =
          new JSONObject()
              .put("app", scenario.label)
              .put("nodes", snapshot.observation())
              .put("last", last);
      var request =
          new JSONObject()
              .put("op", "step")
              .put("run", run)
              .put("sequence", ++step)
              .put("observation", observation);
      if (jpeg != null && original.equals(imageScreen) && !snapshot.privateNumbers())
        request.put("jpeg", jpeg);
      jpeg = null;
      imageScreen = null;
      busy = true;
      PhoneDeviceClient api = client;
      worker.execute(
          () -> {
            try {
              JSONObject move = api.send(request);
              main.post(
                  () -> {
                    if (epoch != generation) return;
                    busy = false;
                    apply(original, move);
                  });
            } catch (Exception e) {
              main.post(
                  () -> {
                    if (epoch == generation) finish("시연 연결이 끝났습니다.");
                  });
            }
          });
    } catch (Exception e) {
      finish("현재 화면을 읽을 수 없습니다.");
    }
  }

  private void finish(String result) {
    if (run != null)
      result +=
          "\n"
              + step
              + "걸음 · "
              + ((SystemClock.elapsedRealtime() - startedAt) / 1000.0)
              + "초"
              + " · 토큰 입력 "
              + inputTokens
              + " / 출력 "
              + outputTokens
              + " / 캐시 읽기 "
              + cacheReads
              + " / 쓰기 "
              + cacheWrites;
    stop();
    if (!result.isEmpty()) Toast.makeText(this, result, Toast.LENGTH_LONG).show();
    PhoneDemoPlugin.publish(result);
  }

  private void apply(String expected, JSONObject move) {
    if (run == null) return;
    try {
      JSONObject usage = move.optJSONObject("usage");
      if (usage != null) {
        inputTokens += usage.optLong("input");
        outputTokens += usage.optLong("output");
        cacheReads += usage.optLong("read");
        cacheWrites += usage.optLong("write");
      }
      var screen = tree();
      if (screen == null || screen.protectedScreen) {
        handoff("현재 화면은 직접 확인해 주세요.");
        return;
      }
      if (!screen.fingerprint.equals(expected)) {
        last = "화면이 바뀌어 새로 확인합니다.";
        schedule(220);
        return;
      }
      String tool = move.getString("tool");
      JSONObject a = move.getJSONObject("args");
      if (scenario == PhoneScenario.ROBOT) {
        applyRobot(screen, tool, a);
        return;
      }
      switch (tool) {
        case "phone_done":
          if (scenario == PhoneScenario.CHAT) finish("보내기 승인 전에 끝났습니다. 보내지 않았어요.");
          else if (scenario == PhoneScenario.VIDEO && !videoSelected) finish("영상 재생을 확인하지 못했습니다.");
          else if (scenario == PhoneScenario.MAP
              && !PhoneGuard.observedPlaces(a.getString("result"), mapResults, task.target))
            finish("검색 결과에서 서로 다른 장소 세 곳을 확인하지 못했습니다.");
          else finish(PhoneGuard.redact(a.getString("result")));
          return;
        case "phone_screen":
          if (a.optBoolean("image")
              && scenario != PhoneScenario.CHAT
              && !screen.privateNumbers()
              && Build.VERSION.SDK_INT >= 34) {
            hold("글만으로 확인하기 어려워요. 현재 앱 화면을 확인할까요?", "미리보기", () -> capture(screen));
          } else {
            last = "글과 버튼 목록으로 확인해 주세요.";
            schedule(400);
          }
          return;
        case "phone_open_app":
          if (!scenario.label.equals(a.optString("name"))) {
            handoff("선택한 앱에서 진행해 주세요.");
            return;
          }
          launch();
          return;
        case "phone_back":
          performGlobalAction(GLOBAL_ACTION_BACK);
          break;
        case "phone_scroll":
          String direction = a.optString("dir");
          if (!direction.equals("up") && !direction.equals("down")) {
            handoff("스크롤 방향을 확인해 주세요.");
            return;
          }
          int action =
              direction.equals("up")
                  ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                  : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
          if (!screen.items.stream()
              .anyMatch(
                  i ->
                      i.node.isVisibleToUser()
                          && i.node.isScrollable()
                          && i.node.performAction(action))) last = "스크롤할 곳이 없습니다.";
          break;
        case "phone_tap":
        case "phone_type":
        case "phone_ask_approval":
          int index = a.getInt("node");
          if (index < 0 || index >= screen.items.size()) {
            last = "화면에 없는 버튼입니다.";
            break;
          }
          var item = screen.items.get(index);
          if (!item.node.isVisibleToUser() || !item.node.isEnabled()) {
            last = "사용할 수 없는 버튼입니다.";
            break;
          }
          if (tool.equals("phone_type")) {
            String value = a.getString("text");
            boolean allowed =
                scenario == PhoneScenario.CHAT
                    && item.node.isEditable()
                    && (item.search() && value.equals(task.target)
                        || screen.room && item.chatEditor() && value.equals(task.message));
            if (!allowed) {
              handoff("입력할 곳을 직접 확인해 주세요.");
              return;
            }
            Bundle b = new Bundle();
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
            last =
                item.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
                    ? "입력했습니다."
                    : "입력하지 못했습니다.";
          } else if (scenario == PhoneScenario.CHAT && PhoneTree.sendButton(item)) {
            if (!screen.inComposer() || !screen.composed) {
              handoff("보낼 방과 문장을 확인해 주세요.");
              return;
            }
            // 원장 결정 12/9: 「나와의 채팅」(본인 방 표시) 또는 인원 숫자가 보이는 단체방만. 1:1 대화(상대 한 명)는 보내지 않는다.
            if (!PhoneTask.sendableRoom(screen.members, screen.self)) {
              finish("「" + task.target + "」이 나와의 채팅이나 단체방인지 확인하지 못해 보내지 않았어요. 1:1 대화에는 보내지 않습니다.");
              return;
            }
            // 원장 결정 12-09: 승인 1회 후 코디가 누른다. 승인은 이 방·이 문장·이 버튼에만 묶인다.
            String target = SendApproval.target(task.target, screen.draft, expected, index);
            hold(
                SendApproval.card(task.target, screen.draft),
                "승인",
                () -> approve(target, index));
            edit.setVisibility(View.VISIBLE);
            guard.await(target);
            awaitingTap = true;
            return;
          } else if (tool.equals("phone_ask_approval")
              || PhoneGuard.finalAction(item.label + " " + item.id)) {
            handoff("이 버튼은 직접 확인해 주세요.");
            return;
          } else if (scenario == PhoneScenario.CHAT && task.roomLabel(item.label)) {
            // 이름이 정확히 같은 방이 하나일 때만 연다. 못 찾거나 비슷한 방이 여럿이면 보내지 않고 후보를 보인다.
            var labels = new java.util.ArrayList<String>();
            for (var other : screen.items)
              labels.add(
                  other.node.isVisibleToUser() && !other.node.isEditable() && !other.search()
                      ? other.label
                      : "");
            var pick = task.pickRoom(labels);
            if (!pick.unique()) {
              finish(task.roomNotice(pick));
              return;
            }
            last = screen.tapMatch(item) ? "방을 열었습니다." : "직접 눌러 주세요.";
          } else if (scenario == PhoneScenario.CHAT && item.search()
              || scenario == PhoneScenario.VIDEO
                  && !item.node.isEditable()
                  && !item.search()
                  && task.videoMatch(item.label)) {
            boolean clicked = screen.tapMatch(item);
            if (scenario == PhoneScenario.VIDEO && clicked) videoSelected = true;
            last = clicked ? "버튼을 눌렀습니다." : "직접 눌러 주세요.";
          } else {
            handoff("화면에서 직접 선택한 뒤 계속해 주세요.");
            return;
          }
          break;
        default:
          finish("동작을 확인할 수 없습니다.");
          return;
      }
      schedule(650);
    } catch (Exception e) {
      finish("동작을 확인할 수 없습니다.");
    }
  }

  /**
   * 비서실장 시연: 모델을 부르지 않고 기기 안 규칙(Delegation)으로 두 외부 비서에 차례대로 지시하고 답을 읽는다. 로그인·인증 화면은
   * PhoneTree 의 민감 화면 감지로 멈추고 원장에게 넘긴다.
   */
  private void delegate() {
    try {
      step++;
      if (delegation.steps > 450) {
        finish("비서실장 시연 시간이 지났어요.");
        return;
      }
      String pkg = delegation.currentPkg();
      if (pkg != null)
        scenario =
            pkg.equals(PhoneScenario.ASSIST_A.pkg) ? PhoneScenario.ASSIST_A : PhoneScenario.ASSIST_B;
      PhoneTree screen = pkg == null ? null : tree();
      var next =
          delegation.next(
              screen == null ? null : screen.delegationView(), SystemClock.elapsedRealtime());
      switch (next.act()) {
        case TYPE -> {
          Bundle b = new Bundle();
          b.putCharSequence(
              AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next.message());
          var editor = screen.delegateEditor.node;
          editor.performAction(AccessibilityNodeInfo.ACTION_CLICK);
          editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
          schedule(700);
          label.setText(scenario.label + " · 지시문을 넣었어요");
        }
        case SEND -> {
          boolean sent = screen.tapMatch(screen.delegateSend);
          schedule(1500);
          label.setText(scenario.label + (sent ? " · 보냈어요. 답을 기다려요" : " · 보내기를 다시 확인해요"));
        }
        case OPEN_NEXT -> {
          scenario =
              next.message().equals(PhoneScenario.ASSIST_A.pkg)
                  ? PhoneScenario.ASSIST_A
                  : PhoneScenario.ASSIST_B;
          launch();
          label.setText(scenario.label + " · 여는 중");
        }
        case HANDOFF -> {
          // 로그인·인증 화면은 녹화에 남기지 않는다. 인계하는 순간 녹화를 멈춘다.
          endRecording(DemoRecording.End.HANDOFF, 0);
          handoff(next.message());
        }
        case COMPARE -> compare();
        default -> {
          schedule(800);
          label.setText(scenario.label + " · 작업 중… " + step + "걸음");
        }
      }
    } catch (Exception e) {
      finish("비서실장 시연을 이어 가지 못했어요.");
    }
  }

  private void compare() throws JSONException {
    var results = delegation.results();
    delegation = null;
    if (results.size() < 2) {
      // 비서 하나에만 맡겼으면 비교 없이 받은 답을 그대로 보고한다(서버·모델 호출 없음).
      var only = results.isEmpty() ? null : results.get(0);
      Intent home = getPackageManager().getLaunchIntentForPackage(getPackageName());
      if (home != null) startActivity(home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      endRecording(DemoRecording.End.REPORT, 4000);
      finish(
          only == null
              ? "외부 비서의 답을 받지 못했어요."
              : "[" + scenario.label + " 답]\n" + only.answer() + "\n" + only.measure().line());
      return;
    }
    busy = true;
    label.setText("두 비서의 답을 비교하고 있어요");
    var answers = new JSONArray();
    var summary = new StringBuilder();
    var raw = new StringBuilder();
    for (var r : results) {
      String name = r.source().equals(ChiefOfStaff.SOURCES[0])
          ? PhoneScenario.ASSIST_A.label
          : PhoneScenario.ASSIST_B.label;
      answers.put(
          new JSONObject().put("source", r.source()).put("text", r.answer()).put("ok", r.ok()));
      summary
          .append(name)
          .append(r.ok() ? " · 답 받음 · " : " · 실패(" + r.answer() + ") · ")
          .append(r.millis() / 1000.0)
          .append("초\n  ")
          .append(r.measure().line())
          .append("\n");
      raw.append("[").append(name).append("]\n").append(r.answer()).append("\n\n");
    }
    var request = new JSONObject().put("op", "compare").put("run", run).put("answers", answers);
    int epoch = generation;
    PhoneDeviceClient api = client;
    String footer =
        "\n\n" + summary + "출처: 각 줄의 비서 이름 · 지시문 앞에 「[코디 위임]」 표시";
    worker.execute(
        () -> {
          String report;
          long[] used = new long[2];
          try {
            JSONObject response = api.send(request);
            JSONObject usage = response.optJSONObject("usage");
            if (usage != null) {
              used[0] = usage.optLong("input");
              used[1] = usage.optLong("output");
            }
            report =
                "[비서실장 보고]\n"
                    + ChiefOfStaff.localize(
                        response.getString("report"),
                        PhoneScenario.ASSIST_A.label,
                        PhoneScenario.ASSIST_B.label)
                    + footer;
          } catch (Exception e) {
            report = "[비서실장 보고] 비교를 받지 못해 받은 답을 그대로 드려요.\n\n" + raw + footer;
          }
          String done = report;
          main.post(
              () -> {
                if (epoch != generation) return;
                busy = false;
                inputTokens += used[0];
                outputTokens += used[1];
                // 보고 화면까지 영상에 담고 4초 뒤 멈춘다.
                endRecording(DemoRecording.End.REPORT, 4000);
                Intent home = getPackageManager().getLaunchIntentForPackage(getPackageName());
                if (home != null) startActivity(home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish(done);
              });
        });
  }

  private void applyRobot(PhoneTree screen, String tool, JSONObject args) {
    if (robot == null || !tool.equals("phone_tap")) {
      finish("ThinQ에서 청소기와 조작 버튼을 확인하지 못했어요.");
      return;
    }
    int index = args.optInt("node", -1);
    if (index < 0 || index >= screen.items.size()) {
      finish("ThinQ 화면이 바뀌었습니다.");
      return;
    }
    var item = screen.items.get(index);
    String label = screen.robotLabel(item);
    if (!item.node.isVisibleToUser() || !item.node.isEnabled()) {
      finish("버튼을 사용할 수 없습니다.");
      return;
    }
    var devices = screen.visibleRobots();
    boolean detail = screen.robotDetail();
    if (!detail && !robotSelected && devices.size() == 1 && devices.get(0) == item) {
      robotSelected = screen.tapMatch(item);
      if (robotSelected) schedule(800);
      else finish("로봇청소기를 열지 못했어요.");
      return;
    }
    if (detail && robot.controls.contains(label) && !robotIssued) {
      if (screen.reports(robot)) {
        finish("청소기가 이미 요청한 상태예요.");
        return;
      }
      robotIssued = true;
      robotIssuedAt = SystemClock.elapsedRealtime();
      if (item.node.isClickable() && item.node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        schedule(650);
      else finish("ThinQ에서 조작을 확인할 수 없어요.");
      return;
    }
    finish("교실 로봇청소기와 요청한 동작을 확인하지 못했어요.");
  }

  @android.annotation.TargetApi(34)
  private void capture(PhoneTree requested) {
    int epoch = generation;
    takeScreenshotOfWindow(
        requested.window,
        getMainExecutor(),
        new TakeScreenshotCallback() {
          public void onFailure(int code) {
            if (epoch == generation) handoff("화면 사진을 사용할 수 없습니다.");
          }

          public void onSuccess(ScreenshotResult result) {
            try (var buffer = result.getHardwareBuffer()) {
              if (epoch != generation) return;
              PhoneTree now = tree();
              if (now == null
                  || now.protectedScreen
                  || now.privateNumbers()
                  || !now.fingerprint.equals(requested.fingerprint)) {
                handoff("화면이 바뀌었습니다.");
                return;
              }
              var image =
                  android.graphics.Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
              if (image == null) {
                onFailure(0);
                return;
              }
              int width = image.getWidth(), height = image.getHeight();
              double scale = Math.min(1, 960.0 / Math.max(width, height));
              var small =
                  android.graphics.Bitmap.createScaledBitmap(
                          image,
                          Math.max(1, (int) (width * scale)),
                          Math.max(1, (int) (height * scale)),
                          true)
                      .copy(android.graphics.Bitmap.Config.ARGB_8888, false);
              var bytes = new java.io.ByteArrayOutputStream();
              if (!small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, bytes)
                  || bytes.size() > 240000) {
                onFailure(0);
                return;
              }
              preview = new android.widget.ImageView(PhoneDemoService.this);
              preview.setAdjustViewBounds(true);
              preview.setMaxHeight(getResources().getDisplayMetrics().heightPixels / 3);
              preview.setImageBitmap(small);
              panel.addView(preview, 0);
              hold(
                  "이 사진에 개인 정보가 없는지 확인해 주세요.",
                  "사진 사용",
                  () -> {
                    imageScreen = requested.fingerprint;
                    jpeg =
                        android.util.Base64.encodeToString(
                            bytes.toByteArray(), android.util.Base64.NO_WRAP);
                    schedule(100);
                  });
            } catch (Exception fail) {
              onFailure(0);
            }
          }
        });
  }

  private void approve(String requested, int index) {
    awaitingTap = false;
    try {
      PhoneTree current = tree();
      if (current == null
          || current.protectedScreen
          || !current.inComposer()
          || !current.composed
          || index >= current.items.size()
          || !PhoneTree.sendButton(current.items.get(index))
          || !guard.approve(
              SendApproval.target(
                  task.target, current.draft, current.fingerprint, index))) {
        // 방·문장·버튼 중 하나라도 달라졌다. 보내지 않고, 다음 관찰에서 새 승인을 받는다.
        handoff("보낼 방이나 문장이 바뀌었습니다. 보내지 않았어요. 다시 승인을 받을게요.");
        return;
      }
      if (!current.items.get(index).node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
        finish(SendApproval.result(task.target, false));
        return;
      }
      int epoch = generation;
      main.postDelayed(
          () -> {
            if (epoch != generation) return;
            boolean cleared;
            try {
              PhoneTree after = tree();
              cleared = after != null && !after.protectedScreen && after.draft.isEmpty();
            } catch (Exception e) {
              cleared = false;
            }
            finish(SendApproval.result(task.target, cleared));
          },
          800);
    } catch (Exception e) {
      finish(SendApproval.result(task.target, false));
    }
  }
}
