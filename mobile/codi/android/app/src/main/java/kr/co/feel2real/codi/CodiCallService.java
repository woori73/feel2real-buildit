package kr.co.feel2real.codi;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import com.getcapacitor.community.speechrecognition.SpeechRecognition;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * 코디 통화 중 표시(포그라운드 서비스). 전화 버튼으로 통화를 켠 동안만 돈다.
 *
 * <ul>
 *   <li>「코디 통화 중」 알림과 「끝내기」: 다른 앱으로 가도 마이크·소리·웹뷰의 대화 루프가 이어진다(Android 14 마이크 규칙).
 *   <li>떠 있는 코디(다른 앱 위에 표시 권한이 있을 때): 처음에는 오른쪽 가장자리에 작은 얼굴 하나만 접혀 있다(다른 앱 내용을 가리지
 *       않게, 2026-12-13). 얼굴을 누르면 펼쳐져 「코디 열기」로 돌아가고, 「끝내기」로 끊고, 「화면 보여주기」로 지금 화면을
 *       한 장만 코디 대화에 붙인다. 화면 공유 동의는 통화마다 한 번 묻고, 통화가 끝나면 놓는다.
 * </ul>
 */
public final class CodiCallService extends Service {
  /** 웹 화면(코디 대화)에 알리는 통로. 플러그인이 붙인다. */
  interface Listener {
    void hangUp();

    /** 알림·떠 있는 코디의 「말 보내기」: 지금 듣는 차례를 끝내 받아쓰고 보낸다. */
    void sendTurn();

    void screen(String jpegBase64);

    void ended();
  }

  static final String ACTION_START = "kr.co.feel2real.codi.CALL_START";
  static final String ACTION_HANG_UP = "kr.co.feel2real.codi.CALL_HANG_UP";
  static final String ACTION_SHOW_SCREEN = "kr.co.feel2real.codi.CALL_SHOW_SCREEN";
  static final String ACTION_SEND_TURN = "kr.co.feel2real.codi.CALL_SEND_TURN";
  private static final int NOTIFICATION_ID = 4173;
  private static final long CAPTURE_SETTLE_MS = 350L;
  private static final long CAPTURE_TIMEOUT_MS = 2000L;

  private static CodiCallService running;
  private static volatile boolean appVisible = true;
  static volatile Listener listener;

  private final Handler main = new Handler(Looper.getMainLooper());
  private int types = -1;
  private boolean ended;
  private View bubble;
  /** 떠 있는 코디의 펼친 부분(코디 열기·화면 보여주기·끝내기). 접혀 있으면 얼굴만 보인다. */
  private View bubbleActions;
  private GradientDrawable bubbleBack;
  private boolean bubbleExpanded;
  private MediaProjection projection;
  private VirtualDisplay display;
  private ImageReader reader;
  private boolean capturing;

  /** 지금 통화 중인지(웹뷰 보임 상태·받아쓰기 유지에 쓴다). */
  static boolean isActive() {
    return running != null;
  }

  /** 통화 시작 또는 (마이크 권한을 막 받았을 때) 마이크 종류 추가. 코디 화면이 보일 때 불러야 한다. */
  static void start(Context context) {
    CodiCallService s = running;
    if (s != null) {
      // 이미 통화 중이면 새로 띄우지 않고(백그라운드 시작 제한) 마이크 종류만 맞춘다.
      s.main.post(s::promote);
      return;
    }
    Intent intent = new Intent(context, CodiCallService.class).setAction(ACTION_START);
    ContextCompat.startForegroundService(context, intent);
  }

  /** 웹 화면이 통화를 끝냈을 때. 끝내기 이벤트는 다시 보내지 않는다. */
  static void stop() {
    CodiCallService s = running;
    if (s != null) s.end(false);
  }

  /** 코디 앱이 화면에 보이는지(보이면 떠 있는 코디를 숨긴다). */
  /** 코디 통화 중인가(통화의 떠 있는 코디가 있으면 말로 지시하는 떠 있는 코디는 띄우지 않는다). */
  static boolean inCall() {
    return running != null;
  }

  static void appVisible(boolean visible) {
    appVisible = visible;
    CodiCallService s = running;
    if (s != null) s.main.post(s::syncBubble);
  }

  /** 화면 공유 동의창 결과(ScreenConsentActivity). */
  static void consented(int resultCode, Intent data) {
    CodiCallService s = running;
    if (s == null) return;
    s.main.post(() -> s.beginProjection(resultCode, data));
  }

  /** 동의창에서 취소했을 때. */
  static void declined() {
    CodiCallService s = running;
    if (s == null) return;
    s.main.post(() -> {
      s.capturing = false;
      s.showBubbleView(true);
      s.toast(CodiCall.SCREEN_DECLINED);
    });
  }

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    String action = intent == null ? null : intent.getAction();
    if (ACTION_HANG_UP.equals(action)) {
      // 알림·떠 있는 코디의 「끝내기」. 서비스가 이미 없으면 아무것도 하지 않는다.
      if (running == this) end(true);
      else stopSelf();
      return START_NOT_STICKY;
    }
    if (ACTION_SHOW_SCREEN.equals(action)) {
      if (running == this) showScreen();
      return START_NOT_STICKY;
    }
    if (ACTION_SEND_TURN.equals(action)) {
      if (running == this) sendTurn();
      return START_NOT_STICKY;
    }
    if (ended) {
      // 끝내는 중에 도착한 시작 요청: 약속대로 알림을 한 번 띄운 뒤 바로 내린다. 웹 화면이 다음 듣기에서 다시 시작한다.
      try {
        foreground(CodiCall.serviceTypes(Build.VERSION.SDK_INT, false, false));
      } catch (RuntimeException refused) {
        lastResortForeground();
      }
      stopForeground(STOP_FOREGROUND_REMOVE);
      stopSelf();
      return START_NOT_STICKY;
    }
    if (!promote()) {
      // 포그라운드 서비스를 띄우지 못하면 통화를 이어 갈 수 없다. 웹 화면 루프는 앱 안에서는 그대로 돈다.
      // startForeground 없이 멈추면 시스템이 앱을 강제 종료하므로, 권한 조건이 없는 종류로 잠깐 띄운 뒤 내린다.
      lastResortForeground();
      end(false);
      return START_NOT_STICKY;
    }
    running = this;
    SpeechRecognition.keepListeningInBackground = true;
    syncBubble();
    return START_NOT_STICKY;
  }

  @Override
  public void onTaskRemoved(Intent rootIntent) {
    // 최근 앱에서 코디를 지우면 웹 화면(대화 루프)도 없다. 통화를 끝낸다.
    end(true);
    super.onTaskRemoved(rootIntent);
  }

  @Override
  public void onDestroy() {
    end(false);
    super.onDestroy();
  }

  /** 알림을 띄우고 서비스 종류를 맞춘다. 실패하면 false. */
  private boolean promote() {
    boolean mic =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED;
    int wanted = CodiCall.serviceTypes(Build.VERSION.SDK_INT, mic, projection != null);
    if (wanted == types) return true;
    try {
      foreground(wanted);
      return true;
    } catch (RuntimeException micRefused) {
      // 마이크 종류를 지금 쓸 수 없으면(권한·백그라운드) 소리만으로라도 띄운다.
      try {
        int fallback = CodiCall.serviceTypes(Build.VERSION.SDK_INT, false, projection != null);
        if (fallback == types) return true;
        foreground(fallback);
        return true;
      } catch (RuntimeException refused) {
        return false;
      }
    }
  }

  /** startForeground 한 번은 반드시 부르기 위한 마지막 시도. 실패해도 더 할 수 있는 일은 없다. */
  private void lastResortForeground() {
    int type = CodiCall.lastResortType(Build.VERSION.SDK_INT);
    if (type < 0) return;
    try {
      foreground(type);
    } catch (RuntimeException ignored) {
      // 이 기기에서는 띄울 수 없다.
    }
  }

  private void foreground(int wanted) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIFICATION_ID, notification(), wanted);
    else startForeground(NOTIFICATION_ID, notification());
    types = wanted;
  }

  private Notification notification() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
      NotificationChannel channel =
          new NotificationChannel(CodiCall.CHANNEL, CodiCall.CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW);
      channel.setShowBadge(false);
      manager.createNotificationChannel(channel);
    }
    return new NotificationCompat.Builder(this, CodiCall.CHANNEL)
        .setSmallIcon(R.mipmap.ic_launcher_foreground)
        .setContentTitle(CodiCall.TITLE)
        .setContentText(CodiCall.TEXT)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(openApp())
        .addAction(0, CodiCall.SEND_TURN, self(ACTION_SEND_TURN, 2))
        .addAction(0, CodiCall.HANG_UP, self(ACTION_HANG_UP, 1))
        .build();
  }

  private PendingIntent openApp() {
    Intent open =
        new Intent(this, MainActivity.class)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    return PendingIntent.getActivity(
        this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  }

  private PendingIntent self(String action, int code) {
    Intent intent = new Intent(this, CodiCallService.class).setAction(action);
    return PendingIntent.getService(
        this, code, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  }

  /** 말 보내기: 웹 화면의 전화 루프가 지금 차례를 끝내 받아쓰고 보낸다. */
  private void sendTurn() {
    Listener page = listener;
    if (page != null) page.sendTurn();
  }

  /** 끝내기: 떠 있는 코디·화면 공유·알림을 모두 거둔다. 여러 번 불려도 한 번만 처리한다. */
  private void end(boolean notifyPage) {
    if (ended) return;
    ended = true;
    if (running == this) running = null;
    SpeechRecognition.keepListeningInBackground = false;
    hideBubble();
    releaseProjection();
    Listener page = listener;
    if (page != null) {
      if (notifyPage) page.hangUp();
      page.ended();
    }
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
  }

  // ---------- 떠 있는 코디 ----------

  private boolean overlayAllowed() {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
  }

  private void syncBubble() {
    if (CodiCall.bubbleShown(running == this, appVisible, overlayAllowed())) showBubble();
    else hideBubble();
  }

  private int dp(int value) {
    return Math.round(
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
  }

  @SuppressLint("ClickableViewAccessibility")
  private void showBubble() {
    if (bubble != null) return;
    WindowManager windows = getSystemService(WindowManager.class);
    if (windows == null) return;
    // 처음에는 얼굴 하나만 가장자리에 접어 둔다(다른 앱을 조작하는 동안 내용을 가리지 않게). 얼굴을 누르면 펼친다.
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setGravity(Gravity.CENTER_HORIZONTAL);
    box.setPadding(dp(4), dp(4), dp(4), dp(4));
    bubbleBack = new GradientDrawable();
    bubbleBack.setColor(Color.parseColor("#F2CFF1E4"));
    bubbleBack.setCornerRadius(dp(20));

    ImageView face = new ImageView(this);
    face.setImageResource(R.drawable.codi_widget_face);
    face.setContentDescription(CodiCall.OPEN);
    box.addView(face, new LinearLayout.LayoutParams(dp(CodiCall.FACE_DP), dp(CodiCall.FACE_DP)));

    LinearLayout actions = new LinearLayout(this);
    actions.setOrientation(LinearLayout.VERTICAL);
    actions.setGravity(Gravity.CENTER_HORIZONTAL);
    Button send = smallButton(CodiCall.SEND_TURN, "#2F6B57");
    send.setOnClickListener(v -> {
      setBubbleExpanded(false);
      sendTurn();
    });
    actions.addView(send);
    Button open = smallButton(CodiCall.OPEN, "#2F6B57");
    open.setOnClickListener(v -> {
      setBubbleExpanded(false);
      openCodi();
    });
    actions.addView(open);
    Button screen = smallButton(CodiCall.SHOW_SCREEN, "#2F6B57");
    screen.setOnClickListener(v -> {
      setBubbleExpanded(false);
      showScreen();
    });
    actions.addView(screen);
    Button hangUp = smallButton(CodiCall.HANG_UP, "#C62828");
    hangUp.setOnClickListener(v -> end(true));
    actions.addView(hangUp);
    box.addView(actions);
    bubbleActions = actions;

    int type =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    WindowManager.LayoutParams params =
        new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.END;
    params.x = 0;
    params.y = CodiCall.edgeY(getResources().getDisplayMetrics().heightPixels, dp(CodiCall.FACE_DP + 8));

    // 얼굴을 끌면 옮기고, 한 번 누르면 말을 보내고(코디가 답한다), 길게 누르면 카드를 펼치거나 접는다.
    face.setOnTouchListener(
        new View.OnTouchListener() {
          float downX, downY;
          int startX, startY;
          boolean moved;
          long downAt;

          @Override
          public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
              case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                startX = params.x;
                startY = params.y;
                moved = false;
                downAt = event.getEventTime();
                return true;
              case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                if (moved && bubble != null) {
                  params.x = Math.max(0, startX - Math.round(dx));
                  params.y = Math.max(0, startY + Math.round(dy));
                  windows.updateViewLayout(bubble, params);
                }
                return true;
              case MotionEvent.ACTION_UP:
                CodiCall.FaceTap tap = CodiCall.faceTap(bubbleExpanded, moved, event.getEventTime() - downAt);
                if (tap == CodiCall.FaceTap.TOGGLE) setBubbleExpanded(!bubbleExpanded);
                if (tap == CodiCall.FaceTap.SEND) {
                  sendTurn();
                  toast(CodiCall.SENT_TURN);
                }
                return true;
              default:
                return false;
            }
          }
        });
    try {
      windows.addView(box, params);
      bubble = box;
      setBubbleExpanded(false);
    } catch (RuntimeException e) {
      // 권한이 방금 꺼졌으면 알림만으로 통화를 이어 간다.
      bubble = null;
      bubbleActions = null;
    }
  }

  /** 접힘: 얼굴만(바탕 없음). 펼침: 바탕 카드 + 코디 열기·화면 보여주기·끝내기. */
  private void setBubbleExpanded(boolean expanded) {
    bubbleExpanded = expanded;
    if (bubbleActions != null) bubbleActions.setVisibility(expanded ? View.VISIBLE : View.GONE);
    if (bubble != null) bubble.setBackground(expanded ? bubbleBack : null);
  }

  private Button smallButton(String label, String color) {
    Button button = new Button(this);
    button.setText(label);
    button.setAllCaps(false);
    button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    button.setTextColor(Color.WHITE);
    button.setMinHeight(0);
    button.setMinimumHeight(dp(36));
    button.setPadding(dp(8), 0, dp(8), 0);
    GradientDrawable back = new GradientDrawable();
    back.setColor(Color.parseColor(color));
    back.setCornerRadius(dp(14));
    button.setBackground(back);
    LinearLayout.LayoutParams params =
        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    params.topMargin = dp(4);
    button.setLayoutParams(params);
    return button;
  }

  private void showBubbleView(boolean shown) {
    if (bubble != null) bubble.setVisibility(shown ? View.VISIBLE : View.INVISIBLE);
  }

  private void hideBubble() {
    if (bubble == null) return;
    WindowManager windows = getSystemService(WindowManager.class);
    try {
      if (windows != null) windows.removeView(bubble);
    } catch (RuntimeException ignored) {
      // 이미 내려간 창
    }
    bubble = null;
    bubbleActions = null;
    bubbleExpanded = false;
  }

  private void openCodi() {
    try {
      openApp().send();
    } catch (PendingIntent.CanceledException ignored) {
      // 앱 열기가 취소되면 떠 있는 코디는 그대로 둔다.
    }
  }

  // ---------- 화면 보여주기(한 장) ----------

  private void showScreen() {
    if (capturing || ended) return;
    capturing = true;
    showBubbleView(false);
    if (projection != null && display != null) {
      main.postDelayed(this::captureOnce, CAPTURE_SETTLE_MS);
      return;
    }
    // 통화마다 처음 한 번은 Android 화면 공유 동의창이 뜬다.
    Intent consent =
        new Intent(this, ScreenConsentActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      startActivity(consent);
    } catch (RuntimeException e) {
      capturing = false;
      showBubbleView(true);
      toast(CodiCall.SCREEN_FAILED);
    }
  }

  private void beginProjection(int resultCode, Intent data) {
    if (ended) return;
    try {
      // Android 14+: 동의를 받은 뒤, 화면 공유를 쓰기 전에 mediaProjection 종류의 포그라운드 서비스여야 한다.
      boolean mic =
          ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
              == PackageManager.PERMISSION_GRANTED;
      foreground(CodiCall.serviceTypes(Build.VERSION.SDK_INT, mic, true));
      MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
      projection = manager == null ? null : manager.getMediaProjection(resultCode, data);
      if (projection == null) throw new IllegalStateException("no projection");
      // 사용자가 상태 표시줄에서 공유를 끝내거나 화면이 잠기면 여기로 온다. 다음 누름에 다시 묻는다.
      projection.registerCallback(
          new MediaProjection.Callback() {
            @Override
            public void onStop() {
              main.post(CodiCallService.this::releaseProjection);
            }
          },
          main);
      int[] size = screenSize();
      // 표면 없이 만들고, 누를 때만 잠깐 붙여 한 장을 받는다(계속 찍지 않는다).
      display =
          projection.createVirtualDisplay(
              "codi-call-screen",
              size[0],
              size[1],
              size[2],
              DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
              null,
              null,
              main);
      main.postDelayed(this::captureOnce, CAPTURE_SETTLE_MS);
    } catch (RuntimeException e) {
      releaseProjection();
      capturing = false;
      showBubbleView(true);
      toast(CodiCall.SCREEN_FAILED);
    }
  }

  /** {너비, 높이, dpi}: 지금 화면 그대로(폴드는 접힘·펼침에 따라 다르다). */
  private int[] screenSize() {
    WindowManager windows = getSystemService(WindowManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Rect box = windows.getMaximumWindowMetrics().getBounds();
      return new int[] {box.width(), box.height(), getResources().getConfiguration().densityDpi};
    }
    DisplayMetrics m = new DisplayMetrics();
    windows.getDefaultDisplay().getRealMetrics(m);
    return new int[] {m.widthPixels, m.heightPixels, m.densityDpi};
  }

  private void captureOnce() {
    if (ended || display == null) {
      capturing = false;
      showBubbleView(true);
      return;
    }
    int[] size = screenSize();
    if (reader != null) reader.close();
    reader = ImageReader.newInstance(size[0], size[1], PixelFormat.RGBA_8888, 2);
    display.resize(size[0], size[1], size[2]);
    final ImageReader current = reader;
    final long deadline = SystemClock.uptimeMillis() + CAPTURE_TIMEOUT_MS;
    Runnable timeout =
        () -> {
          if (reader == current && capturing) finishCapture(null);
        };
    current.setOnImageAvailableListener(
        source -> {
          if (reader != current || !capturing) return;
          Image image = null;
          try {
            image = source.acquireLatestImage();
            if (image == null) return;
            String jpeg = encode(image);
            main.removeCallbacks(timeout);
            finishCapture(jpeg);
          } catch (RuntimeException e) {
            main.removeCallbacks(timeout);
            finishCapture(null);
          } finally {
            if (image != null) image.close();
          }
        },
        main);
    display.setSurface(current.getSurface());
    main.postAtTime(timeout, deadline);
  }

  /** 한 장을 받으면 바로 표면을 떼어 더 찍지 않는다. */
  private void finishCapture(String jpeg) {
    if (display != null) display.setSurface(null);
    if (reader != null) {
      reader.close();
      reader = null;
    }
    capturing = false;
    showBubbleView(true);
    Listener page = listener;
    if (jpeg == null || page == null) {
      toast(CodiCall.SCREEN_FAILED);
      return;
    }
    // 「보냈어요」 알림은 코디 화면이 받아 붙인 뒤에 띄운다(CodiCallPlugin.screenAttached).
    page.screen(jpeg);
  }

  private static String encode(Image image) {
    Image.Plane plane = image.getPlanes()[0];
    ByteBuffer pixels = plane.getBuffer();
    int width = image.getWidth(), height = image.getHeight();
    int pixelStride = plane.getPixelStride(), rowStride = plane.getRowStride();
    int padded = rowStride / pixelStride;
    Bitmap wide = Bitmap.createBitmap(padded, height, Bitmap.Config.ARGB_8888);
    wide.copyPixelsFromBuffer(pixels);
    Bitmap exact = Bitmap.createBitmap(wide, 0, 0, width, height);
    int[] out = CodiCall.scaled(width, height, CodiCall.MAX_EDGE);
    Bitmap small = Bitmap.createScaledBitmap(exact, out[0], out[1], true);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    small.compress(Bitmap.CompressFormat.JPEG, 82, bytes);
    if (small != exact) small.recycle();
    if (exact != wide) exact.recycle();
    wide.recycle();
    return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
  }

  private void releaseProjection() {
    if (reader != null) {
      reader.close();
      reader = null;
    }
    if (display != null) {
      display.release();
      display = null;
    }
    MediaProjection current = projection;
    projection = null;
    if (current != null) {
      try {
        current.stop();
      } catch (RuntimeException ignored) {
        // 이미 멈춤
      }
    }
    if (capturing) {
      capturing = false;
      showBubbleView(true);
    }
    // 화면 공유 종류를 내려 놓는다(통화는 계속).
    if (!ended && running == this) promote();
  }

  private void toast(String text) {
    main.post(() -> Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show());
  }

  static void toast(Context context, String text) {
    new Handler(Looper.getMainLooper())
        .post(() -> Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_SHORT).show());
  }
}
