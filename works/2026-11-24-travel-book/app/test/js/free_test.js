// 자유 다듬기 math (assets/book/free.js): clamp, magnets, angle snap, resize, photo cover scale. Run: node test/js/free_test.js
const assert = require("node:assert/strict");
const test = require("node:test");
const F = require("../../assets/book/free.js");

const near = (a, b, e = 1e-6) => assert.ok(Math.abs(a - b) < e, `${a} != ${b}`);

test("extent of a box: upright = half sizes, 90 deg swaps them, 45 deg grows both", () => {
  const e0 = F.extent({ w: 40, h: 20, r: 0 });
  near(e0.ex, 20); near(e0.ey, 10);
  const e90 = F.extent({ w: 40, h: 20, r: 90 });
  near(e90.ex, 10); near(e90.ey, 20);
  const e45 = F.extent({ w: 40, h: 20, r: 45 });
  near(e45.ex, 60 / Math.SQRT2 / 2 * 1); near(e45.ey, 60 / Math.SQRT2 / 2);
});

test("clamp: a frame dragged past an edge stops at the edge, its four corners stay on the page", () => {
  const c = F.clamp({ cx: -30, cy: 200, w: 40, h: 20, r: 0 }, 100, 133);
  near(c.cx, 20); near(c.cy, 123);
  // tilted: the rotated corners are what must stay inside
  const t = F.clamp({ cx: 0, cy: 0, w: 40, h: 20, r: 45 }, 100, 133);
  const { ex, ey } = F.extent(t);
  near(t.cx, ex); near(t.cy, ey);
  assert.ok(F.fits(t, 100, 133));
});

test("fits: too wide (or too wide once turned) does not fit", () => {
  assert.equal(F.fits({ w: 101, h: 10, r: 0 }, 100, 133), false);
  assert.equal(F.fits({ w: 100, h: 10, r: 0 }, 100, 133), true);
  assert.equal(F.fits({ w: 120, h: 10, r: 90 }, 100, 133), true); // turned it is 10 wide, 120 tall
  assert.equal(F.fits({ w: 140, h: 10, r: 90 }, 100, 133), false);
});

test("snap: the nearest line within tolerance wins, per axis; none beyond it", () => {
  const a = F.snap1([10, 30, 50], [31.2, 70], 1.5);
  near(a.d, 1.2); assert.equal(a.at, 31.2);
  assert.equal(F.snap1([10, 30, 50], [33, 70], 1.5), null);
  // the nearer of two candidates
  const s = F.snap1([10, 30, 50], [10.9, 49.6], 1.5);
  near(s.d, -0.4); near(s.at, 49.6);
});

test("lines: upright = left/centre/right and top/centre/bottom; tilted = centre only", () => {
  assert.deepEqual(F.lines({ cx: 50, cy: 40, w: 20, h: 10, r: 0 }), { xs: [40, 50, 60], ys: [35, 40, 45] });
  assert.deepEqual(F.lines({ cx: 50, cy: 40, w: 20, h: 10, r: 12 }), { xs: [50], ys: [40] });
  assert.deepEqual(F.lines({ cx: 50, cy: 40, w: 20, h: 10, r: 90 }), { xs: [45, 50, 55], ys: [30, 40, 50] }); // square angles keep edges
});

test("magnet: a moved frame lands on the page centre, a neighbour's edge, a margin", () => {
  const W = 100, H = 133;
  const others = [{ cx: 50, cy: 30, w: 80, h: 40, r: 0 }]; // spans 10..90, 10..50
  const t = F.targets(others, W, H, { l: 8, t: 8, r: 92, b: 125 });
  // centre 49 -> 50 (page centre and the neighbour's centre)
  const a = F.magnet({ cx: 49, cy: 80, w: 30, h: 20, r: 0 }, t, 1.5);
  near(a.cx, 50); assert.equal(a.gx, 50);
  // top edge 51.2 -> neighbour's bottom 50
  const b = F.magnet({ cx: 30, cy: 61.2, w: 30, h: 20, r: 0 }, t, 1.5);
  near(b.cy, 60); assert.equal(b.gy, 50);
  // far from anything: no guide
  const c = F.magnet({ cx: 33, cy: 90, w: 20, h: 20, r: 0 }, t, 1.5);
  assert.equal(c.gx, null); near(c.cx, 33);
  // a tilted neighbour gives only its centre
  const t2 = F.targets([{ cx: 30, cy: 30, w: 20, h: 20, r: 10 }], W, H, null);
  assert.ok(!t2.xs.includes(20) && t2.xs.includes(30));
});

test("angle snap: 0/90/180/270 within 4 degrees, else free", () => {
  assert.deepEqual(F.snapAngle(3.5), { r: 0, hit: true });
  assert.deepEqual(F.snapAngle(-3), { r: 0, hit: true });
  assert.deepEqual(F.snapAngle(87), { r: 90, hit: true });
  assert.deepEqual(F.snapAngle(-92), { r: -90, hit: true });
  assert.deepEqual(F.snapAngle(183), { r: 180, hit: true });
  assert.deepEqual(F.snapAngle(-8), { r: -8, hit: false });
  near(F.norm(350), -10); near(F.norm(-190), 170);
});

test("resize: a side handle moves one side only, the other stays put (also when tilted)", () => {
  const f = { cx: 50, cy: 50, w: 40, h: 20, r: 0 };
  const g = F.resize(f, 1, 0, 10, 99, 8, false); // right side +10; the vertical drag is ignored
  near(g.w, 50); near(g.h, 20); near(g.cx - g.w / 2, 30); near(g.cy, 50);
  const l = F.resize(f, -1, 0, 5, 0, 8, false); // left side dragged right by 5
  near(l.w, 35); near(l.cx + l.w / 2, 70);
  // tilted 90: the frame's right side points down on the page; its left side stays where it was
  const t = { cx: 50, cy: 50, w: 40, h: 20, r: 90 };
  const tg = F.resize(t, 1, 0, 10, 0, 8, false);
  near(tg.w, 50); near(tg.cx, 50); near(tg.cy - 25, 50 - 20); // top end (frame's left) fixed at 30
  // never under the minimum
  near(F.resize(f, 1, 0, -100, 0, 8, false).w, 8);
});

test("resize: a corner of a text frame keeps the ratio (the letters grow with it)", () => {
  const f = { cx: 50, cy: 50, w: 40, h: 10, r: 0 };
  const g = F.resize(f, 1, 1, 20, 0, 8, true);
  near(g.w, 60); near(g.h, 15); near(g.cx - g.w / 2, 30); near(g.cy - g.h / 2, 45);
});

test("toLocal: a drag on the page in the frame's own axes", () => {
  const [x, y] = F.toLocal(10, 0, 90);
  near(x, 0); near(y, -10);
});

test("cover scale: a turned photo is enlarged until its frame has no empty corner", () => {
  near(F.coverScale(40, 20, 0), 1);
  near(F.coverScale(40, 20, 90), 2);
  near(F.coverScale(10, 10, 45), Math.SQRT2);
});

test("frame <-> box: top-left data and the centre form agree", () => {
  const b = F.toBox({ x: 10, y: 20, w: 30, h: 40, r: 5 });
  assert.deepEqual(b, { cx: 25, cy: 40, w: 30, h: 40, r: 5 });
  assert.deepEqual(F.fromBox(b), { x: 10, y: 20, w: 30, h: 40, r: 5 });
});
