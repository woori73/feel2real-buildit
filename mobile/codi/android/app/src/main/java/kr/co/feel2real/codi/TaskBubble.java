package kr.co.feel2real.codi;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.getcapacitor.CapConfig;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/**
 * 「작업 화면 위 코디」(원장 2026-12-16): 코디 앱을 나가 다른 앱에서 휴대폰 작업이 돌아가는 동안, 화면 위쪽에 한 줄로
 * 「코디가 하는 일」과 「원장님 차례」를 보인다. 코디가 누르는 동안에는 손이 닿지 않는 반투명 줄이라 코디의 누르기를 막지 않고,
 * 원장님 차례(로그인·인증)에는 누를 수 있는 줄이 되어 [코디 열기]·[멈추기]를 준다. 「다른 앱 위에 표시」를 켠 경우에만 띄운다.
 * 코디 앱이 다시 보이면 거둔다(코디 대화에 같은 진행이 보인다).
 */
final class TaskBubble {
    private static TaskBubble current;

    private final Context context;
    private final String origin;
    private final HandlerThread thread = new HandlerThread("codi-task-bubble");
    private final Handler main = new Handler(Looper.getMainLooper());
    private Handler worker;
    private volatile boolean stopped;
    private boolean everShown;
    private int idlePolls;
    private LinearLayout box;
    private TextView text;
    private LinearLayout buttons;
    private Button stopTask;
    private Button closeBubble;
    private LinearLayout yesNo;
    private LinearLayout replyRow;
    private EditText replyText;
    private SpeechRecognizer ears;
    private String shownLine = "";
    private volatile String lastResult;
    private PhoneNow.Look shownLook = PhoneNow.Look.HIDE;
    /** 줄의 높이 자리(위 기준, px). 끌어서 가린 곳을 비킨다(원장 2026-12-16 카톡 위 「알겠어요」 창). */
    private int bubbleY = -1;
    /** 끝 표시를 눌러 전체 글을 펼쳤는가(원장 2026-12-18 「길어지면 잘림 → 누르면 전체 내용」). */
    private boolean expanded;

    private TaskBubble(Context context) {
        this.context = context.getApplicationContext();
        this.origin = CodiWidgetLines.origin(CapConfig.loadDefault(this.context).getAllowNavigation());
    }

    /** 코디 앱이 안 보이게 됐을 때: 휴대폰 작업이 있으면 다른 앱 위에 띄우며 지켜본다. */
    static void watch(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) return;
        stop();
        current = new TaskBubble(context);
        current.start();
    }

    /** 코디 앱이 다시 보일 때: 거두고 그만 본다. */
    static void stop() {
        if (current != null) {
            current.finish();
            // 그만 보면 섬도 진행 줄에 머물지 않게 동그라미로 돌린다(다음 작업은 새로 보며 다시 알린다).
            FloatingCodi.working(false, null);
        }
        current = null;
    }

    private void start() {
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::poll);
    }

    private void finish() {
        stopped = true;
        thread.quitSafely();
        main.post(this::remove);
    }

    private void poll() {
        if (stopped) return;
        JSONObject now = get(PhoneNow.PATH);
        boolean running = now != null && now.optBoolean("running", false);
        boolean yourTurn = running && now.optBoolean("yourTurn", false);
        String ask = running ? now.optString("ask", "") : "";
        boolean askFree = running && now.optBoolean("askFree", false);
        String line = running ? now.optString("line", "") : "";
        if (!running && now != null && now.has("result")) lastResult = now.optString("result", "");
        if (running) idlePolls = 0;
        else idlePolls++;
        if (running) {
            everShown = true;
            PhoneNow.Look look = PhoneNow.look(true, yourTurn, ask, askFree);
            // 코디가 누르는 동안의 진행은 떠 있는 코디의 위 섬이 보인다(원장 2026-12-18). 섬이 없을 때만 이 줄이 보인다.
            boolean island = FloatingCodi.working(look == PhoneNow.Look.WATCHING, line);
            String shown = look == PhoneNow.Look.ASK || look == PhoneNow.Look.ASK_TEXT ? "코디: " + ask : line;
            if (island && look == PhoneNow.Look.WATCHING) main.post(this::hide);
            else main.post(() -> show(look, PhoneNow.clip(shown)));
        }
        if (PhoneNow.keepPolling(running, everShown, idlePolls)) {
            worker.postDelayed(this::poll, PhoneNow.POLL_MS);
        } else if (everShown) {
            // 그 앱 화면에 「마쳤어요 · 코디 화면으로 갑니다」를 잠깐 보이고 코디 화면으로 간다(원장 2026-12-18).
            // 그 앱 화면에 끝 표시와 코디가 남긴 말을 보이고, 누르지 않으면 코디 화면으로 간다(원장 2026-12-18).
            String done = PhoneNow.finished(lastResult);
            FloatingCodi.working(false, null);
            main.post(() -> show(PhoneNow.Look.FINISHED, done));
            main.postDelayed(() -> {
                // 눌러서 전체 글을 읽는 중이면 넘어가지 않는다([코디 열기]·[닫기]로 직접).
                if (stopped || expanded) return;
                openCodi();
                TaskBubble.stop();
            }, PhoneNow.DONE_MS);
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    private void show(PhoneNow.Look look, String line) {
        if (!PhoneNow.mayShow(stopped)) return;
        WindowManager windows = context.getSystemService(WindowManager.class);
        if (windows == null) return;
        if (box == null) build();
        if (!line.equals(shownLine)) {
            text.setText(line);
            shownLine = line;
        }
        boolean turn = PhoneNow.touchable(look);
        GradientDrawable back = new GradientDrawable();
        back.setColor(Color.parseColor(turn ? "#F2FFF1D6" : "#E62F6B57"));
        back.setCornerRadius(dp(18));
        box.setBackground(back);
        text.setTextColor(turn ? Color.parseColor("#3D2B00") : Color.WHITE);
        buttons.setVisibility(turn ? View.VISIBLE : View.GONE);
        stopTask.setVisibility(PhoneNow.showsStop(look) ? View.VISIBLE : View.GONE);
        yesNo.setVisibility(look == PhoneNow.Look.ASK ? View.VISIBLE : View.GONE);
        replyRow.setVisibility(PhoneNow.typing(look) ? View.VISIBLE : View.GONE);
        if (!PhoneNow.typing(look)) replyText.setText("");
        closeBubble.setVisibility(look == PhoneNow.Look.FINISHED ? View.VISIBLE : View.GONE);
        WindowManager.LayoutParams params = params(turn, PhoneNow.typing(look));
        try {
            if (box.getParent() == null) windows.addView(box, params);
            else if (shownLook != look) windows.updateViewLayout(box, params);
            shownLook = look;
        } catch (RuntimeException e) {
            // 「다른 앱 위에 표시」가 방금 꺼졌으면 띄우지 않는다(코디 대화의 진행은 그대로).
        }
    }

    /** 섬이 진행을 보이는 동안 이 줄은 거둔다(같은 진행이 두 번 보이지 않게). */
    private void hide() {
        if (box == null || box.getParent() == null) return;
        WindowManager windows = context.getSystemService(WindowManager.class);
        try {
            if (windows != null) windows.removeView(box);
        } catch (RuntimeException ignored) {
            // 이미 거둬졌다.
        }
        shownLook = PhoneNow.Look.HIDE;
    }

    private WindowManager.LayoutParams params(boolean touchable, boolean typing) {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        // 답을 쓸 때만 키보드가 뜨게 초점을 받는다. 그 밖에는 아래 앱의 키보드·누르기를 막지 않는다.
        int flags = typing ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL : WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (!touchable) flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, type, flags, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP;
        if (bubbleY < 0) bubbleY = dp(36);
        params.y = bubbleY;
        params.horizontalMargin = 0.04f;
        // 손이 닿지 않는 줄은 0.8 이하로 비쳐야 안드로이드가 아래 앱으로 누르기를 넘긴다.
        params.alpha = touchable ? 1f : 0.8f;
        return params;
    }

    /** 누를 수 있는 줄을 위아래로 끌어 옮긴다(위 기준이라 손가락이 내려가면 y도 는다). */
    private View.OnTouchListener dragger() {
        final float[] down = new float[1];
        final int[] start = new int[1];
        return (v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawY();
                    start[0] = bubbleY;
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    WindowManager windows = context.getSystemService(WindowManager.class);
                    if (windows == null || box == null || box.getParent() == null) return true;
                    int maxY = Math.max(0, context.getResources().getDisplayMetrics().heightPixels - box.getHeight());
                    bubbleY = FloatingTalk.moved(0, start[0], 0, down[0] - e.getRawY(), 0, maxY)[1];
                    WindowManager.LayoutParams lp = (WindowManager.LayoutParams) box.getLayoutParams();
                    lp.y = bubbleY;
                    try {
                        windows.updateViewLayout(box, lp);
                    } catch (RuntimeException gone) {
                        // 창이 막 내려갔으면 그대로 둔다.
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                    // 거의 움직이지 않았으면 끌기가 아니라 누르기다.
                    if (Math.abs(e.getRawY() - down[0]) < dp(8)) v.performClick();
                    return true;
                default:
                    return false;
            }
        };
    }

    private void build() {
        box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(10));
        text = new TextView(context);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setMaxLines(PhoneNow.FOLDED_LINES);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // 끝 표시를 누르면 코디가 남긴 말 전체를 펼친다(다시 누르면 접는다).
        text.setOnClickListener(v -> {
            if (shownLook != PhoneNow.Look.FINISHED) return;
            expanded = !expanded;
            text.setMaxLines(expanded ? PhoneNow.OPEN_LINES : PhoneNow.FOLDED_LINES);
        });
        box.addView(text);
        View.OnTouchListener drag = dragger();
        text.setOnTouchListener(drag);
        box.setOnTouchListener(drag);
        buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        Button open = button(PhoneNow.OPEN, "#2F6B57");
        open.setOnClickListener(v -> {
            openCodi();
            if (shownLook == PhoneNow.Look.FINISHED) close();
        });
        buttons.addView(open);
        stopTask = button(PhoneNow.STOP, "#C62828");
        stopTask.setOnClickListener(v -> {
            if (worker != null) worker.post(() -> post(PhoneNow.STOP_PATH));
            TaskBubble.stop();
        });
        buttons.addView(stopTask);
        closeBubble = button(PhoneNow.CLOSE, "#3D2B00");
        closeBubble.setOnClickListener(v -> close());
        buttons.addView(closeBubble);
        box.addView(buttons);

        // 마지막 단추 묻기: [예]·[아니요](원장 2026-12-16 「앱 화면에서 요청하고 승인받도록」)
        yesNo = new LinearLayout(context);
        yesNo.setOrientation(LinearLayout.HORIZONTAL);
        yesNo.setGravity(Gravity.END);
        Button yes = button(PhoneNow.YES, "#2F6B57");
        yes.setOnClickListener(v -> answer(PhoneNow.answerPath(true)));
        Button no = button(PhoneNow.NO, "#C62828");
        no.setOnClickListener(v -> answer(PhoneNow.answerPath(false)));
        yesNo.addView(no);
        yesNo.addView(yes);
        box.addView(yesNo);

        // 원장님만 아는 것 묻기: 쓰거나 말해서 답한다.
        replyRow = new LinearLayout(context);
        replyRow.setOrientation(LinearLayout.HORIZONTAL);
        replyText = new EditText(context);
        replyText.setHint(PhoneNow.REPLY_HINT);
        replyText.setSingleLine(true);
        replyText.setTextColor(Color.parseColor("#3D2B00"));
        replyRow.addView(replyText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button speak = button(PhoneNow.SPEAK, "#2F6B57");
        speak.setOnClickListener(v -> listen());
        replyRow.addView(speak);
        Button send = button(PhoneNow.SEND, "#2F6B57");
        send.setOnClickListener(v -> sendReply(replyText.getText().toString()));
        replyRow.addView(send);
        box.addView(replyRow);
    }

    private void answer(String path) {
        yesNo.setVisibility(View.GONE);
        text.setText("코디: 알겠어요");
        if (worker != null) worker.post(() -> post(path));
    }

    private void sendReply(String said) {
        if (said == null || said.trim().isEmpty()) return;
        replyText.setText("");
        replyRow.setVisibility(View.GONE);
        text.setText("코디: 알겠어요 — " + PhoneNow.clip(said));
        if (worker != null) worker.post(() -> post(PhoneNow.replyPath(said)));
    }

    /** 「말하기」: 휴대폰 받아쓰기로 듣고 바로 보낸다. 마이크 권한이 없으면 글로 쓰게 둔다. */
    private void listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            replyText.setHint("받아쓰기를 쓸 수 없어요. 글로 써 주세요.");
            return;
        }
        if (ears == null) ears = SpeechRecognizer.createSpeechRecognizer(context);
        ears.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(android.os.Bundle params) { replyText.setHint("듣고 있어요…"); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onError(int error) { replyText.setHint("못 들었어요. 다시 「말하기」나 글로 써 주세요."); }
            @Override public void onPartialResults(android.os.Bundle partial) {}
            @Override public void onEvent(int eventType, android.os.Bundle params) {}
            @Override public void onResults(android.os.Bundle results) {
                java.util.ArrayList<String> heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (heard != null && !heard.isEmpty()) sendReply(heard.get(0));
            }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        try {
            ears.startListening(intent);
        } catch (RuntimeException e) {
            replyText.setHint("받아쓰기를 시작하지 못했어요. 글로 써 주세요.");
        }
    }

    private Button button(String label, String color) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.parseColor(color));
        button.setBackgroundColor(Color.TRANSPARENT);
        return button;
    }

    private void openCodi() {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (intent == null) return;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        context.startActivity(intent);
    }

    /** 이 줄을 거둔다. 지켜보는 줄이 이미 바뀌었어도(주인 없는 줄) 자기 자신은 꼭 닫힌다. */
    private void close() {
        if (current == this) stop();
        else finish();
    }

    private void remove() {
        if (ears != null) {
            ears.destroy();
            ears = null;
        }
        if (box == null || box.getParent() == null) return;
        WindowManager windows = context.getSystemService(WindowManager.class);
        try {
            if (windows != null) windows.removeView(box);
        } catch (RuntimeException ignored) {
            // 이미 거둬졌다.
        }
    }

    private JSONObject get(String path) {
        HttpURLConnection connection = null;
        try {
            connection = open(path, "GET");
            if (connection.getResponseCode() != 200) return null;
            return new JSONObject(read(connection.getInputStream()));
        } catch (Exception e) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void post(String path) {
        HttpURLConnection connection = null;
        try {
            connection = open(path, "POST");
            connection.setDoOutput(true);
            connection.getOutputStream().close();
            connection.getResponseCode();
        } catch (Exception ignored) {
            // 멈추지 못했으면 코디 대화의 멈추기로 한 번 더.
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private HttpURLConnection open(String path, String method) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(origin + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        // 서버는 쓰기 요청(POST)에 같은 출처(Origin)가 없으면 403으로 막는다. 이게 빠져 [예]·[아니요]·[멈추기]·답이
        // 서버에 닿지 않고 줄이 「알겠어요」에 멈춰 있었다(원장 2026-12-16 카톡 위). 떠 있는 코디와 같은 방식.
        connection.setRequestProperty("Origin", origin);
        String cookie = CookieManager.getInstance().getCookie(origin);
        if (cookie != null) connection.setRequestProperty("Cookie", cookie);
        return connection;
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
