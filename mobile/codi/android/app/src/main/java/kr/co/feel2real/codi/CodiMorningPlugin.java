package kr.co.feel2real.codi;

import android.Manifest;
import android.os.Build;
import androidx.core.app.NotificationManagerCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

/**
 * Web → native: 코디 메뉴의 「아침 알림」 켜기·끄기·시각. 기본은 꺼짐, 켤 때 기본 07:30.
 * 켤 때 알림 권한(Android 13+)과 일정 읽기 권한을 묻는다. 일정 권한은 선택이며 없으면 서버 브리핑만 알린다.
 */
@CapacitorPlugin(name = "CodiMorning", permissions = {
    @Permission(strings = { Manifest.permission.POST_NOTIFICATIONS }, alias = "notifications"),
    @Permission(strings = { Manifest.permission.READ_CALENDAR }, alias = "calendar")
})
public class CodiMorningPlugin extends Plugin {

    @PluginMethod
    public void status(PluginCall call) {
        call.resolve(state());
    }

    @PluginMethod
    public void enable(PluginCall call) {
        MorningBriefWorker.prefs(getContext()).edit()
            .putString(MorningBriefWorker.KEY_TIME, MorningBrief.normalizeTime(call.getString("time", MorningBrief.DEFAULT_TIME)))
            .apply();
        String[] ask = Build.VERSION.SDK_INT >= 33 ? new String[] { "notifications", "calendar" } : new String[] { "calendar" };
        requestPermissionForAliases(ask, call, "afterPermission");
    }

    @PermissionCallback
    private void afterPermission(PluginCall call) {
        if (!notificationsAllowed()) {
            call.reject("알림 권한이 꺼져 있어 아침 알림을 켜지 못했어요.", "denied");
            return;
        }
        MorningBriefWorker.prefs(getContext()).edit().putBoolean(MorningBriefWorker.KEY_ENABLED, true).apply();
        MorningBriefWorker.schedule(getContext());
        call.resolve(state());
    }

    @PluginMethod
    public void disable(PluginCall call) {
        MorningBriefWorker.prefs(getContext()).edit().putBoolean(MorningBriefWorker.KEY_ENABLED, false).apply();
        MorningBriefWorker.cancel(getContext());
        call.resolve(state());
    }

    private boolean notificationsAllowed() {
        boolean runtime = Build.VERSION.SDK_INT < 33 || getPermissionState("notifications") == PermissionState.GRANTED;
        return runtime && NotificationManagerCompat.from(getContext()).areNotificationsEnabled();
    }

    private JSObject state() {
        JSObject result = new JSObject();
        result.put("enabled", MorningBriefWorker.prefs(getContext()).getBoolean(MorningBriefWorker.KEY_ENABLED, false));
        result.put("time", MorningBrief.normalizeTime(
            MorningBriefWorker.prefs(getContext()).getString(MorningBriefWorker.KEY_TIME, MorningBrief.DEFAULT_TIME)));
        result.put("calendar", getPermissionState("calendar") == PermissionState.GRANTED);
        return result;
    }
}
