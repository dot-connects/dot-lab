// The felt village (look A, mockup r3): a round island R = 23 m, the giant tree in the middle, six districts.
// Static pieces are merged per material at the end so a phone draws ~30 meshes for the whole village.
import * as THREE from "three";
import { mergeGeometries } from "https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/utils/BufferGeometryUtils.js";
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
export const START = [0, 11];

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
function felt(c, hq) {
  const k = c + hq;
  if (!mats.has(k)) mats.set(k, hq
    ? new THREE.MeshPhysicalMaterial({ color: c, map: fibre, bumpMap: fibre, bumpScale: 2.2, roughness: 1, sheen: 1, sheenRoughness: 0.45, sheenColor: new THREE.Color(c).lerp(new THREE.Color(0xffffff), 0.6) })
    : new THREE.MeshLambertMaterial({ color: c, map: fibre }));
  return mats.get(k);
}
let GLOW_TEX = null;
/** Warm additive disc under a fire: cheap stand-in for a point light on phones. */
function glowMat() {
  GLOW_TEX ||= canvasTex((g, n) => { const r = g.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2); r.addColorStop(0, "rgba(255,160,80,.75)"); r.addColorStop(1, "rgba(255,160,80,0)"); g.fillStyle = r; g.fillRect(0, 0, n, n); }, 64);
  return new THREE.MeshBasicMaterial({ map: GLOW_TEX, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false });
}
const glowMats = new Map();
const glow = c => { if (!glowMats.has(c)) glowMats.set(c, new THREE.MeshBasicMaterial({ color: c })); return glowMats.get(c); };

/** Build the village into `scene`. quality: { hq: felt sheen + bump, shadows } */
export function buildWorld(scene, quality) {
  const village = new THREE.Group(), statics = new THREE.Group();
  const flames = [], fireLights = [], windows = [], twinkles = [];
  const add = (geo, color, pos, o = {}) => {
    const m = new THREE.Mesh(geo, o.glow ? glow(color) : felt(color, quality.hq));
    m.position.set(...pos); if (o.rot) m.rotation.set(...o.rot); if (o.scale) m.scale.set(...o.scale);
    m.castShadow = o.cast !== false; m.receiveShadow = true;
    (o.parent || statics).add(m); return m;
  };
  // island top: a ring mesh with interior vertices, raised into the hill
  const top = new THREE.RingGeometry(0.01, R, 120, 48), P = top.attributes.position;
  for (let i = 0; i < P.count; i++) P.setZ(i, groundY(P.getX(i), -P.getY(i)));
  top.computeVertexNormals();
  const ground = add(top, "#f5f2ec", [0, 0, 0], { rot: [-Math.PI / 2, 0, 0], cast: false, parent: village });
  add(new THREE.CylinderGeometry(R, R * 0.8, 2.4, 96, 1, true), "#a58b70", [0, -1.2, 0], { cast: false });
  add(new THREE.RingGeometry(8.2, 9.4, 96), "#e5d8c4", [0, 0.02, 0], { rot: [-Math.PI / 2, 0, 0], cast: false });
  for (const d of DISTRICTS) { const a = d.deg * Math.PI / 180; add(new THREE.PlaneGeometry(1.1, 6), "#e5d8c4", [Math.sin(a) * 12, 0.021, Math.cos(a) * 12], { rot: [-Math.PI / 2, 0, a], cast: false }); }

  // the giant tree: built 9.3 m tall at scale 1, scaled by setTreeHeight
  const tree = new THREE.Group(); village.add(tree);
  const treeStatics = new THREE.Group(); tree.add(treeStatics);
  // twinkling lights: two baked sets per place that blink in turn (2 draw calls, not 160)
  const tw = [new THREE.Group(), new THREE.Group()], fw = [new THREE.Group(), new THREE.Group()];
  tree.add(...tw); village.add(...fw);
  const TIERS = [[4.2, 3.2, 2.6], [3.4, 2.9, 4.4], [2.6, 2.6, 6.0], [1.7, 2.2, 7.4]];
  add(new THREE.CylinderGeometry(0.5, 0.65, 2, 16), "#7a5a40", [0, 1, 0], { parent: treeStatics });
  TIERS.forEach(([r, h, y], i) => {
    add(new THREE.ConeGeometry(r, h, 32), i % 2 ? "#43805c" : "#3d7656", [0, y, 0], { parent: treeStatics });
    const n = Math.round(r * 6);
    for (let k = 0; k < n; k++) {
      const a = k / n * Math.PI * 2 + i;
      add(new THREE.SphereGeometry(0.08, 6, 4), "#fff2b8", [Math.sin(a + 0.4) * r * 0.6, y, Math.cos(a + 0.4) * r * 0.6], { parent: tw[k % 2], glow: true, cast: false });
    }
  });
  const star = new THREE.Shape();
  for (let k = 0; k < 10; k++) { const a = k / 10 * Math.PI * 2, r = k % 2 ? 0.3 : 0.7; star[k ? "lineTo" : "moveTo"](Math.sin(a) * r, Math.cos(a) * r); }
  add(new THREE.ExtrudeGeometry(star, { depth: 0.2, bevelEnabled: false }).translate(0, 0, -0.1), "#f4c64e", [0, 8.9, 0], { parent: tree, glow: true });

  // campfires with log benches
  for (const [x, z] of FIRES) {
    for (let k = 0; k < 8; k++) { const a = k / 8 * 6.283; add(new THREE.DodecahedronGeometry(0.16, 0), "#9b958d", [x + Math.sin(a) * 0.5, 0.08, z + Math.cos(a) * 0.5]); }
    for (const [c, s] of [["#ff8a3d", 1], ["#ffc85a", 0.6]]) flames.push(add(new THREE.ConeGeometry(0.22 * s + 0.05, 0.75 * s + 0.15, 12), c, [x, 0.35 * s + 0.15, z], { glow: true, cast: false, parent: village }));
    if (quality.hq) { const l = new THREE.PointLight(0xff9a4a, 3, 5, 1.8); l.position.set(x, 0.8, z); village.add(l); fireLights.push(l); }
    const glowDisc = new THREE.Mesh(new THREE.CircleGeometry(1.9, 24), glowMat()); glowDisc.rotation.x = -Math.PI / 2; glowDisc.position.set(x, 0.04, z); village.add(glowDisc); fireLights.push(glowDisc);
    for (const a of [0.7, 2.6]) add(new THREE.CylinderGeometry(0.16, 0.16, 1.1, 12), "#8a6648", [x + Math.sin(a) * 1.3, 0.16, z + Math.cos(a) * 1.3], { rot: [0, a + Math.PI / 2, Math.PI / 2] });
  }
  const group = (x, z, rot, s = 1) => { const g = new THREE.Group(); g.position.set(x, groundY(x, z), z); g.rotation.y = rot; g.scale.setScalar(s); statics.add(g); return g; };
  const house = (x, z, rot, i) => {
    const g = group(x, z, rot), C = [["#f3e6d2", "#c2463b"], ["#f6d9d4", "#7a5a40"], ["#dbe9e0", "#c2463b"], ["#f3e6d2", "#5b7aa8"]][i % 4];
    add(new THREE.BoxGeometry(1.6, 1.3, 1.4), C[0], [0, 0.65, 0], { parent: g });
    add(new THREE.CylinderGeometry(1.1, 1.1, 1.7, 3), C[1], [0, 1.7, 0], { parent: g, rot: [0, 0, Math.PI / 2] });
    add(new THREE.BoxGeometry(1.72, 0.12, 1.0), "#fbf8f3", [0, 2.3, 0], { parent: g });
    add(new THREE.PlaneGeometry(0.38, 0.7), "#8a6648", [-0.35, 0.35, 0.71], { parent: g, cast: false });
    // windows stay live meshes (they change colour day / night)
    const w = new THREE.Mesh(new THREE.PlaneGeometry(0.4, 0.46), new THREE.MeshBasicMaterial({ color: "#ffd77a" }));
    w.position.set(0.35, 0.72, 0.71); g.updateMatrixWorld(); w.applyMatrix4(g.matrixWorld); village.add(w); windows.push(w);
  };
  const booth = (x, z, rot, i) => {
    const g = group(x, z, rot);
    for (const bx of [-0.6, 0.6]) add(new THREE.CylinderGeometry(0.05, 0.05, 1.4, 6), "#7a5a40", [bx, 0.7, 0.3], { parent: g });
    add(new THREE.BoxGeometry(1.4, 0.6, 0.6), ["#f3e6d2", "#dbe9e0", "#f6d9d4"][i % 3], [0, 0.3, 0], { parent: g });
    for (let k = 0; k < 5; k++) add(new THREE.BoxGeometry(0.28, 0.08, 0.95), k % 2 ? "#fbf8f3" : ["#c2463b", "#3d7656", "#5b84c4"][i % 3], [-0.56 + k * 0.28, 1.45, 0.1], { parent: g, rot: [0.25, 0, 0] });
  };
  const pine = (x, z, s = 1, c = "#43805c", lit = false) => {
    const y = groundY(x, z);
    add(new THREE.ConeGeometry(0.5 * s, 1.4 * s, 12), c, [x, y + 0.7 * s, z]);
    if (lit) for (let k = 0; k < 4; k++) add(new THREE.SphereGeometry(0.06, 5, 4), ["#ffe28a", "#ff8a7a", "#bfe3ff"][k % 3],
      [x + Math.sin(k * 1.7) * 0.32 * s, y + (0.4 + k * 0.22) * s, z + Math.cos(k * 1.7) * 0.32 * s], { glow: true, cast: false, parent: fw[k % 2] });
  };
  const signs = [];
  const sign = (x, z, text) => {
    const c = document.createElement("canvas"); c.width = 320; c.height = 120; const g = c.getContext("2d");
    g.fillStyle = "#f4c64e"; g.fillRect(0, 0, 320, 120); g.fillStyle = "#3b3331"; for (let k = 0; k < 8; k++) g.fillRect(k * 44 - 10, 0, 22, 14);
    let fs = 44; g.font = `bold ${fs}px sans-serif`; while (g.measureText(text).width > 296 && fs > 18) g.font = `bold ${--fs}px sans-serif`;
    g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(text, 160, 70);
    const tx = new THREE.CanvasTexture(c); tx.colorSpace = THREE.SRGBColorSpace;
    const m = new THREE.Mesh(new THREE.PlaneGeometry(1.6, 0.6), new THREE.MeshBasicMaterial({ map: tx }));
    m.position.set(x, 1.1, z); m.lookAt(0, 1.1, 0); village.add(m); signs.push(m);
    add(new THREE.CylinderGeometry(0.05, 0.05, 1.1, 6), "#7a5a40", [x, 0.55, z]);
    return m;
  };
  for (let k = 0; k < 9; k++) { const [x, z] = AT(-24 + k * 6, 15 + (k % 3) * 2.6); house(x, z, (-24 + k * 6) * Math.PI / 180 + Math.PI, k); }
  for (let k = 0; k < 6; k++) {
    const a = 60 * Math.PI / 180, r = 11 + k * 1.9, side = k % 2 ? 1 : -1;
    booth(Math.sin(a) * r + Math.cos(a) * side * 1.6, Math.cos(a) * r - Math.sin(a) * side * 1.6, a + (side > 0 ? -Math.PI / 2 : Math.PI / 2), k);
  }
  const marketSign = sign(...AT(60, 9.8), t("soon"));
  // 털뭉치 들판: the capsule machine (the booth) + soft mounds
  const [bx, bz] = DISTRICTS[2].p;
  const machine = new THREE.Group(); machine.position.set(bx, 0, bz); village.add(machine);
  add(new THREE.BoxGeometry(1.2, 1.1, 1.0), "#c2463b", [0, 0.55, 0], { parent: machine });
  add(new THREE.SphereGeometry(0.62, 20, 14), "#dfeef6", [0, 1.55, 0], { parent: machine });
  for (let k = 0; k < 6; k++) add(new THREE.SphereGeometry(0.14, 8, 6), ["#f4c64e", "#f6d9d4", "#bfe3ff"][k % 3], [Math.sin(k) * 0.3, 1.3 + (k % 3) * 0.12, Math.cos(k) * 0.3], { parent: machine, glow: true, cast: false });
  for (let k = 0; k < 10; k++) { const [px, pz] = AT(120 + (k - 5) * 7, 13 + (k % 3) * 3); add(new THREE.SphereGeometry(0.35, 10, 6), "#e9e3d3", [px, 0.02, pz], { scale: [1, 0.4, 1] }); }
  for (const a of [-0.5, 0, 0.5]) add(new THREE.BoxGeometry(1.2, 0.14, 0.4), "#8a6648", [HILL.x + Math.sin(a) * 2, HILL.h + 0.3, HILL.z + Math.cos(a) * 2], { rot: [0, a, 0] });
  for (let k = 0; k < 22; k++) { const [x, z] = AT(240 + (k % 7 - 3) * 8, 11.5 + Math.floor(k / 7) * 2.6 + (k % 2) * 0.6); pine(x, z, 0.8 + (k % 4) * 0.25, ["#3d7656", "#4a8a5a", "#5a7a4a", "#2f6a50"][k % 4], true); }
  const forestSign = sign(...AT(240, 9.6), t("opens"));
  { const [x, z] = DISTRICTS[5].p; add(new THREE.CircleGeometry(4.5, 48), "#cfe6f2", [x, 0.03, z], { rot: [-Math.PI / 2, 0, 0], cast: false }); }
  for (let k = 0; k < 40; k++) {
    const a = k / 40 * 360 + 4; if (Math.abs(((a - 240 + 540) % 360) - 180) < 16) continue;
    const [x, z] = AT(a, R - 1.2 - (k % 2) * 0.8); pine(x, z, 1 + (k % 3) * 0.3);
  }
  village.add(statics);
  bake(statics); bake(treeStatics); [...tw, ...fw].forEach(bake); twinkles.push(...tw, ...fw);
  scene.add(village);
  return { village, ground, tree, flames, fireLights, windows, twinkles, machine, signs: { market: marketSign, forest: forestSign } };
}

/** Merge every plain mesh under `group` into one mesh per material (world transforms applied). */
function bake(group) {
  group.updateMatrixWorld(true);
  const inv = new THREE.Matrix4().copy(group.matrixWorld).invert();
  const byMat = new Map(), drop = [];
  group.traverse(o => {
    if (!o.isMesh) return;
    const g = o.geometry.index ? o.geometry.toNonIndexed() : o.geometry.clone();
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
/** Scale the tree to `metres`: height follows the total, width grows slowly (capped 1.2x). Returns the walk radius. */
export function sizeTree(tree, metres) {
  const h = metres / TREE_BUILT_M, w = Math.min(1.2, 0.7 + 0.3 * h);
  tree.scale.set(w, h, w);
  return 4.2 * w + 0.5;
}
