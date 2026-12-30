import { test, beforeEach, afterEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { handle, MemoryCounts, D1Counts, callOpenAI, SHEET_PROMPT , secret, validKind } from "../src/index.js";
import { Ledger } from "../src/ledger.js";
import { requestHash } from "../src/verdicts.js";

const PNG = "iVBORw0KGgo" + "A".repeat(200);   // only checked for being base64-ish and small
const SITE = "https://dot-connects.github.io";
let counts, env, calls, ledger, sqlite, google, purchases;
const APP = { "x-app": "catchpet", "x-integrity": "INT" };
const CERT = "q83vEjRWeJA=";   // = hex abcdef1234567890
let nextHash = "";             // what the app hashed for the request in flight: the fake verdict echoes it
const verdict = (extra = {}) => ({
  requestDetails: { requestPackageName: "kr.dot.catchpet", requestHash: nextHash, timestampMillis: String(Date.now()) },
  appIntegrity: { appRecognitionVerdict: "PLAY_RECOGNIZED", packageName: "kr.dot.catchpet", certificateSha256Digest: [CERT] },
  deviceIntegrity: { deviceRecognitionVerdict: ["MEETS_DEVICE_INTEGRITY"] }, ...extra });

async function call(body, { origin = null, method = "POST", path = "/transform", headers = APP, day = "2026-11-11" } = {}) {
  const h = { "content-type": "application/json", ...headers };
  if (origin) h.origin = origin;
  const text = body ? JSON.stringify(body) : undefined;
  nextHash = body ? await requestHash(path, body.device, text) : "";
  const req = new Request("https://w.test" + path, { method, headers: h, body: text });
  const res = await handle(req, env, counts, { day, ledger });
  return { status: res.status, body: res.headers.get("content-type")?.includes("json") ? await res.json() : null, res };
}
const ok = (extra = {}) => ({ style: "fluff", kind: "dog", device: "dev-aaaaaaaa", image: PNG, ...extra });
const sheetBody = (extra = {}) => ({ kind: "cat", device: "dev-aaaaaaaa", image: PNG, entry: "e1", ...extra });
const sheet = (body = sheetBody(), token = "tok-123") => call(body, { path: "/sheet", headers: { "x-app": "catchpet", "x-purchase": token } });
const paid = (extra = {}, headers = APP) => call(sheetBody({ layout: "12", ...extra }), { path: "/sheet", headers });

beforeEach(() => {
  counts = new MemoryCounts();
  calls = [];
  sqlite = new DatabaseSync(":memory:");
  sqlite.exec(readFileSync(new URL("../schema.sql", import.meta.url), "utf8"));
  ledger = new Ledger({ prepare: sql => ({ bind: (...a) => ({ first: async () => sqlite.prepare(sql).get(...a) ?? null, run: async () => sqlite.prepare(sql).run(...a) }) }) });
  purchases = new Map();   // token -> ProductPurchase
  google = { acked: [], verdict: () => verdict(),
    decodeIntegrity: async () => google.verdict(),
    getPurchase: async (e, product, token) => { if (!purchases.has(token)) throw Object.assign(new Error("x"), { status: 410 }); return purchases.get(token); },
    acknowledgePurchase: async (e, product, token) => { google.acked.push(token); return true; } };
  const r2 = new Map();
  env = { OPENAI_KEY: "k", PREVIEW_FREE: "5", ALL_DAY: "100", DEBUG_PURCHASE: "tok-123", CERT_SHA256: "AB:CD:EF:12:34:56:78:90", FREE_SHEETS: "3", google,
    SHEETS: { m: r2, put: async (k, v, o) => { r2.set(k, { v, o }); }, get: async k => r2.has(k) ? { arrayBuffer: async () => r2.get(k).v.buffer, httpMetadata: r2.get(k).o.httpMetadata } : null },
    callModel: async (job) => { calls.push(job); return { mime: "image/webp", data: "Zm9v" }; } };
});

test("a valid request returns the model image and counts once", async () => {
  const r = await call(ok());
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { mime: "image/webp", image: "Zm9v", left: 4 });
  assert.equal(calls.length, 1);
  assert.equal(calls[0].quality, "low");
  assert.equal(calls[0].size, "1024x1024");
  assert.equal(calls[0].ref, true);
  assert.equal(r.res.headers.get("access-control-allow-origin"), null);
});

test("bad style, kind, device or image never reaches the model", async () => {
  for (const b of [ok({ style: "toon" }), ok({ kind: "dragon" }), ok({ device: "x" }), ok({ device: "dev-ABCDEFGH" }), ok({ image: "" }), ok({ image: "A".repeat(2_000_001) }), ok({ image: "<script>" })]) {
    assert.equal((await call(b)).status, 400, JSON.stringify(b).slice(0, 60));
  }
  assert.equal(calls.length, 0);
});

test("a device gets PREVIEW_FREE previews in all (not a day), then 429 without calling the model", async () => {
  for (let i = 0; i < 5; i++) assert.equal((await call(ok())).status, 200);
  const r = await call(ok());
  assert.equal(r.status, 429);
  assert.equal(r.body.error, "device");
  assert.equal(calls.length, 5);
  assert.equal((await call(ok({ device: "dev-bbbbbbbb" }))).status, 200);   // another device still can
  assert.equal((await call(ok(), { day: "2026-11-12" })).body.error, "device", "a new day gives none back (operator 11-18)");
});

test("the whole site stops at ALL_DAY a day", async () => {
  env.ALL_DAY = "3";
  for (let i = 0; i < 3; i++) assert.equal((await call(ok({ device: `dev-${i}aaaaaaa` }))).status, 200);
  const r = await call(ok({ device: "dev-zzzzzzzz" }));
  assert.equal(r.status, 429);
  assert.equal(r.body.error, "all");
  assert.equal(calls.length, 3);
});

test("ALL_DAY comes from wrangler.toml and caps the site day", async () => {
  const toml = readFileSync(new URL("../wrangler.toml", import.meta.url), "utf8");
  env.ALL_DAY = toml.match(/^ALL_DAY\s*=\s*"(\d+)"/m)[1];
  const n = +env.ALL_DAY;
  assert.ok(n >= 120, "12 testers x 10 previews must fit in one day");
  assert.equal(toml.match(/^PREVIEW_FREE\s*=\s*"(\d+)"/m)[1], "10");
  assert.equal(toml.match(/^FREE_SHEETS\s*=\s*"(\d+)"/m)[1], "1", "the first pet is free (operator 11-26)");
  env.IP_DAY = String(n + 100);
  env.MONTH_CENTS = String(n * 10);   // the money ceiling is its own test
  for (let i = 0; i < n; i++) assert.equal((await call(ok({ device: `dev-${String(Math.floor(i / 5)).padStart(8, "0")}` }))).status, 200, `call ${i}`);
  assert.equal((await call(ok({ device: "dev-zzzzzzzz" }))).body.error, "all");
});

test("a refused global slot does not burn the device's own count", async () => {
  env.ALL_DAY = "1";
  await call(ok({ device: "dev-other111" }));
  assert.equal((await call(ok())).status, 429);
  env.ALL_DAY = "100";
  for (let i = 0; i < 5; i++) assert.equal((await call(ok())).status, 200, `call ${i}`);
});

test("a refused model call gives the day slot back", async () => {
  env.callModel = async () => { throw Object.assign(new Error("model HTTP 400"), { sent: true }); };
  for (let i = 0; i < 7; i++) assert.equal((await call(ok())).status, 502);
  env.callModel = async () => ({ mime: "image/webp", data: "YmFy" });
  assert.equal((await call(ok())).status, 200);
});

test("an answer without a picture was billed: three a day come back, then the slot stays used", async () => {
  env.callModel = async () => { throw Object.assign(new Error("model gave no image"), { sent: true, billed: true }); };
  for (let i = 0; i < 8; i++) assert.equal((await call(ok())).status, 502, `call ${i}`);   // 5 previews + 3 handed back
  env.callModel = async () => ({ mime: "image/webp", data: "YmFy" });
  assert.equal((await call(ok())).status, 429);
});

test("ALL_DAY \"0\" switches the AI off; one network stops at IP_DAY", async () => {
  env.ALL_DAY = "0";
  assert.equal((await call(ok())).status, 429);
  env.ALL_DAY = "100"; env.IP_DAY = "2";
  assert.equal((await call(ok({ device: "dev-ip111111" }))).status, 200);
  assert.equal((await call(ok({ device: "dev-ip222222" }))).status, 200);
  assert.equal((await call(ok({ device: "dev-ip333333" }))).status, 429);
  assert.equal(calls.length, 2);
});

test("no key = 503 off, other origins and methods are refused, OPTIONS answers CORS", async () => {
  delete env.OPENAI_KEY;
  assert.deepEqual((await call(ok())).body, { error: "off" });
  assert.equal((await sheet()).status, 503);
  env.OPENAI_KEY = "k";
  assert.equal((await call(ok(), { origin: "https://evil.example" })).status, 403);
  assert.equal((await call(ok(), { origin: "https://evil.example", headers: { "x-app": "catchpet" } })).status, 403);
  const pre = await call(null, { method: "OPTIONS", origin: SITE });
  assert.equal(pre.status, 204);
  assert.match(pre.res.headers.get("access-control-allow-methods"), /POST/);
});

test("the frozen web game gets 503 off (with CORS so it falls back cleanly)", async () => {
  const r = await call(ok(), { origin: SITE, headers: {} });
  assert.equal(r.status, 503);
  assert.equal(r.body.error, "off");
  assert.equal(r.res.headers.get("access-control-allow-origin"), SITE);
  assert.equal(calls.length, 0);
});

test("no Origin: accepted only with x-app catchpet and a good integrity verdict, then no CORS headers", async () => {
  assert.equal((await call(ok(), { headers: {} })).status, 403);
  assert.equal((await call(ok(), { headers: { "x-app": "other" } })).status, 403);
  assert.deepEqual((await call(ok(), { headers: { "x-app": "catchpet" } })).body, { error: "integrity" });
  const r = await call(ok());
  assert.equal(r.status, 200);
  assert.equal(r.body.left, 4);
  assert.equal(r.res.headers.get("access-control-allow-origin"), null);
});

// ---------- /sheet ----------

test("/sheet: an unset, empty or wrong DEBUG_PURCHASE is no dev pass (no integrity header = 403)", async () => {
  env.DEBUG_PURCHASE = "";
  assert.deepEqual((await sheet(sheetBody(), "")).body, { error: "integrity" });
  delete env.DEBUG_PURCHASE;
  assert.equal((await sheet(sheetBody(), "undefined")).status, 403);
  env.DEBUG_PURCHASE = "tok-123";
  assert.equal((await sheet(sheetBody(), "tok-12")).status, 403);
  assert.equal(calls.length, 0);
});

test("/sheet: the right token gets a medium 1536x1024 sheet with the style picture, outside ALL_DAY", async () => {
  env.ALL_DAY = "0";
  const r = await sheet();
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { mime: "image/webp", image: "Zm9v", layout: "6" });
  assert.deepEqual({ q: calls[0].quality, s: calls[0].size, ref: calls[0].ref }, { q: "medium", s: "1536x1024", ref: true });
  assert.equal(calls[0].prompt, SHEET_PROMPT("cat"));
  assert.match(calls[0].prompt, /3 x 2 grid/);
  assert.match(calls[0].prompt, /6\) curled up asleep in a round ball/);
  assert.match(calls[0].prompt, /#00FF00/);
});

test("/sheet: style figure draws the figurine sheet without the fur-ball picture and counts apart from fluff", async () => {
  env.ALL_DAY = "0";
  assert.equal((await sheet(sheetBody({ style: "figure" }))).status, 200);
  assert.equal(calls[0].ref, false);
  assert.match(calls[0].prompt, /figurine/);
  assert.match(calls[0].prompt, /#00FF00/);
  assert.equal((await sheet(sheetBody({ style: "fluff" }))).status, 200);   // the fur-ball sheet still has its own slots
  assert.equal(calls[1].ref, true);
  assert.equal((await sheet(sheetBody({ style: "ball" }))).status, 400);
});

test("group kinds: up to 3 known kinds joined by +, nothing else", () => {
  assert.equal(validKind("person+cat"), true);
  assert.equal(validKind("person+person+dog"), true);
  for (const k of ["person+person+person+cat", "person+", "+cat", "person+dragon", "person cat", "", null, 3]) assert.equal(validKind(k), false, String(k));
});

test("/sheet: needs x-app and a valid entry", async () => {
  assert.equal((await call(sheetBody(), { path: "/sheet", headers: { "x-purchase": "tok-123" } })).status, 403);
  assert.equal((await sheet(sheetBody({ entry: "" }))).status, 400);
  assert.equal((await sheet(sheetBody({ entry: "a/b" }))).status, 400);
  assert.equal((await sheet(sheetBody({ kind: "dragon" }))).status, 400);
});

test("dev token: sheets have no entry or day limit", async () => {
  for (let i = 0; i < 12; i++) assert.equal((await sheet()).status, 200, `call ${i}`);
  assert.equal(calls.length, 12);
});

test("dev token: app previews skip the day counters and say no 'left'", async () => {
  const dev = b => call(b, { headers: { "x-app": "catchpet", "x-purchase": "tok-123" } });
  for (let i = 0; i < 7; i++) { const r = await dev(ok()); assert.equal(r.status, 200, `call ${i}`); assert.equal(r.body.left, undefined); }
  assert.equal(counts.m.get("2026-11-11|dev-aaaaaaaa"), undefined);
  assert.equal(counts.m.get("devusd|2026-11"), 35);
  const wrong = await call(ok(), { headers: { ...APP, "x-purchase": "nope" } });
  assert.equal(wrong.body.left, 4, "a wrong token is an ordinary preview");
});

// ---------- money ----------

test("the monthly caps: public MONTH_CENTS and the dev DEV_MONTH_CENTS are apart, MONTH_CENTS 0 stops both", async () => {
  env.MONTH_CENTS = "15"; env.DEV_MONTH_CENTS = "16";
  for (let i = 0; i < 3; i++) assert.equal((await call(ok({ device: `dev-aaaaaaa${i}` }))).status, 200);   // 15
  const r = await call(ok({ device: "dev-cccccccc" }));   // 20 > 15
  assert.equal(r.status, 503);
  assert.equal(r.body.error, "month", "the month is full, not switched off");
  assert.equal(await ledger.freeLeft("pv:dev-cccccccc", 5), 5, "an over-cap call gives the preview back");
  assert.equal((await sheet()).status, 200);              // dev 8
  assert.equal((await sheet()).status, 200);              // dev 16
  assert.equal((await sheet()).status, 503);              // dev 24 > 16
  assert.equal(counts.m.get("usd|2026-11"), 15);
  assert.equal(counts.m.get("devusd|2026-11"), 16);
  env.MONTH_CENTS = "0"; env.DEV_MONTH_CENTS = "1000";
  assert.equal((await sheet()).status, 503, "the master switch stops dev calls too");
  delete env.MONTH_CENTS; delete env.DEV_MONTH_CENTS;   // defaults 500 / 2000
  assert.equal((await call(ok({ device: "dev-cccccccc" }))).status, 200);
  assert.equal((await sheet()).status, 200);
});

test("cents come back only when the call never left for OpenAI", async () => {
  env.callModel = async () => { throw new Error("style ref 404"); };   // before send
  assert.equal((await call(ok())).status, 502);
  assert.equal((await sheet()).status, 502);
  assert.equal(counts.m.get("usd|2026-11"), 0);
  assert.equal(counts.m.get("devusd|2026-11"), 0);
  env.callModel = async () => { throw Object.assign(new Error("model HTTP 400"), { sent: true }); };
  assert.equal((await call(ok())).status, 502);
  assert.equal((await sheet()).status, 502);
  assert.equal(counts.m.get("usd|2026-11"), 5);
  assert.equal(counts.m.get("devusd|2026-11"), 8);
});

test("counts.add: atomic up to the limit, 0 when it would go over, negative refunds (memory and D1 SQL)", async () => {
  const sqlite = new DatabaseSync(":memory:");
  sqlite.exec(readFileSync(new URL("../schema.sql", import.meta.url), "utf8"));
  const d1 = { prepare: sql => ({ bind: (...a) => ({ first: async () => sqlite.prepare(sql).get(...a) ?? null, run: async () => sqlite.prepare(sql).run(...a) }) }) };
  for (const c of [new MemoryCounts(), new D1Counts(d1)]) {
    assert.equal(await c.add("usd|2026-11", 600, 500), 0);
    assert.equal(await c.add("usd|2026-11", 5, 500), 5);
    assert.equal(await c.add("usd|2026-11", 490, 500), 495);
    assert.equal(await c.add("usd|2026-11", 8, 500), 0);
    assert.equal(await c.add("usd|2026-11", 5, 500), 500);
    assert.equal(await c.add("usd|2026-11", -8, 500), 492);
    assert.equal(await c.add("usd|2026-11", 8, 500), 500);
    assert.equal(await c.take("2026-11-11|all", 1), 1);   // the old day counters still work beside it
    assert.equal(await c.take("2026-11-11|all", 1), 0);
  }
});

// ---------- the OpenAI call itself (fake fetch) ----------

let realFetch, sent;
const reply = (status, body) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
function fakeFetch(...openaiReplies) {
  sent = [];
  globalThis.fetch = async (url, init) => {
    if (String(url).includes("style-ref")) return new Response(new Uint8Array([1, 2, 3]));
    sent.push({ url: String(url), init });
    const next = openaiReplies.shift();
    if (next instanceof Error) throw next;
    return next;
  };
}
beforeEach(() => { realFetch = globalThis.fetch; });
afterEach(() => { globalThis.fetch = realFetch; });
const job = (extra = {}) => ({ prompt: "p", image: PNG, ref: true, quality: "low", size: "1024x1024", ...extra });

test("callOpenAI posts multipart to images/edits with the right fields and image[] count", async () => {
  fakeFetch(reply(200, { data: [{ b64_json: "d2VicA==" }], output_format: "webp" }));
  assert.deepEqual(await callOpenAI(job(), { OPENAI_KEY: "sk-x" }), { mime: "image/webp", data: "d2VicA==" });
  assert.equal(sent.length, 1);
  assert.equal(sent[0].url, "https://api.openai.com/v1/images/edits");
  assert.equal(sent[0].init.headers.authorization, "Bearer sk-x");
  const f = sent[0].init.body;
  assert.ok(f instanceof FormData);
  assert.deepEqual({ model: f.get("model"), quality: f.get("quality"), size: f.get("size"), fmt: f.get("output_format"), comp: f.get("output_compression"), prompt: f.get("prompt") },
    { model: "gpt-image-2.6-flare", quality: "low", size: "1024x1024", fmt: "webp", comp: "80", prompt: "p" });
  assert.equal(f.getAll("image[]").length, 2);
  assert.equal(f.getAll("image[]")[0].type, "image/png");

  fakeFetch(reply(200, { data: [{ b64_json: "eA==" }] }));
  await callOpenAI(job({ ref: false, quality: "medium", size: "1536x1024" }), { OPENAI_KEY: "k" });
  assert.equal(sent[0].init.body.getAll("image[]").length, 1);
  assert.equal(sent[0].init.body.get("quality"), "medium");
  assert.equal(sent[0].init.body.get("size"), "1536x1024");
});

test("callOpenAI retries a 5xx once, never a 4xx, and marks what was sent or billed", async () => {
  fakeFetch(reply(500, {}), reply(200, { data: [{ b64_json: "b2s=" }] }));
  assert.equal((await callOpenAI(job(), { OPENAI_KEY: "k" })).data, "b2s=");
  assert.equal(sent.length, 2);

  fakeFetch(reply(502, {}), reply(503, {}), reply(200, {}));
  await assert.rejects(callOpenAI(job(), { OPENAI_KEY: "k" }), e => e.sent === true && !e.billed && /503/.test(e.message));
  assert.equal(sent.length, 2);

  for (const s of [400, 429]) {
    fakeFetch(reply(s, { error: { code: "x" } }), reply(200, { data: [{ b64_json: "b2s=" }] }));
    await assert.rejects(callOpenAI(job(), { OPENAI_KEY: "k" }), e => e.sent === true && !e.billed);
    assert.equal(sent.length, 1, `no retry on ${s}`);
  }

  fakeFetch(reply(200, { data: [] }));
  await assert.rejects(callOpenAI(job(), { OPENAI_KEY: "k" }), e => e.sent && e.billed);

  fakeFetch(new TypeError("network down"));
  await assert.rejects(callOpenAI(job(), { OPENAI_KEY: "k" }), e => e.sent === true);
});

test("a 5xx twice through the real handler: one retry, a 502, and the cents come back (OpenAI bills no error)", async () => {
  delete env.callModel;
  fakeFetch(reply(500, {}), reply(500, {}));
  const r = await call(ok({ style: "figure" }));
  assert.equal(r.status, 502);
  assert.equal(sent.length, 2);
  assert.equal(counts.m.get("usd|2026-11"), 0);
  assert.equal(await ledger.freeLeft("pv:dev-aaaaaaaa", 5), 5, "an unbilled failure gives the preview back");
});

test("a BOM or newline around a secret is ignored (PowerShell pipe)", () => {
  assert.equal(secret(String.fromCharCode(0xfeff) + "sk-abc" + String.fromCharCode(13, 10)), "sk-abc");
  assert.equal(secret(undefined), "");
});

test("a refused picture: 422 refused, the preview and the cents come back, the network's day slot stays", async () => {
  delete env.callModel;
  fakeFetch(reply(400, { error: { code: "invalid_image" } }));
  const r = await call(ok({ style: "figure" }));
  assert.equal(r.status, 422);
  assert.deepEqual(r.body, { error: "refused", back: true });
  assert.equal(counts.m.get("usd|2026-11"), 0, "a refusal is not billed: cents back");
  assert.equal(await ledger.freeLeft("pv:dev-aaaaaaaa", 5), 5, "the player lost nothing");
  assert.equal(counts.m.get("2026-11-11|all"), 1, "the day slot stays used");
});

test("/sheet: says which layout it drew (the app names the file by it)", async () => {
  env.DEBUG_PURCHASE = "tok-123";
  assert.equal((await sheet(sheetBody({ layout: "12" }))).body.layout, "12");
  assert.equal((await sheet(sheetBody({ entry: "e2" }))).body.layout, "6");
});

// ---------- Play: integrity, free test sheets, purchases (spec-release.md §2-§4) ----------

test("integrity: each bad verdict is a 403 and never reaches the model; no service account = 503 off", async () => {
  for (const v of [{ appIntegrity: { ...verdict().appIntegrity, appRecognitionVerdict: "UNRECOGNIZED_VERSION" } },
                   { deviceIntegrity: { deviceRecognitionVerdict: [] } }]) {
    google.verdict = () => verdict(v);
    assert.equal((await call(ok())).status, 403);
    assert.equal((await paid()).status, 403);
  }
  google.verdict = () => ({ ...verdict(), requestDetails: { ...verdict().requestDetails, requestHash: "other body" } });
  assert.equal((await call(ok())).status, 403, "a token made for another request");
  google.decodeIntegrity = async () => { throw Object.assign(new Error("x"), { status: 500 }); };
  assert.equal((await call(ok())).status, 503, "Google trouble is retryable, not a refusal");
  delete env.google;
  assert.deepEqual((await call(ok())).body, { error: "off" });
  assert.equal(calls.length, 0);
});

test("free test sheets: 3 per device, a failed draw does not use one, then 429 free", async () => {
  env.callModel = async () => { throw Object.assign(new Error("x"), { sent: true }); };
  assert.equal((await paid()).status, 502);
  env.callModel = async job => { calls.push(job); return { mime: "image/webp", data: "Zm9v" }; };
  for (const left of [2, 1, 0]) { const r = await paid({ entry: `e${left}` }); assert.equal(r.status, 200); assert.equal(r.body.free_left, left); assert.equal(r.body.layout, "12"); }
  const r = await paid({ entry: "e9" });
  assert.equal(r.status, 429);
  assert.equal(r.body.error, "free");
  assert.equal((await paid({ device: "dev-bbbbbbbb" })).status, 200, "another device has its own 3");
  env.FREE_SHEETS = "0";
  assert.equal((await paid({ device: "dev-cccccccc" })).body.error, "free", "production: none");
});

test("/quota tells the app what is left", async () => {
  await paid();
  const q = await call(null, { method: "GET", path: "/quota?device=dev-aaaaaaaa" });
  assert.deepEqual(q.body, { free_left: 2, free_total: 3, preview_left: 5, preview_total: 5, month_open: true, paid_open: true });
  assert.equal((await call(null, { method: "GET", path: "/quota?device=x" })).status, 400);
});

test("a paid sheet: verified, drawn once, stored, acknowledged (never consumed); the same token again gets the stored sheet", async () => {
  purchases.set("PT1", { purchaseState: 0, consumptionState: 0 });
  const r = await paid({ product: "sheet_fluff", purchaseToken: "PT1" });
  assert.equal(r.status, 200);
  assert.deepEqual({ img: r.body.image, layout: r.body.layout, free: r.body.free_left }, { img: "Zm9v", layout: "12", free: undefined });
  assert.deepEqual(google.acked, ["PT1"]);
  assert.equal(env.SHEETS.m.size, 1);
  assert.ok(![...env.SHEETS.m.keys()][0].includes("PT1"), "the R2 key is a hash, not the token");
  purchases.set("PT1", { purchaseState: 0, consumptionState: 1 });   // Google now says consumed
  const again = await paid({ product: "sheet_fluff", purchaseToken: "PT1" });
  assert.equal(again.status, 200);
  assert.equal(again.body.image, "Zm9v");
  assert.equal(calls.length, 1, "drawn once");
  assert.deepEqual(google.acked, ["PT1"], "not acknowledged twice");
  assert.equal((await call(null, { method: "GET", path: "/quota?device=dev-aaaaaaaa" })).body.free_left, 3, "a paid sheet uses no free one");
});

test("an acknowledge that failed is retried when the stored sheet is fetched again", async () => {
  purchases.set("PT2", { purchaseState: 0, consumptionState: 0 });
  google.acknowledgePurchase = async () => { throw Object.assign(new Error("x"), { status: 503 }); };
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT2" })).status, 200);
  google.acknowledgePurchase = async (e, p, t) => { google.acked.push(t); return true; };
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT2" })).status, 200);
  assert.deepEqual(google.acked, ["PT2"]);
});

test("pending, cancelled, consumed or unknown tokens draw nothing; a pending one can come back later", async () => {
  purchases.set("PEND", { purchaseState: 2, consumptionState: 0 });
  assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: "PEND" })).body, { error: "pending" });
  purchases.set("PEND", { purchaseState: 0, consumptionState: 0 });
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PEND" })).status, 200);
  purchases.set("CANC", { purchaseState: 1, consumptionState: 0 });
  purchases.set("USED", { purchaseState: 0, consumptionState: 1 });
  for (const t of ["CANC", "USED", "NOPE"]) assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: t })).body, { error: "purchase" }, t);
  assert.equal(calls.length, 1);
});

test("product and style must match; a token is bound to its product", async () => {
  purchases.set("PT3", { purchaseState: 0, consumptionState: 0 });
  assert.equal((await paid({ product: "sheet_figure", purchaseToken: "PT3" })).status, 400, "figure product, fluff style");
  assert.equal((await paid({ product: "sheet_other", purchaseToken: "PT3" })).status, 400);
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT3" })).status, 200);
  assert.equal((await paid({ product: "sheet_figure", style: "figure", purchaseToken: "PT3" })).status, 400);
});

test("a model failure on a paid sheet: 502, not acknowledged, the same token draws on retry", async () => {
  purchases.set("PT4", { purchaseState: 0, consumptionState: 0 });
  env.callModel = async () => { throw Object.assign(new Error("x"), { sent: true }); };
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT4" })).status, 502);
  assert.deepEqual(google.acked, []);
  env.callModel = async job => { calls.push(job); return { mime: "image/webp", data: "Zm9v" }; };
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT4" })).status, 200);
  assert.deepEqual(google.acked, ["PT4"]);
});

test("a second request while the first still draws gets 409 busy", async () => {
  purchases.set("PT5", { purchaseState: 0, consumptionState: 0 });
  let release;
  env.callModel = () => new Promise(res => { release = () => res({ mime: "image/webp", data: "Zm9v" }); });
  const first = paid({ product: "sheet_fluff", purchaseToken: "PT5" });
  await new Promise(r => setTimeout(r, 20));
  assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: "PT5" })).body, { error: "busy" });
  release();
  assert.equal((await first).status, 200);
});

test("/report stores a row; bad fields are refused", async () => {
  const rep = b => call(b, { path: "/report" });
  assert.deepEqual((await rep({ device: "dev-aaaaaaaa", entry: "e1", kind: "cat", style: "fluff", reason: "odd" })).body, { ok: true });
  assert.equal((await rep({ device: "dev-aaaaaaaa", entry: "e1", kind: "cat", style: "fluff", reason: "spam" })).status, 400);
  assert.equal((await rep({ device: "x", entry: "e1", kind: "cat", style: "fluff", reason: "odd" })).status, 400);
  assert.equal(sqlite.prepare("SELECT COUNT(*) n FROM reports").get().n, 1);
});

test("the dev token still draws sheets and previews with no integrity at all", async () => {
  delete env.google;
  assert.equal((await sheet()).status, 200);
  assert.equal((await call(ok(), { headers: { "x-app": "catchpet", "x-purchase": "tok-123" } })).status, 200);
});

// ---------- review round 1 (2026-11-16): H1, M1-M4, L2-L4 + security review ----------

test("H1: parallel free requests cannot draw more than FREE_SHEETS", async () => {
  let release; const gate = new Promise(r => { release = r; });
  env.callModel = async job => { calls.push(job); await gate; return { mime: "image/webp", data: "Zm9v" }; };
  // six different pets at once: each integrity token carries its own request's hash
  google.decodeIntegrity = async (e, tok) => ({ ...verdict(), requestDetails: { ...verdict().requestDetails, requestHash: tok } });
  const one = async i => { const b = sheetBody({ layout: "12", entry: `e${i}` }); return call(b, { path: "/sheet", headers: { ...APP, "x-integrity": await requestHash("/sheet", b.device, JSON.stringify(b)) } }); };
  const all = Promise.all(Array.from({ length: 6 }, (_, i) => one(i)));
  await new Promise(r => setTimeout(r, 50));
  release();
  const rs = await all;
  assert.equal(rs.filter(r => r.status === 200).length, 3);
  assert.equal(rs.filter(r => r.body.error === "free").length, 3);
  assert.equal(calls.length, 3);
});

test("security: free sheets also stop per IP and for everyone a day", async () => {
  env.FREE_IP_DAY = "4"; env.FREE_ALL_DAY = "100";
  for (const d of ["dev-aaaaaaa1", "dev-aaaaaaa2"]) for (let i = 0; i < 2; i++) assert.equal((await paid({ device: d, entry: `e${i}` })).status, 200);
  assert.equal((await paid({ device: "dev-aaaaaaa3" })).body.error, "all", "5th free sheet from one network");
  env.FREE_IP_DAY = "100"; env.FREE_ALL_DAY = "5";
  assert.equal((await paid({ device: "dev-aaaaaaa4" })).status, 200);
  assert.equal((await paid({ device: "dev-aaaaaaa5" })).body.error, "all", "6th free sheet today for everyone");
});

test("M1: a taken-over or failed row is checked with Google again before drawing", async () => {
  purchases.set("PT6", { purchaseState: 0, consumptionState: 0 });
  env.callModel = async () => { throw Object.assign(new Error("x"), { sent: true }); };
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT6" })).status, 502);
  purchases.set("PT6", { purchaseState: 1, consumptionState: 0 });   // refunded meanwhile
  env.callModel = async job => { calls.push(job); return { mime: "image/webp", data: "Zm9v" }; };
  assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: "PT6" })).body, { error: "purchase" });
  assert.equal(calls.length, 0);
});

test("M2: a Google outage is a retryable 503, only 400/404/410 mean a bad purchase", async () => {
  purchases.set("PT7", { purchaseState: 0, consumptionState: 0 });
  for (const st of [500, 503, 429, 401, 403]) {
    google.getPurchase = async () => { throw Object.assign(new Error("x"), { status: st }); };
    assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: "PT7" })).body, { error: "busy" }, String(st));
  }
  google.getPurchase = async () => { throw Object.assign(new Error("x"), { status: 410 }); };
  assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: "PT7" })).body, { error: "purchase" });
  google.getPurchase = async (e, p, t) => purchases.get(t);
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT7" })).status, 200, "the token was not burned");
  google.decodeIntegrity = async () => { throw Object.assign(new Error("x"), { status: 503 }); };
  assert.deepEqual((await call(ok())).body, { error: "busy" });
  google.decodeIntegrity = async () => { throw Object.assign(new Error("x"), { status: 400 }); };
  assert.deepEqual((await call(ok())).body, { error: "integrity" });
});

test("M3: paid sheets have their own ceiling, so free testers cannot block buyers", async () => {
  env.MONTH_CENTS = "8";
  assert.equal((await paid()).status, 200);                       // free sheet: public 8
  assert.equal((await paid({ device: "dev-bbbbbbbb" })).body.error, "month");
  purchases.set("PT8", { purchaseState: 0, consumptionState: 0 });
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT8" })).status, 200);
  assert.equal(counts.m.get("paidusd|2026-11"), 8);
  env.MONTH_CENTS = "0";
  purchases.set("PT9", { purchaseState: 0, consumptionState: 0 });
  assert.equal((await paid({ product: "sheet_fluff", purchaseToken: "PT9" })).body.error, "off", "the master switch still stops it");
});

test("M4: a failed R2 write still hands over the drawn sheet and acknowledges", async () => {
  purchases.set("PT10", { purchaseState: 0, consumptionState: 0 });
  env.SHEETS.put = async () => { throw new Error("r2 down"); };
  const r = await paid({ product: "sheet_fluff", purchaseToken: "PT10" });
  assert.equal(r.status, 200);
  assert.equal(r.body.image, "Zm9v");
  assert.deepEqual(google.acked, ["PT10"]);
});

test("L2: reports stop at 20 a device a day", async () => {
  const rep = () => call({ device: "dev-aaaaaaaa", entry: "e1", kind: "cat", style: "fluff", reason: "odd" }, { path: "/report" });
  for (let i = 0; i < 20; i++) assert.equal((await rep()).status, 200);
  assert.equal((await rep()).status, 429);
});

const died = async (token = null) => {   // the row of a Worker that died mid-draw, 2 minutes ago
  const t = token || sqlite.prepare("SELECT token FROM purchases WHERE token LIKE 'free:%'").get().token;
  sqlite.prepare("UPDATE purchases SET state = 'drawing', at = ? WHERE token = ?").run(Date.now() - 120_000, t);
  env.SHEETS.m.clear();
};
const failing = e => { env.callModel = async j => { calls.push(j); throw Object.assign(new Error("x"), { sent: true, ...e }); }; };
const drawing = () => { env.callModel = async j => { calls.push(j); return { mime: "image/webp", data: "Zm9v" }; }; };

test("a refused free sheet never costs the free one; the 4th today waits for tomorrow before OpenAI is asked", async () => {
  // previews refused before it do not count against it
  failing({ rejected: true, unbilled: true });
  for (let i = 0; i < 4; i++) await call(ok());
  for (let i = 0; i < 3; i++) {
    const r = await paid({ entry: `e${i}` });
    assert.equal(r.status, 422); assert.deepEqual(r.body, { error: "refused", back: true });
    assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 3);
  }
  const n = calls.length;
  const r = await paid({ entry: "e4" });
  assert.equal(r.status, 429); assert.deepEqual(r.body, { error: "later" });
  assert.equal(calls.length, n, "not sent to OpenAI");
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 3);
  drawing();
  assert.equal((await call(sheetBody({ layout: "12", entry: "e4" }), { path: "/sheet", day: "2026-11-12" })).status, 200, "tomorrow it is drawn");
});

test("a billed empty answer hands the free sheet back 3 times a day; OpenAI's own failures always", async () => {
  failing({ billed: true });
  for (let i = 0; i < 4; i++) assert.equal((await paid()).status, 502);
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2);
  failing({});
  for (let i = 0; i < 5; i++) assert.equal((await paid()).status, 502);
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2);
});

test("security: IPv6 addresses count per /64 network", async () => {
  env.FREE_IP_DAY = "2";
  const from = (ip, device) => call(sheetBody({ layout: "12", device }), { path: "/sheet", headers: { ...APP, "cf-connecting-ip": ip } });
  assert.equal((await from("2001:db8:1:2:aaaa::1", "dev-v6aaaaa1")).status, 200);
  assert.equal((await from("2001:db8:1:2:bbbb::9", "dev-v6aaaaa2")).status, 200);
  assert.equal((await from("2001:db8:1:2:cccc::5", "dev-v6aaaaa3")).body.error, "all");
  assert.equal((await from("2001:db8:1:3::5", "dev-v6aaaaa4")).status, 200, "another /64");
});

test("ipKey expands IPv6 before cutting the /64; junk shares one bucket", async () => {
  const { ipKey } = await import("../src/index.js");
  const k = ipKey("2001:db8:0:0:1::5");
  assert.equal(k, "2001:db8:0:0::/64");
  for (const ip of ["2001:db8::5", "2001:db8::2:5", "2001:DB8:0:0:ffff::", "2001:0db8:0000:0000::1", "2001:db8::1.2.3.4"]) assert.equal(ipKey(ip), k, ip);
  assert.equal(ipKey("2001:db8:0:1::5"), "2001:db8:0:1::/64");
  assert.equal(ipKey("203.0.113.7"), "203.0.113.7");
  for (const bad of ["1:2:3:4:5:6:7:8:9", "2001::db8::1", "zz::1", "", null]) assert.equal(ipKey(bad), "?", String(bad));
});

test("a counter failure answers busy 503, never 'your free ones are gone' (review 11-19)", async () => {
  ledger.takeFree = async () => { throw new Error("D1 down"); };
  const pv = await call(ok());
  assert.equal(pv.status, 503); assert.equal(pv.body.error, "busy");
  const sh = await paid();
  assert.equal(sh.status, 503); assert.equal(sh.body.error, "busy");
  assert.equal(calls.length, 0, "no model call");
});

// ---------- 11-28: both sheets in one request, the AI card line ----------

const both = (extra = {}, headers = APP) => paid({ style: "both", ...extra }, headers);

test("both (free): one request draws fluff and figure, uses ONE free sheet, reserves both costs", async () => {
  const r = await both();
  assert.equal(r.status, 200);
  assert.deepEqual(Object.keys(r.body.sheets), ["fluff", "figure"]);
  assert.deepEqual(r.body.sheets.fluff, { mime: "image/webp", image: "Zm9v" });
  assert.equal(r.body.free_left, 2, "one free sheet for both");
  assert.equal(r.body.layout, "12");
  assert.deepEqual(calls.map(c => c.ref), [true, false], "fluff with the style picture, figure without");
  assert.equal(counts.m.get("usd|2026-11"), 16);
});

test("both: each style draws from its own chosen preview", async () => {
  await both({ looks: { fluff: "Zmx1ZmY=", figure: "ZmlndXJl" } });
  assert.deepEqual(calls.map(c => c.look), ["Zmx1ZmY=", "ZmlndXJl"]);
  calls.length = 0;
  await both({ entry: "e2", looks: { fluff: "Zmx1ZmY=" } });
  assert.deepEqual(calls.map(c => c.look), ["Zmx1ZmY=", undefined], "no figure preview: drawn from the photo");
});

test("both (free): a failed half hands the free one back; the retry draws only the missing half", async () => {
  const half = err => async job => { calls.push(job); if (!job.ref) throw Object.assign(new Error("x"), { sent: true, ...err }); return { mime: "image/webp", data: "Zm9v" }; };
  env.callModel = half({});
  assert.equal((await both()).status, 502);
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 3);
  assert.equal(calls.length, 2);
  env.callModel = async job => { calls.push(job); return { mime: "image/webp", data: "Zmln" }; };
  const r = await both();
  assert.equal(r.status, 200);
  assert.equal(calls.length, 3, "the drawn fur-ball was kept");
  assert.deepEqual([r.body.sheets.fluff.image, r.body.sheets.figure.image], ["Zm9v", "Zmln"]);
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2, "one free sheet in all");
  assert.equal((await paid({ style: "bad" })).status, 400);
});

test("both (paid): sheet_both draws both, stores two parts, acknowledges once; the token again gets both stored", async () => {
  purchases.set("PB1", { purchaseState: 0, consumptionState: 0 });
  assert.equal((await both({ product: "sheet_fluff", purchaseToken: "PB1" })).status, 400, "a single product cannot buy both");
  const r = await both({ product: "sheet_both", purchaseToken: "PB1" });
  assert.equal(r.status, 200);
  assert.deepEqual(Object.keys(r.body.sheets), ["fluff", "figure"]);
  assert.equal(r.body.free_left, undefined);
  assert.deepEqual([...env.SHEETS.m.keys()].map(k => k.split(".")[1]), ["fluff", "figure"]);
  assert.deepEqual(google.acked, ["PB1"]);
  assert.equal(counts.m.get("paidusd|2026-11"), 16);
  const again = await both({ product: "sheet_both", purchaseToken: "PB1" });
  assert.equal(again.status, 200);
  assert.deepEqual(again.body.sheets.figure, { mime: "image/webp", image: "Zm9v" });
  assert.equal(calls.length, 2, "drawn once");
  assert.equal((await paid({ product: "sheet_both", purchaseToken: "PB1" })).status, 400, "a both token is not a fluff sheet");
});

test("both (paid): one half failing is not acknowledged; the retry draws only the missing half", async () => {
  purchases.set("PB2", { purchaseState: 0, consumptionState: 0 });
  env.callModel = async job => { calls.push(job); if (!job.ref) throw Object.assign(new Error("x"), { sent: true }); return { mime: "image/webp", data: "Zm9v" }; };
  assert.equal((await both({ product: "sheet_both", purchaseToken: "PB2" })).status, 502);
  assert.deepEqual(google.acked, []);
  env.callModel = async job => { calls.push(job); return { mime: "image/webp", data: "Zmln" }; };
  const r = await both({ product: "sheet_both", purchaseToken: "PB2" });
  assert.equal(r.status, 200);
  assert.equal(calls.length, 3, "2 first, then the figure only");
  assert.equal(calls[2].ref, false);
  assert.deepEqual({ fl: r.body.sheets.fluff.image, fi: r.body.sheets.figure.image }, { fl: "Zm9v", fi: "Zmln" });
  assert.deepEqual(google.acked, ["PB2"]);
});

test("both (dev): draws both, no limits", async () => {
  const r = await sheet(sheetBody({ style: "both" }));
  assert.equal(r.status, 200);
  assert.equal(calls.length, 2);
  assert.equal(counts.m.get("devusd|2026-11"), 16);
});

test("cardLine: trims, cuts to 34 characters, keeps two tags of at most 8, refuses what is not a card", async () => {
  const { cardLine } = await import("../src/index.js");
  assert.deepEqual(cardLine({ line: " \"소파 구석에서\n동그랗게 자다 뽑힘.\" ", tags: ["#잠꾸러기", "말랑함", "셋째"] }),
    { line: "소파 구석에서 동그랗게 자다 뽑힘.", tags: ["잠꾸러기", "말랑함"] });
  const long = cardLine({ line: "가".repeat(50), tags: ["아주아주아주긴성격태그", "둘"] });
  assert.equal(long.line.length, 34);
  assert.equal(long.tags[0].length, 8);
  for (const bad of [null, {}, { line: "", tags: ["a", "b"] }, { line: "x", tags: ["a"] }, { line: "x", tags: ["a", " "] }, { line: 3, tags: ["a", "b"] }])
    assert.equal(cardLine(bad), null, JSON.stringify(bad));
});

const cardBody = (extra = {}) => ({ kind: "cat", device: "dev-aaaaaaaa", image: "/9j/" + "A".repeat(100), ...extra });
const cardCall = (b = cardBody(), headers = APP) => call(b, { path: "/card", headers });

test("/card: returns {line, tags}, integrity first, 1 cent on its own month ceiling", async () => {
  const seen = [];
  env.callCard = async job => { seen.push(job); return { line: "창틀에서 비둘기 감시하다 뽑힘", tags: ["경비대장", "새멍"] }; };
  assert.equal((await cardCall(cardBody(), { "x-app": "catchpet" })).status, 403);
  const r = await cardCall();
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { line: "창틀에서 비둘기 감시하다 뽑힘", tags: ["경비대장", "새멍"] });
  assert.deepEqual(seen.map(j => j.kind), ["cat"]);
  assert.equal(counts.m.get("cardusd|2026-11"), 1);
  assert.equal(counts.m.get("usd|2026-11"), undefined, "the public month is untouched");
  assert.equal(calls.length, 0, "no image call");
  for (const b of [cardBody({ kind: "dragon" }), cardBody({ device: "x" }), cardBody({ image: "A".repeat(300_001) }), cardBody({ image: "<x>" })])
    assert.equal((await cardCall(b)).status, 400);
  env.CARD_MONTH_CENTS = "1";
  assert.deepEqual((await cardCall()).body, { error: "off" }, "the card ceiling is full");
  assert.equal(await ledger.freeLeft("pv:dev-aaaaaaaa", 5), 5);
  assert.equal((await call(ok())).status, 200, "previews still draw");
  env.CARD_MONTH_CENTS = "100"; env.MONTH_CENTS = "0";
  assert.deepEqual((await cardCall()).body, { error: "off" }, "the master switch stops cards too");
});

test("/card: one network stops at CARD_IP_DAY a day, whatever device ids it makes up; refused slots go back", async () => {
  env.CARD_IP_DAY = "2";
  env.callCard = async () => ({ line: "a", tags: ["b", "c"] });
  const from = (ip, device) => call(cardBody({ device }), { path: "/card", headers: { ...APP, "cf-connecting-ip": ip } });
  assert.equal((await from("203.0.113.7", "dev-ipcard01")).status, 200);
  assert.equal((await from("203.0.113.7", "dev-ipcard02")).status, 200);
  assert.deepEqual((await from("203.0.113.7", "dev-ipcard03")).body, { error: "all" });
  assert.equal(counts.m.get("2026-11-11|card:dev-ipcard03"), undefined, "the device slot was never taken");
  assert.equal(counts.m.get("2026-11-11|cardall"), 2, "the refused call gave the site slot back");
  assert.equal((await from("2001:db8:1:2::1", "dev-ipcard04")).status, 200, "another network");
});

test("/card: CARD_DAY a device; a failed call is 502 and gives the slot back unless refused or billed", async () => {
  env.CARD_DAY = "2";
  env.callCard = async () => { throw Object.assign(new Error("x"), { sent: true }); };
  assert.deepEqual((await cardCall()).body, { error: "model" });
  env.callCard = async () => ({ line: "a", tags: ["b", "c"] });
  assert.equal((await cardCall()).status, 200);
  env.callCard = async () => { throw Object.assign(new Error("x"), { sent: true, billed: true }); };
  assert.equal((await cardCall()).status, 502);
  env.callCard = async () => ({ line: "a", tags: ["b", "c"] });
  assert.deepEqual((await cardCall()).body, { error: "device" });
  assert.equal((await cardCall(cardBody({ device: "dev-bbbbbbbb" }))).status, 200);
  env.CARD_ALL_DAY = "0";
  assert.deepEqual((await cardCall(cardBody({ device: "dev-cccccccc" }))).body, { error: "all" });
  const dev = await call(cardBody(), { path: "/card", headers: { "x-app": "catchpet", "x-purchase": "tok-123" } });
  assert.equal(dev.status, 200, "the dev app has no day limits");
});

test("callCard posts to the Responses API with a small image and a JSON schema; bad answers are billed failures", async () => {
  const { callCard } = await import("../src/index.js");
  const answer = obj => reply(200, { output: [{ type: "reasoning" }, { type: "message", content: [{ type: "output_text", text: JSON.stringify(obj) }] }] });
  fakeFetch(answer({ line: "침대 위에서 웃다 뽑힘", tags: ["해맑음", "혀빼꼼"] }));
  assert.deepEqual(await callCard({ kind: "person+dog", image: "/9j/AAAA" }, { OPENAI_KEY: "sk-x" }), { line: "침대 위에서 웃다 뽑힘", tags: ["해맑음", "혀빼꼼"] });
  assert.equal(sent[0].url, "https://api.openai.com/v1/responses");
  const body = JSON.parse(sent[0].init.body);
  assert.equal(body.model, "gpt-5.4-mini");
  assert.equal(body.text.format.type, "json_schema");
  assert.equal(body.input[1].content[0].text, "종류: 사람 + 강아지");
  assert.deepEqual({ d: body.input[1].content[1].detail, u: body.input[1].content[1].image_url.slice(0, 23) }, { d: "low", u: "data:image/jpeg;base64," });
  fakeFetch(answer({ line: "x", tags: [] }));
  await assert.rejects(callCard({ kind: "cat", image: "AAAA" }, { OPENAI_KEY: "k" }), e => e.sent && e.billed);
  fakeFetch(reply(400, { error: { code: "invalid_image" } }));
  await assert.rejects(callCard({ kind: "cat", image: "AAAA" }, { OPENAI_KEY: "k" }), e => e.sent && e.rejected);
});

test("H3: a done token whose stored part expired draws that part again; consumed meanwhile -> 402, not 409 forever", async () => {
  purchases.set("PB7", { purchaseState: 0, consumptionState: 0 });
  assert.equal((await both({ product: "sheet_both", purchaseToken: "PB7" })).status, 200);
  const gone = [...env.SHEETS.m.keys()].find(k => k.endsWith(".figure"));
  env.SHEETS.m.delete(gone);
  const r = await both({ product: "sheet_both", purchaseToken: "PB7" });
  assert.equal(r.status, 200);
  assert.equal(calls.length, 3, "only the missing figure is drawn again");
  env.SHEETS.m.delete(gone);
  purchases.set("PB7", { purchaseState: 0, consumptionState: 1 });   // the app consumed it
  assert.deepEqual((await both({ product: "sheet_both", purchaseToken: "PB7" })).body, { error: "purchase" });
  assert.equal(calls.length, 3);
});

test("M2: another phone's token draws nothing and gets no stored sheet", async () => {
  purchases.set("PB8", { purchaseState: 0, consumptionState: 0, obfuscatedExternalAccountId: "dev-bbbbbbbb" });
  assert.deepEqual((await both({ product: "sheet_both", purchaseToken: "PB8" })).body, { error: "purchase" });
  purchases.set("PB9", { purchaseState: 0, consumptionState: 0, obfuscatedExternalAccountId: "dev-aaaaaaaa" });
  assert.equal((await both({ product: "sheet_both", purchaseToken: "PB9" })).status, 200);
  assert.equal((await both({ product: "sheet_both", purchaseToken: "PB9", device: "dev-bbbbbbbb" })).status, 402);
  assert.equal(calls.length, 2);
});

// ---------- r61 (2026-12-28): whose fault it was, free sheets kept a day, the month's numbers ----------

test("callOpenAI tells a refused picture from our own trouble (429, 401, billing) and from an outage", async () => {
  const err = async (status, error) => { fakeFetch(reply(status, { error }), reply(status, { error })); try { await callOpenAI(job(), { OPENAI_KEY: "k" }); } catch (e) { return [!!e.rejected, !!e.ours, !!e.unbilled]; } };
  assert.deepEqual(await err(400, { code: "moderation_blocked", type: "image_generation_user_error" }), [true, false, true]);
  assert.deepEqual(await err(400, { code: "invalid_image" }), [true, false, true]);
  // the type alone says nothing: a billing limit was reported with it, and a purchase refused for good locks buying for 3 days
  assert.deepEqual(await err(400, { code: null, type: "image_generation_user_error" }), [false, true, true]);
  assert.deepEqual(await err(400, { code: "billing_hard_limit_reached", type: "image_generation_user_error" }), [false, true, true]);
  assert.deepEqual(await err(400, { code: "content_policy_violation" }), [true, false, true]);
  for (const [st, e] of [[429, { code: "insufficient_quota" }], [429, { code: "rate_limit_exceeded" }], [401, { code: "invalid_api_key" }], [403, {}], [400, { code: "billing_hard_limit_reached" }], [400, { code: "unknown_parameter" }]])
    assert.deepEqual(await err(st, e), [false, true, true], `${st} ${e.code}`);
  assert.deepEqual(await err(503, {}), [false, false, true]);
});

test("nothing is sold while the switch is off", async () => {
  env.MONTH_CENTS = "0";
  assert.equal((await call(null, { method: "GET", path: "/quota?device=dev-aaaaaaaa" })).body.paid_open, false);
});

test("our own OpenAI trouble (429) costs the player nothing, preview or free sheet, however often", async () => {
  delete env.callModel;
  for (let i = 0; i < 6; i++) {
    fakeFetch(reply(429, { error: { code: "insufficient_quota" } }));
    const r = await call(ok({ style: "figure" }));
    assert.equal(r.status, 502); assert.equal(r.body.error, "model");
    fakeFetch(reply(429, { error: { code: "insufficient_quota" } }));
    assert.equal((await paid({ style: "figure" })).status, 502);
  }
  assert.equal(await ledger.freeLeft("pv:dev-aaaaaaaa", 5), 5);
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 3);
  assert.equal(counts.m.get("usd|2026-11"), 0);
  assert.equal(counts.m.get("2026-11-11|all"), 0);
  assert.equal(counts.m.get("2026-11-11|ours"), 12, "counted for the operator's alert");
});

test("a refused purchase is final: 402 refused, never drawn or acknowledged again (vc713 reads any 402 as final)", async () => {
  purchases.set("PR1", { purchaseState: 0, consumptionState: 0 });
  env.callModel = async j => { calls.push(j); throw Object.assign(new Error("x"), { sent: true, rejected: true, unbilled: true }); };
  const first = await both({ product: "sheet_both", purchaseToken: "PR1" });
  assert.equal(first.status, 402); assert.deepEqual(first.body, { error: "refused" });
  const n = calls.length;
  assert.deepEqual((await both({ product: "sheet_both", purchaseToken: "PR1" })).body, { error: "refused" });
  assert.equal(calls.length, n, "not sent to OpenAI again");
  assert.deepEqual(google.acked, [], "unacknowledged: Play refunds it in 3 days");
});

test("our trouble on a purchase stays retryable", async () => {
  purchases.set("PR2", { purchaseState: 0, consumptionState: 0 });
  env.callModel = async () => { throw Object.assign(new Error("x"), { sent: true, ours: true, unbilled: true }); };
  assert.equal((await both({ product: "sheet_both", purchaseToken: "PR2" })).status, 502);
  env.callModel = async j => { calls.push(j); return { mime: "image/webp", data: "Zm9v" }; };
  assert.equal((await both({ product: "sheet_both", purchaseToken: "PR2" })).status, 200);
});

test("a free sheet whose answer was lost: the same request gets the stored one, drawn once, counted once", async () => {
  assert.equal((await both()).status, 200);
  const again = await both({ looks: { fluff: "Zmx1ZmY=" } });
  assert.equal(again.status, 200);
  assert.deepEqual(again.body.sheets.figure, { mime: "image/webp", image: "Zm9v" });
  assert.equal(again.body.free_left, 2);
  assert.equal(calls.length, 2, "drawn once");
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2, "counted once");
  assert.equal(counts.m.get("2026-11-11|freeall"), 1);
  assert.equal((await both({ image: PNG + "AAAA" })).body.free_left, 1, "another picture under the same entry id is another pet");
  env.FREE_SHEETS = "0";
  assert.equal((await both()).status, 200, "still handed over when no free ones are left");
});

test("two identical free requests at once: one draws, the other hears busy; then both get it", async () => {
  let release; const gate = new Promise(r => { release = r; });
  env.callModel = async j => { calls.push(j); await gate; return { mime: "image/webp", data: "Zm9v" }; };
  const first = both();
  await new Promise(r => setTimeout(r, 20));
  const second = await both();
  assert.equal(second.status, 409); assert.deepEqual(second.body, { error: "busy" });
  release();
  assert.equal((await first).status, 200);
  assert.equal((await both()).status, 200);
  assert.equal(calls.length, 2);
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2);
});

test("a free draw whose Worker died is taken over without counting again, 3 times a day; then it keeps its place", async () => {
  await both();
  for (let i = 0; i < 3; i++) { await died(); assert.equal((await both()).status, 200, `take-over ${i}`); }
  assert.equal(calls.length, 8);
  await died();
  for (let i = 0; i < 2; i++) assert.deepEqual((await both()).body, { error: "later" }, "said at once, not after 90 s of busy");
  assert.equal(calls.length, 8, "a phone cannot drain the month by closing the app");
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2, "its free one is still held");
  const b = sheetBody({ layout: "12", style: "both" });
  assert.equal((await call(b, { path: "/sheet", day: "2026-11-12" })).status, 200, "tomorrow it is drawn");
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2, "and was counted once");
});

test("a paid draw whose Worker died is taken over after 90 s, 3 times a day a token; a failed one is not counted", async () => {
  purchases.set("PD1", { purchaseState: 0, consumptionState: 0 });
  const buy = (day = "2026-11-11") => call(sheetBody({ layout: "12", style: "both", product: "sheet_both", purchaseToken: "PD1" }), { path: "/sheet", day });
  failing({});
  for (let i = 0; i < 5; i++) assert.equal((await buy()).status, 502, "a failed try is not a dead one");
  drawing();
  assert.equal((await buy()).status, 200);
  for (let i = 0; i < 3; i++) { await died("PD1"); assert.equal((await buy()).status, 200); }
  await died("PD1");
  const n = calls.length;
  const r = await buy();
  assert.equal(r.status, 429); assert.deepEqual(r.body, { error: "later" });
  assert.equal(calls.length, n);
  assert.equal((await buy("2026-11-12")).status, 200);
});

test("pictures all stored but the row left dead: answered from storage, however often, not counted as a take-over", async () => {
  // the Worker died between storing the pictures and closing the row
  const dead = token => sqlite.prepare("UPDATE purchases SET state = 'drawing', at = 0, sheet_key = NULL WHERE token = ? OR (? = '' AND token LIKE 'free:%')").run(token, token);
  purchases.set("PD2", { purchaseState: 0, consumptionState: 0 });
  const buy = () => paid({ style: "both", product: "sheet_both", purchaseToken: "PD2" });
  for (const [ask, token] of [[both, ""], [buy, "PD2"]]) {
    assert.equal((await ask()).status, 200);
    const n = calls.length;
    for (let i = 0; i < 5; i++) { dead(token); assert.equal((await ask()).status, 200, `${token || "free"} ${i}`); }
    assert.equal(calls.length, n, "nothing drawn");
  }
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2, "counted once");
  for (let i = 0; i < 3; i++) await counts.take("2026-11-11|refused:dev-aaaaaaaa", 1e9);
  dead("");
  assert.equal((await both()).status, 200, "a day of refused pictures does not hold back a finished one");
  dead("PD2"); purchases.set("PD2", { purchaseState: 1, consumptionState: 0 });
  assert.deepEqual((await buy()).body, { error: "purchase" }, "refunded in between: Google is still asked");
});

test("a live paid draw beats: a second request hears busy, however long it takes", async t => {
  t.mock.timers.enable({ apis: ["setInterval", "Date"], now: Date.now() });
  purchases.set("PL1", { purchaseState: 0, consumptionState: 0 });
  let release;
  env.callModel = () => new Promise(res => { release = () => res({ mime: "image/webp", data: "Zm9v" }); });
  const first = paid({ product: "sheet_fluff", purchaseToken: "PL1" });
  while (!release) await new Promise(r => setImmediate(r));
  for (let i = 0; i < 12; i++) { t.mock.timers.tick(20_000); await new Promise(r => setImmediate(r)); }
  assert.deepEqual((await paid({ product: "sheet_fluff", purchaseToken: "PL1" })).body, { error: "busy" }, "4 minutes in");
  release();
  assert.equal((await first).status, 200);
});

test("a stored free sheet older than a day is drawn again without counting, within the 3 a day", async () => {
  await both();
  const get = env.SHEETS.get;
  env.SHEETS.get = async k => { const o = await get(k); return o && { ...o, uploaded: new Date(Date.now() - 25 * 3600e3) }; };
  env.FREE_SHEETS = "1";   // its only one is used: a new request would be refused
  for (let i = 0; i < 3; i++) assert.equal((await both()).status, 200);
  assert.equal(calls.length, 8);
  assert.deepEqual((await both()).body, { error: "later" });
  env.FREE_SHEETS = "3";
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 3), 2, "one in all");
});

test("a free pet handed over once is not handed back when its redraw a day later fails", async () => {
  await both();
  const get = env.SHEETS.get, draw = env.callModel;
  env.SHEETS.get = async k => { const o = await get(k); return o && { ...o, uploaded: new Date(Date.now() - 25 * 3600e3) }; };
  env.FREE_SHEETS = "1";
  env.callModel = async () => { throw Object.assign(new Error("model HTTP 500"), { sent: true, unbilled: true }); };
  const r = await both();
  assert.deepEqual([r.status, r.body], [429, { error: "later" }], "not final: the app keeps its request");
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 1), 0);
  env.callModel = draw;
  assert.equal((await both()).status, 200, "the next try draws it");
  assert.equal(await ledger.freeLeft("dev-aaaaaaaa", 1), 0);
});

test("an integrity token that got old on the way is asked again, never a final 403", async () => {
  const google = env.google;
  env.google = { ...google, decodeIntegrity: async (...a) => { const v = await google.decodeIntegrity(...a); return { ...v, requestDetails: { ...v.requestDetails, timestampMillis: String(Date.now() - 301_000) } }; } };
  const r = await both();
  assert.deepEqual([r.status, r.body], [503, { error: "busy" }]);
  assert.equal(calls.length, 0);
});

test("the free caps refuse before anything is kept: tomorrow the same request draws", async () => {
  env.FREE_ALL_DAY = "0";
  assert.equal((await both()).body.error, "all");
  env.FREE_ALL_DAY = "60";
  assert.equal((await both()).status, 200);
});

test("/quota says when the month's free pictures are gone; /usage gives the operator's alert its numbers", async () => {
  env.MONTH_CENTS = "20"; env.PAID_MONTH_CENTS = "50";
  await both();   // 16
  const quota = async () => (await call(null, { method: "GET", path: "/quota?device=dev-aaaaaaaa" })).body;
  assert.equal((await quota()).month_open, false, "16 + 16 > 20");
  assert.equal((await quota()).paid_open, true);
  counts.m.set("paidusd|2026-11", 40);
  assert.equal((await quota()).paid_open, false, "40 + 16 > 50: said before anyone pays");
  counts.m.delete("paidusd|2026-11");
  counts.m.set("2026-11-11|ours", 3);
  const u = await call(null, { method: "GET", path: "/usage", headers: {} });
  assert.equal(u.status, 200, "no app header: ai-hub's poller reads it");
  assert.deepEqual(u.body, { month: "2026-11", day: "2026-11-11", spentCents: 16, capCents: 20, capHit: true, paidCents: 0, paidCapCents: 50, cardCents: 0, cardCapCents: 300, openaiTrouble: 3, integrityToday: 1, google429: 0, reportsToday: 0, reportsYesterday: 0 });
});

test("/report takes the card line too", async () => {
  assert.equal((await call({ device: "dev-aaaaaaaa", entry: "e1-ab12c", kind: "cat", style: "card", reason: "odd" }, { path: "/report" })).status, 200);
  assert.equal((await call(ok({ style: "card" }))).status, 400, "not a picture style");
});

test("/report is capped per network, whatever device id is made up", async () => {
  const st = [];
  for (let i = 0; i < 31; i++) st.push((await call({ device: `dev-net${String(i).padStart(5, "0")}`, entry: "e1", kind: "cat", style: "fluff", reason: "odd" }, { path: "/report" })).status);
  assert.deepEqual([st.filter(x => x === 200).length, st.at(-1)], [30, 429]);
});
