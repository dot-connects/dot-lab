import { test, beforeEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { Ledger } from "../src/ledger.js";
import worker from "../src/index.js";

let sqlite, led;
const d1 = db => ({ prepare: sql => ({ bind: (...a) => ({
  first: async () => db.prepare(sql).get(...a) ?? null,
  run: async () => db.prepare(sql).run(...a),
}) }) });

beforeEach(() => {
  sqlite = new DatabaseSync(":memory:");
  sqlite.exec(readFileSync(new URL("../schema.sql", import.meta.url), "utf8"));
  led = new Ledger(d1(sqlite));
});

test("a fresh token is new, the same token while drawing is busy", async () => {
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 1000), { go: "new" });
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 2000), { go: "busy" });
});

test("finish -> cached with key and layout; markConsumed shows up", async () => {
  await led.claim("T", "sheet_fluff", "dev-a", 1000);
  await led.finish("T", "sheet/abc.webp", "12");
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 5000), { go: "cached", key: "sheet/abc.webp", layout: "12", consumed: 0, device: "dev-a" });
  await led.markConsumed("T");
  assert.equal((await led.claim("T", "sheet_fluff", "dev-a", 6000)).consumed, 1);
});

test("fail -> the next claim draws again", async () => {
  await led.claim("T", "sheet_fluff", "dev-a", 1000);
  await led.fail("T");
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 2000), { go: "draw" });
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 3000), { go: "busy" }, "and is drawing again");
});

test("a drawing row without a beat for 90 seconds is taken over (a Worker died mid-draw)", async () => {
  await led.claim("T", "sheet_fluff", "dev-a", 1000);
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 1000 + 89_000), { go: "busy" });
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 1000 + 91_000), { go: "draw", dead: true });
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 1000 + 92_000), { go: "busy" });
});

test("two claims racing on one fresh token: exactly one is new", async () => {
  const r = await Promise.all([led.claim("T", "sheet_fluff", "dev-a", 1000), led.claim("T", "sheet_fluff", "dev-b", 1000)]);
  assert.deepEqual(r.map(x => x.go).sort(), ["busy", "new"]);
});

test("a token is bound to its product: another product is refused", async () => {
  await led.claim("T", "sheet_fluff", "dev-a", 1000);
  await led.finish("T", "k", "12");
  assert.deepEqual(await led.claim("T", "sheet_figure", "dev-a", 2000), { go: "mismatch" });
});

test("forget frees a token Google refused", async () => {
  await led.claim("T", "sheet_fluff", "dev-a", 1000);
  await led.forget("T");
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 2000), { go: "new" });
});

test("free sheets count per device", async () => {
  assert.equal(await led.freeLeft("dev-a", 3), 3);
  await led.takeFree("dev-a", 3); await led.takeFree("dev-a", 3); await led.takeFree("dev-a", 3);
  assert.equal(await led.freeLeft("dev-a", 3), 0);
  assert.equal(await led.freeLeft("dev-b", 3), 3);
  assert.equal(await led.freeLeft("dev-a", 0), 0, "FREE_SHEETS 0 = none");
});

test("reports are stored", async () => {
  await led.report({ device: "dev-a", entry: "e1", kind: "cat", style: "fluff", reason: "odd" }, 7);
  assert.deepEqual({ ...sqlite.prepare("SELECT * FROM reports").get() },
    { at: 7, device: "dev-a", entry: "e1", kind: "cat", style: "fluff", reason: "odd" });
});

test("takeFree reserves atomically up to the total and giveFree hands one back", async () => {
  const got = await Promise.all(Array.from({ length: 5 }, () => led.takeFree("dev-a", 3)));
  assert.equal(got.filter(Boolean).length, 3);
  await led.giveFree("dev-a");
  assert.equal(await led.freeLeft("dev-a", 3), 1);
  assert.equal(await led.takeFree("dev-b", 0), false);
});

test("L3: a drawing row is taken over only after 90 s without a beat (a live draw beats every 20 s)", async () => {
  await led.claim("T", "sheet_fluff", "dev-a", 0);
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 89_000), { go: "busy" });
  assert.deepEqual(await led.claim("T", "sheet_fluff", "dev-a", 91_000), { go: "draw", dead: true });
});

test("redo turns a done row back into one the next claim draws (an R2 part expired)", async () => {
  await led.claim("T", "sheet_both", "dev-a", 1000);
  await led.finish("T", "sheet/abc", "12");
  await led.redo("T");
  assert.deepEqual(await led.claim("T", "sheet_both", "dev-a", 2000), { go: "draw", drawn: true });
});

test("a refused token stays refused; a beat keeps a short-stale draw alive; drop forgets any state", async () => {
  await led.claim("T", "sheet_both", "dev-a", 1000);
  await led.refuse("T");
  assert.deepEqual(await led.claim("T", "sheet_both", "dev-a", 9e9), { go: "refused" });
  await led.claim("F", "free_both", "dev-a", 1000);
  await led.beat("F", 80_000);
  assert.deepEqual(await led.claim("F", "free_both", "dev-a", 160_000), { go: "busy" });
  assert.deepEqual(await led.claim("F", "free_both", "dev-a", 171_000), { go: "draw", dead: true });
  await led.finish("F", "k", "12");
  await led.beat("F", 999_999);
  await led.drop("F");
  assert.deepEqual(await led.claim("F", "free_both", "dev-a", 1_000_000), { go: "new" });
});

test("the daily cron deletes day counters older than 3 days and nothing else", async () => {
  const keep = ["2026-12-29|all", "2026-12-26|ip:1.2.3.4", "usd|2026-11", "paidusd|2026-11", "pv:dev-a", "sheet|dev-a|e6", "sheetday|dev-a|2026-11-15"];
  const gone = ["2026-12-25|ip:1.2.3.4", "2026-12-25|freeip:1.2.3.4", "2026-11-15|dev-a"];
  for (const k of [...keep, ...gone]) sqlite.prepare("INSERT INTO counts (k, n) VALUES (?, 1)").run(k);
  await worker.scheduled({ scheduledTime: Date.parse("2026-12-28T19:00:00Z") }, { DB: d1(sqlite) });   // 04:00 KST on 12-29
  assert.deepEqual(sqlite.prepare("SELECT k FROM counts").all().map(r => r.k).sort(), keep.sort());
});
