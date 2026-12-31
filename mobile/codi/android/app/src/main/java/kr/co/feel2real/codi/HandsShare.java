package kr.co.feel2real.codi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import androidx.core.app.NotificationCompat;

/**
 * 코디 손 화면 공유 표시와 멈추기(원장 2026-12-22). 연결된 비서가 화면을 읽는 동안 알림으로 알리고, 사용자가 알림에서 바로 멈추거나 다시
 * 공유한다. 멈춘 동안에는 화면 글·사진도 조작도 내보내지 않는다. 화면 내용은 남기지 않는다. 코디 손과 같은 :hands 프로세스에서만 쓴다.
 */
final class HandsShare {
  /** 알림 단추가 코디 손에게 보내는 방송(코디 앱 안에서만). */
  static final String PAUSE = "kr.co.feel2real.codi.HANDS_SHARE_PAUSE";
  static final String RESUME = "kr.co.feel2real.codi.HANDS_SHARE_RESUME";
  /** 서버가 아는 거절 이유. */
  static final String PAUSED = "share_paused";
  /** 마지막으로 읽은 뒤 이만큼 지나면 「보고 있어요」 알림이 스스로 사라진다. */
  static final long IDLE_MS = 60_000;
  /** 연달아 읽을 때 알림을 다시 올리는 간격. */
  static final long REFRESH_MS = 15_000;
  private static final String CHANNEL = "codi_hands_share";
  private static final String PREFS = "codi_hands_share";
  private static final int NOTIFICATION_ID = 7341;

  private final Context context;
  private volatile boolean paused;
  private long shownAt;
  /** 지금 보는 쪽이 비서가 아니라 「화면 이어받기」로 연 주인인가(알림 글이 다르다). */
  private boolean taking;

  HandsShare(Context context) {
    this.context = context;
    // 휴대폰을 다시 켜도 멈춘 상태를 지킨다.
    paused = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PAUSED, false);
    if (paused) show();
  }

  /** 멈춘 동안 막을 명령인가: 연결 확인(codi/a11y)만 답하고 화면·앱 목록·조작은 모두 막는다. */
  static boolean blocks(boolean paused, String method) {
    return paused && !"codi/a11y".equals(method);
  }

  /** 화면을 내보내는 명령인가(알림을 띄울 때). */
  static boolean reads(String method) {
    return "state".equals(method) || "screenshot".equals(method) || "take/frame".equals(method);
  }

  static String title(boolean stopped, boolean taking) {
    return stopped ? "화면 공유를 멈췄어요" : taking ? "다른 기기에서 이 화면을 보고 있어요" : "AI 비서가 화면을 보고 있어요";
  }

  /** 알림을 (다시) 올릴 때인가: 처음이거나 마지막으로 올린 지 REFRESH_MS가 지났을 때. */
  static boolean due(long now, long shownAt) {
    return shownAt <= 0 || now - shownAt >= REFRESH_MS;
  }

  /** 명령을 하기 전과 결과를 보내기 전에 부른다. 그 사이에 멈췄으면 찍은 화면도 보내지 않는다. */
  void check(String method) {
    if (!blocks(paused, method)) return;
    show(); // 사람이 알림을 지웠어도 「다시 공유」를 찾을 수 있게
    throw new IllegalStateException(PAUSED);
  }

  boolean paused() {
    return paused;
  }

  /** 비서가 화면을 읽는다고 알린다. */
  synchronized void watched(String method) {
    long now = SystemClock.elapsedRealtime();
    if (paused || !reads(method)) return;
    boolean person = "take/frame".equals(method);
    if (person == taking && !due(now, shownAt)) return;
    taking = person;
    shownAt = now;
    show();
  }

  synchronized void set(boolean pause) {
    paused = pause;
    shownAt = 0;
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PAUSED, pause).apply();
    if (pause) show();
    else hide();
  }

  void hide() {
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    if (manager != null) manager.cancel(NOTIFICATION_ID);
  }

  private void show() {
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    if (manager == null) return;
    boolean stopped = paused;
    if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null) {
      NotificationChannel channel = new NotificationChannel(CHANNEL, "코디 손 화면 공유", NotificationManager.IMPORTANCE_LOW);
      channel.setShowBadge(false);
      manager.createNotificationChannel(channel);
    }
    Intent press = new Intent(stopped ? RESUME : PAUSE).setPackage(context.getPackageName());
    PendingIntent action = PendingIntent.getBroadcast(context, stopped ? 2 : 1, press,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    NotificationCompat.Builder out = new NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.mipmap.ic_launcher_foreground)
        .setContentTitle(title(stopped, taking))
        .setContentText(stopped ? "비서가 화면을 보거나 누를 수 없어요."
            : taking ? "내가 연 것이 아니면 「화면 공유 멈추기」를 누르세요." : "로그인·개인 화면을 열기 전에 멈출 수 있어요.")
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .addAction(new NotificationCompat.Action.Builder(0, stopped ? "다시 공유" : "화면 공유 멈추기", action)
            // 잠긴 휴대폰에서 다른 사람이 다시 켜지 못하게(안드로이드 12+). 멈추기는 잠금 화면에서도 된다.
            .setAuthenticationRequired(stopped).build());
    if (!stopped) out.setTimeoutAfter(IDLE_MS);
    Notification notification = out.build();
    try {
      manager.notify(NOTIFICATION_ID, notification);
    } catch (RuntimeException ignored) {
      // 알림을 띄우지 못해도 멈춤 상태는 그대로 지킨다
    }
  }
}
