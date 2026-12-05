// The room's expensive-if-wrong rules (plan-live.md): who is in the room, the count, replacement, caps, limits.
import { test } from "node:test";
import assert from "node:assert/strict";
import { makeRoom, cleanXZ, cleanLook, LOOK_DEFAULT, R_MAX, CODES, IPK_MAX } from "../src/room.js";

const sock = (who, ipk = "net1") => ({ a: { who, cc: "KR", ipk, mung: 60 } });
const msgs = (r, t) => r.out.filter(o => o.msg.t === t);
function join(room, s, now, extra = {}) { room.add(s, now); return room.step(s, { t: "hi", look: { c: 1, a: 2 }, x: 1, z: 2, ...extra }, now); }

test("hi joins: snap to me, join to others, n to all", () => {
  const room = makeRoom();
  const a = sock("aaaa0001"), b = sock("bbbb0002");
  join(room, a, 0);
  const r = join(room, b, 10);
  const snap = msgs(r, "snap")[0];
  assert.equal(snap.to, b); assert.equal(snap.msg.you, "bbbb0002"); assert.equal(snap.msg.n, 2);
  assert.deepEqual(snap.msg.ps.map(p => p.who), ["aaaa0001"]);
  assert.equal(msgs(r, "join")[0].to, "others");
  assert.equal(msgs(r, "n")[0].msg.n, 2);
});

test("a socket that never said hi is not counted and its messages are ignored", () => {
  const room = makeRoom(); const a = sock("aaaa0001");
  room.add(a, 0);
  assert.equal(room.n(), 0);
  assert.equal(room.step(a, { t: "st", x: 1, z: 1, tx: null, tz: null, p: "sit" }, 5).out.length, 0);
});

test("same who again: the old socket is replaced, and its late close removes no one", () => {
  const room = makeRoom();
  const old = sock("aaaa0001"), neu = sock("aaaa0001");
  join(room, old, 0); join(room, sock("bbbb0002"), 1);
  const r = join(room, neu, 100);
  assert.deepEqual(r.close.map(c => [c.sock === old, c.code]), [[true, CODES.replaced]]);
  assert.equal(room.n(), 2);
  assert.equal(msgs(r, "join").length, 0, "a replacement is not a new person");
  const late = room.drop(old);
  assert.equal(late.out.length, 0); assert.equal(room.n(), 2);
  room.drop(neu); assert.equal(room.n(), 1);
});

test("rebuild after hibernation keeps the newest socket per who", () => {
  const room = makeRoom();
  const s1 = { a: { who: "aaaa0001", joined: true, at: 10 } }, s2 = { a: { who: "aaaa0001", joined: true, at: 20 } }, s3 = { a: { who: "bbbb0002", joined: false, at: 5 } };
  room.rebuild([s1, s2, s3]);
  assert.equal(room.n(), 1);
  room.drop(s1); assert.equal(room.n(), 1, "the older socket's close must not remove the person");
  room.drop(s2); assert.equal(room.n(), 0);
});

test("per-network cap and room cap close with full", () => {
  const room = makeRoom();
  for (let i = 0; i < IPK_MAX; i++) join(room, sock("n" + String(i).padStart(7, "0"), "same"), i);
  const r = join(room, sock("zzzz9999", "same"), 99);
  assert.equal(r.close[0].code, CODES.full); assert.equal(room.n(), IPK_MAX);
  assert.equal(join(room, sock("yyyy8888", "other"), 100).close.length, 0);
});

test("positions are clamped to the island and bad numbers dropped", () => {
  assert.deepEqual(cleanXZ(100, 0), [R_MAX, 0]);
  assert.equal(cleanXZ(NaN, 1), null); assert.equal(cleanXZ("1", 1), null);
  const room = makeRoom(); const a = sock("aaaa0001"); join(room, a, 0);
  assert.equal(room.step(a, { t: "st", x: Infinity, z: 0, p: "sit" }, 1000).out.length, 0);
  const r = room.step(a, { t: "st", x: 0, z: 50, tx: 3, tz: 4, p: "sit" }, 2000);
  assert.deepEqual([r.out[0].msg.z, r.out[0].msg.tx, r.out[0].msg.p], [R_MAX, 3, "sit"]);
});

test("look: bad values become the default, changes are throttled", () => {
  assert.deepEqual(cleanLook({ c: 9, a: 0 }), LOOK_DEFAULT); assert.deepEqual(cleanLook(null), LOOK_DEFAULT);
  const room = makeRoom(); const a = sock("aaaa0001"); join(room, a, 0);
  assert.equal(msgs(room.step(a, { t: "look", look: { c: 2, a: 3 } }, 1000), "look").length, 1);
  assert.equal(msgs(room.step(a, { t: "look", look: { c: 3, a: 3 } }, 2000), "look").length, 0);
  assert.equal(msgs(room.step(a, { t: "look", look: { c: 3, a: 3 } }, 7000), "look").length, 1);
});

test("emo: only to someone in the room, once per 3 s per target", () => {
  const room = makeRoom(); const a = sock("aaaa0001"), b = sock("bbbb0002"); join(room, a, 0); join(room, b, 0);
  assert.equal(room.step(a, { t: "emo", to: "nobody01", e: 0 }, 1000).out.length, 0);
  assert.equal(room.step(a, { t: "emo", to: "aaaa0001", e: 0 }, 1000).out.length, 0, "not to myself");
  assert.equal(room.step(a, { t: "emo", to: "bbbb0002", e: 9 }, 1000).out.length, 0);
  assert.equal(room.step(a, { t: "emo", to: "bbbb0002", e: 1 }, 1000).out[0].msg.cc, "KR");
  assert.equal(room.step(a, { t: "emo", to: "bbbb0002", e: 1 }, 2000).out.length, 0);
  assert.equal(room.step(a, { t: "emo", to: "bbbb0002", e: 1 }, 4100).out.length, 1);
});

test("rate: bursts past the bucket are dropped, a flood closes the socket", () => {
  const room = makeRoom(); const a = sock("aaaa0001"); join(room, a, 0);
  let sent = 0;
  for (let i = 0; i < 20; i++) sent += room.step(a, { t: "st", x: i % 5, z: 0, p: "stand" }, 500).out.length;
  assert.ok(sent < 20 && sent >= 10, `burst passed ${sent}`);
  let closed = null;
  for (let i = 0; i < 50 && !closed; i++) closed = room.step(a, { t: "st", x: 0, z: 0 }, 1600).close[0];
  assert.equal(closed.code, CODES.flood);
});

test("sweep: silent 90 s or no hi in 10 s closes; a recent ping keeps a sitting person", () => {
  const room = makeRoom();
  const quiet = sock("aaaa0001"), pinger = sock("bbbb0002"), lurker = sock("cccc0003");
  join(room, quiet, 0); join(room, pinger, 0); room.add(lurker, 0);
  const r = room.sweep(95000, s => (s === pinger ? 80000 : null));
  const closed = r.close.map(c => c.sock.a.who).sort();
  assert.deepEqual(closed, ["aaaa0001", "cccc0003"]);
  assert.equal(room.n(), 1);
  assert.equal(msgs(r, "left").length, 1, "only the joined person leaves visibly");
});

test("off closes everyone", () => {
  const room = makeRoom(); join(room, sock("aaaa0001"), 0); join(room, sock("bbbb0002"), 0);
  const r = room.off();
  assert.equal(r.close.length, 2); assert.equal(room.n(), 0);
});

test("review fixes: a second hi is ignored, junk frames count toward the flood close, pre-hi sockets are capped per network", () => {
  const room = makeRoom(); const a = sock("aaaa0001"); join(room, a, 0);
  assert.equal(room.step(a, { t: "hi", look: { c: 0, a: 0 } }, 2000).out.length, 0);
  let closed = null;
  for (let i = 0; i < 200 && !closed; i++) closed = room.step(a, null, 3000 + i).close[0];
  assert.equal(closed?.code, CODES.flood);
  const r2 = makeRoom(); let full = 0;
  for (let i = 0; i < IPK_MAX * 2 + 3; i++) full += r2.add(sock("p" + i, "same"), i).close.length;
  assert.equal(full, 3);
});
