package kr.co.feel2real.codi;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.webkit.CookieManager;
import android.widget.RemoteViews;
import com.getcapacitor.CapConfig;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Home-screen widget: big Codi face + today's 2~3 lines. Tap opens the voice conversation. */
public class CodiWidgetProvider extends AppWidgetProvider {
    private static final String PREFS = "codi_widget";
    private static final String KEY_LINES = "lines";
    private static final int[] LINE_IDS = { R.id.codi_widget_line1, R.id.codi_widget_line2, R.id.codi_widget_line3 };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids, cached(context));
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                List<String> lines = fetch(app);
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LINES, String.join("\n", lines)).apply();
                render(app, manager, ids, lines);
            } finally {
                pending.finish();
            }
        }, "codi-widget").start();
    }

    /** Ask every placed widget to refresh (after login or a finished task in the app). */
    static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, CodiWidgetProvider.class));
        if (ids.length == 0) return;
        Intent intent = new Intent(context, CodiWidgetProvider.class)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        context.sendBroadcast(intent);
    }

    private static List<String> cached(Context context) {
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LINES, "");
        return raw.isEmpty() ? List.of() : Arrays.asList(raw.split("\n"));
    }

    private static List<String> fetch(Context context) {
        String origin = CodiWidgetLines.origin(CapConfig.loadDefault(context).getAllowNavigation());
        int status = 0;
        List<String> lines = new ArrayList<>();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(origin + CodiWidgetLines.TODAY_PATH).openConnection();
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(4000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            String cookie = CookieManager.getInstance().getCookie(origin);
            if (cookie != null) connection.setRequestProperty("Cookie", cookie);
            status = connection.getResponseCode();
            if (status == 200) {
                JSONArray array = new JSONObject(read(connection.getInputStream())).optJSONArray("lines");
                for (int i = 0; array != null && i < array.length(); i++) lines.add(array.optString(i));
            }
        } catch (Exception ignored) {
            status = 0;
        } finally {
            if (connection != null) connection.disconnect();
        }
        // Redirects to the login page also mean "not logged in".
        if (status == 302) status = 401;
        return CodiWidgetLines.display(status, lines, cached(context));
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0 && out.size() < 64 * 1024; ) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void render(Context context, AppWidgetManager manager, int[] ids, List<String> raw) {
        manager.updateAppWidget(ids, views(context, raw));
    }

    static RemoteViews views(Context context, List<String> raw) {
        List<String> lines = CodiWidgetLines.clip(raw);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.codi_widget);
        for (int i = 0; i < LINE_IDS.length; i++) {
            views.setTextViewText(LINE_IDS[i], i < lines.size() ? "· " + lines.get(i) : "");
            views.setViewVisibility(LINE_IDS[i], i < lines.size() ? View.VISIBLE : View.GONE);
        }
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(CodiWidgetLines.VOICE_LINK), context, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.codi_widget_root, tap);
        return views;
    }
}
