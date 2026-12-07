// FALLBACK: PC Brave cookies → DOOM-CC's WebView over adb (no endpoint needed). Values never printed.
// usage: bun push-cookies.ts <adb-serial>   — DOOM-CC must be open on the phone.
import { pcCookies, cdp } from "./server/sites";
const serial = process.argv[2]; if (!serial) throw new Error("usage: bun push-cookies.ts <adb-serial>");
const sh = (...a: string[]) => { const r = Bun.spawnSync(["adb", "-s", serial, ...a]); if (r.exitCode) throw new Error(`adb ${a.join(" ")}: ${r.stderr}`); return r.stdout.toString(); };
const pid = sh("shell", "pidof", "cc.doom.app").trim();
if (!pid) throw new Error("DOOM-CC not running on phone — open it first");
const port = 9612;
sh("forward", `tcp:${port}`, `localabstract:webview_devtools_remote_${pid}`);
const { sites, missing } = await pcCookies("http://127.0.0.1:9222");
const pages = (await (await fetch(`http://127.0.0.1:${port}/json/list`, { signal: AbortSignal.timeout(8000) })).json()).filter((t: any) => t.type === "page");
if (!pages.length) throw new Error("DOOM-CC: no webview page to attach to");
const ph = cdp(pages[0].webSocketDebuggerUrl); await ph.ready;
for (const [name, ck] of Object.entries(sites)) {
  const r = await ph.send("Network.setCookies", { cookies: ck });
  console.log(r.error ? `✗ ${name}: ${JSON.stringify(r.error)}` : `✓ ${name}: ${ck.length} cookies`);
}
for (const [name, m] of Object.entries(missing)) console.log(`✗ ${name}: PC Brave not logged in (missing ${m.join(",")})`);
for (const p of pages) { const s = cdp(p.webSocketDebuggerUrl); await s.ready; await s.send("Page.reload"); s.close(); }
ph.close(); sh("forward", "--remove", `tcp:${port}`);
