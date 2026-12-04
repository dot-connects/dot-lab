// The felt village (look A, mockup r3): a round island R = 23 m, the giant tree in the middle, six districts.
// Static pieces are merged per material at the end so a phone draws ~30 meshes for the whole village.
// Round 3 (Fable design review): one painted ground map, a six-tier snowy tree, lamps, snowmen, a sky and horizon.
import * as THREE from "three";
import { makeStar } from "./star.js";
import { mergeGeometries } from "https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/utils/BufferGeometryUtils.js";
import { RoundedBoxGeometry } from "https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/geometries/RoundedBoxGeometry.js";
import { canvasTex } from "./tteok3d.js";
import { t } from "./i18n.js";

export const R = 23;
export const HILL = { x: 0, z: -15, r: 7.5, h: 2.6 };
export const groundY = (x, z) => { const d2 = ((x - HILL.x) ** 2 + (z - HILL.z) ** 2) / HILL.r ** 2; return d2 < 1 ? HILL.h * (1 - d2) ** 2 : 0; };
export const AT = (deg, r) => { const a = deg * Math.PI / 180; return [Math.sin(a) * r, Math.cos(a) * r]; };
export const DISTRICTS = [
  { id: "homes", deg: 0 }, { id: "market", deg: 60 }, { id: "field", deg: 120 },
  { id: "hill", deg: 180 }, { id: "forest", deg: 240 }, { id: "lake", deg: 300 },
].map(d => ({ ...d, p: AT(d.deg, 15) }));
export const FIRES = [AT(35, 6), AT(155, 6), AT(275, 6), AT(300, 11)];
export const LIMITS = { treeR: 4.6 };            // nobody walks inside treeR (grows with the tree)
export const START = AT(30, 10.5);               // off the homes spoke: the first view looks past the houses (review 3 #3)

const fibre = canvasTex((g, n) => {
  g.fillStyle = "#c8c8c8"; g.fillRect(0, 0, n, n);
  for (let i = 0; i < 5000; i++) {
    const x = Math.random() * n, y = Math.random() * n, a = Math.random() * Math.PI, l = 3 + Math.random() * 7, v = 150 + Math.random() * 105;
    g.strokeStyle = `rgba(${v},${v},${v},.55)`; g.lineWidth = 0.6 + Math.random() * 0.8;
    g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l); g.stroke();
  }
});
fibre.repeat.set(2, 2);
const mats = new Map();
/** Anything within a few metres of the camera dissolves (screen-door dither), so a house between the camera and me
 *  never fills the screen: the camera always sits outward of me, often behind a district. */
/** Me in view space, set by main.js each frame. Only what stands on the camera -> me line dissolves (review 4 #1). */
export const ME_VIEW = { value: new THREE.Vector3(0, 0, -1e4) };
export const nearFade = sh => {
  sh.uniforms.uMe = ME_VIEW;
  sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nvarying vec3 vFadeV;").replace("#include <project_vertex>", "#include <project_vertex>\nvFadeV = mvPosition.xyz;");
  sh.fragmentShader = sh.fragmentShader.replace("#include <common>", "#include <common>\nuniform vec3 uMe; varying vec3 vFadeV;").replace("#include <clipping_planes_fragment>", `#include <clipping_planes_fragment>
  { float tt = clamp(dot(vFadeV, uMe) / dot(uMe, uMe), 0.0, 1.0);
    if (tt < 0.9) { float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))); if (n > smoothstep(0.45, 1.1, length(vFadeV - uMe * tt))) discard; } }`);
};
function felt(c, hq) {
  const k = c + hq;
  if (!mats.has(k)) {
    const m = hq
      ? new THREE.MeshPhysicalMaterial({ color: c, map: fibre, bumpMap: fibre, bumpScale: 2.2, roughness: 1, sheen: 1, sheenRoughness: 0.45, sheenColor: new THREE.Color(c).lerp(new THREE.Color(0xffffff), 0.6) })
      : new THREE.MeshLambertMaterial({ color: c, map: fibre });
    m.onBeforeCompile = nearFade; mats.set(k, m);
  }
  return mats.get(k);
}
let GLOW_TEX = null;
const glowTex = () => GLOW_TEX ||= canvasTex((g, n) => { const r = g.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2); r.addColorStop(0, "rgba(255,255,255,1)"); r.addColorStop(0.35, "rgba(255,255,255,.45)"); r.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = r; g.fillRect(0, 0, n, n); }, 64);
/** Warm additive disc on the snow: a cheap stand-in for a point light on phones. */
function glowMat(color = "#ff9a3c", opacity = 0.85) {
  const m = new THREE.MeshBasicMaterial({ map: glowTex(), color, opacity, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false }); m.onBeforeCompile = nearFade; return m;
}
const glowMats = new Map();
const glow = c => { if (!glowMats.has(c)) { const m = new THREE.MeshBasicMaterial({ color: c }); m.onBeforeCompile = nearFade; glowMats.set(c, m); } return glowMats.get(c); };

// ---------- mochi shapes (operator 12-04, design/mochi-village): every object soft and chubby like the mochi star ----------
const rbox = (w, h, d, r = 0.08) => new RoundedBoxGeometry(w, h, d, 2, Math.min(r, w / 2, h / 2, d / 2) * 0.999);
const stick = (r, len) => new THREE.CapsuleGeometry(r, Math.max(0.01, len - 2 * r), 3, 8);
/** A polygon with every corner rounded off (cut `cr` back along both edges), as a Shape. */
function roundPoly(pts, cr) {
  const s = new THREE.Shape(), n = pts.length, cut = (a, b) => a.clone().lerp(b, Math.min(0.45, cr / a.distanceTo(b)));
  pts.forEach((p, i) => { const prev = pts[(i + n - 1) % n], next = pts[(i + 1) % n], a = cut(p, prev), b = cut(p, next);
    if (i === 0) s.moveTo(a.x, a.y); else s.lineTo(a.x, a.y); s.quadraticCurveTo(p.x, p.y, b.x, b.y); });
  s.closePath(); return s;
}
const V2 = (x, y) => new THREE.Vector2(x, y);
/** A log: a cylinder along y with rounded rims (the bench and firewood rolls). */
const logGeo = (r, len) => new THREE.LatheGeometry([[0.001, -len / 2], [r * 0.7, -len / 2], [r * 0.94, -len / 2 + r * 0.08], [r, -len / 2 + r * 0.35], [r, len / 2 - r * 0.35], [r * 0.94, len / 2 - r * 0.08], [r * 0.7, len / 2], [0.001, len / 2]].map(([a, b]) => V2(a, b)), 10);
/** A puffy pine tier: a cone that bulges and rolls under at its hem. Unit radius and height, base at y = 0. */
const PINE_TIER = new THREE.LatheGeometry([[0.001, -0.04], [0.62, -0.04], [0.94, 0.02], [0.97, 0.14], [0.7, 0.4], [0.28, 0.84], [0.001, 1]].map(([r, y]) => V2(r, y)), 9);   // bottom to top, or the faces turn inward

// ---------- the giant tree's shape (shared with ornaments.js: surface + uv) ----------
/** [radius, height, centre y] at scale 1: six drooping tiers from 1.3 m to 8.3 m (review 3 #2). */
export const TIERS = [[3.6, 2.3, 2.45], [3.0, 2.1, 3.5], [2.4, 1.9, 4.55], [1.8, 1.7, 5.6], [1.2, 1.5, 6.65], [0.7, 1.3, 7.65]];
export const TREE_Y = [1.3, 8.3];
const droop = f => Math.pow(f, 1.25);   // f = 1 at a tier's hem, 0 at its tip: a slightly concave skirt
/** Foliage radius at height y (scale 1), ignoring the scallops. */
export function treeRadius(y) {
  let r = 0;
  for (const [R_, h, cy] of tiersNow) { const top = cy + h / 2, bot = cy - h / 2; if (y >= bot && y <= top) r = Math.max(r, R_ * droop((top - y) / h)); }
  return r;
}
// ---------- growth (design/tree-growth option C, operator 2026-12-04): tiers are added and boughs sprout as the tree grows ----------
let tiersNow = TIERS;   // the shape treeRadius answers for: ornaments, the wave and the sparks all follow it
/** Tiers for a count n (a fraction = the newest tier, at the top, part grown). Bottom first, like TIERS.
 *  Young tiers are short and narrow and fill out as tiers grow above them. */
export function tiersFor(n, organic = true) {
  const m = Math.ceil(n - 1e-6), s = n - (m - 1), d = 7 / (n + (organic ? 1.2 : 1)), list = [];
  for (let k = m - 1; k >= 0; k--) {
    const age = k + s, top = 8.3 - Math.max(0, k - 1 + s) * d;
    const h = Math.max(0.05, (organic ? d * (1.25 + 0.95 * Math.min(1, age / 3)) : 2 * d) * (k ? 1 : s)), env = Math.max(0.02, (8.6 - (top - h)) / 7.3);
    list.push([organic ? 3.6 * env ** 0.95 * (0.72 + 0.28 * Math.min(1, age / 2)) : 3.6 * env, h, top - h / 2]);
  }
  return list;
}
const hash = k => { const v = Math.sin(k * 127.1 + 311.7) * 43758.5453; return v - Math.floor(v); };
/** Bough tufts: one InstancedMesh of soft felt paws on the tier hems. Each has a height (m) at which it sprouts. */
function makeTufts(tree, mat, snowMat) {
  const MAX = 420, pts = [[0.001, -0.3], [0.3, -0.24], [0.37, 0.02], [0.3, 0.36], [0.15, 0.62], [0.001, 0.72]].map(([r, z]) => new THREE.Vector2(r, z));
  const geo = new THREE.LatheGeometry(pts, 8).rotateX(Math.PI / 2).scale(1.1, 0.72, 1), P = geo.attributes.position;   // mochi: plumper paws
  for (let i = 0; i < P.count; i++) { const z = Math.max(0, P.getZ(i)); P.setY(i, P.getY(i) - 0.45 * z * z); }   // the tip droops
  geo.computeVertexNormals();
  const snowGeo = new THREE.SphereGeometry(0.26, 12, 7).scale(1, 0.55, 1.5).translate(0, 0.15, 0.1);
  const mesh = new THREE.InstancedMesh(geo, mat, MAX), snow = new THREE.InstancedMesh(snowGeo, snowMat, MAX);
  for (const m of [mesh, snow]) { m.count = 0; m.frustumCulled = false; m.castShadow = m.receiveShadow = true; tree.add(m); }
  const born = new Map(), m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler(0, 0, 0, "YXZ"), p = new THREE.Vector3(), sc = new THREE.Vector3(), col = new THREE.Color();
  let first = true, busy = false;
  /** Seat every tuft that has sprouted by `metres` on the current tiers. Returns true while one is still popping. */
  return (metres, T) => {
    let n = 0, ns = 0; busy = false;
    tiersNow.forEach(([R_, h, cy], j) => {
      const cap = Math.round(R_ * 3.6), start = Math.max(4.05, j + 1.5), step = 0.2;
      for (let i = 0; i < cap && n < MAX; i++) {
        const key = j * 64 + i, at = start + (i + hash(key)) * step; if (metres < at) continue;
        if (!born.has(key)) born.set(key, first ? -9 : T);
        const k = Math.min(1, (T - born.get(key)) / 0.7), popK = k >= 1 ? 1 : 1 + 2.70158 * (k - 1) ** 3 + 1.70158 * (k - 1) ** 2; if (k < 1) busy = true;
        const f = 0.9 + 0.1 * hash(key + 1), a = i * 2.399 + j * 1.1, wave = Math.sin(9 * a + j * 1.3), r = R_ * droop(f) * (1 + 0.07 * wave * f) - 0.05;
        const size = (0.45 + 0.25 * Math.min(1, (metres - at) / 1.5)) * (0.85 + 0.3 * hash(key + 9)) * Math.max(0.01, popK);
        p.set(Math.sin(a) * r, cy + h / 2 - f * h - 0.06 * h * (0.5 + 0.5 * wave) * f ** 4 + 0.08, Math.cos(a) * r);
        e.set(0.45 + 0.4 * hash(key + 3), a + (hash(key + 5) - 0.5) * 0.5, 0); q.setFromEuler(e);
        m4.compose(p, q, sc.set(size, size, size * 1.15)); mesh.setMatrixAt(n, m4);
        mesh.setColorAt(n, col.setScalar(0.9 + 0.2 * hash(key + 7))); n++;
        if (i % 3 === 0) snow.setMatrixAt(ns++, m4);
      }
    });
    mesh.count = n; snow.count = ns; mesh.instanceMatrix.needsUpdate = snow.instanceMatrix.needsUpdate = true; if (mesh.instanceColor) mesh.instanceColor.needsUpdate = true;
    first = false; return busy;
  };
}

/** A cone tier with a concave skirt and a scalloped, dripping hem. */
function tierGeo(r, h, amp, k, phase, drip) {
  const g = new THREE.ConeGeometry(r, h, 54, 6), P = g.attributes.position;
  for (let i = 0; i < P.count; i++) {
    const x = P.getX(i), y = P.getY(i), z = P.getZ(i), f = 0.5 - y / h, lin = Math.max(1e-4, f);   // f: 1 at the hem
    const a = Math.atan2(x, z), wave = Math.sin(k * a + phase), s = droop(lin) / lin * (1 + amp * wave * f);
    P.setXYZ(i, x * s, y - drip * h * (0.5 + 0.5 * wave) * f ** 4, z * s);
  }
  g.computeVertexNormals(); return g;
}

/** Build the village into `scene`. quality: { hq: felt sheen + bump, shadows } */
export function buildWorld(scene, quality) {
  const village = new THREE.Group(), statics = new THREE.Group();
  const flames = [], fireLights = [], twinkles = [], nightOnly = new THREE.Group(), winGroup = new THREE.Group();
  const add = (geo, color, pos, o = {}) => {
    const m = new THREE.Mesh(geo, o.mat || (o.glow ? glow(color) : felt(color, quality.hq)));
    m.position.set(...pos); if (o.rot) m.rotation.set(...o.rot); if (o.scale) m.scale.set(...o.scale);
    m.castShadow = o.cast !== false; m.receiveShadow = true;
    (o.parent || statics).add(m); return m;
  };
  const chimneys = [];
  const shadows = [];   // [x, z, r]: soft blobs painted into the ground map (review 3 #5)

  // ---------- ground: one painted map (snow, paths, lake, trampled rings, blob shadows) ----------
  const top = new THREE.RingGeometry(0.01, R, 120, 48), P = top.attributes.position;
  for (let i = 0; i < P.count; i++) P.setZ(i, groundY(P.getX(i), -P.getY(i)));
  top.computeVertexNormals();
  const groundMat = quality.hq ? new THREE.MeshPhysicalMaterial({ color: "#ffffff", roughness: 1, sheen: 0.6, sheenRoughness: 0.5, sheenColor: new THREE.Color("#ffffff") }) : new THREE.MeshLambertMaterial({ color: "#ffffff" });
  const ground = add(top, null, [0, 0, 0], { rot: [-Math.PI / 2, 0, 0], cast: false, parent: village, mat: groundMat });
  add(new THREE.CylinderGeometry(R, R * 0.8, 2.4, 96, 1, true), "#b4987c", [0, -1.2, 0], { cast: false });
  add(new THREE.TorusGeometry(R - 0.15, 0.45, 8, 120), "#f7f6f2", [0, 0, 0], { rot: [Math.PI / 2, 0, 0], scale: [1, 1, 0.7], cast: false });   // rounded snowbank on the rim

  // ---------- the giant tree: built 9.3 m tall at scale 1, scaled by sizeTree ----------
  const tree = new THREE.Group(); village.add(tree);
  const treeStatics = new THREE.Group(); tree.add(treeStatics);
  const tw = [new THREE.Group(), new THREE.Group()], fw = [new THREE.Group(), new THREE.Group()];
  tree.add(...tw); village.add(...fw);
  const treeMats = ["#4f8f6c", "#5c9c78", "#6aa884"].map(c => felt(c, quality.hq)), snowMat = felt("#f7f5f1", quality.hq);
  const dress = () => {   // everything that follows the tree's shape: trunk, tiers, snow caps, starter baubles, garland
  add(new THREE.CylinderGeometry(0.45, 0.6, 2, 16), "#7a5a40", [0, 1, 0], { parent: treeStatics });
  tiersNow.forEach(([r, h, y], i) => {
    add(tierGeo(r, h, 0.07, 9, i * 1.3, 0.06), null, [0, y, 0], { parent: treeStatics, mat: treeMats[i % 3] });
    const ch = h * 0.42, cr = r * droop(0.42) * 1.05;   // a snow cap over the upper part of each tier, its own dripping hem
    add(tierGeo(cr, ch, 0.12, 7, i * 2.1, 0.1), null, [0, y + h / 2 - ch / 2 + 0.01, 0], { parent: treeStatics, mat: snowMat });
  });
  // starter baubles: the tree is dressed before anyone hangs an ornament
  const BAUBLE = ["#d2493c", "#e9b949", "#f7f3ec", "#5b84c4"];
  for (let k = 0; k < 26; k++) {
    const v = 0.06 + (k % 7) / 7 * 0.82 + 0.03 * (k % 2), y = TREE_Y[0] + v * (TREE_Y[1] - TREE_Y[0]) - 0.25, a = k * 2.399, r = treeRadius(y) * 1.02 + 0.05;
    add(new THREE.SphereGeometry(0.2, 12, 8), BAUBLE[k % 4], [Math.sin(a) * r, y, Math.cos(a) * r], { parent: treeStatics });
  }
  // garland bulbs on a spiral: two baked sets blink in turn at night, both stay on by day
  for (let k = 0; k < 90; k++) {
    const f = k / 90, y = TREE_Y[0] + 0.2 + f * (TREE_Y[1] - TREE_Y[0] - 0.6), a = f * 6.283 * 5.5, r = treeRadius(y) + 0.04;
    add(new THREE.SphereGeometry(0.13, 8, 6), k % 5 === 0 ? "#ffd9a0" : "#fff1b8", [Math.sin(a) * r, y, Math.cos(a) * r], { parent: tw[k % 2], glow: true, cast: false });
  }
  };
  dress();
  const star = makeStar(); star.position.y = 8.95; tree.add(star);   // lit by main.js through star.userData.lit
  const halo = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex(), color: "#ffe9a8", transparent: true, blending: THREE.AdditiveBlending, depthWrite: false, opacity: 0.8 }));
  halo.scale.set(2.4, 2.4, 1); halo.position.y = 8.9; tree.add(halo);
  // presents under the tree (operator 12-04): they do not grow with the tree, there are more of them. 24 slots, each
  // shown once the tree passes its height; instanced (box, two bands, a bow) so 24 gifts cost four draw calls.
  const GIFT_C = [["#c2463b", "#f4c64e"], ["#5b84c4", "#fbf8f3"], ["#f4c64e", "#c2463b"], ["#3d7656", "#f6d9d4"], ["#f6d9d4", "#c2463b"], ["#fbf8f3", "#3d7656"]];
  const GN = 24, giftMat = felt("#ffffff", quality.hq), gifts = new THREE.Group(); village.add(gifts);
  const gParts = [rbox(1, 1, 1, 0.16), rbox(1.03, 1.03, 0.2, 0.06), rbox(0.2, 1.03, 1.03, 0.06), new THREE.TorusGeometry(0.16, 0.07, 8, 16)].map(geo => {
    const m = new THREE.InstancedMesh(geo, giftMat, GN * (geo.type === "TorusGeometry" ? 2 : 1)); m.count = 0; m.castShadow = m.receiveShadow = true; m.frustumCulled = false; gifts.add(m); return m; });
  // slot i: 0-11 on the snow round the hem (every other one a step further out), 12-23 stacked on slot i-12, smaller
  const slot = i => { const b = i % 12, a = 0.6 + b * 2.399, s = (0.44 + (b % 3) * 0.12) * (i < 12 ? 1 : 0.72); return { a, s, out: i < 12 ? (b % 2) * 0.55 : (i % 2) * 0.1, below: i < 12 ? 0 : 0.44 + (b % 3) * 0.12, spin: a + i * 0.7 }; };
  const giftAt = metres => Math.min(GN, Math.max(3, Math.round(3 + (metres - 4) * 2.4)));   // 4 m: 3, 6.5 m: 9, 9.4 m: 16
  const G4 = new THREE.Matrix4(), gq = new THREE.Quaternion(), gp = new THREE.Vector3(), gs = new THREE.Vector3(), gc = new THREE.Color(), gy = new THREE.Vector3(0, 1, 0);
  let giftKey = "";
  /** Seat the gifts for a tree `metres` tall whose hem radius is `hem`. Cheap to call every frame (does nothing unless they moved). */
  const setGifts = (metres, hem) => {
    const n = giftAt(metres), key = n + "|" + hem.toFixed(2); if (key === giftKey) return; giftKey = key;
    for (let i = 0; i < n; i++) {
      const { a, s, out, below, spin } = slot(i), r = hem + 0.7 + s / 2 + out, x = Math.sin(a) * r, z = Math.cos(a) * r, y = below + s / 2;
      gq.setFromAxisAngle(gy, spin); const [c, rb] = GIFT_C[i % 6];
      for (const [j, m] of gParts.slice(0, 3).entries()) { G4.compose(gp.set(x, y, z), gq, gs.set(s, s, s)); m.setMatrixAt(i, G4); m.setColorAt(i, gc.set(j ? rb : c)); }
      for (const sd of [-1, 1]) {   // the bow: two loops on the lid, leaning out
        const lq = gq.clone().multiply(new THREE.Quaternion().setFromEuler(new THREE.Euler(Math.PI / 2 - 0.5 * sd, 0, 0)));
        G4.compose(gp.set(x, y + s / 2 + s * 0.12, z).add(new THREE.Vector3(0, 0, sd * s * 0.14).applyQuaternion(gq)), lq, gs.set(s, s, s)); gParts[3].setMatrixAt(i * 2 + (sd > 0), G4); gParts[3].setColorAt(i * 2 + (sd > 0), gc.set(rb));
      }
    }
    gParts.forEach((m, j) => { m.count = j === 3 ? n * 2 : n; m.instanceMatrix.needsUpdate = true; if (m.instanceColor) m.instanceColor.needsUpdate = true; });
  };
  shadows.push([0, 0, 4.4]);

  // ---------- campfires: stone ring, crossed logs, teardrop flames, two log benches ----------
  const FLAME = new THREE.MeshBasicMaterial({ color: "#ff8a3d", transparent: true, opacity: 0.8, depthWrite: false }); FLAME.onBeforeCompile = nearFade;
  const tear = (r, h) => new THREE.LatheGeometry([[0, 0], [r * 0.8, h * 0.1], [r, h * 0.28], [r * 0.75, h * 0.55], [r * 0.32, h * 0.82], [0, h]].map(([x, y]) => new THREE.Vector2(x, y)), 14);
  for (const [x, z] of FIRES) {
    for (let k = 0; k < 9; k++) { const a = k / 9 * 6.283; add(new THREE.SphereGeometry(0.19, 10, 6), k % 2 ? "#a7a19a" : "#8f8983", [x + Math.sin(a) * 0.56, 0.11, z + Math.cos(a) * 0.56], { scale: [1, 0.72, 1], rot: [0, k, 0] }); }   // mochi stones
    for (const a of [0.4, 1.97]) add(logGeo(0.09, 0.8), "#6e4f38", [x, 0.13, z], { rot: [0, a, Math.PI / 2] });
    // a see-through orange flame around a bright core (the core was hidden inside an opaque cone, review 4 #3)
    flames.push(add(tear(0.26, 0.95), null, [x, 0.12, z], { cast: false, parent: village, mat: FLAME }));
    flames.push(add(tear(0.17, 0.6), "#ffe08a", [x, 0.12, z], { glow: true, cast: false, parent: village }));
    if (quality.hq) { const l = new THREE.PointLight(0xff9a4a, 3, 6, 1.8); l.position.set(x, 0.8, z); village.add(l); fireLights.push(l); }
    const glowDisc = new THREE.Mesh(new THREE.CircleGeometry(3.2, 28), glowMat()); glowDisc.rotation.x = -Math.PI / 2; glowDisc.position.set(x, 0.04, z); village.add(glowDisc); fireLights.push(glowDisc);
    for (const a of [0.7, 2.6]) {
      const bx = x + Math.sin(a) * 1.4, bz = z + Math.cos(a) * 1.4;
      add(logGeo(0.2, 1.2), "#8a6648", [bx, 0.22, bz], { rot: [0, a + Math.PI / 2, Math.PI / 2] });
    }
  }
  const group = (x, z, rot, s = 1) => { const g = new THREE.Group(); g.position.set(x, groundY(x, z), z); g.rotation.y = rot; g.scale.setScalar(s); statics.add(g); g.updateMatrixWorld(); return g; };
  const winMat = new THREE.MeshBasicMaterial({ color: "#ffd77a" }); winMat.onBeforeCompile = nearFade;
  const ROOF = new THREE.ExtrudeGeometry(roundPoly([V2(-0.98, 0), V2(0.98, 0), V2(0.98, 0.35), V2(0, 0.92), V2(-0.98, 0.35)], 0.14), { depth: 1.5, bevelEnabled: true, bevelThickness: 0.1, bevelSize: 0.08, bevelSegments: 4, curveSegments: 6 }).translate(0, 0, -0.75).rotateY(Math.PI / 2);
  const DOOR = new THREE.ExtrudeGeometry(roundPoly([V2(-0.2, 0), V2(0.2, 0), V2(0.2, 0.55), V2(0, 0.75), V2(-0.2, 0.55)], 0.12), { depth: 0.03, bevelEnabled: true, bevelThickness: 0.02, bevelSize: 0.02, bevelSegments: 2 });
  const WIN = new THREE.ShapeGeometry(roundPoly([V2(-0.18, -0.21), V2(0.18, -0.21), V2(0.18, 0.21), V2(-0.18, 0.21)], 0.1), 6);
  const house = (x, z, rot, i) => {
    const g = group(x, z, rot, 1.25), C = [["#f3e6d2", "#d9685c"], ["#f6d9d4", "#8a6a52"], ["#dbe9e0", "#d9685c"], ["#f3e6d2", "#8fa9cf"]][i % 4];
    add(rbox(1.6, 1.3, 1.4, 0.14), C[0], [0, 0.65, 0], { parent: g });
    add(ROOF, C[1], [0, 1.27, 0], { parent: g });   // a soft gable at 30 degrees under the snow pillows, puffy edges
    for (const sd of [-1, 1]) add(rbox(1.84, 0.2, 1.02, 0.09), "#fbfaf6", [0, 2.02, sd * 0.42], { parent: g, rot: [sd * 0.524, 0, 0] });   // snow pillows, the eave peeking out
    add(rbox(0.3, 0.6, 0.3, 0.09), "#b7a596", [0.45, 2.15, -0.25], { parent: g });
    add(rbox(0.38, 0.13, 0.38, 0.06), "#fbfaf6", [0.45, 2.48, -0.25], { parent: g });
    chimneys.push(g.localToWorld(new THREE.Vector3(0.45, 2.6, -0.25)));
    add(DOOR, "#8a6648", [-0.35, 0, 0.7], { parent: g, cast: false });
    add(new THREE.TorusGeometry(0.12, 0.06, 8, 16), "#3d7656", [-0.35, 0.86, 0.75], { parent: g });
    add(new THREE.SphereGeometry(0.05, 8, 6), "#c2463b", [-0.35, 0.74, 0.79], { parent: g });
    // windows on all four walls (one material, baked into one mesh), eave bulbs into the twinkle sets
    for (const [wx, wz, ry] of [[0.35, 0.711, 0], [0.81, 0, Math.PI / 2], [-0.81, 0, -Math.PI / 2], [0, -0.711, Math.PI]]) {
      const w = new THREE.Mesh(WIN, winMat); w.position.set(wx, 0.72, wz); w.rotation.y = ry; g.add(w); winGroup.attach(w);
    }
    for (let k = 0; k < 7; k++) { const b = add(new THREE.SphereGeometry(0.06, 8, 6), ["#fff1b8", "#ffb4a0", "#bfe3ff"][k % 3], [-0.8 + k * 0.27, 1.22, 0.78], { parent: g, glow: true, cast: false }); fw[k % 2].attach(b); }
    shadows.push([x, z, 1.5]);
  };
  const booth = (x, z, rot, i) => {
    const g = group(x, z, rot);
    for (const bx of [-0.6, 0.6]) add(stick(0.08, 1.45), "#7a5a40", [bx, 0.72, 0.3], { parent: g });
    add(rbox(1.4, 0.6, 0.6, 0.12), ["#f3e6d2", "#dbe9e0", "#f6d9d4"][i % 3], [0, 0.3, 0], { parent: g });
    for (let k = 0; k < 5; k++) add(rbox(0.3, 0.15, 1.0, 0.07), k % 2 ? "#fbf8f3" : ["#c2463b", "#3d7656", "#5b84c4"][i % 3], [-0.56 + k * 0.28, 1.45, 0.1], { parent: g, rot: [0.25, 0, 0] });
    for (let k = 0; k < 4; k++) add(new THREE.SphereGeometry(0.11, 12, 8), ["#d2493c", "#e9b949", "#86b29a", "#f6d9d4"][(k + i) % 4], [-0.45 + k * 0.3, 0.68, 0.05], { parent: g });   // goods on the counter
    shadows.push([x, z, 1]);
  };
  const pine = (x, z, s = 1, c = "#6fa58a", lit = false) => {
    const y = groundY(x, z);
    add(new THREE.CylinderGeometry(0.1 * s, 0.12 * s, 0.45 * s, 7), "#7a5a40", [x, y + 0.2 * s, z]);   // hidden under the tiers: keep it cheap
    add(PINE_TIER, c, [x, y + 0.3 * s, z], { scale: [0.6 * s, 0.7 * s, 0.6 * s] });   // stacked cushions, snow like thick icing
    add(PINE_TIER, c, [x, y + 0.78 * s, z], { scale: [0.46 * s, 0.62 * s, 0.46 * s] });
    add(PINE_TIER, c, [x, y + 1.18 * s, z], { scale: [0.3 * s, 0.42 * s, 0.3 * s] });
    add(PINE_TIER, "#fbfaf6", [x, y + 1.3 * s, z], { scale: [0.27 * s, 0.32 * s, 0.27 * s] });
    if (lit) for (let k = 0; k < 4; k++) add(new THREE.SphereGeometry(0.07, 8, 6), ["#fff1b8", "#ffb4a0", "#bfe3ff"][k % 3],
      [x + Math.sin(k * 1.7) * 0.36 * s, y + (0.5 + k * 0.24) * s, z + Math.cos(k * 1.7) * 0.36 * s], { glow: true, cast: false, parent: fw[k % 2] });
    shadows.push([x, z, 0.65 * s]);
  };
  const snowman = (x, z, rot) => {
    const g = group(x, z, rot);
    add(new THREE.SphereGeometry(0.42, 14, 10), "#fbfaf6", [0, 0.38, 0], { parent: g });
    add(new THREE.SphereGeometry(0.3, 14, 10), "#fbfaf6", [0, 0.92, 0], { parent: g });
    add(new THREE.ConeGeometry(0.06, 0.2, 12), "#f08a3c", [0, 0.92, 0.36], { parent: g, rot: [Math.PI / 2, 0, 0] });
    for (const sx of [-0.1, 0.1]) add(new THREE.SphereGeometry(0.03, 6, 4), "#3b3331", [sx, 1.0, 0.27], { parent: g });
    add(new THREE.TorusGeometry(0.27, 0.085, 10, 20), "#5b84c4", [0, 0.72, 0], { parent: g, rot: [Math.PI / 2, 0, 0] });
    shadows.push([x, z, 0.6]);
  };
  const lamp = (x, z) => {
    add(stick(0.1, 2.15), "#5a4c46", [x, 1.07, z]);
    add(new THREE.SphereGeometry(0.29, 16, 12), "#fff1b8", [x, 2.34, z], { glow: true, cast: false });   // a cream ball like the star
    add(new THREE.SphereGeometry(0.33, 16, 8, 0, 6.283, 0, Math.PI / 2), "#5a4c46", [x, 2.5, z], { scale: [1, 0.5, 1] });
    add(new THREE.SphereGeometry(0.07, 8, 6), "#5a4c46", [x, 2.68, z]);
    add(new THREE.CircleGeometry(2.2, 24), null, [x, 0.05, z], { rot: [-Math.PI / 2, 0, 0], cast: false, parent: nightOnly, mat: POOL });
  };
  const POOL = glowMat("#ffd9a0", 0.7);
  const signs = [];
  const sign = (x, z, text) => {   // a wooden board with inked text (review 3 #10)
    const c = document.createElement("canvas"); c.width = 320; c.height = 120; const g = c.getContext("2d");
    g.fillStyle = "#e9d9bf"; g.fillRect(0, 0, 320, 120); g.strokeStyle = "#b89a74"; g.lineWidth = 6; g.strokeRect(5, 5, 310, 110);
    g.strokeStyle = "#dccaa9"; g.lineWidth = 1.5; for (let k = 0; k < 6; k++) { g.beginPath(); g.moveTo(12, 20 + k * 17); g.bezierCurveTo(100, 14 + k * 17, 220, 26 + k * 17, 308, 18 + k * 17); g.stroke(); }
    g.fillStyle = "#4a3b30"; let fs = 42; g.font = `600 ${fs}px sans-serif`; while (g.measureText(text).width > 290 && fs > 18) g.font = `600 ${--fs}px sans-serif`;
    g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(text, 160, 62);
    const tx = new THREE.CanvasTexture(c); tx.colorSpace = THREE.SRGBColorSpace;
    const sm = new THREE.MeshBasicMaterial({ map: tx }); sm.onBeforeCompile = nearFade;
    const m = new THREE.Mesh(new THREE.PlaneGeometry(1.5, 0.56), sm), a = Math.atan2(x, z), fx = -Math.sin(a), fz = -Math.cos(a);
    m.position.set(x + fx * 0.09, 1.2, z + fz * 0.09); m.lookAt(0, 1.2, 0); village.add(m); signs.push(m);
    add(rbox(1.72, 0.76, 0.16, 0.08), "#e9d9bf", [x, 1.2, z], { rot: [0, Math.atan2(fx, fz), 0] });   // a puffy plank behind the inked face
    for (const d of [-0.62, 0.62]) add(stick(0.075, 1.35), "#8a6648", [x + Math.cos(a) * d, 0.66, z - Math.sin(a) * d]);
    return m;
  };
  // homes: houses on both sides of the spoke, a street left free in the middle, each turned toward it
  for (let k = 0; k < 8; k++) {
    const side = k % 2 ? 1 : -1, row = Math.floor(k / 2), r = 14.2 + row * 2.3, a = side * (12 + (row % 2) * 5) * Math.PI / 180;
    house(Math.sin(a) * r, Math.cos(a) * r, a + Math.PI - side * 0.5, k);
  }
  snowman(...AT(-9, 11.5), 3.0); snowman(...AT(95, 9.6), 3.6); snowman(...AT(205, 10.2), 0.4);
  for (let k = 0; k < 6; k++) {
    const a = 60 * Math.PI / 180, r = 11 + k * 1.9, side = k % 2 ? 1 : -1;
    booth(Math.sin(a) * r + Math.cos(a) * side * 1.6, Math.cos(a) * r - Math.sin(a) * side * 1.6, a + (side > 0 ? -Math.PI / 2 : Math.PI / 2), k);
  }
  // bunting across the market lane
  for (let row = 0; row < 3; row++) {
    const a = 60 * Math.PI / 180, r = 12 + row * 3.8;
    for (let k = 0; k < 9; k++) {
      const u = k / 8 - 0.5, px = Math.sin(a) * r + Math.cos(a) * u * 3.2, pz = Math.cos(a) * r - Math.sin(a) * u * 3.2;
      add(new THREE.ConeGeometry(0.1, 0.2, 3), ["#d2493c", "#f4c64e", "#86b29a", "#5b84c4"][k % 4], [px, 1.95 - 0.25 * (1 - 4 * u * u), pz], { rot: [Math.PI, a, 0], cast: false });
    }
  }
  const marketSign = sign(...AT(60, 9.8), t("soon"));
  // 털뭉치 들판: the capsule machine (the booth) + soft mounds
  const [bx, bz] = DISTRICTS[2].p;
  const machine = new THREE.Group(); machine.position.set(bx, 0, bz); village.add(machine);
  add(rbox(1.2, 1.1, 1.0, 0.2), "#c2463b", [0, 0.55, 0], { parent: machine });
  add(new THREE.SphereGeometry(0.62, 20, 14), "#dfeef6", [0, 1.55, 0], { parent: machine });
  add(new THREE.SphereGeometry(0.22, 16, 10), "#f4c64e", [0, 0.62, 0.5], { parent: machine, scale: [1, 1, 0.45] });
  for (let k = 0; k < 6; k++) add(new THREE.SphereGeometry(0.14, 8, 6), ["#f4c64e", "#f6d9d4", "#bfe3ff"][k % 3], [Math.sin(k) * 0.3, 1.3 + (k % 3) * 0.12, Math.cos(k) * 0.3], { parent: machine, glow: true, cast: false });
  shadows.push([bx, bz, 1.1]);
  for (let k = 0; k < 10; k++) { const [px, pz] = AT(120 + (k - 5) * 7, 13 + (k % 3) * 3); add(new THREE.SphereGeometry(0.35, 10, 6), "#eeeae0", [px, 0.02, pz], { scale: [1, 0.4, 1] }); }
  // hill: three benches spaced round the top, each with legs and a back
  for (const a of [-0.9, 0, 0.9]) {
    const x = HILL.x + Math.sin(a) * 3, z = HILL.z + Math.cos(a) * 3, y = groundY(x, z);
    add(rbox(1.25, 0.17, 0.46, 0.08), "#8a6648", [x, y + 0.44, z], { rot: [0, a, 0] });   // cushion-plank bench, short fat legs
    add(rbox(1.25, 0.4, 0.15, 0.07), "#8a6648", [x - Math.sin(a) * 0.21, y + 0.7, z - Math.cos(a) * 0.21], { rot: [0, a, 0] });
    for (const d of [-0.46, 0.46]) add(rbox(0.17, 0.4, 0.32, 0.07), "#6e4f38", [x + Math.cos(a) * d, y + 0.2, z - Math.sin(a) * d], { rot: [0, a, 0] });
  }
  for (let k = 0; k < 22; k++) { const [x, z] = AT(240 + (k % 7 - 3) * 8, 11.5 + Math.floor(k / 7) * 2.6 + (k % 2) * 0.6); pine(x, z, 0.8 + (k % 4) * 0.25, ["#5c957c", "#6fa58a", "#86b29a", "#4f7f6a"][k % 4], true); }
  const forestSign = sign(...AT(240, 9.6), t("opens"));
  for (let k = 0; k < 40; k++) {
    const a = k / 40 * 360 + 4; if (Math.abs(((a - 240 + 540) % 360) - 180) < 16) continue;
    const [x, z] = AT(a, R - 1.7 - (k % 2) * 0.8); pine(x, z, 1 + (k % 3) * 0.3, ["#5c957c", "#6fa58a", "#86b29a"][k % 3]);
  }
  for (let k = 0; k < 6; k++) lamp(...AT(12 + k * 60, 9.9));   // not on the start -> fire -> tree line (review 4 #4)
  { const [x, z] = AT(-32, 10.8);   // firewood: fat rolls with pale cut ends, like swiss rolls
    for (let k = 0; k < 6; k++) { const px = x + (k % 3) * 0.25 - 0.25 + (k > 2 ? 0.12 : 0), py = 0.13 + Math.floor(k / 3) * 0.22;
      add(logGeo(0.13, 0.8), "#8a6648", [px, py, z], { rot: [Math.PI / 2, 0, 0] });
      for (const e of [-1, 1]) add(new THREE.CircleGeometry(0.11, 14), "#f3dcb4", [px, py, z + e * 0.41], { rot: [0, e < 0 ? Math.PI : 0, 0], cast: false }); } }
  { const [x, z] = AT(16, 11.6); add(stick(0.075, 0.95), "#5a4c46", [x, 0.45, z]); add(rbox(0.38, 0.32, 0.5, 0.11), "#c2463b", [x, 1.02, z]); add(rbox(0.42, 0.11, 0.54, 0.05), "#fbfaf6", [x, 1.21, z]); }
  { const [x, z] = DISTRICTS[5].p;   // the lake: a soft glossy ice slab inside a puffy snow rim (the ground map keeps the skate arcs)
    const ice = new THREE.MeshPhongMaterial({ color: "#cfe6f4", specular: "#ffffff", shininess: 60, transparent: true, opacity: 0.6 }); ice.onBeforeCompile = nearFade;
    const slab = new THREE.Mesh(new THREE.CircleGeometry(1, 48).rotateX(-Math.PI / 2).scale(4.5, 1, 4.1), ice); slab.position.set(x, 0.035, z); slab.rotation.y = -0.4; slab.receiveShadow = true; village.add(slab);
    add(new THREE.TorusGeometry(1, 0.09, 8, 64), "#fbfaf6", [x, 0.03, z], { rot: [Math.PI / 2, 0, 0.4], scale: [4.75, 4.35, 2.4], cast: false }); }

  groundMat.map = paintGround(shadows); groundMat.needsUpdate = true;
  village.add(statics, nightOnly, winGroup);
  bake(statics); bake(treeStatics); bake(nightOnly); bake(winGroup); [...tw, ...fw].forEach(bake); twinkles.push(...tw, ...fw);
  // far scenery: a sea of cloud below the island and soft hills on the horizon (review 3 #6)
  const seaMat = new THREE.MeshBasicMaterial({ color: "#dfe9f6" }), hillMat = new THREE.MeshBasicMaterial({ color: "#dde5f1", fog: false });
  const sea = new THREE.Mesh(new THREE.CircleGeometry(220, 48), seaMat); sea.rotation.x = -Math.PI / 2; sea.position.y = -2.2; village.add(sea);
  const hillGeos = [];
  for (let k = 0; k < 11; k++) { const a = k / 11 * 6.283 + 0.4, d = 140 + (k % 3) * 16; hillGeos.push(new THREE.SphereGeometry(1, 16, 8, 0, 6.283, 0, Math.PI / 2).scale(34 + (k % 2) * 18, 4 + (k % 3) * 2.5, 20).translate(Math.sin(a) * d, -2.2, Math.cos(a) * d)); }
  village.add(new THREE.Mesh(mergeGeometries(hillGeos), hillMat));
  scene.add(village);
  // grow(metres, T): reshapes the tree for its height; true = the shape moved (ornaments re-seat).
  // ponytail: a rebuild costs ~80 ms, so the tier count moves in 0.1 steps (one step = hours of everyone's time); instance the tiers if steps must get finer.
  const G = { built: -1, m: -1, busy: false, tuft: null };
  const grow = (metres, T, nForce) => {
    const n = nForce || Math.round(Math.max(4, metres) * 10) / 10, moved = n !== G.built;
    if (moved) {
      G.built = n; tiersNow = tiersFor(n);
      for (const g of [treeStatics, ...tw]) { g.traverse(o => o.geometry?.dispose()); g.clear(); }
      dress(); bake(treeStatics); tw.forEach(bake);
    }
    G.tuft ||= makeTufts(tree, treeMats[1], snowMat);
    if (moved || G.busy || Math.abs(metres - G.m) > 0.004) { G.m = metres; G.busy = G.tuft(metres, T); }
    return moved;
  };
  return { grow, village, ground, tree, star, halo, gifts, setGifts, chimneys, flames, fireLights, windows: winGroup.children, twinkles, nightOnly, machine, treeMats, sky: { sea: seaMat, hills: hillMat }, signs: { market: marketSign, forest: forestSign } };
}

/** The ground map, top-down: canvas x = world x, canvas y = world z (RingGeometry's planar UVs with flipY). */
function paintGround(shadows) {
  const N = 1024, c = document.createElement("canvas"); c.width = c.height = N; const g = c.getContext("2d");
  const px = v => (v / R + 1) / 2 * N, m = N / (2 * R);
  g.fillStyle = "#f4f3ef"; g.fillRect(0, 0, N, N);
  const blob = (x, z, r, rgb, a) => {
    const gr = g.createRadialGradient(px(x), px(z), 0, px(x), px(z), r * m); gr.addColorStop(0, `rgba(${rgb},${a})`); gr.addColorStop(1, `rgba(${rgb},0)`);
    g.fillStyle = gr; g.beginPath(); g.arc(px(x), px(z), r * m, 0, 6.283); g.fill();
  };
  for (let k = 0; k < 70; k++) { const a = Math.random() * 6.283, r = Math.random() * R; blob(Math.sin(a) * r, Math.cos(a) * r, 1.5 + Math.random() * 3, "214,224,240", 0.35); }   // cool drifts
  const path = (pts, w) => { for (let i = 0; i < pts.length; i++) blob(pts[i][0], pts[i][1], w * (0.9 + 0.2 * Math.sin(i * 1.7)), "226,214,198", 0.26); };   // light trodden snow, not stains (review 4 #9)
  const ring = []; for (let k = 0; k < 240; k++) { const a = k / 240 * 6.283, r = 8.8 + 0.25 * Math.sin(a * 5); ring.push([Math.sin(a) * r, Math.cos(a) * r]); } path(ring, 0.8);
  for (const d of DISTRICTS) { const a = d.deg * Math.PI / 180, sp = []; for (let k = 0; k < 40; k++) { const r = 9.4 + k * 0.13, w = 0.3 * Math.sin(k * 0.4); sp.push([Math.sin(a) * r + Math.cos(a) * w, Math.cos(a) * r - Math.sin(a) * w]); } path(sp, 0.65); }
  for (const [x, z] of FIRES) blob(x, z, 2.6, "226,214,198", 0.45);
  for (const [x, z, r] of shadows) blob(x, z, r, "98,112,146", 0.28);
  { const [x, z] = DISTRICTS[5].p;   // the lake: white shore, pale ice, skate arcs
    g.fillStyle = "#ffffff"; g.beginPath(); g.ellipse(px(x), px(z), 5.1 * m, 4.7 * m, 0.4, 0, 6.283); g.fill();
    g.fillStyle = "#d3e8f4"; g.beginPath(); g.ellipse(px(x), px(z), 4.5 * m, 4.1 * m, 0.4, 0, 6.283); g.fill();
    g.strokeStyle = "rgba(255,255,255,0.7)"; g.lineWidth = 1.5;
    for (let k = 0; k < 9; k++) { g.beginPath(); g.ellipse(px(x + Math.sin(k) * 1.2), px(z + Math.cos(k * 1.3)), (1 + k * 0.25) * m, (0.6 + k * 0.15) * m, k, 0, 2.5 + k * 0.3); g.stroke(); } }
  for (let i = 0; i < 9000; i++) {   // felt fibres over everything
    const x = Math.random() * N, y = Math.random() * N, a = Math.random() * Math.PI, l = 2 + Math.random() * 5;
    g.strokeStyle = Math.random() < 0.5 ? "rgba(255,255,255,0.22)" : "rgba(190,186,180,0.22)"; g.lineWidth = 0.7;
    g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l); g.stroke();
  }
  const tx = new THREE.CanvasTexture(c); tx.colorSpace = THREE.SRGBColorSpace; tx.anisotropy = 4; return tx;
}

/** Merge every plain mesh under `group` into one mesh per material (world transforms applied). */
function bake(group) {
  group.updateMatrixWorld(true);
  const inv = new THREE.Matrix4().copy(group.matrixWorld).invert();
  const byMat = new Map(), drop = [];
  group.traverse(o => {
    if (!o.isMesh) return;
    const g = o.geometry.index ? o.geometry.toNonIndexed() : o.geometry.clone(); g.clearGroups();   // rounded boxes and extrusions carry material groups: each would be its own draw call
    for (const k of Object.keys(g.attributes)) if (!["position", "normal", "uv"].includes(k)) g.deleteAttribute(k);
    if (!g.attributes.uv) g.setAttribute("uv", new THREE.BufferAttribute(new Float32Array(g.attributes.position.count * 2), 2));
    g.applyMatrix4(new THREE.Matrix4().multiplyMatrices(inv, o.matrixWorld));
    const key = o.material.uuid + (o.castShadow ? "s" : "");
    if (!byMat.has(key)) byMat.set(key, { mat: o.material, cast: o.castShadow, geos: [] });
    byMat.get(key).geos.push(g); drop.push(o);
  });
  for (const o of drop) o.parent.remove(o);
  while (group.children.length) group.remove(group.children[0]);
  for (const { mat, cast, geos } of byMat.values()) {
    const m = new THREE.Mesh(mergeGeometries(geos), mat); m.castShadow = cast; m.receiveShadow = true; group.add(m);
  }
}

/** The tree's height in metres from the village's total 멍 hours: 4 m at 0 h, ~20 m at 100,000 h (D31). */
export const treeMetres = hours => 4 + 3.2 * Math.log10(1 + Math.max(0, hours));
export const TREE_BUILT_M = 9.3;
/** Scale the tree to `metres`: height follows the total, width fills out (capped 1.15x). Returns the walk radius. */
export function sizeTree(tree, metres) {
  const h = metres / TREE_BUILT_M, w = Math.min(1.15, 0.3 + 0.7 * h);   // a slim young tree that fills out (review 3 #2)
  tree.scale.set(w, h, w);
  return 3.9 * w + 0.5;
}
