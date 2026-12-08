// DOOM-CC page script: hides sponsored posts (incl. IG Reels #watch_feed) + counts scroll "ammo".
(function () {
  if (window.__doomcc) return; window.__doomcc = 1;
  const H = location.hostname;
  // exact label texts that mark an ad (EN + MS)
  const LABELS = new Set(["Sponsored", "Ad", "Promoted", "Ditaja", "Bersponsor", "Iklan", "Diiklankan"]);
  const FROM = /^(Ad|Promoted|Sponsored|Iklan) (from|by|daripada) \S+$/; // X: "Ad from imbue.com"
  const CONTAINER = H.includes("x.com") ? '[data-testid="cellInnerDiv"]'
    : H.includes("instagram") ? "article"
    : H.includes("facebook") ? '[data-tracking-duration-id], article, [data-mcomponent="MContainer"][data-type="container"]'
    : null;
  let hidden = 0;
  // fallback: climb to the ancestor that is one item of a feed list (parent has ≥3 sibling items, item is tall)
  function feedItem(el) {
    for (let e = el; e && e.parentElement && e !== document.body; e = e.parentElement) {
      const p = e.parentElement;
      if (p.children.length >= 3 && e.getBoundingClientRect().height > 200) return e;
    }
    return null;
  }
  function itemFor(label) {
    if (H.includes("instagram") && label.closest("#watch_feed")) {
      // Reels: hide the reel = child of the scrolling list inside #watch_feed
      for (let e = label; e && e.id !== "watch_feed"; e = e.parentElement) {
        const p = e.parentElement; if (!p) break;
        const s = getComputedStyle(p);
        if ((s.overflowY === "auto" || s.overflowY === "scroll") && p.scrollHeight > p.clientHeight) return e;
      }
      return feedItem(label);
    }
    return (CONTAINER && label.closest(CONTAINER)) || feedItem(label);
  }
  // same-size black panel over the ad: layout untouched, ad invisible + untappable
  function cover(it) {
    if (getComputedStyle(it).position === "static") it.style.setProperty("position", "relative", "important");
    const d = document.createElement("div");
    d.textContent = "\u2620 AD KILLED";
    d.style.cssText = "position:absolute;inset:0;z-index:2147483647;background:#0a0000;border:2px solid #b01010;" +
      "color:#ff6a00;font:bold 16px monospace;display:flex;align-items:center;justify-content:center;letter-spacing:2px;";
    it.appendChild(d);
  }
  function sweep() {
    const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    const hits = [];
    for (let n; (n = w.nextNode());) {
      const t = n.nodeValue.trim();
      if (t.length <= 60 && (LABELS.has(t) || FROM.test(t))) hits.push(n.parentElement);
    }
    // FB sometimes splits "Sponsored" into per-letter spans; also check aria-labels
    document.querySelectorAll('[aria-label="Sponsored"],[aria-label="Ditaja"]').forEach((e) => hits.push(e));
    for (const h of hits) {
      if (!h || h.closest("[data-doomcc-ad]")) continue;
      const it = itemFor(h);
      if (!it || it === document.body || it.contains(document.querySelector("nav"))) continue;
      { const r = it.getBoundingClientRect();
        console.log(`[doomcc] HIDE label="${(h.textContent||h.getAttribute("aria-label")||"").trim().slice(0,40)}" tag=${it.tagName} kids=${it.children.length} h=${Math.round(r.height)} viaContainer=${!!(CONTAINER && h.closest(CONTAINER))}`); }
      it.setAttribute("data-doomcc-ad", "1");
      if (H.includes("instagram")) cover(it); // IG virtual list breaks if an item changes height
      else it.style.setProperty("display", "none", "important");
      it.querySelectorAll("video").forEach((v) => { try { v.pause(); v.muted = true; } catch (e) {} });
      hidden++;
    }
    window.__doomccHidden = hidden;
  }
  let pending = false;
  new MutationObserver(() => { if (!pending) { pending = true; setTimeout(() => { pending = false; sweep(); }, 250); } })
    .observe(document.documentElement, { childList: true, subtree: true, characterData: true });
  sweep();

  // ammo: forward scroll distance in screens, any scroller (window or reel container), batched to the app
  const last = new WeakMap(); let acc = 0;
  document.addEventListener("scroll", (ev) => {
    const t = ev.target === document ? document.scrollingElement : ev.target;
    if (!t) return;
    const y = t.scrollTop, prev = last.get(t) ?? y; last.set(t, y);
    if (y > prev) acc += (y - prev) / (window.innerHeight || 800);
  }, { capture: true, passive: true });
  setInterval(() => { if (acc > 0 && window.DoomCC) { window.DoomCC.ammo(acc); acc = 0; } }, 700);
})();
