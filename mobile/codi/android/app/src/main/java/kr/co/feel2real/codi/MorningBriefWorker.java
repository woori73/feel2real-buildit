package kr.co.feel2real.codi;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.CalendarContract;
import android.webkit.CookieManager;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.getcapacitor.CapConfig;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 「아침 알림」: 원장이 켜고 정한 시각에 하루 한 번 실행한다(WorkManager). 휴대폰 일정은 READ_CALENDAR가 있을 때만
 * 읽어 이 알림에만 쓰고, 서버 아침 브리핑과 합쳐 알림 하나를 띄운다. 누르면 코디가 열리고 브리핑 카드가 보인다.
 * 문자·통화 기록·다른 앱 알림(NotificationListener)·접근성 서비스는 쓰지 않는다.
 */
public class MorningBriefWorker extends Worker {
    static final String PREFS = "codi_morning";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_TIME = "time";
    static final String WORK = "codi-morning-brief";
    static final String CHANNEL = "codi_morning";
    private static final int NOTE_ID = 7301;

    public MorningBriefWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!prefs(context).getBoolean(KEY_ENABLED, false)) return Result.success();
        MorningBrief.Note note = brief(context);
        if (note != null) show(context, note);
        return Result.success();
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** 켜기·시각 바꾸기: 다음 시각부터 하루 간격. 같은 이름의 예약은 새것으로 바꾼다. */
    static void schedule(Context context) {
        String time = MorningBrief.normalizeTime(prefs(context).getString(KEY_TIME, MorningBrief.DEFAULT_TIME));
        Calendar now = Calendar.getInstance();
        long delay = MorningBrief.delayMillis(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), now.get(Calendar.SECOND), time);
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(MorningBriefWorker.class, 24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request);
    }

    static void cancel(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK);
    }

    private static MorningBrief.Note brief(Context context) {
        String title = null;
        List<String> items = new ArrayList<>();
        HttpURLConnection connection = null;
        String origin = CodiWidgetLines.origin(CapConfig.loadDefault(context).getAllowNavigation());
        try {
            connection = (HttpURLConnection) new URL(origin + MorningBrief.BRIEFING_PATH).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            String cookie = CookieManager.getInstance().getCookie(origin);
            if (cookie != null) connection.setRequestProperty("Cookie", cookie);
            if (connection.getResponseCode() == 200) {
                JSONObject body = new JSONObject(read(connection.getInputStream()));
                title = body.optString("title", null);
                JSONArray array = body.optJSONArray("items");
                for (int i = 0; array != null && i < array.length(); i++) items.add(array.optString(i));
            }
        } catch (Exception ignored) {
            // 로그인 전·연결 실패면 휴대폰 일정만으로 알린다.
        } finally {
            if (connection != null) connection.disconnect();
        }
        return MorningBrief.compose(title, items, calendarLine(context));
    }

    /** 오늘 휴대폰 일정 수와 첫 일정. 권한이 없으면 읽지 않는다. 결과는 이 알림에만 쓰고 서버로 보내지 않는다. */
    private static String calendarLine(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return "";
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Uri.Builder range = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(range, start.getTimeInMillis());
        ContentUris.appendId(range, start.getTimeInMillis() + TimeUnit.DAYS.toMillis(1) - 1);
        String[] columns = { CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE, CalendarContract.Instances.ALL_DAY };
        int count = 0, hour = -1, minute = -1;
        String first = null;
        try (Cursor cursor = context.getContentResolver().query(range.build(), columns, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            while (cursor != null && cursor.moveToNext()) {
                count++;
                if (first == null) {
                    first = cursor.getString(1);
                    if (cursor.getInt(2) == 0) {
                        Calendar at = Calendar.getInstance();
                        at.setTimeInMillis(cursor.getLong(0));
                        hour = at.get(Calendar.HOUR_OF_DAY);
                        minute = at.get(Calendar.MINUTE);
                    }
                }
            }
        } catch (SecurityException | IllegalArgumentException e) {
            return "";
        }
        return MorningBrief.calendarLine(count, hour, minute, first);
    }

    private static void show(Context context, MorningBrief.Note note) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        if (!manager.areNotificationsEnabled()) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager system = context.getSystemService(NotificationManager.class);
            system.createNotificationChannel(new NotificationChannel(CHANNEL, "아침 알림", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(MorningBrief.LINK), context, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, NOTE_ID, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.InboxStyle lines = new NotificationCompat.InboxStyle().setBigContentTitle(note.title);
        for (String line : note.lines) lines.addLine(line);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher_foreground)
            .setLargeIcon(BitmapFactory.decodeResource(context.getResources(), R.drawable.codi_widget_face))
            .setContentTitle(note.title)
            .setContentText(note.lines.isEmpty() ? "" : note.lines.get(0))
            .setStyle(lines)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT);
        try {
            manager.notify(NOTE_ID, builder.build());
        } catch (SecurityException ignored) {
            // 알림 권한이 꺼졌으면 조용히 넘긴다.
        }
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0 && out.size() < 64 * 1024; ) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
