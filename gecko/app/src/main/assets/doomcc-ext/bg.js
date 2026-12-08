// DOOM-CC background: app sends PC Brave cookies over the native port → plant them in Gecko's jar.
// Never logs cookie values — only names on failure.
function connect() {
  const port = browser.runtime.connectNative("doomcc");
  port.onMessage.addListener(async (msg) => {
    if (!msg || msg.type !== "cookies") return;
    let ok = 0; const fail = [];
    for (const c of msg.cookies) {
      const host = c.domain.replace(/^\./, "");
      const d = { url: `https://${host}${c.path || "/"}`, name: c.name, value: c.value,
                  path: c.path || "/", secure: !!c.secure, httpOnly: !!c.httpOnly };
      if (c.domain.startsWith(".")) d.domain = c.domain;
      if (c.expires) d.expirationDate = c.expires;
      const ss = String(c.sameSite || "").toLowerCase();
      if (ss === "lax" || ss === "strict") d.sameSite = ss;
      else if (ss === "none") d.sameSite = "no_restriction";
      try { await browser.cookies.set(d); ok++; } catch (e) { fail.push(`${host}/${c.name}: ${String(e.message).split(" {")[0]}`); }
    }
    port.postMessage({ type: "done", ok, fail });
  });
  port.onDisconnect.addListener(() => setTimeout(connect, 1000)); // app delegate not ready yet → retry
}
connect();
