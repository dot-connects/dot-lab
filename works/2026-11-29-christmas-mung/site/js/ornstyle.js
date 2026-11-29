// Ornaments are drawn shapes blown into glass (operator 2026-11-29, mockup design/ornament-inflate.html): the 64 x 64
// pattern holds strokes; whatever the outside can't reach is filled with the nearest stroke's colour, the silhouette
// is smoothed, then lit as a dome (distance to the edge = height). Samples are ready-made patterns in a chosen colour.
export const PALETTE = [null, "#c2463b", "#3d7656", "#e9b949", "#fbf8f3", "#5b84c4", "#7a5a40", "#e48fb0", "#8a63c7", "#9fd0e8"];
const RGB = PALETTE.map(h => h && [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)));

// ---------- tiny raster helpers on a 64 x 64 Uint8Array ----------
const dot = (p, x, y, r, c) => { for (let dy = -r; dy <= r; dy++) for (let dx = -r; dx <= r; dx++) { if (dx * dx + dy * dy > r * r + 0.5) continue; const X = Math.round(x + dx), Y = Math.round(y + dy); if (X >= 0 && X < 64 && Y >= 0 && Y < 64) p[Y * 64 + X] = c; } };
export const line = (p, a, b, r, c) => { const n = Math.max(1, Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])); for (let k = 0; k <= n; k++) dot(p, a[0] + (b[0] - a[0]) * k / n, a[1] + (b[1] - a[1]) * k / n, r, c); };
const disc = (p, cx, cy, rx, ry, c) => { for (let y = 0; y < 64; y++) for (let x = 0; x < 64; x++) if (((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1) p[y * 64 + x] = c; };
const poly = (p, pts, c) => { for (let y = 0; y < 64; y++) { const xs = []; for (let i = 0; i < pts.length; i++) { const [x1, y1] = pts[i], [x2, y2] = pts[(i + 1) % pts.length]; if ((y1 <= y && y < y2) || (y2 <= y && y < y1)) xs.push(x1 + (y - y1) / (y2 - y1) * (x2 - x1)); } xs.sort((a, b) => a - b); for (let i = 0; i + 1 < xs.length; i += 2) for (let x = Math.ceil(xs[i]); x <= xs[i + 1]; x++) if (x >= 0 && x < 64) p[y * 64 + x] = c; } };
const rect = (p, x0, y0, x1, y1, c) => poly(p, [[x0, y0], [x1, y0], [x1, y1], [x0, y1]], c);
const W = 4, GOLD = 3, RED = 1, GREEN = 2, BROWN = 6;
const star = (cx, cy, R, r) => [...Array(10)].map((_, k) => { const a = k / 10 * 6.283, d = k % 2 ? r : R; return [cx + Math.sin(a) * d, cy - Math.cos(a) * d]; });

/** Ready-made ornaments: key -> (pattern, main colour) */
export const SAMPLES = {
  ball(p, c) { disc(p, 32, 35, 22, 22, c); rect(p, 10, 30, 54, 34, c === GOLD ? W : GOLD); },
  star(p, c) { poly(p, star(32, 35, 28, 12), c); },
  bell(p, c) { poly(p, [[32, 8], [20, 14], [17, 34], [9, 48], [55, 48], [47, 34], [44, 14]], c); disc(p, 32, 52, 6, 5, GOLD); },
  heart(p, c) { const pts = []; for (let t = 0; t < 6.283; t += 0.1) { const x = 16 * Math.sin(t) ** 3, y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t); pts.push([32 + x * 1.4, 31 - y * 1.4]); } poly(p, pts, c); },
  candy(p, c) { disc(p, 32, 25, 17, 17, c); for (let a = 0; a < 9; a += 0.22) dot(p, 32 + Math.cos(a) * (1 + a * 1.6), 25 + Math.sin(a) * (1 + a * 1.6), 1, W); line(p, [32, 42], [32, 61], 2, W); },
  cane(p, c) { const pts = [[38, 60], [38, 20]]; for (let a = 0; a <= Math.PI; a += 0.2) pts.push([30 + Math.cos(a) * 8, 20 - Math.sin(a) * 8]); pts.push([22, 28]); for (let i = 0; i + 1 < pts.length; i++) line(p, pts[i], pts[i + 1], 4, W); for (let y = 24; y < 60; y += 9) line(p, [34, y + 4], [42, y - 2], 1.5, c); for (let a = 0.3; a < Math.PI; a += 0.9) dot(p, 30 + Math.cos(a) * 8, 20 - Math.sin(a) * 8, 2.5, c); },
  snowman(p, c) { disc(p, 32, 44, 16, 15, W); disc(p, 32, 20, 11, 11, W); rect(p, 20, 29, 44, 33, c); rect(p, 36, 31, 41, 41, c); dot(p, 28, 18, 1, BROWN); dot(p, 36, 18, 1, BROWN); dot(p, 32, 22, 1.2, GOLD); },
  gift(p, c) { rect(p, 12, 22, 52, 58, c); const r = c === GOLD ? RED : GOLD; rect(p, 29, 22, 35, 58, r); rect(p, 12, 36, 52, 41, r); disc(p, 25, 17, 7, 5, r); disc(p, 39, 17, 7, 5, r); },
  mitten(p, c) { disc(p, 34, 30, 13, 20, c); disc(p, 20, 34, 6, 9, c); rect(p, 20, 48, 46, 58, W); },
  tree(p, c) { poly(p, [[32, 4], [12, 30], [20, 30], [8, 50], [56, 50], [44, 30], [52, 30]], c === GREEN ? GREEN : c); rect(p, 28, 50, 36, 59, BROWN); dot(p, 32, 6, 3, GOLD); },
  cloud(p, c) { disc(p, 22, 38, 13, 11, c); disc(p, 36, 30, 15, 14, c); disc(p, 46, 40, 11, 10, c); rect(p, 14, 40, 52, 49, c); },
  moon(p, c) { disc(p, 32, 33, 24, 24, c); disc(p, 44, 26, 20, 20, 0); },
  drop(p, c) { disc(p, 32, 40, 18, 18, c); poly(p, [[32, 6], [16, 34], [48, 34]], c); line(p, [24, 38], [40, 38], 1.5, W); },
  diamond(p, c) { poly(p, [[32, 6], [52, 32], [32, 60], [12, 32]], c); line(p, [32, 10], [32, 56], 1, W); },
  flake(p, c) { for (let k = 0; k < 6; k++) { const a = k / 6 * 6.283, x = 32 + Math.sin(a) * 24, y = 33 - Math.cos(a) * 24; line(p, [32, 33], [x, y], 2.5, c); const bx = 32 + Math.sin(a) * 15, by = 33 - Math.cos(a) * 15; line(p, [bx, by], [bx + Math.sin(a + 0.8) * 7, by - Math.cos(a + 0.8) * 7], 2, c); line(p, [bx, by], [bx + Math.sin(a - 0.8) * 7, by - Math.cos(a - 0.8) * 7], 2, c); } disc(p, 32, 33, 5, 5, c); },
  ginger(p, c) { const b = c === W ? BROWN : c; disc(p, 32, 15, 10, 10, b); poly(p, [[22, 24], [42, 24], [56, 32], [52, 38], [42, 34], [46, 58], [36, 58], [32, 46], [28, 58], [18, 58], [22, 34], [12, 38], [8, 32]], b); dot(p, 28, 13, 1, W); dot(p, 36, 13, 1, W); line(p, [28, 18], [36, 18], 0.8, W); dot(p, 32, 30, 1.3, RED); dot(p, 32, 37, 1.3, GREEN); },
  stocking(p, c) { poly(p, [[22, 14], [42, 14], [42, 44], [30, 58], [14, 58], [12, 50], [22, 42]], c); rect(p, 20, 8, 44, 16, W); },
  house(p, c) { rect(p, 14, 30, 50, 58, c); poly(p, [[8, 32], [32, 8], [56, 32]], c === RED ? BROWN : RED); poly(p, [[8, 30], [32, 6], [56, 30], [56, 27], [32, 3], [8, 27]], W); rect(p, 27, 42, 37, 58, BROWN); rect(p, 18, 36, 25, 42, GOLD); rect(p, 39, 36, 46, 42, GOLD); },
  sock(p, c) { const b = c; rect(p, 18, 10, 38, 40, b); disc(p, 32, 46, 14, 11, b); for (let y = 14; y < 40; y += 8) rect(p, 18, y, 38, y + 3, W); },
  mug(p, c) { rect(p, 14, 20, 44, 56, c); for (let a = -1.5; a < 1.5; a += 0.1) dot(p, 46 + Math.cos(a) * 9, 38 + Math.sin(a) * 9, 2.5, c); for (let k = 0; k < 3; k++) line(p, [22 + k * 7, 8], [22 + k * 7, 16], 1.5, W); },
  candle(p, c) { rect(p, 22, 24, 42, 58, c); poly(p, [[32, 6], [26, 16], [32, 22], [38, 16]], GOLD); rect(p, 30, 20, 34, 24, BROWN); },
  holly(p, c) { const g = c === RED ? GREEN : c; poly(p, [[8, 22], [14, 18], [18, 24], [24, 20], [30, 30], [22, 36], [16, 32], [10, 36], [8, 28]], g); poly(p, [[56, 22], [50, 18], [46, 24], [40, 20], [34, 30], [42, 36], [48, 32], [54, 36], [56, 28]], g); disc(p, 28, 38, 6, 6, RED); disc(p, 36, 38, 6, 6, RED); disc(p, 32, 46, 6, 6, RED); },
  bow(p, c) { poly(p, [[32, 30], [8, 14], [8, 44]], c); poly(p, [[32, 30], [56, 14], [56, 44]], c); poly(p, [[28, 32], [18, 58], [26, 58], [32, 38]], c); poly(p, [[36, 32], [46, 58], [38, 58], [32, 38]], c); disc(p, 32, 30, 6, 6, c === GOLD ? RED : GOLD); },
  note(p, c) { disc(p, 20, 48, 10, 8, c); disc(p, 46, 42, 10, 8, c); rect(p, 27, 12, 31, 48, c); rect(p, 53, 8, 57, 42, c); poly(p, [[27, 12], [57, 4], [57, 14], [27, 22]], c); },
  deer(p, c) { const b = c === RED ? BROWN : c; disc(p, 32, 38, 16, 18, b); for (const sx of [-1, 1]) { line(p, [32 + sx * 8, 22], [32 + sx * 18, 6], 2, BROWN); line(p, [32 + sx * 13, 14], [32 + sx * 22, 14], 1.5, BROWN); } dot(p, 26, 34, 1.5, W); dot(p, 38, 34, 1.5, W); disc(p, 32, 48, 5, 5, RED); },
  cat(p, c) { disc(p, 32, 38, 20, 18, c); poly(p, [[14, 30], [16, 8], [28, 22]], c); poly(p, [[50, 30], [48, 8], [36, 22]], c); dot(p, 25, 36, 1.8, W === c ? BROWN : W); dot(p, 39, 36, 1.8, W === c ? BROWN : W); dot(p, 32, 42, 1.3, 7); },
  bird(p, c) { disc(p, 30, 36, 18, 15, c); disc(p, 44, 24, 9, 9, c); poly(p, [[52, 24], [60, 26], [52, 28]], GOLD); poly(p, [[14, 34], [4, 26], [8, 40]], c); dot(p, 46, 22, 1.2, W === c ? BROWN : W); poly(p, [[22, 34], [36, 40], [24, 46]], W === c ? 9 : W); },
  pine(p, c) { const b = c === RED ? BROWN : c; disc(p, 32, 36, 14, 22, b); for (let y = 20; y < 56; y += 6) line(p, [20, y], [44, y + 3], 1, GOLD); rect(p, 29, 8, 35, 14, GREEN); },
  sleigh(p, c) { poly(p, [[10, 24], [46, 24], [52, 44], [16, 44]], c); for (let x = 10; x < 58; x += 1) dot(p, x, 52 - (x > 50 ? (x - 50) * 1.2 : 0), 1.5, GOLD); line(p, [18, 44], [18, 52], 1.5, GOLD); line(p, [44, 44], [44, 52], 1.5, GOLD); disc(p, 26, 18, 8, 8, GOLD); disc(p, 38, 18, 7, 7, GREEN); },
  angel(p, c) { poly(p, [[32, 18], [18, 58], [46, 58]], c); disc(p, 32, 14, 8, 8, W === c ? GOLD : W); poly(p, [[30, 26], [6, 20], [12, 40]], W === c ? 9 : W); poly(p, [[34, 26], [58, 20], [52, 40]], W === c ? 9 : W); for (let a = 0; a < 6.283; a += 0.2) dot(p, 32 + Math.cos(a) * 9, 4 + Math.sin(a) * 2.5, 1, GOLD); },
};
export const SAMPLE_KEYS = Object.keys(SAMPLES);
// the shapes Santa's items used to be, now their starting sample + colour
const ITEM = { ball: ["ball", 1], star: ["star", 3], bell: ["bell", 3], cane: ["cane", 1], tteok: ["cloud", 9], fluff: ["snowman", 1], drawn: ["heart", 7] };
export function sample(key, c) { const p = new Uint8Array(4096); SAMPLES[key](p, c); return p; }
export const startFor = shape => ITEM[shape] || ["ball", 1];
export const toStr = p => { let s = ""; for (let i = 0; i < 4096; i++) s += p[i]; return s; };
export const fromStr = s => { const p = new Uint8Array(4096); if (s) for (let i = 0; i < 4096; i++) p[i] = s.charCodeAt(i) - 48; return p; };
const has = p => p.some(v => v);

/** strokes -> filled: cells the outside can't reach are inside and take the nearest stroke's colour */
function filled(pat) {
  const out = new Uint8Array(4096), q = [];
  for (let i = 0; i < 64; i++) for (const c of [i, 4032 + i, i * 64, i * 64 + 63]) if (!pat[c] && !out[c]) { out[c] = 1; q.push(c); }
  const nb = (c, f) => { const x = c % 64, y = c >> 6; if (x > 0) f(c - 1); if (x < 63) f(c + 1); if (y > 0) f(c - 64); if (y < 63) f(c + 64); };
  while (q.length) nb(q.pop(), n => { if (!pat[n] && !out[n]) { out[n] = 1; q.push(n); } });
  const f = new Uint8Array(pat), bq = []; for (let c = 0; c < 4096; c++) if (pat[c]) bq.push(c);
  for (let h = 0; h < bq.length; h++) { const c = bq[h]; nb(c, n => { if (!f[n] && !out[n]) { f[n] = f[c]; bq.push(n); } }); }
  return f;
}
function rng(seed) { return () => { seed |= 0; seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }

/** Paint pattern p (Uint8Array) as a glass ornament into an R x R context. tier > 0 adds glitter. */
export function inflate(g, p, R, tier = 0, seed = 1) {
  g.clearRect(0, 0, R, R);
  if (!has(p)) return;
  const f = filled(p), s = 64 / R, n = R * R, col = new Float32Array(n * 3), a = new Float32Array(n), m = new Float32Array(n), t = new Float32Array(n), r = Math.max(1, Math.round(R / 50));
  const blur = (A, B) => {
    for (let y = 0; y < R; y++) { let acc = 0; for (let x = -r; x < R + r; x++) { acc += (x + r < R && x + r >= 0 ? A[y * R + x + r] : 0) - (x - r - 1 >= 0 && x - r - 1 < R ? A[y * R + x - r - 1] : 0); if (x >= 0 && x < R) B[y * R + x] = acc / (2 * r + 1); } }
    for (let x = 0; x < R; x++) { let acc = 0; for (let y = -r; y < R + r; y++) { acc += (y + r < R && y + r >= 0 ? B[(y + r) * R + x] : 0) - (y - r - 1 >= 0 && y - r - 1 < R ? B[(y - r - 1) * R + x] : 0); if (y >= 0 && y < R) A[y * R + x] = acc / (2 * r + 1); } }
  };
  for (let k = 1; k < PALETTE.length; k++) {
    let any = 0;
    for (let y = 0; y < R; y++) { const row = ((y * s) | 0) * 64; for (let x = 0; x < R; x++) { const v = f[row + ((x * s) | 0)] === k ? 1 : 0; m[y * R + x] = v; any |= v; } }
    if (!any) continue; blur(m, t); blur(m, t); const c = RGB[k];
    for (let i = 0; i < n; i++) if (m[i] > 0.01) { col[i * 3] += c[0] * m[i]; col[i * 3 + 1] += c[1] * m[i]; col[i * 3 + 2] += c[2] * m[i]; a[i] += m[i]; }
  }
  // chamfer distance to the edge -> dome height
  const IN = new Uint8Array(n), D = new Float32Array(n);
  for (let i = 0; i < n; i++) { IN[i] = a[i] > 0.45 ? 1 : 0; D[i] = IN[i] ? 1e9 : 0; }
  for (let y = 0; y < R; y++) for (let x = 0; x < R; x++) { const i = y * R + x; if (!IN[i]) continue; if (x === 0 || y === 0 || x === R - 1 || y === R - 1) { D[i] = 1; continue; } D[i] = Math.min(D[i], D[i - 1] + 1, D[i - R] + 1, D[i - R - 1] + 1.41, D[i - R + 1] + 1.41); }
  for (let y = R - 1; y >= 0; y--) for (let x = R - 1; x >= 0; x--) { const i = y * R + x; if (!IN[i] || x === 0 || y === 0 || x === R - 1 || y === R - 1) continue; D[i] = Math.min(D[i], D[i + 1] + 1, D[i + R] + 1, D[i + R + 1] + 1.41, D[i + R - 1] + 1.41); }
  const RAD = R * 0.11, H = new Float32Array(n);
  for (let i = 0; i < n; i++) { const u = Math.min(1, D[i] / RAD); H[i] = IN[i] ? Math.sqrt(1 - (1 - u) * (1 - u)) * RAD : 0; }
  const img = g.createImageData(R, R), d = img.data, L = [-0.5, -0.62, 0.6], Ll = Math.hypot(...L); L.forEach((v, i) => L[i] = v / Ll);
  const hx = L[0], hy = L[1], hz = L[2] + 1, hl = Math.hypot(hx, hy, hz);
  for (let y = 1; y < R - 1; y++) for (let x = 1; x < R - 1; x++) {
    const i = y * R + x, al = Math.max(0, Math.min(1, (a[i] - 0.38) * 7)); if (!al) continue;
    const nx = -(H[i + 1] - H[i - 1]) / 2, ny = -(H[i + R] - H[i - R]) / 2, nl = Math.hypot(nx, ny, 1), N0 = nx / nl, N1 = ny / nl, N2 = 1 / nl;
    const dif = Math.max(0, N0 * L[0] + N1 * L[1] + N2 * L[2]), spec = Math.pow(Math.max(0, (N0 * hx + N1 * hy + N2 * hz) / hl), 90);
    const w = a[i] || 1, rim = (1 - N2) * (1 - N2) * 0.5, k = 0.5 + 0.65 * dif - rim * 0.6;
    d[i * 4] = Math.min(255, col[i * 3] / w * k + 217 * spec); d[i * 4 + 1] = Math.min(255, col[i * 3 + 1] / w * k + 217 * spec); d[i * 4 + 2] = Math.min(255, col[i * 3 + 2] / w * k + 217 * spec); d[i * 4 + 3] = 255 * al;
  }
  g.putImageData(img, 0, 0);
  if (tier) { const rnd = rng(seed); for (let i = 0; i < 26 * tier; i++) { const x = (rnd() * R) | 0, y = (rnd() * R) | 0; if (!IN[y * R + x]) continue; g.fillStyle = `rgba(255,250,225,${0.5 + rnd() * 0.5})`; g.beginPath(); g.arc(x, y, (0.4 + rnd() * 0.7) * R / 64, 0, 6.283); g.fill(); } }
  // a gold cap and ring on the top point
  let top = -1, tx = 0; for (let y = 0; y < R && top < 0; y++) for (let x = 0; x < R; x++) if (IN[y * R + x]) { top = y; tx = x; break; }
  if (top < 0) return;
  let x2 = tx; while (x2 < R && IN[top * R + x2]) x2++; tx = (tx + x2) / 2; top = Math.max(top, R * 0.09);
  const k = R / 64, gr = g.createLinearGradient(tx - 4 * k, 0, tx + 4 * k, 0); gr.addColorStop(0, "#9c6f1f"); gr.addColorStop(0.5, "#f6d77a"); gr.addColorStop(1, "#a5761f");
  g.fillStyle = gr; g.beginPath(); g.roundRect(tx - 3.5 * k, top - 2.5 * k, 7 * k, 4.5 * k, 1.2 * k); g.fill();
  g.strokeStyle = tier === 2 ? "#e7a9c6" : "#c9a14a"; g.lineWidth = 1.1 * k; g.beginPath(); g.arc(tx, top - 4.6 * k, 2 * k, 0, 6.283); g.stroke();
}
/** A hung ornament: its drawing, or (no drawing) its item's starting sample. */
export function paintTile(g, o, R = 64) {
  let p = o.pattern && /[1-9]/.test(o.pattern) ? fromStr(o.pattern) : null;
  if (!p) { const [key, c] = startFor(o.shape); p = sample(key, c); }
  inflate(g, p, R, o.tier || 0, o.id | 0);
}
