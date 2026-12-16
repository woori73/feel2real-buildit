package kr.co.feel2real.codi;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.app.NotificationCompat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 코디가 직접 맞추는 알람(원장 2026-12-16 「버드처럼 코디도 알람 기능」). 날짜까지 맞추고(시계 앱 intent 는 날짜를 못 받음),
 * 정확한 시각 알람 권한이 없으면 그 설정 화면을 열어 사람이 「권한 허용」만 켜게 한다. 울릴 때는 알람 소리 알림, 누르면 코디가 열린다.
 */
public final class CodiAlarm extends BroadcastReceiver {
  static final String CHANNEL = "codi_alarm";
  private static final String EXTRA_TITLE = "title";

  /** 날짜 없는 알람: now 이후 가장 가까운 h:m. */
  static long nextAt(long now, int hour, int minute, TimeZone zone) {
    Calendar c = Calendar.getInstance(zone, Locale.KOREA);
    c.setTimeInMillis(now);
    c.set(Calendar.HOUR_OF_DAY, hour);
    c.set(Calendar.MINUTE, minute);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
    if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
    return c.getTimeInMillis();
  }

  /** 카드·확인 글에 쓸 시각: 「12/24(목) 10:33」. */
  static String label(long at, TimeZone zone) {
    Calendar c = Calendar.getInstance(zone, Locale.KOREA);
    c.setTimeInMillis(at);
    String day = "일월화수목금토".substring(c.get(Calendar.DAY_OF_WEEK) - 1, c.get(Calendar.DAY_OF_WEEK));
    return String.format(Locale.KOREA, "%d/%d(%s) %02d:%02d", c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), day,
        c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
  }

  /** 정확한 시각 알람을 맞출 수 있는가(안드로이드 12부터는 사람이 한 번 허용해야 한다). */
  static boolean allowed(Context context) {
    if (Build.VERSION.SDK_INT < 31) return true;
    AlarmManager alarms = context.getSystemService(AlarmManager.class);
    return alarms != null && alarms.canScheduleExactAlarms();
  }

  /** 「알람 및 리마인더」 설정 화면(코디 항목). */
  static Intent permissionScreen(Context context) {
    return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.getPackageName()));
  }

  /** 맞춘다. 권한이 없거나 지난 시각이면 false. */
  static boolean set(Context context, long at, String title) {
    if (at <= System.currentTimeMillis() || !allowed(context)) return false;
    AlarmManager alarms = context.getSystemService(AlarmManager.class);
    if (alarms == null) return false;
    int id = (int) (at / 60_000L);
    Intent fire = new Intent(context, CodiAlarm.class).putExtra(EXTRA_TITLE, title == null ? "" : title);
    PendingIntent ring = PendingIntent.getBroadcast(context, id, fire,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    try {
      alarms.setAlarmClock(new AlarmManager.AlarmClockInfo(at, openCodi(context, id)), ring);
      return true;
    } catch (SecurityException denied) {
      return false;
    }
  }

  private static PendingIntent openCodi(Context context, int id) {
    Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
    if (open == null) open = new Intent(context, MainActivity.class);
    open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    return PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  /** 울린다: 알람 소리로 알림을 띄운다. 누르면 코디가 열린다. */
  @Override
  public void onReceive(Context context, Intent intent) {
    String title = intent.getStringExtra(EXTRA_TITLE);
    NotificationManager system = context.getSystemService(NotificationManager.class);
    if (system == null) return;
    Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
    if (Build.VERSION.SDK_INT >= 26 && system.getNotificationChannel(CHANNEL) == null) {
      NotificationChannel channel = new NotificationChannel(CHANNEL, "코디 알람", NotificationManager.IMPORTANCE_HIGH);
      channel.setSound(sound, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
      channel.enableVibration(true);
      system.createNotificationChannel(channel);
    }
    int id = (int) (System.currentTimeMillis() / 60_000L);
    NotificationCompat.Builder note = new NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.mipmap.ic_launcher_foreground)
        .setContentTitle("⏰ 코디 알람")
        .setContentText(title == null || title.isEmpty() ? "맞춰 둔 시각이에요." : title)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setSound(sound)
        .setAutoCancel(true)
        .setContentIntent(openCodi(context, id));
    try {
      system.notify(id, note.build());
    } catch (SecurityException noPermission) {
      // 알림이 꺼져 있으면 울리지 못한다(코디 앱 알림 허용).
    }
  }
}
