// 자유 다듬기 math, no DOM: frames in page units (page width = 100, cqw), angles in degrees. book.js uses it as window.Free;
// test/js/free_test.js runs it in node.
// A box is {cx, cy, w, h, r} (centre, size, rotation); the stored frame is {x, y, w, h, r} (top-left of the unrotated box).
(function (root) {
  const RAD = Math.PI / 180;

  /** Half the width and height the box takes on the page once turned. */
  function extent(b) {
    const c = Math.abs(Math.cos(b.r * RAD)), s = Math.abs(Math.sin(b.r * RAD));
    return { ex: (b.w * c + b.h * s) / 2, ey: (b.w * s + b.h * c) / 2 };
  }

  /** True when the turned box can sit fully inside a W x H page. */
  function fits(b, W, H) {
    const { ex, ey } = extent(b);
    return ex <= W / 2 + 1e-6 && ey <= H / 2 + 1e-6;
  }

  /** The box moved (not resized) so its four corners are on the page. */
  function clamp(b, W, H) {
    const { ex, ey } = extent(b);
    const cl = (v, lo, hi) => (lo > hi ? (lo + hi) / 2 : Math.max(lo, Math.min(hi, v)));
    return { ...b, cx: cl(b.cx, ex, W - ex), cy: cl(b.cy, ey, H - ey) };
  }

  /** Angle in (-180, 180]. */
  function norm(r) {
    r = ((r % 360) + 360) % 360;
    return r > 180 ? r - 360 : r;
  }

  const square = r => Math.abs(norm(r) - Math.round(norm(r) / 90) * 90) < 1e-6;

  /** The box's magnet lines: edges and centre on each axis; a tilted box only its centre. */
  function lines(b) {
    if (!square(b.r)) return { xs: [b.cx], ys: [b.cy] };
    const { ex, ey } = extent(b);
    return { xs: [b.cx - ex, b.cx, b.cx + ex], ys: [b.cy - ey, b.cy, b.cy + ey] };
  }

  /** What a frame may stick to: the other frames' lines, the page centre and edges, the theme's margins (m: {l, t, r, b}). */
  function targets(others, W, H, m) {
    const xs = [0, W / 2, W], ys = [0, H / 2, H];
    if (m) xs.push(m.l, m.r), ys.push(m.t, m.b);
    for (const o of others) {
      const l = lines(o);
      xs.push(...l.xs);
      ys.push(...l.ys);
    }
    return { xs, ys };
  }

  /** The nearest pair (one of [own] to one of [ts]) within [tol]: {d: how far to move, at: the line}, or null. */
  function snap1(own, ts, tol) {
    let best = null;
    for (const a of own) for (const t of ts) {
      const d = t - a;
      if (Math.abs(d) <= tol && (!best || Math.abs(d) < Math.abs(best.d))) best = { d, at: t };
    }
    return best;
  }

  /** A moved box pulled onto the nearest line per axis; gx / gy = the guide to draw (null = none). */
  function magnet(b, ts, tol) {
    const l = lines(b), sx = snap1(l.xs, ts.xs, tol), sy = snap1(l.ys, ts.ys, tol);
    return { ...b, cx: b.cx + (sx ? sx.d : 0), cy: b.cy + (sy ? sy.d : 0), gx: sx ? sx.at : null, gy: sy ? sy.at : null };
  }

  /** 0 / 90 / 180 / 270 within [tol] degrees. */
  function snapAngle(r, tol = 4) {
    const q = Math.round(r / 90) * 90;
    return Math.abs(r - q) <= tol ? { r: q === 0 ? 0 : q, hit: true } : { r, hit: false };
  }

  /** A page drag (dx, dy) in the box's own axes. */
  function toLocal(dx, dy, r) {
    const c = Math.cos(r * RAD), s = Math.sin(r * RAD);
    return [dx * c + dy * s, -dx * s + dy * c];
  }

  /**
   * A handle dragged by (lx, ly) in the box's own axes: hx / hy = which side (-1 left/top, 1 right/bottom, 0 none).
   * The opposite side stays where it is on the page. [ratio]: a corner keeps the box's proportions (a text frame).
   */
  function resize(b, hx, hy, lx, ly, min, ratio) {
    let w = b.w, h = b.h;
    if (ratio && hx && hy) {
      const k = Math.max(min / b.w, (b.w + hx * lx) / b.w);
      w = b.w * k;
      h = b.h * k;
    } else {
      if (hx) w = Math.max(min, b.w + hx * lx);
      if (hy) h = Math.max(min, b.h + hy * ly);
    }
    // the centre moves half the growth towards the dragged side, turned back onto the page
    const ox = (hx * (w - b.w)) / 2, oy = (hy * (h - b.h)) / 2, c = Math.cos(b.r * RAD), s = Math.sin(b.r * RAD);
    return { ...b, w, h, cx: b.cx + ox * c - oy * s, cy: b.cy + ox * s + oy * c };
  }

  /** How much a photo turned by r inside a w x h frame is enlarged so the frame has no empty corner. */
  function coverScale(w, h, r) {
    const c = Math.abs(Math.cos(r * RAD)), s = Math.abs(Math.sin(r * RAD));
    if (!w || !h) return 1;
    return Math.max((w * c + h * s) / w, (w * s + h * c) / h);
  }

  const toBox = f => ({ cx: f.x + f.w / 2, cy: f.y + f.h / 2, w: f.w, h: f.h, r: f.r || 0 });
  const fromBox = b => ({ x: b.cx - b.w / 2, y: b.cy - b.h / 2, w: b.w, h: b.h, r: b.r });

  const api = { extent, fits, clamp, norm, lines, targets, snap1, magnet, snapAngle, toLocal, resize, coverScale, toBox, fromBox };
  if (typeof module !== "undefined" && module.exports) module.exports = api;
  else root.Free = api;
})(this);
