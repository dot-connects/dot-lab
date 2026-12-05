// The live village socket (plan-live.md, D64). One socket per tab; every failure falls back to the solo village.
// The device id rides as a WebSocket subprotocol, never in the URL. Pings are the literal "p", answered "q" by the
// room without waking it. A hidden tab lets go after 30 s, so a phone in a pocket stops counting as "here".
import { API, id } from "./net.js";

const Q = new URLSearchParams(location.search);
const OFF = Q.get("live") === "0" || Q.has("now");   // reel takes and ?now= previews stay out of the real room
const PING_MS = 25000, DEAD_MS = 60000, HIDE_MS = 30000;

let ws = null, h = {}, n = 0, ready = false, retry = 2, timer = 0, ping = 0, lastQ = 0, hideT = 0, replaced = false, openedAt = 0;

export const connected = () => ready;
export const count = () => n;
export function send(m) { if (ready && ws?.readyState === 1) ws.send(JSON.stringify(m)); }

function open() {
  if (OFF || replaced || document.hidden || ws) return;
  clearTimeout(timer);
  let s;
  try { s = new WebSocket(API.replace(/^http/, "ws") + "/live", ["mung", "id." + id]); } catch { return later(); }
  ws = s; openedAt = Date.now(); lastQ = Date.now();
  s.onopen = () => { if (ws !== s) return; const m = h.hello?.(); if (m) s.send(JSON.stringify(m)); };   // hi: joins the room
  s.onmessage = e => {
    if (ws !== s) return;
    if (e.data === "q") { lastQ = Date.now(); return; }
    let m; try { m = JSON.parse(e.data); } catch { return; }
    try {
      if (m.t === "snap") { ready = true; n = m.n; h.onSnap?.(m); }
      else if (m.t === "n") { n = m.n; h.onN?.(n); }
      else if (m.t === "bye") { if (m.code === "replaced") replaced = true; else if (m.code === "full" || m.code === "off") retry = 300; }
      else h["on" + m.t[0].toUpperCase() + m.t.slice(1)]?.(m);
    } catch (err) { console.warn("live", m.t, err); }
  };
  s.onclose = () => { if (ws !== s) return; down(); if (!replaced) later(); };
  s.onerror = () => {};
}
function down() {
  if (ws) { const s = ws; ws = null; try { s.close(); } catch {} }
  if (ready) { ready = false; h.onDown?.(); }
}
function later() {
  if (Date.now() - openedAt > 30000) retry = 2;   // it stayed up a while: start the backoff over
  clearTimeout(timer); timer = setTimeout(open, retry * 1000 * (0.5 + Math.random()));
  retry = Math.min(300, retry * 2);   // refusals we cannot see (503 off, 403, 429) end up asking every ~5 min
}

export function start(handlers) {
  if (OFF || !("WebSocket" in window)) return;
  h = handlers;
  ping = setInterval(() => {
    if (!ws || ws.readyState !== 1) return;
    if (Date.now() - lastQ > DEAD_MS) { down(); later(); return; }   // the line went quiet: a dead socket, not a quiet room
    ws.send("p");
  }, PING_MS);
  document.addEventListener("visibilitychange", () => {
    clearTimeout(hideT);
    if (document.hidden) hideT = setTimeout(down, HIDE_MS);
    else { retry = 2; open(); }
  });
  addEventListener("pagehide", down);
  addEventListener("pageshow", e => { if (e.persisted) { retry = 2; open(); } });
  open();
}
