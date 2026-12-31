package kr.co.feel2real.codi;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.getcapacitor.CapConfig;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import kr.co.feel2real.codi.FloatingIsland.Line;
import kr.co.feel2real.codi.FloatingIsland.State;

/**
 * 떠 있는 코디(원장 2026-12-16 「지금 보는 앱에서 말로 지시하고 그 화면에서 결과 보기」). 코디 앱을 나가 다른 앱을 보는 동안
 * 화면 가장자리에 작은 코디 얼굴 동그라미가 떠 있다(원장 2026-12-18 「작은 동그라미 + 위 섬」). 누르면 화면 위 가운데에 검은
 * 섬(아일랜드)이 펼쳐져 바로 듣고, 말한 것을 코디에게 맡기고, 답을 그 섬에 보인다. 코디 손이 누르는 동안에는 섬이 진행 한 줄만
 * 보이고 손이 닿지 않아 코디의 누르기를 막지 않는다. 동그라미를 아래 「✕」로 끌어 놓거나 [닫기]를 누르면 코디 앱을 다시 열 때까지
 * 뜨지 않는다. 「다른 앱 위에 표시」를 켠 경우에만 뜬다.
 */
final class FloatingCodi {
  private static FloatingCodi current;
  private static boolean closedByUser;

  private final Context context;
  private final String origin;
  private final Handler main = new Handler(Looper.getMainLooper());
  private State state = State.IDLE;

  /** 평소 모습: 가장자리의 코디 얼굴 동그라미. */
  private FrameLayout circle;
  private GradientDrawable round;
  /** 코디 손이 일하는 동안 동그라미 둘레의 초록 고리(원장 2026-12-22). */
  private long handsAt;
  private final Runnable glowTick = this::glow;
  private BroadcastReceiver handsBusy;
  private TextView watchBadge;
  /** 펼친 모습: 위 가운데 검은 섬. */
  private LinearLayout island;
  private ImageView face;
  private TextView line;
  private TextView stopButton;
  private TextView openButton;
  private TextView moreButton;
  private TextView detail;
  private LinearLayout moreRow;
  private LinearLayout typeRow;
  private EditText typed;
  private TextView watchButton;
  /** 일하는 중 섬 끝의 ■(섬 몸은 손이 닿지 않고, 이 작은 단추만 누를 수 있다). */
  private TextView stopChip;
  /** 동그라미를 끄는 동안 아래에 보이는 「✕」 닫기 표적. */
  private TextView closeTarget;

  /** 동그라미 자리(위·왼쪽 기준, px). 처음엔 오른쪽 가장자리. */
  private int circleX = -1;
  private int circleY = -1;
  private boolean typing;
  /** 섬 줄에 보일 글과 그 종류, 펼쳐 볼 전체 글. 일하는 중에는 진행 줄이 앞선다. */
  private String shownLine = FloatingIsland.SAY_NOW;
  private Line shownKind = Line.HEARD;
  private String shownDetail = "";
  private String workingLine = FloatingIsland.WORKING;
  private long lastWorkingAt;

  private SpeechRecognizer ears;
  private volatile boolean sending;
  /** 지금 화면에 답을 띄울 턴. 끊거나 멈추면 바뀌어 늦게 온 옛 답은 버린다. */
  private volatile UUID turnId;
  /** 말을 이어 하는 중: 한 마디를 받아 적으면 다시 듣는다(「보내기」·「멈춤」·「접기」나 조용해질 때까지). */
  private boolean keepListening;
  /** 지금 듣는 중(얼굴을 다시 누르면 듣기를 끝낸다). */
  private boolean listening;
  private int quietRetries;
  /** 이번 듣기에서 마지막으로 받아 적던 말(중간 결과). 끝 결과 없이 닫혀도 이 말로 보낸다. */
  private String lastPartial;
  /** 게임 관전 중이면 화면을 모은다(원장 2026-12-16). 아니면 null. */
  private volatile GameWatch watch;
  private long watchStarted;
  private final Runnable watchTick = this::watchTick;

  private FloatingCodi(Context context) {
    this.context = context.getApplicationContext();
    this.origin = CodiWidgetLines.origin(CapConfig.loadDefault(this.context).getAllowNavigation());
  }

  /** 코디 앱이 안 보이게 됐을 때. */
  static void appHidden(Context context) {
    boolean overlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context);
    if (!FloatingTalk.shown(false, overlay, CodiCallService.inCall(), closedByUser)) return;
    if (current != null) return;
    current = new FloatingCodi(context);
    current.start();
  }

  /** 코디 앱이 다시 보일 때: 거두고, [닫기]도 풀어 다음에 다시 뜨게 한다. */
  static void appShown() {
    closedByUser = false;
    if (current != null) current.finish();
    current = null;
  }

  /** [닫기]·「✕」로 끌어 놓기: 코디 앱을 다시 열 때까지 띄우지 않는다. */
  private static void closeByUser() {
    if (current != null) current.finish();
    current = null;
    closedByUser = true;
  }

  /**
   * 코디 손이 누르는 동안(working)에는 섬이 「코디가 일하는 중 · 단계」만 보이고 손이 닿지 않는다(코디의 누르기를 가로채지 않게).
   * 원장님 차례·묻기·끝나면 동그라미로 돌아간다(위쪽 줄 TaskBubble이 묻기를 보인다). 떠 있는 코디가 진행을 보이면 true
   * (그때 위쪽 줄은 같은 진행을 겹쳐 보이지 않는다).
   */
  static boolean working(boolean working, String step) {
    FloatingCodi f = current;
    if (f == null) return false;
    f.main.post(() -> f.onWorking(working, step));
    return true;
  }

  private void onWorking(boolean working, String step) {
    if (working) {
      // 끝 알림을 놓쳐도 섬이 「일하는 중」에 머물지 않게, 알림이 끊기면 스스로 접는다.
      lastWorkingAt = android.os.SystemClock.uptimeMillis();
      main.postDelayed(this::foldIfStale, FloatingIsland.WORKING_STALE_MS);
      // 일하는 중에는 듣기 화면이 저절로 열리지 않게 한다(원장 실사용: 작업 중 「듣고 있어요」 창이 화면을 가렸다).
      keepListening = false;
      workingLine = FloatingIsland.workingLine(step);
    }
    State next = FloatingIsland.work(state, working);
    if (next == state && !working) return;
    if (next != state) typing = false;
    state = next;
    render();
  }

  private void foldIfStale() {
    if (state == State.ISLAND_WORKING && FloatingIsland.workingStale(lastWorkingAt, android.os.SystemClock.uptimeMillis()))
      onWorking(false, null);
  }

  /** 고리를 지금 진하기로 그리고, 켜져 있으면 다음 모습을 예약한다. */
  private void glow() {
    main.removeCallbacks(glowTick);
    int strength = handsAt == 0 ? 0 : FloatingIsland.glow(android.os.SystemClock.uptimeMillis() - handsAt);
    if (strength == 0) {
      round.setStroke(dp(1), Color.parseColor("#2F6B57"));
      return;
    }
    round.setStroke(dp(4), Color.argb(strength, 0x4C, 0xD9, 0x64));
    main.postDelayed(glowTick, 60);
  }

  private void listenHands() {
    if (handsBusy != null) return;
    handsBusy = new BroadcastReceiver() {
      @Override
      public void onReceive(Context from, Intent intent) {
        handsAt = android.os.SystemClock.uptimeMillis();
        if (round != null) glow();
      }
    };
    ContextCompat.registerReceiver(context, handsBusy, new IntentFilter(HandsWire.BUSY), ContextCompat.RECEIVER_NOT_EXPORTED);
  }

  private void start() {
    main.post(() -> {
      build();
      listenHands();
      state = State.IDLE;
      render();
    });
  }

  private void finish() {
    main.post(this::remove);
  }

  private int dp(int value) {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
  }

  private DisplayMetrics screen() {
    return context.getResources().getDisplayMetrics();
  }

  private static int overlayType() {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
  }

  private WindowManager.LayoutParams circleParams() {
    WindowManager.LayoutParams params = new WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.START;
    int size = dp(FloatingIsland.CIRCLE_DP);
    if (circleX < 0) {
      circleX = FloatingIsland.snapX(screen().widthPixels, size, screen().widthPixels, dp(FloatingIsland.EDGE_MARGIN_DP));
      circleY = Math.round(screen().heightPixels * 0.55f);
    }
    params.x = circleX;
    params.y = circleY;
    return params;
  }

  private int islandWidth() {
    return FloatingIsland.islandWidth(screen().widthPixels, dp(FloatingIsland.ISLAND_MAX_DP));
  }

  /** 위 가운데, 상태 표시줄(카메라) 바로 아래. */
  private int islandTop() {
    int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
    int bar = id > 0 ? context.getResources().getDimensionPixelSize(id) : dp(28);
    return bar + dp(4);
  }

  private WindowManager.LayoutParams islandParams() {
    boolean touchable = FloatingIsland.islandTouchable(state);
    // 글을 쓸 때만 키보드가 뜨게 초점을 받는다. 그 밖에는 아래 앱의 키보드·누르기를 막지 않는다.
    int flags = typing && touchable ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL : WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    if (!touchable) flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
    WindowManager.LayoutParams params = new WindowManager.LayoutParams(
        islandWidth(), WindowManager.LayoutParams.WRAP_CONTENT, overlayType(), flags, PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
    params.y = islandTop();
    // 손이 닿지 않는 창은 0.8 이하로 비쳐야 안드로이드가 아래 앱으로 누르기를 넘긴다(TaskBubble과 같은 규칙).
    params.alpha = touchable ? 1f : 0.8f;
    return params;
  }

  private WindowManager.LayoutParams chipParams() {
    WindowManager.LayoutParams params = new WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.START;
    int chip = dp(FloatingIsland.STOP_CHIP_DP);
    params.x = FloatingIsland.stopChipX(screen().widthPixels, islandWidth(), chip, dp(6));
    params.y = islandTop() + (dp(FloatingIsland.ISLAND_HEIGHT_DP) - chip) / 2;
    return params;
  }

  private WindowManager.LayoutParams closeParams() {
    WindowManager.LayoutParams params = new WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    params.y = dp(FloatingIsland.CLOSE_BOTTOM_DP);
    return params;
  }

  private void attach(View view, WindowManager.LayoutParams params) {
    WindowManager windows = context.getSystemService(WindowManager.class);
    if (windows == null || view == null) return;
    try {
      if (view.getParent() == null) windows.addView(view, params);
      else windows.updateViewLayout(view, params);
    } catch (RuntimeException e) {
      // 「다른 앱 위에 표시」가 꺼졌으면 띄우지 않는다.
    }
  }

  private void detach(View view) {
    if (view == null || view.getParent() == null) return;
    WindowManager windows = context.getSystemService(WindowManager.class);
    try {
      if (windows != null) windows.removeView(view);
    } catch (RuntimeException ignored) {
      // 이미 거둬졌다.
    }
  }

  /** 지금 상태대로 동그라미·섬·■를 보인다. */
  private void render() {
    if (circle == null) return;
    if (FloatingIsland.circleShown(state)) attach(circle, circleParams());
    else detach(circle);
    watchBadge.setVisibility(watch != null ? View.VISIBLE : View.GONE);
    circle.setContentDescription(watch != null ? FloatingTalk.faceLabel(true) : FloatingIsland.SPEAK_LABEL);

    boolean working = state == State.ISLAND_WORKING;
    stopButton.setVisibility(working ? View.GONE : View.VISIBLE);
    openButton.setVisibility(working ? View.GONE : View.VISIBLE);
    moreButton.setVisibility(working ? View.GONE : View.VISIBLE);
    // ■ 자리만큼 비워 둔다(일하는 중 ■는 따로 누를 수 있는 작은 창).
    line.setPadding(dp(8), 0, working ? dp(FloatingIsland.STOP_CHIP_DP + 6) : 0, 0);
    if (working) {
      moreRow.setVisibility(View.GONE);
      typeRow.setVisibility(View.GONE);
      detail.setVisibility(View.GONE);
    } else if (!typing) {
      typeRow.setVisibility(View.GONE);
    }
    renderLine();
    if (FloatingIsland.islandShown(state)) {
      boolean fresh = island.getParent() == null;
      attach(island, islandParams());
      if (fresh) grow();
      else settle();
    } else {
      shrink();
    }
    if (working) attach(stopChip, chipParams());
    else detach(stopChip);
  }

  private void renderLine() {
    if (line == null) return;
    boolean working = state == State.ISLAND_WORKING;
    line.setText(working ? workingLine : shownLine);
    Line kind = working ? Line.WORKING : shownKind;
    // 일하는 중 줄은 끝에 「…」를 붙이지 않는다(단추로 보여 누르면 아래 앱이 눌린다). 넘치면 흐리게 사라진다.
    line.setEllipsize(working ? null : FloatingIsland.keepTail(kind) ? TextUtils.TruncateAt.START : TextUtils.TruncateAt.END);
    line.setHorizontalFadingEdgeEnabled(working);
    face.setBackground(listening ? ring() : null);
  }

  /** 섬이 펼쳐지는 짧은 움직임(가운데에서 옆으로). */
  private void grow() {
    island.animate().cancel();
    island.setScaleX(0.4f);
    island.setAlpha(0f);
    island.animate().scaleX(1f).alpha(1f).setDuration(FloatingIsland.ANIM_MS).start();
  }

  /** 접히던 중에 다시 펼치면 움직임을 멈추고 제 모습으로. */
  private void settle() {
    island.animate().cancel();
    island.setScaleX(1f);
    island.setAlpha(1f);
  }

  private void shrink() {
    if (island == null || island.getParent() == null) return;
    island.animate().cancel();
    island.animate().scaleX(0.4f).alpha(0f).setDuration(FloatingIsland.ANIM_MS)
        .withEndAction(() -> {
          if (!FloatingIsland.islandShown(state)) detach(island);
          island.setScaleX(1f);
          island.setAlpha(1f);
        }).start();
  }

  private GradientDrawable ring() {
    GradientDrawable ring = new GradientDrawable();
    ring.setShape(GradientDrawable.OVAL);
    ring.setStroke(dp(2), Color.parseColor("#4CD964"));
    return ring;
  }

  private void build() {
    if (circle != null) return;
    // 동그라미: 새싹 코디 얼굴(코디 위젯과 같은 그림). 관전 중이면 「👁」 표시.
    circle = new FrameLayout(context);
    int size = dp(FloatingIsland.CIRCLE_DP);
    round = new GradientDrawable();
    round.setShape(GradientDrawable.OVAL);
    round.setColor(Color.WHITE);
    glow();
    // 그림자는 두지 않는다: 창이 동그라미와 같은 크기라 네모로 잘려 보인다(2026-12-22 실사용). 테두리 선으로 구분한다.
    circle.setBackground(round);
    ImageView look = new ImageView(context);
    look.setImageResource(R.drawable.codi_widget_face);
    look.setScaleType(ImageView.ScaleType.FIT_CENTER);
    look.setPadding(dp(5), dp(5), dp(5), dp(5));
    circle.addView(look, new FrameLayout.LayoutParams(size, size));
    watchBadge = new TextView(context);
    watchBadge.setText("👁");
    watchBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    watchBadge.setVisibility(View.GONE);
    circle.addView(watchBadge, new FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));
    circle.setContentDescription(FloatingIsland.SPEAK_LABEL);
    // 누르면 섬을 펼쳐 바로 듣는다(가장 짧은 길: 한 번 누르고 말하기).
    circle.setOnClickListener(v -> openIsland());
    circle.setOnTouchListener(circleDragger());

    // 섬: 검은 알약. 왼쪽부터 코디 얼굴(말하기) · 들은 말 한 줄 · ■ 멈춤 · ↗ 코디 열기 · ⋯ 더보기.
    island = new LinearLayout(context);
    island.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable pill = new GradientDrawable();
    pill.setColor(Color.BLACK);
    pill.setCornerRadius(dp(FloatingIsland.ISLAND_HEIGHT_DP) / 2f);
    island.setBackground(pill);
    island.setElevation(dp(8));
    island.setPadding(dp(6), 0, dp(6), 0);

    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    face = new ImageView(context);
    face.setImageResource(R.drawable.codi_widget_face);
    face.setScaleType(ImageView.ScaleType.FIT_CENTER);
    face.setPadding(dp(3), dp(3), dp(3), dp(3));
    face.setContentDescription(FloatingIsland.SPEAK_LABEL);
    face.setOnClickListener(v -> faceTapped());
    face.setOnLongClickListener(v -> { toggleMore(); return true; });
    row.addView(face, new LinearLayout.LayoutParams(dp(36), dp(36)));

    line = new TextView(context);
    line.setSingleLine(true);
    line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
    line.setTextColor(Color.WHITE);
    line.setPadding(dp(8), 0, 0, 0);
    line.setOnClickListener(v -> toggleDetail());
    line.setOnLongClickListener(v -> { toggleMore(); return true; });
    LinearLayout.LayoutParams lineSize = new LinearLayout.LayoutParams(0, dp(FloatingIsland.ISLAND_HEIGHT_DP), 1f);
    line.setGravity(Gravity.CENTER_VERTICAL);
    row.addView(line, lineSize);

    stopButton = glyph(FloatingIsland.STOP_GLYPH, FloatingIsland.STOP_LABEL, "#FF5A52", v -> pause());
    row.addView(stopButton);
    openButton = glyph(FloatingIsland.OPEN_GLYPH, FloatingIsland.OPEN_LABEL, "#FFFFFF", v -> openCodi());
    row.addView(openButton);
    moreButton = glyph(FloatingIsland.MORE_GLYPH, FloatingIsland.MORE_LABEL, "#FFFFFF", v -> toggleMore());
    row.addView(moreButton);
    island.addView(row);

    // 펼쳐 보는 전체 답(줄을 누르면 보이고, 긴 답은 저절로).
    detail = new TextView(context);
    detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    detail.setTextColor(Color.parseColor("#E6E6E6"));
    detail.setMaxLines(9);
    detail.setVerticalScrollBarEnabled(true);
    detail.setMovementMethod(new ScrollingMovementMethod());
    detail.setPadding(dp(10), 0, dp(10), dp(10));
    detail.setVisibility(View.GONE);
    detail.setOnClickListener(v -> toggleDetail());
    island.addView(detail);

    // ⋯ 더보기: 드물게 쓰는 일(관전·쓰기·접기·닫기). 예전 기능을 모두 그대로 둔다.
    moreRow = new LinearLayout(context);
    moreRow.setOrientation(LinearLayout.HORIZONTAL);
    moreRow.setGravity(Gravity.END);
    moreRow.setPadding(0, 0, 0, dp(6));
    watchButton = chip(GameWatch.WATCH, v -> toggleWatch());
    moreRow.addView(watchButton);
    moreRow.addView(chip(FloatingIsland.TYPE, v -> startTyping()));
    moreRow.addView(chip(FloatingTalk.FOLD, v -> foldIsland()));
    moreRow.addView(chip(FloatingTalk.CLOSE, v -> closeByUser()));
    moreRow.setVisibility(View.GONE);
    island.addView(moreRow);

    // 쓰기: 글로 보낸다.
    typeRow = new LinearLayout(context);
    typeRow.setOrientation(LinearLayout.HORIZONTAL);
    typeRow.setGravity(Gravity.CENTER_VERTICAL);
    typeRow.setPadding(dp(6), 0, 0, dp(6));
    typed = new EditText(context);
    typed.setHint(FloatingTalk.HINT);
    typed.setSingleLine(true);
    typed.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
    typed.setTextColor(Color.WHITE);
    typed.setHintTextColor(Color.parseColor("#8A8A8A"));
    typeRow.addView(typed, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    typeRow.addView(chip(FloatingTalk.SEND, v -> send(typed.getText().toString())));
    typeRow.setVisibility(View.GONE);
    island.addView(typeRow);

    stopChip = glyph(FloatingIsland.STOP_GLYPH, FloatingIsland.STOP_LABEL, "#FF5A52", v -> stopWhileWorking());
    GradientDrawable chipBack = new GradientDrawable();
    chipBack.setShape(GradientDrawable.OVAL);
    chipBack.setColor(Color.parseColor("#2A2A2A"));
    stopChip.setBackground(chipBack);
    stopChip.setGravity(Gravity.CENTER);
    stopChip.setMinWidth(dp(FloatingIsland.STOP_CHIP_DP));
    stopChip.setMinHeight(dp(FloatingIsland.STOP_CHIP_DP));
    stopChip.setPadding(0, 0, 0, 0);

    closeTarget = new TextView(context);
    closeTarget.setText(FloatingIsland.CLOSE_GLYPH);
    closeTarget.setContentDescription(FloatingIsland.CLOSE_LABEL);
    closeTarget.setGravity(Gravity.CENTER);
    closeTarget.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
    closeTarget.setTextColor(Color.WHITE);
    closeTarget.setWidth(dp(FloatingIsland.CLOSE_TARGET_DP));
    closeTarget.setHeight(dp(FloatingIsland.CLOSE_TARGET_DP));
    closeTarget.setBackground(closeLook(false));
  }

  private GradientDrawable closeLook(boolean near) {
    GradientDrawable back = new GradientDrawable();
    back.setShape(GradientDrawable.OVAL);
    back.setColor(Color.parseColor(near ? "#E6C62828" : "#B3000000"));
    return back;
  }

  /** 섬 안의 글자 단추(■ ↗ ⋯): 손가락이 닿기 쉬운 크기. */
  private TextView glyph(String text, String label, String color, View.OnClickListener click) {
    TextView b = new TextView(context);
    b.setText(text);
    b.setContentDescription(label);
    b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
    b.setTextColor(Color.parseColor(color));
    b.setGravity(Gravity.CENTER);
    b.setMinWidth(dp(40));
    b.setMinHeight(dp(FloatingIsland.ISLAND_HEIGHT_DP));
    b.setOnClickListener(click);
    return b;
  }

  /** 더보기·쓰기 줄의 글 단추. */
  private TextView chip(String text, View.OnClickListener click) {
    TextView b = new TextView(context);
    b.setText(text);
    b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    b.setTextColor(Color.WHITE);
    b.setGravity(Gravity.CENTER);
    b.setPadding(dp(12), dp(8), dp(12), dp(8));
    b.setOnClickListener(click);
    return b;
  }

  /** 동그라미를 눌렀다: 섬을 펼쳐 듣는다. */
  private void openIsland() {
    state = FloatingIsland.tapCircle(state);
    render();
    if (FloatingIsland.mayListen(state)) listenFresh();
  }

  /** 섬의 코디 얼굴: 듣는 중이면 듣기를 끝내고(들은 말은 보낸다), 아니면 듣기 시작. */
  private void faceTapped() {
    if (listening && (ListenActivity.stopListening() || stopEars())) return;
    listenFresh();
  }

  private boolean stopEars() {
    if (ears == null) return false;
    ears.stopListening();
    return true;
  }

  /** [접기]: 동그라미로. */
  private void foldIsland() {
    keepListening = false;
    typing = false;
    moreRow.setVisibility(View.GONE);
    state = FloatingIsland.fold(state);
    render();
  }

  private void toggleMore() {
    if (state == State.ISLAND_WORKING) return;
    moreRow.setVisibility(moreRow.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
  }

  private void toggleDetail() {
    if (state == State.ISLAND_WORKING || shownDetail.isEmpty()) return;
    detail.setText(shownDetail);
    detail.setVisibility(detail.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    pillShape();
  }

  /** 아래 줄이 열리면 둥근 네모, 한 줄이면 알약. */
  private void pillShape() {
    boolean tall = detail.getVisibility() == View.VISIBLE || moreRow.getVisibility() == View.VISIBLE
        || typeRow.getVisibility() == View.VISIBLE;
    GradientDrawable back = (GradientDrawable) island.getBackground();
    back.setCornerRadius(tall ? dp(22) : dp(FloatingIsland.ISLAND_HEIGHT_DP) / 2f);
  }

  /** [쓰기]: 글 칸을 열고 키보드를 받는다. */
  private void startTyping() {
    typing = true;
    keepListening = false;
    moreRow.setVisibility(View.GONE);
    typeRow.setVisibility(View.VISIBLE);
    pillShape();
    attach(island, islandParams());
    typed.requestFocus();
  }

  /** 일하는 중 ■: 멈추고 섬에 「멈췄어요」를 보인다(듣기는 저절로 시작하지 않는다). */
  private void stopWhileWorking() {
    pause();
    state = State.ISLAND_LISTENING;
    render();
  }

  /** 동그라미를 끌어 옮긴다. 조금만 움직였으면 누르기(섬 펼치기)로 넘긴다. 놓으면 가까운 가장자리에 붙고, 「✕」 위면 닫는다. */
  private View.OnTouchListener circleDragger() {
    final float[] down = new float[2];
    final int[] start = new int[2];
    final boolean[] dragging = {false};
    return (v, e) -> {
      DisplayMetrics m = screen();
      int size = dp(FloatingIsland.CIRCLE_DP);
      float targetX = m.widthPixels / 2f;
      float targetY = m.heightPixels - dp(FloatingIsland.CLOSE_BOTTOM_DP) - dp(FloatingIsland.CLOSE_TARGET_DP) / 2f;
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          down[0] = e.getRawX(); down[1] = e.getRawY();
          start[0] = circleX; start[1] = circleY;
          dragging[0] = false;
          return true;
        case MotionEvent.ACTION_MOVE: {
          float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
          if (!dragging[0] && !FloatingTalk.isDrag(dx, dy, dp(FloatingTalk.DRAG_SLOP_DP))) return true;
          if (!dragging[0]) attach(closeTarget, closeParams());
          dragging[0] = true;
          circleX = Math.max(0, Math.min(m.widthPixels - size, Math.round(start[0] + dx)));
          circleY = FloatingIsland.clampY(Math.round(start[1] + dy), size, m.heightPixels, 0, 0);
          boolean near = FloatingIsland.inCloseTarget(e.getRawX(), e.getRawY(), targetX, targetY, dp(FloatingIsland.CLOSE_RADIUS_DP));
          closeTarget.setBackground(closeLook(near));
          attach(circle, circleParams());
          return true;
        }
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          if (!dragging[0]) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
            return true;
          }
          detach(closeTarget);
          if (FloatingIsland.inCloseTarget(e.getRawX(), e.getRawY(), targetX, targetY, dp(FloatingIsland.CLOSE_RADIUS_DP))) {
            closeByUser();
            return true;
          }
          circleY = FloatingIsland.clampY(circleY, size, m.heightPixels, dp(24), dp(24));
          snapTo(FloatingIsland.snapX(circleX, size, m.widthPixels, dp(FloatingIsland.EDGE_MARGIN_DP)));
          return true;
        default:
          return false;
      }
    };
  }

  /** 가장자리로 미끄러지듯 붙인다. */
  private void snapTo(int x) {
    ValueAnimator slide = ValueAnimator.ofInt(circleX, x);
    slide.setDuration(FloatingIsland.ANIM_MS);
    slide.addUpdateListener(a -> {
      circleX = (int) a.getAnimatedValue();
      if (circle.getParent() != null) attach(circle, circleParams());
    });
    slide.start();
  }

  /** 짧은 알림 한 줄(듣는 중·생각 중·멈춤·못 들음). */
  private void say(String text) {
    show(text, Line.ANSWER, text);
  }

  /** 듣는 중 들은 말(최근 말이 보이게). */
  private void sayHeard(String heard) {
    show(FloatingIsland.listeningLine(heard), Line.HEARD, "");
  }

  private void show(String oneLine, Line kind, String full) {
    shownLine = FloatingIsland.oneLine(oneLine);
    shownKind = kind;
    shownDetail = full == null ? "" : full;
    if (detail != null) {
      boolean open = FloatingIsland.autoDetail(shownDetail);
      detail.setText(shownDetail);
      detail.setVisibility(open && state != State.ISLAND_WORKING ? View.VISIBLE : View.GONE);
      detail.scrollTo(0, 0);
      pillShape();
    }
    renderLine();
  }

  /** 받아 적은 말은 보내기 없이 바로 코디 손에게 맡긴다(원장 2026-12-17 「말하면 바로 실행」). 입력칸에 쓰던 글이 있으면 이어 붙인다. */
  private void heard(String said) {
    lastPartial = null;
    listening = false;
    if (!FloatingTalk.worthSending(said)) { missed(false, 0); return; }
    keepListening = false;
    send(FloatingTalk.joined(typed.getText(), said));
  }

  /** 못 들음: 이미 받아 적은 말이 있으면 그대로 두고 듣기만 끝낸다. 아무 말도 못 들었으면 한 번은 저절로 다시 듣는다. */
  private void missed(boolean noMic, int error) {
    listening = false;
    // 원장 실사용 2026-12-17: 말풍선에 「유튜브 열어」가 잠깐 보였다가 「듣고 있어요」로 돌아가며 지워졌다 — 받아쓰기가 끝 결과 없이
    // 닫혔다. 중간에 받아 적은 말이 있으면 그 말을 들은 것으로 보낸다.
    String partial = FloatingTalk.fallback(lastPartial);
    lastPartial = null;
    if (partial != null) { heard(partial); return; }
    boolean hasText = typed != null && typed.getText().toString().trim().length() > 0;
    // 원장 실사용 2026-12-17 「짧게 말하면 저절로 끊어짐」: 말을 시작하기 전에 듣기가 닫히면 한 번 더 듣는다.
    // 펼친 섬에서만(일하는 중·접힌 동그라미에서는 듣기 화면을 다시 열지 않는다).
    if (FloatingTalk.listenAgainQuiet(noMic, hasText, quietRetries) && keepListening && FloatingIsland.mayListen(state)) {
      quietRetries++;
      // 앞 듣기 화면이 마이크를 놓을 시간을 준다(바로 열면 「다른 곳에서 듣는 중」으로 막힌다).
      main.postDelayed(this::listen, FloatingTalk.RETRY_DELAY_MS);
      return;
    }
    keepListening = false;
    if (hasText) { if (!sending) say(FloatingTalk.HEARD); }
    else say(FloatingTalk.missed(noMic, error));
  }

  /** 사람이 누른 듣기(동그라미·얼굴): 이어 말하기를 새로 시작한다. */
  private void listenFresh() {
    keepListening = true;
    quietRetries = 0;
    listen();
  }

  /** [멈춤]: 듣기와 휴대폰 일을 멈추고, 진행 중인 답은 화면에 띄우지 않는다. */
  private void pause() {
    keepListening = false;
    listening = false;
    if (ears != null) ears.cancel();
    ListenActivity.stopListening();
    UUID old = sending ? turnId : null;
    turnId = null;
    sending = false;
    say(FloatingTalk.PAUSED);
    new Thread(() -> stopWork(old), "codi-floating-stop").start();
  }

  /** 돌던 턴을 멈춘다(그 턴이 시킨 휴대폰 일도 함께). 턴이 없으면 휴대폰 일만 멈춘다. 작업 스레드에서 부른다. */
  private void stopWork(UUID turn) {
    HttpURLConnection connection = null;
    try {
      connection = (HttpURLConnection) new URL(origin + FloatingTalk.stopPath(turn)).openConnection();
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(5000);
      connection.setReadTimeout(5000);
      connection.setInstanceFollowRedirects(false);
      connection.setDoOutput(true);
      connection.setRequestProperty("Origin", origin);
      String cookie = CookieManager.getInstance().getCookie(origin);
      if (cookie != null) connection.setRequestProperty("Cookie", cookie);
      connection.getOutputStream().close();
      connection.getResponseCode();
    } catch (Exception ignored) {
      // 못 멈췄으면 위쪽 줄이나 코디 대화의 ■ 정지로 한 번 더.
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  private void listen() {
    // 코디가 일하는 중이거나 섬이 접혔으면 듣기 화면을 열지 않는다(작업 화면을 가리지 않게).
    if (!FloatingIsland.mayListen(state)) return;
    lastPartial = null;
    listening = true;
    sayHeard(null);
    // 코디가 뒤에 있으면 마이크가 막히므로 듣는 동안만 투명 화면을 앞에 둔다(원장 2026-12-16).
    boolean opened = ListenActivity.open(context, new ListenActivity.Ears() {
      @Override public void ready() { main.post(() -> sayHeard(lastPartial)); }
      @Override public void partial(String heard) { main.post(() -> { lastPartial = heard; sayHeard(heard); }); }
      @Override public void heard(String said) { main.post(() -> FloatingCodi.this.heard(said)); }
      @Override public void failed(boolean noMic, int error) { main.post(() -> FloatingCodi.this.missed(noMic, error)); }
    });
    if (opened) return;
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      listening = false;
      say(FloatingTalk.NO_MIC);
      return;
    }
    if (ears == null) ears = SpeechRecognizer.createSpeechRecognizer(context);
    final SpeechJoin join = new SpeechJoin(); // 길게 말해도 앞부분을 지우지 않는다(ListenActivity와 같은 규칙)
    ears.setRecognitionListener(new RecognitionListener() {
      @Override public void onReadyForSpeech(Bundle params) { sayHeard(lastPartial); }
      @Override public void onBeginningOfSpeech() {}
      @Override public void onRmsChanged(float rmsdB) {}
      @Override public void onBufferReceived(byte[] buffer) {}
      @Override public void onEndOfSpeech() {}
      @Override public void onError(int error) {
        FloatingCodi.this.missed(error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, error);
      }
      @Override public void onPartialResults(Bundle partial) {
        ArrayList<String> heard = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (heard == null || heard.isEmpty()) return;
        join.partial(heard.get(0));
        lastPartial = join.text();
        sayHeard(lastPartial);
      }
      @Override public void onEvent(int eventType, Bundle params) {}
      @Override public void onResults(Bundle results) {
        ArrayList<String> heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        join.finalText(heard == null || heard.isEmpty() ? null : heard.get(0));
        if (FloatingTalk.worthSending(join.text())) FloatingCodi.this.heard(join.text());
        else FloatingCodi.this.missed(false, 0);
      }
    });
    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, FloatingTalk.SILENCE_MS)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, FloatingTalk.SILENCE_MS);
    try {
      ears.startListening(intent);
    } catch (RuntimeException e) {
      listening = false;
      say(FloatingTalk.NO_MIC);
    }
  }

  /** 말한 것을 코디에게 맡기고 답을 섬에 보인다. 휴대폰 작업이 시작되면 섬이 진행 줄로 바뀐다. */
  private void send(String said) {
    if (!FloatingTalk.worthSending(said)) return;
    keepListening = false;
    // 답하는 중이면 그 턴을 끊고(서버에서 멈춤) 새 말을 바로 보낸다.
    UUID interrupted = sending ? turnId : null;
    UUID turn = UUID.randomUUID();
    turnId = turn;
    sending = true;
    typed.setText("");
    typing = false;
    typeRow.setVisibility(View.GONE);
    if (FloatingIsland.islandShown(state)) attach(island, islandParams());
    show(FloatingTalk.THINKING, Line.ANSWER, "나: " + said.trim());
    TaskBubble.watch(context);
    boolean watching = watch != null;
    new Thread(() -> {
      if (interrupted != null) stopWork(interrupted);
      String shown;
      try {
        if (watching) {
          // 관전 중 말은 게임 화면과 함께 코디 대화로(코칭).
          byte[] now = shotWithoutPanel();
          shown = now == null ? talk(said, turn) : talk(GameWatch.ask(said), turn, java.util.Collections.singletonList(now));
        } else {
          shown = hands(said); // 코디 = 코디 손: 휴대폰에서 바로 한다.
        }
      } catch (Exception failure) {
        shown = FloatingTalk.FAILED;
      }
      String answer = shown;
      String full = "나: " + said.trim() + "\n\n코디: " + shown;
      main.post(() -> {
        if (!turn.equals(turnId)) return; // 끊었거나 멈춘 턴의 늦은 답
        sending = false;
        show(answer, Line.ANSWER, full);
      });
    }, "codi-floating-talk").start();
  }

  /** 말한 것을 코디 손에게 바로 맡긴다(서버가 휴대폰 작업 시작). 진행은 섬(없으면 위쪽 줄 TaskBubble)이 보인다. 작업 스레드에서 부른다. */
  private String hands(String said) throws Exception {
    HttpURLConnection connection = (HttpURLConnection) new URL(origin + FloatingTalk.startPath(said)).openConnection();
    try {
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(10_000);
      connection.setReadTimeout(30_000);
      connection.setInstanceFollowRedirects(false);
      connection.setDoOutput(true);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("Origin", origin);
      String cookie = CookieManager.getInstance().getCookie(origin);
      if (cookie != null) connection.setRequestProperty("Cookie", cookie);
      connection.getOutputStream().close();
      int code = connection.getResponseCode();
      String text = read(code >= 400 ? connection.getErrorStream() : connection.getInputStream());
      if (code == 401 || code == 403) return "코디 앱을 한 번 열어 로그인해 주세요.";
      return code == 200 ? FloatingTalk.started(text) : FloatingTalk.refusal(text);
    } finally {
      connection.disconnect();
    }
  }

  private String talk(String said, UUID turn) throws Exception {
    return talk(said, turn, java.util.Collections.emptyList());
  }

  /** 코디 대화에 보낸다. 사진이 있으면 함께(사진 첨부 대화), 없으면 글만. */
  private String talk(String said, UUID turn, List<byte[]> photos) throws Exception {
    HttpURLConnection connection = (HttpURLConnection) new URL(origin + FloatingTalk.PATH).openConnection();
    try {
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(10_000);
      connection.setReadTimeout((int) FloatingTalk.TIMEOUT_MS);
      connection.setInstanceFollowRedirects(false);
      connection.setDoOutput(true);
      String boundary = "codi" + UUID.randomUUID().toString().replace("-", "");
      connection.setRequestProperty("Content-Type", photos.isEmpty()
          ? "application/json; charset=utf-8" : "multipart/form-data; boundary=" + boundary);
      connection.setRequestProperty("Accept", "application/json");
      // 코디 대화 API 는 같은 출처만 받는다(코디 화면과 같은 주소).
      connection.setRequestProperty("Origin", origin);
      String cookie = CookieManager.getInstance().getCookie(origin);
      if (cookie != null) connection.setRequestProperty("Cookie", cookie);
      String json = FloatingTalk.request(said, turn);
      byte[] body = photos.isEmpty() ? json.getBytes(StandardCharsets.UTF_8) : GameWatch.multipart(boundary, json, photos);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(body);
      }
      int code = connection.getResponseCode();
      String text = read(code >= 400 ? connection.getErrorStream() : connection.getInputStream());
      if (code != 200) return code == 401 || code == 403 ? "코디 앱을 한 번 열어 로그인해 주세요." : FloatingTalk.refusal(text);
      String shown = FloatingTalk.answer(text);
      return shown == null ? "답을 코디 앱에 올렸어요. 「코디 열기」로 보세요." : shown;
    } finally {
      connection.disconnect();
    }
  }

  /** [관전]/[관전 끝]: 게임 화면을 같이 보기 시작하거나, 끝내고 모은 화면으로 고칠 점을 묻는다. */
  private void toggleWatch() {
    if (watch == null) {
      if (!HandsShot.canSee(context)) { say(GameWatch.NO_EYES); return; }
      watch = new GameWatch();
      watchStarted = System.currentTimeMillis();
      watchButton.setText(GameWatch.WATCH_END);
      moreRow.setVisibility(View.GONE);
      say(GameWatch.WATCHING);
      main.postDelayed(watchTick, 2000);
      // 안내를 잠깐 보인 뒤 동그라미로 접어 게임 화면을 비운다.
      main.postDelayed(() -> { if (watch != null && !sending && state == State.ISLAND_LISTENING) foldIsland(); }, 2500);
      return;
    }
    GameWatch done = watch;
    stopWatch();
    render();
    List<byte[]> frames = done.frames();
    if (frames.isEmpty()) { say(GameWatch.NOTHING_SEEN); return; }
    long minutes = (System.currentTimeMillis() - watchStarted) / 60_000;
    review(GameWatch.review(frames.size(), minutes), frames);
  }

  private void stopWatch() {
    watch = null;
    main.removeCallbacks(watchTick);
    if (watchButton != null) watchButton.setText(GameWatch.WATCH);
  }

  /** 몇 초마다 한 장. 사진은 휴대폰 안에만 모은다. */
  private void watchTick() {
    GameWatch now = watch;
    if (now == null) return;
    new Thread(() -> now.add(HandsShot.shot(context)), "codi-game-watch").start();
    main.postDelayed(watchTick, GameWatch.EVERY_MS);
  }

  /** 떠 있는 동그라미·섬을 잠깐 숨기고 찍는다(게임 화면을 가리지 않게). 작업 스레드에서 부른다. */
  private byte[] shotWithoutPanel() {
    main.post(() -> setShown(false));
    try {
      Thread.sleep(250);
      return HandsShot.shot(context);
    } catch (InterruptedException stop) {
      Thread.currentThread().interrupt();
      return null;
    } finally {
      main.post(() -> setShown(true));
    }
  }

  private void setShown(boolean shown) {
    float alpha = shown ? 1f : 0f;
    if (circle != null) circle.setAlpha(alpha);
    if (island != null) island.setAlpha(alpha);
  }

  /** 관전을 끝내고 모은 화면 전부로 고칠 점을 묻는다. */
  private void review(String asked, List<byte[]> frames) {
    UUID turn = UUID.randomUUID();
    turnId = turn;
    sending = true;
    if (state == State.IDLE) {
      state = FloatingIsland.tapCircle(state);
      render();
    }
    say(FloatingTalk.THINKING);
    new Thread(() -> {
      String shown;
      try {
        shown = talk(asked, turn, frames);
      } catch (Exception failure) {
        shown = FloatingTalk.FAILED;
      }
      String answer = shown;
      main.post(() -> {
        if (!turn.equals(turnId)) return;
        sending = false;
        show(answer, Line.ANSWER, "코디: " + answer);
      });
    }, "codi-game-review").start();
  }

  private static String read(InputStream in) throws Exception {
    if (in == null) return "";
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[4096];
    int n;
    while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
    return out.toString(StandardCharsets.UTF_8.name());
  }

  private void openCodi() {
    Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
    if (intent == null) return;
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    context.startActivity(intent);
  }

  private void remove() {
    stopWatch();
    main.removeCallbacks(glowTick);
    if (handsBusy != null) {
      context.unregisterReceiver(handsBusy);
      handsBusy = null;
    }
    if (ears != null) {
      ears.destroy();
      ears = null;
    }
    if (island != null) island.animate().cancel();
    detach(circle);
    detach(island);
    detach(stopChip);
    detach(closeTarget);
  }
}
