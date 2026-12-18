package kr.co.feel2real.codi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 주제별 앱 서랍(원장 2026-12-18). 설치된 앱을 주제별로 늘 같은 순서로 보여 준다 — 우리 화면이라 자리가 바뀌지 않는다.
 * 앱을 누르면 열고, 길게 누르면 다른 주제로 옮긴다. 「처음 분류로」는 옮긴 것을 모두 되돌린다. 홈 화면은 건드리지 않는다.
 */
public class AppDrawerActivity extends Activity {
    static final String EXTRA_TOPIC = "topic";
    private static final String PREFS = "codi_app_drawer";
    private static final String KEY_OVERRIDES = "overrides";
    /** 코디 손이 옮긴 앱(직접 옮김 표시를 붙이지 않음). 이 기록이 생기기 전의 옮김은 사람이 한 것으로 본다. */
    private static final String KEY_BY_CODI = "moved_by_codi";
    /** 코디 손 동작 뒤 이만큼 안에 고른 주제는 코디 손이 옮긴 것으로 본다. */
    private static final long CODI_HAND_MS = 4000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Drawable> icons = new HashMap<>();
    private List<AppTopics.App> apps = new ArrayList<>();
    private ScrollView scroll;
    private LinearLayout list;
    private String pendingTopic;
    private boolean dark;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        pendingTopic = getIntent().getStringExtra(EXTRA_TOPIC);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg());
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(16), dp(12), dp(8));
        TextView title = text("주제별 앱", 24, fg(), true);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView reset = text("처음 분류로", 15, accent(), true);
        reset.setPadding(dp(12), dp(10), dp(12), dp(10));
        reset.setOnClickListener(v -> confirmReset());
        bar.addView(reset);
        root.addView(bar);

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), 0, dp(12), dp(24));
        list.addView(text("앱을 모으는 중…", 16, sub(), false));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        systemBars();
    }

    /** 밝은 화면이면 상태 표시줄 글자를 어둡게(밝은 바탕 위 흰 글자 방지). */
    @SuppressWarnings("deprecation")
    private void systemBars() {
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(bg());
            getWindow().setNavigationBarColor(bg());
        }
        if (dark) return;
        if (Build.VERSION.SDK_INT >= 30) {
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) c.setSystemBarsAppearance(light, light);
        } else {
            int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        pendingTopic = intent.getStringExtra(EXTRA_TOPIC);
        if (pendingTopic == null) main.post(() -> scroll.scrollTo(0, 0));
    }

    @Override
    protected void onStart() {
        super.onStart();
        // 열 때마다 새로 읽는다: 새로 깐 앱·지운 앱이 바로 반영되고, 순서는 규칙대로 늘 같다.
        PackageManager pm = getPackageManager();
        new Thread(() -> {
            List<AppTopics.App> found = new ArrayList<>();
            Map<String, Drawable> loaded = new HashMap<>();
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                ActivityInfo a = info.activityInfo;
                if (a == null) continue;
                int category = Build.VERSION.SDK_INT >= 26 && a.applicationInfo != null
                    ? a.applicationInfo.category : AppTopics.CATEGORY_UNDEFINED;
                AppTopics.App app = new AppTopics.App(a.packageName, a.name, String.valueOf(info.loadLabel(pm)), category);
                found.add(app);
                loaded.put(key(app), info.loadIcon(pm));
            }
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                apps = found;
                icons.clear();
                icons.putAll(loaded);
                render();
            });
        }, "codi-app-drawer").start();
    }

    private void render() {
        list.removeAllViews();
        Map<String, String> moved = overrides();
        java.util.Set<String> codi = byCodi();
        Map<String, List<AppTopics.App>> arranged = AppTopics.arrange(apps, moved);
        int columns = getResources().getConfiguration().screenWidthDp >= 600 ? 6
            : getResources().getConfiguration().screenWidthDp >= 400 ? 5 : 4;
        View target = null;
        for (Map.Entry<String, List<AppTopics.App>> topic : arranged.entrySet()) {
            TextView header = text(topic.getKey() + "  " + topic.getValue().size(), 19, fg(), true);
            header.setPadding(dp(8), dp(20), dp(8), dp(8));
            list.addView(header);
            if (topic.getKey().equals(pendingTopic)) target = header;

            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(columns);
            grid.setBackground(card());
            grid.setPadding(dp(4), dp(8), dp(4), dp(8));
            for (AppTopics.App app : topic.getValue()) grid.addView(cell(app, topic.getKey(), AppTopics.userMoved(app.pkg, moved, codi)), cellParams());
            list.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        final View scrollTo = target;
        pendingTopic = null;
        scroll.post(() -> scroll.scrollTo(0, scrollTo == null ? 0 : scrollTo.getTop()));
    }

    private GridLayout.LayoutParams cellParams() {
        GridLayout.LayoutParams p = new GridLayout.LayoutParams(
            GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        p.width = 0;
        return p;
    }

    private View cell(AppTopics.App app, String topic, boolean mine) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(2), dp(8), dp(2), dp(8));
        TypedValue ripple = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            cell.setBackgroundResource(ripple.resourceId);
        }

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(icons.get(key(app)));
        icon.setContentDescription(null);
        cell.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));

        TextView label = text(app.label, 14, fg(), false);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, dp(6), 0, 0);
        cell.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (mine) {
            TextView mark = text(AppTopics.USER_MOVED, 11, sub(), false);
            mark.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.addView(mark, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        cell.setContentDescription(AppTopics.cellDescription(app.label, mine));

        cell.setOnClickListener(v -> launch(app));
        cell.setOnLongClickListener(v -> {
            move(app, topic);
            return true;
        });
        return cell;
    }

    private void launch(AppTopics.App app) {
        Intent intent = new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(new ComponentName(app.pkg, app.activity))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            Toast.makeText(this, app.label + " 앱을 열 수 없어요", Toast.LENGTH_SHORT).show();
        }
    }

    /** 길게 누르면: 다른 주제로 옮기기(저장). 옮긴 앱이면 「처음 분류로」도 보인다. */
    private void move(AppTopics.App app, String current) {
        Map<String, String> saved = overrides();
        List<String> options = new ArrayList<>(AppTopics.ORDER);
        if (saved.containsKey(app.pkg)) options.add("처음 분류로");
        String[] items = new String[options.size()];
        for (int i = 0; i < items.length; i++) {
            String o = options.get(i);
            items[i] = o.equals(current) ? o + "  (지금)" : o;
        }
        new AlertDialog.Builder(this)
            .setTitle(app.label + " 옮기기")
            .setItems(items, (d, which) -> {
                String chosen = options.get(which);
                if (chosen.equals("처음 분류로")) saved.remove(app.pkg);
                else saved.put(app.pkg, chosen);
                saveOverrides(saved);
                java.util.Set<String> codi = byCodi();
                if (CodiHands.actedWithin(CODI_HAND_MS) && saved.containsKey(app.pkg)) codi.add(app.pkg);
                else codi.remove(app.pkg);
                saveByCodi(codi);
                render();
            })
            .setNegativeButton("닫기", null)
            .show();
    }

    private void confirmReset() {
        if (overrides().isEmpty()) {
            Toast.makeText(this, "이미 처음 분류예요", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("처음 분류로")
            .setMessage("옮긴 앱을 모두 코디가 처음 나눈 주제로 되돌릴까요?")
            .setPositiveButton("되돌리기", (d, w) -> {
                saveOverrides(new HashMap<>());
                saveByCodi(new java.util.HashSet<>());
                render();
            })
            .setNegativeButton("닫기", null)
            .show();
    }

    private Map<String, String> overrides() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        return AppTopics.parseOverrides(prefs.getString(KEY_OVERRIDES, ""));
    }

    private void saveOverrides(Map<String, String> overrides) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_OVERRIDES, AppTopics.formatOverrides(overrides)).apply();
    }

    private java.util.Set<String> byCodi() {
        return AppTopics.parsePackages(getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_BY_CODI, ""));
    }

    private void saveByCodi(java.util.Set<String> packages) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_BY_CODI, AppTopics.formatPackages(packages)).apply();
    }

    private static String key(AppTopics.App app) {
        return app.pkg + "/" + app.activity;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable card() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(dark ? Color.parseColor("#1E2622") : Color.WHITE);
        g.setCornerRadius(dp(20));
        return g;
    }

    private int bg() {
        return dark ? Color.parseColor("#111614") : Color.parseColor("#F1F7F3");
    }

    private int fg() {
        return dark ? Color.parseColor("#ECF3EE") : Color.parseColor("#1D2A23");
    }

    private int sub() {
        return dark ? Color.parseColor("#A9B8AF") : Color.parseColor("#5B6B62");
    }

    private int accent() {
        return dark ? Color.parseColor("#8FD9B6") : Color.parseColor("#1F5137");
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
