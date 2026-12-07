// copy Meta session cookies: PC Brave (CDP :9222) → phone Brave (CDP :9611 via adb forward). Values never printed.
// usage: bun copy-session.ts [open]   — "open" also opens one phone tab per platform
const PC = "http://127.0.0.1:9222", PHONE = "http://127.0.0.1:9611";
const SITES: Record<string, { domain: string; must: string[]; url: string }> = {
  instagram: { domain: "instagram.com", must: ["sessionid"], url: "https://www.instagram.com/" },
  facebook:  { domain: "facebook.com",  must: ["c_user", "xs"], url: "https://m.facebook.com/" },
  threads:   { domain: "threads.com",   must: ["sessionid"], url: "https://www.threads.com/" },
  x:         { domain: "x.com",         must: ["auth_token", "ct0"], url: "https://x.com/" },
};
const SKIP = new Set(["wd", "dpr"]); // PC window-size cookies → would force desktop layout on phone
function cdp(ws: string) {
  const sock = new WebSocket(ws); let id = 0; const pend = new Map<number, (v: any) => void>();
  sock.onmessage = (m) => { const d = JSON.parse(String(m.data)); if (d.id && pend.has(d.id)) { pend.get(d.id)!(d); pend.delete(d.id); } };
  const ready = new Promise((r, j) => { sock.onopen = r; sock.onerror = () => j(new Error("websocket failed: " + ws)); });
  return { ready, close: () => sock.close(),
    send: (method: string, params: any = {}) => new Promise<any>((r) => { const i = ++id; pend.set(i, r); sock.send(JSON.stringify({ id: i, method, params })); }) };
}
const pcWs = (await (await fetch(`${PC}/json/version`)).json()).webSocketDebuggerUrl;
if (!pcWs) throw new Error("PC Brave: no browser websocket on :9222");
const pc = cdp(pcWs); await pc.ready;
const all = (await pc.send("Storage.getCookies")).result?.cookies;
pc.close();
if (!all) throw new Error("PC Brave: Storage.getCookies returned nothing");

let pages: any[];
try { pages = (await (await fetch(`${PHONE}/json/list`, { signal: AbortSignal.timeout(8000) })).json()).filter((t: any) => t.type === "page"); }
catch { throw new Error("phone Brave not answering on :9611 — open Brave in foreground + `adb forward tcp:9611 localabstract:chrome_devtools_remote`"); }
if (!pages.length) throw new Error("phone Brave: no open tab to attach to");
const ph = cdp(pages[0].webSocketDebuggerUrl); await ph.ready;

const ok: string[] = [];
for (const [name, s] of Object.entries(SITES)) {
  const ck = all.filter((c: any) => c.domain.replace(/^\./, "").endsWith(s.domain) && !SKIP.has(c.name));
  const have = new Set(ck.map((c: any) => c.name));
  const missing = s.must.filter((m) => !have.has(m));
  if (missing.length) { console.log(`✗ ${name}: PC Brave not logged in (missing ${missing.join(",")}) — skipped`); continue; }
  const r = await ph.send("Network.setCookies", { cookies: ck.map((c: any) => ({ name: c.name, value: c.value, domain: c.domain, path: c.path,
    secure: c.secure, httpOnly: c.httpOnly, sameSite: c.sameSite, expires: c.expires > 0 ? c.expires : undefined })) });
  if (r.error) { console.log(`✗ ${name}: setCookies error ${JSON.stringify(r.error)}`); continue; }
  console.log(`✓ ${name}: ${ck.length} cookies`); ok.push(name);
}
ph.close();
if (process.argv[2] === "open") for (const n of ok) await fetch(`${PHONE}/json/new?${SITES[n].url}`, { method: "PUT" });
