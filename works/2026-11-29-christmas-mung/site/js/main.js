// Snow Village Christmas: the loop. Tap to walk, 3 s still = sit and 멍; the shared tree grows with everyone's 멍 time.
import * as THREE from "three";
import { buildWorld, treeMetres, sizeTree, LIMITS, DISTRICTS, ME_VIEW, treeRadius } from "./world.js";
import { makeMe, makeStrangers, nearFire, hop, apart } from "./people.js";
import { makeSanta } from "./santa.js";
import { makeCreature, SPECS, setShells } from "./creatures.js";
import { furTint, canvasTex } from "./tteok3d.js";
import { FIRES } from "./world.js";
import { t, fmtHours, phrase, flag, LANG } from "./i18n.js";
import { makeOrnaments, openBag, showOrnament, uvOf, surface, el, open as openSheet, closeSheet, paintTile } from "./ornaments.js";
import { specFor } from "./fluffify.js";
const creatureSpec = c => specFor(c.kind, c, { id: "real", name: "" });
import * as net from "./net.js";
import * as sound from "./sound.js";
import { makeTalk } from "./talk.js";
import { makeChat } from "./chat.js";
import { makePlayers } from "./players.js";
import * as live from "./live.js";
import { COLOURS as LOOK_COLOURS, lookCfg, myLook, saveLook, LOOK_DEFAULT } from "./looks.js";
import { makeSnow } from "./snow.js";
import { shoot, share } from "./photo.js";
import { makeShow } from "./fireworks.js";
import { fromStr, startFor, sample, PALETTE } from "./ornstyle.js";
import { LINES, villager, fill, santaChat, santaHit, hitBack } from "./lines.js";

const Q = new URLSearchParams(location.search);
// page text in the visitor's language + README touch rule 2 (never rest at scroll top; the stage keeps its gestures)
document.title = t("title");
for (const el of document.querySelectorAll("[data-t]")) el.textContent = t(el.dataset.t);
document.getElementById("hint").textContent = t("hint");
setTimeout(() => { document.getElementById("hint").textContent = t("why"); }, 5000);
{
  const nudge = () => { if (scrollY < 1) scrollTo(0, 1); };
  addEventListener("load", nudge); addEventListener("scroll", nudge, { passive: true }); nudge();
  const st = document.getElementById("stage");
  for (const ev of ["touchstart", "touchmove"]) st.addEventListener(ev, e => e.preventDefault(), { passive: false });
  st.addEventListener("touchstart", nudge, { passive: true });
}
// ---------- quality (review 13-15): start cheap, step up once if the phone is clearly fast ----------
const quality = { hq: false, shadows: false, furN: 4, strangers: 18, shells: 8 };   // 18 villagers (operator 2026-11-29: more of them)
const DEV = /^(127\.0\.0\.1|localhost)$/.test(location.hostname);   // local-only shot controls: &treem=6.5 &cam=dist,height,lookY[,angle]
const DBG = { treeM: DEV ? +Q.get("treem") || 0 : 0, n: 0, cam: DEV && Q.get("cam") ? Q.get("cam").split(",").map(Number) : null, cam2: DEV && Q.get("cam2") ? Q.get("cam2").split(",").map(Number) : null };
const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: "high-performance" });
renderer.setPixelRatio(Math.min(devicePixelRatio, 1.5));
renderer.setSize(innerWidth, innerHeight);
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.outputColorSpace = THREE.SRGBColorSpace;
const stage = document.getElementById("stage");
stage.appendChild(renderer.domElement);
renderer.domElement.addEventListener("webglcontextlost", e => e.preventDefault());
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(50, innerWidth / innerHeight, 0.1, 400);
addEventListener("resize", () => { renderer.setSize(innerWidth, innerHeight); camera.aspect = innerWidth / innerHeight; camera.updateProjectionMatrix(); });
const hemi = new THREE.HemisphereLight(0xe4ecff, 0xc9b8a8, 1.5), sun = new THREE.DirectionalLight(0xffe9c9, 2.0);
sun.shadow.mapSize.set(1024, 1024);
Object.assign(sun.shadow.camera, { left: -14, right: 14, top: 14, bottom: -14, near: 1, far: 60 }); sun.shadow.bias = -0.0015;
scene.add(hemi, sun, sun.target);
setShells(6);

let W = buildWorld(scene, quality);
const me = makeMe(scene, quality.shells);
const strangers = makeStrangers(scene, quality.strangers, quality.furN - 1, me, quality.shells);
const santa = makeSanta(scene);
strangers.list.forEach((s, i) => { s.v = villager(i); });
const players = makePlayers(scene, me, quality.shells);   // real people (plan-live.md)
if (myLook()) me.setLook(lookCfg(myLook()));
const talk = makeTalk();

// creatures roaming 털뭉치 들판: the cast now, people's caught ones later (booth)
const FIELD = new THREE.Vector3(DISTRICTS[2].p[0], 0, DISTRICTS[2].p[1]);
const roam = [];
export function addCreature(spec, at) {
  const c = makeCreature(spec), o = c.object3d, lg = o.userData.lights;
  if (lg) o.remove(lg.hemi, lg.key, lg.key.target);
  o.scale.setScalar(2.4); o.position.copy(at || FIELD.clone().add(new THREE.Vector3((Math.random() - 0.5) * 8, 0, (Math.random() - 0.5) * 8)));
  const r = { c, o, spec, target: null, wait: Math.random() * 3 };
  scene.add(o); roam.push(r);
  if (roam.length > 8) { const old = roam.shift(); scene.remove(old.o); old.o.traverse(m => { m.geometry?.dispose(); }); }   // free the fur (review 2 #13)
  return r;
}
// a new fluff, mine or anyone's (operator 12-02 mockup 5 C): it pops out of a snow puff beside me, the villagers nearby
// say hello, the tree card shows the village's fluff count, then it roams back to the field like the rest
const PUFF_M = new THREE.MeshBasicMaterial({ color: "#ffffff", transparent: true, depthWrite: false });
const PUFF = [...Array(14)].map(() => { const m = new THREE.Mesh(new THREE.SphereGeometry(0.32, 10, 8), PUFF_M); m.visible = false; scene.add(m); return { m, d: new THREE.Vector3() }; });
const puffAt = new THREE.Vector3(); let puffT = -1;
function arrive(spec, n) {
  // just ahead of me as the camera sees it (a portrait screen is narrow: to the side is off-screen), out of the tree
  const p = me.root.position, fwd = new THREE.Vector3().subVectors(p, camera.position).setY(0).normalize(), side = Math.random() < 0.5 ? 0.9 : -0.9;
  const at = p.clone().addScaledVector(fwd, 2).add(new THREE.Vector3(fwd.z * side, 0, -fwd.x * side));
  if (Math.hypot(at.x, at.z) < LIMITS.treeR + 0.8) at.setLength(LIMITS.treeR + 0.8).setY(0);
  const r = addCreature(spec, at); r.born = T + 0.25; r.wait = 8; r.o.scale.setScalar(0.01);
  puffAt.copy(at); puffT = 0; PUFF.forEach(q => q.d.set(Math.random() - 0.5, Math.random() * 0.7 + 0.15, Math.random() - 0.5).normalize());
  sound.sfx("chime");
  // villagers on my screen say hello now; the two nearest of the rest come over to see it and say hello when they get there
  const by = strangers.list.map(s => [s, s.root.position.distanceTo(at)]).sort((a, b) => a[1] - b[1]);
  const seen = by.filter(([s]) => { const v = s.root.position.clone().setY(1).project(camera); return Math.abs(v.x) < 0.9 && Math.abs(v.y) < 0.9 && v.z < 1; }).slice(0, 3);
  seen.forEach(([s], i) => setTimeout(() => welcome(s), 700 + i * 450));
  by.filter(x => !seen.includes(x) && !x[0].talk).slice(0, 2).forEach(([s], i) => {
    const a = (i ? 1 : -1) * 0.9 + Math.atan2(camera.position.x - at.x, camera.position.z - at.z);
    s.path = null; s.toFire = null; s.wait = 0; s.pose = "stand"; s.target = new THREE.Vector3(at.x + Math.sin(a) * 1.8, 0, at.z + Math.cos(a) * 1.8); greeters.push({ s, at: s.target, until: T + 40 });
  });
  if (n) setTimeout(() => { const e = el("div", { className: "pill plus", textContent: t("fluffN", { n }) }); document.body.append(e); setTimeout(() => e.remove(), 2200); }, 1800);
}
const greeters = [];
const welcome = s => { s.hopT = T; talk.bubble(s.root, LINES.welcome[Math.floor(Math.random() * LINES.welcome.length)], { secs: 2.6, y: 1.2 }); };
function newPuff(dt) {
  for (let i = greeters.length - 1; i >= 0; i--) { const g = greeters[i]; if (g.s.target !== g.at || T > g.until) { if (T <= g.until && !g.s.talk) welcome(g.s); greeters.splice(i, 1); } }   // arrived (or went off)
  if (puffT < 0) return;
  const k = (puffT += dt) / 1.1;
  if (k >= 1) { puffT = -1; PUFF.forEach(q => q.m.visible = false); return; }
  PUFF.forEach(q => { q.m.visible = true; q.m.position.copy(puffAt).addScaledVector(q.d, 0.3 + 1.5 * Math.sqrt(k)); q.m.position.y += 0.3; q.m.scale.setScalar(0.7 + 1.3 * k); });
  PUFF_M.opacity = 0.95 * (1 - k) * (1 - k);
}
const mineCr = new Set(); let seenCr = -1;
for (const id of ["monggeul", "ppiyak", "nyangsom", "meongsom", "kkulkkul", "gomsom"]) addCreature(SPECS.find(s => s.id === id));

// ---------- soft blob shadows under everyone who moves (the phone tier has no shadow map, review 3 #5) ----------
const blobs = new THREE.InstancedMesh(new THREE.CircleGeometry(0.5, 20).rotateX(-Math.PI / 2),
  new THREE.MeshBasicMaterial({ color: "#4a5a7e", transparent: true, depthWrite: false, opacity: 0.3,
    map: canvasTex((g, n) => { const r = g.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2); r.addColorStop(0, "#fff"); r.addColorStop(0.6, "rgba(255,255,255,.6)"); r.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = r; g.fillRect(0, 0, n, n); }, 32) }), 40);
blobs.frustumCulled = false; blobs.renderOrder = -1; scene.add(blobs);
const blobM = new THREE.Matrix4(), blobS = new THREE.Vector3(), blobQ = new THREE.Quaternion(), blobP = new THREE.Vector3();
function placeBlobs() {
  let n = 0;
  const put = (o, r) => { if (!o.visible || n >= 40) return; blobP.set(o.position.x, o.position.y + 0.03, o.position.z); blobS.set(r, 1, r); blobs.setMatrixAt(n++, blobM.compose(blobP, blobQ, blobS)); };
  put(me.root, 1.3); for (const s of strangers.list) put(s.root, 1.15); for (const q of players.drawn()) put(q.root, 1.15); put(santa.walker.root, 1.7);
  for (const r of roam) put(r.o, 1.4);
  blobs.count = n; blobs.instanceMatrix.needsUpdate = true;
}

// ---------- sky: snow, stars, moon, fireworks ----------
const SN = 500, snowGeo = new THREE.BufferGeometry(), sp = new Float32Array(SN * 3);
for (let i = 0; i < SN; i++) { sp[i * 3] = (Math.random() - 0.5) * 30; sp[i * 3 + 1] = Math.random() * 14; sp[i * 3 + 2] = (Math.random() - 0.5) * 30; }
snowGeo.setAttribute("position", new THREE.BufferAttribute(sp, 3));
const flake = canvasTex((g, n) => { const r = g.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2); r.addColorStop(0, "#fff"); r.addColorStop(0.5, "rgba(255,255,255,.8)"); r.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = r; g.fillRect(0, 0, n, n); }, 32);
const snow = new THREE.Points(snowGeo, new THREE.PointsMaterial({ color: 0xffffff, map: flake, size: 0.16, transparent: true, opacity: 0.95, depthWrite: false })); scene.add(snow);   // soft round flakes (review 3 #11)
const starGeo = new THREE.BufferGeometry(), sv = [];
for (let i = 0; i < 900; i++) { const a = Math.random() * 6.283, e = 0.12 + Math.random() * 1.35, D = 160; sv.push(Math.cos(e) * Math.sin(a) * D, Math.sin(e) * D, Math.cos(e) * Math.cos(a) * D); }
starGeo.setAttribute("position", new THREE.Float32BufferAttribute(sv, 3));
const stars = new THREE.Points(starGeo, new THREE.PointsMaterial({ color: 0xffffff, size: 0.8, fog: false }));   // the night fog hid them scene.add(stars);
const moon = new THREE.Mesh(new THREE.SphereGeometry(4, 20, 14), new THREE.MeshBasicMaterial({ color: "#fff3cf", fog: false })); moon.position.set(-40, 70, -110); scene.add(moon);
const moonHalo = new THREE.Sprite(new THREE.SpriteMaterial({ map: flake, color: "#c9d4ff", transparent: true, opacity: 0.35, blending: THREE.AdditiveBlending, depthWrite: false, fog: false })); moonHalo.scale.setScalar(34); moon.add(moonHalo);
const bigStarGeo = new THREE.BufferGeometry(), bsv = [];
for (let i = 0; i < 40; i++) { const a = Math.random() * 6.283, e = 0.25 + Math.random() * 1.1, D = 150; bsv.push(Math.cos(e) * Math.sin(a) * D, Math.sin(e) * D, Math.cos(e) * Math.cos(a) * D); }
bigStarGeo.setAttribute("position", new THREE.Float32BufferAttribute(bsv, 3));
const bigStars = new THREE.Points(bigStarGeo, new THREE.PointsMaterial({ map: flake, color: "#fff6dc", size: 3.2, transparent: true, depthWrite: false, fog: false })); stars.add(bigStars);
const FW = 400, fwGeo = new THREE.BufferGeometry(), fwP = new Float32Array(FW * 3), fwV = new Float32Array(FW * 3), fwC = new Float32Array(FW * 3);
fwGeo.setAttribute("position", new THREE.BufferAttribute(fwP, 3)); fwGeo.setAttribute("color", new THREE.BufferAttribute(fwC, 3));
fwP.fill(-500);   // parked out of sight until a burst; additive, so faded (black) sparks vanish
const fireworks = new THREE.Points(fwGeo, new THREE.PointsMaterial({ size: 0.34, map: flake, vertexColors: true, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending })); fireworks.frustumCulled = false; scene.add(fireworks);   // round sparks (review 5 A5)
let fwNext = 0, fwSlot = 0;
function burst() {
  const c = new THREE.Color().setHSL(Math.random(), 0.8, 0.65), o = new THREE.Vector3((Math.random() - 0.5) * 24, 10 + Math.random() * 5, (Math.random() - 0.5) * 24);   // over the plaza, inside the usual view
  for (let k = 0; k < 80; k++, fwSlot = (fwSlot + 1) % FW) {
    const d = new THREE.Vector3().randomDirection().multiplyScalar(5 + Math.random() * 3);
    fwP.set([o.x, o.y, o.z], fwSlot * 3); fwV.set([d.x, d.y, d.z], fwSlot * 3); fwC.set([c.r, c.g, c.b], fwSlot * 3);
  }
}

// ---------- small life: footprints, chimney smoke, a light that flies to the tree each sitting minute (review 3 #11) ----------
const FP = 48, steps = new THREE.InstancedMesh(new THREE.CircleGeometry(0.07, 10).scale(1, 1.6, 1).rotateX(-Math.PI / 2),
  new THREE.MeshLambertMaterial({ color: "#ffffff", transparent: true, opacity: 0.6, depthWrite: false }), FP);   // lit like the snow, so night prints are not white
steps.frustumCulled = false; steps.count = 0; scene.add(steps);
const stepAge = new Float32Array(FP), stepCol = new THREE.Color(), stepFresh = new THREE.Color("#b9b2aa"), stepGone = new THREE.Color("#f4f3ef");
for (let i = 0; i < FP; i++) steps.setColorAt(i, stepGone);
let stepN = 0, stepSide = 1; const stepLast = new THREE.Vector3(0, -9, 0), stepM = new THREE.Matrix4(), stepQ = new THREE.Quaternion(), stepUp = new THREE.Vector3(0, 1, 0), stepS = new THREE.Vector3(1, 1, 1);
function footprints(dt) {
  const p = me.root.position;
  if (!me.sitting && p.distanceTo(stepLast) > 0.42) {
    const dir = Math.atan2(p.x - stepLast.x, p.z - stepLast.z); stepLast.copy(p); stepSide = -stepSide;
    const i = stepN++ % FP; stepAge[i] = 0; steps.count = Math.min(FP, stepN);
    stepQ.setFromAxisAngle(stepUp, dir);
    steps.setMatrixAt(i, stepM.compose(new THREE.Vector3(p.x + Math.cos(dir) * 0.1 * stepSide, p.y + 0.025, p.z - Math.sin(dir) * 0.1 * stepSide), stepQ, stepS));
    steps.instanceMatrix.needsUpdate = true;
  }
  for (let i = 0; i < steps.count; i++) { stepAge[i] += dt; steps.setColorAt(i, stepCol.copy(stepFresh).lerp(stepGone, Math.min(1, stepAge[i] / 14))); }
  if (steps.instanceColor) steps.instanceColor.needsUpdate = true;
}
const SMK = 5, smokeGeo = new THREE.BufferGeometry(), smokeP = new Float32Array(W.chimneys.length * SMK * 3), smokeAge = new Float32Array(W.chimneys.length * SMK);
for (let i = 0; i < smokeAge.length; i++) smokeAge[i] = Math.random() * 5;
smokeGeo.setAttribute("position", new THREE.BufferAttribute(smokeP, 3));
const smoke = new THREE.Points(smokeGeo, new THREE.PointsMaterial({ color: "#e9ecf2", map: flake, size: 1.5, transparent: true, opacity: 0.22, depthWrite: false })); smoke.frustumCulled = false; scene.add(smoke);   // soft puffs, not beads (review 4 #6)
function puff(dt) {
  W.chimneys.forEach((c, h) => {
    for (let k = 0; k < SMK; k++) {
      const i = h * SMK + k, a = (smokeAge[i] = (smokeAge[i] + dt) % 5);
      smokeP[i * 3] = c.x + Math.sin(a * 1.3 + i) * 0.12 * a + a * 0.18; smokeP[i * 3 + 1] = c.y + a * 0.55; smokeP[i * 3 + 2] = c.z + Math.cos(a + i) * 0.1 * a;
    }
  });
  smokeGeo.attributes.position.needsUpdate = true;
}
const mote = new THREE.Sprite(new THREE.SpriteMaterial({ map: flake, color: "#ffe9a8", transparent: true, blending: THREE.AdditiveBlending, depthWrite: false }));
mote.scale.setScalar(0.7); mote.visible = false; scene.add(mote);
let moteT = -1, moteFrom = new THREE.Vector3(), lastMinute = 0;
function flyMote(dt) {
  if (me.sitting) { const m = Math.floor((T - me.sitStart) / 60); if (m > lastMinute) { lastMinute = m; moteT = 0; moteFrom.copy(me.root.position).setY(me.root.position.y + 1.2); myMin++; net.store.set("mung.myMin", String(myMin)); } } else lastMinute = 0;
  if (moteT < 0) {
    if (me.sitting) { const f = ((T - me.sitStart) % 60) / 60; mote.visible = true; mote.position.copy(me.root.position).setY(me.root.position.y + 1.75 + 0.06 * Math.sin(T * 2)); mote.scale.setScalar(0.12 + 0.5 * f); }
    else mote.visible = false;
    return;
  }
  mote.scale.setScalar(0.62);
  moteT += dt / 2.6; const k = Math.min(1, moteT), to = W.star.getWorldPosition(tmp);
  mote.position.lerpVectors(moteFrom, to, k * k * (3 - 2 * k)); mote.position.y += Math.sin(k * Math.PI) * 3; mote.visible = true;
  if (k >= 1) { moteT = -1; treePulse = T; plusOne(); sound.sfx("chime"); }   // the minute lands: the tree answers (review 4 win 1)
}
let myMin = Number(net.store.get("mung.myMin") || 0), toldGift = false, treePulse = -9;
/** How much one more minute of 멍 grows the tree right now, in mm (the log curve: it shrinks as the total grows). */
const mmPerMin = () => Math.max(0.01, (treeMetres(S.totalHours + 1 / 60) - treeMetres(S.totalHours)) * 1000);
const fmtMm = mm => mm >= 10 ? Math.round(mm).toString() : mm >= 1 ? mm.toFixed(1) : mm.toFixed(2);
function plusOne() {
  const e = document.createElement("div"); e.className = "pill plus"; e.textContent = t("plusMine", { mm: fmtMm(mmPerMin()) }); document.body.append(e);
  setTimeout(() => e.remove(), 2200);
}
// growth A (operator 12-02: "1초에 빛 하나씩"): a pool of small lights, one a second while I sit, each to a point on the tree
const DRIFT = [...Array(6)].map(() => { const s = new THREE.Sprite(mote.material); s.visible = false; scene.add(s); return { s, t: -1, from: new THREE.Vector3(), to: new THREE.Vector3() }; });
let driftNext = 0;
function drift(dt) {
  if (me.sitting && T > driftNext && T - me.sitStart > 1) {
    driftNext = T + 1; const d = DRIFT.find(x => x.t < 0);
    if (d) { const p = me.root.position, a = Math.atan2(p.x, p.z) + (Math.random() - 0.5) * 1.2, y = (1.5 + Math.random() * 6) * W.tree.scale.y;
      d.t = 0; d.from.copy(p).setY(p.y + 1.3); d.to.set(Math.sin(a), 0, Math.cos(a)).multiplyScalar(treeRadius(y / W.tree.scale.y) * W.tree.scale.x * 0.8).setY(y); }
  }
  for (const d of DRIFT) {
    if (d.t < 0) continue; d.t += dt / 1.8; const k = Math.min(1, d.t);
    d.s.position.lerpVectors(d.from, d.to, k * k * (3 - 2 * k)); d.s.position.y += Math.sin(k * Math.PI) * 1.4; d.s.scale.setScalar(0.22 * Math.sin(Math.min(1, k * 1.3) * Math.PI) + 0.04); d.s.visible = true;
    if (k >= 1) { d.t = -1; d.s.visible = false; }
  }
}

const SPK = 12, sparkGeo = new THREE.BufferGeometry(), sparkP = new Float32Array(SPK * 4 * 3), sparkA = new Float32Array(SPK * 4);
for (let i = 0; i < sparkA.length; i++) sparkA[i] = Math.random() * 1.6;
sparkGeo.setAttribute("position", new THREE.BufferAttribute(sparkP, 3));
const sparks = new THREE.Points(sparkGeo, new THREE.PointsMaterial({ color: "#ffb060", map: flake, size: 0.16, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false })); sparks.frustumCulled = false; scene.add(sparks);
function crackle(dt) {   // embers rising off each fire (review 4 #3)
  FIRES.forEach(([x, z], f) => {
    for (let k = 0; k < SPK; k++) {
      const i = f * SPK + k, a = (sparkA[i] = (sparkA[i] + dt) % 1.6);
      sparkP[i * 3] = x + Math.sin(i * 3.1 + a * 2) * 0.25 * a; sparkP[i * 3 + 1] = 0.4 + a * 1.4; sparkP[i * 3 + 2] = z + Math.cos(i * 1.7 + a * 2) * 0.25 * a;
    }
  });
  sparkGeo.attributes.position.needsUpdate = true;
}
// a ring where I tap, and the first-seconds ring that says "this one is me" (review 4 #3 of part 3)
const ringMat = new THREE.MeshBasicMaterial({ color: "#6d625c", transparent: true, depthWrite: false });
const tapRing = new THREE.Mesh(new THREE.RingGeometry(0.36, 0.395, 40).rotateX(-Math.PI / 2), ringMat); tapRing.visible = false; scene.add(tapRing);
let tapT = -9;
const meRing = new THREE.Mesh(new THREE.RingGeometry(0.66, 0.695, 48).rotateX(-Math.PI / 2), new THREE.MeshBasicMaterial({ color: "#c2463b", transparent: true, depthWrite: false })); scene.add(meRing);
function rings() {
  const k = (T - tapT) / 0.5; tapRing.visible = k < 1; if (tapRing.visible) { tapRing.scale.setScalar(1 + k * 1.6); ringMat.opacity = 0.9 * (1 - k); }
  meRing.visible = T < 6; if (meRing.visible) { meRing.position.copy(me.root.position).setY(me.root.position.y + 0.04); meRing.scale.setScalar(1 + 0.12 * Math.sin(T * 5)); meRing.material.opacity = Math.min(1, (6 - T) / 1.5) * 0.85; }
}

// ---------- the visitor's own clock; ?now=12-24T23:59:40 moves it for a preview (D44) ----------
const NOW_OFF = (() => { const q = Q.get("now"); if (!q) return 0; const ms = Date.parse(/^\d{4}-/.test(q) ? q : `${new Date().getFullYear()}-${q}`); return isNaN(ms) ? 0 : ms - Date.now(); })();
const wall = () => new Date(Date.now() + NOW_OFF);
const LIGHT_AT = () => new Date(wall().getFullYear(), 11, 25).getTime();   // local 12-25 00:00
const hms = s => [Math.floor(s / 3600), Math.floor(s / 60) % 60, s % 60].map(v => String(v).padStart(2, "0")).join(":");
const toLight = () => Math.ceil((LIGHT_AT() - wall().getTime()) / 1000);   // seconds; <= 0 once lit
const isLit = () => { const n = wall(); return n.getMonth() === 11 && n.getDate() >= 25; };
/** Countdown, always to the second (operator 2026-11-30): days + h:m:s, "lighting in" on the 24th, then Merry Christmas. */
function dday() {
  const n = wall(); if (n.getMonth() !== 11) return "";
  const left = toLight(); if (left <= 0) return t("xmasDay");
  const d = Math.floor(left / 86400);
  return d >= 1 ? t("cd", { d, hms: hms(left % 86400) }) : t("cdDay", { hms: hms(left) });
}

// ---------- time of day (visitor's own clock, D26) ----------
function clock() {
  const now = wall(), h = now.getHours(), xmas = now.getMonth() === 11 && now.getDate() === 25;
  const forced = Q.get("t");
  return { night: forced ? forced === "night" : (h >= 19 || h < 6), xmas: forced ? forced === "xmas" : xmas };
}
let mode = null;
function applyTime(c) {
  const key = `${c.night}|${c.xmas}`; if (key === mode) return; mode = key;
  const night = c.night;
  // sky: a vertical gradient behind everything; fog fades the far island into its lower colour (review 3 #4, #6)
  const [skyTop, skyLow] = night ? ["#0f1830", "#2a3560"] : ["#8fb8e6", "#f3e7dc"];
  scene.background = canvasTex((g, n) => { const gr = g.createLinearGradient(0, 0, 0, n); gr.addColorStop(0, skyTop); gr.addColorStop(0.55, skyLow); gr.addColorStop(1, skyLow); g.fillStyle = gr; g.fillRect(0, 0, n, n); }, 128);
  scene.background.colorSpace = THREE.SRGBColorSpace;
  scene.fog = night ? new THREE.Fog("#1f2a4c", 30, 85) : new THREE.Fog("#eef0f4", 38, 100);
  hemi.color.set(night ? "#6f86c9" : "#e4ecff"); hemi.groundColor.set(night ? "#2a2f4a" : "#c9b8a8"); hemi.intensity = night ? 0.75 : 1.5;
  sun.intensity = night ? 0.55 : 2.0; sun.color.set(night ? "#a9bcff" : "#ffe9c9");
  furTint.value.setRGB(...(night ? [0.62, 0.68, 0.95] : [1, 1, 1]));
  W.treeMats.forEach(m => m.emissive?.set(night ? "#10301f" : "#000000"));
  W.sky.sea.color.set(night ? "#1d2748" : "#dfe9f6"); W.sky.hills.color.set(night ? "#232d52" : "#c5d3ea");
  stars.visible = moon.visible = night;
  Object.values(W.signs).forEach(m => m.material.color.set(night ? "#7d86a3" : "#ffffff"));
  const lit = night || c.xmas;
  W.windows.forEach(w => w.material.color.set(lit ? "#ffd77a" : "#d9e2ea"));
  W.nightOnly.visible = lit;
  W.twinkles.forEach(g => g.visible = true);   // bulbs stay on by day; at night they blink in turn
  fireworks.visible = c.xmas;
  smoke.material.color.set(night ? "#8f9cc0" : "#e9ecf2");
}

// ---------- state from the Worker ----------
const S = { totalHours: 0, live: 1, canGift: false, items: [], mine: [], ornaments: [] };
const orn = makeOrnaments(scene);
let canWas = false, grewTold = false; const seenH = Number(net.store.get("mung.lastH")) || 0;
net.onState(st => {
  const ornChanged = st.ornaments !== S.ornaments || st.mine !== S.mine;
  if (!grewTold && st.code && seenH) { grewTold = true; const d = treeMetres(st.totalHours) - seenH; if (d >= 0.01) setTimeout(() => toast(t("grew", { d: d.toFixed(2) }), 4000), 1500); }   // only once the server answered (review 5 A4)
  if (st.code && st.canGift && !canWas) setTimeout(() => toast(t("santaHas"), 4200), 5000);
  if (st.code) canWas = st.canGift;
  Object.assign(S, st);
  if (st.ghosts) strangers.setGhosts(st.ghosts);
  if (ornChanged) orn.set(S.ornaments || [], S.mine || []);
  $("bagN").textContent = S.items.length || "";
  // people's released creatures join the field (newest few), built on the client from the small colour spec
  if (st.creatures) {
    const top = Math.max(0, ...st.creatures.map(c => c.id || 0));
    if (seenCr < 0) st.creatures.slice(0, 4).forEach(c => { try { addCreature(creatureSpec(c)); } catch {} });   // the first load: the newest few, quietly
    else st.creatures.filter(c => c.id > seenCr && !mineCr.has(c.id)).slice(0, 2).forEach((c, i) => setTimeout(() => { try { arrive(creatureSpec(c), c.id); } catch {} }, i * 2500));
    seenCr = Math.max(seenCr, top);
  }
});
window.__onGrant = g => { toast(t("got", { name: t("orn." + g[0].shape) })); $("bagBtn").classList.add("pulse"); me.wake(); };

// ---------- input ----------
const ray = new THREE.Raycaster(), ndc = new THREE.Vector2();
let hanging = null, hangAng = 0;   // a finished draft waiting for a tap on the tree; hangAng = how far I have turned the tree (operator 12-02: hang it anywhere)
// gestures: a tap acts on release (so a pinch never walks); two fingers pinch-zoom, a mouse wheel zooms
const pts = new Map(), ZOOM = [0.7, 2.0];   // closer loses me, further costs draw calls (review 3 #3)
let zoom = innerWidth > innerHeight ? 1.0 : 1.4, pinch = null, press = null;   // start zoomed out: the whole plaza in view (operator 2026-11-30)
const setZoom = z => { zoom = Math.min(ZOOM[1], Math.max(ZOOM[0], z)); };
const spread = () => { const [a, b] = [...pts.values()]; return Math.hypot(a[0] - b[0], a[1] - b[1]) || 1; };
const cv = renderer.domElement;
cv.addEventListener("pointerdown", e => {
  if (window.__uiOpen) return;
  pts.set(e.pointerId, [e.clientX, e.clientY]);
  if (pts.size === 1) press = { x: e.clientX, y: e.clientY, lx: e.clientX, t: e.timeStamp };   // event time, so a long frame can't drop a tap (review 5 A9)
  else { press = null; if (pts.size === 2) pinch = { d: spread(), z: zoom }; }
});
cv.addEventListener("pointermove", e => {
  if (!pts.has(e.pointerId)) return;
  pts.set(e.pointerId, [e.clientX, e.clientY]);
  if (pinch && pts.size >= 2) setZoom(pinch.z * pinch.d / spread());
  else if (hanging && press && pts.size === 1) { hangAng -= (e.clientX - press.lx) * 0.009; press.lx = e.clientX; }   // hang mode: a sideways drag turns the tree
});
const lift_ = e => {
  pts.delete(e.pointerId); if (pts.size < 2) pinch = null;
  const p = press; press = null;
  if (e.type === "pointerup" && p && !pts.size && Math.hypot(e.clientX - p.x, e.clientY - p.y) < 14 && e.timeStamp - p.t < 700) tapAt(e.clientX, e.clientY);
};
cv.addEventListener("pointerup", lift_); cv.addEventListener("pointercancel", lift_);
cv.addEventListener("wheel", e => { e.preventDefault(); setZoom(zoom * Math.exp(e.deltaY * 0.0012)); }, { passive: false });
function tapAt(x, y) {
  if (window.__uiOpen) return;
  ndc.set(x / innerWidth * 2 - 1, -(y / innerHeight) * 2 + 1); ray.setFromCamera(ndc, camera);
  if (chat.open) { chat.close(); return; }   // first tap just puts the keyboard away
  if (snowMode) { throwAt(); return; }
  if (hanging) {
    const h = ray.intersectObject(W.tree, true)[0];
    if (!h) { const g = ray.intersectObject(W.ground)[0]; if (g) me.goTo(g.point); return; }   // a ground tap still walks (review 2 #8)
    const [sx, sy] = orn.scale(), { u, v } = uvOf(h.point, sx, sy), d = hanging; setHanging(null);
    const body = { item: d.item, u, v, phrase: d.phrase };
    if (/[1-9]/.test(d.pattern)) body.pattern = d.pattern;
    if (d.outline) body.outline = d.outline;
    net.placeOrnament(body).then(o => {
      net.store.del("mung.draft." + d.item); toast("🎄 " + phrase(d.phrase)); sound.sfx("jingle");
      const at = o && orn.popIn(o.id); if (at) { focus = { at, until: T + 2.6 }; hit = { at, t: 0, n: 0 }; }   // the payoff: fly to it (review 4 win 3), a warm halo behind it while it swings (D55)
    })
      .catch(err => { toast(err.message === "busy" ? "⏳" : "⚠ " + err.message); });
    return;
  }
  if (giftBox.visible && ray.intersectObject(giftBox, true).length) { openRecap(); return; }
  const sh = santa.hits(ray, T);
  if (sh === "walker") { approach("santa", santa); return; }
  if (sh === "sleigh") { talk.bubble(santa.sleigh, fill(LINES.santa.sky, { s: santa.landsIn() }), { secs: 4, y: 2.6 }); return; }
  const pp = near(players.drawn(), x => x.root.position, 0.5, 0.6);   // a person in front of the tree or booth wins the tap
  if (pp) { endMeet(); personCard(pp); return; }
  if (ray.intersectObject(W.machine, true).length) { openBooth(); return; }
  const o = orn.pick(ray);
  if (o) { showOrnament(o, new Set((S.mine || []).map(m => m.id))); return; }
  // strangers hop and say a line; creatures hop (review 4 win 4)
  const s2 = near(strangers.list, x => x.root.position, 0.5, 0.6);
  if (s2) { approach("villager", s2); return; }
  const r2 = near(roam, x => x.o.position, 0.8, 0.9);
  if (r2) { r2.c.setPose("hop"); r2.wait = 1.2; r2.target = null; return; }
  const h = ray.intersectObject(W.ground)[0];
  endMeet();
  if (h) { me.goTo(h.point); tapRing.position.copy(h.point).setY(h.point.y + 0.05); tapT = T; } else me.wake();
}
const near = (list, pos, up, r) => { let best = null, bd = 1e9; for (const x of list) { const c = tmp.copy(pos(x)); c.y += up; if (ray.ray.distanceSqToPoint(c) < r * r) { const d = c.distanceToSquared(ray.ray.origin); if (d < bd) { bd = d; best = x; } } } return best; };

// ---------- talking: walk up to Santa or a villager, then a dialogue card (operator 2026-11-29) ----------
let meet = null;   // { kind, who, until, re }
function approach(kind, who) {
  endMeet();
  meet = { kind, who, until: T + 15, re: -9 };
  if (kind === "santa") who.st.talk = true; else { who.talk = true; who.hopT = T; }   // they notice me and wait
}
function endMeet() {
  if (!meet) return; const m = meet; meet = null;
  if (m.kind === "santa") m.who.st.talk = false; else m.who.talk = false;
  talk.close();
}
const meetPos = m => m.kind === "santa" ? m.who.walker.root.position : m.who.root.position;
function walkToMeet() {
  if (!meet || talk.open) return;
  if (meet.kind === "santa" && santa.st.phase !== "walk") { endMeet(); return; }
  if (T > meet.until) { endMeet(); return; }
  const tp = meetPos(meet), p = me.root.position, d = Math.hypot(tp.x - p.x, tp.z - p.z);
  if (d < 2.1) {
    me.target = null; me.still = 0; me.root.rotation.y = Math.atan2(tp.x - p.x, tp.z - p.z);
    sound.sfx("talk"); meet.kind === "santa" ? santaTalk() : villagerTalk(meet.who);
  } else if (T - meet.re > 0.4) { meet.re = T; me.goTo(tmp.set(tp.x + (p.x - tp.x) / d * 1.6, 0, tp.z + (p.z - tp.z) / d * 1.6)); }
}
function villagerTalk(s) {
  const c = clock(), ctx = { night: c.night, xmas: c.xmas, hour: wall().getHours(), treeM: treeShown, hasMine: (S.mine || []).length > 0, newbie: myMin < 1,
    santaFlying: santa.st.phase === "fly", sitting: me.sitting, snow: snowMode };
  const say = () => { s.hopT = T; talk.show(s.v.name, s.v.line(ctx), [{ label: LINES.more, fn: say }, { label: LINES.bye, main: true, fn: endMeet }], endMeet); };
  say();
}
function santaTalk() {
  const L = LINES.santa, today = net.store.get("mung.giftDay") === net.localDate();
  santa.st.hop = T;
  const chatBtns = () => [{ label: LINES.more, fn: () => talk.show(L.name, santaChat(), chatBtns(), endMeet) }, { label: LINES.bye, main: !S.canGift, fn: endMeet }];
  if (S.canGift) talk.show(L.name, net.store.get("mung.giftDay") ? L.ready : L.first, [{ label: "🎁 " + L.take, main: true, fn: takeGift }, ...chatBtns()], endMeet);
  else talk.show(L.name, today ? L.done : (S.credited || 0) >= 60 && Date.now() - Number(net.store.get("mung.giftAt") || 0) < 4 * 3600e3 ? L.soon : L.needMung, chatBtns(), endMeet);   // 4 h between gifts (audit 12-02)
}
function takeGift() {
  const L = LINES.santa;
  net.claimGift().then(r => {
    if (!r) { talk.show(L.name, L.done, [{ label: LINES.bye, main: true, fn: endMeet }], endMeet); return; }
    net.store.set("mung.giftDay", net.localDate()); net.store.set("mung.giftAt", String(Date.now())); sound.sfx("jingle"); addDay("mung.santaDays"); santa.st.hop = T; burstAt(tmp.copy(santa.walker.root.position).setY(2.2), 24, 2);
    talk.show(L.name, L.got + "  🎁 " + t("orn." + r.shape), [{ label: t("bag"), main: true, fn: () => { endMeet(); openBagNow(); } }, { label: LINES.bye, fn: endMeet }], endMeet);
    $("bagBtn").classList.add("pulse");
  });
}
// a name chip over whoever I could talk to right now
let nearTag = null;
function findNear() {
  if (meet || hanging || snowMode) { nearTag = null; return; }
  const p = me.root.position; let best = null, bd = 3.6;
  for (const s of strangers.list) { const d = s.root.position.distanceTo(p); if (d < bd) { bd = d; best = { obj: s.root, y: 1.15, label: `${s.v.name} · ${LINES.talkTo}` }; } }
  if (santa.walker.root.visible && santa.walker.root.position.distanceTo(p) < 4.5) best = { obj: santa.walker.root, y: 1.85, label: `${LINES.santa.name} · ${LINES.talkTo}` };
  nearTag = best;
}

// ---------- snowball fight ----------
const balls = makeSnow(scene, flake);
let snowMode = false, snowCd = 0, snowAuto = 0;
function setSnow(on) {
  snowMode = on; $("snowBtn").classList.toggle("on", on);
  if (on) { setHanging(null); endMeet(); snowAuto = T + 3; }
  $("hangT").textContent = on ? t("snowPill") : t("hangPill"); $("hang").classList.toggle("on", on || !!hanging);
}
const headOf = o => new THREE.Vector3().copy(o.position).setY(o.position.y + 1.0);
function splatMe() {
  me.hopT = T; sound.sfx("thump"); const e = $("splat"); e.classList.add("on"); clearTimeout(splatMe.t); splatMe.t = setTimeout(() => e.classList.remove("on"), 60);
}
const SNOW_SCRIPT = { replies: [], auto: true };   // reel takes (tools/reelcap.mjs) script the replies: [throws back?, hits me?] per hit, and the village's own throws on/off
function throwBack(s, chance) {
  const r = SNOW_SCRIPT.replies.shift();
  if (r ? !r[0] : Math.random() > chance) return;
  setTimeout(() => { if (!snowMode) return; const miss = r ? !r[1] : Math.random() < 0.4; const to = headOf(me.root); if (miss) to.add(new THREE.Vector3((Math.random() - 0.5) * 3, -0.9, (Math.random() - 0.5) * 3)); s.hopT = T; balls.throw(headOf(s.root), to, miss ? () => sound.sfx("thump") : splatMe); }, 700 + Math.random() * 600);
}
function throwAt() {
  if (T < snowCd) return; snowCd = T + 0.4;
  let to = null, hit = null;
  const s2 = near(strangers.list, x => x.root.position, 0.5, 0.7);
  if (santa.walker.root.visible && santa.hits(ray, T)) { santa.st.hop = -9; to = headOf(santa.walker.root).setY(1.3); hit = () => { santa.st.hop = T; sound.sfx("thump"); talk.bubble(santa.walker.root, santaHit(), { secs: 2.5, y: 1.9 }); throwBack({ root: santa.walker.root, set hopT(v) {} }, 0.3); }; }
  else if (s2) { to = headOf(s2.root); hit = () => { s2.hopT = T; sound.sfx("thump"); if (Math.random() < 0.6) talk.bubble(s2.root, hitBack(), { secs: 2.5, y: 1.2 }); throwBack(s2, 0.55); }; }
  else { const r2 = near(roam, x => x.o.position, 0.8, 0.9); if (r2) { to = headOf(r2.o); hit = () => { r2.c.setPose("hop"); r2.wait = 1.2; sound.sfx("thump"); }; } }
  if (!to) { const g = ray.intersectObject(W.ground)[0]; to = g ? g.point.clone() : ray.ray.at(12, new THREE.Vector3()); hit = () => sound.sfx("thump"); }
  const p = me.root.position; me.root.rotation.y = Math.atan2(to.x - p.x, to.z - p.z); me.hopT = T; me.wake();
  balls.throw(headOf(me.root), to, hit); net.store.set("mung.balls", String(Number(net.store.get("mung.balls") || 0) + 1));
}
function snowLife() {   // in a fight the village joins in: now and then someone nearby throws at me
  if (!snowMode || !SNOW_SCRIPT.auto || T < snowAuto) return; snowAuto = T + 3 + Math.random() * 4;
  const p = me.root.position, c = strangers.list.filter(s => !s.talk && s.root.position.distanceTo(p) < 11);
  if (c.length) throwBack(c[Math.floor(Math.random() * c.length)], 1);
}

// ---------- keepsake photo ----------
function takePhoto() {
  endMeet(); setSnow(false);
  const p = me.root.position, out2 = new THREE.Vector3(p.x, 0, p.z); if (out2.lengthSq() < 1e-4) out2.set(0, 0, 1); out2.normalize();
  const side = new THREE.Vector3(-out2.z, 0, out2.x), th = W.tree.scale.y * 9.3;
  const card = shoot(renderer, scene, cam => {
    cam.position.copy(p).addScaledVector(out2, 5.2).addScaledVector(side, 1.3).setY(p.y + 1.7);
    const look = new THREE.Vector3(p.x, p.y + 1.1, p.z).lerp(new THREE.Vector3(0, th * 0.5, 0), 0.32);
    cam.lookAt(look); cam.updateMatrixWorld();
    me.root.rotation.y = Math.atan2(cam.position.x - p.x, cam.position.z - p.z); me.root.updateMatrixWorld(true);
    orn.face(cam); meRing.visible = tapRing.visible = false; ME_VIEW.value.copy(p).setY(p.y + 0.8).applyMatrix4(cam.matrixWorldInverse);   // only what stands between the lens and me dissolves
  }, { title: t("title"), line: myMin ? t("photoLine", { m: treeShown.toFixed(2), n: myMin }) : t("photoLine", { m: treeShown.toFixed(2), n: 0 }).split(" · ")[0], date: net.localDate().replace(/-/g, "."), url: "mung.dotconnects.kr · D:OT" });
  sound.sfx("chime");
  const img = el("img", { src: card.toDataURL("image/jpeg", 0.9), style: "width:100%;border-radius:12px;display:block" });
  openSheet([img, el("p", { className: "muted", textContent: t("photoHint"), style: "text-align:center;margin:8px 0 0" }), el("div", { className: "row" }, [
    el("button", { className: "btn", textContent: t("photoShare"), onclick: async () => { const r = await share(card, "snow-village.jpg"); if (typeof r === "string" && r.startsWith("blob:")) { const a = el("a", { href: r, download: "snow-village.jpg" }); document.body.append(a); a.click(); a.remove(); } } }),
    el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}

// ---------- HUD ----------
function $(id) { return document.getElementById(id); }
const treePill = $("tree"), mungPill = $("mung"), toastEl = $("toast");
function toast(msg, ms = 2600) { toastEl.textContent = msg; toastEl.classList.add("on"); clearTimeout(toast.t); if (ms) toast.t = setTimeout(() => toastEl.classList.remove("on"), ms); }
window.__toast = toast;
function addDay(key) { const d = new Set(JSON.parse(net.store.get(key) || "[]")); d.add(net.localDate()); net.store.set(key, JSON.stringify([...d].slice(-60))); }
addDay("mung.days");
const chat = makeChat({ talk, me, strangers, players, toast, now: () => T });
$("hangT").textContent = t("hangPill"); $("hangX").textContent = t("cancel");
const setHanging = d => { hanging = d; hangAng = 0; if (d && snowMode) setSnow(false); $("hangT").textContent = t("hangPill"); $("hang").classList.toggle("on", !!d); if (d) me.wake(); };
$("hangX").onclick = () => { if (snowMode) setSnow(false); else setHanging(null); };
$("snowBtn").onclick = () => setSnow(!snowMode);
$("photoBtn").onclick = takePhoto;
$("moreBtn").onclick = showMore;
// ---------- the ... menu (operator 12-02, mockup 3 A): a note to the maker, and who made this ----------
const LINKS = [["B", "#2f6fe4", "lkBlog", "lkBlogSub", "https://www.dotconnects.kr/"], ["IG", "#d6336c", "lkIg", null, "https://www.instagram.com/nerdai.lab/", "@nerdai.lab"],
  ["@", "#17202a", "lkTh", null, "https://www.threads.com/@nerdai.lab", "@nerdai.lab"], ["▶", "#c2410c", "lkGames", "lkGamesSub", "https://dot-connects.github.io/dot-lab/"]];
const menuRow = (icon, title, sub, onclick) => el("button", { className: "li", onclick }, [el("i", { textContent: icon }), el("div", {}, [el("b", { textContent: title }), el("small", { textContent: sub })])]);
function showMore() {
  if (window.__uiOpen) return;
  openSheet([el("h3", { textContent: t("menuTitle") }), menuRow("🎨", t("lookRow"), t("lookRowSub"), () => showLook(false)), menuRow("💌", t("fbRow"), t("fbRowSub"), showFeedback), menuRow("🙋", t("makerRow"), t("makerRowSub"), showMaker),
    el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}
function showFeedback() {
  let kind = 0;
  const chips = [0, 1, 2].map(k => el("button", { className: "chip" + (k ? "" : " on"), textContent: t("fbK" + k), onclick: () => { kind = k; chips.forEach((c, j) => c.classList.toggle("on", j === k)); } }));
  const ta = el("textarea", { className: "ta", maxLength: 300, placeholder: t("fbPh"), rows: 4 }), n = el("div", { className: "cnt", textContent: "0 / 300" });
  const send = el("button", { className: "btn", textContent: t("fbSend"), disabled: true });
  ta.oninput = () => { n.textContent = `${ta.value.length} / 300`; send.disabled = !ta.value.trim(); };
  send.onclick = async () => {
    send.disabled = true;
    try { await net.feedback(kind, ta.value.trim(), LANG); }
    catch (e) { send.disabled = false; toast(e.status === 429 ? t("fbBusy") : t("offline")); return; }
    openSheet([el("h3", { textContent: t("fbThanks"), style: "text-align:center" }), el("p", { textContent: t("fbThanks2"), style: "text-align:center;margin:4px 0" }),
      el("p", { className: "muted", textContent: t("fbThanks3"), style: "text-align:center;margin:0 0 6px" }), el("button", { className: "btn ghost wide", textContent: t("fbBack"), onclick: closeSheet })]);
  };
  openSheet([el("h3", { textContent: t("fbTitle") }), el("div", { className: "chips" }, chips), ta, n, el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet }), send])]);
}
function showMaker() {
  openSheet([el("div", { className: "maker" }, [el("div", { className: "lg", textContent: "D:OT" }), el("div", {}, [el("b", { textContent: "D:OT" }), el("div", { className: "muted", textContent: t("makerLine") })])]),
    ...LINKS.map(([ic, bg, k, sub, href, handle]) => el("a", { className: "lk", href, target: "_blank", rel: "noopener" }, [el("i", { textContent: ic, style: "background:" + bg }), el("div", {}, [el("b", { textContent: t(k) }), el("small", { textContent: sub ? t(sub) : handle })]), el("span", { textContent: "›" })])),
    el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}
// ---------- the growing tree, told (operator 12-02, mockup 3 A+B+C) ----------
// B: the tree card - the height to 4 places, ticking on between server answers at the rate of the people sitting now
treePill.innerHTML = '<span class="h"><b></b><span class="lv"></span></span><span class="bar"><i></i></span><small></small>';
const [tcNum, tcLive] = treePill.querySelectorAll(".h > *"), tcBar = treePill.querySelector(".bar i"), tcSmall = treePill.querySelector("small");
const hoursNow = () => S.totalHours + Math.min(30, (Date.now() - (S.at || Date.now())) / 1000) * (S.sitters?.length || 0) / 3600;
function treeCard() {
  const h = hoursNow(), m = treeMetres(h), lo = Math.floor(m * 2) / 2, next = lo + 0.5, need = (10 ** ((next - 4) / 3.2) - 1) - h;
  tcNum.textContent = "🎄 " + m.toFixed(4) + "m"; tcLive.textContent = t("treeLive", { n: liveN() });
  tcBar.style.width = ((m - lo) / 0.5 * 100).toFixed(1) + "%";
  const dd = banner.classList.contains("on") ? "" : dday();   // the last hour's banner already counts down: once is enough (audit 12-02)
  const txt = [dd, t("toNext", { m: next.toFixed(1), h: fmtHours(Math.max(0, need)) })].filter(Boolean).join(" · "); if (tcSmall.textContent !== txt) tcSmall.textContent = txt;
}
// B: a flag flies into the card for the people sitting right now, about one per person a minute
let flagNext = 4;
function flags() {
  const n = S.sitters?.length || 0; if (!n || T < flagNext || window.__uiOpen || document.hidden) return;
  flagNext = T + Math.max(2.5, 60 / n);
  const e = document.createElement("div"), x = Math.random() < 0.5 ? 8 + Math.random() * 25 : 62 + Math.random() * 25, y = 45 + Math.random() * 25;
  e.className = "pill flagfly"; e.textContent = flag(S.sitters[Math.floor(Math.random() * n)]) + " " + t("plusMin");
  e.style.left = x + "vw"; e.style.top = y + "vh"; e.style.setProperty("--dx", (50 - x - 10) + "vw"); e.style.setProperty("--dy", (6 - y) + "vh");
  document.body.append(e); setTimeout(() => e.remove(), 3300);
}
// C: tap the card - how the tree grew since it was planted, countries, my share
function showRecord() {
  if (window.__uiOpen) return;
  const H = S.history || [], pts = H.map(([d, tot]) => [d, treeMetres(tot / 3600)]); if (!pts.length) pts.push([net.localDate(), treeMetres(S.totalHours)]);
  if (pts.length < 2) pts.unshift(["", 4]);   // the first day: draw from the 4 m it was planted at
  const lo = Math.min(4, ...pts.map(p => p[1])), hi = Math.max(...pts.map(p => p[1])) + 0.05, X = i => pts.length < 2 ? 300 : i / (pts.length - 1) * 300, Y = v => 66 - (v - lo) / (hi - lo) * 58;
  const line = pts.map((p, i) => `${i ? "L" : "M"}${X(i).toFixed(1)} ${Y(p[1]).toFixed(1)}`).join(" ");
  const svg = `<svg viewBox="0 0 300 70" preserveAspectRatio="none" class="spark"><path d="${line} L300 70 L0 70Z" fill="#3d765622"/><path d="${line}" fill="none" stroke="#3d7656" stroke-width="3" vector-effect="non-scaling-stroke"/></svg>`;
  const today = pts.length > 1 ? pts.at(-1)[1] - pts.at(-2)[1] : pts.at(-1)[1] - 4, mineH = (S.credited || 0) / 3600, mineMm = (treeMetres(S.totalHours) - treeMetres(Math.max(0, S.totalHours - mineH))) * 1000;
  const g = el("div"); g.innerHTML = svg;
  openSheet([el("h3", { textContent: t("recTitle") }), g,
    el("div", { className: "spl" }, [el("span", { textContent: `${pts[0][0] ? pts[0][0].slice(5) : "🌱"} · ${pts[0][1].toFixed(2)}m` }), el("span", { textContent: `${t("recToday")} · ${treeMetres(S.totalHours).toFixed(2)}m` })]),
    el("p", { className: "big", textContent: t("recDay", { m: today.toFixed(2) }) }),
    menuRow("🌍", t("recNations", { n: S.nations || 1 }), "", null), menuRow("🪑", t("recMine", { n: Math.round((S.credited || 0) / 60) }), mineMm >= 0.01 ? t("recMineSub", { mm: fmtMm(mineMm) }) : "", null),
    el("div", { className: "row" }, [el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}
treePill.addEventListener("click", showRecord);
// C: the first visit only - three steps
function showIntro() {
  if (window.__uiOpen) return; net.store.set("mung.intro", "1"); $("hint").style.display = "none";
  openSheet([el("h3", { textContent: t("introTitle") }), el("div", { className: "steps" }, [["🪑", "intro1"], ["✨", "intro2"], ["🎄", "intro3"]].map(([i, k]) => el("div", {}, [el("b", { textContent: i }), el("span", { textContent: t(k) })]))),
    el("button", { className: "btn wide", textContent: t("introGo"), onclick: closeSheet })]);
}
// ---------- the live village (plan-live.md, D61-D65): real people walk, sit and react; solo when the socket is down ----------
const EMO = ["👋", "❤️", "☃️", "🎄"], ACC_ICON = ["🧣", "🧢", "🎧", "🎀", "🌸"];
const fl = cc => (cc ? flag(cc) : "");
let myWho = net.store.get("mung.who") || "", downT = 0, sent = { tx: null, tz: null, p: "", at: 0 };
function liveN() { return live.connected() ? Math.max(1, live.count()) : S.live; }
const syncHidden = () => strangers.setHidden(Math.min(players.count(), 12));   // a villager steps away for each person (D65)
function sendMe() {   // where I am going and whether I sit: only on a change, at most every 0.4 s
  if (!live.connected()) return;
  const p = me.root.position, tg = me.target, pose = me.sitting ? "sit" : "stand", now = performance.now();
  const moved = !!tg !== (sent.tx != null) || (tg && Math.hypot(tg.x - sent.tx, tg.z - sent.tz) > 1);
  if ((!moved && pose === sent.p) || now - sent.at < 400) return;
  sent = { tx: tg ? +tg.x.toFixed(2) : null, tz: tg ? +tg.z.toFixed(2) : null, p: pose, at: now };
  live.send({ t: "st", x: +p.x.toFixed(2), z: +p.z.toFixed(2), tx: sent.tx, tz: sent.tz, p: pose });
}
function personCard(q) {   // D63: flag + their 멍 + four reactions; no 1:1 chat
  q.hopT = T;
  const react = e => () => { live.send({ t: "emo", to: q.who, e }); me.hopT = T; talk.close(); };
  talk.show(`${fl(q.cc)} ${t("person")}`.trim(), t("personMung", { h: fmtHours((q.mung || 0) / 3600) }),
    [...EMO.map((x, e) => ({ label: x, main: !e, fn: react(e) })), { label: t("chatMute"), fn: () => { chat.mute(q.who); talk.close(); } }], () => {});
}
function showLook(first) {
  if (window.__uiOpen) return;
  const sel = { ...(myLook() || LOOK_DEFAULT) };
  const cs = LOOK_COLOURS.map((c, i) => el("button", { className: "chip sw", style: `background:${c}`, onclick: () => { sel.c = i; pick(); } }));
  const as = ACC_ICON.map((x, i) => el("button", { className: "chip", textContent: x, onclick: () => { sel.a = i; pick(); } }));
  function pick() { me.setLook(lookCfg(sel)); me.hopT = T; cs.forEach((b, i) => b.classList.toggle("on", i === sel.c)); as.forEach((b, i) => b.classList.toggle("on", i === sel.a)); }
  pick();
  openSheet([el("h3", { textContent: t("lookTitle") }), el("div", { className: "chips" }, cs), el("div", { className: "chips" }, as),
    el("button", { className: "btn wide", textContent: t("lookGo"), onclick: () => {
      saveLook(sel); closeSheet(); live.send({ t: "look", look: sel });
      if (first && !net.store.get("mung.intro")) setTimeout(showIntro, 700);
    } })]);
}
const liveHandlers = ({
  hello: () => { const p = me.root.position; sent.p = ""; return { t: "hi", look: myLook() || LOOK_DEFAULT, x: +p.x.toFixed(2), z: +p.z.toFixed(2), p: me.sitting ? "sit" : "stand" }; },
  onSnap: m => { clearTimeout(downT); myWho = m.you; chat.setMe(m.you); players.sync(m.ps); syncHidden(); net.setSlowPoll(true); sent.p = ""; },
  onJoin: m => { players.upsert(m.p); syncHidden(); },
  onLeft: m => { players.remove(m.who); syncHidden(); },
  onSt: m => players.st(m),
  onLook: m => players.look(m),
  onChat: m => chat.show(m.m),
  onEmo: m => {
    if (chat.muted(m.from)) return;
    const x = EMO[m.e] || "", who = m.from === myWho ? me : players.get(m.from);
    if (who?.root) { who.hopT = T; talk.bubble(who.root, x, { secs: 2.5, y: 1.2, mine: who === me }); }
    if (m.to === myWho) { toast(`${fl(m.cc)} ${x}`.trim(), 2600); me.hopT = T; }
  },
  onDown: () => { net.setSlowPoll(false); clearTimeout(downT); downT = setTimeout(() => { players.clear(); syncHidden(); }, 10000); },   // a short drop keeps people on screen
});

// D61: a look is picked before the first entry (old visitors see the picker once too), then the intro
if (!myLook()) setTimeout(() => showLook(true), 1400);
else if (!net.store.get("mung.intro")) setTimeout(showIntro, 2200);
for (const b of document.querySelectorAll("[data-a]")) b.setAttribute("aria-label", t(b.dataset.a));
function openBagNow() { $("bagBtn").classList.remove("pulse"); openBag(S.items || [], d => { setHanging(d); me.goTo(new THREE.Vector3(0, 0, 6.5)); }); }
$("bagBtn").onclick = openBagNow;
$("inviteBtn").onclick = async () => {
  const link = net.inviteLink(); if (!link) { toast(t("offline")); return; }
  try { if (navigator.share) await navigator.share({ title: t("title"), url: link }); else { await navigator.clipboard.writeText(link); toast(t("invited")); } }
  catch { try { await navigator.clipboard.writeText(link); toast(t("invited")); } catch { toast(link); } }
};
setTimeout(() => $("hint").style.opacity = 0, 9000);
$("scrim").onclick = closeSheet;
const SND = on => `<svg class="ico" viewBox="0 0 24 24"><path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4z"/>${on ? '<path d="M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11"/>' : '<path d="m16 9.5 5 5M21 9.5l-5 5"/>'}</svg>`;
$("snd").innerHTML = SND(false);
$("snd").onclick = () => { $("snd").classList.remove("nudge"); $("snd").innerHTML = SND(sound.toggle()); if (showT > 0 && showT < 30) sound.jingle(showT); };
// ---------- the fluff booth ----------
let paused = false;
const FLUFF = SPECS.filter(sp => sp.group === "fluff" || sp.group === "fluff2");
function randomOne() { arrive(FLUFF[Math.floor(Math.random() * FLUFF.length)]); }   // local only: no count
function openBooth() {
  const input = el("input", { type: "file", accept: "image/*", style: "display:none" });
  input.onchange = async () => {
    const f = input.files[0]; if (!f) return;
    closeSheet(); toast("⏳ " + t("booth"), 0); paused = true;   // stays until the cut is done (review 2 #18)
    try {
      const { catchFrom } = await import("./booth.js");
      const c = await catchFrom(f);
      if (c) { const sp = creatureSpec(c); net.releaseCreature(c).then(j => { if (j?.cid) { mineCr.add(j.cid); arrive(sp, j.cid); } else arrive(sp); }).catch(() => arrive(sp)); } else randomOne();
    } catch { randomOne(); } finally { paused = false; last = performance.now(); toastEl.classList.remove("on"); }
  };
  // operator 12-02 picked mockup 4 B: one real before/after pair first (the booth's own result for a Pexels tabby)
  const fig = (src, cap) => el("figure", {}, [el("img", { src: new URL("./" + src, import.meta.url).href, alt: cap }), el("figcaption", { textContent: cap })]);
  openSheet([el("h3", { textContent: "🧸 " + t("boothB") }), el("div", { className: "ba" }, [fig("ex-photo.jpg", t("capPhoto")), el("span", { textContent: "→" }), fig("ex-fluff.jpg", t("capFluff"))]),
    el("p", { className: "muted", textContent: t("boothNote") }), input,
    el("div", { className: "row" }, [
      el("button", { className: "btn", textContent: "📷 " + t("boothGo"), onclick: () => input.click() }),
      el("button", { className: "btn ghost", textContent: t("boothRandom"), onclick: () => { closeSheet(); randomOne(); } }),
      el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}

// ---------- 12-24 countdown and the 12-25 00:00 lighting (operator 2026-11-30, design/lighting.html, D44) ----------
let starOn = 0; const starLit = k => { starOn = k; W.star.userData.lit(k); };   // the lighting owns the star (star.js)
const bigNum = $("bignum"), banner = $("banner");
let lightT = -1, waveDone = false, gathered = false, carolSet = false, soonTold = false, sparkled = 0, pts0 = null;
function lighting(dt) {
  const left = toLight(), lit = isLit();
  // before: bulbs twinkle as always, only the star is dark
  if (!lit && lightT < 0) {
    starLit(0); W.halo.visible = false; orn.glow(0, 0);
    if (left <= 600 && !soonTold) { soonTold = true; toast(t("lightSoon"), 5000); }
    if (left <= 600 && !gathered) { gathered = true; strangers.list.forEach((s, i) => { if (s.talk) return; const a = i / strangers.list.length * 6.283; s.target = new THREE.Vector3(Math.sin(a) * (LIMITS.treeR + 1.6), 0, Math.cos(a) * (LIMITS.treeR + 1.6)); s.path = null; s.toFire = null; }); }
    me.faceTree = left <= 60;   // the last minute: I turn to the tree, and the camera settles low behind me
    if (left <= 15) focus = { until: T + 0.5, far: true, wave: 0 };
    const show = left <= 10 && left > 0; bigNum.classList.toggle("on", show);
    if (show && bigNum.textContent !== String(left)) { bigNum.textContent = left; sound.sfx("chime"); }
    if (left <= 30 && left > 1 && !carolSet) { carolSet = true; sound.finale((LIGHT_AT() - wall().getTime()) / 1000 - 1); }   // the carol's last note lands on the "1" (operator 12-04, B)
    banner.classList.toggle("on", left <= 3600 && left > 10); if (left <= 3600) banner.textContent = t("waiting", { n: liveN(), hms: hms(Math.max(0, left)) });
    return;
  }
  // the moment: live at 00:00, or the first visit on the 25th replays it once
  if (lightT < 0) {
    bigNum.classList.remove("on"); banner.classList.remove("on");
    if (!NOW_OFF && net.store.get("mung.litSeen") === String(wall().getFullYear())) {   // a ?now preview always replays and never marks the real one seen
    lightT = 99; waveDone = true; showT = 99; }
    else { lightT = 0; if (!NOW_OFF) net.store.set("mung.litSeen", String(wall().getFullYear())); pts0 = orn.points(); me.wake(); starLit(0); W.halo.visible = false; sound.hush(); sound.sfx("shimmer", 4); }   // a replay starts dark too
  }
  lightT += dt;
  const WAVE_S = 4, wave = waveDone ? 2 : lightT / WAVE_S, night = clock().night, th = W.tree.scale.y * 9.3;
  if (!waveDone) { me.faceTree = true;
    focus = { until: T + 0.5, far: true, wave, sky: showT >= 0 ? Math.min(1, showT / 2.5) : -1 };   // from my seat; the gaze climbs, then opens to the show
    // a golden spiral climbs the tree with the wave; ornaments pop as it passes
    if (wave < 1) for (let k = 0; k < 5; k++) { const y = 1.3 * W.tree.scale.y + wave * (th - 1.3 * W.tree.scale.y), a = wave * 6.283 * 3 + k * 1.2566, r = treeRadius(y / W.tree.scale.y) * W.tree.scale.x + 0.25; show.spark(Math.sin(a) * r, y, Math.cos(a) * r, k % 2 ? "#ffb52e" : "#ffd052", 0.45); }   // small and crisp: at 1.1 they piled into one white cloud (operator 12-03, D55)
    const [, sy] = orn.scale();
    while (pts0 && sparkled < Math.min(pts0.length, 80) && (pts0[sparkled].y / sy - 1.3) / 7 < wave) { const q = pts0[sparkled]; for (let k = 0; k < 4; k++) show.spark(q.x, q.y, q.z, "#ffd052", 0.4); sparkled++; }
    W.treeMats.forEach(m => m.emissive?.set(tmpC.set("#10301f").lerp(GLOW_PEAK, Math.min(1, wave) * (lightT < WAVE_S + 1.5 ? 1 : 0.5))));
    // the first rockets leave one flight (FL) before the star, so the first bursts open with it (reel v5, D53: "a firework already rising")
    if (lightT >= WAVE_S - FL && !SCRIPT.length) { frameFest(); SCRIPT = festival(); cue = 0; }
    if (showT < 0 && SCRIPT.length) runShow(lightT - WAVE_S);
    if (lightT >= WAVE_S && showT < 0) {   // the star: flash, rays, a ring of light along the snow
      starLit(1); W.halo.visible = true; treePulse = T; const sp = W.star.getWorldPosition(new THREE.Vector3());
      show.SHELL.peony(sp, ["#ffd66b", "#fff6d0"]); show.SHELL.glitter(sp); sound.sfx("boom"); sound.sfx("jingle");
      sound.jingle(0);
      $("flash").classList.add("on"); setTimeout(() => $("flash").classList.remove("on"), 120);
      lightRing.visible = true; ringT = 0; showT = 0;
    }
    if (lightT >= WAVE_S + 1.4 && !banner.dataset.done) { banner.dataset.done = 1; banner.textContent = t("litBanner", { n: liveN() }); banner.classList.add("on", "big"); setTimeout(() => banner.classList.remove("on", "big"), 7000); }
    if (lightT >= WAVE_S + 34) { waveDone = true; me.faceTree = false; }
  } else { starLit(1); W.halo.visible = true; W.treeMats.forEach(m => m.emissive?.set(night ? "#1c4a2c" : "#000000")); }
  orn.glow(wave, waveDone ? (night ? 0.6 : 0.2) : 1.1, W.halo.visible ? 1 : 0, T);
  sparkleA(dt, W.halo.visible && (night || !waveDone));
  rays.visible = W.halo.visible; if (rays.visible) { rays.position.copy(W.star.getWorldPosition(tmp2)); rays.material.rotation = T * 0.15; rays.material.opacity = (night ? 0.7 : 0.35) + 0.15 * Math.sin(T * 2); rays.scale.setScalar(W.tree.scale.y * 5.5); }
  if (ringT >= 0) { ringT += dt; const k = ringT / 2.2; lightRing.scale.setScalar(1 + k * 14); lightRing.material.opacity = Math.max(0, 0.9 * (1 - k)); if (k >= 1) { ringT = -1; lightRing.visible = false; } }
  // the show: 30 s like a fireworks festival, then a firework every couple of seconds for the rest of the 25th
  if (showT >= 0 && showT < 40) { showT += dt; runShow(showT, dt); }
  else if (waveDone && clock().xmas && T > fwNext) { fireAt(TYPES_DAY[Math.floor(Math.random() * TYPES_DAY.length)]); fwNext = T + 1.6 + Math.random() * 1.6; }
  show.update(dt); flashL.intensity *= Math.pow(0.02, dt);
}
// fireworks: a flash lights the snow for each burst; its boom arrives later by distance (D46)
const flashL = new THREE.PointLight("#ffffff", 0, 160, 0.6); scene.add(flashL);
const show = makeShow(scene, flake, (kind, at, color, k = 1) => {
  if (kind === "boom" && at) { flashL.color.set(color || "#ffffff"); flashL.position.copy(at); flashL.intensity = Math.max(flashL.intensity, 8 * k); }
  sound.sfx(kind, at ? camera.position.distanceTo(at) / 340 : 0);
}), TYPES_DAY = ["peony", "chrys", "willow", "ring", "palm", "crossette", "glitter", "double"];
const GLOW_PEAK = new THREE.Color("#3f8a56"), tmpC = new THREE.Color();
let showT = -1, ringT = -1, cue = 0, SCRIPT = [];
const rays = new THREE.Sprite(new THREE.SpriteMaterial({ map: canvasTex((g, n) => { g.translate(n / 2, n / 2); for (let k = 0; k < 16; k++) { g.rotate(Math.PI / 8); const gr = g.createLinearGradient(0, 0, 0, -n / 2); gr.addColorStop(0, "rgba(255,230,160,.9)"); gr.addColorStop(1, "rgba(255,230,160,0)"); g.fillStyle = gr; g.beginPath(); g.moveTo(-n * (k % 2 ? 0.012 : 0.025), 0); g.lineTo(0, -n / 2); g.lineTo(n * (k % 2 ? 0.012 : 0.025), 0); g.fill(); } }, 256), transparent: true, blending: THREE.AdditiveBlending, depthWrite: false }));
rays.visible = false; scene.add(rays);
const lightRing = new THREE.Mesh(new THREE.RingGeometry(0.9, 1.25, 64).rotateX(-Math.PI / 2), new THREE.MeshBasicMaterial({ color: "#ffd98a", transparent: true, blending: THREE.AdditiveBlending, depthWrite: false }));
lightRing.position.y = 0.06; lightRing.visible = false; scene.add(lightRing);
/** A shell over the hills behind the tree, as seen from where I am. */
function fireAt(type, lateral = (Math.random() - 0.5) * 36, depth = 30 + Math.random() * 15, h = 20 + Math.random() * 14) {
  const p = me.root.position, back = tmp2.set(-p.x, 0, -p.z); if (back.lengthSq() < 1e-4) back.set(0, 0, -1); back.normalize();
  const side = new THREE.Vector3(-back.z, 0, back.x), at = back.clone().multiplyScalar(depth).addScaledVector(side, lateral).setY(h);
  show.launch(at, type, side);
}
// ---------- the 30 s show: the Seoul fireworks festival on a Jingle Bells chorus (D46, design/lighting2.html) ----------
// Laid out in the mockup's world (tree at 0, me 36 m in front, metres), turned along my line of sight and scaled by my
// distance, so from any seat the screen looks like the approved mockup. The tree stands where Wonhyo bridge would.
const FX = { side: new THREE.Vector3(1, 0, 0), back: new THREE.Vector3(0, 0, -1), f: 1 };
function frameFest() {
  const p = me.root.position; FX.back.set(-p.x, 0, -p.z); if (FX.back.lengthSq() < 1e-4) FX.back.set(0, 0, -1); FX.back.normalize();
  FX.side.set(-FX.back.z, 0, FX.back.x); FX.f = (Math.hypot(p.x, p.z) + 6.5) / 36;
}
const wpt = (x, y, z) => new THREE.Vector3().addScaledVector(FX.side, x * FX.f).addScaledVector(FX.back, -z * FX.f).setY(y * FX.f);
const FRONT = 15, DEPTH = 12, FL = 1.0, LAYER = { low: [9, 2.4], mid: [19, 3.3], high: [30, 4.0] }, bt = sound.bt;   // FL = rocket flight: bursts land on the beat
const fpos = (lat, layer, jit = 1) => wpt(lat * FRONT + (Math.random() - 0.5) * 2 * jit, LAYER[layer][0] + (Math.random() - 0.5) * 3 * jit, -DEPTH - Math.random() * 8 * jit);
const shot = (type, lat, layer = "mid", jit = 0.3, k = LAYER[layer][1]) => show.launch(fpos(lat, layer, jit), type, FX.side, k * FX.f, FL);
const pair = (type, lat, layer = "mid", k = 1.9) => { shot(type, -lat, layer, 0.1, k); shot(type, lat, layer, 0.1, k); };
const row = (types, n, layer, k) => { for (let i = 0; i < n; i++) shot(typeof types === "string" ? types : types[i % types.length], n === 1 ? 0 : -0.9 + 1.8 * i / (n - 1), layer, 0.3, k); };
const towers = dur => { for (const x of [-10, 10]) for (const y of [1, 4, 7, 10, 13]) show.fountain(wpt(x, y, -3), y % 2 ? "#ffd98a" : "#fff4dc", dur, 1.3 * FX.f); };
const mines = (n, c = "#ffcf4a") => { for (let i = 0; i < n; i++) show.mine(fpos(-0.9 + 1.8 * i / Math.max(1, n - 1), "low", 0.2).setY(0), c, 1.6 * FX.f); };
const treeFalls = dur => {   // Niagara poured from the real tree's tiers, on the side facing me
  const sx = W.tree.scale.x, sy = W.tree.scale.y, th = sy * 9.3, k = Math.max(0.5, th / 18.6);
  for (let i = 0; i < 6; i++) { const y = th * (0.14 + i * 0.13), r = treeRadius(y / sy) * sx + 0.2;
    for (let j = 0; j < 8; j++) { const a = -1.25 + j / 7 * 2.5; show.fountain(FX.side.clone().multiplyScalar(Math.sin(a) * r).addScaledVector(FX.back, -Math.cos(a) * r).setY(y), j % 2 ? "#ffd98a" : "#fff4dc", dur, k, true); } }
};
const TEXT_PTS = (() => { const c = document.createElement("canvas"); c.width = 200; c.height = 92; const g = c.getContext("2d"); g.fillStyle = "#fff"; g.font = "900 40px Arial Black, Arial, sans-serif"; g.textAlign = "center"; g.fillText("MERRY", 100, 40); g.fillText("XMAS", 100, 86); const d = g.getImageData(0, 0, 200, 92).data, p = []; for (let y = 0; y < 92; y += 3) for (let x = 0; x < 200; x += 3) if (d[(y * 200 + x) * 4 + 3] > 128) p.push([(x - 100) * 0.16, (46 - y) * 0.16]); return p; })();
/** My first ornament's own strokes (any hung one if I have none) as firework points, in their own colours. */
function ornPts() {
  const o = S.mine?.at(-1) || S.ornaments?.[0];
  let p = o?.pattern && /[1-9]/.test(o.pattern) ? fromStr(o.pattern) : null; if (!p) { const [key, c] = startFor(o?.shape); p = sample(key, c); }
  let n = 0; for (let i = 0; i < 4096; i++) if (p[i]) n++;
  const step = Math.max(1, Math.ceil(Math.sqrt(n / 260))), out = [], col = new THREE.Color(), white = new THREE.Color("#ffffff");
  for (let y = 0; y < 64; y += step) for (let x = 0; x < 64; x += step) { const c = p[y * 64 + x]; if (c) out.push([(x - 32) * 0.42, (32 - y) * 0.42, "#" + col.set(PALETTE[c]).lerp(white, 0.3).getHexString()]); }
  return out;
}
const picture = (pts, c, k, lat = 0, h = 22) => { const p = wpt(lat * FRONT, h, -DEPTH - 2); show.comet(p.clone().setY(0), new THREE.Vector3(0, 1, 0), "#fff2c0", FX.f, h * FX.f / FL * 0.95); return () => show.shape(p, pts, FX.side, c, k * FX.f, 3.2); };
/** Cues [seconds after the star, fn]; a shell is launched FL before its beat so it bursts on the note. */
function festival() {
  const c = [], burst = (b, f) => c.push([bt(b) - FL, f]), now = (b, f) => c.push([bt(b), f]);
  c.push([-FL, () => row("peony", 3, "high")]);   // these open in the same moment as the star
  // 1 (bars 1-2) jingle bells, jingle bells: the whole front row on each note
  burst(0, () => row("strobe", 5, "mid")); burst(1, () => row("peony", 5, "mid")); burst(2, () => row("kamuro", 3, "high"));
  burst(4, () => pair("cross", 0.6, "mid", 3)); burst(5, () => pair("cross", 0.3, "mid", 3)); burst(6, () => shot("psyche", 0, "high"));
  // 2 (bars 3-4) jingle all the way: a chain, a mirrored crown pair, towers either side of the tree
  [-0.75, -0.25, 0.25, 0.75].forEach((lat, i) => burst([8, 9, 10, 11.5][i], () => shot("chrys", lat, "mid")));
  burst(12, () => pair("saturn", 0.55, "mid", 2)); now(12, () => { towers(3.5); mines(5); });
  burst(14, () => row("glitter", 3, "high"));
  // 3 (bars 5-8) oh what fun it is to ride: rainbow, psyche, the chain back, MERRY XMAS on "hey!"
  burst(16, () => shot("rainbow", 0, "mid", 0, 2.2)); burst(17, () => shot("psyche", -0.6, "high")); burst(18, () => shot("psyche", 0.6, "high")); burst(19.5, () => row("strobe", 3, "mid"));
  [20, 21, 22, 23, 23.5].forEach((b, i) => burst(b, () => shot("change", 0.8 - i * 0.4, "mid")));
  burst(24, () => pair("star", 0.55)); now(25, () => mines(3, "#4fc3ff")); burst(26, () => pair("heart", 0.5)); now(27, () => mines(3, "#ff5fc8"));
  burst(28, () => pair("ring", 0.5, "high", 3)); let tx; c.push([bt(30) - FL, () => { tx = picture(TEXT_PTS, "#fff2c0", 3.2, 0, 32); }]); now(30, () => tx?.());
  // 4 (bars 9-11) mirrored shapes on every note
  [["heart", 32], ["star", 33], ["snowflake", 34], ["tree", 36], ["heart", 37], ["snowflake", 38]].forEach(([ty, b]) => burst(b, () => pair(ty, 0.55)));
  [-0.75, -0.25, 0.25, 0.75].forEach((lat, i) => burst([40, 41, 42, 43.5][i], () => shot(i % 2 ? "glitter" : "kamuro", lat, "high")));
  // 5 (bars 12-14) my ornament in the sky, then the tree pours Niagara and a silver one crosses the sky
  let mo; c.push([bt(44) - FL, () => { mo = picture(ornPts(), "#ff9ad8", 2.6, 0, 29); }]); now(44, () => { mo?.(); show.SHELL.glitterCore(wpt(0, 29, -DEPTH - 2)); });
  now(48, () => { treeFalls(6); show.niagara(wpt(-22, 31, -DEPTH), wpt(22, 31, -DEPTH), 44, "#f4f6ff", 6, 1.5 * FX.f); });
  [48, 50, 52, 54].forEach((b, i) => burst(b, () => pair(i % 2 ? "palm" : "willow", 0.7, "high", 3)));
  // 6 (bars 15-16) finale: everything on every beat, all on the last note, a gold curtain over the sky
  [56, 57, 58, 59].forEach(b => burst(b, () => { row(["peony", "change", "double", "crossette", "glitter"], 5, "mid"); row(["strobe", "chrys", "psyche"], 3, "high"); }));
  [56, 57, 58, 59].forEach(b => now(b, () => mines(4)));
  burst(60, () => { row("strobe", 7, "mid"); row(["kamuro", "willow"], 7, "high"); }); now(60, () => { towers(4); mines(7); });
  burst(62, () => row("kamuro", 7, "high", 4.4));
  return c.sort((a, b) => a[0] - b[0]);
}
function runShow(t) { while (cue < SCRIPT.length && SCRIPT[cue][0] <= t) SCRIPT[cue++][1](); }
// tree sparkle A (D46): four-point glints flare on the ornaments while the tree is lit at night, one draw call
const NG = 160, gPos = new Float32Array(NG * 3).fill(-99), gSize = new Float32Array(NG), gA = new Float32Array(NG), gLife = new Float32Array(NG), gGeo = new THREE.BufferGeometry();
gGeo.setAttribute("position", new THREE.BufferAttribute(gPos, 3)); gGeo.setAttribute("aSize", new THREE.BufferAttribute(gSize, 1)); gGeo.setAttribute("aAlpha", new THREE.BufferAttribute(gA, 1));
const glints = new THREE.Points(gGeo, new THREE.ShaderMaterial({ uniforms: { map: { value: canvasTex((g, n) => { g.translate(n / 2, n / 2); const r = g.createRadialGradient(0, 0, 0, 0, 0, n / 2); r.addColorStop(0, "#fff"); r.addColorStop(0.1, "rgba(255,255,255,.6)"); r.addColorStop(0.45, "rgba(255,255,255,0)"); /* a tight glow: sharp core, narrow bloom (D55) */ g.fillStyle = r; for (let k = 0; k < 4; k++) { g.rotate(Math.PI / 2); g.beginPath(); g.moveTo(-n * 0.035, 0); g.lineTo(0, -n / 2); g.lineTo(n * 0.035, 0); g.fill(); } g.beginPath(); g.arc(0, 0, n * 0.07, 0, 6.283); g.fill(); }, 64) } },
  transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
  vertexShader: "attribute float aSize; attribute float aAlpha; varying float vA; void main(){ vA = aAlpha; vec4 mv = modelViewMatrix * vec4(position, 1.0); gl_PointSize = aSize * 420.0 / max(1.0, -mv.z); gl_Position = projectionMatrix * mv; }",
  fragmentShader: "uniform sampler2D map; varying float vA; void main(){ vec4 t = texture2D(map, gl_PointCoord); gl_FragColor = vec4(t.rgb * vA, t.a * vA); }" }));
glints.frustumCulled = false; glints.renderOrder = 6; scene.add(glints);
let gSlot = 0, gPts = null, gAt = -9, gLive = 0;
function sparkleA(dt, on) {
  if (on) {
    if (T - gAt > 5) { gPts = orn.points(); gAt = T; }   // the tree grows and new ornaments arrive: refresh now and then
    const n = gPts.length, [sx] = orn.scale();
    if (n) for (let k = 0; k < 55 * dt + Math.random(); k++) { const q = gPts[Math.floor(Math.random() * n)], i = gSlot = (gSlot + 1) % NG; gPos[i * 3] = q.x; gPos[i * 3 + 1] = q.y + 0.1 * sx; gPos[i * 3 + 2] = q.z; gLife[i] = 1; gSize[i] = (0.6 + Math.random() * 0.6) * sx; gLive = 1; }
  }
  if (!gLive) return;
  let any = 0; for (let i = 0; i < NG; i++) { gLife[i] = Math.max(0, gLife[i] - dt * 2.6); gA[i] = Math.sin(gLife[i] * Math.PI); any ||= gLife[i] > 0; }
  gLive = any || on; for (const k of ["position", "aSize", "aAlpha"]) gGeo.attributes[k].needsUpdate = true;
}
const glintAt = (x, y, z, size) => { const i = gSlot = (gSlot + 1) % NG; gPos[i * 3] = x; gPos[i * 3 + 1] = y; gPos[i * 3 + 2] = z; gLife[i] = 1; gSize[i] = size; gLive = 1; };
const hitHalo = new THREE.Sprite(new THREE.SpriteMaterial({ map: canvasTex((g, n) => { const r = g.createRadialGradient(n / 2, n / 2, 0, n / 2, n / 2, n / 2); r.addColorStop(0, "#fff"); r.addColorStop(0.3, "rgba(255,255,255,.45)"); r.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = r; g.fillRect(0, 0, n, n); }, 64), color: "#ffb45e", transparent: true, blending: THREE.AdditiveBlending, depthWrite: false })); hitHalo.visible = false; scene.add(hitHalo);
function impactFx(dt) {
  if (!hit) return;
  const k = hit.t += dt, o = hit.at;
  {   // the light sits behind the ornament and dies down with the swing (ornaments.js swings it)
    const a = Math.max(0, 1 - k / 2.6), l = Math.hypot(o.x, o.z) || 1;
    hitHalo.visible = true; hitHalo.position.set(o.x - o.x / l * 0.08, o.y - 0.22, o.z - o.z / l * 0.08); hitHalo.scale.setScalar(1.25 + 0.2 * a);   // just past the ornament's edge, not a disc on the leaves (D55)
    hitHalo.material.opacity = 0.85 * Math.min(1, a * 1.6) * (0.8 + 0.2 * Math.sin(k * 9));
    if (k < 2.2 && k * 6 > hit.n) { hit.n++; const b = Math.random() * 6.283; glintAt(o.x + Math.cos(b) * 0.4, o.y - 0.2 - Math.random() * 0.5, o.z + Math.sin(b) * 0.4, 0.45 * a); }   // a few motes drift under it
  }
  if (lightT < 0) sparkleA(dt, false);   // before the 25th nothing else ages the glints
  if (k > 2.6) { hit = null; hitHalo.visible = false; }
}

// ---------- 12-25..31: my gift under the tree opens into "my year in the snow village" (D45) ----------
const giftBox = new THREE.Group(); giftBox.visible = false; scene.add(giftBox);
{
  const box = new THREE.Mesh(new THREE.BoxGeometry(0.7, 0.55, 0.7), new THREE.MeshLambertMaterial({ color: "#c2463b" })); box.position.y = 0.28; giftBox.add(box);
  const rb = new THREE.MeshLambertMaterial({ color: "#f3c95a" });
  for (const [w, d] of [[0.72, 0.14], [0.14, 0.72]]) { const r = new THREE.Mesh(new THREE.BoxGeometry(w, 0.57, d), rb); r.position.y = 0.28; giftBox.add(r); }
  const bow = new THREE.Mesh(new THREE.TorusGeometry(0.12, 0.04, 6, 14), rb); bow.position.y = 0.6; giftBox.add(bow);
}
const giftOpenDay = () => { const n = wall(); return n.getMonth() === 11 && n.getDate() >= 25; };
function placeGift() {
  giftBox.visible = giftOpenDay() && !hanging;
  if (!giftBox.visible) return;
  const p = me.root.position, a = Math.atan2(p.x, p.z), r = LIMITS.treeR + 0.4;   // on my side of the tree
  giftBox.position.set(Math.sin(a) * r, 0, Math.cos(a) * r); giftBox.rotation.y = a + Math.sin(T * 2) * 0.05;
  giftBox.position.y = net.store.get("mung.giftOpened") ? 0 : Math.abs(Math.sin(T * 2.4)) * 0.08;
}
function openRecap() {
  net.store.set("mung.giftOpened", "1"); sound.sfx("jingle"); burstAt(giftBox.position.clone().setY(0.8), 30, 2.5);
  const days = JSON.parse(net.store.get("mung.days") || "[]").length, santa = JSON.parse(net.store.get("mung.santaDays") || "[]").length;
  const card = recapCard({ title: t("recapTitle"), rows: [[t("recapMung"), t("recapMin", { n: myMin })], [t("recapOrn"), String((S.mine || []).length)], [t("recapSanta"), String(santa)], [t("recapBalls"), String(Number(net.store.get("mung.balls") || 0))], [t("recapDays"), String(days)]],
    mine: (S.mine || []).slice(0, 6), together: t("recapTogether", { m: treeShown.toFixed(2), h: fmtHours(S.totalHours) }), url: "mung.dotconnects.kr · D:OT" });
  const img = el("img", { src: card.toDataURL("image/jpeg", 0.9), style: "width:100%;border-radius:12px;display:block" });
  openSheet([img, el("p", { className: "muted", textContent: t("photoHint"), style: "text-align:center;margin:8px 0 0" }), el("div", { className: "row" }, [
    el("button", { className: "btn", textContent: t("photoShare"), onclick: async () => { const r = await share(card, "my-snow-village.jpg"); if (typeof r === "string" && r.startsWith("blob:")) { const a = el("a", { href: r, download: "my-snow-village.jpg" }); document.body.append(a); a.click(); a.remove(); } } }),
    el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}
function recapCard(info) {
  const CW = 1080, CH = 1350, c = document.createElement("canvas"); c.width = CW; c.height = CH; const g = c.getContext("2d");
  const bg = g.createLinearGradient(0, 0, 0, CH); bg.addColorStop(0, "#14204a"); bg.addColorStop(1, "#2c3c70"); g.fillStyle = bg; g.fillRect(0, 0, CW, CH);
  for (let i = 0; i < 120; i++) { g.fillStyle = `rgba(255,255,255,${0.3 + Math.random() * 0.6})`; g.fillRect(Math.random() * CW, Math.random() * 520, 3, 3); }
  g.fillStyle = "#fbf6ec"; g.beginPath(); g.roundRect(70, 150, CW - 140, CH - 230, 40); g.fill();
  const font = w => `${w} -apple-system, 'Apple SD Gothic Neo', 'Noto Sans KR', sans-serif`;
  g.fillStyle = "#fff"; g.font = font("800 64px"); g.textAlign = "center"; g.fillText(info.title, CW / 2, 110);
  g.textAlign = "left"; g.font = font("600 42px");
  info.rows.forEach(([a, b], i) => { const y = 270 + i * 92; g.fillStyle = "#6d625c"; g.fillText(a, 130, y); g.textAlign = "right"; g.fillStyle = "#2f2a27"; g.font = font("800 46px"); g.fillText(b, CW - 130, y); g.textAlign = "left"; g.font = font("600 42px"); });
  const tile = document.createElement("canvas"); tile.width = tile.height = 140; const tg = tile.getContext("2d");
  info.mine.forEach((o, i) => { paintTile(tg, o, 140); g.drawImage(tile, 130 + i * 140, 760); });
  if (!info.mine.length) { g.fillStyle = "#9a8f86"; g.font = font("500 34px"); g.fillText("🎄", 130, 840); }
  g.fillStyle = "#2f2a27"; g.font = font("700 38px"); g.fillText(info.together, 130, 1000);
  g.fillStyle = "#9a8f86"; g.font = font("500 30px"); g.fillText(info.url, 130, 1180);
  return c;
}

// ---------- loop ----------
let focus = null;   // { at, until }: the camera visits a freshly hung ornament
let hit = null;   // { at, t, n }: the hang's payoff playing now (operator 12-03, D55: a warm halo, the ornament swings, big and lit for the visit)
const FW_LIVE = { until: -1 };
function burstAt(o, n, speed) {
  const c = new THREE.Color().setHSL(0.12, 0.9, 0.7); FW_LIVE.until = T + 2.5; fireworks.visible = true;
  for (let k = 0; k < n; k++, fwSlot = (fwSlot + 1) % FW) { const d = new THREE.Vector3().randomDirection().multiplyScalar(speed * (0.5 + Math.random() * 0.5)); fwP.set([o.x, o.y, o.z], fwSlot * 3); fwV.set([d.x, d.y + 1, d.z], fwSlot * 3); fwC.set([c.r, c.g, c.b], fwSlot * 3); }
}
const camPos = (() => { const p = me.root.position, o = new THREE.Vector3(p.x, 0, p.z).normalize(); return new THREE.Vector3(p.x + o.x * 10.8, 6, p.z + o.z * 10.8); })();   // start where the follow camera sits (review 5 A17)
const tmp2 = new THREE.Vector3();
const camLook = (() => { const p = me.root.position, o = new THREE.Vector3(p.x, 0, p.z).normalize(); return new THREE.Vector3(p.x - o.x * 3.5, 1.6, p.z - o.z * 3.5); })(), tmp = new THREE.Vector3(), out = new THREE.Vector3();
camera.position.copy(camPos); camera.lookAt(camLook);
const told = {}; let stepHeard = 0;
let last = performance.now(), T = 0, lookUp = 0, frames = 0, fpsT = 0, sitSent = 0;
// on return the tree starts where I last saw it and grows to now (review 4 win 5)
let treeShown = Number(net.store.get("mung.lastH")) || treeMetres(0), best = Number(net.store.get("mung.best") || 0);
setInterval(() => net.store.set("mung.lastH", treeShown.toFixed(3)), 20000);
addEventListener("pagehide", () => net.store.set("mung.lastH", treeShown.toFixed(3)));
function frame(now) {
  if (paused) { requestAnimationFrame(frame); return; }   // the booth is cutting a photo: give the phone to it
  const dt = Math.max(0, Math.min(0.05, (now - last) / 1000)); last = now; T += dt; frames++;   // a stale first stamp must not run time backwards (review 4 #2)
  const c = clock(); applyTime(c);
  me.noSit = !!hanging || !!meet || snowMode;
  walkToMeet();
  me.update(dt, T); strangers.furN = Math.max(1, quality.furN - 1 - players.update(dt, T, 2)); strangers.update(dt, T); sendMe(); santa.update(dt, T, me, S.canGift);
  balls.update(dt); snowLife();
  for (const r of roam) {
    if (r.target) {
      tmp.copy(r.target).sub(r.o.position); tmp.y = 0; const d = tmp.length();
      if (d < 0.1) { r.target = null; r.c.setPose("idle"); r.wait = 2 + Math.random() * 4; }
      else { r.o.position.addScaledVector(tmp.normalize(), Math.min(d, 0.8 * dt)); r.o.rotation.y = Math.atan2(tmp.x, tmp.z); }
    } else if (r.born != null) {   // just arrived: pop out of the puff, then roam
      const k = (T - r.born) / 0.55; r.o.scale.setScalar(k <= 0 ? 0.01 : k >= 1 ? 2.4 : 2.4 * (1 + 2.70158 * (k - 1) ** 3 + 1.70158 * (k - 1) ** 2));
      if (k >= 1) { r.born = null; r.c.setPose("hop"); }
    } else if ((r.wait -= dt) < 0) { r.target = FIELD.clone().add(new THREE.Vector3((Math.random() - 0.5) * 9, 0, (Math.random() - 0.5) * 9)); r.c.setPose("hop"); }
    apart(r.o.position, me.root.position, 0.95);   // a fluff never sits inside me (D56)
    r.c.update(dt);
  }
  // the tree eases toward the live height
  const want = treeMetres(S.totalHours + net.pending() / 3600);   // + my seconds the Worker has not counted yet
  treeShown += (want - treeShown) * Math.min(1, dt * 0.8); if (DBG.treeM) treeShown = DBG.treeM;
  LIMITS.treeR = sizeTree(W.tree, treeShown);
  if (W.grow(treeShown, T, DBG.n)) orn.reseat();
  { const k = T - treePulse; if (k < 0.9) W.tree.scale.y *= 1 + 0.05 * Math.sin(k * 14) * Math.exp(-k * 4); }   // squash-stretch when a minute lands
  if (orn.resize(W.tree.scale.x, W.tree.scale.y) | orn.setBadge(treeShown < 6 ? 1.15 : 1) | orn.tick(dt)) orn.face(camera);   // re-face at once, no sideways snap (review 5 A3)
  W.setGifts(treeShown, 3.6 * W.tree.scale.x);   // more gifts as the tree grows, never bigger ones (operator 12-04)
  W.star.scale.set(1, W.tree.scale.x / W.tree.scale.y, 1);   // the tree scales (w, h, w): keep the star round, its size following the width
  W.star.rotation.y = Math.atan2(camera.position.x, camera.position.z) + Math.sin(T * 0.8) * 0.5;   // faces me, sways (review 4 #5)
  { const fl = Math.max(0, 1 - (T - treePulse) / 1.2); W.halo.material.opacity = (c.night ? 0.75 : 0.35) + 0.15 * Math.sin(T * 2) + 0.5 * fl; W.halo.scale.setScalar(2.4 * (1 + fl)); }
  lighting(dt); impactFx(dt);
  if ((frames & 7) === 0) {   // big height, quiet rest (review 3 #12)
    treeCard();
  }
  // fire + lights
  W.flames.forEach((f, i) => { const s = 1 + 0.12 * Math.sin(T * (9 + i % 3 * 3) + i); f.scale.set(1 / Math.sqrt(s), s, 1 / Math.sqrt(s)); f.rotation.set(Math.sin(T * 5 + i) * 0.08, 0, Math.cos(T * 4.3 + i) * 0.08); });
  crackle(dt);
  W.fireLights.forEach((l, i) => { const f = 1 + 0.15 * Math.sin(T * 11 + i); if (l.isLight) l.intensity = (c.night ? 5 : 2.5) * f; else { l.material.opacity = (c.night ? 0.85 : 0.3) * f; } });
  if (lightT >= 0 && starOn) { const on = Math.floor(T * 8) % 4; W.twinkles.forEach((g, i) => g.visible = i % 4 !== on); }   // lit: sparkle A, bulbs flash in quick turns
  else if (c.night || c.xmas) { const on = Math.floor(T * 1.3) % 2; W.twinkles.forEach((g, i) => g.visible = (i % 2) === on); }
  fireworks.visible = T < FW_LIVE.until;
  if (fireworks.visible) {
    const fade = Math.exp(-dt * 1.0);

    for (let i = 0; i < FW; i++) { fwV[i * 3 + 1] -= 4 * dt; fwP[i * 3] += fwV[i * 3] * dt; fwP[i * 3 + 1] += fwV[i * 3 + 1] * dt; fwP[i * 3 + 2] += fwV[i * 3 + 2] * dt; fwV[i * 3] *= 0.98; fwV[i * 3 + 2] *= 0.98; fwC[i * 3] *= fade; fwC[i * 3 + 1] *= fade; fwC[i * 3 + 2] *= fade; }
    fwGeo.attributes.position.needsUpdate = true; fwGeo.attributes.color.needsUpdate = true;
  }
  // 멍 pill + the Worker beat
  mungPill.classList.toggle("on", me.sitting);
  if (stepN !== stepHeard) { stepHeard = stepN; sound.sfx("step"); }
  document.body.classList.toggle("zen", me.sitting && T - me.sitStart > 5 && !hanging && !talk.open && !chat.open);
  if (me.sitting) {
    const s = Math.floor(T - me.sitStart), mmss = x => `${Math.floor(x / 60)}:${String(x % 60).padStart(2, "0")}`;
    if (s > best) { best = s; if (s % 5 === 0) net.store.set("mung.best", String(best)); }   // my best sit stays on this phone
    mungPill.textContent = t(nearFire(me.root.position) ? "mungFire" : "mungTree", { t: mmss(s) }) + (best > s + 5 ? `  ·  ${t("best")} ${mmss(best)}` : "") + (myMin ? `  ·  ${t("myMung", { n: myMin })}` : "");
    if (!told.sound && s > 4 && !sound.isOn()) { told.sound = true; $("snd").classList.add("nudge"); toast(t("soundHint"), 3800); }
  }
  net.tick(T, me);
  if ((frames & 15) === 0) { const f = nearFire(me.root.position, 99); sound.setFire(f ? Math.max(0, 1 - Math.hypot(me.root.position.x - f[0], me.root.position.z - f[1]) / 8) : 0); }
  // camera: follow me; sitting lifts the view a little (more while Santa flies)
  const sky = me.sitting && santa.st.phase === "fly";
  lookUp += ((me.sitting ? (sky ? 1 : 0.3) : 0) - lookUp) * dt * 0.6;
  // a grown tree: lift the view and step back so its top stays in sight (review 2 #5)
  const lift = Math.max(0, treeShown - 6), p = me.root.position, dist = ((me.sitting ? 10 : treeShown < 6 ? 12 : 14) + lift * 0.6) * zoom;   // closer while sitting and while the tree is small (review 5 B6, B10)
  out.set(p.x, 0, p.z); if (out.lengthSq() < 1e-4) out.set(0, 0, 1); out.normalize();
  // lower and further back than before: the horizon and sky show, the village reads as a place (review 3 #3)
  if (focus && T > focus.until) focus = null;
  if (hanging && !focus) {   // hang mode: the whole tree fills most of the screen (review 5 B3)
    const th = W.tree.scale.y * 9.3, back = th * 1.25 + 4, c = Math.cos(hangAng), sn = Math.sin(hangAng), ox = out.x * c - out.z * sn, oz = out.x * sn + out.z * c;
    camPos.lerp(tmp.set(ox * back, th * 0.55, oz * back), dt * 4); camLook.lerp(tmp.set(0, th * 0.48, 0), dt * 2.5);
  } else if (focus?.far) {   // the lighting, from my seat: low behind me, the gaze climbs with the wave
    const th = W.tree.scale.y * 9.3, w = Math.min(1, focus.wave), back = 6.5, sd = tmp2.set(-out.z, 0, out.x).multiplyScalar(1.4);   // a little to my side: I don't hide the tree
    camPos.lerp(tmp.set(p.x + out.x * back + sd.x, p.y + 2.3, p.z + out.z * back + sd.z), dt * 1.2);
    camLook.lerp(focus.sky >= 0 ? tmp.copy(wpt(0, 18.6 * (0.66 + 0.2 * focus.sky), -8 * focus.sky)) : tmp.set(0, th * (0.3 + 0.45 * w), 0), dt * 1.6);   // the mockup's gaze
  } else if (focus) {   // visit the ornament I just hung, then come back
    const fo = tmp.set(focus.at.x, 0, focus.at.z).normalize();
    const vd = 2.2;   // close: the ornament is the picture (was 4.5)
    camPos.lerp(new THREE.Vector3(focus.at.x + fo.x * vd, focus.at.y + vd * 0.27, focus.at.z + fo.z * vd), dt * 2.5); camLook.lerp(focus.at, dt * 3);
  } else {
    camPos.lerp(tmp.set(p.x + out.x * dist * 0.9, p.y + dist * 0.5 - lookUp * 0.6, p.z + out.z * dist * 0.9), dt * 1.5);
    camLook.lerp(tmp.set(p.x - out.x * 3.5, p.y + 1.6 + lookUp * 1.0 + lift * 0.45, p.z - out.z * 3.5), dt * 2);
  }
  if (DBG.cam) { const [cd, ch, cl, ca = 50] = DBG.cam; camPos.set(Math.sin(ca / 57.3) * cd, ch, Math.cos(ca / 57.3) * cd); camLook.set(0, cl, 0); }
  if (DBG.cam2) { camPos.set(...DBG.cam2.slice(0, 3)); camLook.set(...DBG.cam2.slice(3)); }   // free camera for stills (local only)
  camera.position.copy(camPos); camera.lookAt(camLook); camera.updateMatrixWorld();
  ME_VIEW.value.copy(p).setY(p.y + 0.8).applyMatrix4(camera.matrixWorldInverse);
  if ((frames & 7) === 0) orn.face(camera);
  sun.position.copy(p).add(new THREE.Vector3(8, 18, 10)); sun.target.position.copy(p);
  snow.position.set(camLook.x, 0, camLook.z);
  for (let i = 0; i < SN; i++) { sp[i * 3 + 1] -= dt * (0.5 + (i % 7) * 0.08); if (sp[i * 3 + 1] < 0) sp[i * 3 + 1] = 14; }
  snowGeo.attributes.position.needsUpdate = true;
  placeGift(); placeBlobs(); rings(); footprints(dt); if ((frames & 1) === 0) puff(dt * 2); flyMote(dt); drift(dt); flags(); newPuff(dt);
  if ((frames & 7) === 0) findNear();
  renderer.render(scene, camera);
  talk.update(camera, nearTag);
  // quality: skip the first 2 s (shader compile), then a 3 s median frame time; < 20 ms = step up once
  if (T > 2 && !quality.checked) {
    (quality.ft ||= []).push(dt * 1000);
    if (quality.ft.length >= 90) {
      quality.checked = true; const ft = [...quality.ft].sort((a, b) => a - b)[45];
      if (ft < 20 && !Q.has("lq") && !matchMedia("(pointer: coarse)").matches) upgrade();   // phones stay on the cheap tier (review 2 #7)
    }
  }
  requestAnimationFrame(frame);
}
function upgrade() {
  quality.hq = quality.shadows = true;
  const lit = W.windows[0]?.material.color.getHex();
  scene.remove(W.village); W = buildWorld(scene, quality); mode = null;
  starLit(starOn);   // the lighting owns the star
  renderer.shadowMap.enabled = true; sun.castShadow = true; renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
  W.village.traverse(o => { if (o.material) o.material.needsUpdate = true; });
}
if (Q.has("hq")) upgrade();
net.start().then(() => live.start(liveHandlers));   // after /hello: the room refuses a device it has never seen
requestAnimationFrame(frame);
document.documentElement.classList.add("ready");
const toScreen = v => { v.project(camera); return [Math.round((v.x + 1) / 2 * innerWidth), Math.round((1 - v.y) / 2 * innerHeight)]; };
window.__dbg = { DBG, players, live, liveN: () => liveN(), SNOW_SCRIPT, W: () => W, arrive: (n, id) => arrive(FLUFF[n % FLUFF.length], id), arriveReal: (c, id) => arrive(creatureSpec(c), id), setZoom: z => setZoom(z), hang: d => setHanging(d), hangAng: () => hangAng, me, scene, talk, openRecap: () => openRecap(), light: () => ({ lightT, showT, waveDone, cue, live: show.live(), focus: !!focus, far: !!focus?.far }), approach, meet: () => meet, chat: () => chat, setSnow, takePhoto, strangers, cam: camera, zoom: () => zoom, S, T: () => T, santa, quality, orn, openBooth: () => openBooth(), roamSpecs: () => roam.map(r => r.spec?.id + ":" + r.spec?.color), calls: () => renderer.info.render.calls, tris: () => renderer.info.render.triangles,
  treePoint: () => { const [sx, sy] = orn.scale(), u = ((Math.atan2(camera.position.x, camera.position.z) / 6.283) + 1) % 1; return toScreen(surface(u, 0.35, sx, sy).p); },
  ornPoint: () => { if (!orn.mesh.count) return null; const m = new THREE.Matrix4(); orn.mesh.getMatrixAt(0, m); return toScreen(new THREE.Vector3().setFromMatrixPosition(m)); } };
