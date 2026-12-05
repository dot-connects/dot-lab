// 썰떡 3D (approved in mockups r2/r3): a lathe of the content-system cast-a-sheet.png outline, stubby arms, feet,
// dash eyes. Look "fur" = short fur (shells merged into one draw call per part) + a hair-thin ink line; "toon" = flat
// white + the same line (used for far-away people on phones).
// makeTteok({ color, acc, belly, head, h, look, shells }) -> { root, body, arms, feet, face }
// animate(parts, "stand" | "walk" | "sit", t, phase)
import * as THREE from "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.min.js";

const INK = 0x3b3331;
export function canvasTex(draw, n = 256) {
  const c = document.createElement("canvas"); c.width = c.height = n; draw(c.getContext("2d"), n);
  const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; return t;
}
export const ramp = new THREE.DataTexture(new Uint8Array([218, 218, 218, 255, 242, 242, 242, 255, 255, 255, 255, 255]), 3, 1);
ramp.minFilter = ramp.magFilter = THREE.NearestFilter; ramp.needsUpdate = true;
const lineCache = new Map();
export function outlineMat(w, rgb = "0.231, 0.2, 0.192") {
  const key = w + "|" + rgb;
  if (!lineCache.has(key)) lineCache.set(key, new THREE.ShaderMaterial({ side: THREE.BackSide, uniforms: { w: { value: w } },
    vertexShader: "uniform float w; void main(){ gl_Position = projectionMatrix * modelViewMatrix * vec4(position + normal * w, 1.0); }",
    fragmentShader: `void main(){ gl_FragColor = vec4(${rgb}, 1.0); }` }));
  return lineCache.get(key);
}
const noiseTex = canvasTex((g, n) => {
  const d = g.createImageData(n, n);
  for (let i = 0; i < n * n; i++) { const v = Math.random() * 255; d.data.set([v, v, v, 255], i * 4); }
  g.putImageData(d, 0, 0);
}, 128);
noiseTex.magFilter = THREE.NearestFilter;

// all shells of one part in one geometry: attribute k = 0 (skin) .. 1 (fur tips)
function shellGeo(g, N) {
  const src = g.index ? g.toNonIndexed() : g, n = src.attributes.position.count, out = new THREE.BufferGeometry();
  for (const name of ["position", "normal", "uv"]) {
    const a = src.attributes[name], arr = new Float32Array(a.array.length * (N + 1));
    for (let i = 0; i <= N; i++) arr.set(a.array, i * a.array.length);
    out.setAttribute(name, new THREE.BufferAttribute(arr, a.itemSize));
  }
  const k = new Float32Array(n * (N + 1));
  for (let i = 0; i <= N; i++) k.fill(i / N, i * n, (i + 1) * n);
  out.setAttribute("k", new THREE.BufferAttribute(k, 1));
  return out;
}
const furCache = new Map();
/** Shared light tint for every fur shader (they ignore scene lights): main.js turns it blue at night (review 3 #4). */
export const furTint = { value: new THREE.Color(1, 1, 1) };
function furMat(color) {
  if (!furCache.has(color)) furCache.set(color, new THREE.ShaderMaterial({
    uniforms: { tex: { value: noiseTex }, len: { value: 0.035 }, col: { value: new THREE.Color(color) }, tint: furTint },
    vertexShader: "attribute float k; uniform float len; varying vec2 vUv; varying vec3 vN; varying float vK; void main(){ vUv = uv; vK = k; vN = normalize(normalMatrix * normal); gl_Position = projectionMatrix * modelViewMatrix * vec4(position + normal * len * k, 1.0); }",
    fragmentShader: "uniform sampler2D tex; uniform vec3 col; uniform vec3 tint; varying vec2 vUv; varying vec3 vN; varying float vK; void main(){ float h = texture2D(tex, vUv * vec2(9.0, 6.0)).r; if (vK > 0.0 && h < vK) discard; float l = 0.62 + 0.38 * max(dot(vN, normalize(vec3(0.4, 1.0, 0.7))), 0.0); gl_FragColor = vec4(col * tint * l * (0.9 + 0.1 * vK), 1.0); }",
  }));
  return furCache.get(color);
}
const toonCache = new Map();
const toonMat = c => { if (!toonCache.has(c)) toonCache.set(c, new THREE.MeshToonMaterial({ color: c, gradientMap: ramp })); return toonCache.get(c); };
const inkMat = new THREE.MeshBasicMaterial({ color: INK });

// profile read off cast-a-sheet.png: flat feet line, wide hips, a soft waist, a round head the same width
function profile(belly = 1, head = 1) {
  const P = [[0, 0], [0.3, 0.005], [0.4, 0.05], [0.445, 0.16], [0.45, 0.3], [0.42, 0.44], [0.385, 0.54], [0.39, 0.64], [0.37, 0.76], [0.31, 0.88], [0.2, 0.96], [0.08, 0.995], [0, 1]];
  return P.map(([r, y]) => new THREE.Vector2(r * (y < 0.5 ? belly : head), y));
}
const DEPTH = 0.84;
function radiusAt(pr, y) {
  for (let i = 1; i < pr.length; i++) if (pr[i].y >= y) { const a = pr[i - 1], b = pr[i], t = (y - a.y) / (b.y - a.y); return a.x + (b.x - a.x) * t; }
  return 0;
}
const geoCache = new Map();
const cached = (key, make) => { if (!geoCache.has(key)) geoCache.set(key, make()); return geoCache.get(key); };
const shared = new Set();   // geometries shared between characters (filled lazily from geoCache)
/** Free what one character owns (accessory geometry); shared geometry and materials stay for everyone else. */
export function disposeTteok(root) {
  for (const g of geoCache.values()) shared.add(g);
  root.traverse(o => { if (o.isMesh && o.geometry && !shared.has(o.geometry) && !o.geometry.userData.shared) o.geometry.dispose(); });
}

export function makeTteok({ color = "#fbf9f4", acc = [], belly = 1, head = 1, look = "fur", h = 1, shells = 14 }) {
  const root = new THREE.Group(), body = new THREE.Group(); root.add(body);
  const pr = profile(belly, head), fur = look === "fur";
  const bodyGeo = cached(`b${belly}|${head}`, () => { const g = new THREE.LatheGeometry(pr, 40).scale(1, 1, DEPTH); g.computeVertexNormals(); return g; });
  const armGeo = cached("arm", () => new THREE.CapsuleGeometry(0.058, 0.12, 5, 10).translate(0, -0.1, 0));
  const footGeo = cached("foot", () => new THREE.SphereGeometry(1, 14, 8).scale(0.11, 0.06, 0.13));
  const P = { root, body, arms: [], feet: [], look };
  const part = (g, parent, key, n) => {   // a skin part: fur shells + line, or toon + line
    if (fur) {
      const sg = cached(`${key}|s${n}`, () => shellGeo(g, n));
      parent.add(new THREE.Mesh(sg, furMat(color)));
      parent.add(new THREE.Mesh(g, outlineMat(0.03, "0.36, 0.32, 0.3")));   // a hair-thin warm line just outside the fur tips (review 5 B8)
    } else { const m = new THREE.Mesh(g, toonMat(color)); m.add(new THREE.Mesh(g, outlineMat(0.016))); parent.add(m); }
  };
  part(bodyGeo, body, `b${belly}|${head}`, shells);
  for (const s of [-1, 1]) {   // arms: short stubs at the hips, a little apart from the body
    const pivot = new THREE.Group(); pivot.position.set(s * 0.41 * belly, 0.5, 0.03); pivot.rotation.z = s * 0.34; body.add(pivot);
    part(armGeo, pivot, "arm", Math.max(4, shells >> 1)); P.arms.push(pivot);
  }
  for (const s of [-1, 1]) {   // feet: two flat nubs under the front
    const f = new THREE.Group(); f.position.set(s * 0.17, 0.035, 0.2); root.add(f);
    part(footGeo, f, "foot", Math.max(4, shells >> 1)); P.feet.push(f);
  }
  const ey = 0.7, ez = radiusAt(pr, ey) * DEPTH;
  const face = new THREE.Group(); face.position.set(0, ey, ez - 0.012); body.add(face);
  const eyeGeo = cached("eye", () => new THREE.CapsuleGeometry(0.009, 0.05, 3, 6).rotateZ(Math.PI / 2));
  for (const s of [-1, 1]) { const e = new THREE.Mesh(eyeGeo, inkMat); e.position.set(s * 0.11, 0, 0.015 + (fur ? 0.03 : 0)); face.add(e); }
  P.face = face;
  const solid = (g, c, parent, lw = 0.008) => { const m = new THREE.Mesh(g, toonMat(c)); m.add(new THREE.Mesh(g, outlineMat(lw))); parent.add(m); return m; };
  for (const a of acc) { const [k, c] = a.split(":"); ACC[k]?.(P, solid, pr, fur, c); }   // "beanie:#5b84c4" = accessory + colour
  root.scale.setScalar(h);
  root.traverse(o => { if (o.isMesh) o.castShadow = false; });
  return P;
}
const tube = (pts, r, mat) => new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts.map(p => new THREE.Vector3(...p))), 16, r, 5), mat);
const ACC = {
  ribbon(P, solid) {     // two sprout hairs and a yellow bow
    const top = new THREE.Group(); top.position.set(0, 0.985, 0.03); P.body.add(top);
    for (const s of [-1, 1]) top.add(tube([[0, 0, 0], [s * 0.02, 0.09, 0], [s * 0.07, 0.15, 0], [s * 0.1, 0.14, 0]], 0.006, inkMat));
    for (const s of [-1, 1]) { const b = solid(new THREE.ConeGeometry(0.045, 0.08, 10), "#e8cf5e", top); b.rotation.z = s * Math.PI / 2; b.position.set(s * 0.045, 0.03, 0.02); b.scale.z = 0.5; }
    solid(new THREE.SphereGeometry(0.02, 8, 6), "#e8cf5e", top, 0.006).position.set(0, 0.03, 0.03);
  },
  glasses(P, solid, pr, fur) {
    const z = fur ? 0.06 : 0.03;
    for (const s of [-1, 1]) { const g = new THREE.Mesh(new THREE.TorusGeometry(0.058, 0.007, 5, 20), inkMat); g.position.set(s * 0.11, 0, z); P.face.add(g); }
    const br = new THREE.Mesh(new THREE.CylinderGeometry(0.005, 0.005, 0.06, 5), inkMat); br.rotation.z = Math.PI / 2; br.position.set(0, 0.01, z + 0.005); P.face.add(br);
  },
  scarf(P, solid, pr) {  // me: a red knitted scarf
    const r = radiusAt(pr, 0.55);
    const s = solid(new THREE.TorusGeometry(r * 0.98 + 0.03, 0.05, 8, 36), "#c2463b", P.body); s.rotation.x = Math.PI / 2; s.scale.y = DEPTH; s.position.y = 0.56;
    const t = solid(new THREE.BoxGeometry(0.08, 0.2, 0.03), "#c2463b", P.body); t.position.set(0.14, 0.45, r * DEPTH + 0.05); t.rotation.z = 0.15;
  },
  hat(P, solid) {        // a santa hat flopped to one side
    const g = new THREE.Group(); g.position.set(0, 0.93, 0); g.rotation.z = -0.25; P.body.add(g);
    solid(new THREE.ConeGeometry(0.24, 0.36, 20), "#c2463b", g, 0.01).position.y = 0.17;
    const band = solid(new THREE.TorusGeometry(0.235, 0.045, 8, 28), "#fbf9f4", g); band.rotation.x = Math.PI / 2;
    solid(new THREE.SphereGeometry(0.06, 12, 8), "#fbf9f4", g).position.set(0.02, 0.37, 0);
  },
  beard(P, solid, pr) {  // santa
    solid(new THREE.SphereGeometry(1, 20, 14).scale(0.3, 0.26, 0.12), "#fbf9f4", P.body, 0.01).position.set(0, 0.5, radiusAt(pr, 0.5) * DEPTH + 0.01);
    P.face.position.y += 0.04;
  },
  beanie(P, solid, pr, fur, c = "#5b84c4") {   // a knit hat with a pompom
    const g = new THREE.Group(); g.position.set(0, 0.86, 0); P.body.add(g);
    solid(new THREE.SphereGeometry(0.27, 18, 10, 0, 6.283, 0, 1.35), c, g, 0.01).scale.set(1, 0.85, DEPTH);
    const band = solid(new THREE.TorusGeometry(0.255, 0.04, 8, 28), c, g); band.rotation.x = Math.PI / 2; band.scale.y = DEPTH; band.position.y = 0.06;
    solid(new THREE.SphereGeometry(0.075, 12, 8), "#fbf9f4", g).position.y = 0.27;
  },
  earmuffs(P, solid, pr, fur, c = "#e48fb0") {   // two fluffy pads on a thin band
    const r = radiusAt(pr, 0.78) + (fur ? 0.03 : 0.01);
    for (const s of [-1, 1]) solid(new THREE.SphereGeometry(0.085, 12, 8), c, P.body).position.set(s * r, 0.78, 0);
    const band = new THREE.Mesh(new THREE.TorusGeometry(r, 0.012, 5, 24, Math.PI), inkMat); band.position.y = 0.78; P.body.add(band);
  },
  muffler(P, solid, pr, fur, c = "#3d7656") {   // a scarf in someone else's colour
    const r = radiusAt(pr, 0.55);
    const s = solid(new THREE.TorusGeometry(r * 0.98 + 0.03, 0.05, 8, 36), c, P.body); s.rotation.x = Math.PI / 2; s.scale.y = DEPTH; s.position.y = 0.56;
  },
  bowtie(P, solid, pr, fur, c = "#c2463b") {
    const z = radiusAt(pr, 0.5) * DEPTH + (fur ? 0.04 : 0.01);
    for (const s of [-1, 1]) { const b = solid(new THREE.ConeGeometry(0.05, 0.1, 10), c, P.body); b.rotation.z = s * Math.PI / 2; b.position.set(s * 0.05, 0.52, z); b.scale.z = 0.5; }
  },
  flower(P, solid, pr, fur, c = "#e48fb0") {   // a little flower behind one ear
    const g = new THREE.Group(); g.position.set(0.2, 0.9, 0.05); P.body.add(g);
    for (let k = 0; k < 5; k++) { const a = k / 5 * 6.283; solid(new THREE.SphereGeometry(0.035, 8, 6), c, g).position.set(Math.cos(a) * 0.04, Math.sin(a) * 0.04, 0); }
    solid(new THREE.SphereGeometry(0.03, 8, 6), "#e9b949", g).position.z = 0.01;
  },
  antlers(P) {
    const m = toonMat("#8a6648");
    for (const s of [-1, 1]) { P.body.add(tube([[s * 0.12, 0.92, 0], [s * 0.2, 1.08, 0], [s * 0.3, 1.18, 0.02]], 0.02, m)); P.body.add(tube([[s * 0.2, 1.06, 0], [s * 0.12, 1.16, 0.02]], 0.016, m)); }
    const nose = new THREE.Mesh(new THREE.SphereGeometry(0.05, 10, 8), new THREE.MeshBasicMaterial({ color: "#ff4a3d" })); nose.position.set(0, 0.62, 0.4); P.body.add(nose);
  },
};

export function animate(P, pose, t, ph = 0) {
  const w = t * 7 + ph, b = P.body;
  b.position.set(0, 0, 0); b.rotation.set(0, 0, 0); b.scale.set(1, 1, 1);
  for (const f of P.feet) { f.position.y = 0.035; f.position.z = 0.2; }
  for (const a of P.arms) a.rotation.x = 0;
  if (pose === "stand") { const br = Math.sin(t * 2.2 + ph); b.scale.set(1 - 0.012 * br, 1 + 0.02 * br, 1 - 0.012 * br); }
  else if (pose === "walk") {
    b.rotation.z = 0.09 * Math.sin(w); b.position.y = 0.035 * Math.abs(Math.sin(w));
    P.feet.forEach((f, i) => { const s = Math.sin(w + i * Math.PI); f.position.z = 0.2 + 0.07 * s; f.position.y = 0.035 + 0.04 * Math.max(0, s); });
    P.arms.forEach((a, i) => { a.rotation.x = 0.45 * Math.sin(w + i * Math.PI); });
  } else if (pose === "sit") {   // plop down like the profile picture: feet out front, a slow sway
    const br = Math.sin(t * 1.6 + ph);
    b.scale.set(1.04, 0.9 + 0.012 * br, 1.04);
    for (const f of P.feet) { f.position.z = 0.36; f.position.y = 0.06; }
    for (const a of P.arms) a.rotation.x = -0.35;
    b.rotation.z = 0.03 * Math.sin(t * 0.7 + ph);
  }
}
