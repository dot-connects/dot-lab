// The Worker (worker/ in this work). The village keeps working offline: with no network you walk alone, the tree shows
// your own 멍 on top of the last total you saw.
// The device id is a secret kept in localStorage; invites use the public `code` the Worker hands back (review 2).
const Q = new URLSearchParams(location.search);
// ?api= is for local tests only: on the public site a crafted link must not send the secret id elsewhere
const LOCAL = /^(127\.0\.0\.1|localhost)$/.test(location.hostname);
export const API = (LOCAL && /^http:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/.test(Q.get("api") || "") && Q.get("api")) || "https://dot-lab-mung.dotconnects.workers.dev";
// storage can be blocked (some in-app browsers) or full: never let that stop the village (review 2 #17)
export const store = {
  get(k) { try { return localStorage.getItem(k); } catch { return null; } },
  set(k, v) { try { localStorage.setItem(k, v); } catch {} },
  del(k) { try { localStorage.removeItem(k); } catch {} },
};
const ID_KEY = "mung.id";
export const id = store.get(ID_KEY) || (() => {
  const v = [...crypto.getRandomValues(new Uint8Array(16))].map(b => b.toString(16).padStart(2, "0")).join("");
  store.set(ID_KEY, v); return v;
})();
export const localDate = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`; };

const subs = [];
export const state = { total: Number(store.get("mung.total") || 0), live: 1, code: null, items: [], mine: [], ornaments: [], creatures: null, ghosts: null, canGift: false, offline: false, history: [], sitters: [], nations: 0, credited: 0, at: Date.now() };
export function onState(cb) { subs.push(cb); cb(view()); }
const view = () => ({ totalHours: state.total / 3600, live: state.live, canGift: state.canGift, items: state.items, mine: state.mine, ornaments: state.ornaments, creatures: state.creatures, ghosts: state.ghosts, code: state.code, history: state.history, sitters: state.sitters, nations: state.nations, credited: state.credited, at: state.at, offline: state.offline });
const emit = () => { store.set("mung.total", String(state.total)); const v = view(); subs.forEach(f => f(v)); };

let backoff = 0;
// text/plain body: a "simple" request, so no CORS preflight (review 1)
async function call(path, body) {
  if (Date.now() < backoff) throw new Error("backoff");
  try {
    const r = await fetch(API + path, body === undefined ? {} : { method: "POST", body: JSON.stringify(body), headers: { "content-type": "text/plain" } });
    const j = await r.json().catch(() => ({}));
    if (!r.ok) { const e = new Error(j.error || `http ${r.status}`); e.status = r.status; throw e; }
    if (state.offline) { state.offline = false; }
    return j;
  } catch (e) {
    if (!e.status) { state.offline = true; backoff = Date.now() + 15000; emit(); }
    throw e;
  }
}
function absorb(j) {
  if (j.total != null) state.total = j.total;
  if (j.live != null) state.live = j.live;
  if (j.items) state.items = j.items;
  if (j.mine) state.mine = j.mine;
  if (j.canGift != null) state.canGift = j.canGift;
  if (j.code) state.code = j.code;
  if (j.ornaments) state.ornaments = j.ornaments;
  if (j.creatures) state.creatures = j.creatures;
  if (j.ghosts) state.ghosts = j.ghosts;
  if (j.history) state.history = j.history;
  if (j.sitters) state.sitters = j.sitters;
  if (j.nations != null) state.nations = j.nations;
  if (j.credited != null) state.credited = j.credited;
  if (j.total != null) state.at = Date.now();   // when the total was true: the card ticks on from here
  emit();
}

async function hello() { try { absorb(await call("/hello", { id, from: Q.get("from") || undefined, date: localDate() })); } catch {} }
let slow = false;
export const setSlowPoll = on => { slow = on; };
export async function start() {
  await hello();
  pollState();
  // the Worker caches /state for 15 s, so faster polls cost no extra D1 reads; with the live socket open the count
  // comes from the room, so /state only needs the slow things (tree, ornaments) once a minute
  let polled = 0;
  setInterval(() => { if (Date.now() - polled >= (slow ? 60000 : 20000) - 500) { polled = Date.now(); pollState(); } }, 20000);
  document.addEventListener("visibilitychange", () => { if (!document.hidden) pollState(); });
}
// a failed /hello is retried with each poll: without it a new device gets no credit, code or gift (review 2 #6)
async function pollState() { if (document.hidden) return; if (!state.code) await hello(); try { absorb(await call("/state")); } catch {} }

// a beat every 60 s while visible: my sat seconds since the last beat + my walk for ghosts (only if I moved).
// Wall clock, not the game clock: a slow phone's clamped frames must not stretch the minute (review 2 #11).
let lastBeat = performance.now(), satSince = 0, lastT = performance.now(), lastSent = "";
/** Seconds sat that the Worker has not counted yet (the tree adds these on top of the total, review 2 #10). */
export const pending = () => satSince;
export function tick(_T, me) {
  const now = performance.now();
  if (me.sitting && !document.hidden) satSince += Math.min(1, (now - lastT) / 1000);
  lastT = now;
  if (document.hidden || (now - lastBeat < 60000 && !(satSince >= 60 && now - lastBeat >= 10000))) return;
  lastBeat = now;
  const p = me.path.slice(-60), key = JSON.stringify(p[0]) + JSON.stringify(p[p.length - 1]);
  const moved = p.length > 4 && key !== lastSent && Math.hypot(p[0][0] - p[p.length - 1][0], p[0][1] - p[p.length - 1][1]) > 2;
  const sent = Math.min(70, Math.round(satSince));
  const body = { id, sat: sent, path: moved ? p : undefined, date: localDate() };
  call("/beat", body).then(j => { satSince = Math.max(0, satSince - sent); if (moved) lastSent = key; absorb(j); if (j.granted?.length) window.__onGrant?.(j.granted); })
    .catch(() => {});   // kept for the next beat (the Worker caps a beat at 70 s anyway)
}
document.addEventListener("visibilitychange", () => { lastT = performance.now(); });

export async function claimGift() {
  // no repeat drops while the answer is out; a refusal keeps it off, only a network failure restores it (review 2 #4)
  const was = state.canGift; state.canGift = false; emit();
  try { const j = await call("/gift", { id, date: localDate() }); absorb(j); return j.item; }
  catch (e) { if (!e.status) { state.canGift = was; emit(); } return null; }
}
export async function placeOrnament(o) { const j = await call("/ornament", { id, ...o }); absorb(j); return j.ornament; }
export async function report(ornament) { return call("/report", { id, ornament }); }
export async function releaseCreature(c) { const j = await call("/creature", { id, ...c }); absorb(j); return j; }
export const inviteLink = () => state.code ? `${location.origin}${location.pathname}?from=${state.code}` : null;
// chat (operator 2026-11-29): GET /chat?after=, POST /say, POST /chat-report
export const say = text => call("/say", { id, text });
/** A note to the maker (kind 0 liked / 1 odd / 2 wish); the local time goes along so the digest reads it in the sender's day. */
export const feedback = (kind, text, lang) => { const d = new Date(); return call("/feedback", { id, kind, text, lang, local: `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}` }); };
export const listen = after => call(`/chat?after=${after || 0}`);
export const reportChat = msg => call("/chat-report", { id, msg });
