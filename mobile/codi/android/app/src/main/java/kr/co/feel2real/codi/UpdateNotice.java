package kr.co.feel2real.codi;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.util.concurrent.TimeUnit;

/**
 * 새 버전 알림(원장 2026-12-25 「앱 자체에 업데이트 버튼과 알람이 와야 사용자가 안다」). 앱을 열지 않아도 몇 시간마다 새 버전을 보고,
 * 버전마다 한 번 알린다. 알림을 누르면 앱이 열리면서 업데이트까지 한다.
 */
public class UpdateNotice extends Worker {
  static final String ASKED = "codi_update_asked";
  private static final String WORK = "codi-update-notice";
  private static final String CHANNEL = "codi_new_version";
  private static final String TOLD = "told";
  private static final String PERMISSION_ASKED = "permission_asked";
  private static final int NOTE_ID = 7302;

  public UpdateNotice(@NonNull Context context, @NonNull WorkerParameters params) {
    super(context, params);
  }

  /** 이 버전을 알릴 차례인가. */
  static boolean due(SelfUpdate.Latest found, int told) {
    return found != null && found.versionCode() > told;
  }

  private static SharedPreferences prefs(Context context) {
    return context.getSharedPreferences("codi_update", Context.MODE_PRIVATE);
  }

  private static boolean mayNotify(Context context) {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
  }

  /** 앱이 열릴 때: 알림 허용은 처음 한 번만 묻고, 정해진 간격으로 새 버전을 보게 한다. */
  static void ready(Activity here) {
    WorkManager.getInstance(here).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
        new PeriodicWorkRequest.Builder(UpdateNotice.class, 6, TimeUnit.HOURS)
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build());
    if (mayNotify(here) || prefs(here).getBoolean(PERMISSION_ASKED, false)) return;
    prefs(here).edit().putBoolean(PERMISSION_ASKED, true).apply();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      here.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTE_ID);
    }
  }

  @NonNull
  @Override
  public Result doWork() {
    Context context = getApplicationContext();
    if (!mayNotify(context)) return Result.success();
    SelfUpdate.Latest found = SelfUpdate.look();
    if (!due(found, prefs(context).getInt(TOLD, 0))) return Result.success();
    prefs(context).edit().putInt(TOLD, found.versionCode()).apply();
    show(context);
    return Result.success();
  }

  private static void show(Context context) {
    NotificationManager notifications = context.getSystemService(NotificationManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "새 버전 알림", NotificationManager.IMPORTANCE_DEFAULT));
    }
    Intent open = new Intent(context, MainActivity.class).putExtra(ASKED, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent press = PendingIntent.getActivity(context, NOTE_ID, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    notifications.notify(NOTE_ID, new NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(context.getApplicationInfo().icon)
        .setContentTitle(context.getString(R.string.app_name) + " 새 버전이 나왔어요")
        .setContentText("누르면 알아서 업데이트해요.")
        .setAutoCancel(true)
        .setContentIntent(press)
        .addAction(0, "업데이트", press)
        .build());
  }
}
