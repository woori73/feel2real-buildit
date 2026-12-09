package kr.co.feel2real.codi;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Process;
import android.os.SystemClock;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.UUID;

/** Holds a single inbound share in memory until the chat accepts or dismisses it. */
@CapacitorPlugin(name = "CodiShare")
public class CodiSharePlugin extends Plugin {
    private record Item(String id, String text, Uri image, String recording, long received) {}
    // Accessed on the activity thread. Multiple assistants may return before the first item is accepted.
    private final ArrayDeque<Item> queue = new ArrayDeque<>();

    private Item first() {
        while (!queue.isEmpty() && SystemClock.elapsedRealtime() - queue.element().received() > 600000)
            queue.remove();
        return queue.peek();
    }
    private static final int MAX_IMAGE = 12 * 1024 * 1024;

    @Override
    protected void handleOnNewIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String type = intent.getType();
        String text = null;
        Uri image = null;
        String recording = MeetingUpload.format(type);
        if ("text/plain".equals(type)) {
            CharSequence value = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (value != null && value.length() <= 9993) text = value.toString();
        } else if (type != null && (type.startsWith("image/") || recording != null)) {
            Object stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream instanceof Uri uri && "content".equals(uri.getScheme())
                    && uri.getAuthority() != null && !uri.getAuthority().contains("@")
                    && !uri.getAuthority().startsWith(getContext().getPackageName())
                    && getContext().checkUriPermission(uri, Process.myPid(), Process.myUid(),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED) image = uri;
        }
        first();
        if (queue.size() >= 16) {
            android.widget.Toast.makeText(getContext(), "먼저 코디에서 받은 자료를 확인해 주세요.", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        queue.add(new Item(UUID.randomUUID().toString(), text, image, recording, SystemClock.elapsedRealtime()));
        notifyListeners("incoming", new JSObject());
        String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
        String page = bridge.getWebView().getUrl();
        if (page != null && page.startsWith(origin + "/") && !chatPage(page, origin))
            bridge.getWebView().loadUrl(origin + "/codi");
        intent.setAction(null);
    }

    private static boolean chatPage(String page, String origin) {
        return page != null && page.startsWith(origin + "/") && "/codi".equals(Uri.parse(page).getPath());
    }

    @PluginMethod
    public void peek(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
            if (!chatPage(bridge.getWebView().getUrl(), origin)) { call.reject("코디 대화를 열어 주세요."); return; }
            Item item = first();
            if (item == null) {
                call.resolve(new JSObject());
                return;
            }
            bridge.execute(() -> read(call, item));
        });
    }

    private void read(PluginCall call, Item item) {
        JSObject result = new JSObject();
        result.put("id", item.id());
        try {
            if (item.text() != null && !item.text().isBlank()) result.put("text", item.text());
            else if (item.recording() != null && item.image() != null) result.put("recording",item.recording());
            else if (item.image() != null) {
                try (var input = getContext().getContentResolver().openInputStream(item.image());
                     var bytes = new ByteArrayOutputStream()) {
                    if (input == null) throw new IOException();
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (bytes.size() + count > MAX_IMAGE) throw new IOException();
                        bytes.write(buffer, 0, count);
                    }
                    byte[] data = bytes.toByteArray();
                    var options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, options);
                    String mime = options.outMimeType;
                    if (options.outWidth < 1 || options.outHeight < 1 || (long) options.outWidth * options.outHeight > 50000000 ||
                        !("image/jpeg".equals(mime) || "image/png".equals(mime) || "image/webp".equals(mime)))
                        throw new IOException();
                    result.put("mime", mime);
                    result.put("image", Base64.encodeToString(data, Base64.NO_WRAP));
                }
            } else throw new IOException();
        } catch (IOException | RuntimeException invalid) {
            result.put("error", "글의 길이 또는 사진 형식을 확인해 주세요. 사진은 JPG·PNG·WebP 12MB까지 받을 수 있어요.");
        }
        getActivity().runOnUiThread(() -> {
            String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
            call.resolve(first() == item && chatPage(bridge.getWebView().getUrl(), origin) ? result : new JSObject());
        });
    }

    @PluginMethod
    public void uploadRecording(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            var item=first();
            String origin=CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
            if (!chatPage(bridge.getWebView().getUrl(),origin) || item==null || item.recording()==null
                    || !item.id().equals(call.getString("id")) || !Boolean.TRUE.equals(call.getBoolean("consent"))) {
                call.reject("참석자 동의와 파일을 확인해 주세요."); return;
            }
            String cookie=android.webkit.CookieManager.getInstance().getCookie(origin);
            String business=call.getString("business","");
            String form=call.getString("formId");
            if (cookie==null || !business.matches("[1-9][0-9]{0,17}")) { call.reject("코디 로그인과 사업체를 확인해 주세요."); return; }
            bridge.execute(() -> {
                try {
                    String id=MeetingUpload.send(getContext().getContentResolver(),item.image(),item.recording(),
                            origin,business,cookie,form);
                    var response=new JSObject(); response.put("id",id); call.resolve(response);
                } catch(Exception ex) { call.reject("녹음 파일을 올리지 못했어요. 연결과 파일 크기를 확인해 주세요."); }
            });
        });
    }

    @PluginMethod
    public void dismiss(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            Item item = first();
            if (item != null && item.id().equals(call.getString("id"))) queue.remove();
            call.resolve();
        });
    }

    @PluginMethod
    public void forget(PluginCall call) {
        getActivity().runOnUiThread(() -> { queue.clear(); call.resolve(); });
    }

    static Intent chooser(String text) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        return Intent.createChooser(send, null);
    }

    @PluginMethod
    public void open(PluginCall call) {
        String text = call.getString("text", "");
        if (text.isBlank()) { call.reject("공유할 글을 확인해 주세요."); return; }
        try {
            getActivity().startActivity(chooser(text));
            call.resolve();
        } catch (RuntimeException unavailable) {
            call.reject("공유창을 열지 못했어요. 다시 눌러 주세요.");
        }
    }
}
