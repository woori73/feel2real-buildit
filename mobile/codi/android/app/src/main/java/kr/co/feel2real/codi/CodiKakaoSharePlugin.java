package kr.co.feel2real.codi;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Opens KakaoTalk's recipient picker. A page cannot supply a package, intent or recipient. */
@CapacitorPlugin(name = "CodiKakaoShare")
public class CodiKakaoSharePlugin extends Plugin {
    @PluginMethod
    public void open(PluginCall call) {
        String text = call.getString("text", "");
        String url = call.getString("url", "");
        try {
            getActivity().startActivity(picker(text, url));
            call.resolve();
        } catch (IllegalArgumentException invalid) {
            call.reject("공유할 문구와 링크를 확인해 주세요.");
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            call.reject("카톡을 열지 못했어요. 설치 상태를 확인하고 다시 눌러 주세요.");
        }
    }

    static Intent picker(String text, String url) {
        Uri link = Uri.parse(url);
        if (!"https".equals(link.getScheme()) || link.getHost() == null || link.getUserInfo() != null
                || text.trim().isEmpty() || text.length() > 1000) {
            throw new IllegalArgumentException("invalid share");
        }
        return new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .setPackage("com.kakao.talk")
                .putExtra(Intent.EXTRA_TEXT, text + "\n" + url);
    }
}
