// Ornaments on the shared tree (D11, D20, D39). Every ornament is a tile in one atlas texture drawn by ONE
// InstancedMesh, so 400 ornaments cost one draw call. Pattern = 4096 digits (64 x 64): 0 = empty, 1-9 = palette
// colours. The pattern is a drawing of the ornament's shape; ornstyle.js blows it into glass.
import * as THREE from "three";
import { TREE_Y, treeRadius } from "./world.js";
import { t, phrase, flag, tierName } from "./i18n.js";
import * as net from "./net.js";
import { PALETTE, SAMPLE_KEYS, sample, startFor, toStr, fromStr, inflate, paintTile, line } from "./ornstyle.js";
export { paintTile };
const N = 64, TS = 96, PER = 21, ATLAS = TS * PER, MAX = PER * PER - 1;   // 96 px tiles, 440 slots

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
  // the 12-25 lighting (D44): a wave climbs the tree (uWave 0..1 over the tree's height) and each ornament lights as it passes
  const glowU = { uWave: { value: 0 }, uGlow: { value: 0 }, uY0: { value: TREE_Y[0] }, uY1: { value: TREE_Y[1] }, uTime: { value: 0 }, uTw: { value: 0 }, uPop: { value: new THREE.Vector3(0, -99, 0) }, uPopK: { value: 0 } };   // uPop: the one just hung glows in its own colour (night turns red to black)   // uTw: tree sparkle A, each ornament flares on its own beat (D46)
  mat.onBeforeCompile = sh => {
    Object.assign(sh.uniforms, glowU);
    sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nattribute vec2 aTile;\nuniform float uWave, uY0, uY1;\nuniform vec3 uPop;\nvarying float vLit, vPh, vPop;")
      .replace("#include <uv_vertex>", `#include <uv_vertex>\nvMapUv = vMapUv * ${(1 / PER).toFixed(6)} + aTile;\nvec3 o0 = (instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz; vLit = clamp((uWave - (o0.y - uY0) / (uY1 - uY0)) * 8.0, 0.0, 1.0); vPh = fract(sin(dot(o0, vec3(12.9898, 78.233, 37.719))) * 43758.5453); vPop = 1.0 - step(0.05, distance(o0, uPop));`);
    sh.fragmentShader = sh.fragmentShader.replace("#include <common>", "#include <common>\nuniform float uGlow, uTime, uTw, uPopK;\nvarying float vLit, vPh, vPop;")
      .replace("#include <emissivemap_fragment>", "#include <emissivemap_fragment>\ntotalEmissiveRadiance += diffuseColor.rgb * vLit * uGlow * mix(1.0, 0.35 + 1.6 * pow(abs(sin(uTime * (1.2 + vPh * 2.5) + vPh * 40.0)), 10.0), uTw) + diffuseColor.rgb * vPop * uPopK;");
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
  let badge = 1, pop = null;   // pop: { id, t, base } the ornament I just hung grows in: 1.8x, lit, swinging and held out from the tree for the 2.6 s visit (D55)
  const sc = new THREE.Vector3(), Z = new THREE.Vector3(0, 0, 1), qz = new THREE.Quaternion();
  const sizeOf = i => {
    if (!pop || list[i]?.id !== pop.id) return sc.set(badge, badge, badge);
    const k = Math.min(1, pop.t / 0.5), big = 1 + 0.8 * Math.min(1, Math.max(0, (2.6 - pop.t) / 0.4));
    const b = badge * big * (k < 1 ? (k < 0.7 ? k / 0.7 * 1.2 : 1.2 - (k - 0.7) / 0.3 * 0.2) : 1); return sc.set(b, b, b);
  };
  // the plane hangs from its top edge (geo is shifted down), so a turn about its own z is a pendulum swing
  const swing = i => { if (pop && list[i]?.id === pop.id) q.multiply(qz.setFromAxisAngle(Z, 0.42 * Math.exp(-pop.t * 1.5) * Math.sin(pop.t * 9.5))); };
  // 1.8x it would dip into the boughs under it: for the visit it floats out from the tree, up to 0.6 m, and the glow follows
  const lift = (i, p) => { if (!pop?.base || list[i]?.id !== pop.id) return; const b = pop.base, l = Math.hypot(b.x, b.z) || 1, d = 0.6 * Math.min(1, pop.t / 0.4, Math.max(0, (2.6 - pop.t) / 0.4));
    p.set(b.x + b.x / l * d, b.y, b.z + b.z / l * d); glowU.uPop.value.copy(p); };
  function place(i, o) {
    const { p, a } = surface(o.u, o.v, sx, sy);
    p.x += Math.sin(a) * 0.2; p.z += Math.cos(a) * 0.2;   // clear of the foliage up close (review 5 A16)
    if (pop && o.id === pop.id) pop.base = p.clone(); lift(i, p);
    q.setFromAxisAngle(Y, a); swing(i); m4.compose(p, q, sizeOf(i)); mesh.setMatrixAt(i, m4);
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
    /** The tree's shape changed under the ornaments (growth mockups): seat them again. */
    reseat() { list.forEach((o, i) => place(i, o)); mesh.instanceMatrix.needsUpdate = true; mesh.boundingSphere = null; },
    /** Badges read bigger while the tree is small (review 4 win 3). */
    setBadge(b) { if (b === badge) return false; badge = b; list.forEach((o, i) => place(i, o)); mesh.instanceMatrix.needsUpdate = true; return true; },
    /** The one I just hung pops in; returns its world position (or null). */
    popIn(id) { pop = { id, t: 0 }; const j = queue.findIndex(x => x[1].id === id); if (j >= 0) { paintSlot(queue.splice(j, 1)[0]); tex.needsUpdate = true; } const i = list.findIndex(o => o.id === id); if (i < 0) return null; mesh.getMatrixAt(i, m4); const at = new THREE.Vector3().setFromMatrixPosition(m4); glowU.uPop.value.copy(at); pop.base = at.clone(); return at; },
    tick(dt) {
      if (queue.length) { for (const job of queue.splice(0, 25)) paintSlot(job); tex.needsUpdate = true; }
      if (pop && (pop.t += dt) > 2.6) pop = null;
      glowU.uPopK.value = pop ? 0.8 * Math.min(1, pop.t / 0.3, (2.6 - pop.t) / 0.4) : 0; return !!pop;
    },
    pick(ray) { const h = ray.intersectObject(mesh)[0]; return h ? list[h.instanceId] : null; },
    scale: () => [sx, sy],
    /** wave: 0..1 up the tree (above 1 = all lit); glow: how bright a lit ornament is. Heights follow the tree's scale. */
    glow(wave, glow, tw = 0, time = 0) { glowU.uWave.value = wave; glowU.uGlow.value = glow; glowU.uTw.value = tw; glowU.uTime.value = time; glowU.uY0.value = TREE_Y[0] * sy; glowU.uY1.value = TREE_Y[1] * sy; },
    /** World positions of the ornaments (sparkles as the wave passes). */
    points() { return list.map((o, i) => { mesh.getMatrixAt(i, m4); return new THREE.Vector3().setFromMatrixPosition(m4); }); },
    /** Turn every ornament to face the camera around the vertical (felt badges read best face-on). */
    face(cam) {
      for (let i = 0; i < list.length; i++) {
        mesh.getMatrixAt(i, m4); const p = P0.setFromMatrixPosition(m4); lift(i, p);
        q.setFromAxisAngle(Y, Math.atan2(cam.position.x - p.x, cam.position.z - p.z)); swing(i); m4.compose(p, q, sizeOf(i)); mesh.setMatrixAt(i, m4);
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
#sheet .prev{width:min(30vw,128px);aspect-ratio:1;border-radius:16px;background:radial-gradient(circle at 35% 30%,#4f8a66,#2c5a40);display:flex;align-items:center;justify-content:center;flex:none}#sheet .prev canvas{width:92%;height:92%}
#sheet .padrow .pad{width:min(56vw,250px);margin:0}
#sheet .samples .smp{flex:none;width:58px;height:58px;border:2px solid #e3dccf;border-radius:14px;background:radial-gradient(circle at 35% 30%,#4f8a66,#2c5a40);padding:3px}#sheet .samples .smp.on{border-color:#c2463b}#sheet .samples canvas{width:100%;height:100%}
#sheet .tool{border:1.5px solid #e3dccf;background:#fff;border-radius:999px;padding:8px 12px;font:inherit;font-size:13px;font-weight:600;color:#3b3331}
#sheet .btn{border:0;border-radius:999px;padding:11px 16px;font:inherit;font-size:14px;font-weight:700;background:#c2463b;color:#fff}
#sheet .btn.ghost{background:#efe8dc;color:#3b3331}#sheet .pad{width:min(64vw,280px);aspect-ratio:1;display:block;margin:4px auto;border-radius:14px;background:#efe8dc;image-rendering:pixelated;touch-action:none}
#sheet .sw{width:40px;height:40px;border-radius:50%;border:3px solid #fff;box-shadow:0 0 0 2px #d8cfbf}#sheet .sw.on{box-shadow:0 0 0 3px #3b3331}
#sheet .ph{border:2px solid #e3dccf;background:#fff;border-radius:999px;padding:7px 11px;font:inherit;font-size:13px;color:#3b3331}#sheet .ph.on{border-color:#c2463b;background:#fdeeea}
#sheet .muted{font-size:13px;color:#6d625c;line-height:1.5}
#sheet .works{display:grid;grid-template-columns:1fr 1fr;gap:10px}#sheet .works a{display:flex;flex-direction:column;gap:5px;color:#3b3331;text-decoration:none;font-size:13px;font-weight:600}
#sheet .works img{width:100%;aspect-ratio:1;object-fit:cover;border-radius:12px;background:#efe8dc}`;
document.head.append(el("style", { textContent: css }));

function icon(o, R = 96) { const c = el("canvas", { width: R, height: R }); paintTile(c.getContext("2d"), o, R); return c; }
const glass = (p, R, tier) => { const c = el("canvas", { width: R, height: R }); inflate(c.getContext("2d"), p, R, tier); return c; };

export function openBag(items, onHang) {
  const kids = [el("h3", { textContent: t("bag") })];
  if (!items.length) kids.push(el("p", { className: "muted", textContent: t("empty") }));
  else kids.push(el("div", { className: "grid" }, items.map(it => {
    const b = el("button", { className: "it" }, [icon({ shape: it.shape, tier: it.tier }), t("orn." + it.shape), el("span", { textContent: tierName(it.tier) })]);
    b.onclick = () => edit(it, onHang); return b;
  })));
  kids.push(el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })]));
  open(kids);
}

/** The editor: draw the ornament's shape (or start from a sample in a colour) and watch it turn to glass live. */
function edit(it, onHang) {
  const [k0, c0] = startFor(it.shape);
  const saved = JSON.parse(net.store.get("mung.draft." + it.id) || "null");
  const draft = saved && /[1-9]/.test(saved.pattern || "") ? saved : { item: it.id, shape: it.shape, tier: it.tier, pattern: toStr(sample(k0, c0)), phrase: 0 };
  let pat = fromStr(draft.pattern), color = c0, size = 3, pick = saved ? null : k0;   // pick: a sample still untouched (a colour tap recolours it)
  const undo = [];
  const save = () => {
    draft.pattern = toStr(pat);
    // a drawn-shape item still needs an outline for the Worker: the drawing's bounding box
    let x0 = 64, y0 = 64, x1 = -1, y1 = -1; for (let i = 0; i < 4096; i++) if (pat[i]) { const x = i % 64, y = i >> 6; x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
    draft.outline = it.kind === "shape" && x1 >= 0 ? [[x0, y0], [x1, y0], [x1, y1], [x0, y1]] : null;
    net.store.set("mung.draft." + it.id, JSON.stringify(draft));
  };
  const pad = el("canvas", { className: "pad", width: N, height: N }), g = pad.getContext("2d");
  const prev = el("canvas", { width: 160, height: 160 }), pg = prev.getContext("2d");
  for (const ev of ["touchstart", "touchmove"]) pad.addEventListener(ev, e => e.preventDefault(), { passive: false });   // README touch rule 1
  let raf = 0;
  const redraw = () => {
    g.clearRect(0, 0, N, N); for (let i = 0; i < 4096; i++) if (pat[i]) { g.fillStyle = PALETTE[pat[i]]; g.fillRect(i % N, i >> 6, 1, 1); }
    if (!raf) raf = requestAnimationFrame(() => { raf = 0; inflate(pg, pat, 160, it.tier); });
  };
  const cell = e => { const r = pad.getBoundingClientRect(); return [Math.max(0, Math.min(63, Math.floor((e.clientX - r.left) / r.width * N))), Math.max(0, Math.min(63, Math.floor((e.clientY - r.top) / r.height * N)))]; };
  let down = false, last = null;
  pad.addEventListener("pointerdown", e => { down = true; pad.setPointerCapture(e.pointerId); undo.push(pat.slice()); if (undo.length > 30) undo.shift(); pick = null; last = cell(e); line(pat, last, last, size - 1, color); redraw(); });
  pad.addEventListener("pointermove", e => { if (!down) return; const c = cell(e); line(pat, last, c, size - 1, color); last = c; redraw(); });
  pad.addEventListener("pointerup", () => { down = false; save(); });
  const setPat = p => { undo.push(pat.slice()); pat = p; save(); redraw(); };
  // colours (a tap recolours an untouched sample), tools, samples in the current colour
  const sws = PALETTE.map((c, i) => { if (!c) return null; const b = el("button", { className: "sw", ariaLabel: c }); b.style.background = c; b.onclick = () => { color = i; paint(); if (pick) setPat(sample(pick, color)); }; return b; }).filter(Boolean);
  const strip = el("div", { className: "row scroll samples" });
  const paint = () => {
    sws.forEach((b, i) => b.classList.toggle("on", i + 1 === color));
    strip.replaceChildren(...SAMPLE_KEYS.map(k => { const b = el("button", { className: "smp" + (k === pick ? " on" : "") }, [glass(sample(k, color), 96, 0)]); b.onclick = () => { pick = k; setPat(sample(k, color)); paint(); }; return b; }));
  };
  const brush = el("button", { className: "tool" }); const setBrush = () => { brush.textContent = (size === 3 ? "● " : "• ") + t("brush"); }; setBrush();
  brush.onclick = () => { size = size === 3 ? 2 : 3; setBrush(); };
  const kids = [
    el("h3", { textContent: t("drawHint") }),
    el("div", { className: "padrow" }, [pad, el("div", { className: "prev" }, [prev])]),
    el("div", { className: "row" }, sws),
    el("div", { className: "row" }, [brush,
      el("button", { className: "tool", textContent: "↶ " + t("undo"), onclick: () => { if (undo.length) { pat = undo.pop(); save(); redraw(); } } }),
      el("button", { className: "tool", textContent: t("clear"), onclick: () => { pick = null; setPat(new Uint8Array(4096)); paint(); } })]),
    el("p", { className: "muted", textContent: t("samples"), style: "margin:12px 0 0;font-weight:600" }), strip,
    el("p", { className: "muted", textContent: t("phrasePick"), style: "margin:12px 0 0;font-weight:600" }),
    el("div", { className: "row scroll" }, [0, 1, 2, 3, 4, 5, 6, 7].map(i => el("button", { className: "ph" + (draft.phrase === i ? " on" : ""), textContent: phrase(i), onclick: e => { draft.phrase = i; save(); e.currentTarget.parentNode.querySelectorAll(".ph").forEach(b => b.classList.toggle("on", b === e.currentTarget)); } }))),
    el("div", { className: "row act" }, [
      el("button", { className: "btn", textContent: t("hang"), onclick: () => { if (!pat.some(v => v)) return; save(); closeSheet(); onHang(draft); } }),
      el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })]),
  ];
  open(kids); paint(); redraw();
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
