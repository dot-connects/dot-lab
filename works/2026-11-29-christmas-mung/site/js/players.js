// Real people in the village (plan-live.md, D61-D65). Their own list, never inside strangers.list: villager code
// (names, welcome lines, snowball throw-back, the 23:50 gather) must not touch a real person.
// Each phone sends only where a person is going and whether they sit; this file walks them there.
import * as THREE from "three";
import { makeTteok, animate, disposeTteok } from "./tteok3d.js";
import { walk, hop, apart, CLEAR_ME, CLEAR_EACH } from "./people.js";
import { groundY } from "./world.js";
import { lookCfg } from "./looks.js";

export const DRAW_MAX = 24;
const BUILDS_PER_FRAME = 2, SNAP_M = 3;

export function makePlayers(scene, me, shells) {
  const byWho = new Map();   // who -> person { who, cc, mung, look, x, z, tx, tz, p, root?, fur?, toon?, hopT }
  const queue = [];          // people waiting for a body

  function build(q) {
    const cfg = lookCfg(q.look);
    if (q.root) { disposeTteok(q.root); scene.remove(q.root); }
    q.fur = makeTteok({ ...cfg, look: "fur", shells }); q.toon = makeTteok({ ...cfg, look: "toon" });
    q.root = new THREE.Group(); q.root.add(q.fur.root, q.toon.root); scene.add(q.root);
    q.root.position.set(q.x, groundY(q.x, q.z), q.z);
    q.target = q.tx == null ? null : new THREE.Vector3(q.tx, 0, q.tz);
  }
  function drop(q) { if (q.root) { disposeTteok(q.root); scene.remove(q.root); } const i = queue.indexOf(q); if (i >= 0) queue.splice(i, 1); byWho.delete(q.who); }
  function upsert(p) {
    let q = byWho.get(p.who);
    if (!q) { q = { hopT: -9, ph: Math.random() * 6 }; byWho.set(p.who, q); }
    const lookChanged = q.look && (q.look.c !== p.look?.c || q.look.a !== p.look?.a);
    Object.assign(q, p);
    if (!q.root || lookChanged) { if (!queue.includes(q)) queue.push(q); } else st(p);
  }
  /** Someone moved or sat: walk there; a jump of more than 3 m (a missed message) snaps. */
  function st(m) {
    const q = byWho.get(m.who); if (!q) return;
    Object.assign(q, { x: m.x, z: m.z, tx: m.tx, tz: m.tz, p: m.p });
    if (!q.root) return;
    const pos = q.root.position;
    if (Math.hypot(pos.x - m.x, pos.z - m.z) > SNAP_M) pos.set(m.x, groundY(m.x, m.z), m.z);
    q.target = m.tx == null ? (Math.hypot(pos.x - m.x, pos.z - m.z) > 0.3 ? new THREE.Vector3(m.x, 0, m.z) : null) : new THREE.Vector3(m.tx, 0, m.tz);
  }

  const api = {
    get: who => byWho.get(who),
    count: () => byWho.size,
    drawn: () => [...byWho.values()].filter(q => q.root),
    /** A snapshot is the whole room: anyone not in it is gone (a deploy restarts the room and sends no `left`). */
    sync(ps) { const keep = new Set(ps.map(p => p.who)); for (const q of [...byWho.values()]) if (!keep.has(q.who)) drop(q); ps.forEach(upsert); },
    upsert, st,
    look(m) { const q = byWho.get(m.who); if (q) upsert({ ...q, look: m.look }); },
    remove(who) { const q = byWho.get(who); if (q) drop(q); },
    clear() { for (const q of [...byWho.values()]) drop(q); },
    update(dt, T, furN) {
      // ponytail: the first 24 people get bodies and keep them; re-pick the nearest 24 if a room ever holds more
      for (let i = 0; i < BUILDS_PER_FRAME && queue.length; i++) { const q = queue.shift(); if (byWho.get(q.who) === q && (q.root || api.drawn().length < DRAW_MAX)) build(q); }
      const list = api.drawn(), mp = me.root.position;
      for (const q of list) {
        const pos = q.root.position;
        if (q.target) { const d = pos.distanceTo(q.target); q.pose = "walk"; if (walk(q.root, q, dt, d > 8 ? 4.8 : 2.4)) q.pose = q.p === "sit" ? "sit" : "stand"; }
        else q.pose = q.p === "sit" ? "sit" : "stand";
        apart(pos, mp, CLEAR_ME);
        pos.y = groundY(pos.x, pos.z);
      }
      for (let i = 0; i < list.length; i++) for (let j = i + 1; j < list.length; j++) apart(list[i].root.position, list[j].root.position, CLEAR_EACH, 0.5);
      list.sort((a, b) => a.root.position.distanceToSquared(mp) - b.root.position.distanceToSquared(mp))
        .forEach((q, i) => { const f = i < furN; q.fur.root.visible = f; q.toon.root.visible = !f; const P = f ? q.fur : q.toon; animate(P, q.pose, T, q.ph); hop(P, T, q.hopT); });
      return Math.min(furN, list.length);   // fur used, for the villagers' share
    },
  };
  return api;
}
