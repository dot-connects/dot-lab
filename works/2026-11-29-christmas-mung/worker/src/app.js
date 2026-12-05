// 떡마을 크리스마스 Worker logic (src/index.js is the entry; workerd treats every named export of the entry as a handler): shared 멍 total, live count, ornaments, Santa gifts, invites, released creatures, ghosts.
// Rules from plan.md "Changes after the Fable review". handle(req, env, db, { now, rand }) is pure enough for node tests
// (db = a D1-shaped object; tests use node:sqlite).

export const ORIGINS = [/^https:\/\/dot-connects\.github\.io$/, /^https:\/\/(xmas|mung)\.dotconnects\.kr$/,/^https:\/\/www\.dotconnects\.kr$/, /^http:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/];
export const SHAPES = ["ball", "star", "bell", "cane", "tteok", "fluff"];
export const BODY_MAX = 20000;
const DAY_S = 86400, GIFT_GAP = 4 * 3600;
const num = (v, d) => (v === undefined || v === "" || isNaN(+v) ? d : +v);
const cfg = env => ({
  beatCap: num(env.BEAT_CAP_S, 70),            // seconds credited per beat at most
  ipMungDay: num(env.IP_MUNG_DAY_S, 48 * 3600), allMungDay: num(env.ALL_MUNG_DAY_S, 2000 * 3600),   // a global ceiling too (review 2 #16)
  mungEvery: num(env.MUNG_ORNAMENT_S, 1800),
  newIpDay: num(env.NEW_DEVICES_IP_DAY, 30), ornIpDay: num(env.ORNAMENTS_IP_DAY, 30), giftIpDay: num(env.GIFTS_IP_DAY, 10),
  creatureIpDay: num(env.CREATURES_IP_DAY, 10), creatureDevDay: num(env.CREATURES_DEVICE_DAY, 3), reportIpDay: num(env.REPORTS_IP_DAY, 20),
  reportMung: num(env.REPORT_MUNG_S, 300), chatDev: num(env.CHAT_DEVICE_DAY, 150), chatIp: num(env.CHAT_IP_DAY, 400), chatAll: num(env.CHAT_ALL_DAY, 3000), chatHideAt: num(env.CHAT_HIDE_AT, 3), chat: env.CHAT !== "0", inviteDay: num(env.INVITES_DAY, 5), hideAt: num(env.HIDE_AT_REPORTS, 3), banAt: num(env.BAN_AT_HIDDEN, 2),
  paint: env.PAINT !== "0", creatures: env.CREATURES !== "0", open: env.OPEN !== "0",
});

const allowed = o => !!o && ORIGINS.some(r => r.test(o));
const cors = o => ({ "access-control-allow-origin": o, "access-control-allow-methods": "GET, POST, OPTIONS", "access-control-allow-headers": "content-type", "access-control-max-age": "86400", vary: "origin" });
const json = (body, status, origin, extra = {}) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json; charset=utf-8", ...(origin ? cors(origin) : {}), ...extra } });

export const goodId = s => typeof s === "string" && /^[0-9a-f]{32}$/.test(s);
export const goodCode = s => typeof s === "string" && /^[a-z2-9]{8}$/.test(s);
const utcDay = now => new Date(now * 1000).toISOString().slice(0, 10);
/** The client's local date, accepted within one day of the UTC date. */
export function goodDate(s, now) {
  if (typeof s !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(s)) return false;
  const t = Date.parse(s + "T00:00:00Z") / 1000, u = Date.parse(utcDay(now) + "T00:00:00Z") / 1000;
  return Math.abs(t - u) <= DAY_S;
}

// one IPv6 user holds a whole /64: count per network (copied from works/2026-11-09-catch/worker/src/index.js)
export function ipKey(ip) {
  if (!ip || typeof ip !== "string") return "?";
  if (!ip.includes(":")) return /^\d{1,3}(\.\d{1,3}){3}$/.test(ip) ? ip : "?";
  let t = ip.toLowerCase();
  const v4 = t.match(/:(\d{1,3}(?:\.\d{1,3}){3})$/);
  if (v4) t = t.slice(0, -v4[1].length) + "0:0";
  const halves = t.split("::");
  if (halves.length > 2) return "?";
  const head = halves[0] ? halves[0].split(":") : [], tail = halves.length === 2 && halves[1] ? halves[1].split(":") : [];
  const fill = 8 - head.length - tail.length;
  if (halves.length === 1 ? fill !== 0 : fill < 1) return "?";
  const g = [...head, ...Array(halves.length === 2 ? fill : 0).fill("0"), ...tail];
  if (!g.every(x => /^[0-9a-f]{1,4}$/.test(x))) return "?";
  return g.slice(0, 4).map(x => x.replace(/^0+(?=.)/, "")).join(":") + "::/64";
}
async function hmac(salt, s) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(salt || "dev-salt"), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const b = new Uint8Array(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(s)));
  return [...b.slice(0, 12)].map(x => x.toString(16).padStart(2, "0")).join("");
}

// ---------- validation ----------
export const goodPattern = p => typeof p === "string" && /^[0-9]{4096}$/.test(p);   // 0 = empty, 1-9 = palette (D39)
export function cleanOutline(o) {
  if (!Array.isArray(o) || o.length < 3 || o.length > 64) return null;
  const pts = o.map(q => Array.isArray(q) && q.length === 2 && q.every(n => Number.isInteger(n) && n >= 0 && n <= 63) ? q : null);
  return pts.every(Boolean) ? pts : null;
}
export function cleanPath(p) {
  if (!Array.isArray(p) || p.length < 2 || p.length > 60) return null;
  const out = [];
  for (const q of p) {
    if (!Array.isArray(q) || q.length !== 3 || !q.every(n => typeof n === "number" && isFinite(n))) return null;
    const c = v => Math.max(-23, Math.min(23, Math.round(v)));
    out.push([c(q[0]), c(q[1]), q[2] ? 1 : 0]);
  }
  return out;
}
const HEX = /^#[0-9a-f]{6}$/i;
export const goodCreature = c => !!c && ["dog", "cat", "person"].includes(c.kind) && [c.main, c.second, c.top, c.bottom].every(h => typeof h === "string" && HEX.test(h)) && typeof c.bald === "boolean"
  && (c.third == null || (typeof c.third === "string" && HEX.test(c.third)));   // third: optional patch colour (12-02)

// ---------- chat text (operator 2026-11-29: short free text + a word filter + reports) ----------
export const CHAT_MAX = 20;
/** Trimmed, spaces collapsed; null if empty, too long or holding control characters. */
export function cleanChat(t) {
  // \p{C}: controls, format (zero-width, soft hyphen, bidi), private use; plus the Hangul fillers that print blank
  if (typeof t !== "string" || /[\p{C}\u115f\u1160\u3164\uffa0]/u.test(t.replace(/[ \u00a0]/g, ""))) return null;
  const s = t.normalize("NFC").replace(/\s+/g, " ").trim();
  return s && [...s].length <= CHAT_MAX ? s : null;
}
// matched after NFKC (fullwidth letters, compatibility jamo) and dropping spaces, digits and punctuation, so "씨 발",
// "병1신" and "ｆｕｃｋ" are caught too. ALLOW is cut out first: everyday words that hide a swear once spaces go.
// ponytail: a word list, not a classifier; reports + hiding catch the rest. Grow the list from what gets reported.
const SWEARS = ["시발", "씨발", "씨빨", "쓰발", "씨바", "ㅅㅂ", "ㅆㅂ", "썅", "병신", "븅신", "빙신", "ㅂㅅ", "ㅄ", "좆", "존나", "졸라", "ㅈㄴ", "개새", "개색", "개세끼", "개쌔",
  "새끼", "섀끼", "ㅅㄲ", "미친놈", "미친년", "ㅁㅊ", "지랄", "ㅈㄹ", "닥쳐", "엿먹", "느금", "니애미", "니엄마", "니미", "애미", "애비", "엠창", "앰창", "염병",
  "걸레", "창녀", "보지", "자지", "섹스", "야동", "강간", "자살", "죽여", "한남충", "김치녀", "틀딱", "급식충", "맘충", "ㅗㅗ",
  "fuck", "fck", "shit", "bitch", "dick", "pussy", "sex", "porn", "nigg", "cunt", "asshole", "kys"].map(w => w.normalize("NFKC"));
const ALLOW = ["보지마", "보지말", "자지마", "자지말", "새끼고양이", "새끼강아지", "새끼손가락", "시발점", "시발표", "다시발", "essex", "sussex", "middlesex"];
const SPAM = /https?:|www\.|\.(com|net|org|kr|io|me|gg|ly|xyz|co|shop|site|app|link)\b|t\.me|카톡|오픈채팅|텔레그램|디엠|dm주|\d[\d\s.\-]{6,}\d/i;
export function blockedChat(t) {
  const n = t.normalize("NFKC");
  if (SPAM.test(n)) return true;
  let flat = n.toLowerCase().replace(/[\s\d\p{P}\p{S}]/gu, "");
  for (const a of ALLOW) flat = flat.split(a).join("|");
  return SWEARS.some(w => flat.includes(w));
}

// ---------- db helpers ----------
const one = (db, sql, ...a) => db.prepare(sql).bind(...a).first();
const run = (db, sql, ...a) => db.prepare(sql).bind(...a).run();
const all = async (db, sql, ...a) => (await db.prepare(sql).bind(...a).all()).results || [];
/** Day counter: +n if the new value stays <= limit; returns the new value or 0 (over). */
async function take(db, k, limit, n = 1) {
  if (limit <= 0 || n > limit) return 0;
  const r = await one(db, "INSERT INTO counts (k, n) VALUES (?1, ?2) ON CONFLICT(k) DO UPDATE SET n = n + ?2 WHERE n + ?2 <= ?3 RETURNING n", k, n, limit);
  return r ? r.n : 0;
}
const addTotal = (db, k, n) => run(db, "INSERT INTO totals (k, n) VALUES (?1, ?2) ON CONFLICT(k) DO UPDATE SET n = n + ?2", k, n);
const getTotal = async (db, k) => (await one(db, "SELECT n FROM totals WHERE k = ?1", k))?.n || 0;

function randomItem(rand) {
  const shape = SHAPES[Math.floor(rand() * SHAPES.length)], r = rand();
  return { shape, tier: r < 0.05 ? 2 : r < 0.3 ? 1 : 0 };
}
async function grant(db, device, kind, src, now, rand) {
  const it = kind === "shape" ? { shape: "drawn", tier: 2 } : randomItem(rand);
  const r = await one(db, "INSERT INTO items (device, kind, shape, tier, src, at) VALUES (?1, ?2, ?3, ?4, ?5, ?6) RETURNING id", device, kind, it.shape, it.tier, src, now);
  return { id: r.id, kind, shape: it.shape, tier: it.tier, src };
}
const myItems = (db, id) => all(db, "SELECT id, kind, shape, tier, src FROM items WHERE device = ?1 AND used = 0 ORDER BY id", id);
const PUB = "id, country, shape, tier, u, v, pattern, outline, phrase";
const cc = req => (req.cf && typeof req.cf.country === "string" && /^[A-Z]{2}$/.test(req.cf.country)) ? req.cf.country : null;
const pub = o => o && ({ ...o, outline: o.outline ? JSON.parse(o.outline) : null });
const myOrnaments = async (db, id) => (await all(db, `SELECT ${PUB}, hidden FROM ornaments WHERE device = ?1 ORDER BY id DESC LIMIT 100`, id)).map(pub);
let liveMemo = { at: 0, n: 0 };   // counted at most every 15 s per isolate (review 2: reads grow with live users squared)
async function live(db, now) { if (now - liveMemo.at >= 15) liveMemo = { at: now, n: (await one(db, "SELECT COUNT(*) AS n FROM devices WHERE last > ?1", now - 150))?.n || 0 }; return liveMemo.n; }
// a gift is claimable once per local day, 4 h apart (was 12 h: 23:00 then 00:30 next day was refused, audit 12-02); after the first one only with a minute of credited 멍
// (the very first gift is free so a newcomer has something to paint within seconds, review 4 B1) - same rule as /gift
function canGift(d, date, now) { return !!d && (d.credited >= 60 || !d.gift_day) && (!d.gift_day || d.gift_day < date) && now - d.gift_at >= GIFT_GAP; }

let memo = { at: 0, text: null, etag: "" }, chatMemo = { at: 0, rows: [] };   // /state as a ready JSON string + ETag, per isolate (review 9, review 2 #3)
export const resetMemo = () => { memo = { at: 0, text: null, etag: "" }; liveMemo = { at: 0, n: 0 }; chatMemo = { at: 0, rows: [] }; };

export async function handle(req, env, db, { now = Math.floor(Date.now() / 1000), rand = Math.random } = {}) {
  const origin = req.headers.get("origin");
  if (origin && !allowed(origin)) return json({ error: "origin" }, 403);
  const o = origin || undefined;
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: o ? cors(o) : {} });
  const C = cfg(env), url = new URL(req.url), path = url.pathname, day = utcDay(now);
  if (!C.open) return json({ error: "closed" }, 503, o);
  if (!env.IP_SALT) return json({ error: "not configured" }, 503, o);   // fail closed: never hash networks with a known key
  const ip = req.headers.get("cf-connecting-ip") || "", ipk = await hmac(env.IP_SALT, ipKey(ip));

  if (req.method === "GET" && path === "/state") {
    if (!memo.text || now - memo.at >= 15) {
      // ids first over the newest 2000 (narrow rows), then the full rows of <= 400: bounded however big the table gets
      const orns = await all(db, `SELECT ${PUB} FROM ornaments WHERE id IN (SELECT id FROM (SELECT id, at, ROW_NUMBER() OVER (PARTITION BY device ORDER BY at DESC) AS rn
        FROM (SELECT id, device, at FROM ornaments WHERE hidden = 0 ORDER BY at DESC LIMIT 2000)) WHERE rn <= 3 ORDER BY at DESC LIMIT 400) ORDER BY at DESC`);
      const creatures = C.creatures ? await all(db, "SELECT id, kind, main, second, third, top, bottom, bald FROM creatures ORDER BY id DESC LIMIT 40") : [];
      const ghosts = (await all(db, "SELECT path FROM ghosts ORDER BY at DESC LIMIT 30")).map(g => JSON.parse(g.path));
      const total = await getTotal(db, "mung");
      // the tree's record (operator 12-02, growth C): one row per UTC day, rewritten at most every 15 s per isolate
      await run(db, "INSERT INTO days (d, total) VALUES (?1, ?2) ON CONFLICT(d) DO UPDATE SET total = max(total, ?2)", day, total);
      const history = (await all(db, "SELECT d, total FROM days ORDER BY d DESC LIMIT 40")).reverse().map(r => [r.d, r.total]);
      // countries of people sitting right now (growth B flags) and of everyone who ever added 멍
      const sitters = (await all(db, "SELECT country FROM devices WHERE last > ?1 AND last_delta > 0 AND country IS NOT NULL LIMIT 40", now - 90)).map(r => r.country);
      const nations = (await one(db, "SELECT COUNT(DISTINCT country) AS n FROM devices WHERE credited > 0 AND country IS NOT NULL"))?.n || 0;
      const text = JSON.stringify({ total, live: await live(db, now), ornaments: orns.map(pub), creatures: creatures.map(c => ({ ...c, bald: !!c.bald })), ghosts, history, sitters, nations });
      memo = { at: now, text, etag: `"${now}-${text.length}"` };
    }
    const h = { "cache-control": "public, max-age=15", etag: memo.etag, ...(o ? cors(o) : {}) };
    if (req.headers.get("if-none-match") === memo.etag) return new Response(null, { status: 304, headers: h });
    return new Response(memo.text, { status: 200, headers: { "content-type": "application/json; charset=utf-8", ...h } });
  }
  if (req.method === "GET" && path === "/chat") {
    if (!C.chat) return json({ chat: [] }, 200, o);
    if (env.BEATS && !(await env.BEATS.limit({ key: ipk })).success) return json({ error: "slow down" }, 429, o);
    // the last 10 minutes only: chat is a room you walk into, not a history (rows go after a day, see /say).
    // Read once per isolate every 3 s through the time index; each caller's `after` is applied here (security review)
    if (now - chatMemo.at >= 3 || chatMemo.stale) {
      chatMemo = { at: now, rows: (await all(db, "SELECT id, who, text, at FROM chat INDEXED BY chat_at WHERE at > ?1 AND hidden = 0 ORDER BY at DESC LIMIT 30", now - 600)).reverse() };
    }
    const a = +url.searchParams.get("after"), after = Number.isSafeInteger(a) && a > 0 ? a : 0;
    return json({ chat: chatMemo.rows.filter(r => r.id > after) }, 200, o, { "cache-control": "no-store" });
  }
  if (req.method === "GET" && path === "/feedback") {   // the daily Telegram digest reads here (operator 12-02); never public
    if (!env.FEEDBACK_KEY || req.headers.get("authorization") !== "Bearer " + env.FEEDBACK_KEY) return json({ error: "no" }, 403, o);
    const since = Math.max(0, Math.floor(+url.searchParams.get("since") || 0));
    // stats: the digest's one village line (total 멍 seconds now; visitors, their countries and new ornaments since `since`)
    const st = await one(db, "SELECT count(*) AS visitors, count(DISTINCT country) AS countries FROM devices WHERE last > ?1", since);
    const stats = { total: await getTotal(db, "mung"), ...st, ornaments: (await one(db, "SELECT count(*) AS n FROM ornaments WHERE at > ?1", since)).n };
    return json({ feedback: await all(db, "SELECT id, kind, text, lang, country, local, at FROM feedback WHERE at > ?1 ORDER BY at LIMIT 500", since), stats }, 200, o, { "cache-control": "no-store" });
  }
  if (req.method === "GET" && path === "/live") {   // the real-time village (plan-live.md): forwarded to the Village DO
    if (env.LIVE === "0" || !env.VILLAGE) return json({ error: "off" }, 503, o);
    if ((req.headers.get("upgrade") || "").toLowerCase() !== "websocket") return json({ error: "upgrade" }, 426, o);
    if (env.BEATS && !(await env.BEATS.limit({ key: "live:" + ipk })).success) return json({ error: "slow down" }, 429, o);   // own key: reconnect bursts must not cost /beat credit
    // the device id rides as a subprotocol ("mung", "id.<hex>"): a socket URL would put the secret in logs
    const protos = (req.headers.get("sec-websocket-protocol") || "").split(",").map(s => s.trim());
    const lid = (protos.find(s => s.startsWith("id.")) || "").slice(3);
    if (!protos.includes("mung") || !goodId(lid)) return json({ error: "bad id" }, 400, o);
    const d = await one(db, "SELECT credited, banned FROM devices WHERE id = ?1", lid);
    if (!d) return json({ error: "hello first" }, 409, o);
    if (d.banned) return json({ error: "off" }, 403, o);
    const who = (await hmac(env.IP_SALT, "who|" + lid)).slice(0, 8);
    const h = new Headers({ upgrade: "websocket", "x-who": who, "x-cc": cc(req) || "", "x-mung": String(d.credited || 0), "x-ipk": ipk });
    return env.VILLAGE.get(env.VILLAGE.idFromName("v1")).fetch("https://village/live", { headers: h });
  }
  if (req.method !== "POST") return json({ error: "not found" }, 404, o);
  if (+(req.headers.get("content-length") || 0) > BODY_MAX) return json({ error: "too big" }, 413, o);
  const text = await req.text();
  if (text.length > BODY_MAX) return json({ error: "too big" }, 413, o);
  let b; try { b = JSON.parse(text); } catch { return json({ error: "bad json" }, 400, o); }
  if (!b || !goodId(b.id)) return json({ error: "bad id" }, 400, o);
  const limiter = path === "/beat" ? env.BEATS : env.WRITES;
  if (limiter && !(await limiter.limit({ key: ipk })).success) return json({ error: "slow down" }, 429, o);

  if (path === "/hello") {
    let d = await one(db, "SELECT * FROM devices WHERE id = ?1", b.id);
    if (!d) {
      if (!(await take(db, `${day}|new|${ipk}`, C.newIpDay))) return json({ error: "busy" }, 429, o);
      const code = [...Array(8)].map(() => "abcdefghijkmnpqrstuvwxyz23456789"[Math.floor(rand() * 32)]).join("");
      const from = goodCode(b.from) ? b.from : null;
      await run(db, "INSERT INTO devices (id, code, ipk, first_at, from_code) VALUES (?1, ?2, ?3, ?4, ?5) ON CONFLICT(id) DO NOTHING", b.id, code, ipk, now, from);
      d = await one(db, "SELECT * FROM devices WHERE id = ?1", b.id);
    }
    await run(db, "UPDATE devices SET last = ?2 WHERE id = ?1 AND ?2 - last >= 5", b.id, now);   // counted as here now
    const date = goodDate(b.date, now) ? b.date : day;
    return json({ code: d.code, credited: d.credited, items: await myItems(db, b.id), mine: await myOrnaments(db, b.id), canGift: canGift(d, date, now),
                  total: await getTotal(db, "mung"), live: await live(db, now) }, 200, o);
  }
  const dev = await one(db, "SELECT * FROM devices WHERE id = ?1", b.id);
  if (!dev) return json({ error: "hello first" }, 409, o);

  if (path === "/beat") {
    const sat = Math.max(0, Math.min(C.beatCap, Math.floor(+b.sat || 0)));
    // one atomic statement: concurrent beats cannot credit the same gap twice (review 7)
    const r = await one(db, `UPDATE devices SET last_delta = max(0, min(?2, ?3 - last)), credited = credited + max(0, min(?2, ?3 - last)), last = ?3, country = coalesce(?4, country)
      WHERE id = ?1 AND ?3 - last >= 5 RETURNING last_delta, credited, granted_mung, from_code, invite_paid`, b.id, sat, now, cc(req));
    const granted = [];
    if (r && r.last_delta > 0 && (await take(db, `${day}|mung|${dev.ipk}`, C.ipMungDay, r.last_delta))) {
      // the global ceiling only caps the shared tree; my own ornaments and invite pay stay per device / network (security review)
      if (await take(db, `${day}|mung|all`, C.allMungDay, r.last_delta)) await addTotal(db, "mung", r.last_delta);
      // one ornament per mungEvery credited seconds, no daily cap (operator 2026-11-29); the per-network 멍 cap still bounds it
      if (Math.floor(r.credited / C.mungEvery) > r.granted_mung) {
        const g = await one(db, "UPDATE devices SET granted_mung = granted_mung + 1 WHERE id = ?1 AND granted_mung = ?2 RETURNING granted_mung", b.id, r.granted_mung);
        if (g) granted.push(await grant(db, b.id, "orn", "mung", now, rand));
      }
      // the friend who invited me is paid once I have really sat a minute (review 11)
      if (r.from_code && !r.invite_paid && r.credited >= 60) {
        const inv = await one(db, "SELECT id, ipk FROM devices WHERE code = ?1", r.from_code);
        const paid = inv && inv.id !== b.id && inv.ipk !== dev.ipk && await one(db, "UPDATE devices SET invite_paid = 1 WHERE id = ?1 AND invite_paid = 0 RETURNING id", b.id);
        if (paid && (await take(db, `${day}|inv|${inv.id}`, C.inviteDay))) { await grant(db, inv.id, "orn", "invite", now, rand); await grant(db, inv.id, "shape", "invite", now, rand); }
      }
    }
    const path_ = r && b.path !== undefined ? cleanPath(b.path) : null;   // only on an accepted beat (review 2 #9)
    if (path_) {
      const slot = (await one(db, "INSERT INTO totals (k, n) VALUES ('ghost', 1) ON CONFLICT(k) DO UPDATE SET n = n + 1 RETURNING n")).n % 30;
      await run(db, "INSERT INTO ghosts (slot, path, at) VALUES (?1, ?2, ?3) ON CONFLICT(slot) DO UPDATE SET path = ?2, at = ?3", slot, JSON.stringify(path_), now);
    }
    const fresh = await one(db, "SELECT * FROM devices WHERE id = ?1", b.id);
    const out = { total: await getTotal(db, "mung"), credited: fresh.credited, live: await live(db, now), granted, canGift: canGift(fresh, goodDate(b.date, now) ? b.date : day, now) };
    out.items = await myItems(db, b.id);   // invite grants arrive on the inviter's next beat
    return json(out, 200, o);
  }

  if (path === "/feedback") {   // a note to the maker from the ... menu: kind 0 liked / 1 odd / 2 wish, <= 300 chars, no contact kept
    const t = typeof b.text === "string" ? b.text.trim().slice(0, 300) : "", kind = [0, 1, 2].includes(b.kind) ? b.kind : 0;
    if (!t) return json({ error: "empty" }, 400, o);
    if (!(await take(db, `${day}|fb|${dev.ipk}`, 5))) return json({ error: "busy" }, 429, o);
    const lang = typeof b.lang === "string" && /^[a-z]{2}(-[A-Za-z]{2,4})?$/.test(b.lang) ? b.lang : null, local = typeof b.local === "string" && /^\d{2}:\d{2}$/.test(b.local) ? b.local : null;
    await run(db, "INSERT INTO feedback (device, kind, text, lang, country, local, at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)", b.id, kind, t, lang, cc(req), local, now);
    return json({ ok: true }, 200, o);
  }

  if (path === "/gift") {
    if (!goodDate(b.date, now)) return json({ error: "bad date" }, 400, o);
    if (dev.credited < 60 && dev.gift_day) return json({ error: "mung first" }, 409, o);
    const r = await one(db, "UPDATE devices SET gift_day = ?2, gift_at = ?3 WHERE id = ?1 AND (gift_day IS NULL OR gift_day < ?2) AND ?3 - gift_at >= ?4 RETURNING id", b.id, b.date, now, GIFT_GAP);
    if (!r) return json({ error: "already" }, 409, o);
    if (!(await take(db, `${day}|gift|${dev.ipk}`, C.giftIpDay))) return json({ error: "busy" }, 429, o);
    const item = await grant(db, b.id, "orn", "santa", now, rand);
    return json({ item, items: await myItems(db, b.id), canGift: false }, 200, o);
  }

  if (path === "/ornament") {
    if (dev.banned) return json({ error: "off" }, 403, o);
    const u = +b.u, v = +b.v, phrase = b.phrase;
    if (!(u >= 0 && u <= 1 && v >= 0 && v <= 1) || !Number.isInteger(phrase) || phrase < 0 || phrase > 7 || !Number.isInteger(b.item)) return json({ error: "bad request" }, 400, o);
    const pattern = b.pattern == null ? null : goodPattern(b.pattern) && C.paint ? b.pattern : false;
    if (pattern === false) return json({ error: "bad pattern" }, 400, o);
    const done = await one(db, `SELECT ${PUB} FROM ornaments WHERE item = ?1 AND device = ?2`, b.item, b.id);
    if (done) return json({ ornament: pub(done), items: await myItems(db, b.id), mine: await myOrnaments(db, b.id) }, 200, o);   // a retry after a lost answer
    const it = await one(db, "SELECT kind FROM items WHERE id = ?1 AND device = ?2 AND used = 0", b.item, b.id);
    if (!it) return json({ error: "no item" }, 409, o);
    const outline = it.kind === "shape" ? cleanOutline(b.outline) : null;
    if (it.kind === "shape" && (!outline || !C.paint)) return json({ error: "bad outline" }, 400, o);
    if (!(await take(db, `${day}|orn|${dev.ipk}`, C.ornIpDay))) return json({ error: "busy" }, 429, o);
    const sp = await one(db, "UPDATE items SET used = 1 WHERE id = ?1 AND device = ?2 AND used = 0 RETURNING shape, tier", b.item, b.id);
    if (!sp) return json({ error: "no item" }, 409, o);
    const country = (req.cf && typeof req.cf.country === "string" && /^[A-Z]{2}$/.test(req.cf.country)) ? req.cf.country : null;
    const orn = await one(db, `INSERT INTO ornaments (item, device, country, shape, tier, u, v, pattern, outline, phrase, at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11) RETURNING ${PUB}`,
      b.item, b.id, country, sp.shape, sp.tier, u, v, pattern, outline ? JSON.stringify(outline) : null, phrase, now);
    return json({ ornament: pub(orn), items: await myItems(db, b.id), mine: await myOrnaments(db, b.id) }, 200, o);
  }

  if (path === "/report") {
    if (!Number.isInteger(b.ornament)) return json({ error: "bad request" }, 400, o);
    if (now - dev.first_at < 600 || dev.credited < C.reportMung) return json({ ok: true, counted: false }, 200, o);   // fresh ids don't count (review 6)
    if (!(await one(db, "SELECT id FROM ornaments WHERE id = ?1", b.ornament))) return json({ ok: true, counted: false }, 200, o);
    if (await one(db, "SELECT 1 AS x FROM reports WHERE ornament = ?1 AND ipk = ?2", b.ornament, dev.ipk)) return json({ ok: true, counted: false }, 200, o);
    if (!(await take(db, `${day}|rep|${dev.ipk}`, C.reportIpDay))) return json({ ok: true, counted: false }, 200, o);
    const ins = await one(db, "INSERT INTO reports (ornament, ipk) VALUES (?1, ?2) ON CONFLICT DO NOTHING RETURNING ornament", b.ornament, dev.ipk);
    if (!ins) return json({ ok: true, counted: false }, 200, o);
    const r = await one(db, "UPDATE ornaments SET reports = reports + 1, hidden = CASE WHEN reports + 1 >= ?2 THEN 1 ELSE hidden END WHERE id = ?1 RETURNING hidden, reports, device", b.ornament, C.hideAt);
    if (r && r.hidden && r.reports === C.hideAt) {
      await one(db, "UPDATE devices SET hidden_n = hidden_n + 1, banned = CASE WHEN hidden_n + 1 >= ?2 THEN 1 ELSE banned END WHERE id = ?1 RETURNING banned", r.device, C.banAt);
      // a banned device only loses new ornaments; its old ones stay (no automatic mass-hide: security review 11-29)
      memo.at = 0; memo.text = null;
    }
    return json({ ok: true, counted: true }, 200, o);
  }

  if (path === "/say") {
    if (!C.chat) return json({ error: "off" }, 503, o);
    // two lines hidden by reports in a day = quiet for a day; never a lifetime ban from chat (security review)
    if (dev.banned || (await one(db, "SELECT COUNT(*) AS n FROM chat WHERE device = ?1 AND hidden = 1 AND at > ?2", b.id, now - DAY_S)).n >= 2) return json({ error: "off" }, 403, o);
    const t = cleanChat(b.text);
    if (!t) return json({ error: "bad text" }, 400, o);
    if (blockedChat(t)) return json({ error: "blocked" }, 422, o);
    const lastMsg = await one(db, "SELECT text, at FROM chat WHERE device = ?1 ORDER BY id DESC LIMIT 1", b.id);
    if (lastMsg && (now - lastMsg.at < 3 || (lastMsg.text === t && now - lastMsg.at < 60))) return json({ error: "slow down" }, 429, o);
    // per device, per home network, per network it speaks from now, and a global cap that keeps D1 writes for the tree
    if (!(await take(db, `${day}|say|${b.id}`, C.chatDev)) || !(await take(db, `${day}|sayip|${dev.ipk}`, C.chatIp))
        || (ipk !== dev.ipk && !(await take(db, `${day}|sayip|${ipk}`, C.chatIp))) || !(await take(db, `${day}|say|all`, C.chatAll))) return json({ error: "busy" }, 429, o);
    const who = (await hmac(env.IP_SALT, "who|" + b.id)).slice(0, 8);
    await run(db, "DELETE FROM chat WHERE at < ?1", now - DAY_S);
    if (Math.random() < 0.02) {   // housekeeping: old day counters and reports on deleted lines
      await run(db, "DELETE FROM counts WHERE k < ?1", utcDay(now - 2 * DAY_S));
      await run(db, "DELETE FROM chat_reports WHERE msg < (SELECT COALESCE(MIN(id), 0) FROM chat)");
    }
    chatMemo.stale = true;
    const r = await one(db, "INSERT INTO chat (device, who, text, at) VALUES (?1, ?2, ?3, ?4) RETURNING id, who, text, at", b.id, who, t, now);
    if (env.VILLAGE && env.LIVE !== "0") {   // the line pops at once in the live village; the /chat poll still delivers it if this fails
      try { await env.VILLAGE.get(env.VILLAGE.idFromName("v1")).fetch("https://village/chat", { method: "POST", body: JSON.stringify({ ...r, cc: cc(req) || "" }) }); }
      catch (e) { console.log("live chat broadcast failed", String(e)); }
    }
    return json({ msg: r }, 200, o);
  }

  if (path === "/chat-report") {
    if (!Number.isInteger(b.msg)) return json({ error: "bad request" }, 400, o);
    const no = json({ ok: true, counted: false }, 200, o);
    if (now - dev.first_at < 600 || dev.credited < C.reportMung) return no;   // fresh ids don't count (same rule as /report)
    if (!(await take(db, `${day}|rep|${dev.ipk}`, C.reportIpDay))) return no;
    const ins = await one(db, "INSERT INTO chat_reports (msg, ipk) SELECT ?1, ?2 WHERE EXISTS (SELECT 1 FROM chat WHERE id = ?1 AND at > ?3) ON CONFLICT DO NOTHING RETURNING msg", b.msg, dev.ipk, now - 600);
    if (!ins) return no;
    const r = await one(db, "UPDATE chat SET reports = reports + 1, hidden = CASE WHEN reports + 1 >= ?2 THEN 1 ELSE hidden END WHERE id = ?1 RETURNING hidden, reports, device", b.msg, C.chatHideAt);
    if (r && r.hidden) chatMemo.stale = true;
    return json({ ok: true, counted: true }, 200, o);
  }

  if (path === "/creature") {
    if (!C.creatures) return json({ error: "off" }, 503, o);
    if (!goodCreature(b)) return json({ error: "bad creature" }, 400, o);
    if (!(await take(db, `${day}|cr|${b.id}`, C.creatureDevDay)) || !(await take(db, `${day}|crip|${dev.ipk}`, C.creatureIpDay))) return json({ error: "busy" }, 429, o);
    const r = await one(db, "INSERT INTO creatures (kind, main, second, third, top, bottom, bald, at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8) RETURNING id", b.kind, b.main, b.second, b.third ?? null, b.top, b.bottom, b.bald ? 1 : 0, now);
    memo.at = 0; memo.text = null;
    return json({ ok: true, cid: r.id }, 200, o);   // cid: the page skips its own fluff when /state brings it back
  }
  return json({ error: "not found" }, 404, o);
}

