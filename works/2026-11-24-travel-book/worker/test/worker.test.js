import { test, beforeEach } from "vitest";
import assert from "node:assert/strict";
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { handle, cron, runJob, MemoryCounts, D1Counts, reserveMills, realMills } from "../src/index.js";
import { isPaid, serviceJwt } from "../src/purchase.js";

const B64 = "/9j/" + "A".repeat(300);
let counts, env, calls, logs, waits, db;

// D1 over node:sqlite, built from schema.sql
function fakeD1() {
  db = new DatabaseSync(":memory:");
  db.exec(readFileSync(new URL("../schema.sql", import.meta.url), "utf8"));
  return { prepare(sql) { const st = db.prepare(sql); return { bind(...a) {
    return { first: async () => st.get(...a) ?? null, run: async () => { const r = st.run(...a); return { meta: { changes: Number(r.changes) } }; }, all: async () => ({ results: st.all(...a) }) }; } }; } };
}

// KV and Queue stand-ins
let kv, queued;
function fakeKV() { kv = new Map(); return { put: async (k, v) => kv.set(k, v), get: async (k, t) => (kv.has(k) ? (t === "json" ? JSON.parse(kv.get(k)) : kv.get(k)) : null), delete: async k => kv.delete(k) }; }
function fakeQ() { queued = []; return { send: async m => queued.push(m) }; }

// a fake OpenAI fetch: `reply` (Responses API body), an HTTP error `status`, or a network `fail`
function fakeFetch({ reply, status, fail } = {}) {
  return async (url, init) => {
    calls.push(JSON.parse(init.body));
    if (fail) throw fail;
    if (status) return new Response("{}", { status });
    return new Response(JSON.stringify(reply), { status: 200 });
  };
}
const ok = (obj, usage = { input_tokens: 20000, output_tokens: 4000 }, st = "completed") =>
  ({ id: "resp_1", status: st, usage, output: [{ type: "reasoning" }, { type: "message", content: [{ type: "output_text", text: JSON.stringify(obj) }] }] });

beforeEach(() => {
  counts = new MemoryCounts(); calls = []; logs = []; waits = [];
  env = { APP_TOKEN: "tok", OPENAI_KEY: "k", MONTH_CENTS: "1000", DAY_BOOKS: "20",
    fetchModel: fakeFetch({ reply: ok({ picks: [] }) }), sleep: async ms => waits.push(ms), DB: fakeD1(), LAYOUT_IN: fakeKV(), JOBQ: fakeQ() };
  console.log = (...a) => logs.push(a.join(" "));
});

async function call(body, { path = "/pick", token = "tok" } = {}) {
  const req = new Request("https://w" + path, { method: "POST", headers: { "x-app-token": token }, body: JSON.stringify(body) });
  const r = await handle(req, env, { waitUntil: p => waits.push(p) }, counts);
  const text = await r.text();
  await Promise.all(waits);
  return { status: r.status, body: JSON.parse(text.trim() || "null") };
}
const imgs = n => Array.from({ length: n }, (_, i) => ({ id: "p" + i, b64: B64 }));
const month = () => [...counts.m.entries()].find(([k]) => k.startsWith("m|"))?.[1] || 0;

test("wrong token is 401 and costs nothing", async () => {
  const r = await call({ images: imgs(3) }, { token: "nope" });
  assert.equal(r.status, 401);
  assert.equal(calls.length, 0);
});

test("131 images is 413", async () => {
  assert.equal((await call({ images: imgs(131) })).status, 413);
  assert.equal(calls.length, 0);
});

test("month ceiling reached: 503 off and the model is never called", async () => {
  env.MONTH_CENTS = "1";   // 10 mills, below one reservation
  const r = await call({ images: imgs(5) });
  assert.equal(r.status, 503);
  assert.deepEqual(r.body, { error: "off" });
  assert.equal(calls.length, 0);
  assert.equal(month(), 0);
});

test("/usage: capHit follows today's numbers, so raising the ceiling or a new day opens new books again", async () => {
  const usage = async () => { const r = await handle(new Request("https://w/usage"), env, {}, counts); return { status: r.status, body: await r.json() }; };
  const before = await usage();
  assert.equal(before.status, 200);
  assert.deepEqual(Object.keys(before.body).sort(), ["aiDown", "capCents", "capHit", "dayFull", "month", "offToday", "refundStuck", "reportsToday", "reportsYesterday", "spentCents"]);
  assert.equal(before.body.capHit, false);
  env.MONTH_CENTS = "1";
  await call({ images: imgs(5) });
  const after = await usage();
  assert.equal(after.body.capHit, true);
  assert.equal(after.body.offToday, 1);
  assert.equal(after.body.capCents, 1);
  env.MONTH_CENTS = "5000";
  assert.equal((await usage()).body.capHit, false);   // refused before, but there is room now
  const today = new Date(Date.now() + 9 * 3600e3).toISOString().slice(0, 10);
  await counts.settle(`m|${today.slice(0, 7)}`, 47_500);   // $47.50 of $50: not enough left for a whole book
  assert.equal((await usage()).body.capHit, true);
  await counts.settle(`m|${today.slice(0, 7)}`, -47_500);
  env.DAY_BOOKS = "2";
  await counts.settle(`dp|${today}`, 2);
  const full = (await usage()).body;
  assert.equal(full.dayFull, true);
  assert.equal(full.capHit, true);
});

test("/refund: one per book, counted per phone and month, feedback stored without the device; /refunds reads the count", async () => {
  const dev = "a1b2c3d4e5f60718";
  const r1 = await call({ device: dev, book: "bk1", chips: ["photos", "other"], text: "같은 사진이 많아요" }, { path: "/refund" });
  assert.deepEqual(r1.body, { refunds: 1, limit: 3 });
  assert.equal((await call({ device: dev, book: "bk1", chips: ["text"], text: "again" }, { path: "/refund" })).body.refunds, 1);   // same book twice: once
  assert.equal((await call({ device: dev, book: "bk2", chips: [], text: "" }, { path: "/refund" })).body.refunds, 2);
  assert.equal((await call({ device: "ffffffffffff0000", book: "bk3" }, { path: "/refund" })).body.refunds, 1);   // another phone has its own
  assert.deepEqual((await call({ device: dev }, { path: "/refunds" })).body, { refunds: 2, limit: 3 });
  const rows = db.prepare("SELECT book, chips, text FROM feedback ORDER BY id").all();
  assert.deepEqual(rows.map(r => r.book), ["bk1"]);   // the repeat and the empty one added no feedback
  assert.equal(rows[0].chips, "photos,other");
  assert.ok(!JSON.stringify(rows).includes(dev));
  for (const bad of [{ device: dev, book: "bk9", chips: ["nope"] }, { device: dev, book: "bk9", text: "x".repeat(301) }, { device: "zz", book: "bk9" }, { device: dev, book: "bad book!" }])
    assert.equal((await call(bad, { path: "/refund" })).status, 400);
});

test("day books cap refuses the 21st book", async () => {
  env.DAY_BOOKS = "1";
  assert.equal((await call({ images: imgs(2) })).status, 200);
  assert.equal((await call({ images: imgs(2) })).status, 503);
});

test("a good answer: JSON from the text block, the month records the real cost", async () => {
  env.fetchModel = fakeFetch({ reply: ok({ titles: ["제주"] }, { input_tokens: 20000, output_tokens: 4000 }) });
  const r = await call({ images: imgs(40), shots: [{ id: "p0", local: "2026-06-12T13:20", place: "협재" }] });
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { titles: ["제주"] });
  assert.equal(month(), realMills({ input_tokens: 20000, output_tokens: 4000 }));   // 40 + 40 = 80 mills
  assert.equal(calls[0].text.format.type, "json_schema");
  assert.equal(calls[0].input[1].content[1].detail, "low");
});

test("real cost above the reservation is still recorded past the ceiling", async () => {
  const reserve = reserveMills(2, 50, 32000);
  env.MONTH_CENTS = String(Math.ceil(reserve / 10));   // room for one reservation only
  env.fetchModel = fakeFetch({ reply: ok({}, { input_tokens: 10, output_tokens: 60000 }) });   // 900 mills > reserve
  await call({ images: imgs(2) });
  assert.equal(month(), realMills({ input_tokens: 10, output_tokens: 60000 }));
  assert.ok(month() > Number(env.MONTH_CENTS) * 10);
});

test("incomplete (output limit): 200 with {error:model} in the body, cost recorded", async () => {
  env.fetchModel = fakeFetch({ reply: ok({}, { input_tokens: 1000, output_tokens: 12000 }, "incomplete") });
  const r = await call({ images: imgs(2) });
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { error: "model" });
  assert.equal(month(), realMills({ input_tokens: 1000, output_tokens: 12000 }));
});

test("rejected by the model API (HTTP error): upstream error, the reservation is refunded", async () => {
  env.fetchModel = fakeFetch({ status: 429 });
  const r = await call({ images: imgs(2) });
  assert.deepEqual(r.body, { error: "upstream" });
  assert.equal(month(), 0);
});

test("network cut: billing unknown, the reservation stays", async () => {
  env.fetchModel = fakeFetch({ fail: new Error("socket") });
  await call({ images: imgs(2) });
  assert.equal(month(), reserveMills(2, JSON.stringify({}).length, 32000));
});

test("logs carry counts only, never captions or notes", async () => {
  env.fetchModel = fakeFetch({ reply: ok({ essay: "비밀 일기 내용" }) });
  await call({ images: imgs(2), notes: [{ day: "2026-06-12", text: "비밀 메모" }] });
  assert.ok(logs.every(l => !l.includes("비밀")));
});

test("D1 settle binds only finite numbers and records past the limit", async () => {
  const db = new DatabaseSync(":memory:");
  db.exec(readFileSync(new URL("../schema.sql", import.meta.url), "utf8"));
  const binds = [];
  const d1 = { prepare(sql) { const st = db.prepare(sql); return { bind(...a) { binds.push(...a);
    return { first: async () => st.get(...a), run: async () => st.run(...a) }; } }; } };
  const c = new D1Counts(d1);
  assert.equal(await c.add("m|x", 50, 60), 50);
  assert.equal(await c.add("m|x", 20, 60), 0);   // over the ceiling: refused
  await c.settle("m|x", 30);                       // the real cost: recorded anyway
  assert.equal(db.prepare("SELECT n FROM counts WHERE k='m|x'").get().n, 80);
  assert.ok(binds.every(v => typeof v !== "number" || Number.isFinite(v)));
});

test("/write: 49 images is 413, the shape picks the output budget", async () => {
  assert.equal((await call({ images: imgs(49), shape: "short" }, { path: "/write" })).status, 413);
  await call({ images: imgs(10), shape: "diary" }, { path: "/write" });
  await call({ images: imgs(10), shape: "short" }, { path: "/write" });
  assert.equal(calls[0].max_output_tokens, 16000);
  assert.equal(calls[1].max_output_tokens, 8000);
  assert.equal(calls[0].text.format.name, "write");
  assert.ok(calls[0].input[0].content.includes("두세 줄"));   // diary rules in the system prompt
});

test("/write has its own day cap, separate from books", async () => {
  env.WRITE_DAY = "1";
  assert.equal((await call({ images: imgs(2) }, { path: "/write" })).status, 200);
  assert.equal((await call({ images: imgs(2) }, { path: "/write" })).status, 503);
  assert.equal((await call({ images: imgs(2) })).status, 200);   // /pick still open
});

test("/pick passes must-include ids to the model, never more than 10", async () => {
  await call({ images: imgs(3), mustInclude: Array.from({ length: 12 }, (_, i) => "p" + i) });
  const texts = calls[0].input[1].content.filter(c => c.type === "input_text").map(c => c.text).join("\n");
  const line = texts.split("\n").find(l => l.startsWith("꼭 넣을 사진"));
  assert.equal(line.split(",").length, 10);
});

test("unknown route is 404", async () => {
  assert.equal((await call({ images: imgs(1) }, { path: "/book" })).status, 404);
});

// /layout: whole-book page plan over the theme's designer layouts
const CATALOG = [
  { id: "a/cover", kind: "cover", slots: ["P"], texts: { title: 12, period: 20 }, when: "표지" },
  { id: "a/pair", kind: "photo", slots: ["L", "V"], texts: { cap: 24 }, when: "짝 두 장" },
];
const layoutBody = extra => ({ job: "jAAAABBBBCCCCDDDDEEEEFF1", images: imgs(2), theme: "a", catalog: CATALOG, rules: { pages: [16, 26], min_distinct: 5 },
  shots: [{ id: "p0", local: "2026-06-12T13:20", place: "협재", w: 3000, h: 4000 },
    { id: "p1", local: "2026-06-12T14:00", place: "우도", video: true, durMs: 8400, w: 1920, h: 1080 }],
  opts: { who: "연인", about: "느긋하게 걷기" }, notes: [{ day: "2026-06-12", text: "바람이 셌다" }], ...extra });
const allText = c => [c.input[0].content, ...c.input[1].content.filter(x => x.type === "input_text").map(x => x.text)].join("\n");

test("/layout prompt: theme guide, catalog line, concept line, labelled images, layout schema", async () => {
  const r = await call(layoutBody(), { path: "/layout" });
  assert.equal(r.status, 200);
  await runJob(env, counts, "jAAAABBBBCCCCDDDDEEEEFF1");   // the queue consumer makes the call
  const c = calls[0], t = allText(c);
  assert.ok(t.includes("여백의 책"));                                    // a.md
  assert.ok(t.includes("글에서 '메모'"));                                 // _common.md
  assert.ok(t.includes("- a/pair [photo] 칸 L V · 글 cap≤24자 — 짝 두 장"));
  assert.ok(t.includes("V=영상(움직이는 장면)"));
  assert.ok(t.includes("쪽 수 16~26") && t.includes("본문 틀 최소 5가지"));
  assert.ok(t.includes("여행한 사람이 적은 여행 성격: 누구랑=연인, 느긋하게 걷기"));
  assert.ok(t.includes("[p0] 2026-06-12T13:20 협재 P 0.75"));
  assert.ok(t.includes("[p1] 2026-06-12T14:00 우도 L 1.78 영상 8.4초"));
  assert.ok(!t.includes("지난 답의 문제"));
  assert.equal(c.text.format.name, "layout");
  assert.deepEqual(c.text.format.schema.required, ["title", "plan", "pages"]);
  assert.equal(c.max_output_tokens, 40000);
});

test("/layout: app r46+ (rules.choose) sends candidates: the editor picks how many, the app's wide range, must photos listed", async () => {
  const n = 50;
  const shots = Array.from({ length: n }, (_, i) => ({ id: `p${i}`, local: "2026-06-12T13:20", place: "협재", w: 3000, h: 4000 }));
  await call(layoutBody({ images: imgs(n), shots, rules: { pages: [13, 30], min_distinct: 5, choose: true }, mustInclude: ["p3"] }), { path: "/layout" });
  await runJob(env, counts, "jAAAABBBBCCCCDDDDEEEEFF1");
  const t = allText(calls[0]);
  assert.ok(t.includes("쪽 수 13~30"));                 // no 0.4n..0.75n stretch: the app's range as sent
  assert.ok(t.includes("받은 사진과 영상은 후보다") && !t.includes("모두 정확히 한 번씩"));
  assert.ok(t.includes("꼭 넣을 사진: p3"));
  assert.ok(t.includes("많아도 6장"));                   // _common.md: airy pages
});

test("/layout: an older app (no choose) still places every photo, 0.4n..0.75n pages past 40", async () => {
  const n = 50;
  const shots = Array.from({ length: n }, (_, i) => ({ id: `p${i}`, local: "2026-06-12T13:20", place: "협재", w: 3000, h: 4000 }));
  await call(layoutBody({ images: imgs(n), shots }), { path: "/layout" });
  await runJob(env, counts, "jAAAABBBBCCCCDDDDEEEEFF1");
  const t = allText(calls[0]);
  assert.ok(t.includes("쪽 수 20~38") && t.includes("받은 사진과 영상을 모두 정확히 한 번씩 쓴다"));
});

test("/layout: concept defaults to 없음, retry block carries fix list and the previous answer", async () => {
  await call(layoutBody({ opts: {}, fix: ["2쪽: 없는 틀 x"], prev: { title: "제주", pages: [] } }), { path: "/layout" });
  await runJob(env, counts, "jAAAABBBBCCCCDDDDEEEEFF1");
  const t = allText(calls[0]);
  assert.ok(t.includes("누구랑=없음, 없음"));
  assert.ok(t.includes("## 지난 답의 문제 (모두 고쳐서 책 전체를 다시 답해라)\n- 2쪽: 없는 틀 x\n\n지난 답:\n{\"title\":\"제주\",\"pages\":[]}"));
});

test("/layout: unknown theme 400, 73 images 413, bad token 401, none call the model", async () => {
  assert.equal((await call(layoutBody({ theme: "zz" }), { path: "/layout" })).status, 400);
  assert.equal((await call(layoutBody({ theme: "toString" }), { path: "/layout" })).status, 400);
  assert.equal((await call(layoutBody({ images: imgs(73) }), { path: "/layout" })).status, 413);
  assert.equal((await call(layoutBody(), { path: "/layout", token: "nope" })).status, 401);
  assert.equal(calls.length, 0);
});

test("/layout shares the /write day counter", async () => {
  env.WRITE_DAY = "1";
  assert.equal((await call(layoutBody(), { path: "/layout" })).status, 200);
  assert.equal((await call({ images: imgs(2) }, { path: "/write" })).status, 503);
});

// /layout queued jobs + /result polling
const PLAN = { title: "제주", plan: "p", pages: [] };
const USAGE = { input_tokens: 30000, output_tokens: 9000 };
const result = (job = "jAAAABBBBCCCCDDDDEEEEFF1", token) => call({ job }, { path: "/result", token });
const work = () => runJob(env, counts, "jAAAABBBBCCCCDDDDEEEEFF1");

test("/layout: queued at once (KV + queue, no model call yet); the same job never queues twice", async () => {
  const r = await call(layoutBody(), { path: "/layout" });
  assert.deepEqual(r.body, { job: "jAAAABBBBCCCCDDDDEEEEFF1", status: "pending" });
  assert.equal(calls.length, 0);
  assert.deepEqual(queued, [{ job: "jAAAABBBBCCCCDDDDEEEEFF1" }]);
  assert.ok(kv.has("jAAAABBBBCCCCDDDDEEEEFF1"));
  assert.ok(month() > 0);   // reserved
  assert.deepEqual((await call(layoutBody(), { path: "/layout" })).body, { job: "jAAAABBBBCCCCDDDDEEEEFF1", status: "pending" });
  assert.equal(queued.length, 1);
  assert.equal(db.prepare("SELECT count(*) c FROM jobs").get().c, 1);
});

test("consumer: one normal model call, plan stored, money settled once, request deleted", async () => {
  env.fetchModel = fakeFetch({ reply: ok(PLAN, USAGE) });
  await call(layoutBody(), { path: "/layout" });
  assert.deepEqual((await result()).body, { status: "pending" });
  await work();
  assert.equal(calls.length, 1);
  assert.equal(calls[0].background, undefined);
  assert.deepEqual((await result()).body, PLAN);
  assert.equal(month(), realMills(USAGE));
  assert.equal(kv.has("jAAAABBBBCCCCDDDDEEEEFF1"), false);
  await work();   // a redelivered message does nothing
  assert.equal(calls.length, 1);
  assert.deepEqual((await call(layoutBody(), { path: "/layout" })).body, PLAN);
});

test("consumer: model error -> {error}; upstream HTTP error refunds; unknown job -> none", async () => {
  env.fetchModel = fakeFetch({ reply: ok({}, { input_tokens: 1000, output_tokens: 0 }, "incomplete") });
  await call(layoutBody(), { path: "/layout" });
  await work();
  assert.deepEqual((await result()).body, { error: "model", reason: "incomplete" });
  assert.equal(month(), 2 * realMills({ input_tokens: 1000, output_tokens: 0 }));
  assert.deepEqual((await result("jZZZZYYYYXXXXWWWWVVVVUU1")).body, { error: "none" });
  assert.equal((await result("bad")).status, 400);
});

test("/result skips the IP limiter; a bad token is 401", async () => {
  let limited = 0;
  env.LIMIT = { limit: async () => { limited++; return { success: false }; } };
  assert.deepEqual((await result()).body, { error: "none" });
  assert.equal(limited, 0);
  assert.equal((await result("jAAAABBBBCCCCDDDDEEEEFF1", "nope")).status, 401);
});

test("cron: times out a job stuck 30 min (reservation kept), deletes day-old rows", async () => {
  const now = Date.now();
  const ins = db.prepare("INSERT INTO jobs (job, resp, month, reserved, status, body, created) VALUES (?, ?, ?, ?, ?, ?, ?)");
  ins.run("jOOOOLLLLDDDDQQQQUUUUEE1", null, "m|x", 50, "queued", null, now - 31 * 60_000);
  ins.run("jDDDDAAAAYYYYOOOOLLLLDD1", null, "m|x", 50, "done", "{}", now - 25 * 3600_000);
  await cron(env, counts, now);
  assert.deepEqual((await result("jOOOOLLLLDDDDQQQQUUUUEE1")).body, { error: "timeout", reason: "job_expired" });
  assert.deepEqual((await result("jDDDDAAAAYYYYOOOOLLLLDD1")).body, { error: "none" });
});

test("a request without a job still gets the old streamed answer", async () => {
  env.fetchModel = fakeFetch({ reply: ok(PLAN, USAGE) });
  const b = layoutBody(); delete b.job;
  assert.deepEqual((await call(b, { path: "/layout" })).body, PLAN);
});

test("/made: counts each book once per phone, survives the app forgetting its books, and keeps phones apart", async () => {
  const made = (device, books) => handle(new Request("https://w/made", { method: "POST", headers: { "x-app-token": "tok" },
    body: JSON.stringify({ device, books }) }), env, {}, counts).then(r => r.json());
  assert.deepEqual(await made("a1b2c3d4e5f60718", ["b1"]), { made: 1 });
  assert.deepEqual(await made("a1b2c3d4e5f60718", ["b1", "b2"]), { made: 2 });
  assert.deepEqual(await made("a1b2c3d4e5f60718", []), { made: 2 }, "reinstalled: the phone sends no books, the count stays");
  assert.deepEqual(await made("ffff0000ffff0000", ["b1"]), { made: 1 });
  assert.equal(db.prepare("SELECT COUNT(*) AS n FROM made WHERE dev LIKE '%a1b2%'").get().n, 0, "the raw id is never stored");
  for (const bad of [{ device: "../x", books: [] }, { device: "a1b2c3d4", books: ["a b"] }, { device: "a1b2c3d4" }]) {
    const r = await handle(new Request("https://w/made", { method: "POST", headers: { "x-app-token": "tok" }, body: JSON.stringify(bad) }), env, {}, counts);
    assert.equal(r.status, 400);
  }
});

test("/scout: the small model at low effort, numbered previews, its own limiter, mini prices", async () => {
  let main = 0, scout = 0;
  env.LIMIT = { limit: async () => { main++; return { success: false }; } };
  env.SCOUT_LIMIT = { limit: async () => { scout++; return { success: true }; } };
  const usage = { input_tokens: 6000, output_tokens: 3000 };
  env.fetchModel = fakeFetch({ reply: ok({ tags: [{ n: 0, k: "음식", p: 0, s: 4, e: false }] }, usage) });
  const r = await call({ images: imgs(3), shots: [{ id: "i0", local: "2026-06-12T12:00", place: "제주", scene: 2 }] }, { path: "/scout" });
  assert.deepEqual(r.body.tags[0].k, "음식");
  assert.equal(main, 0);
  assert.equal(scout, 1);
  assert.equal(calls[0].model, "gpt-5.4-mini");
  assert.equal(calls[0].reasoning.effort, "low");
  const text = calls[0].input[1].content.filter(c => c.type === "input_text").map(c => c.text);
  assert.ok(text[0].startsWith("[0]"));
  assert.equal(month(), realMills(usage, true));
  assert.ok(realMills(usage, true) < realMills(usage));
  assert.equal((await call({ images: imgs(101) }, { path: "/scout" })).status, 413);
});

test("/pick: main-scene marks and the 'about N, at most M' line reach the model", async () => {
  env.fetchModel = fakeFetch({ reply: ok({ picks: [] }) });
  await call({ images: imgs(2), shots: [{ id: "p0", local: "2026-05-03T10:00", place: "바다", hl: 2 }], target: 30,
    highlights: { lines: [{ top: "물속 거북이", n: 9 }], n: 8, m: 10 } });
  const text = calls[0].input[1].content.filter(c => c.type === "input_text").map(c => c.text).join("\n");
  assert.ok(text.includes("주인공 장면"));
  assert.ok(text.includes('"물속 거북이" 9장'));
  assert.ok(text.includes("약 8장, 많아도 10장"));
});

// ---- /map (다닌 길): box checks and the coast -> land polygons
import { cleanBox, landOf, joinChains, clipLine, shapeMap } from "../src/map.js";

test("map: a box is rounded outward and bounded", () => {
  assert.deepEqual(cleanBox([-8.694, 115.431, -8.661, 115.468]), [-8.7, 115.43, -8.66, 115.47]);
  assert.equal(cleanBox([0, 0, 20, 20]), null);          // wider than 12°
  assert.equal(cleanBox([1, 2, 3]), null);
  assert.equal(cleanBox([0, 0, "1", 1]), null);
  assert.equal(cleanBox([0, 0, 1, 1], true), null);       // a street-level close-up is small only
});

test("map: ways that continue each other join in any order", () => {
  const a = [[0, 0], [0, 1]], b = [[0, 1], [0, 2]], c = [[0, 2], [0, 3]];
  const out = joinChains([b, c, a]);
  assert.equal(out.length, 1);
  assert.deepEqual(out[0], [[0, 0], [0, 1], [0, 2], [0, 3]]);
});

test("map: a coast crossing the box closes along the edge on the land side", () => {
  const box = [0, 0, 10, 10];
  // a coast running south to north along x=5: land on the left (west half)
  const { land, sea } = landOf([[[-1, 5], [11, 5]]], box);
  assert.equal(sea, true);
  assert.equal(land.length, 1);
  const lngs = land[0].map(p => p[1]);
  assert.ok(Math.max(...lngs) <= 5 + 1e-9 && Math.min(...lngs) === 0); // the west half, edge corners included
});

test("map: a closed island crossing the edge is still one ring (clipped from outside)", () => {
  const box = [0, 0, 10, 10];
  const ring = [[5, 8], [5, 12], [7, 12], [7, 8], [5, 8]].map(([la, lo]) => [la, lo]); // starts inside the box
  // counter-clockwise (land on the left) in lat/lng: reorder to (lat,lng) going CCW
  const ccw = [[5, 8], [5, 12], [7, 12], [7, 8], [5, 8]];
  const { land } = landOf([ccw], box);
  assert.equal(land.length, 1);
  assert.ok(land[0].every(p => p[1] <= 10 + 1e-9));
});

test("map: no coast means an inland box (land everywhere)", () => {
  const m = shapeMap({ elements: [] }, [0, 0, 1, 1], false);
  assert.equal(m.sea, false);
  assert.deepEqual(m.land, []);
});

test("map: lines are cut at the box", () => {
  const runs = clipLine([[5, -5], [5, 5], [5, 15]], [0, 0, 10, 10]);
  assert.deepEqual(runs, [[[5, 0], [5, 5], [5, 10]]]);
});

test("names: Korean names in the same order; a wrong count from the model is an error, bad input 400", async () => {
  env.fetchModel = fakeFetch({ reply: ok({ ko: ["렘봉안", "길리 트라왕안"] }) });
  const r = await call({ names: ["Nusa Lembongan", "Gili Trawangan"] }, { path: "/names" });
  assert.deepEqual(r.body, { ko: ["렘봉안", "길리 트라왕안"] });
  assert.ok(month() > 0);
  env.fetchModel = fakeFetch({ reply: ok({ ko: ["렘봉안"] }) });
  assert.deepEqual((await call({ names: ["a", "b"] }, { path: "/names" })).body, { error: "model" });
  assert.equal((await call({ names: Array(13).fill("x") }, { path: "/names" })).status, 400);
  assert.equal((await call({ names: [] }, { path: "/names" })).status, 400);
});

test("redelivered running job is acknowledged without another upstream call", async () => {
  let release;
  env.fetchModel = async (url, init) => {
    calls.push(JSON.parse(init.body));
    await new Promise(resolve => { release = resolve; });
    return new Response(JSON.stringify(ok(PLAN)), { status: 200 });
  };
  await call(layoutBody(), { path: "/layout" });
  const first = work();
  while (!release) await new Promise(resolve => setImmediate(resolve));
  assert.equal((await result()).body.status, "pending");
  await work();
  assert.equal(calls.length, 1);
  release();
  await first;
  assert.deepEqual((await result()).body, PLAN);
});

test("running jobs older than 30 minutes expire", async () => {
  const job = "jRUNNLLLLDDDDQQQQUUUUEE1";
  db.prepare("INSERT INTO jobs (job, month, reserved, status, created) VALUES (?, ?, ?, ?, ?)")
    .run(job, "m|x", 50, "running", Date.now() - 31 * 60_000);
  await cron(env, counts);
  assert.deepEqual((await result(job)).body, { error: "timeout", reason: "job_expired" });
  await runJob(env, counts, job);
  assert.equal(calls.length, 0);
});

test("a completed response containing JSON null fails cleanly", async () => {
  env.fetchModel = fakeFetch({ reply: { status: "completed", usage: { input_tokens: 10, output_tokens: 10 },
    output: [{ type: "message", content: [{ type: "output_text", text: "null" }] }] } });
  await call(layoutBody(), { path: "/layout" });
  await work();
  assert.deepEqual((await result()).body, { error: "model", reason: "invalid_json" });
});

test("/pick queues once and returns its result through /result", async () => {
  const body = { job: "jAAAABBBBCCCCDDDDEEEEFF1", images: imgs(2) };
  env.fetchModel = fakeFetch({ reply: ok({ picks: [{ id: "p0" }] }) });
  assert.deepEqual((await call(body)).body, { job: body.job, status: "pending" });
  assert.deepEqual((await call(body)).body, { job: body.job, status: "pending" });
  assert.equal(queued.length, 1);
  assert.equal(calls.length, 0);
  await work();
  assert.deepEqual((await result()).body, { picks: [{ id: "p0" }] });
  assert.equal(calls.length, 1);
});

test("queued pick expands output budget once, logs both attempts and stores final result", async () => {
  let attempt = 0;
  env.fetchModel = async (url, init) => {
    calls.push(JSON.parse(init.body));
    attempt++;
    return new Response(JSON.stringify(attempt === 1
      ? { status: "incomplete", incomplete_details: { reason: "max_output_tokens" }, usage: { input_tokens: 100, output_tokens: 32000 }, output: [] }
      : ok({ picks: [{ id: "p0" }] })), { status: 200 });
  };
  await call({ job: "jAAAABBBBCCCCDDDDEEEEFF1", images: imgs(2) });
  await work();
  assert.equal(calls.length, 2);
  assert.equal(calls[1].max_output_tokens, 48000);
  assert.deepEqual((await result()).body, { picks: [{ id: "p0" }] });
  assert.equal(logs.length, 2);
  assert.equal(month(), realMills({ input_tokens: 100, output_tokens: 32000 }) + realMills({ input_tokens: 20000, output_tokens: 4000 }));
  assert.equal(JSON.parse(logs[0]).reason, "max_output_tokens");
  assert.equal(JSON.parse(logs[1]).attempt, 2);
});

test("queued layout retries HTTP failure three times within budget", async () => {
  env.fetchModel = fakeFetch({ status: 429 });
  await call(layoutBody(), { path: "/layout" });
  await work();
  assert.equal(calls.length, 3);
  assert.deepEqual(waits.filter(x => typeof x === "number"), [2000, 6000]);
  assert.deepEqual((await result()).body, { error: "upstream", reason: "http_429" });
  const line = JSON.parse(logs.at(-1));
  assert.equal(line.route, "/layout");
  assert.equal(line.httpStatus, 429);
  assert.equal(line.imageCount, 2);
  assert.equal(line.reason, "http_429");
  assert.ok(line.requestBytes > 0 && line.elapsedMs >= 0);
  assert.equal(month(), 0);
});

test("queued layout recovers from two upstream 5xx responses on the third attempt", async () => {
  let attempt = 0;
  env.fetchModel = async (url, init) => {
    calls.push(JSON.parse(init.body));
    return ++attempt < 3 ? new Response("{}", { status: 502 }) : new Response(JSON.stringify(ok(PLAN, USAGE)), { status: 200 });
  };
  await call(layoutBody(), { path: "/layout" });
  await work();
  assert.equal(calls.length, 3);
  assert.deepEqual((await result()).body, PLAN);
  assert.deepEqual(waits.filter(x => typeof x === "number"), [2000, 6000]);
});

test("queued upstream 4xx stores bounded type and code without retry", async () => {
  env.fetchModel = async (url, init) => {
    calls.push(JSON.parse(init.body));
    return new Response(JSON.stringify({ error: { type: "invalid_request_error", code: "bad_format", message: "private input" } }), { status: 400 });
  };
  await call(layoutBody(), { path: "/layout" });
  await work();
  assert.equal(calls.length, 1);
  assert.deepEqual((await result()).body, { error: "upstream", reason: "http_400:invalid_request_error:bad_format" });
  assert.ok(!logs.some(line => line.includes("private input")));
});

// ---- 선물 코드 (gift.js): R2 multipart over an in-memory map
function fakeR2() {
  const objs = new Map(), ups = new Map();
  let seq = 0;
  return {
    objs,
    createMultipartUpload: async k => { const uploadId = `up${++seq}`; ups.set(uploadId, { k, parts: new Map() }); return { key: k, uploadId }; },
    resumeMultipartUpload: (k, uploadId) => ({
      uploadPart: async (n, data) => {
        const u = ups.get(uploadId); if (!u || u.k !== k) throw new Error("no upload");
        u.parts.set(n, new Uint8Array(data)); return { partNumber: n, etag: `e${n}` };
      },
      complete: async parts => {
        const u = ups.get(uploadId); if (!u) throw new Error("no upload");
        const bufs = parts.map(p => { const b = u.parts.get(p.partNumber); if (!b || p.etag !== `e${p.partNumber}`) throw new Error("part"); return b; });
        const all = new Uint8Array(bufs.reduce((s, b) => s + b.length, 0));
        let o = 0; for (const b of bufs) { all.set(b, o); o += b.length; }
        objs.set(k, all); ups.delete(uploadId); return { key: k, size: all.length };
      },
      abort: async () => { ups.delete(uploadId); },
    }),
    get: async k => (objs.has(k) ? { body: new Response(objs.get(k)).body, size: objs.get(k).length } : null),
    delete: async k => { for (const x of [k].flat()) objs.delete(x); },
  };
}
async function gift(path, { body, method = "POST", token = "tok", raw = false } = {}) {
  const init = { method, headers: { "x-app-token": token } };
  if (body !== undefined) init.body = body instanceof Uint8Array ? body : JSON.stringify(body);
  const r = await handle(new Request("https://w/gift/" + path, init), env, {}, counts);
  return { status: r.status, headers: r.headers, body: raw ? new Uint8Array(await r.arrayBuffer()) : await r.json() };
}
async function upload(bytes, title = "제주 3박", giver = "민지") {
  const s = await gift("start", { body: { size: bytes.length, title, giver } });
  assert.equal(s.status, 200);
  const p = await gift(`part?id=${s.body.id}&upload=${s.body.upload}&n=1`, { method: "PUT", body: bytes });
  assert.equal(p.status, 200);
  return { ...s.body, etag: p.body.etag };
}
const bytesOf = n => Uint8Array.from({ length: n }, (_, i) => (i * 7) & 255);

test("gift: start -> part -> finish -> find -> file round trip", async () => {
  env.GIFTS = fakeR2();
  const data = bytesOf(5000);
  const u = await upload(data);
  assert.match(u.id, /^[0-9a-f]{32}$/);
  const f = await gift("finish", { body: { id: u.id, upload: u.upload, parts: [{ n: 1, etag: u.etag }] } });
  assert.equal(f.status, 200);
  assert.match(f.body.code, /^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$/);
  assert.ok(Date.parse(f.body.expires) - Date.now() > 6.9 * 86400_000);
  const found = await gift("find", { body: { code: f.body.code } });
  assert.deepEqual(found.body, { title: "제주 3박", giver: "민지", size: 5000, expires: f.body.expires });
  const file = await gift(`file?code=${f.body.code}`, { method: "GET", raw: true });
  assert.equal(file.status, 200);
  assert.equal(file.headers.get("content-length"), "5000");
  assert.equal(file.headers.get("content-type"), "application/octet-stream");
  assert.deepEqual(file.body, data);
});

test("gift: code is found in any case, with a dash or spaces", async () => {
  env.GIFTS = fakeR2();
  const u = await upload(bytesOf(10));
  const { code } = (await gift("finish", { body: { id: u.id, upload: u.upload, parts: [{ n: 1, etag: u.etag }] } })).body;
  for (const typed of [code.toLowerCase(), `${code.slice(0, 3)}-${code.slice(3)}`, ` ${code.slice(0, 3)} - ${code.slice(3).toLowerCase()} `]) {
    assert.equal((await gift("find", { body: { code: typed } })).status, 200, typed);
  }
});

test("gift: bad token 401, wrong code 404, wrong method 404", async () => {
  env.GIFTS = fakeR2();
  assert.equal((await gift("start", { body: { size: 10, title: "t", giver: "" }, token: "nope" })).status, 401);
  assert.equal((await gift("file?code=AAAAAA", { method: "GET", token: "nope" })).status, 401);
  assert.deepEqual(await gift("find", { body: { code: "ZZZZZZ" } }).then(r => [r.status, r.body]), [404, { error: "code" }]);
  assert.equal((await gift("find", { body: { code: "O0I1AA" } })).status, 404);   // letters outside the set
  assert.equal((await gift("file?code=ZZZZZZ", { method: "GET" })).status, 404);
  assert.equal((await gift("start", { method: "GET" })).status, 404);
});

test("gift: expired is 410 for find and file", async () => {
  env.GIFTS = fakeR2();
  const u = await upload(bytesOf(10));
  const { code } = (await gift("finish", { body: { id: u.id, upload: u.upload, parts: [{ n: 1, etag: u.etag }] } })).body;
  db.prepare("UPDATE gifts SET expires = ?1").run(Date.now() - 1);
  assert.deepEqual(await gift("find", { body: { code } }).then(r => [r.status, r.body]), [410, { error: "expired" }]);
  assert.equal((await gift(`file?code=${code}`, { method: "GET" })).status, 410);
});

test("gift: size cap at start, part cap, wrong size at finish, bad inputs", async () => {
  env.GIFTS = fakeR2();
  assert.equal((await gift("start", { body: { size: 600 * 1024 * 1024 + 1, title: "t", giver: "" } })).status, 413);
  assert.equal((await gift("start", { body: { size: 10, title: "x".repeat(41), giver: "" } })).status, 400);
  assert.equal((await gift("start", { body: { size: 10, title: "t", giver: "x".repeat(21) } })).status, 400);
  assert.equal((await gift("start", { body: { size: 0, title: "t", giver: "" } })).status, 400);
  const s = (await gift("start", { body: { size: 10, title: "t", giver: "" } })).body;
  assert.equal((await gift(`part?id=${s.id}&upload=${s.upload}&n=0`, { method: "PUT", body: bytesOf(10) })).status, 400);
  assert.equal((await gift(`part?id=${s.id}&upload=${s.upload}&n=10001`, { method: "PUT", body: bytesOf(10) })).status, 400);
  assert.equal((await gift(`part?id=XYZ&upload=${s.upload}&n=1`, { method: "PUT", body: bytesOf(10) })).status, 400);
  assert.equal((await gift(`part?id=${s.id}&upload=other&n=1`, { method: "PUT", body: bytesOf(10) })).status, 404);
  assert.equal((await gift(`part?id=${s.id}&upload=${s.upload}&n=1`, { method: "PUT", body: new Uint8Array(16 * 1024 * 1024 + 1) })).status, 413);
  // 12 bytes uploaded where 10 were promised: refused and nothing is kept
  const p = (await gift(`part?id=${s.id}&upload=${s.upload}&n=1`, { method: "PUT", body: bytesOf(12) })).body;
  const f = await gift("finish", { body: { id: s.id, upload: s.upload, parts: [{ n: 1, etag: p.etag }] } });
  assert.deepEqual([f.status, f.body], [400, { error: "size" }]);
  assert.equal(env.GIFTS.objs.size, 0);
  assert.equal(db.prepare("SELECT COUNT(*) AS n FROM gifts").get().n, 0);
});

test("gift: abort drops the upload and the row", async () => {
  env.GIFTS = fakeR2();
  const u = await upload(bytesOf(10));
  assert.deepEqual((await gift("abort", { body: { id: u.id, upload: u.upload } })).body, { ok: true });
  assert.equal((await gift("finish", { body: { id: u.id, upload: u.upload, parts: [{ n: 1, etag: u.etag }] } })).status, 404);
});

test("cron: deletes expired gift objects (row kept as gone, 410), drops rows 60 days past expiry and stale uploads", async () => {
  env.GIFTS = fakeR2();
  const u = await upload(bytesOf(10));
  const { code } = (await gift("finish", { body: { id: u.id, upload: u.upload, parts: [{ n: 1, etag: u.etag }] } })).body;
  const v = await upload(bytesOf(10));   // never finished
  const now = Date.now() + 8 * 86400_000;
  await cron(env, counts, now);
  assert.equal(env.GIFTS.objs.size, 0);
  assert.equal(db.prepare("SELECT status FROM gifts WHERE id = ?1").get(u.id).status, "gone");
  assert.equal(db.prepare("SELECT COUNT(*) AS n FROM gifts WHERE id = ?1").get(v.id).n, 0);
  assert.equal((await gift("find", { body: { code } })).status, 410);
  await cron(env, counts, now + 61 * 86400_000);
  assert.equal(db.prepare("SELECT COUNT(*) AS n FROM gifts").get().n, 0);
});

async function googleKey() {
  const pair = await crypto.subtle.generateKey({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"]);
  const bytes = new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey));
  const pem = Buffer.from(bytes).toString("base64").match(/.{1,64}/g).join("\n");
  return { pair, sa: { client_email: "test@example.com", private_key: `-----BEGIN PRIVATE KEY-----\n${pem}\n-----END PRIVATE KEY-----` } };
}

test("purchase JWT is valid RS256 with the Android Publisher scope", async () => {
  const { pair, sa } = await googleKey();
  const jwt = await serviceJwt(sa, 1000);
  const [head, body, signature] = jwt.split(".");
  const decode = s => JSON.parse(Buffer.from(s, "base64url").toString());
  assert.deepEqual(decode(head), { alg: "RS256", typ: "JWT" });
  assert.equal(decode(body).scope, "https://www.googleapis.com/auth/androidpublisher");
  assert.equal(decode(body).exp, 4600);
  assert.equal(await crypto.subtle.verify("RSASSA-PKCS1-v1_5", pair.publicKey, Buffer.from(signature, "base64url"), new TextEncoder().encode(`${head}.${body}`)), true);
});

test("purchase verification, credit transfer, replay, ownership and refunds", async () => {
  const { sa } = await googleKey();
  env.GOOGLE_SA_JSON = JSON.stringify(sa);
  env.PACKAGE = "kr.dot.tripbook";
  let state = 0, down = false, refundCalls = 0;
  env.fetchGoogle = async (url, init) => {
    if (down) throw new Error("network");
    if (url === "https://oauth2.googleapis.com/token") return Response.json({ access_token: "access", expires_in: 3600 });
    assert.equal(init.headers.authorization, "Bearer access");
    if (url.includes(":refund")) { refundCalls++; assert.ok(url.endsWith("?revoke=false")); return new Response(null, { status: 204 }); }
    assert.ok(url.includes("/applications/kr.dot.tripbook/purchases/products/book_1/tokens/"));
    return Response.json({ purchaseState: state, orderId: "order-1" });
  };
  const d1 = "a1b2c3d4e5f60718", d2 = "ffffffffffff0000";
  const purchase = (device, book, token = "play.token") => call({ device, book, token, product: "book_1" }, { path: "/purchase" });
  const refund = (device, book, token = "play.token") => call({ device, book, token, reason: "auto" }, { path: "/purchase/refund" });
  assert.deepEqual(await call({ device: d1, book: "bookA", token: "wrong.product", product: "other" }, { path: "/purchase" }).then(r => [r.status, r.body]), [402, { error: "unpaid" }]);
  assert.deepEqual(await purchase(d1, "credit").then(r => [r.status, r.body]), [200, { ok: true, order: "order-1" }]);
  assert.equal((await purchase(d1, "credit")).status, 200);
  assert.equal((await purchase(d2, "bookA")).status, 409);
  assert.equal((await purchase(d1, "bookA")).status, 200);
  assert.equal((await purchase(d1, "bookB")).status, 409);
  assert.equal(db.prepare("SELECT book FROM purchases WHERE token = 'play.token'").get().book, "bookA");
  assert.equal((await refund(d2, "bookA")).status, 409);
  assert.equal((await refund(d1, "bookB")).status, 409);
  assert.equal((await refund(d1, "bookA")).status, 200);
  assert.equal((await refund(d1, "bookA")).status, 200);
  assert.equal(refundCalls, 1);
  assert.equal(db.prepare("SELECT state FROM purchases WHERE token = 'play.token'").get().state, "refunded");
  assert.equal((await purchase(d1, "bookA")).status, 409);
  state = 1;
  assert.deepEqual(await purchase(d1, "bookC", "unpaid.token").then(r => [r.status, r.body]), [402, { error: "unpaid" }]);
  state = 0; down = true;
  assert.deepEqual(await purchase(d1, "bookC", "down.token").then(r => [r.status, r.body]), [503, { error: "verify" }]);
});

// one fake Google for the purchase tests below: tokens verify as purchased unless listed in `unpaid`
function fakeGoogle({ ackState = 1 } = {}) {
  const g = { refunds: 0, acks: [] };
  env.fetchGoogle = async (url, init) => {
    if (url === "https://oauth2.googleapis.com/token") return Response.json({ access_token: "access", expires_in: 3600 });
    if (url.includes(":refund")) { g.refunds++; return new Response(null, { status: 204 }); }
    if (url.endsWith(":acknowledge")) { g.acks.push(url); return new Response("{}", { status: 400 }); }   // "already acknowledged"
    return Response.json({ purchaseState: 0, orderId: "o-" + url.split("/").pop(), acknowledgementState: ackState });
  };
  return g;
}
const buy = (device, book, token) => call({ device, book, token, product: "book_1" }, { path: "/purchase" });
const giveBack = (device, book, token, reason) => call({ device, book, token, reason }, { path: "/purchase/refund" });

test("purchase refunds: user refunds follow the refunds table (REFUND_MONTH), automatic ones a cap of 3, reason is required", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook"; env.REFUND_MONTH = "2"; env.AUTO_MONTH = "3";
  const g = fakeGoogle(), d = "a1b2c3d4e5f60718";
  for (const t of ["u1", "u2", "u3", "a1", "a2", "a3", "a4"]) assert.equal((await buy(d, "b" + t, t)).status, 200);
  assert.equal((await giveBack(d, "bu1", "u1")).status, 400);
  assert.equal((await giveBack(d, "bu1", "u1", "other")).status, 400);
  // user: /refund records first, then /purchase/refund; allowed while the month's count <= REFUND_MONTH
  for (const t of ["u1", "u2"]) {
    await call({ device: d, book: "b" + t }, { path: "/refund" });
    assert.equal((await giveBack(d, "b" + t, t, "user")).status, 200);
  }
  await call({ device: d, book: "bu3" }, { path: "/refund" });
  assert.deepEqual(await giveBack(d, "bu3", "u3", "user").then(r => [r.status, r.body]), [429, { error: "limit" }]);
  // automatic refunds have their own cap, untouched by the user's
  for (const t of ["a1", "a2", "a3"]) assert.equal((await giveBack(d, "b" + t, t, "auto")).status, 200);
  assert.deepEqual(await giveBack(d, "ba4", "a4", "auto").then(r => [r.status, r.body]), [429, { error: "limit" }]);
  assert.equal(g.refunds, 5);
  assert.deepEqual(db.prepare("SELECT reason, COUNT(*) AS n FROM purchases WHERE state = 'refunded' GROUP BY reason ORDER BY reason").all().map(r => [r.reason, r.n]),
    [["auto", 3], ["user", 2]]);
  delete env.REFUND_MONTH; delete env.AUTO_MONTH;
});

test("purchase: a spent token of the same phone is 409 known (consume it); another phone's is plain 409", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook";
  fakeGoogle();
  const d = "a1b2c3d4e5f60718";
  assert.equal((await buy(d, "bookA", "t1")).status, 200);
  // restore of a token spent on bookA: the bound book comes back, refundable while paid and unconfirmed
  assert.deepEqual((await buy(d, "credit", "t1")).body, { error: "used", known: true, book: "bookA", refundable: true });
  assert.deepEqual((await buy(d, "bookB", "t1")).body, { error: "used", known: true, book: "bookA", refundable: true });
  assert.deepEqual((await buy("ffffffffffff0000", "bookA", "t1")).body, { error: "used" });
  assert.equal((await giveBack(d, "bookA", "t1", "auto")).status, 200);
  assert.deepEqual(await buy(d, "bookA", "t1").then(r => [r.status, r.body]), [409, { error: "used", known: true, book: "bookA", refundable: false }]);
  assert.equal((await buy(d, "bookC", "t2")).status, 200);
  assert.equal((await call({ device: d, book: "bookC", token: "t2" }, { path: "/purchase/confirm" })).status, 200);
  assert.deepEqual((await buy(d, "credit", "t2")).body, { error: "used", known: true, book: "bookC", refundable: false });   // confirmed
});

test("purchase: unacknowledged purchases are acknowledged (an error there does not fail the verify)", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook";
  const g = fakeGoogle({ ackState: 0 });
  assert.deepEqual((await buy("a1b2c3d4e5f60718", "bookA", "t1")).body, { ok: true, order: "o-t1" });
  assert.deepEqual(g.acks, ["https://androidpublisher.googleapis.com/androidpublisher/v3/applications/kr.dot.tripbook/purchases/products/book_1/tokens/t1:acknowledge"]);
  const g2 = fakeGoogle({ ackState: 1 });
  assert.equal((await buy("a1b2c3d4e5f60718", "bookB", "t2")).status, 200);
  assert.equal(g2.acks.length, 0);
});

test("purchase/confirm: own book only; a confirmed purchase cannot be refunded", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook";
  const g = fakeGoogle(), d = "a1b2c3d4e5f60718";
  const confirm = (device, book, token) => call({ device, book, token }, { path: "/purchase/confirm" });
  assert.equal((await confirm(d, "bookA", "t1")).status, 409);   // unknown token
  assert.equal((await buy(d, "bookA", "t1")).status, 200);
  assert.equal((await confirm("ffffffffffff0000", "bookA", "t1")).status, 409);
  assert.equal((await confirm(d, "bookB", "t1")).status, 409);
  assert.deepEqual((await confirm(d, "bookA", "t1")).body, { ok: true });
  assert.deepEqual(await giveBack(d, "bookA", "t1", "user").then(r => [r.status, r.body]), [409, { error: "confirmed" }]);
  assert.equal(g.refunds, 0);
  assert.equal((await buy(d, "bookA", "t1")).status, 200);   // replay of a confirmed book stays ok
});

test("purchase routes are rate limited per phone (hashed device), not per IP", async () => {
  const keys = [];
  env.PURCHASE_LIMIT = { limit: async ({ key }) => { keys.push(key); return { success: keys.length < 2 }; } };
  await call({ device: "a1b2c3d4e5f60718", book: "bookA", token: "t1", product: "other" }, { path: "/purchase" });
  const r = await call({ device: "a1b2c3d4e5f60718", book: "bookA", token: "t1" }, { path: "/purchase/confirm" });
  assert.deepEqual([r.status, r.body], [429, { error: "slow" }]);
  assert.equal(keys[0], keys[1]);
  assert.match(keys[0], /^[0-9a-f]{64}$/);
  assert.notEqual(keys[0], "a1b2c3d4e5f60718");
  delete env.PURCHASE_LIMIT;
});

test("purchase refunds: a user refund is counted by the server even without /refund; two refunds at once refund once", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook"; env.REFUND_MONTH = "1";
  const g = fakeGoogle(), d = "0a1b2c3d4e5f6071";
  for (const t of ["s1", "s2", "s3"]) assert.equal((await buy(d, "b" + t, t)).status, 200);
  assert.equal((await giveBack(d, "bs1", "s1", "user")).status, 200);   // no /refund call first
  assert.deepEqual(await giveBack(d, "bs2", "s2", "user").then(r => [r.status, r.body]), [429, { error: "limit" }]);
  const both = await Promise.all([giveBack(d, "bs3", "s3", "auto"), giveBack(d, "bs3", "s3", "auto")]);
  assert.ok(both.some(r => r.status === 200) && both.every(r => r.status === 200 || r.status === 503));   // the late one is either "already refunded" or "busy" (asked again later)
  assert.equal(g.refunds, 2);
  delete env.REFUND_MONTH;
});

test("OpenAI out of money or with a bad key: the job answers off (the app refunds) and the shop closes; a rate limit does not", async () => {
  const usage = async () => (await handle(new Request("https://w/usage"), env, {}, counts)).json();
  const refuse = (status, error) => async (url, init) => { calls.push(init); return Response.json({ error }, { status }); };
  env.fetchModel = refuse(429, { type: "rate_limit_error", code: "rate_limit_exceeded" });
  await call(layoutBody(), { path: "/layout" });
  await work();
  assert.equal(calls.length, 3);
  assert.equal((await result()).body.error, "upstream");
  assert.equal((await usage()).capHit, false);
  for (const [status, error] of [[429, { type: "insufficient_quota", code: "credit_balance_exhausted" }],
    [429, { type: "x", code: "project_spend_limit_exceeded" }], [401, { type: "invalid_request_error", code: "invalid_api_key" }],
    [403, { type: "x", code: "unsupported_country_region_territory" }], [404, { type: "invalid_request_error", code: "model_not_found" }]]) {
    db.exec("DELETE FROM jobs; DELETE FROM counts");
    calls.length = 0;
    env.fetchModel = refuse(status, error);
    await call(layoutBody(), { path: "/layout" });
    await work();
    assert.equal(calls.length, 1);          // asked again it would refuse again
    assert.equal((await result()).body.error, "off");
    const u = await usage();
    assert.deepEqual([u.capHit, u.aiDown, u.dayFull], [true, true, false]);
    assert.equal(month(), 0);
  }
});

/** Google refusing the refund with [status]; orders.get says [state] (null = it refuses that too). */
function refusingGoogle(g) {
  const was = env.fetchGoogle;
  env.fetchGoogle = async (url, init) => {
    if (url.includes(":refund")) { g.refunds++; return new Response("{}", { status: g.status }); }
    if (/\/orders\/[^/:]+$/.test(url)) return g.state ? Response.json({ state: g.state }) : new Response("{}", { status: 403 });
    return was(url, init);
  };
}
const purchaseRow = token => db.prepare("SELECT state, reason FROM purchases WHERE token = ?").get(token);

test("a refund Google already made counts as done; one it refuses for good goes to the operator and frees the phone", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook";
  const g = fakeGoogle(), d = "abcdef0123456701";
  for (const t of ["r1", "r2", "r3"]) assert.equal((await buy(d, "b" + t, t)).status, 200);
  refusingGoogle(g);
  Object.assign(g, { status: 400, state: "REFUNDED" });
  assert.equal((await giveBack(d, "br1", "r1", "auto")).status, 200);
  assert.deepEqual({ ...purchaseRow("r1") }, { state: "refunded", reason: "auto" });
  Object.assign(g, { status: 503, state: "PROCESSED" });
  assert.equal((await giveBack(d, "br2", "r2", "auto")).status, 503);            // a passing failure: asked again later
  assert.equal(purchaseRow("r2").state, "paid");
  Object.assign(g, { status: 403, state: null });
  assert.deepEqual(await giveBack(d, "br3", "r3", "auto").then(r => [r.status, r.body]), [200, { ok: true, manual: true }]);
  const n = g.refunds;
  assert.deepEqual((await giveBack(d, "br3", "r3", "auto")).body, { ok: true, manual: true });
  assert.equal((await call({ device: d, book: "br3", token: "r3" }, { path: "/purchase/confirm" })).status, 409);
  assert.equal(g.refunds, n);                                                     // not asked again
  const usage = async () => (await handle(new Request("https://w/usage"), env, {}, counts)).json();
  assert.equal((await usage()).refundStuck, 1);
  g.state = "PROCESSED";
  await cron(env, counts, 600_000);
  assert.equal((await usage()).refundStuck, 1);                                   // still the operator's
  g.state = "REFUNDED";                                                           // given back by hand in Play Console
  await cron(env, counts, 600_000);
  assert.deepEqual({ ...purchaseRow("r3") }, { state: "refunded", reason: "auto" });
  assert.equal((await usage()).refundStuck, 0);
});

test("the cron putting a row back while Google decides does not lose a refused refund", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook";
  const g = fakeGoogle(), d = "abcdef0123456703";
  await buy(d, "bz1", "z1");
  refusingGoogle(g);
  Object.assign(g, { status: 400, state: "PROCESSED" });
  const google = env.fetchGoogle;
  env.fetchGoogle = async (url, init) => {
    if (url.includes(":refund")) await cron(env, counts, 600_000);
    return google(url, init);
  };
  assert.equal((await giveBack(d, "bz1", "z1", "auto")).status, 200);
  assert.deepEqual({ ...purchaseRow("z1") }, { state: "refunding", reason: "stuck:auto" });
});

test("a row left at refunding is set right by the cron", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook";
  const g = fakeGoogle(), d = "abcdef0123456702";
  for (const t of ["q1", "q2"]) await buy(d, "b" + t, t);
  refusingGoogle(g);
  db.exec("UPDATE purchases SET state = 'refunding'");
  g.state = "PROCESSED";
  db.exec("UPDATE purchases SET state = 'refunded' WHERE token = 'q2'");
  await cron(env, counts, 600_000);
  assert.equal(purchaseRow("q1").state, "paid");
  db.exec("UPDATE purchases SET state = 'refunding', reason = NULL WHERE token = 'q2'");
  g.state = "REFUNDED";
  await cron(env, counts, 600_000);
  assert.equal(purchaseRow("q2").state, "refunded");
  assert.equal(purchaseRow("q1").state, "paid");
});

test("/purchase/open gives a reinstalled phone its own paid, unconfirmed purchases only", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook"; env.AUTO_MONTH = "10"; delete env.PURCHASE_LIMIT;
  fakeGoogle();
  const d = "0123456789abcdef", other = "fedcba9876543210";
  for (const [dev, book, t] of [[d, "credit", "op1"], [d, "opB", "op2"], [d, "opC", "op3"], [d, "opD", "op4"], [other, "opE", "op5"]]) assert.equal((await buy(dev, book, t)).status, 200);
  assert.equal((await call({ device: d, book: "opC", token: "op3" }, { path: "/purchase/confirm" })).status, 200);
  assert.equal((await giveBack(d, "opD", "op4", "auto")).status, 200);
  const open = device => call({ device }, { path: "/purchase/open" }).then(r => [r.status, r.body]);
  assert.deepEqual(await open(d), [200, { open: [{ book: "credit", token: "op1" }, { book: "opB", token: "op2" }] }]);
  assert.deepEqual(await open("0000000000000000"), [200, { open: [] }]);
  assert.equal((await open("nope"))[0], 400);
  assert.deepEqual([await isPaid(env, "op1"), await isPaid(env, "op4"), await isPaid(env, "made-up"), await isPaid(env, null)], [true, false, false, false]);
});

test("REQUIRE_PAID closes /pick without a paid token, also for a request without a job", async () => {
  env.REQUIRE_PAID = "1";
  try {
    assert.deepEqual(await call({ images: imgs(3) }).then(r => [r.status, r.body]), [402, { error: "unpaid" }]);
    assert.equal((await call({ images: imgs(3), job: "0123456789abcdef0123456789abcdef" })).status, 402);
    assert.equal(calls.length, 0);
  } finally { delete env.REQUIRE_PAID; }
});

test("lost books are refunded on a monthly count of their own, by refund time, and never use the person's refunds", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook"; env.REFUND_MONTH = "3"; delete env.PURCHASE_LIMIT;
  const g = fakeGoogle(), d = "00aa00aa00aa00aa";
  for (const t of ["l1", "l2", "l3", "l4"]) assert.equal((await buy(d, "b" + t, t)).status, 200);
  db.prepare("UPDATE purchases SET ts = 1 WHERE token LIKE 'l%'").run();   // bought long ago: the count is by refund time
  for (const t of ["l1", "l2", "l3"]) assert.equal((await giveBack(d, "b" + t, t, "lost")).status, 200);
  assert.deepEqual(await giveBack(d, "bl4", "l4", "lost").then(r => [r.status, r.body]), [429, { error: "limit" }]);
  assert.equal((await giveBack(d, "bl1", "l1", "lost")).status, 200);   // again: already refunded
  assert.equal(g.refunds, 3);
  assert.equal((await call({ device: d }, { path: "/refunds" })).body.refunds, 0);
  assert.equal(db.prepare("SELECT state FROM purchases WHERE token = 'l4'").get().state, "paid");
  // several purchases under one book id use one place each
  const e = "00bb00bb00bb00bb";
  for (const t of ["m1", "m2", "m3", "m4"]) assert.equal((await buy(e, "same", t)).status, 200);
  const st = [];
  for (const t of ["m1", "m2", "m3", "m4"]) st.push((await giveBack(e, "same", t, "lost")).status);
  assert.deepEqual(st, [200, 200, 200, 429]);
});

test("/report keeps a reason and a note, nothing about the phone", async () => {
  const rep = b => call(b, { path: "/report" }).then(r => r.status);
  assert.equal(await rep({ reason: "harmful", text: " 이상한 문장 ", device: "a1b2c3d4e5f60718" }), 200);
  assert.deepEqual({ ...db.prepare("SELECT book, chips, text FROM feedback ORDER BY id DESC LIMIT 1").get() }, { book: null, chips: "report:harmful", text: "이상한 문장" });
  const DAY = 86400_000, midnight = Math.ceil(Date.now() / DAY) * DAY, n = () => db.prepare("SELECT COUNT(*) AS n FROM feedback WHERE chips = 'report:harmful'").get().n;
  await cron(env, counts, midnight + 300 * DAY);
  assert.equal(n(), 1);
  await cron(env, counts, midnight + 366 * DAY);
  assert.equal(n(), 0, "a year later it is gone");
  assert.equal(await rep({ reason: "made-up", text: "" }), 400);
  assert.equal(await rep({ reason: "other", text: "x".repeat(1001) }), 400);
});

test("the person's refunds are counted per order, so one book id (the app picks it) or two at once cannot pass the month", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook"; env.REFUND_MONTH = "3"; delete env.PURCHASE_LIMIT;
  const g = fakeGoogle(), d = "00cc00cc00cc00cc", all = ["n1", "n2", "n3", "n4", "n5"];
  for (const t of all) assert.equal((await buy(d, "one", t)).status, 200);
  assert.equal((await giveBack(d, "one", "n1", "user")).status, 200);
  assert.equal((await giveBack(d, "one", "n1", "user")).status, 200);   // asked again: the same place
  const st = (await Promise.all(all.slice(1).map(t => giveBack(d, "one", t, "user")))).map(r => r.status).sort();
  assert.deepEqual(st, [200, 200, 429, 429]);
  assert.equal(g.refunds, 3);
  assert.equal((await call({ device: d }, { path: "/refunds" })).body.refunds, 1, "the number the app shows still counts books");
});

test("a refund someone is owed is not refused by other tries: different books given back at once fill the limit exactly", async () => {
  env.GOOGLE_SA_JSON = JSON.stringify((await googleKey()).sa); env.PACKAGE = "kr.dot.tripbook"; env.REFUND_MONTH = "3"; env.AUTO_MONTH = "2"; delete env.PURCHASE_LIMIT;
  const g = fakeGoogle();
  for (const [reason, limit, d] of [["user", 3, "00dd00dd00dd00dd"], ["auto", 2, "00ee00ee00ee00ee"], ["lost", 3, "00ff00ff00ff00ff"]]) {
    const all = [1, 2, 3, 4, 5, 6].map(i => reason + i), before = g.refunds;
    for (const t of all) assert.equal((await buy(d, "b" + t, t)).status, 200);
    db.prepare("UPDATE purchases SET ts = 1").run();   // bought in an earlier month
    const st = (await Promise.all(all.map(t => giveBack(d, "b" + t, t, reason)))).map(r => r.status);
    assert.equal(st.filter(s => s === 200).length, limit, reason + " at once");
    assert.equal(g.refunds - before, limit);
    const refused = all[st.indexOf(429)];
    assert.equal((await giveBack(d, "b" + refused, refused, reason)).status, 429);
  }
});

test("/report: one network cannot use up the day for everyone, and its address is not kept", async () => {
  const rep = ip => handle(new Request("https://w/report", { method: "POST", headers: { "x-app-token": "tok", "cf-connecting-ip": ip },
    body: JSON.stringify({ reason: "other", text: "" }) }), env, {}, counts).then(r => r.status);
  for (let i = 0; i < 20; i++) assert.equal(await rep(`2001:db8::${i + 1}`), 200);
  assert.equal(await rep("2001:db8:0:1:ffff::1"), 429, "the same /48 written another way");
  assert.equal(await rep("2001:db8:1::1"), 200);
  assert.equal(await rep("203.0.113.7"), 200);
  assert.ok([...counts.m.keys()].every(k => !k.includes("2001") && !k.includes("203.0")));
  const put = db.prepare("INSERT INTO counts VALUES (?, 1)"), DAY = 86400_000, midnight = Math.ceil(Date.now() / DAY) * DAY, kday = ms => new Date(ms + 9 * 3600_000).toISOString().slice(0, 10);
  for (const k of [`rn|${kday(midnight - DAY)}|x`, `rn|${kday(midnight)}|x`, "m|2026-12"]) put.run(k);
  await cron(env, counts, midnight);
  assert.deepEqual(db.prepare("SELECT k FROM counts ORDER BY k").all().map(r => r.k), ["m|2026-12", `rn|${kday(midnight)}|x`]);
});

test("/orders: counts for a range, only with the operator's key", async () => {
  const get = (q, key) => handle(new Request("https://w/orders" + q, { headers: key ? { "x-ops-key": key } : {} }), env, {}, counts).then(async r => [r.status, await r.json()]);
  assert.equal((await get("?from=1&to=9", "undefined"))[0], 404, "no key set: closed");
  assert.equal((await get("?from=1&to=9", ""))[0], 404);
  env.OPS_KEY = "ops";
  const put = db.prepare("INSERT INTO purchases (token, order_id, dev, book, state, ts) VALUES (?, ?, 'd', 'b', ?, ?)");
  for (const [t, st, ts] of [["a", "paid", 10], ["b", "refunded", 11], ["c", "refunding", 19], ["d", "paid", 20], ["e", "paid", 9]]) put.run(t, "o" + t, st, ts);
  assert.equal((await get("?from=10&to=20"))[0], 404);
  assert.equal((await get("?from=10&to=20", "tok"))[0], 404);
  assert.deepEqual(await get("?from=10&to=20", "ops"), [200, { payments: 3, refunds: 2 }]);
  assert.deepEqual(await get("?from=100&to=200", "ops"), [200, { payments: 0, refunds: 0 }]);
  assert.equal((await get("?from=20&to=10", "ops"))[0], 400);
});
