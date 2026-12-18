package kr.co.feel2real.codi;

import android.content.Context;
import android.content.Intent;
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
import android.text.method.ScrollingMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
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

/**
 * 떠 있는 코디(원장 2026-12-16 「지금 보는 앱에서 말로 지시하고 그 화면에서 결과 보기」). 코디 앱을 나가 다른 앱을 보는 동안 화면
 * 오른쪽 아래에 작은 「코디」 단추가 떠 있다. 누르면 바로 듣고, 말한 것을 코디 대화에 보내고, 코디의 답을 그 앱 화면 위에 보인다.
 * 휴대폰 작업이 시작되면 위쪽 줄(TaskBubble)이 진행·묻기를 보인다. 「다른 앱 위에 표시」를 켠 경우에만 뜨고, [닫기]를 누르면 코디 앱을
 * 다시 열 때까지 뜨지 않는다.
 */
final class FloatingCodi {
  private static FloatingCodi current;
  private static boolean closedByUser;

  private final Context context;
  private final String origin;
  private final Handler main = new Handler(Looper.getMainLooper());
  private LinearLayout panel;
  private TextView face;
  private TextView answer;
  private EditText typed;
  private LinearLayout actions;
  private SpeechRecognizer ears;
  private boolean expanded;
  /** 접힌 「코디」의 자리(오른쪽 아래 기준, px). 원장님이 끌어 옮기면 바뀐다. 처음 값은 params에서. */
  private int faceX = -1;
  private int faceY = -1;
  /** 펼친 창의 높이 자리(아래 기준, px). 글이 뜬 창이 가리는 곳을 비키도록 끌어 옮긴다(원장 2026-12-16). */
  private int panelY = -1;
  private TextView grip;
  private volatile boolean sending;
  /** 지금 화면에 답을 띄울 턴. 끊거나 멈추면 바뀌어 늦게 온 옛 답은 버린다. */
  private volatile UUID turnId;
  /** 말을 이어 하는 중: 한 마디를 받아 적으면 다시 듣는다(「보내기」·「멈춤」·「접기」나 조용해질 때까지). */
  private boolean keepListening;
  private int quietRetries;
  /** 이번 듣기에서 마지막으로 받아 적던 말(중간 결과). 끝 결과 없이 닫혀도 이 말로 보낸다. */
  private String lastPartial;
  /** 게임 관전 중이면 화면을 모은다(원장 2026-12-16). 아니면 null. */
  private volatile GameWatch watch;
  private long watchStarted;
  private Button watchButton;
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

  /** [닫기]: 코디 앱을 다시 열 때까지 띄우지 않는다. */
  private static void closeByUser() {
    if (current != null) current.finish();
    current = null;
    closedByUser = true;
  }

  /**
   * 코디가 휴대폰을 누르는 동안에는 숨긴다(떠 있는 창이 코디의 누르기를 가로채지 않게). 원장님 차례·묻기·끝나면 다시 보인다.
   * 위쪽 줄(TaskBubble)이 진행을 보인다.
   */
  static void working(boolean working) {
    FloatingCodi f = current;
    if (f == null) return;
    f.main.post(() -> {
      if (f.panel != null) f.panel.setVisibility(working ? View.GONE : View.VISIBLE);
    });
  }

  private void start() {
    main.post(this::showFace);
  }

  private void finish() {
    main.post(this::remove);
  }

  private int dp(int value) {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
  }

  private WindowManager.LayoutParams params(boolean typing) {
    int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
    int flags = typing ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL : WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    WindowManager.LayoutParams params = new WindowManager.LayoutParams(
        expanded ? WindowManager.LayoutParams.MATCH_PARENT : WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT, type, flags, PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.BOTTOM | Gravity.END;
    if (faceX < 0) { faceX = dp(12); faceY = dp(120); }
    params.x = expanded ? dp(12) : faceX;
    if (panelY < 0) panelY = dp(24);
    params.y = expanded ? panelY : faceY;
    if (expanded) params.horizontalMargin = 0.03f;
    return params;
  }

  private void showFace() {
    build();
    expanded = false;
    showFaceLook(watch != null);
    face.setVisibility(View.VISIBLE);
    answer.setVisibility(View.GONE);
    if (grip != null) grip.setVisibility(View.GONE);
    typed.setVisibility(View.GONE);
    actions.setVisibility(View.GONE);
    place(false);
  }

  /** 접힌 코디 모습(원장 2026-12-17 「마이크 대신 원래 코디 이미지」): 새싹 코디 얼굴 + 「코디」. 게임 관전 중이면 「👁 코디」 글만. */
  private void showFaceLook(boolean watching) {
    face.setText(FloatingTalk.faceLabel(watching));
    if (watching) {
      face.setCompoundDrawablesRelative(null, null, null, null);
      return;
    }
    android.graphics.drawable.Drawable look = context.getDrawable(R.drawable.codi_widget_face);
    if (look != null) look.setBounds(0, 0, dp(32), dp(32));
    face.setCompoundDrawablesRelative(look, null, null, null);
  }

  private void expand(boolean typing) {
    expanded = true;
    face.setVisibility(View.GONE);
    answer.setVisibility(View.VISIBLE);
    if (grip != null) grip.setVisibility(View.VISIBLE);
    typed.setVisibility(View.VISIBLE);
    actions.setVisibility(View.VISIBLE);
    place(typing);
  }

  private void place(boolean typing) {
    WindowManager windows = context.getSystemService(WindowManager.class);
    if (windows == null) return;
    try {
      if (panel.getParent() == null) windows.addView(panel, params(typing));
      else windows.updateViewLayout(panel, params(typing));
    } catch (RuntimeException e) {
      // 「다른 앱 위에 표시」가 꺼졌으면 띄우지 않는다.
    }
  }

  private void build() {
    if (panel != null) return;
    panel = new LinearLayout(context);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(12), dp(10), dp(12), dp(10));
    GradientDrawable back = new GradientDrawable();
    back.setColor(Color.parseColor("#F7FFFFFF"));
    back.setStroke(dp(1), Color.parseColor("#2F6B57"));
    back.setCornerRadius(dp(22));
    panel.setBackground(back);
    panel.setElevation(dp(6));

    face = new TextView(context);
    face.setCompoundDrawablePadding(dp(6));
    face.setGravity(Gravity.CENTER_VERTICAL);
    showFaceLook(false);
    face.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    face.setTextColor(Color.parseColor("#2F6B57"));
    face.setPadding(dp(6), dp(4), dp(6), dp(4));
    // 누르면 바로 듣는다(가장 짧은 길: 한 번 누르고 말하기).
    face.setOnClickListener(v -> {
      expand(false);
      listenFresh();
    });
    face.setOnTouchListener(dragger());
    panel.addView(face);

    // 펼친 창의 손잡이: 끌면 창이 위아래로 옮겨진다(글이 뜬 뒤에도 가린 곳을 볼 수 있게).
    grip = new TextView(context);
    grip.setText(FloatingTalk.GRIP);
    grip.setGravity(Gravity.CENTER);
    grip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    grip.setTextColor(Color.parseColor("#7A8F86"));
    grip.setPadding(0, 0, 0, dp(4));
    grip.setOnTouchListener(panelDragger());
    grip.setVisibility(View.GONE);
    panel.addView(grip);
    panel.setOnTouchListener(panelDragger());

    answer = new TextView(context);
    answer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
    answer.setTextColor(Color.parseColor("#1F2A24"));
    answer.setMaxLines(9);
    answer.setVerticalScrollBarEnabled(true);
    answer.setMovementMethod(new ScrollingMovementMethod());
    panel.addView(answer);

    typed = new EditText(context);
    typed.setHint(FloatingTalk.HINT);
    typed.setSingleLine(true);
    typed.setOnClickListener(v -> place(true));
    typed.setOnFocusChangeListener((v, focused) -> { if (focused) place(true); });
    panel.addView(typed);

    actions = new LinearLayout(context);
    actions.setOrientation(LinearLayout.VERTICAL);
    LinearLayout top = new LinearLayout(context);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.END);
    top.addView(button(FloatingTalk.FOLD, "#5F6B66", v -> { keepListening = false; showFace(); }));

    top.addView(button(FloatingTalk.PAUSE, "#C62828", v -> pause()));
    top.addView(button(FloatingTalk.CLOSE, "#5F6B66", v -> closeByUser()));
    top.addView(button(FloatingTalk.OPEN, "#2F6B57", v -> openCodi()));
    LinearLayout bottom = new LinearLayout(context);
    bottom.setOrientation(LinearLayout.HORIZONTAL);
    bottom.setGravity(Gravity.END);
    // 게임 관전(원장 2026-12-16): 화면을 같이 보고, 물으면 안 보이는 것을, 끝나면 고칠 점을 알려 준다.
    watchButton = button(GameWatch.WATCH, "#2F6B57", v -> toggleWatch());
    bottom.addView(watchButton);
    bottom.addView(button(FloatingTalk.SPEAK, "#2F6B57", v -> listenFresh()));
    bottom.addView(button(FloatingTalk.SEND, "#2F6B57", v -> send(typed.getText().toString())));
    actions.addView(top);
    actions.addView(bottom);
    panel.addView(actions);
  }

  /** 「코디」를 끌어 옮긴다. 조금만 움직였으면 누르기(바로 듣기)로 넘긴다. */
  private View.OnTouchListener dragger() {
    final float[] down = new float[2];
    final int[] start = new int[2];
    final boolean[] dragging = {false};
    return (v, e) -> {
      switch (e.getActionMasked()) {
        case android.view.MotionEvent.ACTION_DOWN:
          down[0] = e.getRawX(); down[1] = e.getRawY();
          start[0] = faceX; start[1] = faceY;
          dragging[0] = false;
          return true;
        case android.view.MotionEvent.ACTION_MOVE: {
          float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
          if (!dragging[0] && !FloatingTalk.isDrag(dx, dy, dp(FloatingTalk.DRAG_SLOP_DP))) return true;
          dragging[0] = true;
          android.util.DisplayMetrics m = context.getResources().getDisplayMetrics();
          int[] at = FloatingTalk.moved(start[0], start[1], dx, dy,
              Math.max(0, m.widthPixels - panel.getWidth()), Math.max(0, m.heightPixels - panel.getHeight()));
          faceX = at[0]; faceY = at[1];
          place(false);
          return true;
        }
        case android.view.MotionEvent.ACTION_UP:
          if (!dragging[0]) v.performClick();
          return true;
        default:
          return false;
      }
    };
  }

  /** 펼친 창을 위아래로 끌어 옮긴다(아래 기준이라 손가락이 내려가면 y는 줄어든다). */
  private View.OnTouchListener panelDragger() {
    final float[] down = new float[1];
    final int[] start = new int[1];
    return (v, e) -> {
      switch (e.getActionMasked()) {
        case android.view.MotionEvent.ACTION_DOWN:
          down[0] = e.getRawY();
          start[0] = panelY;
          return true;
        case android.view.MotionEvent.ACTION_MOVE: {
          int maxY = Math.max(0, context.getResources().getDisplayMetrics().heightPixels - panel.getHeight());
          panelY = FloatingTalk.moved(0, start[0], 0, e.getRawY() - down[0], 0, maxY)[1];
          place(false);
          return true;
        }
        default:
          return e.getActionMasked() == android.view.MotionEvent.ACTION_UP;
      }
    };
  }

  private Button button(String label, String color, View.OnClickListener click) {
    Button button = new Button(context);
    button.setText(label);
    button.setAllCaps(false);
    button.setTextColor(Color.parseColor(color));
    button.setBackgroundColor(Color.TRANSPARENT);
    button.setOnClickListener(click);
    return button;
  }

  private void say(String line) {
    answer.setText(line);
    answer.scrollTo(0, 0);
  }

  /** 받아 적은 말은 보내기 없이 바로 코디 손에게 맡긴다(원장 2026-12-17 「말하면 바로 실행」). 입력칸에 쓰던 글이 있으면 이어 붙인다. */
  private void heard(String said) {
    lastPartial = null;
    if (!FloatingTalk.worthSending(said)) { missed(false, 0); return; }
    keepListening = false;
    send(FloatingTalk.joined(typed.getText(), said));
  }

  /** 못 들음: 이미 받아 적은 말이 있으면 그대로 두고 듣기만 끝낸다. 아무 말도 못 들었으면 한 번은 저절로 다시 듣는다. */
  private void missed(boolean noMic, int error) {
    // 원장 실사용 2026-12-17: 말풍선에 「유튜브 열어」가 잠깐 보였다가 「듣고 있어요」로 돌아가며 지워졌다 — 받아쓰기가 끝 결과 없이
    // 닫혔다. 중간에 받아 적은 말이 있으면 그 말을 들은 것으로 보낸다.
    String partial = FloatingTalk.fallback(lastPartial);
    lastPartial = null;
    if (partial != null) { heard(partial); return; }
    boolean hasText = typed != null && typed.getText().toString().trim().length() > 0;
    // 원장 실사용 2026-12-17 「짧게 말하면 저절로 끊어짐」: 말을 시작하기 전에 듣기가 닫히면 한 번 더 듣는다.
    if (FloatingTalk.listenAgainQuiet(noMic, hasText, quietRetries) && keepListening && expanded) {
      quietRetries++;
      // 앞 듣기 화면이 마이크를 놓을 시간을 준다(바로 열면 「다른 곳에서 듣는 중」으로 막힌다).
      main.postDelayed(this::listen, FloatingTalk.RETRY_DELAY_MS);
      return;
    }
    keepListening = false;
    if (hasText) { if (!sending) say(FloatingTalk.HEARD); }
    else say(FloatingTalk.missed(noMic, error));
  }

  /** 사람이 누른 듣기(얼굴·「말하기」): 이어 말하기를 새로 시작한다. */
  private void listenFresh() {
    keepListening = true;
    quietRetries = 0;
    listen();
  }

  /** [멈춤]: 듣기와 휴대폰 일을 멈추고, 진행 중인 답은 화면에 띄우지 않는다. */
  private void pause() {
    keepListening = false;
    if (ears != null) ears.cancel();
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
    lastPartial = null;
    // 코디가 뒤에 있으면 마이크가 막히므로 듣는 동안만 투명 화면을 앞에 둔다(원장 2026-12-16).
    boolean opened = ListenActivity.open(context, new ListenActivity.Ears() {
      @Override public void ready() { main.post(() -> say(FloatingTalk.LISTENING)); }
      @Override public void partial(String heard) { main.post(() -> { lastPartial = heard; say("🎤 " + heard); }); }
      @Override public void heard(String said) { main.post(() -> FloatingCodi.this.heard(said)); }
      @Override public void failed(boolean noMic, int error) { main.post(() -> FloatingCodi.this.missed(noMic, error)); }
    });
    if (opened) return;
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      say(FloatingTalk.NO_MIC);
      return;
    }
    if (ears == null) ears = SpeechRecognizer.createSpeechRecognizer(context);
    final SpeechJoin join = new SpeechJoin(); // 길게 말해도 앞부분을 지우지 않는다(ListenActivity와 같은 규칙)
    ears.setRecognitionListener(new RecognitionListener() {
      @Override public void onReadyForSpeech(Bundle params) { say(FloatingTalk.LISTENING); }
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
        say("🎤 " + lastPartial);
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
      say(FloatingTalk.NO_MIC);
    }
  }

  /** 말한 것을 코디 대화에 보내고 답을 이 화면에 보인다. 휴대폰 작업이 시작되면 위쪽 줄이 진행을 보인다. */
  private void send(String said) {
    if (!FloatingTalk.worthSending(said)) return;
    keepListening = false;
    // 답하는 중이면 그 턴을 끊고(서버에서 멈춤) 새 말을 바로 보낸다.
    UUID interrupted = sending ? turnId : null;
    UUID turn = UUID.randomUUID();
    turnId = turn;
    sending = true;
    typed.setText("");
    place(false);
    say("나: " + said.trim() + "\n\n" + FloatingTalk.THINKING);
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
      String line = "나: " + said.trim() + "\n\n코디: " + shown;
      main.post(() -> {
        if (!turn.equals(turnId)) return; // 끊었거나 멈춘 턴의 늦은 답
        sending = false;
        say(line);
      });
    }, "codi-floating-talk").start();
  }

  /** 말한 것을 코디 손에게 바로 맡긴다(서버가 휴대폰 작업 시작). 진행은 위쪽 줄(TaskBubble)이 보인다. 작업 스레드에서 부른다. */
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
      say(GameWatch.WATCHING);
      main.postDelayed(watchTick, 2000);
      // 안내를 잠깐 보인 뒤 손 모양으로 접어 게임 화면을 비운다.
      main.postDelayed(() -> { if (watch != null && !sending) showFace(); }, 2500);
      return;
    }
    GameWatch done = watch;
    stopWatch();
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

  /** 떠 있는 창을 잠깐 숨기고 찍는다(창이 게임 화면을 가리지 않게). 작업 스레드에서 부른다. */
  private byte[] shotWithoutPanel() {
    main.post(() -> { if (panel != null) panel.setAlpha(0f); });
    try {
      Thread.sleep(250);
      return HandsShot.shot(context);
    } catch (InterruptedException stop) {
      Thread.currentThread().interrupt();
      return null;
    } finally {
      main.post(() -> { if (panel != null) panel.setAlpha(1f); });
    }
  }

  /** 관전을 끝내고 모은 화면 전부로 고칠 점을 묻는다. */
  private void review(String asked, List<byte[]> frames) {
    UUID turn = UUID.randomUUID();
    turnId = turn;
    sending = true;
    expand(false);
    say(FloatingTalk.THINKING);
    new Thread(() -> {
      String shown;
      try {
        shown = talk(asked, turn, frames);
      } catch (Exception failure) {
        shown = FloatingTalk.FAILED;
      }
      String line = "코디: " + shown;
      main.post(() -> {
        if (!turn.equals(turnId)) return;
        sending = false;
        say(line);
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
    if (ears != null) {
      ears.destroy();
      ears = null;
    }
    if (panel == null || panel.getParent() == null) return;
    WindowManager windows = context.getSystemService(WindowManager.class);
    try {
      if (windows != null) windows.removeView(panel);
    } catch (RuntimeException ignored) {
      // 이미 거둬졌다.
    }
  }
}
