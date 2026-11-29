// Ornaments on the shared tree (D11, D20, D32). Every ornament is a 64 x 64 tile in one atlas texture (shape mask +
// painted pattern + tier rim) drawn by ONE InstancedMesh, so 400 ornaments cost one draw call.
// Pattern = 4096 digits: 0 = the shape's base felt, 1-6 = the felt colours. Drawn shapes carry an outline polygon.
import * as THREE from "three";
import { TREE_Y, treeRadius } from "./world.js";
import { t, phrase, flag, tierName } from "./i18n.js";
import * as net from "./net.js";

import { FELT, paintTile as paintStyled, maskPath } from "./ornstyle.js";
export { FELT, maskPath };
const N = 64, TS = 96, PER = 21, ATLAS = TS * PER, MAX = PER * PER - 1;   // 96 px tiles (smoothed looks need the room), 440 slots
// a plain cane gets its red stripes as a drawing, so every look smooths and shades them like a drawing
const CANE = (() => { let p = ""; for (let y = 0; y < 64; y++) for (let x = 0; x < 64; x++) p += (x + y) % 10 < 4 ? "1" : "0"; return p; })();
const withStripes = o => o.shape === "cane" && !(o.pattern && /[1-6]/.test(o.pattern)) ? { ...o, pattern: CANE } : o;
/** A finished ornament at R px. */
export const paintTile = (g, o, R = N) => paintStyled(g, withStripes(o), R);
/** The drawing pad: flat cells, so people see exactly what they paint. */
function paintPad(g, o) {
  g.clearRect(0, 0, N, N); g.save(); maskPath(g, o.shape, o.outline); g.clip();
  g.fillStyle = { ball: "#c2463b", star: "#e9b949", bell: "#e9b949", cane: "#fbf8f3", tteok: "#fbf8f3", fluff: "#f3e3c8" }[o.shape] || "#f6d9d4"; g.fillRect(0, 0, N, N);
  for (let i = 0; i < 4096; i++) { const c = FELT[o.pattern.charCodeAt(i) - 48]; if (c) { g.fillStyle = c; g.fillRect(i % N, (i / N) | 0, 1, 1); } }
  g.restore(); maskPath(g, o.shape, o.outline); g.lineWidth = 0.8; g.strokeStyle = "#3b3331"; g.stroke();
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
  const tile = document.createElement("canvas"); tile.width = tile.height = TS; const tg = tile.getContext("2d");
  const mat = new THREE.MeshLambertMaterial({ map: tex, alphaTest: 0.5, side: THREE.DoubleSide });
  mat.onBeforeCompile = sh => {
    sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nattribute vec2 aTile;")
      .replace("#include <uv_vertex>", `#include <uv_vertex>\nvMapUv = vMapUv * ${(1 / PER).toFixed(6)} + aTile;`);
  };
  const geo = new THREE.PlaneGeometry(0.36, 0.36).translate(0, -0.12, 0);
  const tiles = new THREE.InstancedBufferAttribute(new Float32Array((MAX + 1) * 2), 2); geo.setAttribute("aTile", tiles);
  const mesh = new THREE.InstancedMesh(geo, mat, MAX + 1); mesh.count = 0; mesh.frustumCulled = false; scene.add(mesh);
  let list = [], sx = 1, sy = 1, sig = "";
  const slotOf = new Map(), free = [];   // ornament id -> atlas tile: paint each ornament once (review 2 #2)
  let nextSlot = 0;
  const queue = [];   // [slot, ornament] still to paint: 400 smoothed tiles at once froze a phone for a second
  const paintSlot = ([slot, o]) => { if (slotOf.get(o.id) !== slot) return; paintTile(tg, o, TS); atlas.drawImage(tile, (slot % PER) * TS, Math.floor(slot / PER) * TS); };
  const P0 = new THREE.Vector3(), m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), s1 = new THREE.Vector3(1, 1, 1), Y = new THREE.Vector3(0, 1, 0);
  let badge = 1, pop = null;   // pop: { id, t } the ornament I just hung grows in
  const sc = new THREE.Vector3();
  const sizeOf = i => { const k = pop && list[i]?.id === pop.id ? Math.min(1, pop.t / 0.5) : 1; const b = k < 1 ? badge * (k < 0.7 ? k / 0.7 * 1.2 : 1.2 - (k - 0.7) / 0.3 * 0.2) : badge; return sc.set(b, b, b); };
  function place(i, o) {
    const { p, a } = surface(o.u, o.v, sx, sy);
    p.x += Math.sin(a) * 0.2; p.z += Math.cos(a) * 0.2;   // clear of the foliage up close (review 5 A16)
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
          atlas.clearRect((slot % PER) * TS, Math.floor(slot / PER) * TS, TS, TS); queue.push([slot, o]);   // painted a few a frame in tick()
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
    popIn(id) { pop = { id, t: 0 }; const j = queue.findIndex(x => x[1].id === id); if (j >= 0) { paintSlot(queue.splice(j, 1)[0]); tex.needsUpdate = true; } const i = list.findIndex(o => o.id === id); if (i < 0) return null; mesh.getMatrixAt(i, m4); return new THREE.Vector3().setFromMatrixPosition(m4); },
    tick(dt) {
      if (queue.length) { for (const job of queue.splice(0, 25)) paintSlot(job); tex.needsUpdate = true; }
      if (pop && (pop.t += dt) > 0.6) pop = null; return !!pop;
    },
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
#sheet .prev{width:76px;height:76px;border-radius:14px;background:radial-gradient(circle at 35% 30%,#4f8a66,#2c5a40);display:flex;align-items:center;justify-content:center;flex:none}#sheet .prev canvas{width:66px;height:66px}
#sheet .tool{border:1.5px solid #e3dccf;background:#fff;border-radius:999px;padding:8px 12px;font:inherit;font-size:13px;font-weight:600;color:#3b3331}
#sheet .btn{border:0;border-radius:999px;padding:11px 16px;font:inherit;font-size:14px;font-weight:700;background:#c2463b;color:#fff}
#sheet .btn.ghost{background:#efe8dc;color:#3b3331}#sheet .pad{width:min(64vw,280px);aspect-ratio:1;display:block;margin:4px auto;border-radius:14px;background:#efe8dc;image-rendering:pixelated;touch-action:none}
#sheet .sw{width:40px;height:40px;border-radius:50%;border:3px solid #fff;box-shadow:0 0 0 2px #d8cfbf}#sheet .sw.on{box-shadow:0 0 0 3px #3b3331}
#sheet .ph{border:2px solid #e3dccf;background:#fff;border-radius:999px;padding:7px 11px;font:inherit;font-size:13px;color:#3b3331}#sheet .ph.on{border-color:#c2463b;background:#fdeeea}
#sheet .muted{font-size:13px;color:#6d625c;line-height:1.5}`;
document.head.append(el("style", { textContent: css }));

function icon(o, R = 96) { const c = el("canvas", { width: R, height: R }); paintTile(c.getContext("2d"), o, R); return c; }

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
    else { paintPad(g, draft); paintTile(pg, draft, 128); }
  };
  const cell = e => { const r = pad.getBoundingClientRect(); return [Math.max(0, Math.min(63, Math.floor((e.clientX - r.left) / r.width * N))), Math.max(0, Math.min(63, Math.floor((e.clientY - r.top) / r.height * N)))]; };
  const dab = ([x, y]) => { for (let dy = -size + 1; dy < size; dy++) for (let dx = -size + 1; dx < size; dx++) { const X = x + dx, Yy = y + dy; if (X >= 0 && X < N && Yy >= 0 && Yy < N) pat[Yy * N + X] = String(color); } };
  let down = false, lastC = null;
  const undo = [];   // the pattern before each stroke
  const prev = el("canvas", { width: 128, height: 128 }), pg = prev.getContext("2d");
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
  const c = icon(o, 256); c.style.cssText = "width:128px;height:128px;display:block;margin:0 auto 8px";
  const kids = [c, el("h3", { textContent: `${flag(o.country)}  ${phrase(o.phrase)}`, style: "text-align:center" }),
    el("p", { className: "muted", textContent: `${t("orn." + o.shape)} · ${tierName(o.tier)}`, style: "text-align:center;margin:0" })];
  const row = [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })];
  if (!mineIds.has(o.id)) row.push(el("button", { className: "btn ghost", textContent: "⚑ " + t("report"), onclick: async e => { e.target.disabled = true; try { await net.report(o.id); } catch {} window.__toast?.(t("reported")); closeSheet(); } }));
  kids.push(el("div", { className: "row", style: "justify-content:center" }, row));
  open(kids);
}
