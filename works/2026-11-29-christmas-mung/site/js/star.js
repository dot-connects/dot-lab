// The star on the tree top (operator 12-04: "much better, with depth, fits the village and the tree").
// makeStar(kind) -> a Group; group.userData.lit(k) sets it from dark (0, before 12-25 00:00) to lit (1).
//   now: the old flat extrusion       a: a stuffed felt cushion with stitches
//   b:   a cut-glass gold ornament (faceted, ridged arms) on a bead and spike
//   c:   a lantern: frosted faceted core inside a gold rim with ten bulbs
//   bf:  B's shape, thicker, in golden fluff (the fluffballs' shell fur) on a pompom      (operator 12-04: "B, more depth,
//   bg:  B's shape, thicker, in glass: bright edges, a gold core that lights inside        a fluffy one and a glass one")
import * as THREE from "three";
import { mergeGeometries } from "https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/utils/BufferGeometryUtils.js";
import { furTint } from "./tteok3d.js";

const R = 0.7, r = 0.3;
const outline = (ro = R, ri = r) => [...Array(10)].map((_, k) => { const a = k / 10 * Math.PI * 2, d = k % 2 ? ri : ro; return new THREE.Vector2(Math.sin(a) * d, Math.cos(a) * d); });
const shape = (ro, ri) => new THREE.Shape(outline(ro, ri));

/** Faceted star: every arm a ridge from the tip to a raised centre, front and back. Flat normals catch the light. */
function faceted(ro, ri, depth) {
  const p = outline(ro, ri), v = [];
  for (let i = 0; i < 10; i++) {
    const a = p[i], b = p[(i + 1) % 10];
    v.push(0, 0, depth, b.x, b.y, 0, a.x, a.y, 0);   // the outline runs clockwise seen from the front
    v.push(0, 0, -depth, a.x, a.y, 0, b.x, b.y, 0);
  }
  const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(v, 3)); g.computeVertexNormals(); return g;
}

/** B with volume: a wall of half-thickness `wall` round the outline, then the ridged faces up to the centre at `depth`.
 *  smooth: shared vertices (rounded, for fur); else flat facets. Faces are turned to point away from the centre. */
function thickStar(ro, ri, depth, wall, smooth) {
  const p = outline(ro, ri), pos = [0, 0, depth, 0, 0, -depth], idx = [];
  p.forEach(q => pos.push(q.x, q.y, wall)); p.forEach(q => pos.push(q.x, q.y, -wall));
  const P = i => 2 + (i % 10), Q = i => 12 + (i % 10);
  for (let i = 0; i < 10; i++) idx.push(0, P(i), P(i + 1), 1, Q(i), Q(i + 1), P(i), Q(i), Q(i + 1), P(i), Q(i + 1), P(i + 1));
  const v = k => new THREE.Vector3(pos[k * 3], pos[k * 3 + 1], pos[k * 3 + 2]);
  for (let t = 0; t < idx.length; t += 3) {
    const a = v(idx[t]), b = v(idx[t + 1]), c = v(idx[t + 2]), n = b.clone().sub(a).cross(c.clone().sub(a)), m = a.add(b).add(c);
    if (n.dot(m) < 0) [idx[t + 1], idx[t + 2]] = [idx[t + 2], idx[t + 1]];
  }
  let g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3)); g.setIndex(idx);
  if (!smooth) g = g.toNonIndexed();
  g.computeVertexNormals(); return g;
}
/** Thin bars along the given segments, merged: glass edges that stay visible on a phone (lines are 1 px). */
function bars(segs, rad) {
  return mergeGeometries(segs.map(([a, b]) => { const d = b.clone().sub(a), c = new THREE.CylinderGeometry(rad, rad, d.length(), 5, 1);
    c.applyQuaternion(new THREE.Quaternion().setFromUnitVectors(new THREE.Vector3(0, 1, 0), d.clone().normalize())); return c.translate(...a.clone().add(b).multiplyScalar(0.5).toArray()); }));
}
let NOISE = null;
const noise = () => { if (NOISE) return NOISE; const n = 64, d = new Uint8Array(n * n * 4); for (let i = 0; i < n * n; i++) { const v = Math.random() * 255; d.set([v, v, v, 255], i * 4); }
  NOISE = new THREE.DataTexture(d, n, n); NOISE.wrapS = NOISE.wrapT = THREE.RepeatWrapping; NOISE.magFilter = THREE.NearestFilter; NOISE.needsUpdate = true; return NOISE; };
/** Shell fur like the fluffballs: N copies pushed out along the normals, hairs cut from noise; roots darker (depth),
 *  lit with the village's night tint; `glow` is added when the star is on. */
function furStar(geo, N, len, density) {
  const src = geo.index ? geo.toNonIndexed() : geo, n = src.attributes.position.count, out = new THREE.BufferGeometry();
  for (const name of ["position", "normal"]) { const a = src.attributes[name], arr = new Float32Array(a.array.length * (N + 1)); for (let i = 0; i <= N; i++) arr.set(a.array, i * a.array.length); out.setAttribute(name, new THREE.BufferAttribute(arr, 3)); }
  const k = new Float32Array(n * (N + 1)); for (let i = 0; i <= N; i++) k.fill(i / N, i * n, (i + 1) * n); out.setAttribute("k", new THREE.BufferAttribute(k, 1));
  const mat = new THREE.ShaderMaterial({
    uniforms: { tex: { value: noise() }, len: { value: len }, den: { value: density }, col: { value: new THREE.Color() }, glow: { value: new THREE.Color() }, tint: furTint },
    vertexShader: "attribute float k; uniform float len; varying vec3 vP; varying vec3 vV; varying float vK; void main(){ vK = k; vP = position; vec4 mv = modelViewMatrix * vec4(position, 1.0); vV = mv.xyz; vec3 p = position + normal * len * k * (1.0 - 0.3 * k); gl_Position = projectionMatrix * modelViewMatrix * vec4(p, 1.0); }",
    fragmentShader: "uniform sampler2D tex; uniform float den; uniform vec3 col; uniform vec3 glow; uniform vec3 tint; varying vec3 vP; varying vec3 vV; varying float vK; void main(){ float h = texture2D(tex, (vP.xy + vP.z * vec2(0.7, -0.4)) * den).r; if (vK > 0.0 && h < vK) discard; vec3 n = normalize(cross(dFdx(vV), dFdy(vV))); float l = 0.42 + 0.7 * max(dot(n, normalize(vec3(-0.45, 0.75, 0.6))), 0.0); float ao = 0.55 + 0.45 * vK; gl_FragColor = vec4(col * mix(tint, vec3(1.0), 0.5) * l * ao + glow * (0.4 + 0.6 * vK), 1.0); }",
  });
  return [out, mat];
}

export function makeStar(kind = "now") {
  const g = new THREE.Group(), parts = [], lits = [];   // parts: [material, colour off, colour on, emissive on, emissive strength]
  const mesh = (geo, mat, pos) => { const m = new THREE.Mesh(geo, mat); if (pos) m.position.set(...pos); m.castShadow = true; g.add(m); return m; };
  // matte like the felt village: a firework flash must not blow a facet to white
  const std = (o, off, on, em, k) => { const { roughness, metalness, ...lam } = o; const m = new THREE.MeshLambertMaterial(lam); parts.push([m, new THREE.Color(off), new THREE.Color(on), new THREE.Color(em), k]); return m; };
  if (kind === "now") {
    const m = new THREE.MeshBasicMaterial({ color: "#6d6343" }); parts.push([m, new THREE.Color("#6d6343"), new THREE.Color("#f4c64e"), null, 0]);
    mesh(new THREE.ExtrudeGeometry(shape(R, r), { depth: 0.16, bevelEnabled: true, bevelThickness: 0.06, bevelSize: 0.05, bevelSegments: 2 }).translate(0, 0, -0.08), m);
  }
  if (kind === "a") {   // a puffy felt cushion, the village's own material, with a row of cream stitches round each face
    const body = std({ roughness: 0.9, metalness: 0 }, "#463b24", "#eab448", "#ffaa2a", 0.45);
    mesh(new THREE.ExtrudeGeometry(shape(0.6, 0.29), { depth: 0.06, bevelEnabled: true, bevelThickness: 0.2, bevelSize: 0.13, bevelSegments: 7, curveSegments: 4 }).translate(0, 0, -0.03), body);
    const st = std({ roughness: 0.8 }, "#8c8678", "#fff6dc", "#fff1c4", 0.9), pts = outline(0.6, 0.29), dot = new THREE.CapsuleGeometry(0.018, 0.05, 2, 6);
    for (const z of [0.22, -0.22]) for (let i = 0; i < 10; i++) {
      const a = pts[i], b = pts[(i + 1) % 10];
      for (let s = 0; s < 4; s++) { const u = (s + 0.5) / 4, m = mesh(dot, st, [a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u, z]); m.rotation.z = Math.atan2(b.y - a.y, b.x - a.x) + Math.PI / 2; m.castShadow = false; }
    }
    g.scale.setScalar(1.12);
  }
  if (kind === "b") {   // cut-glass gold: ten facets per side, a bead and a short spike into the tree top
    const gold = std({ roughness: 0.32, metalness: 0.45, flatShading: true }, "#433822", "#f2bb48", "#ffae30", 0.55);
    mesh(faceted(0.74, 0.32, 0.3), gold);
    const bead = std({ roughness: 0.25, metalness: 0.5 }, "#3e3320", "#eeb444", "#e0962a", 0.45);
    mesh(new THREE.SphereGeometry(0.13, 16, 10), bead, [0, -0.62, 0]);
    mesh(new THREE.ConeGeometry(0.07, 0.45, 10).rotateX(Math.PI), bead, [0, -0.9, 0]);
  }
  if (kind === "c") {   // a lantern: a frosted core that glows from inside, a gold rim, a bulb at every point
    const core = std({ roughness: 0.55, metalness: 0, flatShading: true }, "#4e4a3e", "#f6dc9e", "#ffbf50", 0.8);
    mesh(faceted(0.55, 0.25, 0.2), core);
    const rim = std({ roughness: 0.35, metalness: 0.5 }, "#3e3320", "#eeb444", "#d8942a", 0.45), p = outline(0.66, 0.3);
    const path = new THREE.CatmullRomCurve3(p.map(q => new THREE.Vector3(q.x, q.y, 0)), true, "catmullrom", 0.05);
    mesh(new THREE.TubeGeometry(path, 120, 0.045, 8, true), rim);
    const bulb = std({ roughness: 0.3 }, "#77705e", "#fff8e0", "#ffe7a0", 1.4), bg = new THREE.SphereGeometry(0.075, 12, 8);
    p.forEach((q, i) => { if (i % 2 === 0) mesh(bg, bulb, [q.x * 1.08, q.y * 1.08, 0]); });
    mesh(new THREE.SphereGeometry(0.11, 14, 8), rim, [0, -0.6, 0]);
    g.scale.setScalar(1.08);
  }
  if (kind === "bf") {   // golden fluff: a fat ridged star furred like the fluffballs, on a cream pompom
    const [sg, sm] = furStar(thickStar(0.7, 0.32, 0.4, 0.1, true), 26, 0.17, 5);
    const body = mesh(sg, sm); body.castShadow = false;
    const [pg, pm] = furStar(new THREE.SphereGeometry(0.14, 18, 12), 14, 0.06, 14); mesh(pg, pm, [0, -0.64, 0]).castShadow = false;
    const OFF = [new THREE.Color("#9c8a62"), new THREE.Color("#a49c8c")], ON = [new THREE.Color("#f7dc8e"), new THREE.Color("#fff4dc")], GLOW = [new THREE.Color("#ffa63a"), new THREE.Color("#ffd27a")];
    lits.push(k => [sm, pm].forEach((m, i) => { m.uniforms.col.value.copy(OFF[i]).lerp(ON[i], k); m.uniforms.glow.value.copy(GLOW[i]).multiplyScalar(0.03 + 0.32 * k); }));
    g.scale.setScalar(1.05);
  }
  if (kind === "bg") {   // glass: a clear ridged star with bright edges and a gold core that lights up inside it
    const D = 0.42, W = 0.09, ro = 0.76, ri = 0.34;
    const core = std({ flatShading: true }, "#3a2f1c", "#ffcf5a", "#ffae30", 1.1);
    mesh(thickStar(0.48, 0.21, 0.26, 0.06, false), core);
    const glass = new THREE.MeshPhongMaterial({ color: "#bcd4ff", specular: "#ffffff", shininess: 80, flatShading: true, transparent: true, opacity: 0.42, depthWrite: false, emissive: "#fff0c0", emissiveIntensity: 0 });
    mesh(thickStar(ro, ri, D, W, false), glass).castShadow = false;
    const p = outline(ro, ri), V = (q, z) => new THREE.Vector3(q.x, q.y, z), segs = [];
    p.forEach((q, i) => { const nx = p[(i + 1) % 10]; for (const z of [W, -W]) { segs.push([V(q, z), V(nx, z)]); segs.push([new THREE.Vector3(0, 0, Math.sign(z) * D), V(q, z)]); } if (i % 2 === 0) segs.push([V(q, W), V(q, -W)]); });
    const edge = std({}, "#5c5a52", "#fff3c4", "#ffe39a", 0.9);
    mesh(bars(segs, 0.019), edge).castShadow = false;
    const bead = new THREE.MeshPhongMaterial({ color: "#d8e8ff", specular: "#ffffff", shininess: 120, transparent: true, opacity: 0.45, depthWrite: false });
    mesh(new THREE.SphereGeometry(0.14, 20, 14), bead, [0, -0.66, 0]).castShadow = false;
    const cap = std({}, "#3e3320", "#eeb444", "#e0962a", 0.5);
    mesh(new THREE.SphereGeometry(0.06, 12, 8), cap, [0, -0.66, 0]);
    mesh(new THREE.ConeGeometry(0.05, 0.4, 10).rotateX(Math.PI), cap, [0, -0.93, 0]);
    lits.push(k => { glass.opacity = 0.42 + 0.08 * k; glass.color.set("#bcd4ff").lerp(new THREE.Color("#fff2cf"), k); glass.emissiveIntensity = 0.04 + 0.3 * k; });
  }
  if (kind === "b2" || kind === "b3") {   // B made to belong to the tree (operator 12-04): softer gold that is never a dark hole,
    // a little thickness at the rim, snow lying on the upper edges like the tree's own caps, and either a red felt bow
    // tied where it meets the tree (b2) or the star sitting down into the top tier, a size smaller (b3)
    const gold = std({ flatShading: true }, "#7a6a42", "#f6c552", "#ffae30", 0.5);
    mesh(thickStar(0.72, 0.31, 0.34, 0.07, false), gold);
    // snow, lit a little from within so it stays white like the tree's caps: a cap on the top point and a drift lying
    // on the upper edge of each side arm, half sunk into the gold (strips standing off the edge read as sticks)
    const snow = new THREE.MeshLambertMaterial({ color: "#fbf8f1", emissive: "#dfe6f5", emissiveIntensity: 0.35 }), p = outline(0.72, 0.31);
    const cap = mesh(new THREE.SphereGeometry(1, 16, 10, 0, Math.PI * 2, 0, Math.PI * 0.62), snow, [0, 0.56, 0]); cap.scale.set(0.085, 0.2, 0.13); cap.castShadow = false;
    for (const i of [1, 8]) {
      const a = p[i], b = p[(i + 1) % 10], ex = b.x - a.x, ey = b.y - a.y, L = Math.hypot(ex, ey);
      const m = mesh(new THREE.CapsuleGeometry(0.05, L * 0.55, 4, 10), snow, [(a.x + b.x) / 2, (a.y + b.y) / 2 + 0.012, 0]);
      m.rotation.z = Math.atan2(ey, ex) - Math.PI / 2; m.scale.set(0.9, 1, 2.3); m.castShadow = false;
    }
    lits.push(k => { snow.emissiveIntensity = 0.35 + 0.15 * k; });
    if (kind === "b2") {
      const red = std({}, "#5a2622", "#d24a3e", "#ff5a3a", 0.25);
      for (const sx of [-1, 1]) { const loop = mesh(new THREE.TorusGeometry(0.1, 0.04, 8, 18), red, [sx * 0.12, -0.56, 0.02]); loop.scale.set(1.2, 0.75, 0.7); loop.rotation.z = sx * 0.35;
        const tail = mesh(new THREE.BoxGeometry(0.07, 0.2, 0.03), red, [sx * 0.07, -0.72, 0.03]); tail.rotation.z = sx * 0.4; }
      mesh(new THREE.SphereGeometry(0.06, 12, 8), red, [0, -0.56, 0.04]);
    } else { g.scale.setScalar(0.88); g.userData.sink = 0.25; }
  }
  // dark still reads at night: a little of the warm emissive stays on (OFF), the lit glow keeps the facets' shading
  const OFF = 0.06;
  g.userData.lit = k => { for (const [m, off, on, em, s] of parts) { m.color.copy(off).lerp(on, k); if (em) { m.emissive.copy(em); m.emissiveIntensity = OFF + (s - OFF) * k; } } lits.forEach(f => f(k)); };
  g.userData.lit(0);
  return g;
}
