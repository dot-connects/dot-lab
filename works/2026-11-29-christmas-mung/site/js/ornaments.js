// Ornaments on the shared tree (D11, D20, D32). Every ornament is a 64 x 64 tile in one atlas texture (shape mask +
// painted pattern + tier rim) drawn by ONE InstancedMesh, so 400 ornaments cost one draw call.
// Pattern = 4096 digits: 0 = the shape's base felt, 1-6 = the felt colours. Drawn shapes carry an outline polygon.
import * as THREE from "three";
import { TREE_Y, treeRadius } from "./world.js";
import { t, phrase, flag, tierName } from "./i18n.js";
import * as net from "./net.js";

export const FELT = [null, "#c2463b", "#3d7656", "#e9b949", "#fbf8f3", "#5b84c4", "#7a5a40"];
const BASE = { ball: "#c2463b", star: "#e9b949", bell: "#e9b949", cane: "#fbf8f3", tteok: "#fbf8f3", fluff: "#f3e3c8", drawn: "#f6d9d4" };
const RIM = [null, "#e9b949", "#e7a9c6"];
const N = 64, ATLAS = 2048, PER = ATLAS / N, MAX = PER * PER - 1;   // 1023 tiles

/** Draw the shape's mask (white = inside) on a 64 x 64 context. */
export function maskPath(g, shape, outline) {
  g.beginPath();
  const c = 32;
  if (shape === "drawn" && outline?.length >= 3) { outline.forEach(([x, y], i) => g[i ? "lineTo" : "moveTo"](x, y)); g.closePath(); return; }
  if (shape === "ball") { g.arc(c, 35, 25, 0, 6.283); g.rect(26, 4, 12, 8); }
  else if (shape === "star") { for (let k = 0; k < 10; k++) { const a = k / 10 * 6.283, r = k % 2 ? 12 : 29; g[k ? "lineTo" : "moveTo"](c + Math.sin(a) * r, 34 - Math.cos(a) * r); } g.closePath(); }
  else if (shape === "bell") { g.moveTo(c, 6); g.quadraticCurveTo(14, 8, 14, 34); g.lineTo(8, 50); g.lineTo(56, 50); g.lineTo(50, 34); g.quadraticCurveTo(50, 8, c, 6); g.closePath(); g.moveTo(c + 6, 54); g.arc(c, 54, 6, 0, 6.283); }
  else if (shape === "cane") { g.moveTo(22, 60); g.lineTo(22, 22); g.arc(32, 22, 10, Math.PI, 0); g.lineTo(42, 30); g.lineTo(50, 30); g.lineTo(50, 22); g.arc(32, 22, 18, 0, Math.PI, true); g.lineTo(14, 60); g.closePath(); }
  else if (shape === "tteok") { g.moveTo(10, 58); g.bezierCurveTo(4, 30, 14, 6, c, 6); g.bezierCurveTo(50, 6, 60, 30, 54, 58); g.closePath(); }
  else { for (let k = 0; k <= 24; k++) { const a = k / 24 * 6.283, r = 24 + (k % 2 ? 3 : 0); g[k ? "lineTo" : "moveTo"](c + Math.sin(a) * r, 36 - Math.cos(a) * r); } g.closePath(); g.moveTo(14, 18); g.arc(16, 16, 6, 0, 6.283); g.moveTo(54, 18); g.arc(48, 16, 6, 0, 6.283); }
}
const RGB = FELT.map(h => h && [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)));
let PAT = null, PATX = null, PATD = null;
function patternCanvas(pattern) {
  if (!PAT) { PAT = document.createElement("canvas"); PAT.width = PAT.height = N; PATX = PAT.getContext("2d"); PATD = PATX.createImageData(N, N); }
  const d = PATD.data;
  for (let i = 0; i < 4096; i++) { const c = RGB[pattern.charCodeAt(i) - 48]; if (c) { d[i * 4] = c[0]; d[i * 4 + 1] = c[1]; d[i * 4 + 2] = c[2]; d[i * 4 + 3] = 255; } else d[i * 4 + 3] = 0; }
  PATX.putImageData(PATD, 0, 0);
}
/** Paint one ornament into a 64 x 64 context (transparent outside the mask). */
export function paintTile(g, o) {
  g.clearRect(0, 0, N, N);
  g.save(); maskPath(g, o.shape, o.outline); g.clip();
  g.fillStyle = BASE[o.shape] || "#f6d9d4"; g.fillRect(0, 0, N, N);
  if (o.shape === "cane" && !o.pattern) { g.fillStyle = FELT[1]; for (let k = -64; k < 64; k += 10) { g.beginPath(); g.moveTo(k, 64); g.lineTo(k + 5, 64); g.lineTo(k + 69, 0); g.lineTo(k + 64, 0); g.fill(); } }
  if (o.pattern && /[1-6]/.test(o.pattern)) { patternCanvas(o.pattern); g.drawImage(PAT, 0, 0); }   // one ImageData + one drawImage (review 2 #2)
  if (o.shape === "tteok" || o.shape === "fluff") { g.fillStyle = "#3b3331"; g.fillRect(23, 32, 6, 2); g.fillRect(35, 32, 6, 2); }
  // a dashed running stitch just inside the edge: the ornament reads as a felt badge (review 3 #13)
  maskPath(g, o.shape, o.outline); g.setLineDash([3, 2.5]); g.lineWidth = 5.5; g.strokeStyle = "rgba(255,255,255,0.6)"; g.stroke(); g.setLineDash([]);
  g.restore();
  g.save(); maskPath(g, o.shape, o.outline); g.lineWidth = o.tier ? 3 : 1.5; g.strokeStyle = RIM[o.tier] || "#3b3331"; g.stroke(); g.restore();
}

// ---------- the tree surface: v (0 bottom of the foliage .. 1 top) and u (angle 0..1) ----------
const [Y0, Y1] = TREE_Y;
const radiusAt = treeRadius;   // the tree's own shape (world.js), so ornaments sit on the drooping tiers
export function surface(u, v, sx, sy) {
  // clear the cone where the ornament's lower half hangs (the cone widens downward)
  const y = Y0 + v * (Y1 - Y0), r = Math.max(0.3, radiusAt(y), radiusAt(y - 0.5 / Math.max(sy, 0.3))) * sx, a = u * 6.283;
  return { p: new THREE.Vector3(Math.sin(a) * r, y * sy, Math.cos(a) * r), a };
}
export function uvOf(p, sx, sy) {
  const u = ((Math.atan2(p.x, p.z) / 6.283) + 1) % 1, v = Math.min(1, Math.max(0, (p.y / sy - Y0) / (Y1 - Y0)));
  return { u: +u.toFixed(4), v: +v.toFixed(4) };
}

export function makeOrnaments(scene) {
  const atlasCanvas = document.createElement("canvas"); atlasCanvas.width = atlasCanvas.height = ATLAS;
  const atlas = atlasCanvas.getContext("2d");
  const tex = new THREE.CanvasTexture(atlasCanvas); tex.colorSpace = THREE.SRGBColorSpace;
  const tile = document.createElement("canvas"); tile.width = tile.height = N; const tg = tile.getContext("2d");
  const mat = new THREE.MeshLambertMaterial({ map: tex, alphaTest: 0.5, side: THREE.DoubleSide });
  mat.onBeforeCompile = sh => {
    sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nattribute vec2 aTile;")
      .replace("#include <uv_vertex>", `#include <uv_vertex>\nvMapUv = vMapUv * ${(1 / PER).toFixed(6)} + aTile;`);
  };
  const geo = new THREE.PlaneGeometry(0.62, 0.62).translate(0, -0.2, 0);
  const tiles = new THREE.InstancedBufferAttribute(new Float32Array((MAX + 1) * 2), 2); geo.setAttribute("aTile", tiles);
  const mesh = new THREE.InstancedMesh(geo, mat, MAX + 1); mesh.count = 0; mesh.frustumCulled = false; scene.add(mesh);
  let list = [], sx = 1, sy = 1, sig = "";
  const slotOf = new Map(), free = [];   // ornament id -> atlas tile: paint each ornament once (review 2 #2)
  let nextSlot = 0;
  const P0 = new THREE.Vector3(), m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), s1 = new THREE.Vector3(1, 1, 1), Y = new THREE.Vector3(0, 1, 0);
  let badge = 1, pop = null;   // pop: { id, t } the ornament I just hung grows in
  const sc = new THREE.Vector3();
  const sizeOf = i => { const k = pop && list[i]?.id === pop.id ? Math.min(1, pop.t / 0.5) : 1; const b = k < 1 ? badge * (k < 0.7 ? k / 0.7 * 1.2 : 1.2 - (k - 0.7) / 0.3 * 0.2) : badge; return sc.set(b, b, b); };
  function place(i, o) {
    const { p, a } = surface(o.u, o.v, sx, sy);
    p.x += Math.sin(a) * 0.3; p.z += Math.cos(a) * 0.3;   // clear of the foliage up close (review 5 A16)
    q.setFromAxisAngle(Y, a); m4.compose(p, q, sizeOf(i)); mesh.setMatrixAt(i, m4);
  }
  const api = {
    mesh,
    /** Show these ornaments (shared page + mine, mine first so a hidden one still shows to its owner). */
    set(shared, mine = []) {
      const seen = new Set(), next = [];
      for (const o of [...mine, ...shared]) if (!seen.has(o.id) && next.length <= MAX) { seen.add(o.id); next.push(o); }
      const s2 = next.map(o => o.id).join(","); if (s2 === sig) return; sig = s2;
      for (const [id, slot] of slotOf) if (!seen.has(id)) { slotOf.delete(id); free.push(slot); }
      let painted = false;
      list = next;
      list.forEach((o, i) => {
        let slot = slotOf.get(o.id);
        if (slot === undefined) {
          slot = free.pop() ?? nextSlot++; slotOf.set(o.id, slot); painted = true;
          paintTile(tg, o); const cx = (slot % PER) * N, cy = Math.floor(slot / PER) * N;
          atlas.clearRect(cx, cy, N, N); atlas.drawImage(tile, cx, cy);
        }
        // canvas y runs down, texture v runs up
        tiles.setXY(i, (slot % PER) / PER, 1 - (Math.floor(slot / PER) + 1) / PER); place(i, o);
      });
      mesh.count = list.length; tiles.needsUpdate = true; mesh.instanceMatrix.needsUpdate = true; if (painted) tex.needsUpdate = true;
      mesh.boundingSphere = null;   // InstancedMesh caches it; a stale (empty) sphere makes every pick miss (review 2 #1)
    },
    /** The tree's current scale (width, height): re-seat every ornament. */
    resize(w, h) { if (Math.abs(w - sx) < 0.003 && Math.abs(h - sy) < 0.003) return false; sx = w; sy = h; list.forEach((o, i) => place(i, o)); mesh.instanceMatrix.needsUpdate = true; mesh.boundingSphere = null; return true; },
    /** Badges read bigger while the tree is small (review 4 win 3). */
    setBadge(b) { if (b === badge) return false; badge = b; list.forEach((o, i) => place(i, o)); mesh.instanceMatrix.needsUpdate = true; return true; },
    /** The one I just hung pops in; returns its world position (or null). */
    popIn(id) { pop = { id, t: 0 }; const i = list.findIndex(o => o.id === id); if (i < 0) return null; mesh.getMatrixAt(i, m4); return new THREE.Vector3().setFromMatrixPosition(m4); },
    tick(dt) { if (pop && (pop.t += dt) > 0.6) pop = null; return !!pop; },
    pick(ray) { const h = ray.intersectObject(mesh)[0]; return h ? list[h.instanceId] : null; },
    scale: () => [sx, sy],
    /** Turn every ornament to face the camera around the vertical (felt badges read best face-on). */
    face(cam) {
      for (let i = 0; i < list.length; i++) {
        mesh.getMatrixAt(i, m4); const p = P0.setFromMatrixPosition(m4);
        q.setFromAxisAngle(Y, Math.atan2(cam.position.x - p.x, cam.position.z - p.z)); m4.compose(p, q, sizeOf(i)); mesh.setMatrixAt(i, m4);
      }
      mesh.instanceMatrix.needsUpdate = true; mesh.boundingSphere = null;
    },
  };
  return api;
}

// ---------- the sheet: bag -> (draw a shape) -> paint -> phrase -> hang ----------
const $sheet = () => document.getElementById("sheet");
export const el = (tag, props = {}, kids = []) => { const e = Object.assign(document.createElement(tag), props); for (const k of [].concat(kids)) e.append(k); return e; };
export function open(nodes) { const s = $sheet(); s.replaceChildren(...nodes); s.classList.add("on"); document.getElementById("scrim")?.classList.add("on"); window.__uiOpen = true; }
export function closeSheet() { $sheet().classList.remove("on"); document.getElementById("scrim")?.classList.remove("on"); window.__uiOpen = false; }
const css = `
#sheet h3{margin:0 0 10px;font-size:16px}#sheet .grid{display:grid;grid-template-columns:repeat(4,1fr);gap:8px}
#sheet .it{border:2px solid #e3dccf;background:#fff;border-radius:12px;padding:6px 2px;font:inherit;font-size:11.5px;font-weight:700;color:#3b3331;display:flex;flex-direction:column;align-items:center;gap:2px}
#sheet .it canvas{width:48px;height:48px}#sheet .row{display:flex;gap:8px;margin-top:10px;flex-wrap:wrap;align-items:center}
#sheet .row.scroll{flex-wrap:nowrap;overflow-x:auto;margin:8px -14px 0;padding:2px 14px 4px;scrollbar-width:none}#sheet .row.scroll::-webkit-scrollbar{display:none}
#sheet .row.scroll .ph{flex:none}
#sheet .act{position:sticky;bottom:-16px;background:#fffaf2;margin:12px -14px -16px;padding:10px 14px calc(16px + env(safe-area-inset-bottom));box-shadow:0 -1px 0 #3b33310f}
#sheet .act .btn{flex:1}
#sheet .padrow{display:flex;align-items:flex-end;justify-content:center;gap:10px}
#sheet .prev{width:56px;height:56px;border-radius:12px;background:#3d7656;display:flex;align-items:center;justify-content:center;flex:none}#sheet .prev canvas{width:48px;height:48px}
#sheet .tool{border:1.5px solid #e3dccf;background:#fff;border-radius:999px;padding:8px 12px;font:inherit;font-size:13px;font-weight:600;color:#3b3331}
#sheet .btn{border:0;border-radius:999px;padding:11px 16px;font:inherit;font-size:14px;font-weight:700;background:#c2463b;color:#fff}
#sheet .btn.ghost{background:#efe8dc;color:#3b3331}#sheet .pad{width:min(64vw,280px);aspect-ratio:1;display:block;margin:4px auto;border-radius:14px;background:#efe8dc;image-rendering:pixelated;touch-action:none}
#sheet .sw{width:40px;height:40px;border-radius:50%;border:3px solid #fff;box-shadow:0 0 0 2px #d8cfbf}#sheet .sw.on{box-shadow:0 0 0 3px #3b3331}
#sheet .ph{border:2px solid #e3dccf;background:#fff;border-radius:999px;padding:7px 11px;font:inherit;font-size:13px;color:#3b3331}#sheet .ph.on{border-color:#c2463b;background:#fdeeea}
#sheet .muted{font-size:13px;color:#6d625c;line-height:1.5}`;
document.head.append(el("style", { textContent: css }));

function icon(o) { const c = el("canvas", { width: N, height: N }); paintTile(c.getContext("2d"), o); return c; }

export function openBag(items, onHang) {
  const kids = [el("h3", { textContent: t("bag") })];
  if (!items.length) kids.push(el("p", { className: "muted", textContent: t("empty") }));
  else kids.push(el("div", { className: "grid" }, items.map(it => {
    const b = el("button", { className: "it" }, [icon({ shape: it.shape, tier: it.tier, outline: it.kind === "shape" ? [[32, 4], [58, 32], [32, 60], [6, 32]] : null }), t("orn." + it.shape), el("span", { textContent: tierName(it.tier) })]);
    b.onclick = () => edit(it, onHang); return b;
  })));
  kids.push(el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })]));
  open(kids);
}

/** Pad that draws in 64 x 64 cells; mode "shape" collects a closed outline, "paint" sets pattern digits. */
function edit(it, onHang) {
  const draft = JSON.parse(net.store.get("mung.draft." + it.id) || "null") || { item: it.id, shape: it.shape, tier: it.tier, pattern: "0".repeat(4096), outline: null, phrase: 0 };
  const save = () => net.store.set("mung.draft." + it.id, JSON.stringify(draft));
  const needShape = it.kind === "shape" && !draft.outline;
  let mode = needShape ? "shape" : "paint", color = 1, size = 2;
  const pad = el("canvas", { className: "pad", width: N, height: N }), g = pad.getContext("2d");
  for (const ev of ["touchstart", "touchmove"]) pad.addEventListener(ev, e => e.preventDefault(), { passive: false });   // README touch rule 1
  const pat = draft.pattern.split("");
  let stroke = [];
  const redraw = () => {
    draft.pattern = pat.join("");
    if (mode === "shape") { g.clearRect(0, 0, N, N); g.strokeStyle = "#3b3331"; g.lineWidth = 1.5; g.beginPath(); stroke.forEach(([x, y], i) => g[i ? "lineTo" : "moveTo"](x, y)); g.stroke(); }
    else { paintTile(g, draft); paintTile(pg, draft); }
  };
  const cell = e => { const r = pad.getBoundingClientRect(); return [Math.max(0, Math.min(63, Math.floor((e.clientX - r.left) / r.width * N))), Math.max(0, Math.min(63, Math.floor((e.clientY - r.top) / r.height * N)))]; };
  const dab = ([x, y]) => { for (let dy = -size + 1; dy < size; dy++) for (let dx = -size + 1; dx < size; dx++) { const X = x + dx, Yy = y + dy; if (X >= 0 && X < N && Yy >= 0 && Yy < N) pat[Yy * N + X] = String(color); } };
  let down = false, lastC = null;
  const undo = [];   // the pattern before each stroke
  const prev = el("canvas", { width: N, height: N }), pg = prev.getContext("2d");
  pad.addEventListener("pointerdown", e => { down = true; pad.setPointerCapture(e.pointerId); const c = cell(e); if (mode === "shape") stroke = [c]; else { undo.push(pat.join("")); if (undo.length > 30) undo.shift(); dab(c); lastC = c; } redraw(); });
  pad.addEventListener("pointermove", e => {
    if (!down) return; const c = cell(e);
    if (mode === "shape") { const l = stroke[stroke.length - 1]; if (Math.hypot(c[0] - l[0], c[1] - l[1]) >= 2) stroke.push(c); }
    else { const steps = Math.max(1, Math.hypot(c[0] - lastC[0], c[1] - lastC[1])); for (let s = 1; s <= steps; s++) dab([Math.round(lastC[0] + (c[0] - lastC[0]) * s / steps), Math.round(lastC[1] + (c[1] - lastC[1]) * s / steps)]); lastC = c; }
    redraw();
  });
  pad.addEventListener("pointerup", () => {
    down = false;
    if (mode === "shape" && stroke.length >= 6) {   // keep <= 64 points
      const k = Math.ceil(stroke.length / 64); draft.outline = stroke.filter((_, i) => i % k === 0).slice(0, 64); mode = "paint"; render();
    }
    save();
  });
  const render = () => {
    const kids = [el("h3", { textContent: mode === "shape" ? t("shape") : t("paint") }), mode === "paint" ? el("div", { className: "padrow" }, [pad, el("div", { className: "prev" }, [prev])]) : pad];
    if (mode === "paint") {
      kids.push(el("div", { className: "row" }, [...FELT.map((c, i) => {
        const b = el("button", { className: "sw" + (i === color ? " on" : "") }); b.style.background = c || "repeating-conic-gradient(#ddd 0 25%,#fff 0 50%) 0/10px 10px";
        b.onclick = () => { color = i; render(); }; return b;
      })]));
      kids.push(el("div", { className: "row" }, [
        el("button", { className: "tool", textContent: (size === 2 ? "● " : "• ") + t("brush"), onclick: () => { size = size === 2 ? 1 : 2; render(); } }),
        el("button", { className: "tool", textContent: "↶ " + t("undo"), onclick: () => { if (undo.length) { pat.splice(0, N * N, ...undo.pop()); save(); redraw(); } } }),
        el("button", { className: "tool", textContent: t("clear"), onclick: () => { undo.push(pat.join("")); pat.fill("0"); save(); redraw(); } })]));
      kids.push(el("p", { className: "muted", textContent: t("phrasePick"), style: "margin:12px 0 0;font-weight:600" }));
      kids.push(el("div", { className: "row scroll" }, [0, 1, 2, 3, 4, 5, 6, 7].map(i => el("button", { className: "ph" + (draft.phrase === i ? " on" : ""), textContent: phrase(i), onclick: e => { draft.phrase = i; save(); e.currentTarget.parentNode.querySelectorAll(".ph").forEach(b => b.classList.toggle("on", b === e.currentTarget)); } }))));
      kids.push(el("div", { className: "row act" }, [
        el("button", { className: "btn", textContent: t("hang"), onclick: () => { save(); closeSheet(); onHang(draft); } }),
        el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })]));
    } else kids.push(el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })]));
    open(kids); redraw();
  };
  render();
}

/** Ornament popup: flag + the phrase in my language + report. */
export function showOrnament(o, mineIds) {
  const c = icon(o); c.style.cssText = "width:96px;height:96px;display:block;margin:0 auto 8px";
  const kids = [c, el("h3", { textContent: `${flag(o.country)}  ${phrase(o.phrase)}`, style: "text-align:center" }),
    el("p", { className: "muted", textContent: `${t("orn." + o.shape)} · ${tierName(o.tier)}`, style: "text-align:center;margin:0" })];
  const row = [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })];
  if (!mineIds.has(o.id)) row.push(el("button", { className: "btn ghost", textContent: "⚑ " + t("report"), onclick: async e => { e.target.disabled = true; try { await net.report(o.id); } catch {} window.__toast?.(t("reported")); closeSheet(); } }));
  kids.push(el("div", { className: "row", style: "justify-content:center" }, row));
  open(kids);
}
