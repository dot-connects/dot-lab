// 썰떡 3D body (from mockup r2): a lathe of the cast-a-sheet.png outline, stubby arms, feet, dash eyes.
// makeTteok({ color, acc: ["ribbon"|"glasses"|"scarf"|"hat"|"beard"|"antlers"], belly, head, look: "toon"|"felt"|"fur", h })
//   -> { root, body, arms, feet, face }; animate(parts, "stand"|"walk"|"sit", t, phase)
import * as THREE from "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.min.js";
const INK = new THREE.Color(0x3b3331);
// ---------- materials ----------
export function canvasTex(draw, n = 256) { const c = document.createElement("canvas"); c.width = c.height = n; draw(c.getContext("2d"), n); const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; return t; }
export const fibre = canvasTex((g, n) => { g.fillStyle = "#c8c8c8"; g.fillRect(0, 0, n, n);
  for (let i = 0; i < 5000; i++) { const x = Math.random() * n, y = Math.random() * n, a = Math.random() * Math.PI, l = 3 + Math.random() * 7, v = 150 + Math.random() * 105;
    g.strokeStyle = `rgba(${v},${v},${v},.55)`; g.lineWidth = 0.6 + Math.random() * 0.8; g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l); g.stroke(); } });
fibre.repeat.set(3, 3);
export const ramp = new THREE.DataTexture(new Uint8Array([218, 218, 218, 255, 242, 242, 242, 255, 255, 255, 255, 255]), 3, 1);
ramp.minFilter = ramp.magFilter = THREE.NearestFilter; ramp.needsUpdate = true;
export const outlineMat = w => new THREE.ShaderMaterial({ side: THREE.BackSide, uniforms: { w: { value: w } },
  vertexShader: "uniform float w; void main(){ gl_Position = projectionMatrix * modelViewMatrix * vec4(position + normal * w, 1.0); }",
  fragmentShader: "void main(){ gl_FragColor = vec4(0.231, 0.2, 0.192, 1.0); }" });
export const noiseTex = canvasTex((g, n) => { const d = g.createImageData(n, n); for (let i = 0; i < n * n; i++) { const v = Math.random() * 255; d.data.set([v, v, v, 255], i * 4); } g.putImageData(d, 0, 0); }, 128);
noiseTex.magFilter = THREE.NearestFilter;
export function furShell(i, N, color) {      // one shell of short fur: hairs thin out toward the tips
  return new THREE.ShaderMaterial({ transparent: false, uniforms: { tex: { value: noiseTex }, k: { value: i / N }, len: { value: 0.035 }, col: { value: new THREE.Color(color) } },
    vertexShader: "uniform float k, len; varying vec2 vUv; varying vec3 vN; void main(){ vUv = uv; vN = normalize(normalMatrix * normal); gl_Position = projectionMatrix * modelViewMatrix * vec4(position + normal * len * k, 1.0); }",
    fragmentShader: "uniform sampler2D tex; uniform float k; uniform vec3 col; varying vec2 vUv; varying vec3 vN; void main(){ float h = texture2D(tex, vUv * vec2(9.0, 6.0)).r; if (k > 0.0 && h < k) discard; float l = 0.62 + 0.38 * max(dot(vN, normalize(vec3(0.4, 1.0, 0.7))), 0.0); gl_FragColor = vec4(col * l * (0.82 + 0.18 * k), 1.0); }" });
}
export function skin(kind, color) {
  if (kind === "felt") return new THREE.MeshPhysicalMaterial({ color, map: fibre, bumpMap: fibre, bumpScale: 1.6, roughness: 1, sheen: 1, sheenRoughness: 0.5, sheenColor: new THREE.Color(color).lerp(new THREE.Color(0xffffff), 0.6) });
  return new THREE.MeshToonMaterial({ color, gradientMap: ramp });
}

// ---------- the 썰떡 body: a lathe of the sheet's outline ----------
// profile read off cast-a-sheet.png: flat feet line, wide hips, a soft waist, a round head the same width
function profile(belly = 1, head = 1) {
  const P = [[0, 0], [0.3, 0.005], [0.4, 0.05], [0.445, 0.16], [0.45, 0.3], [0.42, 0.44], [0.385, 0.54], [0.39, 0.64], [0.37, 0.76], [0.31, 0.88], [0.2, 0.96], [0.08, 0.995], [0, 1]];
  return P.map(([r, y]) => new THREE.Vector2(r * (y < 0.5 ? belly : head), y));
}
const DEPTH = 0.84;
function radiusAt(pr, y) { for (let i = 1; i < pr.length; i++) if (pr[i].y >= y) { const a = pr[i - 1], b = pr[i], t = (y - a.y) / (b.y - a.y); return a.x + (b.x - a.x) * t; } return 0; }

export function makeTteok({ color = "#fbf9f4", acc = [], belly = 1, head = 1, look = "toon", h = 1 }) {
  const root = new THREE.Group(), body = new THREE.Group(); root.add(body);
  const pr = profile(belly, head);
  const geo = new THREE.LatheGeometry(pr, 48).scale(1, 1, DEPTH); geo.computeVertexNormals();
  const parts = { root, body, arms: [], feet: [], look };
  const lineW = look === "felt" ? 0.012 : 0.016;
  const addMesh = (g, col, parent, opts = {}) => {
    const m = new THREE.Mesh(g, opts.mat || skin(look === "fur" ? "toon" : look, col)); m.castShadow = true; parent.add(m);
    if (look !== "fur" && opts.line !== false) m.add(new THREE.Mesh(g, outlineMat(opts.lw ?? lineW)));
    return m;
  };
  if (look === "fur") {
    const N = 16; for (let i = 0; i <= N; i++) { const m = new THREE.Mesh(geo, furShell(i, N, color)); m.castShadow = i === 0; body.add(m); }
    body.add(new THREE.Mesh(geo, outlineMat(0.041)));   // a hair-thin line just outside the fur tips
  } else addMesh(geo, color, body);
  // arms: short stubs hanging at the hips, a little apart from the body
  for (const s of [-1, 1]) {
    const pivot = new THREE.Group(); pivot.position.set(s * 0.41 * belly, 0.5, 0.03); body.add(pivot);
    const arm = new THREE.CapsuleGeometry(0.058, 0.12, 6, 12); arm.translate(0, -0.1, 0);
    const m = look === "fur" ? addFur(arm, color, pivot) : addMesh(arm, color, pivot);
    pivot.rotation.z = s * 0.34; parts.arms.push(pivot);
  }
  // feet: two flat nubs peeking out under the front
  for (const s of [-1, 1]) {
    const f = new THREE.Group(); f.position.set(s * 0.17, 0.035, 0.2); root.add(f);
    const g = new THREE.SphereGeometry(1, 16, 10).scale(0.11, 0.06, 0.13);
    look === "fur" ? addFur(g, color, f) : addMesh(g, color, f);
    parts.feet.push(f);
  }
  function addFur(g, col, parent) { const N = 10; for (let i = 0; i <= N; i++) parent.add(new THREE.Mesh(g, furShell(i, N, col))); parent.add(new THREE.Mesh(g, outlineMat(0.04))); }
  // face: thin dash eyes on the front of the head
  const ey = 0.7, ez = radiusAt(pr, ey) * DEPTH;
  const inkMat = new THREE.MeshBasicMaterial({ color: INK });
  const face = new THREE.Group(); face.position.set(0, ey, ez - 0.012); body.add(face);
  for (const s of [-1, 1]) {
    const e = new THREE.Mesh(new THREE.CapsuleGeometry(0.009, 0.05, 4, 8), inkMat); e.rotation.z = Math.PI / 2; e.position.set(s * 0.11, 0, 0.015 + (look === "fur" ? 0.03 : 0)); face.add(e);
  }
  parts.face = face;
  for (const a of acc) ACC[a](parts, inkMat, addMesh, pr);
  root.scale.setScalar(h);
  return parts;
}
const tube = (pts, r, mat) => new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts.map(p => new THREE.Vector3(...p))), 20, r, 6), mat);
const ACC = {
  ribbon(P, ink, addMesh) {       // the wife: two sprout hairs and a yellow bow on top
    const top = new THREE.Group(); top.position.set(0, 0.985, 0.03); P.body.add(top);
    for (const s of [-1, 1]) top.add(tube([[0, 0, 0], [s * 0.02, 0.09, 0], [s * 0.07, 0.15, 0], [s * 0.1, 0.14, 0]], 0.006, ink));
    for (const s of [-1, 1]) { const b = addMesh(new THREE.ConeGeometry(0.045, 0.08, 12), "#e8cf5e", top, { lw: 0.008 }); b.rotation.z = s * Math.PI / 2; b.position.set(s * 0.045, 0.03, 0.02); b.scale.z = 0.5; }
    addMesh(new THREE.SphereGeometry(0.02, 10, 8), "#e8cf5e", top, { lw: 0.006 }).position.set(0, 0.03, 0.03);
  },
  glasses(P, ink) {               // the husband: small round glasses
    for (const s of [-1, 1]) { const g = new THREE.Mesh(new THREE.TorusGeometry(0.058, 0.007, 6, 24), ink); g.position.set(s * 0.11, 0, 0.03); P.face.add(g); }
    const br = new THREE.Mesh(new THREE.CylinderGeometry(0.005, 0.005, 0.06, 6), ink); br.rotation.z = Math.PI / 2; br.position.set(0, 0.01, 0.035); P.face.add(br);
  },
  scarf(P, ink, addMesh, pr) {    // me: a red knitted scarf so I stand out in a crowd
    const r = radiusAt(pr, 0.55);
    const s = addMesh(new THREE.TorusGeometry(r * 0.98, 0.045, 10, 40), "#c2463b", P.body, { lw: 0.008 }); s.rotation.x = Math.PI / 2; s.scale.y = DEPTH; s.position.y = 0.56;
    const tail = addMesh(new THREE.BoxGeometry(0.08, 0.2, 0.03), "#c2463b", P.body, { lw: 0.008 }); tail.position.set(0.14, 0.45, r * DEPTH + 0.02); tail.rotation.z = 0.15;
  },
  hat(P, ink, addMesh) {          // a santa hat, flopped to one side
    const g = new THREE.Group(); g.position.set(0, 0.93, 0); g.rotation.z = -0.25; P.body.add(g);
    addMesh(new THREE.ConeGeometry(0.24, 0.36, 24), "#c2463b", g, { lw: 0.01 }).position.y = 0.17;
    const band = addMesh(new THREE.TorusGeometry(0.235, 0.045, 10, 32), "#fbf9f4", g, { lw: 0.008 }); band.rotation.x = Math.PI / 2;
    addMesh(new THREE.SphereGeometry(0.06, 14, 10), "#fbf9f4", g, { lw: 0.008 }).position.set(0.02, 0.37, 0);
  },
  beard(P, ink, addMesh, pr) {    // santa: a big white beard blob over the belly
    const b = addMesh(new THREE.SphereGeometry(1, 24, 16).scale(0.3, 0.26, 0.12), "#fbf9f4", P.body, { lw: 0.01 }); b.position.set(0, 0.5, radiusAt(pr, 0.5) * DEPTH - 0.02);
    P.face.position.y += 0.04;
  },
  antlers(P, ink) {
    const m = new THREE.MeshToonMaterial({ color: "#8a6648", gradientMap: ramp });
    for (const s of [-1, 1]) { P.body.add(tube([[s * 0.12, 0.92, 0], [s * 0.2, 1.08, 0], [s * 0.3, 1.18, 0.02]], 0.02, m)); P.body.add(tube([[s * 0.2, 1.06, 0], [s * 0.12, 1.16, 0.02]], 0.016, m)); }
    const nose = new THREE.Mesh(new THREE.SphereGeometry(0.05, 12, 8), new THREE.MeshBasicMaterial({ color: "#ff4a3d" })); nose.position.set(0, 0.62, 0.36); P.body.add(nose);
  },
};

// ---------- poses ----------
export function animate(P, pose, t, ph = 0) {
  const w = t * 7 + ph, b = P.body;
  b.position.set(0, 0, 0); b.rotation.set(0, 0, 0); b.scale.set(1, 1, 1);
  P.feet.forEach((f, i) => { f.position.y = 0.035; f.position.z = 0.2; });
  P.arms.forEach((a, i) => { a.rotation.x = 0; });
  if (pose === "stand") { const br = Math.sin(t * 2.2 + ph); b.scale.set(1 - 0.012 * br, 1 + 0.02 * br, 1 - 0.012 * br); }
  if (pose === "walk") {
    b.rotation.z = 0.09 * Math.sin(w); b.position.y = 0.035 * Math.abs(Math.sin(w));
    P.feet.forEach((f, i) => { const s = Math.sin(w + i * Math.PI); f.position.z = 0.2 + 0.07 * s; f.position.y = 0.035 + 0.04 * Math.max(0, s); });
    P.arms.forEach((a, i) => { a.rotation.x = 0.45 * Math.sin(w + i * Math.PI); });
  }
  if (pose === "sit") {      // plop down like the profile picture: feet out front, a slow sway
    const br = Math.sin(t * 1.6 + ph);
    b.scale.set(1.04, 0.9 + 0.012 * br, 1.04); b.position.y = 0.0;
    P.feet.forEach(f => { f.position.z = 0.36; f.position.y = 0.06; });
    P.arms.forEach(a => { a.rotation.x = -0.35; });
    b.rotation.z = 0.03 * Math.sin(t * 0.7 + ph);
  }
}

