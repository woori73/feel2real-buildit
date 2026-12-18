package kr.co.feel2real.codi;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 코디 「휴대폰 알아보기」(원장 2026-12-18). info는 코디 앱 판·삼성 여부만(다시 알아보기 권유용), collect는 사용자가 동의 카드의
 * 「알아보기」를 누른 뒤에만 코디 화면이 부른다: 기종·Android·One UI 판, 홈 화면 앱 이름·패키지, 내장 앱 표시.
 * 연락처·문자·사진·계정은 읽지 않는다. 새 권한 없음(앱 목록은 매니페스트의 런처 queries로 보인다).
 */
@CapacitorPlugin(name = "CodiPhoneSurvey")
public class CodiPhoneSurveyPlugin extends Plugin {

    private boolean trustedPage() {
        String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
        String url = bridge.getWebView().getUrl();
        return url != null && url.startsWith(origin + "/") && PhoneIntent.trustedPath(Uri.parse(url).getPath());
    }

    /** 삼성 시스템 값(없거나 막히면 null). 숨은 API라 반사로만 읽는다. */
    static String systemProperty(String key) {
        try {
            Class<?> props = Class.forName("android.os.SystemProperties");
            Object value = props.getMethod("get", String.class).invoke(null, key);
            return value instanceof String && !((String) value).isEmpty() ? (String) value : null;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    @PluginMethod
    public void info(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            JSObject result = new JSObject();
            result.put("appVersion", BuildConfig.VERSION_NAME);
            result.put("samsung", PhoneSurvey.samsung(Build.MANUFACTURER, Build.BRAND));
            call.resolve(result);
        });
    }

    @PluginMethod
    public void collect(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            // 앱 이름 읽기는 앱이 많으면 느려서 화면 스레드 밖에서 한다.
            new Thread(() -> collectNow(call), "codi-phone-survey").start();
        });
    }

    private void collectNow(PluginCall call) {
        try {
            PackageManager pm = getContext().getPackageManager();
            Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<String[]> entries = new ArrayList<>();
            for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
                if (info.activityInfo == null) continue;
                CharSequence label = info.loadLabel(pm);
                entries.add(new String[] {label == null ? "" : label.toString(), info.activityInfo.packageName});
            }
            List<String[]> apps = PhoneSurvey.apps(entries, getContext().getPackageName());
            Set<String> installed = new HashSet<>();
            for (String[] app : apps) installed.add(app[1]);
            // 런처에 없는 내장 비서(빅스비 등)는 매니페스트에 적힌 패키지만 따로 확인한다.
            for (String[] candidates : PhoneSurvey.BUILT_IN_PACKAGES.values())
                for (String pkg : candidates) if (present(pm, pkg)) installed.add(pkg);
            boolean samsung = PhoneSurvey.samsung(Build.MANUFACTURER, Build.BRAND);
            String oneUi = samsung ? PhoneSurvey.oneUi(systemProperty("ro.build.version.oneui")) : null;
            JSObject result = new JSObject();
            result.put("manufacturer", Build.MANUFACTURER);
            result.put("brand", Build.BRAND);
            result.put("model", Build.MODEL);
            result.put("androidVersion", Build.VERSION.RELEASE);
            result.put("sdk", Build.VERSION.SDK_INT);
            if (oneUi != null) result.put("oneUi", oneUi);
            result.put("appVersion", BuildConfig.VERSION_NAME);
            JSArray list = new JSArray();
            for (String[] app : apps) {
                JSObject item = new JSObject();
                item.put("label", app[0]);
                item.put("pkg", app[1]);
                list.put(item);
            }
            result.put("apps", list);
            JSObject flags = new JSObject();
            for (Map.Entry<String, Boolean> flag : PhoneSurvey.builtIns(installed, samsung, oneUi).entrySet())
                flags.put(flag.getKey(), flag.getValue().booleanValue());
            result.put("builtIns", flags);
            result.put("samsung", samsung);
            call.resolve(result);
        } catch (RuntimeException failed) {
            call.reject("휴대폰 정보를 읽지 못했어요.");
        }
    }

    private static boolean present(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }
}
