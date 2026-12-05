// Me and the strangers. Strangers replay recent visitors' walks (ghost paths from the Worker) and otherwise wander,
// often to a campfire to sit. Each stranger has a fur body and a cheap toon body; only the nearest few wear fur.
import * as THREE from "three";
import { makeTteok, animate, disposeTteok } from "./tteok3d.js";
import { R, groundY, FIRES, LIMITS, START } from "./world.js";

// villagers come in many kinds (operator 2026-11-29): body colour x accessories x size
const ACCS = [[], ["beanie:#5b84c4"], ["glasses"], ["hat"], ["earmuffs:#e48fb0"], ["muffler:#3d7656"], ["ribbon"], ["bowtie:#c2463b"], ["flower:#e48fb0"],
  ["beanie:#c2463b", "glasses"], ["muffler:#e9b949"], ["earmuffs:#9fd0e8"], ["hat", "muffler:#5b84c4"], ["flower:#f6f0e4", "bowtie:#8a63c7"], ["beanie:#3d7656"],
  ["glasses", "muffler:#c2463b"], ["ribbon", "earmuffs:#fbf8f3"], ["bowtie:#3d7656"], ["beanie:#e9b949"], ["muffler:#8a63c7", "flower:#e9b949"]];
const BODY = ["#fbf9f4", "#f6e3e1", "#e2efe5", "#e1eaf5", "#f6eecf", "#ebe7e1", "#eedcc8", "#f1e4f2", "#fbf9f4", "#e8f1f3"];
export const SIT_AFTER = 3;          // seconds without input (D34)
const v = new THREE.Vector3();

export function randomSpot(nearPlaza = true) {
  const a = Math.random() * 6.283, r = nearPlaza && Math.random() < 0.6 ? 6 + Math.random() * 5 : 6 + Math.random() * (R - 9);
  return new THREE.Vector3(Math.sin(a) * r, 0, Math.cos(a) * r);
}
export const nearFire = (p, within = 9) => {
  let best = null, bd = within;
  for (const [x, z] of FIRES) { const d = Math.hypot(p.x - x, p.z - z); if (d < bd) { bd = d; best = [x, z]; } }
  return best;
};
export function faceTo(o, x, z, dt, k = 6) {
  const want = Math.atan2(x - o.position.x, z - o.position.z);
  let d = want - o.rotation.y; d = Math.atan2(Math.sin(d), Math.cos(d)); o.rotation.y += d * Math.min(1, dt * k);
}
/** Step `o` toward a.target; returns true on arrival. */
export function walk(o, a, dt, speed) {
  v.copy(a.target).sub(o.position); v.y = 0; const d = v.length();
  if (d < 0.1) { a.target = null; return true; }
  v.normalize().multiplyScalar(Math.min(d, speed * dt)); o.position.add(v);
  const r = Math.hypot(o.position.x, o.position.z);
  if (r < LIMITS.treeR) {   // pushed out by the tree: slide round it toward the target instead of grinding (review 2 #12)
    o.position.x *= LIMITS.treeR / r; o.position.z *= LIMITS.treeR / r;
    const ang = Math.atan2(o.position.x, o.position.z), want = Math.atan2(a.target.x, a.target.z);
    let d = want - ang; d = Math.atan2(Math.sin(d), Math.cos(d));
    const na = ang + Math.sign(d || 1) * Math.min(Math.abs(d), speed * dt / LIMITS.treeR);
    o.position.x = Math.sin(na) * LIMITS.treeR; o.position.z = Math.cos(na) * LIMITS.treeR;
  }
  if (r > R - 1.5) { o.position.x *= (R - 1.5) / r; o.position.z *= (R - 1.5) / r; }
  o.position.y = groundY(o.position.x, o.position.z);
  faceTo(o, a.target.x, a.target.z, dt);
  return false;
}
/** Nobody stands on anybody (operator 12-03, D56): if `p` is closer than `min` to `q` on the ground, p steps back to
 *  that distance (share 1), or both give way (share 0.5). Returns true when it had to. */
export function apart(p, q, min, share = 1) {
  let dx = p.x - q.x, dz = p.z - q.z, d = Math.hypot(dx, dz);
  if (d >= min) return false;
  if (d < 1e-3) { dx = Math.sin(p.x * 91 + q.z * 57); dz = Math.cos(p.x * 91 + q.z * 57); d = 1; }   // exactly on top: any way out
  const k = (min - d) / d * share; p.x += dx * k; p.z += dz * k;
  if (share < 1) { q.x -= dx * k; q.z -= dz * k; }
  return true;
}
export const CLEAR_ME = 1.35, CLEAR_EACH = 1.05;   // metres between centres: a body is about a metre wide
export const clampTarget = p => { const r = Math.hypot(p.x, p.z), k = Math.min(R - 2, Math.max(LIMITS.treeR, r)) / (r || 1); return new THREE.Vector3(p.x * k, 0, p.z * k); };

/** A little hop after a tap (t0 = when). Call after animate(). */
export const hop = (P, T, t0) => { const k = T - t0; if (k >= 0 && k < 0.7) P.body.position.y += Math.abs(Math.sin(k * 9)) * 0.25 * (1 - k / 0.7); };
export function makeMe(scene, shells) {
  const fur = makeTteok({ color: "#cfcac3", acc: ["scarf"], look: "fur", shells });
  fur.root.position.set(START[0], 0, START[1]); fur.root.rotation.y = Math.PI;
  scene.add(fur.root);
  const me = { P: fur, root: fur.root, target: null, still: 0, sitting: false, pose: "stand", sitStart: 0, path: [], lastRec: 0, hopT: 1.2 };
  me.goTo = p => { me.target = clampTarget(p); me.still = 0; me.sitting = false; };
  me.wake = () => { me.still = 0; me.sitting = false; };
  /** A new look (D61): the parts are rebuilt inside the same root, so the camera and bubbles keep following it. */
  me.setLook = cfg => { const n = makeTteok({ ...cfg, look: "fur", shells }); disposeTteok(me.root); me.root.clear(); me.root.add(...n.root.children); me.P = { ...n, root: me.root }; };
  me.update = (dt, T) => {
    if (me.target) {
      const d = me.root.position.distanceTo(me.target);
      me.pose = "walk"; if (walk(me.root, me, dt, d > 8 ? 4.8 : 2.4)) me.pose = "stand";   // a far tap: I run
    } else {
      me.still += dt;
      if (me.still > SIT_AFTER && !me.noSit) {
        if (!me.sitting) { me.sitting = true; me.sitStart = T; }
        me.pose = "sit"; const f = (!me.faceTree && nearFire(me.root.position)) || [0, 0]; faceTo(me.root, f[0], f[1], dt, 2);   // faceTree: the lighting
      }
    }
    animate(me.P, me.pose, T, 0); hop(me.P, T, me.hopT);
    // my walk, sampled every 0.5 s, becomes a ghost path for others (<= 60 points)
    if (T - me.lastRec > 0.5) { me.lastRec = T; const p = me.root.position; me.path.push([+p.x.toFixed(1), +p.z.toFixed(1), me.sitting ? 1 : 0]); if (me.path.length > 60) me.path.shift(); }
  };
  return me;
}

/** n strangers; fur on the `furN` nearest to `me`. ghosts: array of paths [[x, z, sit], ...] (may grow later). */
export function makeStrangers(scene, n, furN, me, shells) {
  const list = [];
  for (let i = 0; i < n; i++) {
    const cfg = { color: BODY[(i * 7) % BODY.length], acc: ACCS[i % ACCS.length], belly: 0.95 + (i % 4) * 0.06, head: 0.9 + (i % 3) * 0.06, h: 0.8 + (i % 5) * 0.07 };
    const fur = makeTteok({ ...cfg, look: "fur", shells }), toon = makeTteok({ ...cfg, look: "toon" });
    const root = new THREE.Group(); root.add(fur.root, toon.root); scene.add(root);
    root.position.copy(randomSpot());
    list.push({ root, fur, toon, hopT: -9, target: null, wait: Math.random() * 4, pose: "stand", ph: i * 1.3, speed: 0.9 + Math.random() * 0.5, path: null, pi: 0 });
  }
  let ghosts = [];
  const hidden = [];   // villagers making room for real people (D65): out of `list`, so no loop sees them
  const api = {
    list, furN,
    /** Hide or bring back villagers until `n` are hidden (never one I am talking to). */
    setHidden(n) {
      while (hidden.length < n) { const i = list.findLastIndex(s => !s.talk); if (i < 0) break; const s = list.splice(i, 1)[0]; s.root.visible = false; s.target = null; s.path = null; hidden.push(s); }
      while (hidden.length > n) { const s = hidden.pop(); s.root.visible = true; s.root.position.copy(randomSpot()); s.wait = 2; list.push(s); }
    },
    setGhosts(paths) { ghosts = (paths || []).filter(p => Array.isArray(p) && p.length > 1); },
    update(dt, T) {
      for (const s of list) {
        if (s.talk) { s.pose = "stand"; faceTo(s.root, me.root.position.x, me.root.position.z, dt); continue; }   // waits for me, facing me
        if (s.target) {
          s.pose = "walk";
          if (walk(s.root, s, dt, s.speed)) {
            if (s.path && s.pi < s.path.length) { const q = s.path[s.pi++]; s.target = clampTarget(new THREE.Vector3(q[0], 0, q[1])); if (q[2]) { s.target = null; s.wait = 6 + Math.random() * 10; s.pose = "sit"; s.path = null; } }
            else { s.path = null; s.wait = 3 + Math.random() * 6; s.pose = s.toFire ? "sit" : "stand"; if (s.toFire) faceTo(s.root, s.toFire[0], s.toFire[1], 1, 1); }
          }
        } else if ((s.wait -= dt) < 0) {
          if (ghosts.length && Math.random() < 0.6) {   // replay someone's walk, starting where it starts
            s.path = ghosts[Math.floor(Math.random() * ghosts.length)]; s.pi = 1; s.toFire = null;
            s.target = clampTarget(new THREE.Vector3(s.path[0][0], 0, s.path[0][1]));
          } else {
            s.toFire = Math.random() < 0.35 ? FIRES[Math.floor(Math.random() * FIRES.length)] : null;
            const fa = Math.random() * 6.283, fr = 1.3 + Math.random() * 0.7;   // a ring round the fire, never in the flame (review 5 A13)
            s.target = s.toFire ? new THREE.Vector3(s.toFire[0] + Math.sin(fa) * fr, 0, s.toFire[1] + Math.cos(fa) * fr) : randomSpot();
          }
        }
      }
      // room for everyone: a walk that would end on me ends beside me, whoever is on me steps back (the one I am talking
      // to keeps the distance the talk set), and two villagers on one spot give way to each other; one that is being
      // held off the last step of its walk has arrived
      const mp = me.root.position, settle = s => { if (s.target && Math.hypot(s.target.x - s.root.position.x, s.target.z - s.root.position.z) < CLEAR_EACH + 0.4) { s.target = null; s.path = null; s.wait = 3 + Math.random() * 6; s.pose = s.toFire ? "sit" : "stand"; } };
      for (let i = 0; i < list.length; i++) {
        const s = list[i], p = s.root.position;
        if (!s.talk) { if (s.target) apart(s.target, mp, CLEAR_ME + 0.2); if (apart(p, mp, CLEAR_ME)) settle(s); }
        for (let j = i + 1; j < list.length; j++) if (apart(p, list[j].root.position, CLEAR_EACH, 0.5)) { settle(s); settle(list[j]); list[j].root.position.y = groundY(list[j].root.position.x, list[j].root.position.z); }
        p.y = groundY(p.x, p.z);
      }
      // fur on the nearest few, toon on the rest
      const near = [...list].sort((a, b) => a.root.position.distanceToSquared(me.root.position) - b.root.position.distanceToSquared(me.root.position));
      near.forEach((s, i) => { const f = i < api.furN; s.fur.root.visible = f; s.toon.root.visible = !f; animate(f ? s.fur : s.toon, s.pose, T, s.ph); hop(f ? s.fur : s.toon, T, s.hopT); });
    },
  };
  return api;
}
