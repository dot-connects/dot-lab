// Finished-ornament looks (operator 2026-11-29: "make what I drew prettier"). The drawing stays the person's own: the
// 64-cell pattern is smoothed into round strokes, then a material goes on top. Three looks from the design sheet
// (design/ornament-styles.html): glass bauble, gingerbread with icing, embroidered felt. ?orn= picks one for testing.
export const FELT = [null, "#c2463b", "#3d7656", "#e9b949", "#fbf8f3", "#5b84c4", "#7a5a40"];
const ICING = [null, "#e0565a", "#5fa36f", "#f4cf62", "#fffaf0", "#6f9be0", "#8b5a3c"];
const YARN = [null, "#c8403a", "#2f7a54", "#f0bd3c", "#ffffff", "#4f80cc", "#6b4a32"];
export const BASE = { ball: "#c2463b", star: "#e9b949", bell: "#e9b949", cane: "#fbf8f3", tteok: "#fbf8f3", fluff: "#f3e3c8", drawn: "#f6d9d4" };
const RIM = [null, "#e9b949", "#e7a9c6"];
const q = new URLSearchParams(location.search).get("orn");
export const STYLE = ["glass", "cookie", "stitch", "felt"].includes(q) ? q : "glass";

/** The shape's outline in 64-unit space (the caller scales the context). */
export function maskPath(g, shape, outline) {
  g.beginPath();
  const c = 32;
  if (shape === "drawn" && outline?.length >= 3) { outline.forEach(([x, y], i) => g[i ? "lineTo" : "moveTo"](x, y)); g.closePath(); return; }
  if (shape === "ball") { g.arc(c, 35, 25, 0, 6.283); }
  else if (shape === "star") { for (let k = 0; k < 10; k++) { const a = k / 10 * 6.283, r = k % 2 ? 12 : 29; g[k ? "lineTo" : "moveTo"](c + Math.sin(a) * r, 34 - Math.cos(a) * r); } g.closePath(); }
  else if (shape === "bell") { g.moveTo(c, 6); g.quadraticCurveTo(14, 8, 14, 34); g.lineTo(8, 50); g.lineTo(56, 50); g.lineTo(50, 34); g.quadraticCurveTo(50, 8, c, 6); g.closePath(); g.moveTo(c + 6, 54); g.arc(c, 54, 6, 0, 6.283); }
  else if (shape === "cane") { g.moveTo(22, 60); g.lineTo(22, 22); g.arc(32, 22, 10, Math.PI, 0); g.lineTo(42, 30); g.lineTo(50, 30); g.lineTo(50, 22); g.arc(32, 22, 18, 0, Math.PI, true); g.lineTo(14, 60); g.closePath(); }
  else if (shape === "tteok") { g.moveTo(10, 58); g.bezierCurveTo(4, 30, 14, 6, c, 6); g.bezierCurveTo(50, 6, 60, 30, 54, 58); g.closePath(); }
  else { for (let k = 0; k <= 24; k++) { const a = k / 24 * 6.283, r = 24 + (k % 2 ? 3 : 0); g[k ? "lineTo" : "moveTo"](c + Math.sin(a) * r, 36 - Math.cos(a) * r); } g.closePath(); g.moveTo(14, 18); g.arc(16, 16, 6, 0, 6.283); g.moveTo(54, 18); g.arc(48, 16, 6, 0, 6.283); }
}
const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
const shade = (h, k) => `rgb(${hex(h).map(v => Math.round(k > 0 ? v + (255 - v) * k : v * (1 + k)))})`;
function rng(seed) { return () => { seed |= 0; seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
function seedOf(o) { let h = 7; const p = o.pattern || ""; for (let i = 0; i < p.length; i += 5) h = Math.imul(h ^ p.charCodeAt(i), 16777619); return h ^ (o.id | 0); }

const scratch = new Map();   // one reusable canvas per size and slot
function canvas(R, k) { const key = R + "|" + k; let c = scratch.get(key); if (!c) { c = document.createElement("canvas"); c.width = c.height = R; scratch.set(key, c); } const g = c.getContext("2d"); g.setTransform(1, 0, 0, 1, 0, 0); g.globalCompositeOperation = "source-over"; g.clearRect(0, 0, R, R); return c; }
/** The drawing as smooth blobs at R px: per colour, upscale, blur twice, soft threshold. */
function smooth(pattern, palette, R) {
  const c = canvas(R, "sm"), g = c.getContext("2d");
  if (!pattern || !/[1-6]/.test(pattern)) return c;
  const img = g.createImageData(R, R), d = img.data, m = new Float32Array(R * R), t = new Float32Array(R * R), s = 64 / R, r = Math.max(1, Math.round(R / 64));
  const blur = (a, b) => {
    for (let y = 0; y < R; y++) { let acc = 0; for (let x = -r; x < R + r; x++) { acc += (x + r < R && x + r >= 0 ? a[y * R + x + r] : 0) - (x - r - 1 >= 0 && x - r - 1 < R ? a[y * R + x - r - 1] : 0); if (x >= 0 && x < R) b[y * R + x] = acc / (2 * r + 1); } }
    for (let x = 0; x < R; x++) { let acc = 0; for (let y = -r; y < R + r; y++) { acc += (y + r < R && y + r >= 0 ? b[(y + r) * R + x] : 0) - (y - r - 1 >= 0 && y - r - 1 < R ? b[(y - r - 1) * R + x] : 0); if (y >= 0 && y < R) a[y * R + x] = acc / (2 * r + 1); } }
  };
  for (let k = 1; k <= 6; k++) {
    const ch = 48 + k; if (pattern.indexOf(String.fromCharCode(ch)) < 0) continue;
    for (let y = 0; y < R; y++) { const row = ((y * s) | 0) * 64; for (let x = 0; x < R; x++) m[y * R + x] = pattern.charCodeAt(row + ((x * s) | 0)) === ch ? 1 : 0; }
    blur(m, t); blur(m, t);
    const [cr, cg, cb] = hex(palette[k]);
    for (let i = 0; i < R * R; i++) { const a = Math.max(0, Math.min(1, (m[i] - 0.38) * 7)); if (a > 0) { const o = i * 4, ia = d[o + 3] / 255 * (1 - a); d[o] = cr * a + d[o] * ia; d[o + 1] = cg * a + d[o + 1] * ia; d[o + 2] = cb * a + d[o + 2] * ia; d[o + 3] = 255 * (a + ia); } }
  }
  g.putImageData(img, 0, 0); return c;
}
const path = (g, o, R) => { g.save(); g.scale(R / 64, R / 64); maskPath(g, o.shape, o.outline); g.restore(); };
const stroke = (g, o, R, w, col, dash) => { g.save(); g.scale(R / 64, R / 64); maskPath(g, o.shape, o.outline); if (dash) g.setLineDash(dash); g.lineWidth = w; g.strokeStyle = col; g.stroke(); g.restore(); };
const topOf = o => o.shape === "drawn" && o.outline?.length ? Math.min(...o.outline.map(p => p[1])) : { ball: 10, bell: 6, star: 5, cane: 4, tteok: 6, fluff: 10 }[o.shape] ?? 8;
function cap(g, o, R) {   // a gold cap and ring on top (glass)
  const k = R / 64, y = topOf(o) * k, gr = g.createLinearGradient(26 * k, 0, 38 * k, 0);
  gr.addColorStop(0, "#9c6f1f"); gr.addColorStop(0.45, "#f6d77a"); gr.addColorStop(1, "#a5761f");
  g.fillStyle = gr; g.beginPath(); g.roundRect(26 * k, y - 3 * k, 12 * k, 6 * k, 1.5 * k); g.fill();
  g.strokeStyle = "#c9a14a"; g.lineWidth = 1.2 * k; g.beginPath(); g.arc(32 * k, y - 5.5 * k, 2.4 * k, 0, 6.283); g.stroke();
}
function loop(g, o, R, col) { const k = R / 64, y = topOf(o) * k + 1.5 * k; g.strokeStyle = col; g.lineWidth = 1.3 * k; g.beginPath(); g.moveTo(32 * k, y); g.bezierCurveTo(28 * k, y - 7 * k, 36 * k, y - 7 * k, 32 * k, y); g.stroke(); }

function glass(g, o, R) {
  const rnd = rng(seedOf(o)), base = BASE[o.shape] || "#f6d9d4", k = R / 64;
  g.save(); path(g, o, R); g.clip();
  let gr = g.createRadialGradient(24 * k, 22 * k, 3 * k, 32 * k, 35 * k, 35 * k); gr.addColorStop(0, shade(base, 0.35)); gr.addColorStop(0.6, base); gr.addColorStop(1, shade(base, -0.45));
  g.fillStyle = gr; g.fillRect(0, 0, R, R);
  g.globalAlpha = 0.95; g.drawImage(smooth(o.pattern, FELT, R), 0, 0); g.globalAlpha = 1;
  gr = g.createRadialGradient(28 * k, 26 * k, 10 * k, 32 * k, 35 * k, 36 * k); gr.addColorStop(0, "rgba(0,0,0,0)"); gr.addColorStop(1, "rgba(20,8,20,.42)"); g.fillStyle = gr; g.fillRect(0, 0, R, R);
  g.fillStyle = "rgba(255,255,255,.55)"; g.beginPath(); g.ellipse(22 * k, 20 * k, 7.5 * k, 4.5 * k, -0.6, 0, 6.283); g.fill();
  g.fillStyle = "rgba(255,255,255,.95)"; g.beginPath(); g.ellipse(20 * k, 18.5 * k, 2.5 * k, 1.5 * k, -0.6, 0, 6.283); g.fill();
  for (let i = 0; i < 14; i++) { g.fillStyle = `rgba(255,250,230,${0.35 + rnd() * 0.5})`; g.beginPath(); g.arc((10 + rnd() * 44) * k, (12 + rnd() * 46) * k, (0.3 + rnd() * 0.55) * k, 0, 6.283); g.fill(); }
  g.restore();
  stroke(g, o, R, 0.6 + (o.tier ? 0.8 : 0), o.tier ? RIM[o.tier] : shade(base, -0.6));
  cap(g, o, R);
}
function cookie(g, o, R) {
  const rnd = rng(seedOf(o)), k = R / 64;
  g.save(); path(g, o, R); g.clip();
  let gr = g.createRadialGradient(32 * k, 30 * k, 5 * k, 32 * k, 32 * k, 40 * k); gr.addColorStop(0, "#dba066"); gr.addColorStop(0.8, "#c98448"); gr.addColorStop(1, "#a8652f");
  g.fillStyle = gr; g.fillRect(0, 0, R, R);
  for (let i = 0; i < 120; i++) { g.fillStyle = rnd() < 0.5 ? "rgba(120,60,20,.18)" : "rgba(255,230,190,.18)"; g.fillRect(rnd() * R, rnd() * R, 0.8 * k, 0.8 * k); }
  g.restore();
  g.save(); path(g, o, R); g.clip(); g.scale(k, k); maskPath(g, o.shape, o.outline); g.setLineDash([2.2, 1.4]); g.lineCap = "round"; g.lineWidth = 5; g.shadowColor = "rgba(90,40,10,.45)"; g.shadowOffsetY = 0.5 * k; g.shadowBlur = 0.5 * k; g.strokeStyle = o.tier ? RIM[o.tier] : "#fffaf0"; g.stroke(); g.restore();
  const ic = smooth(o.pattern, ICING, R);
  g.save(); path(g, o, R); g.clip();
  g.shadowColor = "rgba(90,40,10,.5)"; g.shadowOffsetY = 1.2 * k; g.shadowBlur = 1 * k; g.drawImage(ic, 0, 0); g.shadowColor = "transparent";
  const hl = canvas(R, "hl"), h = hl.getContext("2d"); h.drawImage(ic, 0, 0); h.globalCompositeOperation = "source-in"; h.fillStyle = "rgba(255,255,255,.45)"; h.fillRect(0, 0, R, R); h.globalCompositeOperation = "destination-out"; h.drawImage(ic, 0.75 * k, 1.2 * k);
  g.drawImage(hl, 0, 0);
  const icd = ic.getContext("2d").getImageData(0, 0, R, R).data, cols = ["#e0565a", "#6f9be0", "#f4cf62", "#fffaf0", "#5fa36f"];
  for (let i = 0; i < 22; i++) { const x = (8 + rnd() * 48) * k, y = (9 + rnd() * 48) * k; if (icd[((y | 0) * R + (x | 0)) * 4 + 3] > 10) continue; g.save(); g.translate(x, y); g.rotate(rnd() * 3.14); g.fillStyle = cols[i % 5]; g.beginPath(); g.roundRect(-1.3 * k, -0.5 * k, 2.6 * k, k, 0.5 * k); g.fill(); g.restore(); }
  g.restore();
  stroke(g, o, R, 0.5, "#7d4a22");
  loop(g, o, R, "#c2463b");
}
function stitch(g, o, R) {
  const rnd = rng(seedOf(o)), base = BASE[o.shape] || "#f6d9d4", k = R / 64;
  g.save(); path(g, o, R); g.clip(); g.fillStyle = base; g.fillRect(0, 0, R, R);
  for (let i = 0; i < 500; i++) { const x = rnd() * R, y = rnd() * R, a = rnd() * 6.28; g.strokeStyle = rnd() < 0.5 ? "rgba(255,255,255,.07)" : "rgba(0,0,0,.07)"; g.lineWidth = 0.35 * k; g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.cos(a) * 1.5 * k, y + Math.sin(a) * 1.5 * k); g.stroke(); }
  let gr = g.createRadialGradient(28 * k, 25 * k, 15 * k, 32 * k, 32 * k, 36 * k); gr.addColorStop(0, "rgba(255,255,255,.12)"); gr.addColorStop(1, "rgba(0,0,0,.22)"); g.fillStyle = gr; g.fillRect(0, 0, R, R);
  const y = smooth(o.pattern, YARN, R);
  g.shadowColor = "rgba(0,0,0,.35)"; g.shadowOffsetY = 0.6 * k; g.shadowBlur = 0.75 * k; g.drawImage(y, 0, 0); g.shadowColor = "transparent";
  const th = canvas(R, "th"), t = th.getContext("2d"); t.drawImage(y, 0, 0); t.globalCompositeOperation = "source-atop"; t.lineWidth = 0.5 * k;
  for (let x = -R; x < R * 2; x += 1.2 * k) { t.strokeStyle = ((x / (1.2 * k)) | 0) % 2 ? "rgba(0,0,0,.16)" : "rgba(255,255,255,.14)"; t.beginPath(); t.moveTo(x, 0); t.lineTo(x - R * 0.55, R); t.stroke(); }
  g.drawImage(th, 0, 0); g.restore();
  stroke(g, o, R, 1, "rgba(255,250,240,.95)", [1.6, 1.6]);
  g.save(); path(g, o, R); g.clip(); g.scale(k, k); maskPath(g, o.shape, o.outline); g.setLineDash([0.8, 2.6]); g.lineWidth = 6; g.strokeStyle = "rgba(255,250,240,.9)"; g.stroke(); g.restore();
  stroke(g, o, R, o.tier ? 1.6 : 0.8, o.tier ? RIM[o.tier] : shade(base, -0.5));
  loop(g, o, R, "#fffaf0");
}
function felt(g, o, R) {   // the old look, kept for comparison (?orn=felt)
  const k = R / 64;
  g.save(); path(g, o, R); g.clip(); g.fillStyle = BASE[o.shape] || "#f6d9d4"; g.fillRect(0, 0, R, R);
  g.imageSmoothingEnabled = false;
  if (o.pattern && /[1-6]/.test(o.pattern)) for (let i = 0; i < 4096; i++) { const c = FELT[o.pattern.charCodeAt(i) - 48]; if (c) { g.fillStyle = c; g.fillRect((i % 64) * k, ((i / 64) | 0) * k, k + 0.5, k + 0.5); } }
  g.restore();
  stroke(g, o, R, o.tier ? 3 : 1.5, RIM[o.tier] || "#3b3331");
}
const LOOKS = { glass, cookie, stitch, felt };
/** Paint a finished ornament into an R x R context (transparent outside its shape). */
export function paintTile(g, o, R = 64) {
  g.save(); g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, R, R);
  LOOKS[STYLE](g, o, R);
  if (o.shape === "tteok" || o.shape === "fluff") { const k = R / 64; g.fillStyle = "#3b3331"; g.fillRect(23 * k, 32 * k, 6 * k, 2 * k); g.fillRect(35 * k, 32 * k, 6 * k, 2 * k); }
  g.restore();
}
