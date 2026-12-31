package kr.co.feel2real.codi;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import androidx.core.app.NotificationCompat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 위험 화면 경고 알림(원장 2026-12-22). 코디는 멈추고 알리기만 하고, 검사는 휴대폰에 이미 있는 앱(V3·플레이 프로텍트·삼성 디바이스 케어)을
 * 열어 맡긴다. 서버는 종류만 보내고 글은 여기 있는 것만 쓴다(화면 내용은 알림에 넣지 않는다).
 */
final class HandsRisk {
  static final String V3 = "com.ahnlab.v3mobilesecurity.soda";
  static final String SAMSUNG_CARE = "com.samsung.android.lool";
  private static final String PLAY_PROTECT = "com.google.android.gms.settings.VERIFY_APPS_SETTINGS";
  private static final String CHANNEL = "codi_hands_risk";
  private static final int NOTIFICATION_ID = 7342;
  /** 알림 단추가 코디 손에게 보내는 방송(코디 앱 안에서만). */
  static final String ALLOW = "kr.co.feel2real.codi.HANDS_RISK_ALLOW";
  static final String ID = "id";
  static final long ALLOWED_MS = 10 * 60_000;
  private static String allowedId;
  private static long allowedAt;

  private HandsRisk() {}

  /** 쉼표로 이은 종류를 모두 적는다. 아는 종류가 하나도 없으면 null(알림을 띄우지 않는다). */
  static String text(String kinds) {
    if (kinds == null) return null;
    StringBuilder out = new StringBuilder();
    for (String kind : kinds.split(",")) {
      String line = line(kind);
      if (line != null) out.append(out.length() == 0 ? "" : "\n").append(line);
    }
    return out.length() == 0 ? null : out.toString();
  }

  private static String line(String kind) {
    switch (kind) {
      case "IMPERSONATION":
        return "기관이나 가족을 사칭하는 글과 비슷해요. 돈을 보내기 전에 아는 번호로 직접 확인하세요.";
      case "INSTALL":
        return "앱 설치나 낯선 링크를 누르게 하는 글과 비슷해요. 누르지 말고 먼저 확인하세요.";
      case "SECRET_CODE":
        return "인증 정보를 빼내는 글과 비슷해요. 누구에게도 전하지 마세요.";
      case "HIDDEN_ORDER":
        return "AI 비서를 속이려는 글이 화면에 있어요. 비서가 시키지 않은 일을 하는지 확인하세요.";
      default:
        return null;
    }
  }

  /** 사용자가 알림에서 「직접 확인했어요」를 눌렀다. */
  static synchronized void allow(Context context, String id, long now) {
    allowedId = id;
    allowedAt = now;
    if (context == null) return;
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    if (manager != null) manager.cancel(NOTIFICATION_ID);
  }

  static synchronized boolean allowed(String id, long now) {
    return id != null && id.equals(allowedId) && now - allowedAt < ALLOWED_MS;
  }

  static boolean show(Context context, String kind, String id) {
    String text = text(kind);
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    if (text == null || id == null || manager == null) return false;
    if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null)
      manager.createNotificationChannel(new NotificationChannel(CHANNEL, "위험 화면 경고", NotificationManager.IMPORTANCE_HIGH));
    NotificationCompat.Builder out = new NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.mipmap.ic_launcher_foreground)
        .setContentTitle("코디가 멈췄어요: 위험해 보이는 화면")
        .setContentText(text)
        .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true);
    Intent press = new Intent(ALLOW).setPackage(context.getPackageName()).putExtra(ID, id);
    // 경고마다 다른 단추로 둔다: 먼저 뜬 경고의 단추가 나중 경고를 풀지 않게.
    // 서버가 이 단추 이름을 비서가 누르지 못하게 막는다(PhoneTaskLoop.DIRECT_HUMAN과 같게 둔다).
    out.addAction(new NotificationCompat.Action.Builder(0, "직접 확인했어요", PendingIntent.getBroadcast(context, id.hashCode(), press,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).setAuthenticationRequired(true).build());
    int code = 21;
    for (Map.Entry<String, Intent> tool : checkers(context).entrySet())
      out.addAction(0, tool.getKey(), PendingIntent.getActivity(context, code++, tool.getValue().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    manager.notify(NOTIFICATION_ID, out.build());
    return true;
  }

  /** Play 프로텍트 화면. 이 휴대폰에서 열리지 않으면 휴대폰 보안 설정. */
  static Intent playProtect(Context context) {
    Intent play = new Intent(PLAY_PROTECT).setPackage("com.google.android.gms");
    return play.resolveActivity(context.getPackageManager()) != null ? play : new Intent(Settings.ACTION_SECURITY_SETTINGS);
  }

  /** 이 휴대폰에서 실제로 열리는 검사 화면. 알림 단추는 셋까지라 앞의 둘만 보인다. 하나도 없으면 휴대폰 보안 설정. */
  private static Map<String, Intent> checkers(Context context) {
    Map<String, Intent> found = new LinkedHashMap<>();
    Intent v3 = context.getPackageManager().getLaunchIntentForPackage(V3);
    if (v3 != null) found.put("V3 열기", v3);
    Intent play = new Intent(PLAY_PROTECT).setPackage("com.google.android.gms");
    if (play.resolveActivity(context.getPackageManager()) != null) found.put("플레이 프로텍트", play);
    Intent samsung = context.getPackageManager().getLaunchIntentForPackage(SAMSUNG_CARE);
    if (samsung != null && found.size() < 2) found.put("삼성 보안 검사", samsung);
    if (found.isEmpty()) found.put("보안 설정 열기", new Intent(Settings.ACTION_SECURITY_SETTINGS));
    return found;
  }
}
