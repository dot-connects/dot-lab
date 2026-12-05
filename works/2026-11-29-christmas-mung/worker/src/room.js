// The village room's rules (plan-live.md), pure so node can test them; village.js is the Durable Object around it.
// A "sock" is any object with `a` (the attachment: who, cc, ipk, mung, look, x, z, tx, tz, p, at, joined) that the
// caller persists after each accepted message, plus in-memory rate state that may be lost on hibernation.
// Times are ms. step/add/drop/sweep return { out: [{ to, msg }], close: [{ sock, code, reason }] } where
// `to` is a sock, "all" (everyone who said hi) or "others" (all but the sender).

export const R_MAX = 21;                 // world.js R (23) - 2: the island edge a character may stand at
export const LOOK_DEFAULT = { c: 5, a: 0 };   // grey + red scarf, the look everyone had before D61
export const COLOURS = 6, ACCS = 5, EMOS = 4;
export const ROOM_MAX = 200, IPK_MAX = 10, HI_WAIT = 10000, SILENT = 90000;
export const CODES = { replaced: 4001, full: 4002, off: 4003, flood: 1008 };
const BUCKET = 6, BURST = 12, FLOOD = 40, DROPS_MAX = 60, EMO_GAP = 3000, LOOK_GAP = 5000;

export function cleanLook(l) {
  const ok = l && Number.isInteger(l.c) && Number.isInteger(l.a) && l.c >= 0 && l.c < COLOURS && l.a >= 0 && l.a < ACCS;
  return ok ? { c: l.c, a: l.a } : { ...LOOK_DEFAULT };
}
const fin = v => typeof v === "number" && Number.isFinite(v);
/** A point clamped to the island, or null if it is not two finite numbers. */
export function cleanXZ(x, z) {
  if (!fin(x) || !fin(z)) return null;
  const r = Math.hypot(x, z), k = r > R_MAX ? R_MAX / r : 1;
  return [Math.round(x * k * 100) / 100, Math.round(z * k * 100) / 100];
}
const pose = p => (p === "sit" ? "sit" : "stand");
export const player = a => ({ who: a.who, cc: a.cc || "", mung: a.mung || 0, look: a.look, x: a.x, z: a.z, tx: a.tx, tz: a.tz, p: a.p });

export function makeRoom() {
  const socks = new Set();              // every open socket, joined or not
  const current = new Map();            // who -> the sock that speaks for that person
  const res = () => ({ out: [], close: [] });
  const joined = () => [...current.values()];
  const n = () => current.size;

  /** A socket the Worker accepted: not in the room until it says hi. */
  function add(sock, now) {
    sock.a.at = sock.a.at || now; sock.a.joined = false; socks.add(sock);
    const r = res();   // sockets that never say hi are capped per network too (they count until the 10 s sweep)
    if ([...socks].filter(s => s.a.ipk === sock.a.ipk).length > IPK_MAX * 2) { socks.delete(sock); r.close.push({ sock, code: CODES.full, reason: "full" }); }
    return r;
  }

  /** Rebuild after hibernation: newest joined socket per who wins, closed sockets were already filtered out. */
  function rebuild(list) {
    for (const s of list) {
      socks.add(s);
      if (!s.a.joined) continue;
      const cur = current.get(s.a.who);
      if (!cur || (s.a.at || 0) > (cur.a.at || 0)) current.set(s.a.who, s);
    }
  }

  function leave(sock, r) {
    socks.delete(sock);
    if (current.get(sock.a.who) !== sock) return r;   // a replaced or never-joined socket leaves no one behind
    current.delete(sock.a.who);
    r.out.push({ to: "all", msg: { t: "left", who: sock.a.who } }, { to: "all", msg: { t: "n", n: n() } });
    return r;
  }

  /** The socket closed (client close, error, or our own close): remove it. */
  function drop(sock) { return leave(sock, res()); }

  function rate(sock, now) {
    const q = sock.q || (sock.q = { tokens: BURST, t: now, sec: now, inSec: 0 });
    q.tokens = Math.min(BURST, q.tokens + (now - q.t) / 1000 * BUCKET); q.t = now;
    if (now - q.sec >= 1000) { q.sec = now; q.inSec = 0; }
    q.inSec++;
    if (q.inSec > FLOOD) return "flood";
    if (now - (q.dropT || 0) > 10000) { q.dropT = now; q.drops = 0; }
    if (q.tokens < 1) return ++q.drops > DROPS_MAX ? "flood" : "drop";   // a sender that keeps hitting the limit is closed
    q.tokens -= 1; return "ok";
  }

  function hi(sock, m, now, r) {
    const a = sock.a, xz = cleanXZ(m.x, m.z) || [0, R_MAX];
    if (!current.has(a.who)) {
      if (n() >= ROOM_MAX) { r.close.push({ sock, code: CODES.full, reason: "full" }); return r; }
      if (joined().filter(s => s.a.ipk === a.ipk).length >= IPK_MAX) { r.close.push({ sock, code: CODES.full, reason: "full" }); return r; }
    }
    const old = current.get(a.who);
    if (old && old !== sock) { socks.delete(old); r.close.push({ sock: old, code: CODES.replaced, reason: "replaced" }); }
    Object.assign(a, { look: cleanLook(m.look), x: xz[0], z: xz[1], tx: null, tz: null, p: pose(m.p), at: now, joined: true });
    const fresh = !old;
    current.set(a.who, sock);
    r.out.push({ to: sock, msg: { t: "snap", you: a.who, n: n(), ps: joined().filter(s => s !== sock).map(s => player(s.a)) } });
    if (fresh) r.out.push({ to: "others", msg: { t: "join", p: player(a) } }, { to: "all", msg: { t: "n", n: n() } });
    else r.out.push({ to: "others", msg: { t: "st", who: a.who, x: a.x, z: a.z, tx: null, tz: null, p: a.p } }, { to: "others", msg: { t: "look", who: a.who, look: a.look } });
    return r;
  }

  /** One message from a socket. `m` is the parsed JSON (anything else is dropped by the caller). */
  function step(sock, m, now) {
    const r = res();
    const lim = rate(sock, now);   // every frame counts, junk included (each one wakes the room)
    if (lim === "flood") { r.close.push({ sock, code: CODES.flood, reason: "flood" }); return r; }
    if (lim === "drop" || !m || typeof m !== "object" || typeof m.t !== "string") return r;
    const a = sock.a;
    if (m.t === "hi") return current.get(a.who) === sock ? r : hi(sock, m, now, r);   // a second hi would skip the look limit
    if (current.get(a.who) !== sock) return r;          // not joined, or replaced: ignore
    a.at = now;
    if (m.t === "st") {
      const xz = cleanXZ(m.x, m.z); if (!xz) return r;
      const txz = m.tx == null && m.tz == null ? [null, null] : cleanXZ(m.tx, m.tz); if (!txz) return r;
      Object.assign(a, { x: xz[0], z: xz[1], tx: txz[0], tz: txz[1], p: pose(m.p) });
      r.out.push({ to: "others", msg: { t: "st", who: a.who, x: a.x, z: a.z, tx: a.tx, tz: a.tz, p: a.p } });
    } else if (m.t === "look") {
      if (sock.lookAt && now - sock.lookAt < LOOK_GAP) return r;
      sock.lookAt = now; a.look = cleanLook(m.look);
      r.out.push({ to: "others", msg: { t: "look", who: a.who, look: a.look } });
    } else if (m.t === "emo") {
      const to = current.get(m.to);
      if (!to || to === sock || !Number.isInteger(m.e) || m.e < 0 || m.e >= EMOS) return r;
      const emo = sock.emo || (sock.emo = new Map());
      if (emo.has(m.to) && now - emo.get(m.to) < EMO_GAP) return r;
      emo.set(m.to, now);
      r.out.push({ to: "all", msg: { t: "emo", from: a.who, to: m.to, e: m.e, cc: a.cc || "" } });
    }
    return r;
  }

  /** The alarm: close sockets silent too long, and sockets that never said hi. `pinged(sock)` = last auto-response ms or null. */
  function sweep(now, pinged = () => null) {
    const r = res();
    for (const s of socks) {
      const last = Math.max(s.a.at || 0, pinged(s) || 0);
      if ((!s.a.joined && now - (s.a.at || 0) > HI_WAIT) || now - last > SILENT) { r.close.push({ sock: s, code: 1000, reason: "idle" }); leave(s, r); }
    }
    return r;
  }

  /** A chat line that /say accepted, for everyone. */
  const chat = m => ({ out: [{ to: "all", msg: { t: "chat", m } }], close: [] });
  /** LIVE switched off: everyone goes solo. */
  function off() { const r = res(); for (const s of socks) r.close.push({ sock: s, code: CODES.off, reason: "off" }); socks.clear(); current.clear(); return r; }

  return { add, rebuild, step, drop, sweep, chat, off, n, socks: () => [...socks], joined };
}
