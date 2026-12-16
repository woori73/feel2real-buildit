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
import android.widget.Button;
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
    private PhoneNow.Look shownLook = PhoneNow.Look.HIDE;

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
        if (current != null) current.finish();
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
        String line = running ? now.optString("line", "") : "";
        if (running) idlePolls = 0;
        else idlePolls++;
        if (running) {
            everShown = true;
            main.post(() -> show(PhoneNow.look(true, yourTurn), PhoneNow.clip(line)));
        }
        if (PhoneNow.keepPolling(running, everShown, idlePolls)) {
            worker.postDelayed(this::poll, PhoneNow.POLL_MS);
        } else if (everShown) {
            main.post(() -> show(PhoneNow.Look.FINISHED, PhoneNow.DONE));
            main.postDelayed(TaskBubble::stop, PhoneNow.DONE_MS);
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    private void show(PhoneNow.Look look, String line) {
        if (stopped && !PhoneNow.DONE.equals(line)) return;
        WindowManager windows = context.getSystemService(WindowManager.class);
        if (windows == null) return;
        if (box == null) build();
        text.setText(line);
        boolean turn = PhoneNow.touchable(look);
        GradientDrawable back = new GradientDrawable();
        back.setColor(Color.parseColor(turn ? "#F2FFF1D6" : "#E62F6B57"));
        back.setCornerRadius(dp(18));
        box.setBackground(back);
        text.setTextColor(turn ? Color.parseColor("#3D2B00") : Color.WHITE);
        buttons.setVisibility(turn ? View.VISIBLE : View.GONE);
        stopTask.setVisibility(PhoneNow.showsStop(look) ? View.VISIBLE : View.GONE);
        closeBubble.setVisibility(look == PhoneNow.Look.FINISHED ? View.VISIBLE : View.GONE);
        WindowManager.LayoutParams params = params(turn);
        try {
            if (box.getParent() == null) windows.addView(box, params);
            else if (shownLook != look) windows.updateViewLayout(box, params);
            shownLook = look;
        } catch (RuntimeException e) {
            // 「다른 앱 위에 표시」가 방금 꺼졌으면 띄우지 않는다(코디 대화의 진행은 그대로).
        }
    }

    private WindowManager.LayoutParams params(boolean touchable) {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (!touchable) flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, type, flags, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP;
        params.y = dp(36);
        params.horizontalMargin = 0.04f;
        // 손이 닿지 않는 줄은 0.8 이하로 비쳐야 안드로이드가 아래 앱으로 누르기를 넘긴다.
        params.alpha = touchable ? 1f : 0.8f;
        return params;
    }

    private void build() {
        box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(10));
        text = new TextView(context);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setMaxLines(2);
        box.addView(text);
        buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        Button open = button(PhoneNow.OPEN, "#2F6B57");
        open.setOnClickListener(v -> openCodi());
        buttons.addView(open);
        stopTask = button(PhoneNow.STOP, "#C62828");
        stopTask.setOnClickListener(v -> {
            if (worker != null) worker.post(() -> post(PhoneNow.STOP_PATH));
            TaskBubble.stop();
        });
        buttons.addView(stopTask);
        closeBubble = button(PhoneNow.CLOSE, "#3D2B00");
        closeBubble.setOnClickListener(v -> TaskBubble.stop());
        buttons.addView(closeBubble);
        box.addView(buttons);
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

    private void remove() {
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
