// Santa alternates by the clock (D29): walks round the plaza (tap him = today's gift), then flies a reindeer sleigh
// (if I am sitting, a parachute gift lands beside me). One gift a day either way; the Worker keeps the count.
import * as THREE from "three";
import { makeTteok, animate, ramp, outlineMat } from "./tteok3d.js";

export const SANTA_PERIOD = 240;   // seconds: 2 min walking, 2 min flying, same phase for everyone (wall clock)
export const santaPhase = (nowMs = Date.now()) => ((nowMs / 1000) % SANTA_PERIOD) < SANTA_PERIOD / 2 ? "walk" : "fly";

export function makeSanta(scene) {
  const toon = c => new THREE.MeshToonMaterial({ color: c, gradientMap: ramp });
  // fur like everyone else and only a head taller than me: he was twice my size and hid the tree (review 3 #9)
  const walker = makeTteok({ color: "#c2463b", acc: ["hat", "beard"], belly: 1.1, h: 1.35, look: "fur", shells: 6 });
  const sack = new THREE.Mesh(new THREE.SphereGeometry(0.34, 14, 10).scale(1, 1.15, 1), toon("#b58a55")); sack.position.set(-0.5, 0.7, -0.32);
  sack.add(new THREE.Mesh(sack.geometry, outlineMat(0.016))); walker.body.add(sack); scene.add(walker.root);
  // fat invisible tap targets: a moving 1.8 m Santa is hard to hit with a thumb
  const hitMat = new THREE.MeshBasicMaterial({ visible: false });
  const walkHit = new THREE.Mesh(new THREE.SphereGeometry(1.5, 8, 6), hitMat); walkHit.position.y = 1; walker.root.add(walkHit);
  const sleigh = new THREE.Group(); scene.add(sleigh);
  const box = new THREE.Mesh(new THREE.BoxGeometry(1.8, 0.7, 1), toon("#c2463b")); box.add(new THREE.Mesh(box.geometry, outlineMat(0.03))); sleigh.add(box);
  const rider = makeTteok({ color: "#c2463b", acc: ["hat", "beard"], h: 1, look: "toon" }); rider.root.position.set(-0.2, 0.2, 0); rider.root.rotation.y = Math.PI / 2; sleigh.add(rider.root);
  const deer = [0, 1].map(i => { const d = makeTteok({ color: "#9a7350", acc: ["antlers"], h: 0.95, look: "toon" }); d.root.position.set(1.8 + i * 1.4, -0.1, 0); d.root.rotation.y = Math.PI / 2; sleigh.add(d.root); return d; });
  const skyHit = new THREE.Mesh(new THREE.SphereGeometry(3.5, 8, 6), hitMat); skyHit.position.x = 1.2; sleigh.add(skyHit);
  const gift = new THREE.Group(); gift.visible = false; scene.add(gift);
  const gb = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.5, 0.5), toon("#5b84c4")); gb.add(new THREE.Mesh(gb.geometry, outlineMat(0.02))); gift.add(gb);
  gift.add(new THREE.Mesh(new THREE.BoxGeometry(0.52, 0.52, 0.1), toon("#f4c64e")));
  const chute = new THREE.Mesh(new THREE.SphereGeometry(0.8, 14, 8, 0, 6.283, 0, 1.4), toon("#fbf9f4")); chute.position.y = 1.3; gift.add(chute);
  const st = { phase: "walk", dropping: false, landed: false, canGift: false, hop: -9 };
  const target = new THREE.Vector3();
  return {
    walker, sleigh, gift, st,
    /** canGift: today's gift is still unclaimed (from the Worker). me: my state. */
    update(dt, T, me, canGift) {
      st.phase = santaPhase(); st.canGift = canGift;
      walker.root.visible = st.phase === "walk"; sleigh.visible = st.phase === "fly";
      if (st.phase === "walk") {
        // tapped: he stops, turns to me and hops twice
        const k = T - st.hop, waving = k < 1.6;
        if (!waving) { st.walkT = (st.walkT || 0) + dt; }
        const s = (st.walkT || 0) * 0.12, r = 8.8; walker.root.position.set(Math.sin(s) * r, waving ? Math.abs(Math.sin(k * 7.8)) * 0.35 : 0, Math.cos(s) * r);
        if (waving) { const d = me.root.position; walker.root.rotation.y = Math.atan2(d.x - walker.root.position.x, d.z - walker.root.position.z); animate(walker, "stand", T); }
        else { walker.root.rotation.y = s + Math.PI / 2; animate(walker, "walk", T * 0.7); }
      } else {
        const s = T * 0.25; sleigh.position.set(Math.sin(s) * 16, 13 + Math.sin(T * 0.7), Math.cos(s) * 16); sleigh.rotation.y = s + Math.PI;
        deer.forEach((d, i) => animate(d, "walk", T * 1.4, i));
        if (canGift && me.sitting && !gift.visible && me.still > 8) { gift.visible = true; st.dropping = true; st.landed = false; gift.position.copy(sleigh.position); }
      }
      if (st.dropping) {
        target.copy(me.root.position).add(new THREE.Vector3(1.2, 0.3, 0.8));
        gift.position.lerp(target, Math.min(1, dt * 0.5)); gift.rotation.z = 0.15 * Math.sin(T * 2);
        if (gift.position.distanceTo(target) < 0.3) { st.dropping = false; st.landed = true; }
      }
      if (!canGift && gift.visible && !st.dropping) gift.visible = false;
    },
    /** What did this ray hit? "gift" (claim it), "walker" / "sleigh" (Santa, nothing to claim) or null. */
    hits(ray, T) {
      if (gift.visible && st.landed && ray.intersectObject(gift, true).length) { gift.visible = false; return "gift"; }
      if (walker.root.visible && ray.intersectObject(walkHit).length) { st.hop = T; return st.canGift ? "gift" : "walker"; }
      if (sleigh.visible && ray.intersectObject(skyHit).length) return "sleigh";
      return null;
    },
  };
}
