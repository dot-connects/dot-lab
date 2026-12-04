// The star on the tree top: the mochi star (operator 12-04, design/star4 option 1): a plump star with fully rounded tips
// that glows from inside in the cream of the tree's bulbs, held by a collar of five leaf lobes and a tuft of snow.
// Earlier mockups (felt, faceted gold, fluff, glass, lantern, snow-dusted) are in git history, design/star..star3.
// makeStar() -> a Group; group.userData.lit(k) sets it from dark (0, before 12-25 00:00) to lit (1).
import * as THREE from "three";

/** A closed outline smoothed by Chaikin corner cutting: sharp star tips become round, mochi-like. */
function chaikin(pts, n) {
  for (let it = 0; it < n; it++) {
    const out = [];
    pts.forEach((p, i) => { const q = pts[(i + 1) % pts.length]; out.push(p.clone().lerp(q, 0.25), p.clone().lerp(q, 0.75)); });
    pts = out;
  }
  return pts;
}

export function makeStar() {
  const g = new THREE.Group();
  const outline = [...Array(10)].map((_, k) => { const a = k / 10 * Math.PI * 2, d = k % 2 ? 0.36 : 0.78; return new THREE.Vector2(Math.sin(a) * d, Math.cos(a) * d); });
  const geo = new THREE.ExtrudeGeometry(new THREE.Shape(chaikin(outline, 3)), { depth: 0.08, bevelEnabled: true, bevelThickness: 0.17, bevelSize: 0.1, bevelSegments: 8, curveSegments: 4 }).translate(0, 0, -0.04);
  const body = new THREE.MeshLambertMaterial({ color: "#a89a7c", emissive: "#ffc27a" });
  const star = new THREE.Mesh(geo, body); star.castShadow = true; g.add(star);
  // the collar: five leaf lobes turned up under the star, the tree's own green, and a tuft of the tree's blue snow
  const leaf = new THREE.MeshLambertMaterial({ color: "#5fa07a" }), lobe = new THREE.SphereGeometry(1, 12, 8);
  for (let k = 0; k < 5; k++) {
    const a = k / 5 * Math.PI * 2 + 0.3, m = new THREE.Mesh(lobe, leaf);
    m.scale.set(0.13, 0.055, 0.24); m.position.set(Math.sin(a) * 0.17, -0.66, Math.cos(a) * 0.17); m.rotation.set(-0.55, a, 0, "YXZ"); g.add(m);
  }
  const tuft = new THREE.Mesh(new THREE.SphereGeometry(0.15, 12, 8), new THREE.MeshLambertMaterial({ color: "#dfe3f2" })); tuft.scale.set(1, 0.55, 1); tuft.position.y = -0.6; g.add(tuft);
  const OFF = new THREE.Color("#a89a7c"), ON = new THREE.Color("#fff1b8");
  g.userData.lit = k => { body.color.copy(OFF).lerp(ON, k); body.emissiveIntensity = 0.08 + 0.42 * k; };
  g.userData.lit(0);
  return g;
}
