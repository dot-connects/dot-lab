// The Worker (worker/ in this work). The village keeps working offline: with no network you walk alone, the tree shows
// your own 멍 on top of the last total you saw.
// The device id is a secret kept in localStorage; invites use the public `code` the Worker hands back (review 2).
const Q = new URLSearchParams(location.search);
// ?api= is for local tests only: on the public site a crafted link must not send the secret id elsewhere
const LOCAL = /^(127\.0\.0\.1|localhost)$/.test(location.hostname);
export const API = (LOCAL && /^http:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/.test(Q.get("api") || "") && Q.get("api")) || "https://dot-lab-mung.dotconnects.workers.dev";
const ID_KEY = "mung.id";
export const id = localStorage.getItem(ID_KEY) || (() => {
  const v = [...crypto.getRandomValues(new Uint8Array(16))].map(b => b.toString(16).padStart(2, "0")).join("");
  localStorage.setItem(ID_KEY, v); return v;
})();
export const localDate = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`; };

const subs = [];
export const state = { total: Number(localStorage.getItem("mung.total") || 0), live: 1, code: null, items: [], mine: [], ornaments: [], creatures: [], ghosts: null, canGift: false, offline: false };
export function onState(cb) { subs.push(cb); cb(view()); }
const view = () => ({ totalHours: state.total / 3600, live: state.live, canGift: state.canGift, items: state.items, mine: state.mine, ornaments: state.ornaments, creatures: state.creatures, ghosts: state.ghosts, code: state.code, offline: state.offline });
const emit = () => { localStorage.setItem("mung.total", String(state.total)); const v = view(); subs.forEach(f => f(v)); };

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
  emit();
}

export async function start() {
  try { absorb(await call("/hello", { id, from: Q.get("from") || undefined, date: localDate() })); } catch {}
  pollState();
  setInterval(pollState, 60000);
}
async function pollState() { if (document.hidden) return; try { absorb(await call("/state")); } catch {} }

// a beat every 60 s while visible: my sat seconds since the last beat + my last walk for ghosts
let lastBeat = 0, satSince = 0, wasSitting = false, lastT = 0;
export function tick(T, me) {
  if (me.sitting) satSince += T - lastT;
  lastT = T;
  if (T - lastBeat < 60 || document.hidden) return;
  lastBeat = T;
  const body = { id, sat: Math.round(satSince), path: me.path.length > 4 ? me.path.slice(-60) : undefined, date: localDate() };
  satSince = 0;
  call("/beat", body).then(j => { const before = state.items.length; absorb(j); if (j.granted?.length) window.__onGrant?.(j.granted); }).catch(() => {});
}
document.addEventListener("visibilitychange", () => { if (document.hidden) satSince = 0; });

export async function claimGift() {
  try { const j = await call("/gift", { id, date: localDate() }); absorb(j); return j.item; } catch { return null; }
}
export async function placeOrnament(o) { const j = await call("/ornament", { id, ...o }); absorb(j); return j.ornament; }
export async function report(ornament) { return call("/report", { id, ornament }); }
export async function releaseCreature(c) { const j = await call("/creature", { id, ...c }); absorb(j); return j; }
export const inviteLink = () => state.code ? `${location.origin}${location.pathname}?from=${state.code}` : null;
