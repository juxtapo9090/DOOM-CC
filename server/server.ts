// DOOM-CC session endpoint. usage: bun server.ts --bind 10.0.0.2 --port 9666
// token: DOOMCC_TOKEN env or ./token file (required). Logs site names + counts only, never values.
import { pcCookies } from "./sites";
const arg = (k: string) => { const i = process.argv.indexOf(k); return i > 0 ? process.argv[i + 1] : undefined; };
const bind = arg("--bind"), port = arg("--port"), pcCdp = arg("--pc-cdp");
if (!bind || !port || !pcCdp) throw new Error("required: --bind <ip> --port <n> --pc-cdp <http://127.0.0.1:9222>");
const tokFile = new URL("./token", import.meta.url).pathname;
const token = (process.env.DOOMCC_TOKEN ?? (await Bun.file(tokFile).text().catch(() => ""))).trim();
if (token.length < 24) throw new Error(`no token: set DOOMCC_TOKEN or write ${tokFile} (>=24 chars)`);
const log = (s: string) => console.log(`${new Date().toISOString()} ${s}`);

Bun.serve({ hostname: bind, port: Number(port), async fetch(req, srv) {
  const ip = srv.requestIP(req)?.address;
  const url = new URL(req.url);
  if (url.pathname !== "/session") return new Response("nope", { status: 404 });
  if (req.headers.get("authorization") !== `Bearer ${token}`) { log(`401 from ${ip}`); return new Response("bad token", { status: 401 }); }
  try {
    const r = await pcCookies(pcCdp);
    log(`200 to ${ip}: ${Object.entries(r.sites).map(([k, v]) => `${k}=${v.length}`).join(" ")} missing=[${Object.keys(r.missing)}]`);
    return Response.json(r);
  } catch (e: any) { log(`502 to ${ip}: ${e.message}`); return new Response(e.message, { status: 502 }); }
}});
log(`DOOM-CC endpoint on http://${bind}:${port}/session`);
