package kr.co.feel2real.codi;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 「코디」 켜기 길잡이(안드로이드 쪽). 코디가 연 설정 화면 위에 「어디를 누르세요」를 계속 띄우고,
 * 잠금이 풀리면 다음 화면(접근성)을 스스로 연다. 「코디」가 켜지면 {@link CodiHands}가 코디로 돌아온다.
 */
final class HandsGuideWatch {
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static Runnable running;

  private HandsGuideWatch() {}

  /** 그 단계 화면을 열고 길잡이를 시작한다. 화면을 열었으면 true. */
  static boolean open(Context context, String step) {
    Context app = context.getApplicationContext();
    if (HandsGuide.ACCESSIBILITY.equals(step)) markReturn(app);
    try {
      app.startActivity(intent(app, step).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (RuntimeException missing) {
      return false;
    }
    start(app, step);
    return true;
  }

  /** 잠겨 있는가(모르면 null). */
  static Boolean restricted(Context context) {
    if (Build.VERSION.SDK_INT < 33) return false;
    try {
      AppOpsManager ops = context.getSystemService(AppOpsManager.class);
      int mode = ops.unsafeCheckOpNoThrow(HandsGuide.OP_RESTRICTED, context.getApplicationInfo().uid, context.getPackageName());
      return HandsGuide.restricted(Build.VERSION.SDK_INT, mode);
    } catch (RuntimeException unknown) {
      return null;
    }
  }

  static boolean handsOn(Context context) {
    return HandsWire.enabled(Settings.Secure.getString(context.getContentResolver(),
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), context.getPackageName());
  }

  /** 접근성 목록을 열되, 설정 앱이 지원하면 「코디」 줄로 바로 가 강조한다. */
  static Intent accessibility(Context context) {
    String service = context.getPackageName() + "/" + CodiHands.class.getName();
    Bundle args = new Bundle();
    args.putString(":settings:fragment_args_key", service);
    return new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .putExtra(":settings:fragment_args_key", service)
        .putExtra(":settings:show_fragment_args", args);
  }

  private static Intent intent(Context context, String step) {
    if (HandsGuide.RESTRICTED.equals(step)) {
      return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.getPackageName()));
    }
    return accessibility(context);
  }

  private static boolean satisfied(Context context, String step) {
    if (HandsGuide.RESTRICTED.equals(step)) return Boolean.FALSE.equals(restricted(context));
    return handsOn(context);
  }

  /** 코디 앱으로 돌아오면 안내를 멈춘다(원장 2026-12-16: 코디 대화 화면·자판 위에 계속 떴다). */
  static synchronized void stop() {
    if (running != null) MAIN.removeCallbacks(running);
    running = null;
  }

  private static synchronized void start(Context app, String step) {
    if (running != null) MAIN.removeCallbacks(running);
    final int[] tick = {0};
    final String[] now = {step};
    running = new Runnable() {
      @Override
      public void run() {
        String step = HandsGuide.stepFor(now[0], restricted(app));
        if (!step.equals(now[0])) {
          // 「코디」가 흐리게 잠겨 있다: 앱 정보 화면을 열어 잠금부터 풀게 한다(풀리면 onDone이 접근성 화면을 다시 연다).
          now[0] = step;
          tick[0] = 0;
          try {
            app.startActivity(intent(app, step).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
          } catch (RuntimeException ignored) {
            // 못 열면 안내 글만
          }
        }
        boolean ok = satisfied(app, now[0]);
        int turn = tick[0]++;
        if (!HandsGuide.keepGoing(turn, ok)) {
          if (ok) onDone(app, now, tick, this);
          return;
        }
        if (HandsGuide.showLine(turn)) Toast.makeText(app, HandsGuide.line(now[0]), Toast.LENGTH_LONG).show();
        MAIN.postDelayed(this, HandsGuide.TICK_MS);
      }
    };
    MAIN.postDelayed(running, 1200);
  }

  // 잠금이 풀리면 다음 화면을 연다(다른 앱 위에 그리기 권한이 있어야 뒤에서 화면을 열 수 있다. 없으면 「뒤로」를 부탁한다).
  private static void onDone(Context app, String[] now, int[] tick, Runnable self) {
    if (!HandsGuide.RESTRICTED.equals(now[0])) {
      Toast.makeText(app, HandsGuide.done(now[0], false), Toast.LENGTH_SHORT).show();
      return;
    }
    boolean canOpen = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(app);
    boolean opened = false;
    if (canOpen) {
      markReturn(app);
      try {
        app.startActivity(accessibility(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        opened = true;
      } catch (RuntimeException ignored) {
        opened = false;
      }
    }
    Toast.makeText(app, HandsGuide.done(now[0], opened), Toast.LENGTH_LONG).show();
    if (opened) {
      now[0] = HandsGuide.ACCESSIBILITY;
      tick[0] = 0;
      MAIN.postDelayed(self, HandsGuide.TICK_MS);
    }
  }

  /** 「코디」를 켜면 코디로 돌아오라는 표시(손은 다른 프로세스라 파일로 남긴다). */
  static void markReturn(Context context) {
    try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), HandsGuide.PENDING_FILE))) {
      out.write(Long.toString(System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
    } catch (Exception ignored) {
      // 표시를 못 남기면 돌아오기만 빠진다
    }
  }

  /** 손이 붙을 때: 표시가 10분 안이면 지우고 true. */
  static boolean takeReturn(Context context) {
    File file = new File(context.getFilesDir(), HandsGuide.PENDING_FILE);
    if (!file.exists()) return false;
    long marked = 0;
    try {
      byte[] buf = new byte[32];
      int n;
      try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
        n = in.read(buf);
      }
      marked = n > 0 ? Long.parseLong(new String(buf, 0, n, StandardCharsets.UTF_8).trim()) : 0;
    } catch (Exception ignored) {
      marked = 0;
    }
    //noinspection ResultOfMethodCallIgnored
    file.delete();
    return HandsGuide.shouldReturn(marked, System.currentTimeMillis());
  }
}
