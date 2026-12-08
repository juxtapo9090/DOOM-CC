package cc.doom.gecko;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.view.ViewGroup;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.widget.Toast;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebExtension;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Iterator;

public class MainActivity extends Activity {
  private static final String TAG = "doomcc-gecko";
  private static GeckoRuntime runtime;
  private static final String[] NAMES = {"IG", "FB", "THR", "X"};
  private static final String[] URLS = {"https://www.instagram.com/", "https://m.facebook.com/", "https://www.threads.com/", "https://x.com/home"};
  static final int BLACK = 0xFF0A0000, RED = 0xFFB01010, ORANGE = 0xFFFF6A00, BONE = 0xFFE8D8B0;
  private final GeckoSession[] sessions = new GeckoSession[NAMES.length];
  private final GeckoView[] views = new GeckoView[NAMES.length];
  private final Button[] tabs = new Button[NAMES.length];
  private int active = -1;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    live = this;
    if (runtime == null) {
      runtime = GeckoRuntime.create(this, new org.mozilla.geckoview.GeckoRuntimeSettings.Builder().consoleOutput(true).build());
      runtime.getWebExtensionController().ensureBuiltIn("resource://android/assets/doomcc-ext/", "doomcc@doom.cc").accept(
          ext -> { Log.i(TAG, "extension ready: doomcc@doom.cc"); ext.setMessageDelegate(nativeDelegate, "doomcc"); },
          err -> { Log.e(TAG, "extension FAILED: doomcc@doom.cc", err); yell("extension failed: doomcc"); });
    }

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    LinearLayout bar = new LinearLayout(this);
    bar.setPadding(dp(4), dp(4), dp(4), dp(4));
    FrameLayout stack = new FrameLayout(this);

    for (int i = 0; i < NAMES.length; i++) {
      final int idx = i;
      Button t = barButton(NAMES[i]);
      t.setOnClickListener(v -> select(idx));
      t.setOnLongClickListener(v -> { reloadSessions(); return true; });
      bar.addView(t);
      tabs[i] = t;

      GeckoSession s = new GeckoSession();
      s.open(runtime);
      GeckoView gv = new GeckoView(this);
      gv.setSession(s);
      stack.addView(gv, new FrameLayout.LayoutParams(-1, -1));
      sessions[i] = s;
      views[i] = gv;
    }

    HorizontalScrollView sv = new HorizontalScrollView(this);
    sv.setHorizontalScrollBarEnabled(false);
    sv.addView(bar);
    root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
    View rule = new View(this); rule.setBackgroundColor(RED);
    root.addView(rule, new LinearLayout.LayoutParams(-1, dp(2)));
    root.addView(stack, new LinearLayout.LayoutParams(-1, 0, 1));
    root.setBackgroundColor(BLACK);
    getWindow().setStatusBarColor(BLACK);
    getWindow().setNavigationBarColor(BLACK);
    root.setOnApplyWindowInsetsListener((v, ins) -> {
      android.graphics.Insets s = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
      v.setPadding(s.left, s.top, s.right, s.bottom);
      return android.view.WindowInsets.CONSUMED;
    });
    setContentView(root);
    select(0);
  }

  // ---- sessions: PC endpoint → doomcc extension port → Gecko cookie jar ----
  private static WebExtension.Port port;
  private static MainActivity live;

  private final WebExtension.MessageDelegate nativeDelegate = new WebExtension.MessageDelegate() {
    @Override public void onConnect(WebExtension.Port p) {
      port = p;
      p.setDelegate(new WebExtension.PortDelegate() {
        @Override public void onPortMessage(Object msg, WebExtension.Port pp) {
          JSONObject m = (JSONObject) msg;
          if (!"done".equals(m.optString("type"))) return;
          JSONArray fail = m.optJSONArray("fail");
          Log.i(TAG, "cookies planted: " + m.optInt("ok") + " fail=" + (fail == null ? 0 : fail.length()));
          if (fail != null) for (int i = 0; i < fail.length(); i++) Log.w(TAG, "cookie fail " + fail.optString(i));
          if (live != null) live.runOnUiThread(() -> {
            live.yell("RELOAD ✓ " + live.lastStatus + " (" + m.optInt("ok") + " cookies" + (fail != null && fail.length() > 0 ? ", " + fail.length() + " failed" : "") + ")");
            live.loadOrReload();
          });
        }
        @Override public void onDisconnect(WebExtension.Port pp) { if (port == pp) port = null; }
      });
      if (live != null) live.reloadSessions();
    }
  };

  String lastStatus = "";
  boolean loaded = false;

  void loadOrReload() {
    for (int i = 0; i < sessions.length; i++) { if (loaded) sessions[i].reload(); else sessions[i].loadUri(URLS[i]); }
    loaded = true;
  }

  void reloadSessions() {
    File f = new File(getFilesDir(), "config.json");
    if (!f.exists()) { yell("NO CONFIG: run push-config.sh from the PC"); if (!loaded) loadOrReload(); return; }
    if (port == null) { yell("doomcc extension not connected yet"); return; }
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
        JSONArray all = new JSONArray();
        StringBuilder st = new StringBuilder();
        for (Iterator<String> it = sites.keys(); it.hasNext(); ) {
          String site = it.next(); JSONArray ck = sites.getJSONArray(site);
          for (int i = 0; i < ck.length(); i++) all.put(ck.getJSONObject(i));
          st.append(site).append("✓ ");
        }
        for (Iterator<String> it = missing.keys(); it.hasNext(); ) st.append(it.next()).append("✗ ");
        lastStatus = st.toString().trim();
        JSONObject out = new JSONObject().put("type", "cookies").put("cookies", all);
        runOnUiThread(() -> { if (port == null) yell("RELOAD FAILED: extension port gone"); else port.postMessage(out); });
      } catch (Exception e) {
        Log.e(TAG, "reload failed", e);
        runOnUiThread(() -> { yell("RELOAD FAILED: " + e.getMessage()); if (!loaded) loadOrReload(); });
      }
    }).start();
  }

  static String read(InputStream in) throws Exception {
    if (in == null) return "";
    try (InputStream i = in) { return new String(i.readAllBytes(), StandardCharsets.UTF_8); }
  }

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

  void yell(String m) { runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

  private void select(int idx) {
    if (idx == active) return;
    active = idx;
    for (int i = 0; i < sessions.length; i++) {
      boolean on = i == idx;
      views[i].setVisibility(on ? View.VISIBLE : View.INVISIBLE);
      sessions[i].setActive(on);
      styleButton(tabs[i], on);
    }
  }

  @Override protected void onPause() { super.onPause(); if (active >= 0) sessions[active].setActive(false); }
  @Override protected void onResume() { super.onResume(); if (active >= 0) sessions[active].setActive(true); }
  @Override public void onBackPressed() { sessions[active].goBack(); }
}
