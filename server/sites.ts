// shared site table — PC Brave cookies → DOOM-CC. Values are never printed anywhere.
export const SITES: Record<string, { domain: string; must: string[] }> = {
  instagram: { domain: "instagram.com", must: ["sessionid"] },
  facebook:  { domain: "facebook.com",  must: ["c_user", "xs"] },
  threads:   { domain: "threads.com",   must: ["sessionid"] },
  x:         { domain: "x.com",         must: ["auth_token", "ct0"] },
};
export const SKIP = new Set(["wd", "dpr"]); // PC window-size cookies → force desktop layout

export function cdp(ws: string) {
  const sock = new WebSocket(ws); let id = 0; const pend = new Map<number, (v: any) => void>();
  sock.onmessage = (m) => { const d = JSON.parse(String(m.data)); if (d.id && pend.has(d.id)) { pend.get(d.id)!(d); pend.delete(d.id); } };
  const ready = new Promise((r, j) => { sock.onopen = r; sock.onerror = () => j(new Error("websocket failed: " + ws)); });
  return { ready, close: () => sock.close(),
    send: (method: string, params: any = {}) => new Promise<any>((r) => { const i = ++id; pend.set(i, r); sock.send(JSON.stringify({ id: i, method, params })); }) };
}

// returns per-site cookie lists + which sites PC Brave isn't logged into
export async function pcCookies(pcCdp: string) {
  const ver = await (await fetch(`${pcCdp}/json/version`, { signal: AbortSignal.timeout(5000) })).json();
  if (!ver.webSocketDebuggerUrl) throw new Error(`PC Brave: no browser websocket on ${pcCdp}`);
  const pc = cdp(ver.webSocketDebuggerUrl); await pc.ready;
  const all = (await pc.send("Storage.getCookies")).result?.cookies;
  pc.close();
  if (!all) throw new Error("PC Brave: Storage.getCookies returned nothing");
  const sites: Record<string, any[]> = {}; const missing: Record<string, string[]> = {};
  for (const [name, s] of Object.entries(SITES)) {
    const ck = all.filter((c: any) => c.domain.replace(/^\./, "").endsWith(s.domain) && !SKIP.has(c.name));
    const have = new Set(ck.map((c: any) => c.name));
    const miss = s.must.filter((m) => !have.has(m));
    if (miss.length) { missing[name] = miss; continue; }
    sites[name] = ck.map((c: any) => ({ name: c.name, value: c.value, domain: c.domain, path: c.path, secure: c.secure,
      httpOnly: c.httpOnly, sameSite: c.sameSite, expires: c.expires > 0 ? c.expires : undefined }));
  }
  return { sites, missing };
}
