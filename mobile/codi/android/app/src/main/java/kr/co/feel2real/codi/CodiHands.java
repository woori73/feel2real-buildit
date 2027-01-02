package kr.co.feel2real.codi;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 코디 손: 코디 앱 안의 화면 조작(원장 2026-12-16 「도우미 코드를 코디 안에 넣기」). 별도 도우미 앱 없이 접근성 하나로 서버 명령을 받는다.
 *
 * <p>판단은 서버 두뇌가 하고, 여기는 화면 읽기·누르기·길게 누르기·밀기·끌어 옮기기·글 넣기·앱 열기만 한다. 사용자가 접근성에서 켠 동안만 돌고, 「내 폰 연결」에서 받은
 * 열쇠로만 서버에 붙는다. 코디 대화 화면과 따로 돌도록 별도 프로세스(:hands)에서 산다. 도우미(AGPL) 코드는 옮기지 않았다.
 */
public final class CodiHands extends AccessibilityService implements HandsSocket.Listener {
  /** 「내 폰 연결」이 새 열쇠를 저장했을 때 손에게 알리는 방송(코디 앱 안에서만). */
  static final String LINK_CHANGED = "kr.co.feel2real.codi.HANDS_LINK_CHANGED";
  private static final String LINK_FILE = "codi_hands_link.json";
  /** 켜져 있는 코디 손(게임 관전이 화면 사진을 찍을 때 쓴다). */
  private static volatile CodiHands live;

  private final ExecutorService work = Executors.newSingleThreadExecutor();
  /** 전용 웹 화면 일. 휴대폰 화면 일과 따로 줄을 서서 서로 기다리지 않는다. */
  private final ExecutorService webWork = Executors.newSingleThreadExecutor();
  private HandsWeb web;

  /** 비서 알림을 서버로 보낸다(같은 :hands 프로세스의 AssistantNoticeListener가 부른다). 손이 꺼져 있으면 false. */
  static boolean sendNotice(String json) {
    CodiHands hands = live;
    HandsSocket link = hands == null ? null : hands.socket;
    return link != null && link.send(json);
  }
  private HandsSocket socket;
  private BroadcastReceiver linkReceiver;
  private HandsShare share;
  /** 코디가 마지막으로 움직인 때·사람이 다른 앱을 마지막으로 누른 때(부팅 뒤 ms, 0 = 없음). 화면 내용은 남기지 않는다. */
  private volatile long codiActedAt;
  private volatile long userTouchedAt;
  private volatile long screenChangedAt;

  /** 연결 정보를 저장하고 손에게 알린다(코디 화면 프로세스에서 부른다). */
  static void saveLink(Context context, String url, String token) throws Exception {
    File file = new File(context.getFilesDir(), LINK_FILE);
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(HandsWire.saveLink(url, token).getBytes(StandardCharsets.UTF_8));
    }
    context.sendBroadcast(new Intent(LINK_CHANGED).setPackage(context.getPackageName()));
  }

  private String[] readLink() {
    return readLink(this);
  }

  private static String[] readLink(Context context) {
    try {
      File file = new File(context.getFilesDir(), LINK_FILE);
      if (!file.exists()) return null;
      return HandsWire.readLink(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    } catch (IOException unreadable) {
      return null;
    }
  }

  /**
   * 손이 쥔 연결 정보(주소·열쇠)가 있는가. 없으면 서버에 열쇠가 있어도(옛 코디 도우미 앱이 받은 열쇠) 손은 스스로 다시 붙지 못한다
   * → 화면은 「다시 연결 중」으로 기다리지 않고 바로 새 열쇠를 받아 손에 준다.
   */
  static boolean hasLink(Context context) {
    return readLink(context) != null;
  }

  @Override
  protected void onServiceConnected() {
    live = this;
    share = new HandsShare(this);
    if (web == null) {
      // 웹뷰 자료(쿠키)는 프로세스마다 따로 둬야 한다. 두 번째 연결이면 이미 정해져 있다.
      try {
        if (Build.VERSION.SDK_INT >= 28) android.webkit.WebView.setDataDirectorySuffix("hands");
      } catch (IllegalStateException already) {
        // 이 프로세스에서 이미 정함
      }
      web = new HandsWeb(this);
    }
    socket = new HandsSocket(this);
    linkReceiver = new BroadcastReceiver() {
      @Override
      public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        HandsShare s = share;
        if (HandsShare.PAUSE.equals(action) || HandsShare.RESUME.equals(action)) {
          if (s != null) s.set(HandsShare.PAUSE.equals(action));
        } else if (HandsRisk.ALLOW.equals(action)) {
          HandsRisk.allow(context, intent.getStringExtra(HandsRisk.ID), android.os.SystemClock.elapsedRealtime());
        } else openSocket();
      }
    };
    IntentFilter filter = new IntentFilter(LINK_CHANGED);
    filter.addAction(HandsShare.PAUSE);
    filter.addAction(HandsShare.RESUME);
    filter.addAction(HandsRisk.ALLOW);
    // 안드로이드 12 이하에서도 다른 앱이 「다시 공유」를 흉내 내지 못하게 코디 앱의 방송만 받는다.
    ContextCompat.registerReceiver(this, linkReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    openSocket();
    // 코디 길잡이로 「코디」를 켰으면 코디의 「내 폰 연결」로 스스로 돌아간다(사람이 뒤로가기를 찾지 않게).
    if (HandsGuideWatch.takeReturn(this)) {
      try {
        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(HelperLink.PHONE_LINK), this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      } catch (RuntimeException ignored) {
        // 못 열면 사람이 코디를 열면 된다
      }
    }
  }

  private void openSocket() {
    String[] link = readLink();
    if (link == null || socket == null) return;
    socket.open(link[0], link[1]);
  }

  @Override
  public boolean onUnbind(Intent intent) {
    stop();
    return super.onUnbind(intent);
  }

  @Override
  public void onDestroy() {
    stop();
    work.shutdownNow();
    webWork.shutdownNow();
    super.onDestroy();
  }

  private void stop() {
    if (live == this) live = null;
    if (socket != null) socket.close();
    socket = null;
    if (share != null) share.hide();
    if (web != null) web.close();
    if (linkReceiver != null) {
      try {
        unregisterReceiver(linkReceiver);
      } catch (IllegalArgumentException already) {
        // 이미 풀림
      }
      linkReceiver = null;
    }
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    // 화면을 지켜보지 않는다(읽기는 서버가 물을 때만). 사람이 다른 앱을 누른 「시각」만 적어 두어, 코디가 일하는 중에
    // 원장님이 화면을 만지면 서버가 바로 손을 뗀다(스카이다이브 영상에서 배움, 원장 2026-12-16).
    if (event == null) return;
    CharSequence pkg = event.getPackageName();
    long now = android.os.SystemClock.elapsedRealtime();
    if (HandsWire.userTouch(event.getEventType(), pkg == null ? null : pkg.toString(), getPackageName(), now, codiActedAt))
      userTouchedAt = now;
    if (HandsWire.screenChange(event.getEventType(), pkg == null ? null : pkg.toString(), getPackageName()))
      screenChangedAt = now;
  }

  @Override
  public void onInterrupt() {}

  @Override
  public void onText(String text) {
    HandsWire.Request request = HandsWire.parse(text);
    if (request == null) return;
    (HandsWeb.handles(request.method) ? webWork : work).execute(() -> {
      String reply;
      try {
        HandsShare s = share;
        if (s != null) {
          s.check(request.method);
          s.watched(request.method);
        }
        if (HandsWire.busy(request.method) && !HandsTake.human(request.params))
          sendBroadcast(new Intent(HandsWire.BUSY).setPackage(getPackageName()).addFlags(Intent.FLAG_RECEIVER_FOREGROUND));
        Object result = run(request.method, request.params);
        if (s != null && HandsShare.reads(request.method)) s.check(request.method);
        reply = HandsWire.ok(request.id, result);
      } catch (Exception failure) {
        String message = failure.getMessage();
        reply = HandsWire.error(request.id, message == null ? failure.getClass().getSimpleName() : message);
      }
      HandsSocket s = socket;
      if (s != null) s.send(reply);
    });
  }

  private Object run(String method, JSONObject params) throws Exception {
    if (HandsWeb.handles(method)) {
      HandsWeb pages = web;
      if (pages == null) throw new IllegalStateException("browser_closed");
      return pages.run(method, params);
    }
    boolean acts = HandsWire.acts(method);
    if (acts && HandsTake.human(params)) {
      userTouchedAt = android.os.SystemClock.elapsedRealtime();
      return act(method, params);
    }
    if (acts) codiActedAt = android.os.SystemClock.elapsedRealtime();
    try {
      return act(method, params);
    } finally {
      if (acts) codiActedAt = android.os.SystemClock.elapsedRealtime();
    }
  }

  private Object act(String method, JSONObject params) throws Exception {
    switch (method) {
      case "codi/a11y":
        return HandsWire.accessibility(true);
      case "state":
        return state();
      case "screenshot":
        return screenshot();
      case "take/frame":
        return takeFrame();
      case "take/wake":
        HandsTake.keepOn(this, true);
        return "ok";
      case "take/text":
        return takeText(HandsWire.inputText(params), params.optBoolean("clear", false));
      case "tap":
        if (params.optBoolean("inApp") && floatingOver(params.getInt("x"), params.getInt("y")))
          return clickBelow(params.getInt("x"), params.getInt("y"));
        return gesture(line(params.getInt("x"), params.getInt("y"), params.getInt("x"), params.getInt("y")), 60);
      case "swipe":
        return gesture(line(params.getInt("startX"), params.getInt("startY"), params.getInt("endX"), params.getInt("endY")),
            Math.max(50, params.optInt("duration", 300)));
      case "long_press": {
        int x = HandsGesture.coord(params.getInt("x")), y = HandsGesture.coord(params.getInt("y"));
        return gesture(line(x, y, x, y), HandsGesture.longPressMs(params.optInt("durationMs", 0)));
      }
      case "drag":
        // 홈 화면 아이콘 옮기기·폴더 만들기(원장 2026-12-18): 길게 눌러 들고 → 옮기고 → 놓을 자리에서 잠깐 머문 뒤 놓는다.
        return drag(HandsGesture.drag(params.getInt("startX"), params.getInt("startY"), params.getInt("endX"), params.getInt("endY"),
            params.optInt("holdMs", 0), params.optInt("moveMs", 0), params.optInt("endHoldMs", -1)));
      case "global":
        if (!performGlobalAction(params.getInt("action"))) throw new IllegalStateException("global_failed");
        return "ok";
      case "app":
        return launch(params.getString("package"));
      case "app/deep-link":
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(params.getString("deepLink"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return "ok";
      case "keyboard/input":
        return input(HandsWire.inputText(params), params.optBoolean("clear", true));
      case "keyboard/input_focused":
        return inputFocused(params);
      case "keyboard/focus_at":
        return focusAt(params);
      case "button/send_approved":
        return approvedSend(params);
      case "keyboard/enter":
        return enter();
      case "packages":
        return packages();
      case "codi/risk":
        return HandsRisk.show(this, params.getString("kind"), params.getString("id")) ? "ok" : "unknown_kind";
      case "codi/risk_allowed":
        return HandsRisk.allowed(params.getString("id"), android.os.SystemClock.elapsedRealtime()) ? "allowed" : "waiting";
      default:
        throw new IllegalArgumentException("unknown_method " + method);
    }
  }

  // ---------- 읽기 ----------

  /**
   * 조작할 창. 분할화면·떠 있는 창에서는 마지막에 만진 창과 글을 쓰는 창이 다를 수 있어(2026-12-21 빅스비에 커서가 있는데 옆 앱이 잡힘),
   * 키보드가 열려 있으면 입력 커서가 있는 창을 먼저 고른다. 없으면 안드로이드가 알려 주는 활성 창.
   */
  private AccessibilityNodeInfo frontRoot() {
    AccessibilityNodeInfo active = getRootInActiveWindow();
    if (!keyboardVisible()) return active;
    try {
      for (AccessibilityWindowInfo window : getWindows()) {
        if (!HandsWire.typingWindow(window.getType(), window.isFocused())) continue;
        AccessibilityNodeInfo root = window.getRoot();
        AccessibilityNodeInfo field = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (field != null && textInput(field) && field.isFocused()) return root;
      }
    } catch (RuntimeException ignored) {
      // 창 목록을 못 읽으면 활성 창만 본다
    }
    return active;
  }

  private JSONObject state() throws Exception {
    AccessibilityNodeInfo root = frontRoot();
    if (root == null) throw new IllegalStateException("no_active_window");
    String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
    int[] size = screenSize();
    long now = android.os.SystemClock.elapsedRealtime();
    AccessibilityNodeInfo focused = focusedInput(root, pkg);
    JSONObject state = HandsWire.focusedState(
        HandsWire.state(HandsWire.tree(copy(root, 0)), label(pkg), HandsWire.toServer(pkg, getPackageName()), keyboardVisible(), size[0], size[1]),
        focused == null ? null : copy(focused, 60));
    return HandsWire.changed(HandsWire.touched(state, HandsWire.msAgo(now, userTouchedAt),
        HandsWire.msAgo(now, codiActedAt)), HandsWire.msAgo(now, screenChangedAt));
  }

  private static HandsWire.Node copy(AccessibilityNodeInfo info, int depth) {
    HandsWire.Node node = new HandsWire.Node();
    node.className = text(info.getClassName());
    node.text = text(info.getText());
    node.description = text(info.getContentDescription());
    node.resourceId = info.getViewIdResourceName() == null ? "" : info.getViewIdResourceName();
    if (Build.VERSION.SDK_INT >= 26) {
      node.hint = text(info.getHintText());
      if (info.isShowingHintText()) node.text = "";
    }
    Rect box = new Rect();
    info.getBoundsInScreen(box);
    node.left = box.left;
    node.top = box.top;
    node.right = box.right;
    node.bottom = box.bottom;
    node.clickable = info.isClickable();
    node.longClickable = info.isLongClickable();
    node.editable = info.isEditable();
    node.focusable = info.isFocusable();
    node.focused = info.isFocused();
    node.supportsSetText = supportsSetText(info);
    node.scrollable = info.isScrollable();
    node.password = sensitiveInputType(info);
    if (node.password) node.text = "";
    node.visible = info.isVisibleToUser();
    if (depth < 60) {
      for (int i = 0; i < info.getChildCount(); i++) {
        AccessibilityNodeInfo child = info.getChild(i);
        if (child != null) node.children.add(copy(child, depth + 1));
      }
    }
    return node;
  }

  private static String text(CharSequence value) {
    return value == null ? "" : value.toString();
  }

  private String label(String pkg) {
    try {
      PackageManager pm = getPackageManager();
      ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
      return pm.getApplicationLabel(info).toString();
    } catch (PackageManager.NameNotFoundException | RuntimeException unknown) {
      return pkg;
    }
  }

  private boolean keyboardVisible() {
    try {
      for (AccessibilityWindowInfo window : getWindows())
        if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return true;
    } catch (RuntimeException ignored) {
      // 창 목록을 못 읽으면 없다고 본다
    }
    return false;
  }

  @SuppressWarnings("deprecation")
  private int[] screenSize() {
    DisplayMetrics metrics = new DisplayMetrics();
    WindowManager windows = (WindowManager) getSystemService(WINDOW_SERVICE);
    windows.getDefaultDisplay().getRealMetrics(metrics);
    return new int[] {metrics.widthPixels, metrics.heightPixels};
  }

  /** 코디 손이 방금(ms 안에) 화면을 움직였는가. 주제별 앱 옮기기가 사람 손인지 코디 손인지 가린다. */
  static boolean actedWithin(long ms) {
    CodiHands hands = live;
    if (hands == null || hands.codiActedAt <= 0) return false;
    return android.os.SystemClock.elapsedRealtime() - hands.codiActedAt <= ms;
  }

  /** 코디 손이 켜져 있어 화면을 볼 수 있는지. */
  static boolean canSee() {
    return live != null && Build.VERSION.SDK_INT >= 30;
  }

  /** 게임 관전용 화면 사진(긴 변 GameWatch.LONG_EDGE 이하 JPEG). 못 찍으면 null. 작업 스레드에서 부른다. */
  static byte[] gameShot() {
    CodiHands hands = live;
    if (hands == null || Build.VERSION.SDK_INT < 30) return null;
    HandsShare s = hands.share;
    if (s != null && s.paused()) return null; // 사용자가 화면 공유를 멈춤
    try {
      Bitmap full = hands.capture();
      int[] size = GameWatch.scaled(full.getWidth(), full.getHeight(), GameWatch.LONG_EDGE);
      Bitmap small = size[0] == full.getWidth() ? full : Bitmap.createScaledBitmap(full, size[0], size[1], true);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      small.compress(Bitmap.CompressFormat.JPEG, 70, out);
      return out.toByteArray();
    } catch (Exception failed) {
      return null;
    }
  }

  private String screenshot() throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    capture().compress(Bitmap.CompressFormat.JPEG, 85, out);
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
  }

  /** 이어받기 화면 한 장. 화면이 꺼져 있으면 사진 없이 상태만 준다. */
  private JSONObject takeFrame() throws Exception {
    String state = HandsTake.state(this);
    int[] size = screenSize();
    if ("off".equals(state)) return HandsTake.frame(state, size[0], size[1], null);
    HandsTake.keepOn(this, false);
    return HandsTake.frame(state, size[0], size[1], HandsTake.jpeg(capture(), 60));
  }

  /** 주인이 이어받기 화면에서 직접 친 글. 비밀번호 칸은 통째로 바꾸고 다시 읽지도 붙여넣지도 않는다(클립보드에 남지 않게). */
  private String takeText(String text, boolean clear) throws InterruptedException {
    userTouchedAt = android.os.SystemClock.elapsedRealtime();
    AccessibilityNodeInfo field = inputField();
    if (field == null) throw new IllegalStateException("no_focused_input");
    if (!sensitiveInputType(field)) return setInput(field, text, clear, false);
    Bundle args = new Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
    if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) throw new IllegalStateException("input_refused");
    return "ok";
  }

  private Bitmap capture() throws Exception {
    if (Build.VERSION.SDK_INT < 30) throw new IllegalStateException("screenshot_unsupported");
    AtomicReference<Bitmap> picture = new AtomicReference<>();
    AtomicReference<String> failed = new AtomicReference<>();
    CountDownLatch done = new CountDownLatch(1);
    takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
      @Override
      public void onSuccess(ScreenshotResult result) {
        Bitmap hardware = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
        if (hardware != null) picture.set(hardware.copy(Bitmap.Config.ARGB_8888, false));
        result.getHardwareBuffer().close();
        done.countDown();
      }

      @Override
      public void onFailure(int errorCode) {
        failed.set("screenshot_failed " + errorCode);
        done.countDown();
      }
    });
    if (!done.await(8, TimeUnit.SECONDS)) throw new IllegalStateException("screenshot_timeout");
    if (picture.get() == null) throw new IllegalStateException(failed.get() == null ? "screenshot_failed" : failed.get());
    return picture.get();
  }

  private JSONArray packages() throws Exception {
    PackageManager pm = getPackageManager();
    List<ResolveInfo> apps = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    JSONArray out = new JSONArray();
    for (ResolveInfo app : apps)
      out.put(HandsWire.app(HandsWire.toServer(app.activityInfo.packageName, getPackageName()), text(app.loadLabel(pm))));
    return out;
  }

  // ---------- 조작 ----------

  private static Path line(int x1, int y1, int x2, int y2) {
    Path path = new Path();
    path.moveTo(Math.max(0, x1), Math.max(0, y1));
    path.lineTo(Math.max(0, x2), Math.max(0, y2));
    return path;
  }

  /** 앞 앱 위에 떠 있는 작은 창(영상 작은 창·코디 동그라미)이 그 자리를 덮고 있는가. */
  private boolean floatingOver(int x, int y) {
    AccessibilityNodeInfo root = frontRoot();
    if (root == null) return false;
    int[] size = screenSize();
    try {
      List<AccessibilityWindowInfo> windows = getWindows();
      int front = Integer.MAX_VALUE;
      for (AccessibilityWindowInfo window : windows) if (window.getId() == root.getWindowId()) front = window.getLayer();
      for (AccessibilityWindowInfo window : windows) {
        Rect box = new Rect();
        window.getBoundsInScreen(box);
        if (window.getId() != root.getWindowId() && window.getLayer() > front
            && HandsWire.floatsOver(window.getType(), new int[] {box.left, box.top, box.right, box.bottom}, x, y, size[0], size[1]))
          return true;
      }
    } catch (RuntimeException ignored) {
      // 창 목록을 못 읽으면 덮은 창이 없다고 본다
    }
    return false;
  }

  /** 덮은 창 아래의 단추를 손가락 대신 직접 누른다. 없거나 거절되면 덮은 창을 잘못 누르지 않고 가려졌다고 알린다. */
  private String clickBelow(int x, int y) {
    AccessibilityNodeInfo node = clickableAt(frontRoot(), x, y, 0);
    if (node == null || !node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) throw new IllegalStateException("covered");
    return "ok";
  }

  /** 그 자리에서 가장 위에 그려진 누르는 요소. */
  private static AccessibilityNodeInfo clickableAt(AccessibilityNodeInfo node, int x, int y, int depth) {
    if (node == null || depth > 60) return null;
    for (int i = node.getChildCount() - 1; i >= 0; i--) {
      AccessibilityNodeInfo found = clickableAt(node.getChild(i), x, y, depth + 1);
      if (found != null) return found;
    }
    Rect box = new Rect();
    node.getBoundsInScreen(box);
    return node.isVisibleToUser() && node.isEnabled() && node.isClickable() && box.contains(x, y) ? node : null;
  }

  private String gesture(Path path, long durationMs) throws Exception {
    dispatch(new GestureDescription.Builder()
        .addStroke(new GestureDescription.StrokeDescription(path, 0, durationMs)).build(), durationMs);
    return "ok";
  }

  /** 손가락을 한 번도 떼지 않는 한 줄로 그린다(머무는 토막은 제자리에서 몇 픽셀씩 오감). */
  private String drag(List<HandsGesture.Segment> plan) throws Exception {
    HandsGesture.Trace trace = HandsGesture.trace(plan);
    Path path = new Path();
    int[] first = trace.points.get(0);
    path.moveTo(first[0], first[1]);
    for (int i = 1; i < trace.points.size(); i++) path.lineTo(trace.points.get(i)[0], trace.points.get(i)[1]);
    return gesture(path, trace.durationMs);
  }

  private void dispatch(GestureDescription gesture, long durationMs) throws Exception {
    AtomicBoolean ok = new AtomicBoolean(false);
    CountDownLatch done = new CountDownLatch(1);
    boolean sent = dispatchGesture(gesture, new GestureResultCallback() {
      @Override
      public void onCompleted(GestureDescription g) {
        ok.set(true);
        done.countDown();
      }

      @Override
      public void onCancelled(GestureDescription g) {
        done.countDown();
      }
    }, null);
    if (!sent) throw new IllegalStateException("gesture_refused");
    if (!done.await(durationMs + 5000, TimeUnit.MILLISECONDS) || !ok.get()) throw new IllegalStateException("gesture_cancelled");
  }

  private String launch(String pkg) {
    Intent intent = getPackageManager().getLaunchIntentForPackage(HandsWire.fromServer(pkg, getPackageName()));
    if (intent == null) throw new IllegalArgumentException("app_not_found " + pkg);
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    return "ok";
  }

  private String input(String text, boolean clear) throws InterruptedException {
    AccessibilityNodeInfo field = inputField();
    if (field == null) throw new IllegalStateException("no_focused_input");
    return setInput(field, text, clear, false);
  }

  /** 글 바꾸기를 받은 앱이 화면에 늦게 보여 주는 동안 기다린다(바뀌면 바로 끝). 기다리지 않으면 같은 글을 한 번 더 붙여 넣는다. */
  private static void awaitText(AccessibilityNodeInfo field, String before, String want) throws InterruptedException {
    field.refresh();
    for (int waited = 0; waited < 900 && HandsWire.needsPaste(true, before, shown(field), want); waited += 100) {
      Thread.sleep(100);
      field.refresh();
    }
  }

  private String setInput(AccessibilityNodeInfo field, String text, boolean clear, boolean strict) throws InterruptedException {
    String before = shown(field);
    String want = HandsWire.typed(before, text, clear);
    Bundle args = new Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, want);
    boolean set = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    if (set) awaitText(field, before, want);
    else field.refresh();
    if (!HandsWire.needsPaste(set, before, shown(field), want)) return "ok";
    // 엄격 입력 경로는 포커스가 달라지면 붙여넣기를 하지 않는다.
    if (strict && (!field.refresh() || !field.isFocused() || !safeInput(field)))
      throw new IllegalStateException("no_focused_input");
    // 글 바꾸기를 받지 않는 입력칸(빅스비 등): 클립보드에 넣고 붙여넣기
    android.content.ClipboardManager clip = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
    if (clip == null) throw new IllegalStateException("input_refused");
    clip.setPrimaryClip(android.content.ClipData.newPlainText("코디 입력", clear ? text : want));
    if (!strict) field.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
    if (clear && !before.isEmpty()) {
      Bundle all = new Bundle();
      all.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0);
      all.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, before.length());
      field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, all);
    }
    if (strict && (!field.refresh() || !field.isFocused() || !safeInput(field)))
      throw new IllegalStateException("no_focused_input");
    if (!field.performAction(AccessibilityNodeInfo.ACTION_PASTE)) throw new IllegalStateException("input_refused");
    Thread.sleep(300);
    // 늦게 들어간 글 뒤에 붙여넣기까지 됐으면 한 번만 남긴다
    if (field.refresh() && HandsWire.doubled(shown(field), want)
        && !field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) throw new IllegalStateException("input_refused");
    return "ok";
  }

  /** 지금 입력칸에서 키보드 실행 키(엔터)를 누른다(안드로이드 11+). 블로그 주소 끝 엔터로 링크를 만든다. */
  /** 키보드에 ↵ 키가 보이면 그 키를 손가락으로 누르고(웹 편집기도 받음), 없으면 입력칸에 IME 엔터 명령을 보낸다. */
  private String enter() throws Exception {
    AccessibilityNodeInfo key = keyboardEnterKey();
    if (key != null) {
      AccessibilityNodeInfo field = inputField();
      String before = field == null ? null : text(field.getText());
      // 손가락 동작은 삼성 키보드에서 「5」로 들어갔다(블로그 2-③ 2026-12-19): 먼저 화면 읽기(TalkBack)처럼 키를 클릭한다.
      boolean clicked = key.performAction(AccessibilityNodeInfo.ACTION_CLICK);
      if (!clicked) {
        android.graphics.Rect box = new android.graphics.Rect();
        key.getBoundsInScreen(box);
        gesture(line(box.centerX(), box.centerY(), box.centerX(), box.centerY()), 60);
      }
      String how = clicked ? "ok:click" : "ok:key";
      // 엔터 대신 다른 글자가 들어갔는지 본다(웹 편집기가 글을 알려 줄 때만 알 수 있음). 들어갔으면 키보드 없이 잘라 낸다.
      if (field != null && before != null) {
        Thread.sleep(400);
        field.refresh();
        String after = text(field.getText());
        String added = HandsGesture.addedText(before, after);
        if (!added.isEmpty()) {
          if (cutStray(field, before, after)) return "ok:cleaned";
          return "typed:" + (added.length() > 8 ? added.substring(0, 8) : added);
        }
      }
      return how;
    }
    if (Build.VERSION.SDK_INT < 30) throw new IllegalStateException("enter_unsupported");
    AccessibilityNodeInfo field = inputField();
    if (field == null) throw new IllegalStateException("no_focused_input");
    if (!field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()))
      throw new IllegalStateException("enter_refused");
    return "ok:ime";
  }

  /** 끼어든 글자만 골라(선택) 잘라 낸다. 키보드 키를 누르지 않는다. 지워졌으면 true. */
  private static boolean cutStray(AccessibilityNodeInfo field, String before, String after) {
    int[] range = HandsGesture.strayRange(before, after);
    if (range == null) return false;
    try {
      Bundle pick = new Bundle();
      pick.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, range[0]);
      pick.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, range[1]);
      if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, pick)) return false;
      if (!field.performAction(AccessibilityNodeInfo.ACTION_CUT)) return false;
      Thread.sleep(300);
      field.refresh();
      // 끼어든 글자만 빠졌는지(원고가 더 지워지지 않았는지) 그대로 비교한다.
      String expected = after.substring(0, range[0]) + after.substring(range[1]);
      return expected.equals(text(field.getText()));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    } catch (RuntimeException e) {
      return false;
    }
  }

  private AccessibilityNodeInfo keyboardEnterKey() {
    try {
      for (AccessibilityWindowInfo window : getWindows()) {
        if (window.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
        android.graphics.Rect area = new android.graphics.Rect();
        window.getBoundsInScreen(area);
        AccessibilityNodeInfo found = enterKeyIn(window.getRoot(), 0,
            new int[] {area.left, area.top, area.right, area.bottom});
        if (found != null) return found;
      }
    } catch (RuntimeException ignored) {
      // 키보드 창을 못 읽으면 IME 엔터로 간다
    }
    return null;
  }

  private static AccessibilityNodeInfo enterKeyIn(AccessibilityNodeInfo node, int depth, int[] keyboard) {
    if (node == null || depth > 30) return null;
    if (node.isVisibleToUser()
        && (HandsGesture.enterKey(text(node.getContentDescription())) || HandsGesture.enterKey(text(node.getText())))) {
      android.graphics.Rect box = new android.graphics.Rect();
      node.getBoundsInScreen(box);
      if (HandsGesture.enterKeyBox(new int[] {box.left, box.top, box.right, box.bottom}, keyboard)) return node;
    }
    for (int i = 0; i < node.getChildCount(); i++) {
      AccessibilityNodeInfo found = enterKeyIn(node.getChild(i), depth + 1, keyboard);
      if (found != null) return found;
    }
    return null;
  }

  private static String shown(AccessibilityNodeInfo field) {
    return Build.VERSION.SDK_INT >= 26 && field.isShowingHintText() ? "" : text(field.getText());
  }

  private static boolean supportsSetText(AccessibilityNodeInfo n) {
    if (n == null) return false;
    for (AccessibilityNodeInfo.AccessibilityAction action : n.getActionList())
      if (action.getId() == AccessibilityNodeInfo.ACTION_SET_TEXT) return true;
    return false;
  }

  private static boolean sensitiveInputType(AccessibilityNodeInfo n) {
    if (n.isPassword()) return true;
    int kind = n.getInputType() & android.text.InputType.TYPE_MASK_CLASS;
    int v = n.getInputType() & android.text.InputType.TYPE_MASK_VARIATION;
    return (kind == android.text.InputType.TYPE_CLASS_TEXT
        && (v == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            || v == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            || v == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        || (kind == android.text.InputType.TYPE_CLASS_NUMBER && v == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
  }

  private static boolean textInput(AccessibilityNodeInfo n) {
    return n != null && n.isVisibleToUser() && (n.isEditable() || (n.isFocusable() && supportsSetText(n)));
  }

  private static boolean safeInput(AccessibilityNodeInfo n) {
    if (!textInput(n) || !n.isEnabled() || sensitiveInputType(n)) return false;
    String hint = Build.VERSION.SDK_INT >= 26 ? text(n.getHintText()) : "";
    String metadata = (hint + " " + text(n.getContentDescription()) + " " + text(n.getViewIdResourceName())
        + " " + text(n.getText())).replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
    return !java.util.regex.Pattern.compile("비밀\\s*번호|패스\\s*워드|암호|인증\\s*번호|주민\\s*(등록)?\\s*번호|카드\\s*번호|보안\\s*카드|아이디|이메일|\\b(password|passwd|passcode|pin|otp|cvc|cvv|username|login|email|user id)\\b")
        .matcher(metadata).find();
  }

  private static boolean samePackage(AccessibilityNodeInfo node, String pkg) {
    return node != null && !pkg.isEmpty() && pkg.equals(text(node.getPackageName()));
  }

  /** 실제 입력 초점만 찾는다. 키보드/다른 앱의 창이나 첫 입력칸으로 추측하지 않는다. */
  private AccessibilityNodeInfo focusedInput(AccessibilityNodeInfo root, String pkg) {
    AccessibilityNodeInfo field = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    if (samePackage(field, pkg) && textInput(field) && field.isFocused()) return field;
    try {
      for (AccessibilityWindowInfo window : getWindows()) {
        if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
        AccessibilityNodeInfo r = window.getRoot();
        if (!samePackage(r, pkg)) continue;
        AccessibilityNodeInfo f = r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (samePackage(f, pkg) && textInput(f) && f.isFocused()) return f;
      }
    } catch (RuntimeException ignored) {}
    return null;
  }

  private static void collectInputs(AccessibilityNodeInfo node, String pkg, java.util.List<AccessibilityNodeInfo> out, int depth) {
    if (node == null || depth > 60 || !samePackage(node, pkg)) return;
    if (textInput(node)) out.add(node);
    for (int i = 0; i < node.getChildCount(); i++) collectInputs(node.getChild(i), pkg, out, depth + 1);
  }

  private static Rect bounds(AccessibilityNodeInfo n) {
    Rect b = new Rect();
    n.getBoundsInScreen(b);
    return b;
  }

  private static boolean sameInput(AccessibilityNodeInfo a, AccessibilityNodeInfo b) {
    return bounds(a).equals(bounds(b)) && text(a.getClassName()).equals(text(b.getClassName()))
        && text(a.getViewIdResourceName()).equals(text(b.getViewIdResourceName()));
  }

  private String inputFocused(JSONObject params) throws Exception {
    if (!keyboardVisible()) throw new IllegalStateException("keyboard_not_open");
    AccessibilityNodeInfo root = frontRoot();
    String pkg = params.getString("package");
    if (!samePackage(root, pkg)) throw new IllegalStateException("no_focused_input");
    AccessibilityNodeInfo field = focusedInput(root, pkg);
    if (field == null || !safeInput(field)) throw new IllegalStateException("no_focused_input");
    java.util.List<AccessibilityNodeInfo> fields = new java.util.ArrayList<>();
    collectInputs(root, pkg, fields, 0);
    int same = 0;
    for (AccessibilityNodeInfo each : fields) if (sameInput(each, field)) same++;
    if (!HandsWire.inputTarget(fields.size(), same, params.optBoolean("chosen", false)))
      throw new IllegalStateException("node_required");
    Rect expected = new Rect(params.getInt("left"), params.getInt("top"), params.getInt("right"), params.getInt("bottom"));
    String cls = text(field.getClassName());
    String shortClass = cls.substring(cls.lastIndexOf('.') + 1);
    if (!expected.equals(bounds(field)) || !shortClass.equals(params.getString("type"))
        || !text(field.getViewIdResourceName()).equals(params.getString("resourceId")))
      throw new IllegalStateException("no_focused_input");
    return setInput(field, HandsWire.inputText(params), true, true);
  }

  /** 사진의 좌표는 기기가 확인한 실제 입력 요소를 선택하는 데만 쓴다. 일반 버튼에 손가락 동작을 보내지 않는다. */
  private String focusAt(JSONObject params) throws Exception {
    AccessibilityNodeInfo root = frontRoot();
    String pkg = params.getString("package");
    if (!samePackage(root, pkg)) throw new IllegalStateException("no_focused_input");
    int x = params.getInt("x"), y = params.getInt("y");
    java.util.List<AccessibilityNodeInfo> fields = new java.util.ArrayList<>();
    collectInputs(root, pkg, fields, 0);
    AccessibilityNodeInfo hit = null;
    for (AccessibilityNodeInfo field : fields) {
      if (!bounds(field).contains(x, y)) continue;
      if (hit != null || !safeInput(field)) throw new IllegalStateException("no_focused_input");
      hit = field;
    }
    if (hit == null || !hit.refresh() || !safeInput(hit) || !bounds(hit).contains(x, y)
        || !samePackage(frontRoot(), pkg))
      throw new IllegalStateException("no_focused_input");
    boolean focused = hit.isFocused() || hit.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
    if (!keyboardVisible() && hit.isClickable() && hit.refresh() && safeInput(hit))
      focused = hit.performAction(AccessibilityNodeInfo.ACTION_CLICK) || focused;
    if (!focused) throw new IllegalStateException("no_focused_input");
    return "ok";
  }

  /** 서버가 확인한 글과 단추일 때만 한 번 누른다. Never synthesize a coordinate tap. */
  private String approvedSend(JSONObject params) throws Exception {
    String pkg = params.getString("package"), draft = params.getString("draft");
    AccessibilityNodeInfo root = frontRoot();
    if (!samePackage(root, pkg)) throw new IllegalStateException("screen_changed");
    java.util.List<AccessibilityNodeInfo> fields = new java.util.ArrayList<>();
    collectInputs(root, pkg, fields, 0);
    if (fields.size() != 1 || !safeInput(fields.get(0))
        || !shown(fields.get(0)).replaceAll("\\s+", " ").trim().equals(draft))
      throw new IllegalStateException("screen_changed");
    Rect box = new Rect(params.getInt("left"), params.getInt("top"), params.getInt("right"), params.getInt("bottom"));
    String label = params.getString("label"), resource = params.getString("resourceId");
    if (!HandsWire.sendLabel(label))
      throw new IllegalStateException("screen_changed");
    java.util.List<AccessibilityNodeInfo> buttons = new java.util.ArrayList<>();
    collectSend(root, pkg, box, resource, label, buttons, 0);
    if (buttons.size() != 1) throw new IllegalStateException("screen_changed");
    AccessibilityNodeInfo button = buttons.get(0);
    if (!button.refresh() || !sendMatches(button, pkg, box, resource, label)
        || !fields.get(0).refresh() || !safeInput(fields.get(0))
        || !shown(fields.get(0)).replaceAll("\\s+", " ").trim().equals(draft)
        || !samePackage(frontRoot(), pkg)
        || !button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
      throw new IllegalStateException("screen_changed");
    return "ok";
  }

  private static boolean sendMatches(AccessibilityNodeInfo n, String pkg, Rect box, String resource, String label) {
    if (!samePackage(n, pkg) || !n.isVisibleToUser() || !n.isEnabled() || !n.isClickable() || textInput(n)
        || !bounds(n).equals(box) || !text(n.getViewIdResourceName()).equals(resource)) return false;
    String own = text(n.getText()).trim(), description = text(n.getContentDescription()).trim();
    String visible = HandsWire.buttonText(own, description, own.isEmpty() && description.isEmpty() ? innerText(n) : java.util.List.of());
    return label.equals(visible) || (visible.isEmpty() && "전송".equals(label)
        && resource.matches("(?i).*(?:/|:)(?:send|send_button|button_send|btn_send|send_message|send_btn)$"));
  }

  /** 단추 안쪽 글(제미나이처럼 단추 자체에는 글이 없을 때). 안에 또 눌리는 것이 있으면 그 글은 뺀다. */
  private static java.util.List<String> innerText(AccessibilityNodeInfo n) {
    java.util.List<String> out = new java.util.ArrayList<>();
    for (int i = 0; i < n.getChildCount(); i++) {
      AccessibilityNodeInfo child = n.getChild(i);
      if (child == null || child.isClickable() || !child.isVisibleToUser()) continue;
      String own = HandsWire.buttonText(text(child.getText()).trim(), text(child.getContentDescription()).trim(), java.util.List.of());
      if (own.isEmpty()) out.addAll(innerText(child)); else out.add(own);
    }
    return out;
  }

  private static void collectSend(AccessibilityNodeInfo n, String pkg, Rect box, String resource, String label,
      java.util.List<AccessibilityNodeInfo> out, int depth) {
    if (!samePackage(n, pkg) || depth > 60) return;
    if (sendMatches(n, pkg, box, resource, label)) out.add(n);
    for (int i = 0; i < n.getChildCount(); i++) collectSend(n.getChild(i), pkg, box, resource, label, out, depth + 1);
  }

  /** 입력칸 찾기: 앞 창의 입력 초점 → 다른 창(키보드 제외)의 입력 초점 → 보이는 첫 입력칸. */
  private AccessibilityNodeInfo inputField() {
    AccessibilityNodeInfo root = frontRoot();
    AccessibilityNodeInfo field = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    if (field != null && field.isEditable()) return field;
    try {
      for (AccessibilityWindowInfo window : getWindows()) {
        if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
        AccessibilityNodeInfo r = window.getRoot();
        AccessibilityNodeInfo f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f != null && f.isEditable()) return f;
      }
    } catch (RuntimeException ignored) {
      // 창 목록을 못 읽으면 앞 창만 본다
    }
    return root == null ? null : firstEditable(root);
  }

  private static AccessibilityNodeInfo firstEditable(AccessibilityNodeInfo node) {
    if (node == null) return null;
    if (node.isEditable() && node.isVisibleToUser()) return node;
    for (int i = 0; i < node.getChildCount(); i++) {
      AccessibilityNodeInfo found = firstEditable(node.getChild(i));
      if (found != null) return found;
    }
    return null;
  }
}
