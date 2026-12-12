package kr.co.feel2real.codi;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.List;

/**
 * 코디 「비서 모으기」: 비서 앱 설치 확인 · 초대 지시문을 그 앱 공유 화면에 채워 열기 · 앱 열기(로그인은 사용자가 그 앱에서).
 * 코디 화면(/codi)에서 부를 때만 동작한다. 비밀번호·계정은 다루지 않는다.
 */
@CapacitorPlugin(name = "CodiAssistants")
public class CodiAssistantsPlugin extends Plugin {

    private boolean trustedPage() {
        String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
        String url = bridge.getWebView().getUrl();
        return url != null && url.startsWith(origin + "/") && PhoneIntent.trustedPath(Uri.parse(url).getPath());
    }

    private boolean present(String pkg) {
        try {
            getContext().getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }

    @PluginMethod
    public void status(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            List<String> requested = new ArrayList<>();
            JSArray packages = call.getArray("packages", new JSArray());
            for (int i = 0; i < packages.length(); i++) requested.add(packages.optString(i, ""));
            JSObject installed = new JSObject();
            for (var entry : AssistantInvite.installed(requested, this::present).entrySet())
                installed.put(entry.getKey(), entry.getValue().booleanValue());
            JSObject result = new JSObject();
            result.put("installed", installed);
            call.resolve(result);
        });
    }

    /** 지시문을 복사해 두고 그 앱의 공유 화면(받지 않으면 앱)을 연다. 보내기는 사용자가 누른다. */
    @PluginMethod
    public void invite(PluginCall call) {
        String pkg = call.getString("pkg", ""), text = call.getString("text", "");
        if (!AssistantInvite.allowed(pkg, text)) { call.reject("이 비서에게는 넘길 수 없어요. 공유를 눌러 주세요."); return; }
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            var pm = getContext().getPackageManager();
            var clipboard = (android.content.ClipboardManager)
                getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("코디 초대", text.trim()));
            Intent send = CodiSharePlugin.handoffIntent(pkg, text.trim());
            boolean share = !pm.queryIntentActivities(send, 0).isEmpty();
            Intent open = share ? send : pm.getLaunchIntentForPackage(pkg);
            if (open == null) { call.reject("비서 앱을 열지 못했어요. 설치했는지 확인해 주세요."); return; }
            try {
                getActivity().startActivity(open);
                android.widget.Toast.makeText(getContext(), share ? CodiHandoff.SHARE_TOAST : CodiHandoff.PASTE_TOAST,
                    android.widget.Toast.LENGTH_LONG).show();
                JSObject result = new JSObject();
                result.put("route", share ? "SHARE" : "PASTE_APP");
                call.resolve(result);
            } catch (RuntimeException unavailable) {
                call.reject("비서 앱을 열지 못했어요. 공유를 눌러 주세요.");
            }
        });
    }

    /** 로그인 도움: 앱 첫 화면만 연다. 소셜 로그인 단추·계정 고르기는 사용자가(또는 나중에 코디 도우미가 단추까지만) 누른다. */
    @PluginMethod
    public void openApp(PluginCall call) {
        String pkg = call.getString("pkg", "");
        if (!AssistantInvite.checkable(pkg)) { call.reject("이 앱은 열 수 없어요."); return; }
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            Intent launch = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null) { call.reject("비서 앱이 설치되어 있지 않아요."); return; }
            getActivity().startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            call.resolve();
        });
    }

    /**
     * 사이드 메뉴 「설치」: 그 비서 앱의 Play 상세 화면을 Play 앱에 바로 연다(setPackage, 없으면 웹 Play).
     * 설치 단추는 사용자 또는 코디 도우미(그 앱 이름 아래 무료 「설치」 하나만)가 누른다.
     */
    @PluginMethod
    public void openStore(PluginCall call) {
        String pkg = call.getString("pkg", "");
        String[][] targets = AssistantInvite.storeTargets(pkg);
        if (targets.length == 0) { call.reject("이 앱은 열 수 없어요."); return; }
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            for (String[] target : targets) {
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(target[0])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (target[1] != null) view.setPackage(target[1]);
                try {
                    getActivity().startActivity(view);
                    call.resolve();
                    return;
                } catch (android.content.ActivityNotFoundException missing) {
                    // Play 스토어가 없으면 다음 길로
                }
            }
            call.reject("스토어를 열지 못했어요.");
        });
    }
}
