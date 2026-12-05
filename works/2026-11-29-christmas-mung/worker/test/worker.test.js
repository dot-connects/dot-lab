// The expensive-if-wrong rules (plan.md, review items 3, 6, 7, 10, 11): crediting, grants, spends, reports.
import { test, beforeEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { handle, resetMemo, cleanPath, goodDate } from "../src/app.js";

let sqlite, db, now, env;
const T0 = Date.parse("2026-12-05T03:00:00Z") / 1000;
const ID = n => n.toString(16).padStart(32, "0");
const SITE = "https://dot-connects.github.io";
let seq = 0;
const rand = () => ((seq = (seq * 9301 + 49297) % 233280) / 233280);

beforeEach(() => {
  sqlite = new DatabaseSync(":memory:");
  sqlite.exec(readFileSync(new URL("../schema.sql", import.meta.url), "utf8"));
  const stmt = (sql, a) => ({
    first: async () => sqlite.prepare(sql).get(...a) ?? null,
    run: async () => sqlite.prepare(sql).run(...a),
    all: async () => ({ results: sqlite.prepare(sql).all(...a) }),
  });
  db = { prepare: sql => ({ bind: (...a) => stmt(sql, a.map(v => v === undefined ? null : v)) }) };
  now = T0; env = { IP_SALT: "t" }; seq = 1; resetMemo();
});

async function call(path, body, { ip = "1.2.3.4", origin = SITE, method = "POST", country = "KR" } = {}) {
  const h = { "content-type": "text/plain", "cf-connecting-ip": ip };
  if (origin) h.origin = origin;
  const req = new Request("https://w.test" + path, { method, headers: h, body: body ? JSON.stringify(body) : undefined });
  if (country) Object.defineProperty(req, "cf", { value: { country } });
  const res = await handle(req, env, db, { now, rand });
  return { status: res.status, body: await res.json().catch(() => null) };
}
const hello = (id, extra = {}, opt) => call("/hello", { id, date: "2026-12-05", ...extra }, opt);
const beat = (id, sat, extra = {}, opt) => call("/beat", { id, sat, ...extra }, opt);
async function sitFor(id, seconds, opt) { for (let s = 0; s < seconds; s += 60) { now += 60; await beat(id, 60, {}, opt); } }
const total = () => sqlite.prepare("SELECT n FROM totals WHERE k = 'mung'").get()?.n || 0;

test("hello: a new device gets a public code; the same id keeps it; foreign origins are refused", async () => {
  const a = await hello(ID(1));
  assert.equal(a.status, 200); assert.match(a.body.code, /^[a-z2-9]{8}$/);
  assert.equal((await hello(ID(1))).body.code, a.body.code);
  assert.equal((await hello(ID(2), {}, { origin: "https://evil.example" })).status, 403);
  assert.equal((await call("/beat", { id: ID(9), sat: 60 })).status, 409);   // no hello yet
});

test("hello: at most 30 new devices a day per network", async () => {
  for (let i = 1; i <= 30; i++) assert.equal((await hello(ID(i))).status, 200);
  assert.equal((await hello(ID(31))).status, 429);
  assert.equal((await hello(ID(32), {}, { ip: "5.6.7.8" })).status, 200);
});

test("beat: credit = min(sat, gap, 70); beats under 5 s apart credit nothing", async () => {
  await hello(ID(1));
  now += 60; await beat(ID(1), 60);
  assert.equal(total(), 60);
  now += 2; await beat(ID(1), 60);            // too soon
  assert.equal(total(), 60);
  now += 30; await beat(ID(1), 60);           // gap 32 s caps the claim
  assert.equal(total(), 92);
  now += 600; await beat(ID(1), 9999);        // the 70 s cap
  assert.equal(total(), 162);
  now += 60; await beat(ID(1), 0);            // walking, not sitting
  assert.equal(total(), 162);
});

test("beat: two beats at the same second credit the gap once", async () => {
  await hello(ID(1)); now += 60;
  await Promise.all([beat(ID(1), 60), beat(ID(1), 60)]);
  assert.equal(total(), 60);
});

test("beat: one ornament per 30 min of credited 멍, no daily cap", async () => {
  await hello(ID(1));
  await sitFor(ID(1), 1800);
  let items = sqlite.prepare("SELECT * FROM items WHERE device = ?").all(ID(1));
  assert.equal(items.length, 1); assert.equal(items[0].src, "mung");
  env.IP_MUNG_DAY_S = String(1e9);
  await sitFor(ID(1), 1800 * 8);
  items = sqlite.prepare("SELECT * FROM items WHERE device = ?").all(ID(1));
  assert.equal(items.length, 9);
});

test("beat: per-network 멍 cap stops the shared total", async () => {
  env.IP_MUNG_DAY_S = "100";
  await hello(ID(1)); await sitFor(ID(1), 300);
  assert.ok(total() <= 100);
});

test("invite: paid once the friend has sat a minute; not on the same network; once per friend", async () => {
  const a = (await hello(ID(1))).body.code;
  await hello(ID(2), { from: a }, { ip: "9.9.9.9" });
  now += 30; await beat(ID(2), 30, {}, { ip: "9.9.9.9" });
  assert.equal(sqlite.prepare("SELECT COUNT(*) n FROM items WHERE device = ?").get(ID(1)).n, 0);
  now += 60; await beat(ID(2), 60, {}, { ip: "9.9.9.9" });
  const got = sqlite.prepare("SELECT kind FROM items WHERE device = ? ORDER BY id").all(ID(1)).map(r => r.kind);
  assert.deepEqual(got, ["orn", "shape"]);
  now += 60; await beat(ID(2), 60, {}, { ip: "9.9.9.9" });
  assert.equal(sqlite.prepare("SELECT COUNT(*) n FROM items WHERE device = ?").get(ID(1)).n, 2);
  // same network: no grant
  await hello(ID(3), { from: a });
  await sitFor(ID(3), 120);
  assert.equal(sqlite.prepare("SELECT COUNT(*) n FROM items WHERE device = ?").get(ID(1)).n, 2);
});

test("gift: the first is free, later ones need a minute of 멍; one per local day and 4 h apart, date near UTC", async () => {
  await hello(ID(1));
  const g = await call("/gift", { id: ID(1), date: "2026-12-05" });   // a newcomer's first gift needs no 멍
  assert.equal(g.status, 200); assert.ok(g.body.item.id);
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-05" })).status, 409);
  now += 3600; assert.equal((await call("/gift", { id: ID(1), date: "2026-12-06" })).status, 409);   // < 4 h
  now += 12 * 3600; assert.equal((await call("/gift", { id: ID(1), date: "2026-12-06" })).status, 409);   // mung first
  await sitFor(ID(1), 60);
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-06" })).status, 200);
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-20" })).status, 400);
  assert.equal(goodDate("2026-12-06", T0), true); assert.equal(goodDate("2026-12-08", T0), false);
});

async function itemFor(id) { await hello(id); await sitFor(id, 60); return (await call("/gift", { id, date: "2026-12-05" })).body.item; }
const PAT = "1".repeat(4096);

test("ornament: spends its item once; a retry returns the same ornament; others can't spend it", async () => {
  const it = await itemFor(ID(1));
  const body = { id: ID(1), item: it.id, u: 0.3, v: 0.5, pattern: PAT, phrase: 2 };
  const a = await call("/ornament", body);
  assert.equal(a.status, 200); assert.equal(a.body.ornament.country, "KR"); assert.equal(a.body.ornament.device, undefined);
  const b = await call("/ornament", body);
  assert.equal(b.body.ornament.id, a.body.ornament.id);
  assert.equal(sqlite.prepare("SELECT COUNT(*) n FROM ornaments").get().n, 1);
  await hello(ID(2), {}, { ip: "2.2.2.2" });
  assert.equal((await call("/ornament", { ...body, id: ID(2) }, { ip: "2.2.2.2" })).status, 409);
});

test("ornament: patterns are 4096 digits 0-6; a shape item needs an outline; bad positions refused", async () => {
  const it = await itemFor(ID(1));
  const base = { id: ID(1), item: it.id, u: 0.3, v: 0.5, phrase: 0 };
  assert.equal((await call("/ornament", { ...base, pattern: "a".repeat(4096) })).status, 400);
  assert.equal((await call("/ornament", { ...base, pattern: "data:image/png;base64,AAAA" })).status, 400);
  assert.equal((await call("/ornament", { ...base, u: 2 })).status, 400);
  assert.equal((await call("/ornament", { ...base, phrase: 8 })).status, 400);
  assert.equal(sqlite.prepare("SELECT used FROM items WHERE id = ?").get(it.id).used, 0);   // nothing spent on a refusal
  const shape = sqlite.prepare("INSERT INTO items (device, kind, shape, tier, src, at) VALUES (?, 'shape', 'drawn', 2, 'invite', 0) RETURNING id").get(ID(1)).id;
  assert.equal((await call("/ornament", { ...base, item: shape })).status, 400);
  const ok = await call("/ornament", { ...base, item: shape, outline: [[0, 0], [63, 0], [32, 63]] });
  assert.equal(ok.status, 200); assert.deepEqual(ok.body.ornament.outline, [[0, 0], [63, 0], [32, 63]]);
});

test("report: fresh devices don't count; 3 networks hide it; a second hidden ornament stops new ones", async () => {
  const mk = async (id, ip) => { await hello(id, {}, { ip }); await sitFor(id, 300, { ip }); };
  const owner = ID(1); await mk(owner, "1.1.1.1");
  const place = async () => { const it = (await call("/gift", { id: owner, date: "2026-12-05" }, { ip: "1.1.1.1" })).body?.item
      || sqlite.prepare("INSERT INTO items (device, kind, shape, tier, src, at) VALUES (?, 'orn', 'ball', 0, 'mung', 0) RETURNING id, shape").get(owner);
    return (await call("/ornament", { id: owner, item: it.id, u: 0.1, v: 0.1, phrase: 0 }, { ip: "1.1.1.1" })).body.ornament.id; };
  const o1 = await place(), o2 = await place(), o3 = await place();
  const fresh = ID(50); await hello(fresh, {}, { ip: "50.0.0.1" });
  assert.equal((await call("/report", { id: fresh, ornament: o1 }, { ip: "50.0.0.1" })).body.counted, false);
  for (let i = 0; i < 3; i++) await mk(ID(10 + i), `10.0.0.${i}`);
  now += 700;
  for (let i = 0; i < 3; i++) await call("/report", { id: ID(10 + i), ornament: o1 }, { ip: `10.0.0.${i}` });
  assert.equal(sqlite.prepare("SELECT hidden FROM ornaments WHERE id = ?").get(o1).hidden, 1);
  // the same network twice counts once
  await call("/report", { id: ID(10), ornament: o2 }, { ip: "10.0.0.0" }); await call("/report", { id: ID(10), ornament: o2 }, { ip: "10.0.0.0" });
  assert.equal(sqlite.prepare("SELECT reports FROM ornaments WHERE id = ?").get(o2).reports, 1);
  for (let i = 1; i < 3; i++) await call("/report", { id: ID(10 + i), ornament: o2 }, { ip: `10.0.0.${i}` });
  assert.equal(sqlite.prepare("SELECT banned FROM devices WHERE id = ?").get(owner).banned, 1);
  assert.equal(sqlite.prepare("SELECT hidden FROM ornaments WHERE id = ?").get(o3).hidden, 0);   // old ones stay
  const it = sqlite.prepare("INSERT INTO items (device, kind, shape, tier, src, at) VALUES (?, 'orn', 'ball', 0, 'mung', 0) RETURNING id").get(owner);
  assert.equal((await call("/ornament", { id: owner, item: it.id, u: 0.1, v: 0.1, phrase: 0 }, { ip: "1.1.1.1" })).status, 403);
});

test("state: hidden ornaments out, at most 3 per device, no device ids", async () => {
  await hello(ID(1));
  for (let i = 0; i < 5; i++) {
    const it = sqlite.prepare("INSERT INTO items (device, kind, shape, tier, src, at) VALUES (?, 'orn', 'ball', 0, 'mung', 0) RETURNING id").get(ID(1));
    now += 1; await call("/ornament", { id: ID(1), item: it.id, u: 0.1, v: 0.1, phrase: 0 });
  }
  const s = await call("/state", null, { method: "GET" });
  assert.equal((await handle(new Request("https://w.test/state", { headers: { "if-none-match": JSON.stringify("x") } }), env, db, { now, rand })).status, 200);
  assert.equal(s.body.ornaments.length, 3);
  assert.ok(s.body.ornaments.every(o => o.device === undefined));
});

test("creature: only the small colour spec; 3 a day per device", async () => {
  await hello(ID(1));
  const c = { id: ID(1), kind: "cat", main: "#aabbcc", second: "#112233", top: "#445566", bottom: "#778899", bald: false };
  assert.equal((await call("/creature", { ...c, kind: "dragon" })).status, 400);
  assert.equal((await call("/creature", { ...c, main: "red" })).status, 400);
  assert.equal((await call("/creature", { ...c, third: "black" })).status, 400);
  const made = await call("/creature", { ...c, third: "#000000" });
  assert.equal(made.status, 200);
  const top = (await call("/state", null, { method: "GET" })).body.creatures[0];
  assert.equal(top.third, "#000000"); assert.equal(top.id, made.body.cid);
  for (let i = 0; i < 2; i++) assert.equal((await call("/creature", c)).status, 200);
  assert.equal((await call("/creature", c)).status, 429);
});

test("cleanPath clamps to the island and rejects junk", () => {
  assert.deepEqual(cleanPath([[1.4, -99, 0], [30, 2.6, 1]]), [[1, -23, 0], [23, 3, 1]]);
  assert.equal(cleanPath([[1, 2]]), null);
  assert.equal(cleanPath([[1, 2, 0], ["x", 2, 0]]), null);
});

test("review 2: canGift: free first, then waits for a minute of 멍; an earlier date can't win a second gift; refused beats store no ghost", async () => {
  assert.equal((await hello(ID(1))).body.canGift, true);   // a newcomer's first gift
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-05" })).status, 200);
  now += 13 * 3600;
  assert.equal((await hello(ID(1), { date: "2026-12-06" })).body.canGift, false);   // the next one waits for 멍
  now += 60; const b1 = await beat(ID(1), 60, { date: "2026-12-06", path: [[1, 2, 0], [3, 4, 0]] });
  assert.equal(b1.body.canGift, true);
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-06" })).status, 200);
  now += 13 * 3600;
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-06" })).status, 409);   // the same day again
  assert.equal((await call("/gift", { id: ID(1), date: "2026-12-05" })).status, 409);   // going back a day
  const ghosts = () => sqlite.prepare("SELECT COUNT(*) n FROM ghosts").get().n;
  await beat(ID(1), 0); const g0 = ghosts(); now += 1; await beat(ID(1), 0, { path: [[1, 2, 0], [3, 4, 0]] });   // < 5 s after the last: refused
  assert.equal(ghosts(), g0);
});

test("review 2: a global day ceiling on the shared total", async () => {
  env.ALL_MUNG_DAY_S = "100";
  await hello(ID(1)); await hello(ID(2), {}, { ip: "8.8.8.8" });
  await sitFor(ID(1), 120); await sitFor(ID(2), 120, { ip: "8.8.8.8" });
  assert.ok(total() <= 100);
  env.MUNG_ORNAMENT_S = "60";   // past the ceiling, my own ornaments still come
  await sitFor(ID(1), 180);
  assert.ok(sqlite.prepare("SELECT COUNT(*) n FROM items WHERE device = ?").get(ID(1)).n >= 1);
});

// ---------- chat (operator 2026-11-29): short, filtered, rate-limited, reportable, gone after a day ----------
const say = (id, text, opt) => call("/say", { id, text }, opt);
const listen = async (after = 0) => (await call(`/chat?after=${after}`, undefined, { method: "GET" })).body.chat;

test("chat: a line shows to everyone under an anonymous tag; 20 characters at most; blank refused", async () => {
  await hello(ID(1)); await hello(ID(2));
  const r = await say(ID(1), "  메리   크리스마스!  ");
  assert.equal(r.status, 200);
  const c = await listen();
  assert.equal(c.length, 1); assert.equal(c[0].text, "메리 크리스마스!");
  assert.match(c[0].who, /^[0-9a-f]{8}$/); assert.ok(!JSON.stringify(c).includes(ID(1)));
  assert.equal((await say(ID(2), "가".repeat(21))).status, 400);
  assert.equal((await say(ID(2), "   ")).status, 400);
  assert.equal((await say(ID(2), "a\u0007b")).status, 400);
  assert.equal((await listen(c[0].id)).length, 0);   // after= skips what I have
});

test("chat: swears, links and phone numbers are refused, also spaced or with digits inside", async () => {
  await hello(ID(1));
  for (const bad of ["시발", "씨 발 놈", "병1신", "ㅅㅂ", "f u c k", "www.x.com 와", "010-1234-5678", "오픈카톡 와"]) {
    now += 5; assert.equal((await say(ID(1), bad)).status, 422, bad);
  }
  now += 5; assert.equal((await say(ID(1), "시바견 귀여워")).status, 200);   // a dog, not a swear
  assert.equal((await listen()).length, 1);
});

test("chat: one line per 3 s per device, no same line twice in a minute, banned devices are silent", async () => {
  await hello(ID(1));
  assert.equal((await say(ID(1), "안녕")).status, 200);
  now += 1; assert.equal((await say(ID(1), "반가워")).status, 429);
  now += 3; assert.equal((await say(ID(1), "안녕")).status, 429);
  now += 3; assert.equal((await say(ID(1), "반가워")).status, 200);
  sqlite.prepare("UPDATE devices SET banned = 1 WHERE id = ?").run(ID(1));
  now += 5; assert.equal((await say(ID(1), "또 왔어")).status, 403);
});

test("chat: three reports from settled visitors on other networks hide a line; the 10-minute window and the day cleanup", async () => {
  await hello(ID(1)); await hello(ID(2), {}, { ip: "5.5.5.5" }); await hello(ID(3), {}, { ip: "6.6.6.6" }); await hello(ID(4), {}, { ip: "6.6.6.6" }); await hello(ID(5), {}, { ip: "7.7.7.7" });
  await say(ID(1), "첫 말"); assert.equal((await call("/chat-report", { id: ID(2), msg: (await listen())[0].id }, { ip: "5.5.5.5" })).body.counted, false);   // fresh ids don't count
  now += 601; await sitFor(ID(2), 300, { ip: "5.5.5.5" }); await sitFor(ID(3), 300, { ip: "6.6.6.6" }); await sitFor(ID(4), 300, { ip: "6.6.6.6" }); await sitFor(ID(5), 300, { ip: "7.7.7.7" });
  await say(ID(1), "나쁜 말은 아님");
  const msg = (await listen())[0].id;
  assert.equal((await call("/chat-report", { id: ID(2), msg }, { ip: "5.5.5.5" })).body.counted, true);
  assert.equal((await call("/chat-report", { id: ID(2), msg }, { ip: "5.5.5.5" })).body.counted, false);   // once per network
  assert.equal((await listen()).length, 1);
  assert.equal((await call("/chat-report", { id: ID(3), msg }, { ip: "6.6.6.6" })).body.counted, true);
  assert.equal((await listen()).length, 1);
  assert.equal((await call("/chat-report", { id: ID(5), msg }, { ip: "7.7.7.7" })).body.counted, true);
  assert.equal((await listen()).length, 0);
  now += 900 + 601; await say(ID(4), "새 말", { ip: "6.6.6.6" });
  assert.equal((await listen()).length, 1);   // only the fresh one: older than 10 minutes drops out
  now += 86401; await say(ID(4), "다음 날", { ip: "6.6.6.6" });
  assert.equal(sqlite.prepare("SELECT COUNT(*) n FROM chat").get().n, 1);   // a day old: deleted
});

test("chat: two hidden lines in a day quiet a device for a day only, ornaments untouched; old lines can't be reported", async () => {
  env.CHAT_HIDE_AT = "1";
  await hello(ID(1)); await hello(ID(2), {}, { ip: "5.5.5.5" });
  now += 601; await sitFor(ID(2), 300, { ip: "5.5.5.5" });
  for (const text of ["하나", "둘"]) {
    now += 5; await say(ID(1), text);
    const msg = (await listen()).at(-1).id;
    assert.equal((await call("/chat-report", { id: ID(2), msg }, { ip: "5.5.5.5" })).body.counted, true);
  }
  now += 5; assert.equal((await say(ID(1), "셋")).status, 403);
  assert.equal(sqlite.prepare("SELECT banned FROM devices WHERE id = ?").get(ID(1)).banned, 0);
  now += 86401; assert.equal((await say(ID(1), "다시 왔어")).status, 200);
  const old = (await listen()).at(-1).id;
  now += 601; assert.equal((await call("/chat-report", { id: ID(2), msg: old }, { ip: "5.5.5.5" })).body.counted, false);   // off screen
});

test("chat filter: unicode tricks caught, everyday words pass", async () => {
  const { blockedChat, cleanChat } = await import("../src/app.js");
  for (const bad of ["ｆｕｃｋ", "ᄉᄇ", "010.1234.5678", "abc.shop 와"]) assert.equal(blockedChat(bad), true, bad);
  for (const bad of ["시\u00ad발", "씨\u2060발", "\u3164", "a\u202eb"]) assert.equal(cleanChat(bad), null, bad);
  for (const ok of ["보지 마", "새끼 고양이", "3시 발표", "다시 발견", "불이 꺼져", "배고파 죽어", "sussex"]) assert.equal(blockedChat(ok), false, ok);
  assert.equal(cleanChat(" 안녕  하세요 "), "안녕 하세요");
});

test("12-02: 23:00 then 00:30 the next local day is a new gift (was refused by the old 12 h gap)", async () => {
  await hello(ID(7)); await sitFor(ID(7), 60);
  assert.equal((await call("/gift", { id: ID(7), date: "2026-12-05" })).status, 200);
  now += 90 * 60; assert.equal((await call("/gift", { id: ID(7), date: "2026-12-06" })).status, 409);   // 1.5 h later: still too soon
  now += 3 * 3600; assert.equal((await call("/gift", { id: ID(7), date: "2026-12-06" })).status, 200);   // 4.5 h later, next local day
});

test("12-02: feedback is kept without contact, capped per network, readable only with the key", async () => {
  await hello(ID(8));
  assert.equal((await call("/feedback", { id: ID(8), kind: 2, text: "  이름 붙이고 싶어요  ", lang: "ko", local: "21:14" })).status, 200);
  assert.equal((await call("/feedback", { id: ID(8), kind: 0, text: "   " })).status, 400);
  for (let k = 0; k < 4; k++) await call("/feedback", { id: ID(8), kind: 0, text: "x" + k });
  assert.equal((await call("/feedback", { id: ID(8), kind: 0, text: "too many" })).status, 429);
  assert.equal((await call("/feedback?since=0", null, { method: "GET" })).status, 403);
  env.FEEDBACK_KEY = "k";
  const req = new Request("https://w.test/feedback?since=0", { headers: { authorization: "Bearer k" } });
  const got = await (await handle(req, env, db, { now, rand })).json(), rows = got.feedback;
  assert.ok(got.stats.visitors >= 1 && typeof got.stats.total === "number" && typeof got.stats.ornaments === "number");
  assert.equal(rows.length, 5); assert.deepEqual([rows[0].kind, rows[0].text, rows[0].country, rows[0].local], [2, "이름 붙이고 싶어요", "KR", "21:14"]);
});

test("12-02: /state carries the tree's daily record, the countries sitting now, and how many countries ever added 멍", async () => {
  await hello(ID(9)); await sitFor(ID(9), 120, { country: "JP" });
  const st = (await call("/state", null, { method: "GET" })).body;
  assert.deepEqual(st.history, [["2026-12-05", total()]]); assert.deepEqual(st.sitters, ["JP"]); assert.equal(st.nations, 1);
});

// ---------- /live (plan-live.md): the gate in front of the Village Durable Object ----------
async function live(id, { upgrade = "websocket", protos } = {}) {
  const h = { origin: SITE, "cf-connecting-ip": "1.2.3.4", upgrade, "sec-websocket-protocol": protos ?? `mung, id.${id}` };
  const req = new Request("https://w.test/live", { headers: h });
  Object.defineProperty(req, "cf", { value: { country: "JP" } });
  const res = await handle(req, env, db, { now, rand });
  return { status: res.status, body: await res.json().catch(() => null) };
}
function fakeVillage() {
  const seen = [];
  env.VILLAGE = { idFromName: n => n, get: () => ({ fetch: async (u, init) => { seen.push({ u, h: Object.fromEntries(new Headers(init?.headers)), body: init?.body }); return new Response("ok", { status: 200 }); } }) };
  return seen;
}

test("live: off without the binding or with LIVE=0, refuses non-upgrades, unknown and banned devices", async () => {
  await hello(ID(1));
  assert.equal((await live(ID(1))).status, 503);
  fakeVillage();
  assert.equal((await live(ID(1), { upgrade: "" })).status, 426);
  assert.equal((await live(ID(1), { protos: "mung" })).status, 400);
  assert.equal((await live(ID(9))).status, 409);   // no hello yet
  sqlite.prepare("UPDATE devices SET banned = 1 WHERE id = ?").run(ID(1));
  assert.equal((await live(ID(1))).status, 403);
  env.LIVE = "0";
  sqlite.prepare("UPDATE devices SET banned = 0 WHERE id = ?").run(ID(1));
  assert.equal((await live(ID(1))).status, 503);
});

test("live: forwards only Worker-computed fields, the who matches the chat tag", async () => {
  await hello(ID(1)); const seen = fakeVillage();
  assert.equal((await live(ID(1))).status, 200);
  const h = seen[0].h;
  assert.equal(h.upgrade, "websocket"); assert.equal(h["x-cc"], "JP"); assert.match(h["x-who"], /^[0-9a-f]{8}$/);
  assert.equal(h["sec-websocket-protocol"], undefined, "the secret id never reaches the room");
  now += 10;
  const said = await call("/say", { id: ID(1), text: "안녕" });
  assert.equal(said.status, 200);
  assert.equal(said.body.msg.who, h["x-who"]);
  const chat = JSON.parse(seen.find(s => s.u.endsWith("/chat")).body);
  assert.equal(chat.text, "안녕"); assert.equal(chat.who, h["x-who"]);
});
