# DOOM-CC 🔥💀

![DOOM-CC](poster.png)

### One app. Four feeds. No ads. No Meta apps on the phone.

DOOM-CC is a doom-scroll command center for Android: a single tiny APK (~30 KB) with a button bar —
**[IG] [FB] [THR] [X]** — and one live WebView per platform. No Instagram, Facebook, or Threads app installed.
No login on the phone. Sponsored posts filtered out.

## Why

Meta's apps are hard to de-ad. Ads aren't served from a separate ad server — they're regular feed items
with a sponsored flag, in the same response, behind certificate pinning. DNS blocking can't touch them
without killing the feed.

In a browser, the browser is on *your* side. PC Brave with Shields already shows a clean Instagram.
Then the phone got in the way: Instagram's mobile-web login just loops back to the login page.

So we skipped the phone login completely.

## How it works

```
PC browser (already logged in) ──CDP──▶ session endpoint (your private network only, token-gated)
                                                │
phone: DOOM-CC ──⟳ RELOAD──────────────────────┘──▶ cookies into each WebView ──▶ logged in, mobile layout
```

- **Sessions come from your PC.** The endpoint reads the PC browser's cookies over the Chrome DevTools Protocol
  and hands them to the app. The phone never sees a login screen.
- **Mobile layout.** Mobile user-agent, and the PC's window-size cookies (`wd`, `dpr`) are dropped —
  they'd force the desktop layout.
- **Own filter.** Injected JS hides sponsored posts per site, including Instagram Reels.
- **HUD.** HEALTH = battery, AMMO = posts scrolled, TIME = session length. The skull in the middle
  gets more wrecked the longer you scroll. That's your health-watch.

## Build

Gradle-free: `aapt2 → javac → d8 → zipalign → apksigner`.

```bash
./build.sh                        # → out/doom-cc.apk (needs Android SDK build-tools 36 + platform 36)
cd server && bun server.ts --bind <private-ip> --port 9666 --pc-cdp http://127.0.0.1:9222
./push-config.sh <adb-serial> http://<private-ip>:9666/session
```

The server needs a token in `server/token` (≥ 24 chars) or `DOOMCC_TOKEN`. It refuses to start without one.

## ⚠️ Read this

A session cookie **is** your account — same as your password. Bind the endpoint to a private network
(WireGuard / LAN) only, keep the token secret, and never expose port 9666 to the internet.
For your own accounts on your own devices. Not affiliated with Meta, X, or id Software.

## Credits

Built in one night by Juxtapo and his AI household —
Celeste (research, design, the session trick) · Fable (the APK, the server, the skull).
