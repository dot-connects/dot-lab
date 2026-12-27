// Book runtime: renders book.json pages with the theme's templates (assets/book/themes/<t>/layouts.html).
// Flutter calls window.renderBook(book); JS talks back through flutter_inappwebview's callHandler.
//
// book = { id, theme, format: "phone"|"a5"|"square", pages: [PageSpec], media: { <shotId>: { src, frames?: [src], video? } } }
// PageSpec = { layout, ids, crop, text, free? }   (lib/core/models.dart; free = frames placed by hand, 자유 다듬기 r42)
// book.style = { font?: family, size?: 0.9|1|1.15, weight?: -1|0|1, cover?: "#rrggbb" }   (다듬기)
(function () {
  const RATIO = { phone: 4 / 3, a5: 1.4142, square: 1 };
  const bridge = (name, data) => window.flutter_inappwebview?.callHandler(name, data);
  let current = null;
  let reader = false, pressed = false; // reader: the book view (taps turn pages); pressed: a long press just fired

  async function loadTheme(theme) {
    // wait for the stylesheet (4 s at most): the fits below measure the page, and unstyled words measure wrong
    const link = document.getElementById("theme"), url = `themes/${theme}/theme.css`;
    const styled = link.getAttribute("href") === url ? null : new Promise(r => { link.onload = link.onerror = r; });
    if (styled) link.href = url;
    // theme.css scopes every rule under .t-<theme>; without it the pages render unstyled (emulator run 2026-11-26)
    for (const c of [...document.body.classList]) if (c.startsWith("t-")) document.body.classList.remove(c);
    document.body.classList.add(`t-${theme}`);
    const html = await (await fetch(`themes/${theme}/layouts.html`)).text();
    document.getElementById("tpl").innerHTML = html;
    if (styled) await Promise.race([styled, new Promise(r => setTimeout(r, 4000))]);
  }

  /** A slot's crop "x% y%", "x% y% s" or "x% y% s r": where the photo sits in its frame, how far it is zoomed (s >= 1) and
   *  turned (r degrees; older apps read the first three and show it upright). A photo that is its own frame never turns. */
  function setCrop(el, c) {
    let [x = 50, y = 50, s = 1, r = 0] = (c || "50% 50%").split(" ").map(parseFloat);
    s = Math.max(1, Math.min(4, s || 1));
    const p = el.parentElement;
    r = p && !p.classList.contains("pg") ? Math.round(window.Free.norm(r || 0) * 10) / 10 : 0;
    el.dataset.c = s > 1.005 || r ? `${x.toFixed(1)}% ${y.toFixed(1)}% ${s.toFixed(2)}${r ? " " + r.toFixed(1) : ""}` : `${x.toFixed(1)}% ${y.toFixed(1)}%`;
    el.dataset.rot = r ? String(r) : "";
    if (el.isConnected) fitRot(el);
    el.style.objectPosition = `${x}% ${y}%`;
    // zoom = a smaller view box of the picture, placed by the same x/y; it stays inside its frame (no transform spill)
    const w = 100 / s, l = x / 100 * (100 - w), t = y / 100 * (100 - w);
    if (s > 1.005) el.style.setProperty("object-view-box", `inset(${t.toFixed(2)}% ${(100 - w - l).toFixed(2)}% ${(100 - w - t).toFixed(2)}% ${l.toFixed(2)}%)`);
    else el.style.removeProperty("object-view-box");
  }

  /**
   * 다닌 길 (operator 11-28: a real map, drawn by us from OpenStreetMap). book.route = route.dart's routeOf + the
   * Worker's /map shapes: {pts, stops: [{lat, lng, n, label, sub}], km, base: {box, sea, land, water, roads, islands},
   * legs: [{n, label, sub, km, pts, map}], pins: [{id, lat, lng}]}. Three looks, the editor picks one per book:
   * a = one quiet map with the line and named stops, b = the photos as round pins where they were taken,
   * c = the whole trip on top + a close-up of the main places with the walks there.
   */
  const MAPC = { sea: "var(--map-sea,#e3eaec)", land: "var(--map-land,#fbfaf6)", coast: "var(--map-coast,#b4bfc3)",
    road: "var(--map-road,#e0d9cc)", ink: "var(--map-ink,#1d2326)", sub: "var(--map-sub,#5f666a)", line: "var(--map-line,#1d2326)",
    pin: "var(--map-pin,#d9553c)", walk: "var(--map-walk,#1f5d8c)" };
  const SVGNS = "http://www.w3.org/2000/svg";
  const sv = (t, a = {}, style) => { const e = document.createElementNS(SVGNS, t); for (const k in a) e.setAttribute(k, a[k]); if (style) e.setAttribute("style", style); return e; };
  const mercY = la => Math.log(Math.tan(Math.PI / 4 + la * Math.PI / 360)) * 180 / Math.PI;

  /** A view that fits [pts] ([lat, lng]) into w x h with room around, never wider than the map's box. */
  function mapView(pts, w, h, box, pad = 1.3, top = 0, bottom = 0) {
    const xs = pts.map(p => p[1]), ys = pts.map(p => mercY(p[0]));
    const x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys);
    const ih = h - top - bottom;
    let k = Math.min(w / Math.max((x1 - x0) * pad, 1e-4), ih / Math.max((y1 - y0) * pad, 1e-4));
    if (box) k = Math.max(k, w / (box[3] - box[1]), h / (mercY(box[2]) - mercY(box[0]))); // stay inside the drawn map
    const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
    const P = (la, lo) => [w / 2 + (lo - cx) * k, top + ih / 2 - (mercY(la) - cy) * k];
    P.kmPx = la => k / (111.32 * Math.cos(la * Math.PI / 180));
    P.w = w; P.h = h;
    return P;
  }

  function flatPath(P, f, closed, tol = 0.7) {
    let d = "", lx = 1e9, ly = 1e9, n = 0;
    for (let i = 0; i < f.length; i += 2) {
      const [x, y] = P(f[i], f[i + 1]);
      if (i && i < f.length - 2 && Math.abs(x - lx) + Math.abs(y - ly) < tol) continue;
      d += (n++ ? "L" : "M") + x.toFixed(1) + "," + y.toFixed(1);
      lx = x; ly = y;
    }
    return n > 1 ? d + (closed ? "Z" : "") : "";
  }

  /** Point in the land polygons (even-odd), for telling a boat from a road. */
  function onLand(m, la, lo) {
    if (!m.sea) return true;
    let inside = false;
    for (const r of m.land) {
      for (let i = 0, j = r.length - 2; i < r.length; j = i, i += 2) {
        if ((r[i] > la) !== (r[j] > la) && lo < (r[j + 1] - r[i + 1]) * (la - r[i]) / (r[j] - r[i]) + r[i + 1]) inside = !inside;
      }
    }
    return inside;
  }

  function baseMap(g, m, P, { roads = 3, coastW = 0.7 } = {}) {
    g.append(sv("rect", { width: P.w, height: P.h }, `fill:${m.sea ? MAPC.sea : MAPC.land}`));
    const land = m.land.map(r => flatPath(P, r, true)).join("");
    if (land) g.append(sv("path", { d: land, "stroke-width": coastW, "stroke-linejoin": "round" }, `fill:${MAPC.land};stroke:${MAPC.coast}`));
    const water = m.water.map(r => flatPath(P, r, true)).join("");
    if (water) g.append(sv("path", { d: water, "stroke-width": coastW * 0.7 }, `fill:${MAPC.sea};stroke:${MAPC.coast}`));
    for (let c = 5; c >= 1; c--) {
      if (c > roads) continue;
      const d = m.roads.filter(r => r.c === c).map(r => flatPath(P, r.p, false, 0.9)).join("");
      if (d) g.append(sv("path", { d, fill: "none", "stroke-width": [0, 1.3, 1.0, 0.8, 0.6, 0.45][c], "stroke-linecap": "round", "stroke-linejoin": "round" }, `stroke:${MAPC.road}`));
    }
  }

  /** The trip's line: on land solid, a long hop over the sea as a dashed arc (a boat). */
  function tripLine(g, m, P, pts, color, w) {
    let solid = "";
    for (let i = 1; i < pts.length; i++) {
      const a = pts[i - 1], b = pts[i], [x0, y0] = P(a[0], a[1]), [x1, y1] = P(b[0], b[1]);
      const long = Math.hypot(x1 - x0, y1 - y0) > 14;
      if (long && !onLand(m, (a[0] + b[0]) / 2, (a[1] + b[1]) / 2)) {
        const mx = (x0 + x1) / 2 + (y1 - y0) * 0.18, my = (y0 + y1) / 2 - (x1 - x0) * 0.18;
        g.append(sv("path", { d: `M${x0.toFixed(1)},${y0.toFixed(1)}Q${mx.toFixed(1)},${my.toFixed(1)} ${x1.toFixed(1)},${y1.toFixed(1)}`, fill: "none",
          "stroke-width": w * 0.8, "stroke-dasharray": `${w * 1.4} ${w * 2.2}`, "stroke-linecap": "round" }, `stroke:${color}`));
        solid += `M${x1.toFixed(1)},${y1.toFixed(1)}`;
      } else solid += (solid ? "L" : "M") + `${x1.toFixed(1)},${y1.toFixed(1)}`.replace(/^/, i === 1 ? `${x0.toFixed(1)},${y0.toFixed(1)}L` : "");
    }
    g.append(sv("path", { d: solid, fill: "none", "stroke-width": w, "stroke-linecap": "round", "stroke-linejoin": "round" }, `stroke:${color}`));
  }

  /** The overview's line: stop to stop in visit order, a gentle curve; over the sea dashed (a boat). */
  function visitLine(g, m, P, r, color, w) {
    const at = Object.fromEntries(r.stops.map(s => [s.n, s]));
    const vs = (r.visits || []).filter(n => at[n]);
    const done = new Set();
    for (let i = 1; i < vs.length; i++) {
      const a = at[vs[i - 1]], b = at[vs[i]], key = [a.n, b.n].sort().join("-"), back = done.has(key);
      done.add(key);
      const [x0, y0] = P(a.lat, a.lng), [x1, y1] = P(b.lat, b.lng), bend = back ? -0.16 : 0.16;
      const mx = (x0 + x1) / 2 + (y1 - y0) * bend, my = (y0 + y1) / 2 - (x1 - x0) * bend;
      let sea = 0;
      for (const t of [0.25, 0.5, 0.75]) {
        const q = 1 - t, la = q * q * a.lat + 2 * q * t * ((a.lat + b.lat) / 2) + t * t * b.lat, lo = q * q * a.lng + 2 * q * t * ((a.lng + b.lng) / 2) + t * t * b.lng;
        if (!onLand(m, la, lo)) sea++;
      }
      g.append(sv("path", { d: `M${x0.toFixed(1)},${y0.toFixed(1)}Q${mx.toFixed(1)},${my.toFixed(1)} ${x1.toFixed(1)},${y1.toFixed(1)}`, fill: "none",
        "stroke-width": w, "stroke-linecap": "round", ...(sea >= 2 ? { "stroke-dasharray": `${w * 1.6} ${w * 2.4}` } : {}) }, `stroke:${color}`));
    }
  }

  /** Text with a paper halo, placed where it does not hit what is already there (taken = boxes). */
  function placeLabel(g, P, x, y, lines, taken, { size = 11.5, anchorGap = 7 } = {}) {
    const wOf = s => [...s].reduce((a, ch) => a + (ch.charCodeAt(0) > 0x2e80 ? 1 : 0.56), 0);
    const tw = Math.max(...lines.map((s, i) => wOf(s) * (i ? size * 0.88 : size))), th = size * (1.25 + (lines.length - 1) * 1.15);
    const tries = [[anchorGap, -size * 0.3, "start"], [-anchorGap, -size * 0.3, "end"], [-tw / 2, -anchorGap - th + size, "start"], [-tw / 2, anchorGap + size * 0.9, "start"]];
    let best = tries[0], bestHit = 1e9;
    for (const t of tries) {
      const left = t[2] === "end" ? x + t[0] - tw : x + t[0], top = y + t[1] - size;
      let hit = (left < 4 || left + tw > P.w - 4 || top < 4 || top + th > P.h - 4) ? 1e6 : 0;
      for (const b of taken) hit += Math.max(0, Math.min(left + tw, b[2]) - Math.max(left, b[0])) * Math.max(0, Math.min(top + th, b[3]) - Math.max(top, b[1]));
      if (hit < bestHit) { bestHit = hit; best = t; }
      if (!hit) break;
    }
    const [dx, dy, anchor] = best, left = anchor === "end" ? x + dx - tw : x + dx;
    taken.push([left, y + dy - size, left + tw, y + dy - size + th]);
    const t = sv("text", { x: anchor === "end" ? x + dx : left, y: y + dy, "text-anchor": anchor === "end" ? "end" : "start", "paint-order": "stroke", "stroke-width": 3, "stroke-linejoin": "round" },
      `fill:${MAPC.ink};stroke:${MAPC.land}`);
    lines.forEach((s, i) => {
      const sp = sv("tspan", { x: anchor === "end" ? x + dx : left, dy: i ? size * 1.15 : 0, "font-size": i ? size * 0.88 : size, "font-weight": i ? 400 : 600 }, i ? `fill:${MAPC.sub}` : "");
      sp.textContent = s;
      t.append(sp);
    });
    g.append(t);
  }

  function scaleBar(g, P, x, y, la) {
    const per = P.kmPx(la), km = [0.1, 0.2, 0.5, 1, 2, 5, 10, 20, 50, 100, 200].find(v => v * per >= P.w * 0.14) || 200, L = km * per;
    g.append(sv("path", { d: `M${x},${y - 3}V${y}H${(x + L).toFixed(1)}V${y - 3}`, fill: "none", "stroke-width": 0.8 }, `stroke:${MAPC.sub}`));
    const t = sv("text", { x: x + L + 4, y: y + 1, "font-size": 9 }, `fill:${MAPC.sub}`);
    t.textContent = `${km} km`;
    g.append(t);
  }

  /** Where the trip is on the globe: Natural Earth land (land110.js), a line from where it started (style a). */
  function locator(g, r, x, y, w, h) {
    const land = window.LAND110;
    if (!land || !r.from) return;
    const to = [r.stops.reduce((a, s) => a + s.lat, 0) / r.stops.length, r.stops.reduce((a, s) => a + s.lng, 0) / r.stops.length];
    const la0 = Math.min(r.from[0], to[0]), la1 = Math.max(r.from[0], to[0]), lo0 = Math.min(r.from[1], to[1]), lo1 = Math.max(r.from[1], to[1]);
    const span = Math.max(la1 - la0, (lo1 - lo0) * h / w, 8) * 1.5, k = h / span, cla = (la0 + la1) / 2, clo = (lo0 + lo1) / 2;
    const P = (la, lo) => [x + w / 2 + (lo - clo) * k, y + h / 2 - (la - cla) * k];
    const box = sv("svg", { x, y, width: w, height: h, viewBox: `${x} ${y} ${w} ${h}`, overflow: "hidden" });
    box.append(sv("rect", { x, y, width: w, height: h, "stroke-width": 0.6 }, `fill:${MAPC.sea};stroke:${MAPC.coast}`));
    let d = "";
    for (const ring of land) {
      let s = "", lx = 1e9;
      for (let i = 0; i < ring.length; i += 2) {
        const [px, py] = P(ring[i + 1], ring[i]);
        s += (s ? "L" : "M") + px.toFixed(1) + "," + py.toFixed(1);
        lx = px;
      }
      d += s + "Z";
    }
    box.append(sv("path", { d }, `fill:${MAPC.coast};opacity:.55`));
    const [ax, ay] = P(r.from[0], r.from[1]), [bx, by] = P(to[0], to[1]);
    const mx = (ax + bx) / 2 + (by - ay) * 0.2, my = (ay + by) / 2 - (bx - ax) * 0.2;
    box.append(sv("path", { d: `M${ax.toFixed(1)},${ay.toFixed(1)}Q${mx.toFixed(1)},${my.toFixed(1)} ${bx.toFixed(1)},${by.toFixed(1)}`, fill: "none", "stroke-width": 1 }, `stroke:${MAPC.ink}`));
    box.append(sv("circle", { cx: ax, cy: ay, r: 1.8 }, `fill:${MAPC.ink}`), sv("circle", { cx: bx, cy: by, r: 2.4 }, `fill:${MAPC.ink}`));
    g.append(box);
  }

  function numDot(g, x, y, n, r = 7.5) {
    g.append(sv("circle", { cx: x, cy: y, r }, `fill:${MAPC.ink}`));
    const t = sv("text", { x, y: y + r * 0.42, "text-anchor": "middle", "font-size": r * 1.25, "font-weight": 700 }, `fill:${MAPC.land}`);
    t.textContent = n;
    g.append(t);
  }

  function drawMap(svg, book, style) {
    const r = book.route;
    svg.replaceChildren();
    if (!r || !r.base || !r.pts || r.pts.length < 2) return;
    const W = 360, H = Math.round(360 * (RATIO[book.format] || RATIO.phone));
    svg.setAttribute("viewBox", `0 0 ${W} ${H}`);
    svg.setAttribute("preserveAspectRatio", "xMidYMid slice");
    const m = r.base, all = [...r.pts, ...r.stops.map(s => [s.lat, s.lng])], taken = [];
    if (style === "c") {
      // the whole trip above, the close-ups below
      const top = H * 0.17, oh = H * 0.36;
      const ov = sv("svg", { x: 0, y: top, width: W, height: oh, viewBox: `0 0 ${W} ${oh}` });
      const P = mapView(all, W, oh, m.box, 1.35);
      baseMap(ov, m, P, { roads: 2 });
      visitLine(ov, m, P, r, MAPC.walk, 1.4);
      for (const s of r.stops) { const [x, y] = P(s.lat, s.lng); numDot(ov, x, y, s.n, 6.5); }
      svg.append(ov);
      const legs = (r.legs || []).slice(0, 3), gap = 8, pw = (W - 2 * 14 - gap * (legs.length - 1)) / legs.length, ph = H * 0.3, py = top + oh + 12;
      legs.forEach((l, i) => {
        const px = 14 + i * (pw + gap);
        const pn = sv("svg", { x: px, y: py, width: pw, height: ph, viewBox: `0 0 ${pw} ${ph}` });
        const Q = mapView(l.pts.length > 1 ? l.pts : [[l.pts[0][0] - 0.005, l.pts[0][1] - 0.005], [l.pts[0][0] + 0.005, l.pts[0][1] + 0.005]], pw, ph, l.map.box, 1.4);
        baseMap(pn, l.map, Q, { roads: 5, coastW: 0.8 });
        tripLine(pn, l.map, Q, l.pts, MAPC.walk, 1.2);
        if (l.n) numDot(pn, 12, 12, l.n, 7);
        scaleBar(pn, Q, 7, ph - 7, l.pts[0][0]);
        svg.append(pn, sv("rect", { x: px, y: py, width: pw, height: ph, fill: "none", "stroke-width": 0.6 }, `stroke:${MAPC.coast}`));
        const name = sv("text", { x: px, y: py + ph + 15, "font-size": 11, "font-weight": 600 }, `fill:${MAPC.ink}`);
        name.textContent = l.label;
        const sub = sv("text", { x: px, y: py + ph + 29, "font-size": 9.5 }, `fill:${MAPC.sub}`);
        sub.textContent = l.km >= 0.1 ? `${l.sub} · ${l.km} km` : l.sub;
        svg.append(name, sub);
      });
      return;
    }
    const pts = r.stops.map(s => [s.lat, s.lng]);
    const P = mapView(pts.length > 1 ? pts : all, W, H, m.box, style === "b" ? 1.9 : 1.6, H * 0.2, 36);
    baseMap(svg, m, P, { roads: style === "b" ? 2 : 3 });
    // the title sits top-left on the map: keep labels out of it
    taken.push([0, 0, W * 0.72, H * 0.17]);
    const color = style === "b" ? MAPC.pin : MAPC.line;
    visitLine(svg, m, P, r, color, style === "b" ? 1.7 : 1.4);
    const dots = r.stops.map(s => [s, ...P(s.lat, s.lng)]);
    for (const [, x, y] of dots) {
      svg.append(sv("circle", { cx: x, cy: y, r: 3.4, "stroke-width": 1.4 }, `fill:${MAPC.land};stroke:${color}`));
      taken.push([x - 5, y - 5, x + 5, y + 5]);
    }
    if (style === "b") {
      const R = W * 0.085, placed = [];
      for (const [i, p] of (r.pins || []).slice(0, 5).entries()) {
        const src = book.media[p.id]?.src;
        if (!src) continue;
        const [ax, ay] = P(p.lat, p.lng);
        let best = null, bestHit = 1e9;
        for (let k = 0; k < 16; k++) {
          const a = k * Math.PI / 8 + (ay > H / 2 ? Math.PI : 0), d = R * (k < 8 ? 2.2 : 3.2);
          const x = ax + Math.cos(a) * d, y = ay + Math.sin(a) * d;
          let hit = (x < R + 6 || x > W - R - 6 || y < H * 0.2 + R || y > H - R - 22) ? 1e6 : 0;
          for (const q of placed) hit += Math.max(0, 2 * R + 8 - Math.hypot(x - q[0], y - q[1])) * 100;
          for (const [, dx, dy] of dots) hit += Math.max(0, R + 6 - Math.hypot(x - dx, y - dy)) * 10;
          if (hit < bestHit) { bestHit = hit; best = [x, y]; }
          if (!hit) break;
        }
        const [x, y] = best;
        placed.push(best);
        taken.push([x - R - 3, y - R - 3, x + R + 3, y + R + 3]);
        svg.append(sv("path", { d: `M${ax.toFixed(1)},${ay.toFixed(1)}L${x.toFixed(1)},${y.toFixed(1)}`, "stroke-width": 0.8 }, `stroke:${MAPC.ink}`));
        svg.append(sv("circle", { cx: ax, cy: ay, r: 2 }, `fill:${MAPC.ink}`));
        const id = `pin${book.id || ""}${i}${Math.random().toString(36).slice(2, 6)}`;
        const cp = sv("clipPath", { id });
        cp.append(sv("circle", { cx: x, cy: y, r: R }));
        svg.append(cp, sv("circle", { cx: x, cy: y, r: R + 2.5, "stroke-width": 0.6 }, "fill:#fff;stroke:rgba(0,0,0,.14)"));
        svg.append(sv("image", { href: src, x: x - R, y: y - R, width: 2 * R, height: 2 * R, "clip-path": `url(#${id})`, preserveAspectRatio: "xMidYMid slice" }));
      }
      for (const [s, x, y] of dots) placeLabel(svg, P, x, y, [s.label], taken, { size: 11 });
      return;
    }
    const lw = W * 0.2, lh = W * 0.25;
    if (r.from) taken.push([W - lw - 18, H - lh - 30, W, H]);
    for (const [s, x, y] of dots) placeLabel(svg, P, x, y, s.sub ? [s.label, s.sub] : [s.label], taken);
    scaleBar(svg, P, 18, H - 24, r.stops[0].lat);
    locator(svg, r, W - lw - 16, H - lh - 28, lw, lh);
  }

  function fill(pg, spec, book, n) {
    pg.style.setProperty("--ratio", RATIO[book.format] || RATIO.phone);
    pg.dataset.page = n;
    // diary/mag running heads print the book title from here (r34 type pass)
    const c0 = book.pages[0] && book.pages[0].text;
    pg.dataset.title = (c0 && c0.title) || "";
    const route = pg.querySelector("svg[data-route]");
    if (route) drawMap(route, book, route.dataset.route || "a");
    for (const img of pg.querySelectorAll("img[data-slot]")) {
      const i = +img.dataset.slot, id = spec.ids[i], m = book.media[id] || {};
      const frame = img.dataset.frame;
      // only pages near the screen decode their photos: a 50-page book no longer decodes every 1600 px JPEG at open
      img.loading = "lazy";
      img.decoding = "async";
      img.src = frame != null && m.frames ? m.frames[+frame] || m.src : m.src;
      setCrop(img, (spec.crop && spec.crop[i]) || img.dataset.crop);
      if (m.video && frame === "0") {
        // the clip plays in place of its first frame, only while visible; export keeps the poster
        const v = document.createElement("video");
        Object.assign(v, { muted: true, loop: true, playsInline: true, poster: img.src, src: m.video });
        v.dataset.clip = "1";
        v.dataset.slot = img.dataset.slot;
        img.replaceWith(v);
        setCrop(v, img.dataset.c); // in place: a turn needs its frame
      }
    }
    for (const el of pg.querySelectorAll("[data-text]")) el.textContent = spec.text[el.dataset.text] || "";
    // a place + time line on a scenic photo (text key "where"): small, over the photo's lower left, typed like the theme's captions
    if (spec.text.where) {
      const host = pg.querySelector('[data-slot="0"]');
      if (host) {
        const frame = host.parentElement && host.parentElement !== pg ? host.parentElement : pg;
        const w = document.createElement("div");
        w.className = "where";
        w.dataset.text = "where";
        w.textContent = spec.text.where;
        frame.append(w);
      }
    }
    // the magazine cover's narrow date column breaks after the year only ("2026년" / "6월 12일 – 14일"), never inside the range
    const per = pg.classList.contains("c-mast") && pg.querySelector('[data-text="period"]');
    if (per && !per.textContent.includes("\n")) per.textContent = per.textContent.replace(/^(\d{4}\S*)\s+/, "$1\n").replace(/ /g, "\u00a0");
    if (per && per.textContent.length > 24) per.style.fontSize = "2.6cqw"; // a trip over New Year has two years in it
    const ix = pg.querySelector("[data-index]");
    if (ix && spec.text.index) renderIndex(ix, JSON.parse(spec.text.index));
    // contents page: rows built by the app (core/toc.dart): [{r: "03–08", t: "협재", s: ["협재해변", ...]}]
    const tc = pg.querySelector("[data-toc]");
    if (tc && spec.text.toc) renderToc(tc, spec.text.toc);
    // a cover with a staggered title (c-band): two lines at the space nearest the middle, the second pushed in; the year defaults to the period's
    for (const el of pg.querySelectorAll("[data-stagger]")) stagger(el);
    if (pg.classList.contains("c-band")) {
      const no = pg.querySelector('[data-text="no"]'), y = /(20\d\d)/.exec(spec.text.period || "");
      if (no && !spec.text.no && y) no.textContent = y[1].slice(2);
    }
  }

  /** The one sheet that stands for the pages still closed before the book is confirmed: their photos small and blurred,
   *  how many there are and where they go (pipeline.dart bookJs: locked = {count, line, ids}). */
  function lockPage(book) {
    const L = book.locked, pg = document.createElement("div"), grid = document.createElement("div"), words = document.createElement("div");
    pg.className = "pg lock";
    pg.style.setProperty("--ratio", RATIO[book.format] || RATIO.phone);
    grid.className = "lk-g";
    for (const id of L.ids) {
      const f = document.createElement("div"), im = document.createElement("img");
      im.decoding = "async";
      im.src = (book.media[id] || {}).src || "";
      f.append(im);
      grid.append(f);
    }
    const b = document.createElement("b");
    b.textContent = `뒤에 ${L.count}쪽이 더 있어요`;
    words.className = "lk-t";
    words.append(b);
    if (L.line) { const s = document.createElement("span"); s.textContent = L.line; words.append(s); }
    pg.append(grid, words);
    return pg;
  }

  /** The place lines, once the pages have a size: over a narrow frame, or where the line would be cut, there is none. */
  function settleWhere(pg) {
    for (const w of pg.querySelectorAll(".where")) {
      const f = w.parentElement;
      w.style.display = "";
      const ours = /^.+ · 오[전후] \d{1,2}:\d\d$/.test(w.textContent); // words the person typed stay, cut with "…" at worst
      if (!ours) w.style.textOverflow = "ellipsis";
      else if (f.offsetWidth < pg.offsetWidth * 0.45 || w.scrollWidth > w.clientWidth + 1) w.style.display = "none";
    }
  }

  // ----- 자유 다듬기 (r42): frames placed by hand. A page's spec.free lifts those frames off the theme's flow (an empty box of
  // the same size keeps their place, so the theme's grid never shifts) and puts them where the person left them. Everything
  // else stays the theme's layout: the 7 themes' CSS is not touched. Units: cqw of the page (width 100).
  const MIN = 8; // the smallest frame side
  const cqOf = pg => pg.offsetWidth / 100 || 1;
  const frameKind = key => (key.startsWith("t:") ? "t" : "s");

  /** The element of frame [key] ("s<slot>" = the photo's frame, "t:<text key>" = the words) on [pg]. */
  function frameEl(pg, key) {
    if (key.startsWith("t:")) return pg.querySelector(`[data-text="${CSS.escape(key.slice(2))}"]`);
    const im = pg.querySelector(`[data-slot="${parseInt(key.slice(1), 10)}"]`);
    return im && (im.parentElement === pg ? im : im.parentElement);
  }

  /** Where [el] sits on [pg] in page units, from the layout (a zoomed or turned page measures the same). */
  function homeBox(pg, el) {
    let x = 0, y = 0, n = el;
    while (n && n !== pg) {
      x += n.offsetLeft;
      y += n.offsetTop;
      n = n.offsetParent;
      if (n && n !== pg) { x += n.clientLeft; y += n.clientTop; }
    }
    const cq = cqOf(pg);
    return { x: x / cq, y: y / cq, w: el.offsetWidth / cq, h: el.offsetHeight / cq };
  }

  /** The angle the theme gives [el] (album photos sit tilted). */
  function themeAngle(el) {
    const cs = getComputedStyle(el);
    let r = 0;
    if (cs.transform && cs.transform !== "none") { const m = new DOMMatrix(cs.transform); r += Math.atan2(m.b, m.a) * 180 / Math.PI; }
    if (cs.rotate && cs.rotate !== "none") r += parseFloat(cs.rotate.split(" ").pop()) || 0;
    return Math.round(r * 10) / 10;
  }

  // what a frame nested in a theme wrapper inherited there, kept when it moves up to the page
  const TEXT_PROPS = ["fontFamily", "fontWeight", "fontStyle", "color", "letterSpacing", "textAlign", "textTransform", "whiteSpace", "textShadow", "wordBreak"];
  const BOX_PROPS = ["borderTop", "borderRight", "borderBottom", "borderLeft", "borderRadius", "boxShadow", "padding", "backgroundColor"];

  /** Lifts [el] off the theme's flow onto [pg] as frame [key]: an empty box of its size keeps its place. Returns where it was.
   *  [size]: the book's text size already applied to its words (1 before sizeText runs). */
  function float(pg, el, key, size = 1) {
    if (el.dataset.free) return el._f;
    const cq = cqOf(pg), b = homeBox(pg, el), cs = getComputedStyle(el), r = themeAngle(el), nested = el.parentElement !== pg;
    if (frameKind(key) === "t") {
      const fs = parseFloat(cs.fontSize), lh = parseFloat(cs.lineHeight);
      if (nested) for (const p of TEXT_PROPS) el.style[p] = cs[p];
      el.dataset.fb = String(fs / cq / size);
      if (lh) el.style.lineHeight = String(lh / fs); // a ratio: the lines grow with the letters
    }
    if (nested) for (const p of BOX_PROPS) el.style[p] = cs[p];
    const ph = el.cloneNode(false);
    for (const a of ["data-slot", "data-text", "data-frame", "data-c", "data-fk", "data-free", "src", "poster", "id"]) ph.removeAttribute(a);
    ph.classList.remove("selslot", "editing", "cur");
    ph.classList.add("fph");
    Object.assign(ph.style, { width: b.w + "cqw", height: b.h + "cqw", flex: "none", visibility: "hidden", transform: "none" });
    el.replaceWith(ph);
    pg.append(el);
    el._ph = ph;
    el.dataset.free = key;
    el.classList.add("ff");
    const f = { x: b.x, y: b.y, w: b.w, h: b.h, r, z: 0 };
    if (frameKind(key) === "t") f.k = 1;
    if (frameKind(key) === "s") liftTexts(pg);
    return f;
  }

  /** Words stay over photos (a moved photo frame is positioned now; the words may not have been). Words inside a theme
   *  wrapper lift the wrapper (it may be what stacks them), unless the wrapper holds photos too. */
  function liftTexts(pg) {
    const up = el => {
      const cs = getComputedStyle(el);
      if (cs.position === "static") el.style.position = "relative";
      if (cs.zIndex === "auto" || +cs.zIndex < 500) el.style.zIndex = "500";
    };
    for (const el of pg.querySelectorAll("[data-text]")) {
      if (el.dataset.free || el.classList.contains("where")) continue;
      up(el);
      let top = el;
      while (top.parentElement && top.parentElement !== pg) top = top.parentElement;
      if (top !== el && top.parentElement === pg && !top.querySelector("[data-slot]")) up(top);
    }
  }

  /** Puts a lifted frame at [f]: text frames take only a width (their height follows the words) and their letters times k. */
  function place(el, f, size = 1) {
    const s = el.style;
    s.left = f.x.toFixed(3) + "cqw";
    s.top = f.y.toFixed(3) + "cqw";
    s.width = f.w.toFixed(3) + "cqw";
    if (frameKind(el.dataset.free) === "t") {
      s.height = "auto";
      s.fontSize = (+el.dataset.fb * (f.k || 1) * size).toFixed(3) + "cqw";
      s.zIndex = String(500 + (f.z || 0));
    } else {
      s.height = f.h.toFixed(3) + "cqw";
      s.zIndex = String(1 + (f.z || 0));
    }
    s.transform = f.r ? `rotate(${f.r}deg)` : "none";
    el._f = { ...f };
    for (const im of el.querySelectorAll("[data-rot]")) fitRot(im);
  }

  /** A frame's box on the page {cx, cy, w, h, r}: a lifted one where it is now (text: its height measured), else its home. */
  function boxOf(pg, el) {
    if (el._f) return window.Free.toBox({ ...el._f, h: frameKind(el.dataset.free) === "t" ? el.offsetHeight / cqOf(pg) : el._f.h });
    return { ...window.Free.toBox(homeBox(pg, el)), r: themeAngle(el) };
  }
  const pageH = pg => pg.offsetHeight / cqOf(pg);

  /** fill() + layout: the page's free frames go where they were left (render time: the words' size is applied after). */
  function applyFree(pg, spec) {
    const free = spec && spec.free;
    if (!free) return;
    for (const key of Object.keys(free)) {
      const el = frameEl(pg, key);
      if (!el) continue;
      float(pg, el, key, 1);
      place(el, free[key], 1);
    }
  }

  /** After the words got their final size: a text frame that grew past the page edge is moved back in (shown only). */
  function settleFree(pg) {
    const W = 100, H = pageH(pg);
    for (const el of pg.querySelectorAll(".ff")) {
      const b = boxOf(pg, el), c = window.Free.clamp(b, W, H);
      if (Math.abs(c.cx - b.cx) + Math.abs(c.cy - b.cy) > 0.01) {
        el.style.left = (c.cx - c.w / 2).toFixed(3) + "cqw";
        el.style.top = (c.cy - c.h / 2).toFixed(3) + "cqw";
      }
    }
    laps(pg);
  }

  /** A turned photo inside its frame: enlarged so the frame has no empty corner. */
  function fitRot(el) {
    const r = +(el.dataset.rot || 0);
    if (!r) { el.style.transform = ""; return; }
    el.style.transform = `rotate(${r}deg) scale(${window.Free.coverScale(el.offsetWidth, el.offsetHeight, r).toFixed(4)})`;
    if (el.parentElement) el.parentElement.style.overflow = "hidden";
  }

  /** Where two photo frames overlap, a thin line of the page's colour runs round the upper one, only over the lower one:
   *  an empty box at the upper frame's place inside the lower frame (it clips), with a paper-coloured ring. */
  function laps(pg) {
    for (const l of pg.querySelectorAll(".lap")) l.remove();
    const frames = [...pg.querySelectorAll("[data-slot]")].map(im => (im.parentElement === pg ? im : im.parentElement));
    if (!frames.some(f => f._f)) return;
    const F = window.Free, cq = cqOf(pg), paper = getComputedStyle(pg).backgroundColor;
    const color = !paper || paper === "rgba(0, 0, 0, 0)" || paper === "transparent" ? "#fff" : paper;
    const zOf = el => (el._f ? 1 + (el._f.z || 0) : 0);
    const order = frames.map((el, i) => ({ el, i, b: boxOf(pg, el), z: zOf(el) })).sort((a, b) => a.z - b.z || a.i - b.i);
    for (let i = 0; i < order.length; i++) for (let j = i + 1; j < order.length; j++) {
      const A = order[i], B = order[j];
      if (A.el.tagName === "IMG" || A.el.tagName === "VIDEO") continue;
      const ea = F.extent(A.b), eb = F.extent(B.b);
      if (Math.abs(A.b.cx - B.b.cx) >= ea.ex + eb.ex || Math.abs(A.b.cy - B.b.cy) >= ea.ey + eb.ey) continue;
      const [lx, ly] = F.toLocal(B.b.cx - A.b.cx, B.b.cy - A.b.cy, A.b.r);
      const lap = document.createElement("div");
      lap.className = "lap";
      Object.assign(lap.style, {
        left: (A.b.w / 2 + lx - B.b.w / 2 - A.el.clientLeft / cq).toFixed(3) + "cqw", top: (A.b.h / 2 + ly - B.b.h / 2 - A.el.clientTop / cq).toFixed(3) + "cqw",
        width: B.b.w.toFixed(3) + "cqw", height: B.b.h.toFixed(3) + "cqw", transform: `rotate(${(B.b.r - A.b.r).toFixed(2)}deg)`, boxShadow: `0 0 0 .5cqw ${color}`,
      });
      if (getComputedStyle(A.el).position === "static") A.el.style.position = "relative";
      A.el.style.overflow = "hidden";
      A.el.append(lap);
    }
  }

  function renderToc(el, json) {
    let rows = [];
    try { rows = JSON.parse(json); } catch (e) { return; }
    for (const r of rows) {
      const row = document.createElement("div"), pg = document.createElement("b"), t = document.createElement("span"), sub = document.createElement("i");
      row.className = "tr";
      pg.textContent = r.r || "";
      t.textContent = r.t || "";
      sub.textContent = (r.s || []).join(" · ");
      t.append(sub);
      row.append(pg, t);
      el.append(row);
    }
  }

  /** "Banff Jasper" -> two block lines, the second indented; one word stays one line. The text content keeps its space (editing). */
  function stagger(el) {
    const t = (el.textContent || "").trim(), words = t.split(/\s+/);
    if (words.length < 2) return;
    let at = 1, best = 1e9;
    for (let i = 1; i < words.length; i++) {
      const d = Math.abs(words.slice(0, i).join(" ").length - words.slice(i).join(" ").length);
      if (d < best) { best = d; at = i; }
    }
    const a = document.createElement("span"), b = document.createElement("span");
    a.textContent = words.slice(0, at).join(" ") + " ";
    b.textContent = words.slice(at).join(" ");
    el.textContent = "";
    el.append(a, b);
  }

  const NAMES = ["첫째", "둘째", "셋째", "넷째", "다섯째", "여섯째", "일곱째", "여덟째", "아홉째", "열째"];
  const WD = ["일", "월", "화", "수", "목", "금", "토"];
  function renderIndex(el, days) {
    // two columns, split by day count (mockup: days 1-2 left, 3 right)
    const cols = [document.createElement("div"), document.createElement("div")];
    days.forEach((d, i) => {
      const col = cols[i < Math.ceil(days.length / 2) ? 0 : 1];
      const dt = new Date(d.day + "T00:00:00");
      const head = document.createElement("span");
      head.className = "sm" + (col.childElementCount ? " g" : "");
      head.textContent = `${d.day.slice(5).replace("-", ".")} ${WD[dt.getDay()]} · ${NAMES[i] || i + 1 + "번째"} 날`;
      col.append(head);
      for (const s of d.stops) {
        const row = document.createElement("span");
        row.className = "cp";
        const t = document.createElement("span");
        t.className = "lb";
        t.textContent = s.time;
        row.append(t, s.place || "");
        col.append(row);
      }
    });
    el.replaceChildren(...cols);
  }

  // big display words (cover titles) shrink until they fit the page width
  function fitBig(pg) {
    for (const el of pg.querySelectorAll(".big")) {
      let fs = parseFloat(getComputedStyle(el).fontSize);
      const max = pg.clientWidth * 0.94;
      while ((el.scrollWidth > max || el.scrollWidth > el.clientWidth + 1) && fs > 10) { fs *= 0.92; el.style.fontSize = fs + "px"; }
      el.scrollLeft = 0;
    }
    // a one-line title the person typed longer than the AI's (or in a wider font) shrinks to end inside the page
    for (const el of pg.querySelectorAll('[data-text="title"]')) {
      if (!pg.clientWidth || !el.textContent.trim() || el.classList.contains("big")) continue; // .big has its own fit above
      // start from the size before any fit (sizeText's, or the theme's), kept on the element
      if (el.dataset.fs0 === undefined) el.dataset.fs0 = el.style.fontSize;
      el.style.fontSize = el.dataset.fs0;
      let fs = parseFloat(getComputedStyle(el).fontSize);
      const pr = pg.getBoundingClientRect(), pad = pr.width * 0.03;
      // one-line titles must end inside the page; wrapping ones may take two lines at most
      // (contenteditable rewrites white-space to keep spaces; text-wrap-mode still says nowrap)
      const cs = getComputedStyle(el), nowrap = cs.whiteSpace === "nowrap" || cs.textWrapMode === "nowrap";
      const out = () => {
        // a one-line title is measured by its letters: a centred one lies in a box as wide as the page (left:0;right:0),
        // which always "sticks out" and shrank the title to the 8 px floor
        const rg = document.createRange();
        rg.selectNodeContents(el);
        const r = nowrap ? rg.getBoundingClientRect() : el.getBoundingClientRect();
        if (el.scrollWidth > el.clientWidth + 1) return true; // text wider than its own box (fixed-width grid cells)
        return nowrap ? r.left < pr.left + pad * 0.5 - 1 || r.right > pr.right - pad : r.height > fs * 2.7;
      };
      while (out() && fs > 8) { fs *= 0.94; el.style.fontSize = (fs / pg.clientWidth * 100) + "cqw"; }
      el.scrollLeft = 0;
      pg.scrollLeft = 0; // the caret scrolls an overflow:hidden page sideways
    }
  }

  // ----- fonts that are downloaded, not bundled (app/lib/book/font_store.dart keeps them under /fonts/) -----
  const FONT_FILES = {
    // the pickable ones (operator 12-04)
    "Gaegu": [["Gaegu-Light.woff2", "100 300", "112%"], ["Gaegu-Regular.woff2", "400 500", "112%"], ["Gaegu-Bold.woff2", "600 900", "112%"]],
    "Diphylleia": [["Diphylleia-Regular.woff2", "100 900"]],
    "NanumSquare Neo": [["NanumSquareNeo-aLt.woff2", "100 300"], ["NanumSquareNeo-bRg.woff2", "400 500"], ["NanumSquareNeo-cBd.woff2", "600 700"], ["NanumSquareNeo-dEb.woff2", "800 900"]],
    "LINE Seed KR": [["LINESeedKR-Th.woff2", "100 300"], ["LINESeedKR-Rg.woff2", "400 500"], ["LINESeedKR-Bd.woff2", "600 900"]],
    "Sunflower": [["Sunflower-Light.woff2", "100 400"], ["Sunflower-Medium.woff2", "500 600"], ["Sunflower-Bold.woff2", "700 900"]],
    "Orbit": [["Orbit-Regular.woff2", "100 900"]],
    "Yeon Sung": [["YeonSung-Regular.woff2", "100 900", "108%"]],
    // retired picks: hidden from 다듬기, kept so a book that chose one still draws in it
    "Gowun Batang": [["GowunBatang-Regular.woff2", "100 500"], ["GowunBatang-Bold.woff2", "600 900"]],
    "Gowun Dodum": [["GowunDodum-Regular.woff2", "100 900"]],
    "Do Hyeon": [["DoHyeon-Regular.woff2", "100 900"]],
    "IBM Plex Sans KR": [["IBMPlexSansKR-Regular.woff2", "100 500"], ["IBMPlexSansKR-SemiBold.woff2", "600 900"]],
    "Nanum Myeongjo": [["NanumMyeongjo-Regular.woff2", "100 500"], ["NanumMyeongjo-Bold.woff2", "600 900"]],
    "Hahmlet": [["Hahmlet.woff2", "100 900"]],
    "Jua": [["Jua-Regular.woff2", "100 900"]],
    "Hi Melody": [["HiMelody-Regular.woff2", "100 900", "112%"]],
    "Poor Story": [["PoorStory-Regular.woff2", "100 900", "108%"]],
    "Nanum Pen Script": [["NanumPenScript-Regular.woff2", "100 900", "128%"]],
  };
  // the pen font a theme writes its notes in (--f2): fetched with the theme, the stack falls back to the sans meanwhile
  const THEME_FONT = { album: "Yeon Sung", c: "Gaegu" };
  const fontReady = new Set();
  /** True when [family] can be used now: a bundled one always; a downloaded one once its files are in the app's storage (then
   *  its @font-face is added once). False = not there (yet): the theme's own font stays, the app renders again when it arrives. */
  async function ensureFont(family) {
    const files = FONT_FILES[family];
    if (!family || !files || fontReady.has(family)) return true;
    try {
      for (const [file] of files) {
        const r = await fetch("/fonts/" + file, { method: "HEAD", cache: "no-store" });
        if (!r.ok) return false;
      }
      const st = document.createElement("style");
      st.textContent = files.map(([file, w, adj]) => `@font-face{font-family:"${family}";font-weight:${w};src:url(/fonts/${file})${adj ? `;size-adjust:${adj}` : ""}}`).join("");
      document.head.append(st);
      fontReady.add(family);
      return true;
    } catch (e) {
      return false;
    }
  }

  // ----- 다듬기 style: font for the whole book, size of the small text, the cover's colour -----
  function applyFont(book, fontOk) {
    const f = book.style && book.style.font && fontOk ? book.style.font : null, b = document.body.style;
    // one font for every text role (operator 12-02): the theme's second face (--f2: body serif, pen) and its figures (--fn)
    // follow the choice too; "테마 기본" gives each theme its own pairing back
    if (f) { for (const v of ["--f", "--f2", "--fn"]) b.setProperty(v, `"${f}","Pretendard",sans-serif`); b.fontSynthesis = "none"; }
    else { for (const v of ["--f", "--f2", "--fn"]) b.removeProperty(v); b.fontSynthesis = ""; }
  }

  // 가늘게 · 보통 · 굵게 (book.style.weight -1|0|1): each face's weights. [lo, hi] = a variable face, moved -100 / +150 inside
  // its axis (never under 300); a list = the faces' weight ranges (as declared in @font-face), moved one face along it.
  // Faces with one weight are not here: they stay as they are.
  const BUNDLED_WEIGHTS = {
    "Pretendard": [45, 920], "Inter Tight": [100, 900],
    "MaruBuri": [[300, 300], [400, 400], [600, 600], [700, 900]],
    "SUIT": [[400, 400], [500, 500], [700, 700], [800, 800]], "Spoqa Han Sans Neo": [[400, 400], [500, 500], [700, 700]],
  };
  function weightsOf(fam) {
    if (BUNDLED_WEIGHTS[fam]) return BUNDLED_WEIGHTS[fam];
    const files = FONT_FILES[fam];
    return files && files.length > 1 ? files.map(([, r]) => r.split(" ").map(Number)) : null;
  }
  /** The weight [w] of a text in [fam] becomes one step [d] lighter or heavier; null = nothing to move. */
  function stepWeight(fam, w, d) {
    const W = weightsOf(fam);
    if (!W || !d) return null;
    if (typeof W[0] === "number") return Math.max(Math.max(W[0], 300), Math.min(W[1], w + (d < 0 ? -100 : 150)));
    const dist = ([lo, hi]) => (w < lo ? lo - w : w > hi ? w - hi : 0);
    let i = 0;
    W.forEach((r, k) => { if (dist(r) < dist(W[i])) i = k; });
    const [lo, hi] = W[Math.max(0, Math.min(W.length - 1, i + d))];
    return Math.min(hi, Math.max(lo, 300)); // the face's own weight, not under 300 (a Light face declared from 100)
  }
  window.stepWeight = stepWeight; // tests
  /** Every text one weight step lighter or heavier: like sizeText, read every weight first, then write them (one layout). */
  function weightText(pgs, d) {
    if (!d) return;
    const jobs = [];
    for (const pg of pgs) {
      for (const el of pg.querySelectorAll("[data-text]")) {
        if (!el.textContent) continue;
        const cs = getComputedStyle(el), n = stepWeight(cs.fontFamily.split(",")[0].trim().replace(/["']/g, ""), +cs.fontWeight, d);
        if (n != null) jobs.push([el, n]);
      }
    }
    for (const [el, n] of jobs) el.style.fontWeight = String(n);
  }

  /** Every text on every page (titles, body, captions, place captions) times k, kept in cqw so a resize keeps the ratio.
   *  Each role keeps its own size, so titles stay bigger than body. Two passes over the whole book (read every size, then
   *  write them): a size change on a long book costs one layout, not one per text. */
  function sizeText(pgs, k) {
    k = k || 1;
    const jobs = [];
    for (const pg of pgs) {
      const w = pg.clientWidth;
      if (!w) continue;
      for (const el of pg.querySelectorAll("[data-text]")) {
        const fs = parseFloat(getComputedStyle(el).fontSize);
        if (fs) jobs.push([el, fs, w]);
      }
    }
    for (const [el, fs, w] of jobs) {
      el.dataset.sk = String(fs);
      el.dataset.cur = String(fs * k);
      if (k !== 1) el.style.fontSize = (fs * k / w * 100).toFixed(3) + "cqw";
    }
  }

  /** A text that sticks out of its page, runs into the one under it or onto a photo shrinks (never under 80% of its own size). At most four
   *  rounds, each reads every rect first and then writes only the ones that stick out: about five layouts for the book. */
  function fitOverflow(pgs) {
    const items = [];
    for (const pg of pgs) {
      const w = pg.clientWidth;
      if (!w) continue;
      pg._photos = [...pg.querySelectorAll(".ph")];
      for (const el of pg.querySelectorAll("[data-text][data-sk]")) items.push({ pg, el, w, cur: parseFloat(el.dataset.cur), floor: parseFloat(el.dataset.sk) * 0.8 });
    }
    let active = items;
    for (let round = 0; round < 4 && active.length; round++) {
      const prs = new Map();
      const out = active.filter(it => {
        if (it.cur <= it.floor) return false;
        if (!prs.has(it.pg)) prs.set(it.pg, it.pg.getBoundingClientRect());
        const pr = prs.get(it.pg), r = it.el.getBoundingClientRect();
        // a long text also stops above the folio, and above a photo that starts below it (the magazine's article pages)
        if (it.el.classList.contains("bd") && it.pg.classList.contains("fo") && r.bottom > pr.bottom - pr.width * 0.09) return true;
        if (!it.el.dataset.free && it.pg._photos.some(p => { const q = p.getBoundingClientRect(); return !p.contains(it.el) && q.top > r.top + 4 && r.bottom > q.top && r.left < q.right && q.left < r.right; })) return true;
        if (it.pg.dataset.page !== "0" && items.some(o => {
          if (o.pg !== it.pg || o.el === it.el || !o.el.textContent.trim() || o.el.contains(it.el) || it.el.contains(o.el)) return false;
          const q = o.el.getBoundingClientRect();
          return q.top > r.top + it.cur * 0.8 && r.bottom > q.top + 1 && r.left < q.right - 1 && q.left < r.right - 1;
        })) return true;
        // columns that ran out of room go on beside the page
        if (it.el.scrollWidth > it.el.clientWidth + 2 && getComputedStyle(it.el).columnCount !== "auto") return true;
        return r.bottom > pr.bottom - 1 || r.right > pr.right + 1 || (it.el.scrollHeight > it.el.clientHeight + 1 && getComputedStyle(it.el).overflow === "hidden");
      });
      for (const it of out) {
        it.cur = Math.max(it.floor, it.cur * 0.94);
        it.el.style.fontSize = (it.cur / it.w * 100).toFixed(3) + "cqw";
      }
      active = out;
    }
  }

  const lum = h => {
    const n = parseInt(h.slice(1), 16);
    const c = [n >> 16, (n >> 8) & 255, n & 255].map(v => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; });
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
  };
  /** White text when it reads better on the colour than near-black does (WCAG contrast). */
  window.whiteOn = h => 1.05 / (lum(h) + 0.05) >= (lum(h) + 0.05) / (lum("#161616") + 0.05);

  /** Whether a page shows its paper (photos cover less than 85% of it): a full-bleed cover has no colour to pick. */
  function paperShows(pg) {
    const pr = pg.getBoundingClientRect(), area = pr.width * pr.height;
    if (!area) return true;
    let ph = 0;
    for (const im of pg.querySelectorAll("[data-slot]")) { const r = im.getBoundingClientRect(); ph += r.width * r.height; }
    return ph / area < 0.85;
  }

  function coverColor(pg, c) {
    if (!c) return;
    const white = window.whiteOn(c), ink = white ? "#ffffff" : "#161616";
    const soft = white ? "rgba(255,255,255,.78)" : "rgba(22,22,22,.68)";
    for (const v of ["--paper", "--cloth", "--kraft", "--edge"]) pg.style.setProperty(v, c);
    for (const v of ["--ink", "--kink"]) pg.style.setProperty(v, ink);
    for (const v of ["--soft", "--dim"]) pg.style.setProperty(v, soft);
    pg.style.background = c;
    pg.style.color = ink;
  }

  // ----- cover lettering 2 (cover2.css): what the title needs to know of its photo and its own length -----
  /** Title size (cqw) and tracking (em) by its letters: a two-letter place gets the largest, long titles two lines. */
  function titleType(title, serif) {
    const n = [...title.replace(/\s/g, "")].length;
    const size = n <= 2 ? 14 : n === 3 ? 13 : n === 4 ? 12 : n === 5 ? 11 : n <= 7 ? 10 : n <= 9 ? 9.2 : 8.6;
    const wide = n <= 2 ? 0.12 : n === 3 ? 0.07 : n === 4 ? 0.03 : 0;
    return { size, track: serif ? wide : wide / 2 - 0.01 };
  }
  window.titleType = titleType; // tests
  /** The photo's own colour (its strongest hue among 30-degree bins), deep enough to read on [paper] at 7:1; null = a grey photo
   *  or one that cannot be read. */
  function photoInk(im, paper) {
    const W = 24, H = 32, cv = document.createElement("canvas");
    cv.width = W; cv.height = H;
    let d;
    try { const c = cv.getContext("2d"); c.drawImage(im, 0, 0, W, H); d = c.getImageData(0, 0, W, H).data; } catch { return null; }
    const bins = Array.from({ length: 12 }, () => [0, 0, 0]);
    for (let i = 0; i < d.length; i += 4) {
      const r = d[i] / 255, g = d[i + 1] / 255, b = d[i + 2] / 255, mx = Math.max(r, g, b), mn = Math.min(r, g, b), df = mx - mn, s = mx ? df / mx : 0;
      if (s <= 0.25 || mx <= 0.2) continue;
      const h = ((mx === r ? (g - b) / df + 6 : mx === g ? (b - r) / df + 2 : (r - g) / df + 4) % 6) / 6, k = bins[Math.floor(h * 12) % 12];
      k[0] += s; k[1] += s * h; k[2] += s * s;
    }
    const [w, hs, ss] = bins.reduce((a, b) => (b[0] > a[0] ? b : a));
    if (w < W * H * 0.04) return null;
    const h = hs / w, sat = Math.min(0.5, ss / w * 0.75);
    for (let l = 0.24; l > 0.06; l -= 0.02) {
      const f = n => { const k = (n + h * 12) % 12; return Math.round(255 * (l - sat * Math.min(l, 1 - l) * Math.max(-1, Math.min(k - 3, 9 - k, 1)))); };
      const hex = "#" + [f(0), f(8), f(4)].map(v => v.toString(16).padStart(2, "0")).join("");
      if ((lum(paper) + 0.05) / (lum(hex) + 0.05) >= 7) return hex;
    }
    return null;
  }
  function typeTitle(pg, el) {
    const t = titleType(el.textContent, getComputedStyle(el).fontFamily.includes("Buri"));
    pg.style.setProperty("--tl", t.size + "cqw");
    pg.style.setProperty("--tk", t.track.toFixed(3) + "em");
  }
  /** A title of two lines pushes the date under it down (margin, so the theme's own place comes back with a shorter title). */
  function settleDate(pg) {
    const t = pg.querySelector('[data-text="title"]'), d = pg.querySelector('[data-text="period"]');
    if (!t || !d || t.dataset.free || d.dataset.free || !pg.clientWidth) return;
    d.style.marginTop = "";
    const r = t.getBoundingClientRect(), q = d.getBoundingClientRect(), k = pg.getBoundingClientRect().width / pg.clientWidth;
    if (q.top > r.top && q.top < r.bottom && q.left < r.right && r.left < q.right) d.style.marginTop = ((r.bottom - q.top) / k / pg.clientWidth * 100).toFixed(2) + "cqw";
  }
  async function typeCover(pg, theme, chosen) {
    const el = pg.querySelector('[data-text="title"]');
    if (!el) return;
    pg.classList.add("ct2");
    typeTitle(pg, el);
    const im = pg.querySelector("img[data-slot]"), paper = getComputedStyle(pg).getPropertyValue("--paper").trim();
    // a colour picked for the cover brings its own ink (the album's --edge takes the picked colour too); the album keeps its navy
    if (chosen) pg.style.setProperty("--ci", "var(--ink)");
    if (chosen || theme === "album" || !im || !/^#[0-9a-f]{6}$/i.test(paper)) return;
    im.loading = "eager";
    await Promise.race([im.decode().catch(() => {}), new Promise(r => setTimeout(r, 1500))]);
    const ink = im.naturalWidth ? photoInk(im, paper) : null;
    if (ink) pg.style.setProperty("--ci", ink);
  }

  const seen = new IntersectionObserver(es => {
    for (const e of es) for (const v of e.target.querySelectorAll("video[data-clip]")) e.isIntersecting && !document.hidden ? v.play().catch(() => {}) : v.pause();
  }, { threshold: 0.6 });
  // hidden (screen off, app in the background, another screen on top): no clip decodes; back: the visible one plays
  document.addEventListener("visibilitychange", () => {
    for (const v of document.querySelectorAll("video[data-clip]")) v.pause();
    if (!document.hidden) for (const pg of document.querySelectorAll(".pg")) { seen.unobserve(pg); seen.observe(pg); }
  });

  /** The page index at the left edge of what the reader shows now (0 = cover). */
  function shownPage(root) {
    const sheets = root.querySelectorAll(".sheet");
    if (!sheets.length || !root.clientWidth) return 0;
    const sh = sheets[Math.round(root.scrollLeft / root.clientWidth)] || sheets[0];
    const p = sh.querySelector(".pg[data-page]");
    return p ? +p.dataset.page : 0;
  }

  /** The reader: which page(s) are on screen ("표지", "3", "3–4") of how many. */
  function tellPage(root) {
    const sheets = root.querySelectorAll(".sheet");
    const sh = sheets[Math.round(root.scrollLeft / Math.max(1, root.clientWidth))];
    if (!sh) return;
    const ns = [...sh.querySelectorAll(".pg[data-page]")].map(p => +p.dataset.page);
    const label = ns.length === 0 ? "" : ns[0] === 0 ? "표지" : ns.length > 1 ? `${ns[0]}–${ns[ns.length - 1]}` : `${ns[0]}`;
    bridge("page", { label, total: current ? current.pages.length - 1 + (current.locked ? current.locked.count : 0) : 0, at: [...sheets].indexOf(sh) });
  }

  // the reader: a tap on the left or right quarter turns the page, one in the middle shows or hides the bars
  document.addEventListener("click", e => {
    if (!reader || edit) return;
    if (pressed) { pressed = false; return; }
    const root = document.getElementById("book"), x = e.clientX / innerWidth;
    const go = d => root.scrollTo({ left: (Math.round(root.scrollLeft / root.clientWidth) + d) * root.clientWidth, behavior: "smooth" });
    if (x < 0.25) go(-1);
    else if (x > 0.75) go(1);
    else bridge("tapMiddle", {});
  });

  window.renderBook = async function (book, opts = {}) {
    // the old pages stop taking edits now: their events would land on a page that is about to change
    if (window.editMode) window.editMode(null);
    current = book;
    await loadTheme(book.theme);
    document.body.classList.toggle("export", !!opts.exportMode);
    document.body.classList.toggle("tone", !!book.toneMatch);
    if (THEME_FONT[book.theme]) await ensureFont(THEME_FONT[book.theme]);
    applyFont(book, await ensureFont(book.style && book.style.font));
    // a redraw builds the new pages under the old ones and swaps when they are ready: no blank flash on a font change
    const old = document.getElementById("book");
    const keep = opts.page != null ? opts.page : old.children.length ? shownPage(old) : 0;
    const root = old.cloneNode(false);
    root.style.cssText = "position:absolute;inset:0;visibility:hidden";
    old.after(root);
    // spread: an open book - the cover on the right with the inside cover blank, then 1|2, 3|4 (export: one page)
    const spread = !!opts.spread && !opts.exportMode;
    document.body.classList.toggle("spread", spread);
    let sheet = null;
    (book.locked ? [...book.pages, null] : book.pages).forEach((spec, n) => {
      const t = spec && document.getElementById(spec.layout);
      if (spec && !t) return;
      if (!spread || n % 2 === 1 || n === 0) {
        sheet = document.createElement("div");
        sheet.className = spread ? "sheet two" : "sheet";
        root.append(sheet);
        if (spread && n === 0) { const blank = document.createElement("div"); blank.className = "pg blank left"; sheet.append(blank); }
      }
      const pg = spec ? t.content.firstElementChild.cloneNode(true) : lockPage(book);
      if (spec) fill(pg, spec, book, n); else pg.dataset.page = n;
      if (spread) pg.classList.add(n % 2 === 1 ? "left" : "right");
      sheet.append(pg);
      seen.observe(pg);
      let timer = null;
      pg.addEventListener("pointerdown", () => { pressed = false; timer = setTimeout(() => { pressed = true; bridge("longPress", { page: n }); }, 550); });
      for (const ev of ["pointerup", "pointercancel", "pointerleave"]) pg.addEventListener(ev, () => clearTimeout(timer));
    });
    if (spread) { const b0 = root.querySelector(".pg.blank"), p0 = root.querySelector(".pg[data-page]"); if (b0 && p0) b0.style.setProperty("--ratio", p0.style.getPropertyValue("--ratio")); }
    // the layout asks for the fonts of these pages; ready only then means "they are here" (before it, the first book was
    // measured in a stand-in font and long words ended past their place)
    void root.offsetHeight;
    await Promise.race([document.fonts.ready, new Promise(r => setTimeout(r, 4000))]);
    const st = book.style || {};
    const pgs = [...root.querySelectorAll(".pg[data-page]")];
    if (pgs[0]) coverColor(pgs[0], st.cover);
    if (book.coverType === 2) // every cover page: the cover step of 다듬기 draws all the designs as one book
      await Promise.all(pgs.filter(pg => /\/(c\d$|c-|cover-)/.test((book.pages[+pg.dataset.page] || {}).layout)).map(pg => typeCover(pg, book.theme, pg === pgs[0] && st.cover)));
    if (st.page) pgs.slice(1).forEach(pg => { if (!pg.classList.contains("route")) coverColor(pg, st.page); }); // every inner page, ink follows
    for (const pg of pgs) applyFree(pg, book.pages[+pg.dataset.page]); // after the colours (the words keep their ink), before the size
    weightText(pgs, st.weight); // before the size and the fits: a heavier face is wider
    sizeText(pgs, st.size); // before the fit: a larger size must still fit
    pgs.forEach(fitBig);
    fitOverflow(pgs);
    for (const pg of pgs) if (pg.classList.contains("ct2")) settleDate(pg);
    // the place lines sit on their photo's frame: a frame that is not positioned by its theme is made so now that the pages are
    // attached (a detached node answers "" to getComputedStyle)
    const wheres = [...root.querySelectorAll(".where")].map(w => [w, w.parentElement]).filter(([, f]) => f && !f.classList.contains("pg"));
    const statics = wheres.filter(([, f]) => getComputedStyle(f).position === "static");
    for (const [, f] of statics) f.style.position = "relative";
    pgs.forEach(settleWhere);
    for (const im of root.querySelectorAll("[data-rot]")) if (im.dataset.rot) fitRot(im);
    for (const pg of pgs) if (pg.querySelector(".ff")) settleFree(pg);
    // land on the same page as before; its photos decode before the swap
    const target = pgs.find(p => +p.dataset.page === keep) || pgs[0];
    const sh = target ? target.closest(".sheet") : null;
    if (opts.page != null) [...root.children].forEach(x => (x.style.display = x === sh ? "" : "none"));
    if (sh) {
      root.scrollLeft = [...root.children].indexOf(sh) * root.clientWidth;
      const imgs = [...sh.querySelectorAll("img")];
      imgs.forEach(i => (i.loading = "eager"));
      await Promise.race([Promise.all(imgs.map(i => i.decode().catch(() => {}))), new Promise(r => setTimeout(r, 700))]);
    }
    old.remove();
    root.style.cssText = "";
    if (sh) root.scrollLeft = [...root.children].indexOf(sh) * root.clientWidth;
    edit = null;
    reader = !!opts.reader && !opts.exportMode;
    if (reader) {
      let t = null;
      root.addEventListener("scroll", () => { clearTimeout(t); t = setTimeout(() => tellPage(root), 140); });
      tellPage(root);
    }
    bridge("rendered", { pages: book.pages.length, coverPaper: pgs[0] ? paperShows(pgs[0]) : false });
  };

  /** Export: show one page alone (Flutter screenshots it), video slots as posters. */
  window.showPage = async function (n) {
    const sheets = document.querySelectorAll(".sheet");
    sheets.forEach((s, i) => (s.style.display = i === n ? "" : "none"));
    for (const v of document.querySelectorAll("video[data-clip]")) v.pause();
    // lazy photos of the shown page must be decoded before Flutter takes the screenshot
    const imgs = sheets[n] ? [...sheets[n].querySelectorAll("img")] : [];
    for (const i of imgs) i.loading = "eager";
    await Promise.all(imgs.map(i => (i.complete ? i.decode() : new Promise(r => { i.onload = i.onerror = r; })).catch(() => {})));
    return new Promise(r => requestAnimationFrame(() => requestAnimationFrame(() => r(true))));
  };

  window.currentBook = () => current;

  // ----- 다듬기 editing on the shown page (Flutter: showPage(n) then editMode) -----
  // "text": tap a word -> bridge("edit", {page, key, value, keys}); Flutter types it in a field above the keyboard and calls
  //         liveText / focusText / blurText here; bridge("fields", {page, keys}) lists the editable words of the shown page
  // "photo": tap a photo to select it -> bridge("slot", {page, slot}); drag the selected one to move what shows
  //          -> bridge("crop", {page, slot, pos})
  let edit = null;

  /** Typing: the page (one translate+scale) grows around the words so they stay readable above the keyboard (r39-C).
   *  The scale comes from the text size (about 17 px on screen, 1.0-1.8x) and holds while typing; only the position is
   *  recomputed, after a resize settles (80 ms) or when the words wrap onto another line. */
  const EASE_IN = "cubic-bezier(.2,.8,.2,1)", EASE_OUT = "cubic-bezier(.3,0,.2,1)";
  const reduced = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
  let zs = null; // what is applied now: { tx, ty, k, lines }
  const lineCount = el => {
    const cs = getComputedStyle(el), fs = parseFloat(cs.fontSize) || 16;
    return Math.max(1, Math.round(el.getBoundingClientRect().height / (parseFloat(cs.lineHeight) || fs * 1.4)));
  };
  /** [how]: "enter" (first zoom), "move" (next word: 220 ms) or "stay" (follow a resize or a new line: no animation). */
  function zoomTo(pg, el, how) {
    const cs = getComputedStyle(el), fs = parseFloat(cs.fontSize) || 16;
    const pr = pg.getBoundingClientRect(), er = el.getBoundingClientRect();
    const k0 = zs ? zs.k : 1, tx0 = zs ? zs.tx : 0, ty0 = zs ? zs.ty : 0;
    // where the page and the words sit without the transform (origin is 0 0, so the page's corner only moves by t)
    const px = pr.left - tx0, py = pr.top - ty0;
    const cx = (er.left + er.width / 2 - pr.left) / k0, cy = (er.top + er.height / 2 - pr.top) / k0;
    const k = how === "stay" && zs ? zs.k : Math.min(1.8, Math.max(1, 17 / fs));
    if (k < 1.05) return unzoom(pg);
    const tx = innerWidth / 2 - px - cx * k, ty = innerHeight / 2 - py - cy * k;
    const ms = how === "enter" ? 320 : how === "move" ? 220 : 0;
    if (reduced()) {
      pg.style.transition = "none";
      pg.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 150 });
    } else pg.style.transition = ms ? `transform ${ms}ms ${EASE_IN}` : "none";
    Object.assign(pg.style, { transformOrigin: "0 0", position: "relative", zIndex: 5,
      transform: `translate(${tx.toFixed(1)}px,${ty.toFixed(1)}px) scale(${k.toFixed(3)})` });
    zs = { tx, ty, k, lines: lineCount(el) };
  }
  function unzoom(pg) {
    if (!pg || !zs) return;
    zs = null;
    pg.style.transition = reduced() ? "none" : `transform 260ms ${EASE_OUT}`;
    pg.style.transform = "";
    if (reduced()) pg.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 150 });
  }
  // the keyboard opening (or closing) resizes the view: keep the words being typed in the middle, once it settles
  let curEl = null, settle = 0;
  addEventListener("resize", () => {
    clearTimeout(settle);
    settle = setTimeout(() => { if (edit && edit.mode === "text" && curEl && zs) zoomTo(edit.pg, curEl, "move"); }, 80);
  });
  const textEls = pg => [...pg.querySelectorAll("[data-text]")].filter(el => el.classList.contains("editing"));
  function pick(el) {
    if (curEl) curEl.classList.remove("cur");
    curEl = el;
    if (!el) return unzoom(edit && edit.pg);
    el.classList.add("cur");
    zoomTo(edit.pg, el, zs ? "move" : "enter");
    bridge("edit", { page: edit.n, key: el.dataset.text, value: el.textContent.replace(/\s+/g, " ").trim(), keys: textEls(edit.pg).map(x => x.dataset.text) });
  }
  const byKey = (n, key) => { const pg = document.querySelector(`.pg[data-page="${n}"]`); return pg && textEls(pg).find(x => x.dataset.text === key); };
  window.focusText = (n, key) => { const el = byKey(n, key); if (el && edit) pick(el); };
  window.blurText = () => { if (edit) pick(null); };
  window.liveText = (n, key, value) => {
    const el = byKey(n, key);
    if (!el) return;
    el.textContent = value;
    if (key === "title" && edit.pg.classList.contains("ct2")) typeTitle(edit.pg, el);
    if (key === "title") fitBig(edit.pg);
    if (key === "title" && edit.pg.classList.contains("ct2")) settleDate(edit.pg);
    if (curEl === el && zs && lineCount(el) !== zs.lines) zoomTo(edit.pg, el, "stay");
  };

  window.editMode = function (mode, n, slot) {
    const pg = n == null ? null : document.querySelector(`.pg[data-page="${n}"]`);
    for (const el of document.querySelectorAll(".editing")) { el.onclick = null; el.classList.remove("editing", "cur"); }
    curEl = null;
    for (const el of document.querySelectorAll(".selslot")) el.classList.remove("selslot");
    for (const el of document.querySelectorAll(".fsel,.fguide,.fang")) el.remove();
    if (edit) unzoom(edit.pg);
    if (edit && (!pg || edit.pg !== pg || !mode)) fitBook(true); // a page turn (or leaving) fits the page again
    if (n != null && n !== selPage) { selKey = null; selPage = n; } // a redraw of the same page keeps the selection
    edit = mode && pg ? { mode, n, slot: slot || 0, pg } : null;
    document.body.classList.toggle("photoedit", !!edit && mode === "photo");
    document.body.classList.toggle("frameedit", !!edit && mode === "frame");
    if (!edit) return;
    if (mode === "text") {
      for (const el of pg.querySelectorAll("[data-text]")) {
        if (!el.textContent.trim() || el.closest("[data-index]") || !el.offsetWidth) continue; // not there, or not shown
        el.classList.add("editing");
        el.onclick = ev => { ev.preventDefault(); pick(el); };
      }
      bridge("fields", { page: n, keys: textEls(pg).map(x => x.dataset.text) });
    } else if (mode === "photo") {
      // the photo's frame carries the mark (a ring drawn on the <img> itself sits under the picture)
      const sel = pg.querySelector(`[data-slot="${edit.slot}"]`);
      const box = sel && (sel.parentElement !== pg ? sel.parentElement : sel);
      if (box) {
        if (box !== sel && getComputedStyle(box).position === "static") box.style.position = "relative";
        box.classList.add("selslot");
      }
    } else if (mode === "frame") {
      tagFrames(pg);
      const el = selKey && pg.querySelector(`[data-fk="${CSS.escape(selKey)}"]`);
      if (el) select(el, false);
    }
  };

  // ----- touch: 사진 (move / zoom / turn the photo in its frame), 틀 (move / size / turn the frames), and the book itself -----
  const F = window.Free;
  const pts = new Map();
  let g = null; // 사진: the photo being moved
  let fg = null; // 틀: the frame being moved
  let zg = null; // two fingers on an empty spot: the page grows (1-3x)
  let bz = null; // the page's zoom now {k, tx, ty}
  let selKey = null, selPage = null; // 틀: the selected frame and its page
  let lastTap = null;
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const SLOP = 12; // px a single finger travels before a touch on a photo or frame moves it: a tap only selects (operator 12-04)
  const mid = ps => ({ x: ps.reduce((t, p) => t + p.x, 0) / ps.length, y: ps.reduce((t, p) => t + p.y, 0) / ps.length });
  const dist = (a, b) => Math.hypot(a.x - b.x, a.y - b.y) || 1;
  const angle = ps => Math.atan2(ps[1].y - ps[0].y, ps[1].x - ps[0].x) * 180 / Math.PI;
  const haptic = () => bridge("haptic", {});
  const snapped = (st, r) => { const a = F.snapAngle(r); if (a.hit && !st.snap) haptic(); st.snap = a.hit; return a.r; };

  // ----- the book: two fingers on an empty spot zoom and move the page inside the fixed preview; a double tap or 맞춤 fits it -----
  function zoomBook(pg, z, animate) {
    bz = z && z.k > 1.001 ? z : null;
    pg.style.transition = animate && !reduced() ? `transform 220ms ${EASE_OUT}` : "none";
    pg.style.transformOrigin = "0 0";
    pg.style.transform = bz ? `translate(${bz.tx.toFixed(1)}px,${bz.ty.toFixed(1)}px) scale(${bz.k.toFixed(3)})` : "";
  }
  function fitBook(tell = true) {
    if (!edit || !bz) return;
    zoomBook(edit.pg, null, true);
    if (tell) bridge("zoom", { k: 1 });
  }
  window.fitBook = () => fitBook(true);
  function zoomStart() {
    const r = edit.pg.getBoundingClientRect(), z = bz || { k: 1, tx: 0, ty: 0 };
    zg = { z, start: [...pts.values()].map(p => ({ ...p })), x0: r.left - z.tx, y0: r.top - z.ty, w: edit.pg.offsetWidth, moved: !!(zg && zg.moved) };
  }
  function zoomMove() {
    const now = [...pts.values()], a = zg.start, z0 = zg.z;
    if (now.length !== a.length) return;
    const m0 = mid(a), m1 = mid(now);
    const k = now.length > 1 ? clamp(z0.k * dist(now[0], now[1]) / dist(a[0], a[1]), 1, 3) : z0.k;
    if (k <= 1.001 && z0.k <= 1.001) return; // one finger on an unzoomed page: nothing to move
    if (Math.abs(m1.x - m0.x) + Math.abs(m1.y - m0.y) > 3 || k !== z0.k) zg.moved = true;
    // the page point under the fingers stays under them
    const px = (m0.x - zg.x0 - z0.tx) / z0.k, py = (m0.y - zg.y0 - z0.ty) / z0.k;
    let tx = m1.x - zg.x0 - px * k, ty = m1.y - zg.y0 - py * k;
    const half = zg.w * k / 2;
    tx = clamp(tx, -zg.x0 - half, innerWidth - zg.x0 - half);
    ty = clamp(ty, -zg.y0 - half, innerHeight - zg.y0 - half);
    zoomBook(edit.pg, { k, tx, ty }, false);
  }

  // ----- 사진: one finger moves what shows, two zoom, move and turn it; the result goes back once all lift -----
  function rebase() {
    const [x = 50, y = 50, s = 1, r = 0] = (g.im.dataset.c || "50% 50%").split(" ").map(parseFloat);
    Object.assign(g, { x, y, s, r, snap: F.snapAngle(r).hit, start: [...pts.values()].map(p => ({ ...p })) });
  }
  function cropMove() {
    const now = [...pts.values()], a = g.start, m0 = mid(a), m1 = mid(now), two = now.length > 1 && a.length > 1;
    if (!g.moved && !two && Math.hypot(m1.x - m0.x, m1.y - m0.y) < SLOP) return;
    const s = two ? clamp(g.s * dist(now[0], now[1]) / dist(a[0], a[1]), 1, 4) : g.s;
    const r = two && g.turns ? snapped(g, F.norm(g.r + F.norm(angle(now) - angle(a)))) : g.r;
    const k = 160 / s; // a zoomed photo moves less per finger pixel
    const [dx, dy] = F.toLocal(m1.x - m0.x, m1.y - m0.y, r); // a turned photo moves along its own axes
    const x = clamp(g.x - dx / g.box.width * k, 0, 100), y = clamp(g.y - dy / g.box.height * k, 0, 100);
    setCrop(g.im, `${x}% ${y}% ${s} ${r}`);
    if (Math.abs(m1.x - m0.x) + Math.abs(m1.y - m0.y) > 3 || s !== g.s || r !== g.r) g.moved = true;
  }

  // ----- 틀: frames of the shown page -----
  /** Marks the page's frames: every photo's frame and every word (not the place line over a photo, not the day index). */
  function tagFrames(pg) {
    for (const im of pg.querySelectorAll("[data-slot]")) (im.parentElement === pg ? im : im.parentElement).dataset.fk = "s" + im.dataset.slot;
    for (const el of pg.querySelectorAll("[data-text]")) {
      const k = el.dataset.text;
      if (k === "where" || el.closest("[data-index],[data-toc]") || !el.textContent.trim()) continue;
      el.dataset.fk = "t:" + k;
    }
  }
  const framesOf = pg => [...pg.querySelectorAll("[data-fk]")].filter(el => !el.classList.contains("fph"));

  /** The selection: an ink box with 8 handles (a text frame: no top / bottom ones, its height follows the words) and a turn knob. */
  function select(el, tell) {
    selKey = el.dataset.fk;
    drawSel(el);
    if (tell) bridge("frameSel", { page: edit.n, key: selKey, free: !!el.dataset.free, text: frameKind(selKey) === "t" });
  }
  function drawSel(el) {
    const pg = edit.pg;
    let box = pg.querySelector(".fsel");
    const text = frameKind(el.dataset.fk) === "t";
    if (box && box.dataset.kind !== (text ? "t" : "s")) { box.remove(); box = null; }
    if (!box) {
      box = document.createElement("div");
      box.className = "fsel";
      box.dataset.kind = text ? "t" : "s";
      for (const h of ["nw", "ne", "se", "sw", "n", "e", "s", "w"]) { // sides last: on a short text frame they sit over the corners
        if (text && (h === "n" || h === "s")) continue;
        const i = document.createElement("i");
        i.dataset.h = h;
        box.append(i);
      }
      const rt = document.createElement("b");
      rt.dataset.h = "rot";
      rt.innerHTML = '<svg viewBox="0 0 24 24" width="60%" height="60%" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M20 12a8 8 0 1 1-2.3-5.6"/><path d="M20 4v5h-5"/></svg>';
      box.append(rt);
      pg.append(box);
    }
    const b = boxOf(pg, el);
    Object.assign(box.style, { left: (b.cx - b.w / 2).toFixed(3) + "cqw", top: (b.cy - b.h / 2).toFixed(3) + "cqw", width: b.w.toFixed(3) + "cqw", height: b.h.toFixed(3) + "cqw", transform: b.r ? `rotate(${b.r}deg)` : "" });
  }

  function guide(cls, at) {
    let l = edit.pg.querySelector("." + cls);
    if (at == null) { if (l) l.remove(); return; }
    if (!l) { l = document.createElement("div"); l.className = "fguide " + cls; edit.pg.append(l); }
    if (cls === "gx") l.style.left = at.toFixed(3) + "cqw";
    else l.style.top = at.toFixed(3) + "cqw";
  }
  function angleTag(b) {
    let t = edit.pg.querySelector(".fang");
    if (!b) { if (t) t.remove(); return; }
    if (!t) { t = document.createElement("div"); t.className = "fang"; edit.pg.append(t); }
    const r = Math.round(b.r);
    t.textContent = `${r < 0 ? "−" : ""}${Math.abs(r)}°`;
    const { ey } = F.extent(b);
    t.style.left = b.cx.toFixed(2) + "cqw";
    t.style.top = Math.max(4, b.cy - ey - 7).toFixed(2) + "cqw";
  }

  /** What the moving frame may stick to: the other frames, the page's middle and edges, and the theme's margins (where
   *  the theme's own frames start and end). */
  function magnetsFor(pg, el) {
    const others = framesOf(pg).filter(o => o !== el && o.offsetWidth).map(o => boxOf(pg, o));
    const homes = framesOf(pg).map(o => homeBox(pg, o._ph || o)).filter(h => h.w > 0);
    const m = homes.length ? { l: Math.min(...homes.map(h => h.x)), t: Math.min(...homes.map(h => h.y)), r: Math.max(...homes.map(h => h.x + h.w)), b: Math.max(...homes.map(h => h.y + h.h)) } : null;
    return F.targets(others, 100, pageH(pg), m);
  }

  /** The touched frame goes on top of its kind (photos among photos; words always stay over photos). */
  function raise(f, el) {
    const kind = frameKind(el.dataset.free), top = Math.max(-1, ...framesOf(edit.pg).filter(o => o !== el && o._f && frameKind(o.dataset.free) === kind).map(o => o._f.z || 0));
    return f.z > top ? f : { ...f, z: top + 1 };
  }

  function frameStart(el, handle) {
    const pg = edit.pg, text = frameKind(el.dataset.fk) === "t";
    fg = { el, pg, key: el.dataset.fk, text, handle, moved: false, snap: false, size: (current && current.style && current.style.size) || 1 };
    frameRebase();
  }
  function frameRebase() {
    const b = boxOf(fg.pg, fg.el);
    Object.assign(fg, { b0: b, last: b, snap: F.snapAngle(b.r).hit, k0: fg.el._f ? fg.el._f.k || 1 : 1, start: [...pts.values()].map(p => ({ ...p })), ts: null });
  }
  /** The frame data for box [b] (text frames: their height is not stored). */
  function frameData(b, k) {
    const f = { ...F.fromBox(b), z: fg.el._f ? fg.el._f.z || 0 : 0 };
    if (fg.text) { delete f.h; f.k = k; }
    return f;
  }
  const inside = (b, H) => { const { ex, ey } = F.extent(b); return b.cx - ex > -0.01 && b.cx + ex < 100.01 && b.cy - ey > -0.01 && b.cy + ey < H + 0.01; };

  function frameMove() {
    const pg = fg.pg, now = [...pts.values()], a = fg.start, H = pageH(pg), cq = pg.getBoundingClientRect().width / 100;
    if (now.length !== a.length) return;
    const m0 = mid(a), m1 = mid(now), dx = (m1.x - m0.x) / cq, dy = (m1.y - m0.y) / cq;
    if (!fg.moved && Math.hypot(m1.x - m0.x, m1.y - m0.y) < SLOP && now.length < 2) return;
    if (!fg.moved) {
      // first move: the frame leaves the theme's flow and comes on top
      fg.moved = true;
      if (!fg.el.dataset.free) place(fg.el, float(pg, fg.el, fg.key, fg.size), fg.size);
      place(fg.el, raise(fg.el._f, fg.el), fg.size);
      frameRebase();
      fg.start = a; // keep the fingers' start: no jump
      fg.ts = magnetsFor(pg, fg.el);
    }
    fg.ts = fg.ts || magnetsFor(pg, fg.el);
    const b0 = fg.b0;
    let b = b0, k = fg.k0, gx = null, gy = null, turning = false;
    const h = fg.handle;
    if (h === "rot") {
      // the knob: the angle of the finger round the frame's centre
      const r0 = pg.getBoundingClientRect(), c = { x: r0.left + b0.cx * cq, y: r0.top + b0.cy * cq };
      const r = snapped(fg, F.norm(b0.r + F.norm(angle([c, now[0]]) - angle([c, a[0]]))));
      const cand = F.clamp({ ...b0, r }, 100, H);
      if (F.fits(cand, 100, H)) b = cand; else b = fg.last;
      turning = true;
    } else if (h) {
      const hx = h.includes("e") ? 1 : h.includes("w") ? -1 : 0, hy = h.includes("s") ? 1 : h.includes("n") ? -1 : 0;
      const ratio = fg.text && hx && hy;
      let [lx, ly] = F.toLocal(dx, dy, b0.r);
      // the dragged side sticks (an upright frame); a corner of a text frame keeps its ratio, no magnet
      if (Math.abs(F.norm(b0.r)) < 0.01 && !ratio) {
        const t = F.resize(b0, hx, hy, lx, ly, MIN, false), ex = t.w / 2, ey = t.h / 2;
        const sx = hx ? F.snap1([t.cx + hx * ex], fg.ts.xs, 1.5) : null, sy = hy ? F.snap1([t.cy + hy * ey], fg.ts.ys, 1.5) : null;
        if (sx) { lx += sx.d; gx = sx.at; }
        if (sy) { ly += sy.d; gy = sy.at; }
      }
      // never past the page: the largest part of the drag that keeps all four corners on it
      let lo = 0, hi = 1, cand = F.resize(b0, hx, hy, lx, ly, MIN, ratio);
      if (!inside(cand, H)) {
        gx = gy = null;
        for (let i = 0; i < 14; i++) { const m = (lo + hi) / 2; if (inside(F.resize(b0, hx, hy, lx * m, ly * m, MIN, ratio), H)) lo = m; else hi = m; }
        cand = F.resize(b0, hx, hy, lx * lo, ly * lo, MIN, ratio);
      }
      b = cand;
      if (ratio) k = fg.k0 * b.w / b0.w;
    } else {
      b = { ...b0, cx: b0.cx + dx, cy: b0.cy + dy };
      if (now.length > 1) {
        // two fingers: move + grow + turn
        const sc = dist(now[0], now[1]) / dist(a[0], a[1]);
        const r = snapped(fg, F.norm(b0.r + F.norm(angle(now) - angle(a))));
        const cand = { ...b, w: b0.w * sc, h: b0.h * sc, r };
        if (cand.w >= MIN && cand.h >= (fg.text ? 1 : MIN) && F.fits(cand, 100, H)) { b = cand; k = fg.k0 * sc; }
        else { b = { ...b, w: fg.last.w, h: fg.last.h, r: fg.last.r }; k = fg.kLast || fg.k0; }
        turning = Math.abs(F.norm(b.r - b0.r)) > 0.5 || b.r !== 0;
      }
      const s = F.magnet(b, fg.ts, 1.5);
      const c = F.clamp(s, 100, H);
      gx = Math.abs(c.cx - s.cx) < 0.01 ? s.gx : null;
      gy = Math.abs(c.cy - s.cy) < 0.01 ? s.gy : null;
      b = { cx: c.cx, cy: c.cy, w: c.w, h: c.h, r: c.r };
    }
    fg.last = b;
    fg.kLast = k;
    place(fg.el, frameData(b, k), fg.size);
    if (fg.text && (h === "e" || h === "w")) {
      // the words reflow to the new width: the top stays, the height follows
      fg.last = boxOf(pg, fg.el);
    }
    guide("gx", gx);
    guide("gy", gy);
    angleTag(turning ? fg.last : null);
    drawSel(fg.el);
    laps(pg);
  }
  function frameEnd() {
    guide("gx", null);
    guide("gy", null);
    angleTag(null);
    if (fg.moved && fg.el._f) bridge("frames", { page: edit.n, frames: { [fg.key]: rounded(fg.el._f) } });
    fg = null;
  }
  const rounded = f => Object.fromEntries(Object.entries(f).map(([k, v]) => [k, k === "z" ? Math.round(v) : Math.round(v * 100) / 100]));

  /** 뒤로 보내기: the selected photo frame goes under the photos it overlaps (those leave the theme's flow too, unchanged). */
  window.frameBack = function () {
    if (!edit || edit.mode !== "frame" || !selKey) return;
    const pg = edit.pg, el = pg.querySelector(`[data-fk="${CSS.escape(selKey)}"]`);
    if (!el) return;
    const kind = frameKind(selKey), size = (current && current.style && current.style.size) || 1, out = {};
    const peers = framesOf(pg).filter(o => o !== el && frameKind(o.dataset.fk) === kind);
    const b = boxOf(pg, el), e = F.extent(b);
    for (const o of peers) {
      if (o._f) continue;
      const ob = boxOf(pg, o), oe = F.extent(ob);
      if (Math.abs(ob.cx - b.cx) < e.ex + oe.ex && Math.abs(ob.cy - b.cy) < e.ey + oe.ey) place(o, float(pg, o, o.dataset.fk, size), size);
    }
    if (!el._f) place(el, float(pg, el, selKey, size), size);
    // the frame takes 0, every other lifted frame of its kind moves up one
    for (const o of peers) if (o._f) { place(o, { ...o._f, z: (o._f.z || 0) + 1 }, size); out[o.dataset.free] = rounded(o._f); }
    place(el, { ...el._f, z: 0 }, size);
    out[selKey] = rounded(el._f);
    laps(pg);
    drawSel(el);
    bridge("frames", { page: edit.n, frames: out });
  };

  document.addEventListener("pointerdown", e => {
    if (!edit || (edit.mode !== "photo" && edit.mode !== "frame")) return;
    const p = { x: e.clientX, y: e.clientY };
    if (g || fg || zg) {
      // another finger joins what is going on (wherever it lands)
      e.preventDefault();
      pts.set(e.pointerId, p);
      if (g) rebase(); else if (fg) frameRebase(); else zoomStart();
      return;
    }
    const t = e.target.closest ? e.target : null;
    if (edit.mode === "photo") {
      const im = t && t.closest("[data-slot]");
      if (im && edit.pg.contains(im)) {
        const slot = +im.dataset.slot;
        if (slot !== edit.slot) { edit.slot = slot; window.editMode("photo", edit.n, slot); bridge("slot", { page: edit.n, slot }); }
        e.preventDefault();
        try { im.setPointerCapture(e.pointerId); } catch (_) {}
        pts.set(e.pointerId, p);
        g = { im, slot, n: edit.n, box: im.getBoundingClientRect(), moved: false, c0: im.dataset.c, snap: false, turns: im.parentElement !== edit.pg };
        rebase();
        return;
      }
    } else {
      const hd = t && t.closest("[data-h]"), fr = t && t.closest("[data-fk]");
      const el = hd && selKey ? edit.pg.querySelector(`[data-fk="${CSS.escape(selKey)}"]`) : fr && edit.pg.contains(fr) ? fr : null;
      if (el) {
        e.preventDefault();
        if (el.dataset.fk !== selKey) select(el, true);
        pts.set(e.pointerId, p);
        frameStart(el, hd ? hd.dataset.h : null);
        return;
      }
    }
    // an empty spot: a double tap fits the page again, else the fingers zoom the page
    e.preventDefault();
    const now = Date.now();
    if (lastTap && now - lastTap.t < 320 && Math.hypot(p.x - lastTap.x, p.y - lastTap.y) < 30) { lastTap = null; fitBook(true); return; }
    lastTap = { t: now, ...p };
    pts.set(e.pointerId, p);
    zg = null;
    zoomStart();
    zg.tap = true; // one finger beside the photos / frames: on lifting without a move, the selection goes
  });
  /** A tap beside everything: nothing stays selected (the photo's ring, the frame's box and handles). */
  function unselect() {
    if (edit.mode === "photo" && edit.slot >= 0) {
      edit.slot = -1;
      for (const el of document.querySelectorAll(".selslot")) el.classList.remove("selslot");
      bridge("slot", { page: edit.n, slot: -1 });
    } else if (edit.mode === "frame" && selKey) {
      selKey = null;
      for (const el of edit.pg.querySelectorAll(".fsel")) el.remove();
      bridge("frameSel", { page: edit.n, key: null, text: false });
    }
  }
  // the fingers' moves are taken once per frame: two fingers moving together count as one step (no half-updated twist)
  let raf = 0;
  const step = () => { raf = 0; if (g) cropMove(); else if (fg) frameMove(); else if (zg) zoomMove(); };
  document.addEventListener("pointermove", e => {
    if (!pts.has(e.pointerId)) return;
    pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (!raf) raf = requestAnimationFrame(step);
  });
  function lift(e) {
    if (!pts.has(e.pointerId)) return;
    if (raf) { cancelAnimationFrame(raf); step(); }
    pts.delete(e.pointerId);
    if (pts.size) { if (g) rebase(); else if (fg) frameRebase(); else if (zg) zoomStart(); return; }
    if (g) {
      if (g.moved && g.im.dataset.c !== g.c0) bridge("crop", { page: g.n, slot: g.slot, pos: g.im.dataset.c });
      g = null;
    } else if (fg) frameEnd();
    else if (zg) {
      if (zg.moved) bridge("zoom", { k: bz ? Math.round(bz.k * 10) / 10 : 1 });
      else if (zg.tap && edit) unselect();
      zg = null;
    }
  }
  document.addEventListener("pointerup", lift);
  document.addEventListener("pointercancel", lift);
})();
