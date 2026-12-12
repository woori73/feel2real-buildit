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
    /** document: 공유받은 거래내역·PDF 파일의 확장자(StatementShare). 그때 image는 그 파일의 주소다. */
    private record Item(String id, String text, Uri image, String recording, long received, String origin, String handoff,
                        String document) {}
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
        String document = selection ? null : StatementShare.extension(type);
        if ("text/plain".equals(type) || selection) {
            CodiHandoff.Inbound in = CodiHandoff.inbound(action, type,
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT), intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT));
            if (in != null) text = in.text();
        } else if (type != null && (type.startsWith("image/") || recording != null || document != null)) {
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
        queue.add(new Item(UUID.randomUUID().toString(), text, image, recording, now, selection ? "selection" : "share", hint,
            image == null ? null : document));
        notifyListeners("incoming", new JSObject());
        String origin = CodiWidgetLines.origin(bridge.getConfig().getAllowNavigation());
        String page = bridge.getWebView().getUrl();
        String to = page != null && page.startsWith(origin + "/") ? CodiHandoff.receivePath(Uri.parse(page).getPath()) : null;
        if (to != null) bridge.getWebView().loadUrl(origin + to);
        intent.setAction(null);
    }

    /** 코디 대화 화면: 원장 /codi 와 학생 /naesintest/app/codi(원장 결정 2026-12-10 — 학생도 답 비교를 같은 공유 통로로). */
    private static boolean chatPage(String page, String origin) {
        return page != null && page.startsWith(origin + "/") && PhoneIntent.trustedPath(Uri.parse(page).getPath());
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
            else if (item.document() != null && item.image() != null) {
                try (var input = getContext().getContentResolver().openInputStream(item.image());
                     var bytes = new ByteArrayOutputStream()) {
                    if (input == null) throw new IOException();
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (bytes.size() + count > StatementShare.MAX_BYTES) throw new IOException();
                        bytes.write(buffer, 0, count);
                    }
                    if (bytes.size() == 0) throw new IOException();
                    result.put("extension", item.document());
                    result.put("document", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP));
                }
            }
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
            result.put("error", item.document() != null ? "파일 크기를 확인해 주세요. 엑셀·CSV·PDF는 10MB까지 받을 수 있어요."
                : "글의 길이 또는 사진 형식을 확인해 주세요. 사진은 JPG·PNG·WebP 12MB까지 받을 수 있어요.");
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

    private List<CodiHandoff.Assistant> assistants() {
        PackageManager pm = getContext().getPackageManager();
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        var registered = new java.util.ArrayList<CodiHandoff.Assistant>();
        for (int slot = 1; slot <= CodiHandoff.MAX_ASSISTANTS; slot++) {
            String pkg = prefs.getString("pkg" + slot, "");
            if (!pkg.isEmpty() && usable(pkg))
                registered.add(new CodiHandoff.Assistant("비서 " + slot, pkg, prefs.getString("label" + slot, "비서 " + slot)));
        }
        if (!prefs.getAll().isEmpty()) return registered;
        return CodiHandoff.assistants(BuildConfig.ASSISTANT_A_PKG, BuildConfig.ASSISTANT_A_LABEL,
            BuildConfig.ASSISTANT_B_PKG, BuildConfig.ASSISTANT_B_LABEL, pkg -> {
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg);
                return !pm.queryIntentActivities(send, 0).isEmpty();
            });
    }

    /** 넘길 수 있는가: 글 공유를 받거나, 열 수 있는 앱이거나, 기본 비서(ACTION_ASSIST)가 있는 칸. */
    private boolean usable(String pkg) {
        if (CodiHandoff.ASSIST_DEFAULT.equals(pkg)) return assistIntent() != null;
        return takesShare(pkg) || getContext().getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    private boolean takesShare(String pkg) {
        return !getContext().getPackageManager().queryIntentActivities(handoffIntent(pkg, ""), 0).isEmpty();
    }

    /**
     * 휴대폰 기본 비서(삼성은 측면 버튼의 제미나이 등): ACTION_ASSIST, 없으면 ACTION_VOICE_COMMAND, 그것도 없으면 제미나이 앱·구글 앱을 연다.
     */
    private Intent assistIntent() {
        var pm = getContext().getPackageManager();
        for (String action : new String[]{Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND}) {
            Intent intent = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (intent.resolveActivity(pm) != null) return intent;
        }
        for (String pkg : new String[]{CodiHandoff.GEMINI_PKG, CodiHandoff.GOOGLE_PKG}) {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch != null) return launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return null;
    }

    /** 패키지가 설치돼 있는가(실행 화면 유무와 별개). 보이지 않거나 없으면 false. */
    private boolean installed(String pkg) {
        try {
            getContext().getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception missing) {
            return false;
        }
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

    /**
     * The picker and the registered package names never leave the device. Only the owner-chosen display name (label) is
     * sent with a Codi request, so Codi can call each assistant by name instead of by slot number.
     */
    @PluginMethod
    public void registerAssistant(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
            var prefs = getContext().getSharedPreferences("codi_assistants", 0);
            if (prefs.getAll().isEmpty()) {
                var existing = prefs.edit();
                for (var a : assistants()) {
                    int slot = a.source().equals(CodiHandoff.A) ? 1 : 2;
                    existing.putString("pkg" + slot, a.pkg()).putString("label" + slot,a.label());
                }
                // 빌드 때 받은 비서를 모두 빼도 다시 살아나지 않게, 한 번 연 뒤로는 저장된 목록만 쓴다.
                existing.putBoolean("configured", true).apply();
            }
            showSettings(call);
        });
    }

    /** 「비서 설정」: 등록한 비서 한 줄씩(이름 바꾸기 · 삭제), 맨 아래 「＋ 새 비서 추가」. */
    private void showSettings(PluginCall call) {
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        var slots = new java.util.ArrayList<Integer>();
        var rows = new java.util.ArrayList<String>();
        for (int slot = 1; slot <= CodiHandoff.MAX_ASSISTANTS; slot++) {
            String pkg = prefs.getString("pkg" + slot, "");
            if (pkg.isEmpty()) continue;
            slots.add(slot);
            rows.add(CodiHandoff.row(prefs.getString("label" + slot, "비서 " + slot), appName(pkg)));
        }
        rows.add("＋ 새 비서 추가");
        new android.app.AlertDialog.Builder(getActivity()).setTitle("비서 설정")
            .setItems(rows.toArray(new String[0]), (dialog, index) -> {
                if (index < slots.size()) showAssistantMenu(call, slots.get(index));
                else showAddable(call);
            }).setOnCancelListener(d -> call.resolve()).show();
    }

    private void showAssistantMenu(PluginCall call, int slot) {
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        String pkg = prefs.getString("pkg" + slot, "");
        String label = prefs.getString("label" + slot, "비서 " + slot);
        new android.app.AlertDialog.Builder(getActivity()).setTitle(label)
            .setItems(new String[]{"이름 바꾸기", "삭제"}, (dialog, index) -> {
                if (index == 0) { askName(call, slot, pkg, label); return; }
                new android.app.AlertDialog.Builder(getActivity()).setTitle("「" + label + "」을 삭제할까요?")
                    .setMessage("코디가 이 비서에게 일을 넘기지 않아요. 나중에 다시 추가할 수 있어요.")
                    .setPositiveButton("삭제", (d, w) -> {
                        prefs.edit().remove("pkg" + slot).remove("label" + slot).putBoolean("configured", true).apply();
                        var result = new JSObject(); result.put("removed", true); call.resolve(result);
                    }).setNegativeButton("취소", (d, w) -> call.resolve())
                    .setOnCancelListener(d -> call.resolve()).show();
            }).setOnCancelListener(d -> call.resolve()).show();
    }

    /**
     * 「새 비서 추가」: 맨 위에 제미나이(앱 또는 기본 비서), 그 아래 설치된 AI 비서 앱, 맨 아래 「목록에 없는 비서 앱 찾기」.
     * 칸이 다 찼으면 목록 대신 하나를 빼 달라고 먼저 알린다.
     */
    private void showAddable(PluginCall call) {
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        if (CodiHandoff.full(slotPackages(prefs))) {
            new android.app.AlertDialog.Builder(getActivity()).setTitle("비서 설정")
                .setMessage(CodiHandoff.FULL_NOTICE)
                .setPositiveButton("확인", (d, w) -> call.resolve())
                .setOnCancelListener(d -> call.resolve()).show();
            return;
        }
        var registered = registeredPackages(prefs);
        var shareTargets = shareTargets();
        var launchable = new java.util.ArrayList<String>();
        for (String pkg : CodiHandoff.KNOWN_ASSISTANTS) if (usable(pkg)) launchable.add(pkg);
        var packages = new java.util.ArrayList<String>();
        var rows = new java.util.ArrayList<String>();
        // 제미나이는 등록하지 않았으면 늘 맨 위에: 앱을 열 수 있으면 앱, 아니면(설치만 됐거나 없음) 기본 비서로.
        var pm = getContext().getPackageManager();
        var gemini = CodiHandoff.geminiEntry(installed(CodiHandoff.GEMINI_PKG), usable(CodiHandoff.GEMINI_PKG),
            assistIntent() != null || pm.getLaunchIntentForPackage(CodiHandoff.GOOGLE_PKG) != null, registered);
        if (gemini == CodiHandoff.GeminiEntry.BARD) {
            packages.add(CodiHandoff.GEMINI_PKG);
            rows.add(CodiHandoff.ASSIST_NAME);
        } else if (gemini == CodiHandoff.GeminiEntry.ASSIST) {
            packages.add(CodiHandoff.ASSIST_DEFAULT);
            rows.add(CodiHandoff.ASSIST_NAME + "(기본 비서)");
        }
        for (String pkg : CodiHandoff.addable(CodiHandoff.candidates(shareTargets.keySet(), launchable), registered,
                BuildConfig.ASSISTANT_A_PKG, BuildConfig.ASSISTANT_B_PKG)) {
            if (packages.contains(pkg) || CodiHandoff.GEMINI_PKG.equals(pkg)) continue;
            packages.add(pkg);
            rows.add(shareTargets.containsKey(pkg) ? shareTargets.get(pkg) : appName(pkg));
        }
        rows.add("목록에 없는 비서 앱 찾기");
        new android.app.AlertDialog.Builder(getActivity()).setTitle("새 비서 추가")
            .setItems(rows.toArray(new String[0]), (dialog, index) -> {
                if (index < packages.size()) {
                    String pkg = packages.get(index);
                    boolean geminiRow = CodiHandoff.ASSIST_DEFAULT.equals(pkg) || CodiHandoff.GEMINI_PKG.equals(pkg);
                    addAssistant(call, pkg, geminiRow ? CodiHandoff.ASSIST_NAME : rows.get(index));
                }
                else showAllShareTargets(call, shareTargets, registered);
            }).setOnCancelListener(d -> call.resolve()).show();
    }

    /** 예전 전체 목록(글 공유를 받는 모든 앱). 원장이 직접 찾아 들어왔을 때만 보인다. */
    private void showAllShareTargets(PluginCall call, java.util.Map<String,String> shareTargets,
                                     java.util.Set<String> registered) {
        var packages = new java.util.ArrayList<String>();
        var rows = new java.util.ArrayList<String>();
        for (var entry : shareTargets.entrySet()) {
            if (registered.contains(entry.getKey())) continue;
            packages.add(entry.getKey());
            rows.add(entry.getValue());
        }
        if (packages.isEmpty()) { call.reject("글 공유를 받는 앱이 없어요."); return; }
        new android.app.AlertDialog.Builder(getActivity()).setTitle("글을 받을 비서 앱")
            .setItems(rows.toArray(new String[0]), (dialog, index) -> addAssistant(call, packages.get(index), rows.get(index)))
            .setOnCancelListener(d -> call.resolve()).show();
    }

    private void addAssistant(PluginCall call, String pkg, String appName) {
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        int slot = CodiHandoff.slotFor(slotPackages(prefs), pkg);
        if (slot == 0) { call.reject(CodiHandoff.FULL_NOTICE); return; }
        askName(call, slot, pkg, prefs.getString("label" + slot, appName));
    }

    /** 부를 이름을 받아 그 칸에 저장한다(이름 바꾸기도 같은 칸 그대로). */
    private void askName(PluginCall call, int slot, String pkg, String current) {
        var prefs = getContext().getSharedPreferences("codi_assistants", 0);
        var input = new android.widget.EditText(getActivity());
        input.setSingleLine();
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        input.setText(current);
        new android.app.AlertDialog.Builder(getActivity()).setTitle("비서를 부를 이름")
            .setView(input).setPositiveButton("저장", (d, w) -> {
                String alias = input.getText().toString().trim();
                prefs.edit().putString("pkg" + slot, pkg)
                    .putString("label" + slot, alias.isEmpty() ? "비서 " + slot : alias)
                    .putBoolean("configured", true).apply();
                var result = new JSObject(); result.put("slot", slot); call.resolve(result);
            }).setNegativeButton("취소", (d, w) -> call.resolve())
            .setOnCancelListener(d -> call.resolve()).show();
    }

    /** 칸 1..MAX_ASSISTANTS 에 저장된 패키지(빈 칸은 ""). */
    private java.util.List<String> slotPackages(android.content.SharedPreferences prefs) {
        var slots = new java.util.ArrayList<String>();
        for (int i = 1; i <= CodiHandoff.MAX_ASSISTANTS; i++) slots.add(prefs.getString("pkg" + i, ""));
        return slots;
    }

    private java.util.Set<String> registeredPackages(android.content.SharedPreferences prefs) {
        var registered = new java.util.HashSet<String>();
        for (int i = 1; i <= CodiHandoff.MAX_ASSISTANTS; i++) {
            String pkg = prefs.getString("pkg" + i, "");
            if (!pkg.isEmpty()) registered.add(pkg);
        }
        return registered;
    }

    /** 글 공유를 받는 설치된 앱(패키지 → 앱 이름). 코디 자신은 뺀다. */
    private java.util.Map<String,String> shareTargets() {
        var pm = getContext().getPackageManager();
        var choices = new java.util.LinkedHashMap<String,String>();
        var intent = new Intent(Intent.ACTION_SEND).setType("text/plain");
        for (var app : pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
            String pkg = app.activityInfo.packageName;
            if (!pkg.equals(getContext().getPackageName()) && app.activityInfo.exported && !choices.containsKey(pkg))
                choices.put(pkg, CodiHandoff.shortName(app.loadLabel(pm).toString()));
        }
        return choices;
    }

    private String appName(String pkg) {
        if (CodiHandoff.ASSIST_DEFAULT.equals(pkg)) return "기본 비서";
        var pm = getContext().getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException missing) {
            return "설치 안 됨";
        }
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
        CodiHandoff.Route route = CodiHandoff.route(pkg, !CodiHandoff.ASSIST_DEFAULT.equals(pkg) && takesShare(pkg));
        Intent send = switch (route) {
            case SHARE -> handoffIntent(pkg, text);
            case PASTE_APP -> getContext().getPackageManager().getLaunchIntentForPackage(pkg);
            case PASTE_ASSIST -> assistIntent();
        };
        if (send == null) { call.reject("비서 앱을 열지 못했어요. 공유로 보내기를 눌러 주세요."); return; }
        getActivity().runOnUiThread(() -> {
            try {
                if (!trustedPage()) { call.reject("코디에서 열어 주세요."); return; }
                // 어느 길이든 지시문을 복사해 둔다. 공유를 받는다면서 글을 버리는 앱도 붙여넣기로 이어진다.
                var clipboard = (android.content.ClipboardManager)
                    getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("코디 지시문", text));
                getActivity().startActivity(send);
                android.widget.Toast.makeText(getContext(), CodiHandoff.toast(route), android.widget.Toast.LENGTH_LONG).show();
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
            // 공유창으로 고른 앱이 글을 버려도(예: 일부 비서 앱) 붙여넣기로 이어지게 handoff와 같이 복사해 둔다.
            var clipboard = (android.content.ClipboardManager)
                getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("코디 공유", text));
            getActivity().startActivity(chooser(text));
            android.widget.Toast.makeText(getContext(), CodiHandoff.OPEN_TOAST, android.widget.Toast.LENGTH_LONG).show();
            call.resolve();
        } catch (RuntimeException unavailable) {
            call.reject("공유창을 열지 못했어요. 다시 눌러 주세요.");
        }
    }
}
