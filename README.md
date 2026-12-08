# DOOM-CC 🔥💀

![DOOM-CC](poster.png)

### One app. Four feeds. No ads. No Meta apps on the phone.

DOOM-CC is a doom-scroll command center for Android: one app, a button bar —
**[IG] [FB] [THR] [X]** — and one live feed per platform. No Instagram, Facebook, or Threads app installed.
No login on the phone. Sponsored posts filtered out.

> **Two engines in this repo:**
> - **`gecko/` — DOOM-CC-V2 (current).** GeckoView (Firefox's engine) + a WebExtension ad filter. This is the one to build.
> - **`prototype-webview/` — V1 (prototype).** The original ~30 KB Android WebView build. Kept for reference. See [Why V2](#why-the-geckoview-rewrite) below.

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
- **Own filter.** A per-site ad filter the app ships itself — no uBlock, no external list.
- **HUD.** HEALTH = battery, AMMO = posts scrolled, TIME = session length. The skull in the middle
  gets more wrecked the longer you scroll. That's your health-watch.

## Why the GeckoView rewrite

V1 used Android's system WebView and hid ads with `display:none`. That broke Instagram's **virtualized
feed** — the feed counts its own items, and removing one made it stall into endless loading. uBlock Origin
wasn't an option either: a system WebView can't run extensions, and on the browsers that can, its X rules
broke the timeline.

V2 moves to **GeckoView** (the engine behind Firefox) so the app can run a real **WebExtension**. The ad
filter is that extension. Instead of deleting an ad (which breaks the feed), it covers it with a same-size
black **"☠ AD KILLED"** tile — the feed keeps its item count, nothing stalls, and Reels ads die too.

## Build (V2, `gecko/`)

GeckoView is a Gradle dependency, so V2 builds with Gradle:

```bash
cd gecko && ./gradlew assembleDebug        # → app/build/outputs/apk/debug/
cd ../server && bun server.ts --bind <private-ip> --port 9666 --pc-cdp http://127.0.0.1:9222
./push-config.sh <adb-serial> http://<private-ip>:9666/session
```

Set your server's private IP in `gecko/app/src/main/res/xml/net.xml` (replaces the `10.0.0.2` placeholder).
The server needs a token in `server/token` (≥ 24 chars) or `DOOMCC_TOKEN`. It refuses to start without one.

The V1 prototype still builds Gradle-free (`aapt2 → javac → d8 → zipalign → apksigner`) from
`prototype-webview/build.sh` if you want the tiny ~30 KB version.

## ⚠️ Read this

A session cookie **is** your account — same as your password. Bind the endpoint to a private network
(WireGuard / LAN) only, keep the token secret, and never expose port 9666 to the internet.
For your own accounts on your own devices. Not affiliated with Meta, X, or id Software.

## Credits

Built by Juxtapo and his AI household —
Celeste (research, design, the session trick) · Fable (the APK, the server, the skull, the GeckoView rewrite).
