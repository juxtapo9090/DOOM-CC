package cc.doom.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {
    static final int BLACK = 0xFF0A0000, RED = 0xFFB01010, ORANGE = 0xFFFF6A00, BONE = 0xFFE8D8B0;

    static class Tab { String label, url, site; WebView web; Button btn; boolean custom; }

    final List<Tab> tabs = new ArrayList<>();
    Tab current;
    FrameLayout stage;
    LinearLayout bar;
    Button plus;
    HudView hud;
    String js, ua;
    final Handler ui = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WebView.setWebContentsDebuggingEnabled(true); // lets the PC fallback push cookies over adb
        prefs = getSharedPreferences("doomcc", MODE_PRIVATE);
        js = asset("doomcc.js");
        CookieManager.getInstance().setAcceptCookie(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BLACK);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(s.left, s.top, s.right, s.bottom);
            return WindowInsets.CONSUMED;
        });
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);

        HorizontalScrollView sv = new HorizontalScrollView(this);
        sv.setHorizontalScrollBarEnabled(false);
        bar = new LinearLayout(this);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        sv.addView(bar);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        View rule = new View(this); rule.setBackgroundColor(RED);
        root.addView(rule, new LinearLayout.LayoutParams(-1, dp(2)));

        stage = new FrameLayout(this);
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1f));

        hud = new HudView(this);
        hud.onReload = this::reloadSessions;
        root.addView(hud, new LinearLayout.LayoutParams(-1, dp(64)));
        setContentView(root);

        addTab("IG", "https://www.instagram.com/", "instagram", false);
        addTab("FB", "https://m.facebook.com/", "facebook", false);
        addTab("THR", "https://www.threads.com/", "threads", false);
        addTab("X", "https://x.com/", "x", false);
        for (String u : prefs.getString("custom", "").split("\n")) if (!u.isEmpty()) addTab(shortName(u), u, null, true);
        plus = barButton("+");
        plus.setOnClickListener(v -> askCustom());
        bar.addView(plus);
        select(tabs.get(0));

        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
            if (current != null && current.web.canGoBack()) current.web.goBack(); else moveTaskToBack(true);
        });
        tick();
    }

    // ---- tabs ----
    void addTab(String label, String url, String site, boolean custom) {
        Tab t = new Tab(); t.label = label; t.url = url; t.site = site; t.custom = custom;
        t.web = makeWeb();
        t.web.setVisibility(View.GONE);
        stage.addView(t.web, new FrameLayout.LayoutParams(-1, -1));
        t.btn = barButton(label);
        t.btn.setOnClickListener(v -> { if (current == t) t.web.scrollTo(0, 0); select(t); });
        if (custom) t.btn.setOnLongClickListener(v -> { removeCustom(t); return true; });
        int at = plus == null ? bar.getChildCount() : bar.indexOfChild(plus);
        bar.addView(t.btn, at);
        tabs.add(t);
        t.web.loadUrl(url);
    }

    void select(Tab t) {
        if (current != null && current != t) {
            current.web.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.pause())", null);
            current.web.setVisibility(View.GONE);
        }
        current = t;
        t.web.setVisibility(View.VISIBLE);
        for (Tab o : tabs) styleButton(o.btn, o == t);
    }

    void askCustom() {
        EditText in = new EditText(this);
        in.setHint("https://…"); in.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("NEW TARGET").setView(in)
            .setPositiveButton("ADD", (d, w) -> {
                String u = in.getText().toString().trim();
                if (!u.startsWith("http")) u = "https://" + u;
                addTab(shortName(u), u, null, true);
                saveCustom();
                select(tabs.get(tabs.size() - 1));
            }).setNegativeButton("CANCEL", null).show();
    }

    void removeCustom(Tab t) {
        new AlertDialog.Builder(this).setTitle("REMOVE " + t.label + "?")
            .setPositiveButton("REMOVE", (d, w) -> {
                if (current == t) select(tabs.get(0));
                stage.removeView(t.web); bar.removeView(t.btn); t.web.destroy(); tabs.remove(t); saveCustom();
            }).setNegativeButton("KEEP", null).show();
    }

    void saveCustom() {
        StringBuilder sb = new StringBuilder();
        for (Tab t : tabs) if (t.custom) sb.append(t.url).append('\n');
        prefs.edit().putString("custom", sb.toString()).apply();
    }

    static String shortName(String u) {
        String h = u.replaceFirst("^https?://", "").replaceFirst("^(www\\.|m\\.)", "");
        int dot = h.indexOf('.'); if (dot > 0) h = h.substring(0, dot);
        return h.length() > 4 ? h.substring(0, 4).toUpperCase(Locale.ROOT) : h.toUpperCase(Locale.ROOT);
    }

    WebView makeWeb() {
        WebView w = new WebView(this);
        w.setBackgroundColor(BLACK);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        if (ua == null) ua = mobileUa(s.getUserAgentString());
        s.setUserAgentString(ua);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.addJavascriptInterface(new Bridge(), "DoomCC");
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                return !("http".equals(sc) || "https".equals(sc)); // no app-intents: there are no social apps here
            }
            @Override public void onPageCommitVisible(WebView v, String url) { v.evaluateJavascript(js, null); }
            @Override public void onPageFinished(WebView v, String url) { v.evaluateJavascript(js, null); }
        });
        return w;
    }

    // WebView UA minus the "; wv" + "Version/4.0" markers → sites serve the normal mobile web, not the in-app one
    static String mobileUa(String def) {
        return def.replace("; wv)", ")").replaceAll("Version/\\d+\\.\\d+ ", "");
    }

    class Bridge {
        @JavascriptInterface public void ammo(double screens) { ui.post(() -> hud.addAmmo(screens)); }
    }

    // ---- sessions: PC endpoint → CookieManager ----
    void reloadSessions() {
        File f = new File(getFilesDir(), "config.json");
        if (!f.exists()) { yell("NO CONFIG: run push-config.sh from the PC"); return; }
        hud.pump();
        hud.setStatus("RELOADING…");
        new Thread(() -> {
            try {
                JSONObject cfg = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                String endpoint = cfg.getString("endpoint"), token = cfg.getString("token");
                HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
                c.setConnectTimeout(6000); c.setReadTimeout(15000);
                c.setRequestProperty("Authorization", "Bearer " + token);
                int code = c.getResponseCode();
                String body = read(code < 400 ? c.getInputStream() : c.getErrorStream());
                if (code != 200) throw new Exception("HTTP " + code + ": " + body);
                JSONObject r = new JSONObject(body);
                JSONObject sites = r.getJSONObject("sites"), missing = r.getJSONObject("missing");
                CookieManager cm = CookieManager.getInstance();
                StringBuilder msg = new StringBuilder();
                for (Iterator<String> it = sites.keys(); it.hasNext(); ) {
                    String site = it.next();
                    JSONArray ck = sites.getJSONArray(site);
                    for (int i = 0; i < ck.length(); i++) setCookie(cm, ck.getJSONObject(i));
                    msg.append(tag(site)).append("✓ ");
                }
                for (Iterator<String> it = missing.keys(); it.hasNext(); ) msg.append(tag(it.next())).append("✗ ");
                cm.flush();
                ui.post(() -> {
                    hud.setStatus(msg.toString().trim());
                    for (Tab t : tabs) if (t.site != null) t.web.reload();
                    if (missing.length() > 0) yell("PC Brave not logged in: " + missing.names());
                });
            } catch (Exception e) {
                ui.post(() -> { hud.setStatus("RELOAD FAILED"); yell("RELOAD FAILED: " + e.getMessage()); });
            }
        }).start();
    }

    static String tag(String site) {
        switch (site) { case "instagram": return "IG"; case "facebook": return "FB"; case "threads": return "THR"; case "x": return "X"; }
        return site;
    }

    static void setCookie(CookieManager cm, JSONObject c) throws Exception {
        String domain = c.getString("domain");
        boolean hostOnly = !domain.startsWith(".");
        String host = hostOnly ? domain : domain.substring(1);
        StringBuilder s = new StringBuilder();
        s.append(c.getString("name")).append('=').append(c.getString("value"));
        if (!hostOnly) s.append("; Domain=").append(domain);
        s.append("; Path=").append(c.optString("path", "/"));
        if (c.has("expires")) {
            SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("GMT"));
            s.append("; Expires=").append(f.format(new Date((long) (c.getDouble("expires") * 1000))));
        }
        if (c.optBoolean("secure")) s.append("; Secure");
        if (c.optBoolean("httpOnly")) s.append("; HttpOnly");
        String ss = c.optString("sameSite", "");
        if (!ss.isEmpty()) s.append("; SameSite=").append(ss);
        cm.setCookie("https://" + host + "/", s.toString());
    }

    // ---- HUD tick ----
    void tick() {
        Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bat != null) {
            int lvl = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = bat.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            hud.health = (lvl >= 0 && sc > 0) ? lvl * 100 / sc : -1;
        }
        hud.invalidate();
        ui.postDelayed(this::tick, 1000);
    }

    // ---- helpers ----
    void yell(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    Button barButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(true);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextSize(15);
        b.setMinWidth(dp(56)); b.setMinimumWidth(dp(56));
        b.setMinHeight(dp(40)); b.setMinimumHeight(dp(40));
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        styleButton(b, false);
        return b;
    }

    void styleButton(Button b, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? ORANGE : BLACK);
        g.setStroke(dp(2), on ? BONE : RED);
        b.setBackground(g);
        b.setTextColor(on ? BLACK : ORANGE);
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    String asset(String name) {
        try (InputStream in = getAssets().open(name)) { return read(in); }
        catch (Exception e) { throw new RuntimeException("missing asset " + name, e); }
    }

    static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        return o.toString("UTF-8");
    }

    @Override protected void onPause() { super.onPause(); CookieManager.getInstance().flush(); }
}
