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
import java.util.List;
import java.util.UUID;

/**
 * Holds inbound shares and text picked from the selection menu (「코디에게」) in memory until the chat accepts or dismisses
 * them, and hands text to an external AI assistant app through the official share intent.
 */
@CapacitorPlugin(name = "CodiShare")
public class CodiSharePlugin extends Plugin {
    private record Item(String id, String text, Uri image, String recording, long received, String origin, String handoff) {}
    // Accessed on the activity thread. Multiple assistants may return before the first item is accepted.
    private final ArrayDeque<Item> queue = new ArrayDeque<>();

    private Item first() {
        while (!queue.isEmpty() && SystemClock.elapsedRealtime() - queue.element().received() > 600000)
            queue.remove();
        return queue.peek();
    }
    private static final int MAX_IMAGE = 12 * 1024 * 1024;
    // Last assistant the owner handed text to; a share that comes back soon after is pre-labelled with it.
    private String lastHandoff;
    private long lastHandoffAt = -1;

    @Override
    protected void handleOnNewIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        boolean selection = Intent.ACTION_PROCESS_TEXT.equals(action);
        if (!Intent.ACTION_SEND.equals(action) && !selection) return;
        String type = intent.getType();
        String text = null;
        Uri image = null;
        String recording = selection ? null : MeetingUpload.format(type);
        if ("text/plain".equals(type) || selection) {
            CodiHandoff.Inbound in = CodiHandoff.inbound(action, type,
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT), intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT));
            if (in != null) text = in.text();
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
        long now = SystemClock.elapsedRealtime();
        String hint = selection || text == null ? null : CodiHandoff.hint(lastHandoff, lastHandoffAt, now);
        queue.add(new Item(UUID.randomUUID().toString(), text, image, recording, now, selection ? "selection" : "share", hint));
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
        result.put("origin", item.origin());
        if (item.handoff() != null) result.put("handoff", item.handoff());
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

    /** The assistant's own share screen: only the package is fixed, the owner still presses send in that app. */
    static Intent handoffIntent(String pkg, String text) {
        return new Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg).putExtra(Intent.EXTRA_TEXT, text);
    }

    static Intent chooser(String text) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        return Intent.createChooser(send, null);
    }

    /** 그 앱으로 글을 넘기는 길. 공유를 받으면 공유 화면, 아니면(예: Gemini 일부 버전) 앱을 열고 붙여넣기. */
    private static AssistantCatalog.Route route(PackageManager pm, String pkg) {
        return AssistantCatalog.route(!pm.queryIntentActivities(handoffIntent(pkg, ""), 0).isEmpty(),
                pm.getLaunchIntentForPackage(pkg) != null);
    }

    /** 설치된 앱의 런처 아이콘(공식 MAIN/LAUNCHER 질의). 이름 비교에만 쓰고 기기 밖으로 보내지 않는다. */
    private List<AssistantCatalog.Launcher> launchers(PackageManager pm, String pkg) {
        var launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        if (pkg != null) launch.setPackage(pkg);
        var list = new java.util.ArrayList<AssistantCatalog.Launcher>();
        for (var app : pm.queryIntentActivities(launch, 0))
            if (!app.activityInfo.packageName.equals(getContext().getPackageName()))
                list.add(new AssistantCatalog.Launcher(app.activityInfo.packageName, app.loadLabel(pm).toString()));
        return list;
    }

    /** 등록한 앱의 비서 이름: 패키지 목록에 없으면 그 앱 런처 아이콘 이름으로 찾는다(뮤즈·피클·모두의 AI 비서). */
    private AssistantCatalog.Entry known(PackageManager pm, String pkg) {
        if (AssistantCatalog.of(pkg) != null) return AssistantCatalog.of(pkg);
        for (var l : launchers(pm, pkg)) {
            var e = AssistantCatalog.match(pkg, l.label());
            if (e != null) return e;
        }
        return null;
    }

    private List<CodiHandoff.Assistant> assistants() {
        PackageManager pm = getContext().getPackageManager();
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        var registered = new java.util.ArrayList<CodiHandoff.Assistant>();
        for (int slot = 1; slot <= 5; slot++) {
            String pkg = prefs.getString("pkg" + slot, "");
            if (!pkg.isEmpty() && route(pm, pkg) != null)
                registered.add(new CodiHandoff.Assistant("비서 " + slot, pkg, prefs.getString("label" + slot, "비서 " + slot)));
        }
        if (!prefs.getAll().isEmpty()) return registered;
        return CodiHandoff.assistants(BuildConfig.ASSISTANT_A_PKG, BuildConfig.ASSISTANT_A_LABEL,
            BuildConfig.ASSISTANT_B_PKG, BuildConfig.ASSISTANT_B_LABEL, pkg -> route(pm, pkg) != null);
    }

    /** External AI assistant apps that accept a text share (configured at build time and installed). */
    @PluginMethod
    public void assistants(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            listAssistants(call);
        });
    }

    private void listAssistants(PluginCall call) {
        com.getcapacitor.JSArray list = new com.getcapacitor.JSArray();
        for (CodiHandoff.Assistant a : assistants()) {
            JSObject entry = new JSObject();
            entry.put("durableReceipt", true);
            entry.put("source", a.source());
            entry.put("label", a.label());
            // 서버에는 앱 종류 이름만 간다(원장이 붙인 별칭은 기기에만 둔다). 목록에 없는 앱이면 이름을 보내지 않는다.
            AssistantCatalog.Entry known = known(getContext().getPackageManager(), a.pkg());
            if (known != null) entry.put("name", known.name());
            entry.put("slot", a.source().equals(CodiHandoff.A) ? 1 : a.source().equals(CodiHandoff.B) ? 2
                    : Integer.parseInt(a.source().substring(3)));
            list.put(entry);
        }
        JSObject result = new JSObject();
        result.put("list", list);
        call.resolve(result);
    }

    private boolean trustedPage() {
        String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
        String url = bridge.getWebView().getUrl();
        return chatPage(url, origin) || (url != null && url.startsWith(origin + "/")
                && "/codi/settings".equals(Uri.parse(url).getPath()));
    }

    /** Only AI assistant apps from {@link AssistantCatalog} are offered. The owner's alias stays on the device. */
    @PluginMethod
    public void registerAssistant(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.resolve(failed()); return; }
            var pm = getContext().getPackageManager();
            var prefs = getContext().getSharedPreferences("codi_assistants", 0);
            if (prefs.getAll().isEmpty()) {
                var existing = prefs.edit();
                for (var a : assistants()) {
                    int slot = a.source().equals(CodiHandoff.A) ? 1 : 2;
                    existing.putString("pkg" + slot, a.pkg()).putString("label" + slot,a.label());
                }
                existing.apply();
            }
            // 새 화면(코디 시트)에서 고른 앱: 설치된 AI 비서 목록에 있을 때만 바로 등록한다. 부를 이름은 그 비서의 한국어 이름.
            String picked = call.getString("pkg");
            if (picked != null) {
                var chosen = AssistantCatalog.pick(installedAssistants(pm), picked);
                call.resolve(chosen == null ? failed() : save(prefs, chosen, chosen.name()));
                return;
            }
            // 예전 웹 화면: 기기 고르기 창. 어떤 결과든 결과 객체로 돌려준다(취소 = {cancelled:true}).
            var choices = AssistantCatalog.choices(pkg -> route(pm, pkg) != null, launchers(pm, null));
            new android.app.AlertDialog.Builder(getActivity()).setTitle("코디와 함께 일할 AI 비서")
                .setItems(choices.stream().map(AssistantCatalog::row).toArray(String[]::new), (dialog, index) -> {
                    var choice = choices.get(index);
                    if (choice.entry() == null) { install(choice.spec()); call.resolve(cancelled()); return; }
                    var chosen = choice.entry();
                    String pkg = chosen.pkg();
                    final int slot = AssistantCatalog.slot(savedPackages(prefs), pkg);
                    if (slot == 0) { var full = new JSObject(); full.put("full", true); call.resolve(full); return; }
                    var input = new android.widget.EditText(getActivity());
                    input.setSingleLine();
                    input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
                    input.setText(pkg.equals(prefs.getString("pkg" + slot, "")) ? prefs.getString("label" + slot, chosen.name()) : chosen.name());
                    new android.app.AlertDialog.Builder(getActivity()).setTitle(chosen.name() + " · 휴대폰에서 부를 이름")
                        .setView(input).setPositiveButton("등록", (d, w) -> {
                            String alias = input.getText().toString().trim();
                            call.resolve(save(prefs, chosen, alias.isEmpty() ? chosen.name() : alias));
                        }).setNegativeButton("취소", (d, w) -> call.resolve(cancelled()))
                        .setOnCancelListener(d -> call.resolve(cancelled())).show();
                }).setOnCancelListener(d -> call.resolve(cancelled())).show();
        });
    }

    /** 이 기기에 설치돼 글을 넘길 수 있는 AI 비서(목록 순서). 아이콘은 작은 PNG(data URL)로만, 기기 밖(서버)으로 보내지 않는다. */
    @PluginMethod
    public void assistantChoices(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            var list = new com.getcapacitor.JSArray();
            var result = new JSObject();
            if (!trustedPage()) { result.put("list", list); call.resolve(result); return; }
            var pm = getContext().getPackageManager();
            for (var e : installedAssistants(pm)) {
                var row = new JSObject();
                row.put("pkg", e.pkg()); row.put("name", e.name()); row.put("role", e.role());
                String icon = iconData(pm, e.pkg());
                if (icon != null) row.put("icon", icon);
                list.put(row);
            }
            result.put("list", list);
            call.resolve(result);
        });
    }

    private List<AssistantCatalog.Entry> installedAssistants(PackageManager pm) {
        return AssistantCatalog.available(pkg -> route(pm, pkg) != null, launchers(pm, null));
    }

    private static List<String> savedPackages(android.content.SharedPreferences prefs) {
        var saved = new java.util.ArrayList<String>();
        for (int i = 1; i <= 5; i++) saved.add(prefs.getString("pkg" + i, ""));
        return saved;
    }

    /** 칸에 저장하고 {slot, name}. 칸이 다 찼으면 {full:true}. 서버에는 앱 종류 이름만 가고 별칭은 기기에만 둔다. */
    private static JSObject save(android.content.SharedPreferences prefs, AssistantCatalog.Entry chosen, String alias) {
        int slot = AssistantCatalog.slot(savedPackages(prefs), chosen.pkg());
        var result = new JSObject();
        if (slot == 0) { result.put("full", true); return result; }
        prefs.edit().putString("pkg" + slot, chosen.pkg()).putString("label" + slot, alias).apply();
        result.put("slot", slot); result.put("name", chosen.name());
        return result;
    }

    private static JSObject cancelled() { var r = new JSObject(); r.put("cancelled", true); return r; }

    private static JSObject failed() { var r = new JSObject(); r.put("failed", true); return r; }

    private static String iconData(PackageManager pm, String pkg) {
        try {
            var drawable = pm.getApplicationIcon(pkg);
            int size = 96;
            var bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            var canvas = new android.graphics.Canvas(bitmap);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
            var out = new java.io.ByteArrayOutputStream();
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            return "data:image/png;base64," + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
            return null;
        }
    }

    /** 설치되지 않은 비서: 스토어 앱(market://), 안 되면 웹 스토어를 연다. 가입·로그인은 그 앱에서 원장이 직접 한다. */
    private void install(AssistantCatalog.Spec spec) {
        var links = AssistantCatalog.storeLinks(spec);
        if (links.isEmpty()) {
            android.widget.Toast.makeText(getContext(), spec.name() + "는 출시 예정이에요.", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        for (String link : links) {
            try {
                getActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
                return;
            } catch (android.content.ActivityNotFoundException next) {
                // 스토어 앱이 없으면 다음 링크(웹)로 연다.
            }
        }
        android.widget.Toast.makeText(getContext(), "스토어를 열지 못했어요.", android.widget.Toast.LENGTH_LONG).show();
    }

    /** A WebView may be recreated while the recipient is in front. Keep only a random launch receipt. */
    private android.content.SharedPreferences launches() {
        return getContext().getSharedPreferences("codi_share_launches", 0);
    }

    @PluginMethod
    public void launchReceipt(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            String id = call.getString("id", "");
            var result = new JSObject();
            result.put("opened", launches().contains(id));
            result.put("openedAt",launches().getLong(id,0));
            if (Boolean.TRUE.equals(call.getBoolean("ack"))) launches().edit().remove(id).apply();
            call.resolve(result);
        });
    }

    /** Opens the chosen assistant's own share screen with the text. The owner reads it there and presses send. */
    @PluginMethod
    public void handoff(PluginCall call) {
        String text = call.getString("text", "");
        String source = call.getString("source", "");
        String pkg = CodiHandoff.target(source, assistants());
        if (text.isBlank() || text.length() > CodiHandoff.MAX_TEXT || pkg == null) {
            call.reject("넘길 비서 앱을 찾지 못했어요. 공유로 보내기를 눌러 주세요.");
            return;
        }
        PackageManager pm = getContext().getPackageManager();
        // 공유를 받지 않는 비서(예: Gemini 일부 버전)는 공식 실행 intent 로 열고 글은 클립보드에 둔다. 보내기는 원장이 누른다.
        boolean paste = route(pm, pkg) == AssistantCatalog.Route.PASTE;
        Intent send = paste ? pm.getLaunchIntentForPackage(pkg) : handoffIntent(pkg, text);
        getActivity().runOnUiThread(() -> {
            try {
                if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
                if (send == null) throw new IllegalStateException();
                if (paste) {
                    var clipboard = (android.content.ClipboardManager) getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("코디", text));
                }
                getActivity().startActivity(send);
                if (paste) android.widget.Toast.makeText(getContext(), AssistantCatalog.PASTE_HINT, android.widget.Toast.LENGTH_LONG).show();
                String id = call.getString("id","");
                if (id.matches("[a-fA-F0-9-]{36}")) {
                    var prefs = launches();
                    long now = System.currentTimeMillis();
                    var change = prefs.edit();
                    for (var entry : prefs.getAll().entrySet())
                        if (entry.getValue() instanceof Long time && now - time > 7L*86400000)
                            change.remove(entry.getKey());
                    change.putLong(id,now).apply();
                }
                lastHandoff = source;
                lastHandoffAt = SystemClock.elapsedRealtime();
                call.resolve();
            } catch (RuntimeException unavailable) {
                call.reject("비서 앱을 열지 못했어요. 공유로 보내기를 눌러 주세요.");
            }
        });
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
