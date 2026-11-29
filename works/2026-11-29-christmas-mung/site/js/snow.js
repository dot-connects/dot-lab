// Snowballs (operator 2026-11-29): I throw where I tap; villagers and Santa flinch and sometimes throw back.
import * as THREE from "three";

export function makeSnow(scene, flake) {
  const geo = new THREE.SphereGeometry(0.13, 12, 8), mat = new THREE.MeshLambertMaterial({ color: "#ffffff", emissive: "#20242c" });
  const balls = [...Array(8)].map(() => { const m = new THREE.Mesh(geo, mat); m.visible = false; scene.add(m); return { m, t: 1, dur: 1, from: new THREE.Vector3(), to: new THREE.Vector3(), arc: 1, hit: null }; });
  // puffs where a ball lands
  const PN = 96, pg = new THREE.BufferGeometry(), pp = new Float32Array(PN * 3).fill(-500), pv = new Float32Array(PN * 3), pa = new Float32Array(PN).fill(9);
  pg.setAttribute("position", new THREE.BufferAttribute(pp, 3));
  const puffs = new THREE.Points(pg, new THREE.PointsMaterial({ color: "#ffffff", map: flake, size: 0.22, transparent: true, depthWrite: false }));
  puffs.frustumCulled = false; scene.add(puffs);
  let slot = 0;
  function splash(p) {
    for (let k = 0; k < 16; k++, slot = (slot + 1) % PN) {
      const d = new THREE.Vector3().randomDirection(); d.y = Math.abs(d.y) + 0.3;
      pp.set([p.x, p.y, p.z], slot * 3); pv.set([d.x * 2.2, d.y * 2.6, d.z * 2.2], slot * 3); pa[slot] = 0;
    }
  }
  return {
    /** A ball from `from` to `to`; onHit runs when it lands. Returns false if none is free. */
    throw(from, to, onHit) {
      const b = balls.find(x => x.t >= 1); if (!b) return false;
      const d = from.distanceTo(to);
      b.from.copy(from); b.to.copy(to); b.t = 0; b.dur = 0.35 + d * 0.045; b.arc = 0.4 + d * 0.12; b.hit = onHit; b.m.visible = true;
      return true;
    },
    update(dt) {
      for (const b of balls) {
        if (b.t >= 1) continue;
        b.t = Math.min(1, b.t + dt / b.dur);
        b.m.position.lerpVectors(b.from, b.to, b.t); b.m.position.y += Math.sin(b.t * Math.PI) * b.arc;
        if (b.t >= 1) { b.m.visible = false; splash(b.to); const f = b.hit; b.hit = null; f?.(); }
      }
      for (let i = 0; i < PN; i++) {
        if (pa[i] > 0.8) { if (pp[i * 3 + 1] > -400) pp[i * 3 + 1] = -500; continue; }
        pa[i] += dt; pv[i * 3 + 1] -= 9 * dt;
        pp[i * 3] += pv[i * 3] * dt; pp[i * 3 + 1] += pv[i * 3 + 1] * dt; pp[i * 3 + 2] += pv[i * 3 + 2] * dt;
      }
      pg.attributes.position.needsUpdate = true;
    },
  };
}
