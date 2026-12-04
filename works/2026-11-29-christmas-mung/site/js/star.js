// The star on the tree top (operator 12-04: "much better, with depth, fits the village and the tree").
// makeStar(kind) -> a Group; group.userData.lit(k) sets it from dark (0, before 12-25 00:00) to lit (1).
//   now: the old flat extrusion       a: a stuffed felt cushion with stitches
//   b:   a cut-glass gold ornament (faceted, ridged arms) on a bead and spike
//   c:   a lantern: frosted faceted core inside a gold rim with ten bulbs
import * as THREE from "three";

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

export function makeStar(kind = "now") {
  const g = new THREE.Group(), parts = [];   // parts: [material, colour off, colour on, emissive on, emissive strength]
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
  // dark still reads at night: a little of the warm emissive stays on (OFF), the lit glow keeps the facets' shading
  const OFF = 0.06;
  g.userData.lit = k => { for (const [m, off, on, em, s] of parts) { m.color.copy(off).lerp(on, k); if (em) { m.emissive.copy(em); m.emissiveIntensity = OFF + (s - OFF) * k; } } };
  g.userData.lit(0);
  return g;
}
