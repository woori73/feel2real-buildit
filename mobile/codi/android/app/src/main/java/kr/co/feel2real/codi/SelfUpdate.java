package kr.co.feel2real.codi;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.app.NotificationCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 코디 앱 업데이트(원장 2026-12-25 「업데이트 버튼을 누르면 모두 알아서 설치」). 새 버전이 있으면 화면 위에 「업데이트」를 보이고,
 * 누르면 받기 → 지문(SHA-256) 대조 → 설치까지 코디가 한다.
 *
 * <p>안드로이드 12부터는 앱이 자기 자신을 바꿀 때 「설치할까요?」를 묻지 않게 할 수 있다(USER_ACTION_NOT_REQUIRED). 휴대폰이 그래도
 * 묻거나 그 아래 버전이면 시스템 창을 띄운다. 「이 출처 허용」이 꺼져 있으면 그 설정을 열고, 켜고 돌아오면 이어서 한다.
 * 서명이 지금 앱과 다르면 안드로이드가 설치를 거절한다.
 */
public final class SelfUpdate extends BroadcastReceiver {
  static final String INSTALL_STATUS = "kr.co.feel2real.codi.SELF_UPDATE_STATUS";
  private static final String CHANNEL = "codi_update";
  private static final long CHECK_EVERY_MS = 60 * 60 * 1000L;
  private static final long MAX_APK_BYTES = 200L * 1024 * 1024;

  /** 새 버전 안내(codi.json). */
  record Latest(int versionCode, String versionName, String sha256) {}

  /** 안내를 읽는다. 지금보다 새 버전이 아니거나 모양이 다르면 null. */
  static Latest newer(String json, int current) {
    try {
      JSONObject in = new JSONObject(json);
      Latest latest = new Latest(in.getInt("versionCode"), in.getString("versionName"), in.getString("sha256").toLowerCase(Locale.ROOT));
      return latest.versionCode > current && latest.sha256.matches("[0-9a-f]{64}") ? latest : null;
    } catch (JSONException other) {
      return null;
    }
  }

  static String hex(byte[] digest) {
    StringBuilder out = new StringBuilder();
    for (byte b : digest) out.append(String.format(Locale.ROOT, "%02x", b));
    return out.toString();
  }

  /**
   * 업데이트 전에 사람이 할 일(원장 2026-12-26 실사용). 코디 손이 든 앱은 Play 프로텍트가 막아서 잠깐 멈추고 「검사 없이 설치」를 눌러야
   * 하고, 손이 없는 기본 앱은 켠 채로 「앱 검사」만 누르면 된다(기본 앱은 미리 묻는 창 없이 줄에만 보인다).
   */
  static String steps(boolean hands) {
    return hands
        ? "1. 「Play 프로텍트 열기」를 누르고, 오른쪽 위 톱니바퀴에서 「Play 프로텍트로 앱 검사」를 「일시중지」로 바꿔 주세요. 다음 날 저절로 다시 켜져요.\n\n"
            + "2. 뒤로 돌아와 「업데이트」를 누르세요.\n\n"
            + "3. 「앱 검사 권장됨」이 나오면 「검사 없이 설치」를 누르세요."
        : "「앱 검사」가 나오면 「앱 검사」를 누르고 기다려 주세요.";
  }

  private static Activity activity;
  private static LinearLayout bar;
  private static TextView word;
  private static Button press;
  private static Latest latest;
  private static long checked;
  private static boolean waitingForSource;
  private static boolean asked;
  private static boolean working;
  private static AlertDialog guide;

  /** 알림의 「업데이트」를 눌러 앱이 열렸다. 앞으로 오면 묻지 않고 바로 업데이트한다. */
  static void opened(Intent intent) {
    if (intent == null || !intent.getBooleanExtra(UpdateNotice.ASKED, false)) return;
    intent.removeExtra(UpdateNotice.ASKED);
    asked = true;
    checked = 0;
  }

  /** 새 버전 안내를 읽는다. 없거나 연결이 안 되면 null. */
  static Latest look() {
    try {
      return newer(new String(read(BuildConfig.UPDATE_URL + "codi.json"), StandardCharsets.UTF_8), BuildConfig.VERSION_CODE);
    } catch (IOException | RuntimeException offline) {
      return null;
    }
  }

  /** 앱이 앞으로 올 때마다. 한 시간에 한 번만 새 버전을 본다. */
  static void resumed(Activity now) {
    if (activity != now) bar = null;
    activity = now;
    UpdateNotice.ready(now);
    if (waitingForSource) {
      waitingForSource = false;
      if (allowed(now)) start();
      else say("「이 출처 허용」을 켜면 업데이트할 수 있어요.", true);
      return;
    }
    if (latest != null && bar == null) show();
    if (System.currentTimeMillis() - checked < CHECK_EVERY_MS) return;
    checked = System.currentTimeMillis();
    new Thread(() -> {
      Latest found = look();
      now.runOnUiThread(() -> {
        boolean pressedNotice = asked;
        asked = false;
        if (found == null) return;
        latest = found;
        show();
        if (pressedNotice) guide();
      });
    }, "codi-update-check").start();
  }

  static void destroyed(Activity gone) {
    if (activity != gone) return;
    if (guide != null) guide.dismiss();
    guide = null;
    activity = null;
    bar = null;
  }

  private static boolean allowed(Context context) {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.getPackageManager().canRequestPackageInstalls();
  }

  private static String name(Context context) {
    return context.getString(R.string.app_name);
  }

  private static void show() {
    Activity here = activity;
    if (here == null || bar != null) return;
    float dp = here.getResources().getDisplayMetrics().density;
    bar = new LinearLayout(here);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding((int) (16 * dp), (int) (6 * dp), (int) (6 * dp), (int) (6 * dp));
    GradientDrawable back = new GradientDrawable();
    back.setColor(Color.rgb(17, 24, 39));
    back.setCornerRadius(18 * dp);
    bar.setBackground(back);
    bar.setElevation(8 * dp);
    word = new TextView(here);
    word.setTextColor(Color.WHITE);
    word.setText(name(here) + " 새 버전이 있어요");
    bar.addView(word, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    press = new Button(here);
    press.setText("업데이트");
    press.setTextColor(Color.WHITE);
    GradientDrawable green = new GradientDrawable();
    green.setColor(Color.rgb(22, 163, 74));
    green.setCornerRadius(14 * dp);
    press.setBackground(green);
    press.setOnClickListener(v -> guide());
    bar.addView(press);
    FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
    int side = (int) (12 * dp);
    WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(here.getWindow().getDecorView());
    int top = insets == null ? 0 : insets.getInsets(WindowInsetsCompat.Type.systemBars()).top;
    at.setMargins(side, top + side, side, 0);
    here.addContentView(bar, at);
  }

  private static void say(String text, boolean canPress) {
    Activity here = activity;
    if (here == null) return;
    here.runOnUiThread(() -> {
      show();
      if (word == null) return;
      word.setText(text);
      press.setVisibility(canPress ? android.view.View.VISIBLE : android.view.View.GONE);
    });
  }

  /** 코디 손이 든 앱이면 할 일을 먼저 보이고, 거기서 「업데이트」를 누르면 시작한다. 설정에 다녀와도 안내가 그대로 남는다. */
  private static void guide() {
    Activity here = activity;
    if (here == null || working) return;
    if (!BuildConfig.HANDS_APP) {
      pressed();
      return;
    }
    if (guide != null && guide.isShowing()) return;
    guide = new AlertDialog.Builder(here)
        .setTitle(name(here) + " 업데이트")
        .setMessage(steps(true))
        .setPositiveButton("업데이트", (dialog, which) -> pressed())
        .setNeutralButton("Play 프로텍트 열기", null)
        .show();
    guide.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> here.startActivity(HandsRisk.playProtect(here)));
  }

  private static void pressed() {
    Activity here = activity;
    if (here == null || working) return;
    if (allowed(here)) {
      start();
      return;
    }
    waitingForSource = true;
    here.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + here.getPackageName())));
  }

  private static void start() {
    Activity here = activity;
    Latest want = latest;
    if (here == null || want == null || working) return;
    working = true;
    say("새 버전을 받고 있어요…", false);
    Context app = here.getApplicationContext();
    new Thread(() -> {
      File apk = new File(app.getCacheDir(), "codi-update.apk");
      try {
        if (!want.sha256.equals(download(BuildConfig.UPDATE_URL + "codi.apk", apk))) throw new IOException("다른 파일");
        say("설치하고 있어요. 앱이 잠시 닫혀요." + (BuildConfig.HANDS_APP ? "" : " " + steps(false)), false);
        install(app, apk);
      } catch (IOException | RuntimeException failed) {
        failed();
      } finally {
        apk.delete();
      }
    }, "codi-update").start();
  }

  private static void failed() {
    working = false;
    say("업데이트하지 못했어요. 다시 눌러 주세요.", true);
  }

  private static HttpURLConnection open(String url) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
    connection.setConnectTimeout(15000);
    connection.setReadTimeout(30000);
    connection.setUseCaches(false);
    if (connection.getResponseCode() != 200) {
      connection.disconnect();
      throw new IOException("받지 못함");
    }
    return connection;
  }

  private static byte[] read(String url) throws IOException {
    HttpURLConnection connection = open(url);
    try (InputStream in = connection.getInputStream()) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      for (int n; (n = in.read(buffer)) > 0 && out.size() < 64 * 1024; ) out.write(buffer, 0, n);
      return out.toByteArray();
    } finally {
      connection.disconnect();
    }
  }

  /** 받으면서 지문을 잰다. */
  private static String download(String url, File target) throws IOException {
    HttpURLConnection connection = open(url);
    try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(target)) {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[64 * 1024];
      long total = 0;
      for (int n; (n = in.read(buffer)) > 0; ) {
        total += n;
        if (total > MAX_APK_BYTES) throw new IOException("너무 큼");
        digest.update(buffer, 0, n);
        out.write(buffer, 0, n);
      }
      return hex(digest.digest());
    } catch (NoSuchAlgorithmException never) {
      throw new IOException(never);
    } finally {
      connection.disconnect();
    }
  }

  private static void install(Context context, File apk) throws IOException {
    PackageInstaller installer = context.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    params.setAppPackageName(context.getPackageName());
    params.setSize(apk.length());
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
    int id = installer.createSession(params);
    try (PackageInstaller.Session session = installer.openSession(id)) {
      try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("codi.apk", 0, apk.length())) {
        byte[] buffer = new byte[64 * 1024];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        session.fsync(out);
      }
      Intent status = new Intent(context, SelfUpdate.class).setAction(INSTALL_STATUS);
      int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0);
      session.commit(PendingIntent.getBroadcast(context, id, status, flags).getIntentSender());
    } catch (IOException | RuntimeException failed) {
      installer.abandonSession(id);
      throw failed;
    }
  }

  @Override
  @SuppressWarnings("deprecation")
  public void onReceive(Context context, Intent intent) {
    if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
      reopen(context);
      return;
    }
    if (!INSTALL_STATUS.equals(intent.getAction())) return;
    int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
      Activity here = activity;
      if (confirm == null || here == null) {
        failed();
        return;
      }
      say(BuildConfig.HANDS_APP ? "「검사 없이 설치」를 눌러 주세요." : steps(false), false);
      here.startActivity(confirm);
    } else if (status != PackageInstaller.STATUS_SUCCESS) {
      failed();
    }
  }

  /** 새 버전이 되면 앱이 닫힌다. 다른 앱 위에 띄우기가 허용돼 있으면 스스로 다시 열고, 아니면 누르면 열리는 알림을 남긴다. */
  private static void reopen(Context context) {
    Intent codi = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    NotificationManager notifications = context.getSystemService(NotificationManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      notifications.createNotificationChannel(new NotificationChannel(CHANNEL, name(context) + " 업데이트", NotificationManager.IMPORTANCE_HIGH));
    }
    if (Settings.canDrawOverlays(context)) {
      context.startActivity(codi);
      return;
    }
    notifications.notify(CHANNEL.hashCode(), new NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(context.getApplicationInfo().icon)
        .setContentTitle(name(context) + " 업데이트를 마쳤어요")
        .setContentText("누르면 다시 열려요.")
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(PendingIntent.getActivity(context, 0, codi, PendingIntent.FLAG_IMMUTABLE))
        .build());
  }
}
