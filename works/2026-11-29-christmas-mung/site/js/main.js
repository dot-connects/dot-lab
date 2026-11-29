// 떡마을 크리스마스: the loop. Tap to walk, 3 s still = sit and 멍; the shared tree grows with everyone's 멍 time.
import * as THREE from "three";
import { buildWorld, treeMetres, sizeTree, LIMITS, DISTRICTS } from "./world.js";
import { makeMe, makeStrangers, nearFire } from "./people.js";
import { makeSanta } from "./santa.js";
import { makeCreature, SPECS, setShells } from "./creatures.js";
import { t, fmtHours, phrase } from "./i18n.js";
import { makeOrnaments, openBag, showOrnament, uvOf, surface, el, open as openSheet, closeSheet } from "./ornaments.js";
import { specFor } from "./fluffify.js";
const creatureSpec = c => specFor(c.kind, c, { id: "real", name: "" });
import * as net from "./net.js";
import * as sound from "./sound.js";

const Q = new URLSearchParams(location.search);
// page text in the visitor's language + README touch rule 2 (never rest at scroll top; the stage keeps its gestures)
document.title = t("title");
for (const el of document.querySelectorAll("[data-t]")) el.textContent = t(el.dataset.t);
document.getElementById("hint").textContent = t("hint");
{
  const nudge = () => { if (scrollY < 1) scrollTo(0, 1); };
  addEventListener("load", nudge); addEventListener("scroll", nudge, { passive: true }); nudge();
  const st = document.getElementById("stage");
  for (const ev of ["touchstart", "touchmove"]) st.addEventListener(ev, e => e.preventDefault(), { passive: false });
  st.addEventListener("touchstart", nudge, { passive: true });
}
// ---------- quality (review 13-15): start cheap, step up once if the phone is clearly fast ----------
const quality = { hq: false, shadows: false, furN: 4, strangers: 12, shells: 8 };
const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: "high-performance" });
renderer.setPixelRatio(Math.min(devicePixelRatio, 1.5));
renderer.setSize(innerWidth, innerHeight);
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.outputColorSpace = THREE.SRGBColorSpace;
const stage = document.getElementById("stage");
stage.appendChild(renderer.domElement);
renderer.domElement.addEventListener("webglcontextlost", e => e.preventDefault());
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(42, innerWidth / innerHeight, 0.1, 400);
addEventListener("resize", () => { renderer.setSize(innerWidth, innerHeight); camera.aspect = innerWidth / innerHeight; camera.updateProjectionMatrix(); });
const hemi = new THREE.HemisphereLight(0xe4ecff, 0x8a7d70, 1.5), sun = new THREE.DirectionalLight(0xfff1de, 1.6);
sun.shadow.mapSize.set(1024, 1024);
Object.assign(sun.shadow.camera, { left: -14, right: 14, top: 14, bottom: -14, near: 1, far: 60 }); sun.shadow.bias = -0.0015;
scene.add(hemi, sun, sun.target);
setShells(6);

let W = buildWorld(scene, quality);
const me = makeMe(scene, quality.shells);
const strangers = makeStrangers(scene, quality.strangers, quality.furN - 1, me, quality.shells);
const santa = makeSanta(scene);

// creatures roaming 털뭉치 들판: the cast now, people's caught ones later (booth)
const FIELD = new THREE.Vector3(DISTRICTS[2].p[0], 0, DISTRICTS[2].p[1]);
const roam = [];
export function addCreature(spec) {
  const c = makeCreature(spec), o = c.object3d, lg = o.userData.lights;
  if (lg) o.remove(lg.hemi, lg.key, lg.key.target);
  o.scale.setScalar(2.4); o.position.copy(FIELD).add(new THREE.Vector3((Math.random() - 0.5) * 8, 0, (Math.random() - 0.5) * 8));
  scene.add(o); roam.push({ c, o, spec, target: null, wait: Math.random() * 3 });
  if (roam.length > 8) { const old = roam.shift(); scene.remove(old.o); old.o.traverse(m => { m.geometry?.dispose(); }); }   // free the fur (review 2 #13)
}
for (const id of ["monggeul", "ppiyak", "nyangsom", "meongsom", "kkulkkul", "gomsom"]) addCreature(SPECS.find(s => s.id === id));

// ---------- sky: snow, stars, moon, fireworks ----------
const SN = 500, snowGeo = new THREE.BufferGeometry(), sp = new Float32Array(SN * 3);
for (let i = 0; i < SN; i++) { sp[i * 3] = (Math.random() - 0.5) * 30; sp[i * 3 + 1] = Math.random() * 14; sp[i * 3 + 2] = (Math.random() - 0.5) * 30; }
snowGeo.setAttribute("position", new THREE.BufferAttribute(sp, 3));
const snow = new THREE.Points(snowGeo, new THREE.PointsMaterial({ color: 0xffffff, size: 0.09, transparent: true, opacity: 0.9, depthWrite: false })); scene.add(snow);
const starGeo = new THREE.BufferGeometry(), sv = [];
for (let i = 0; i < 900; i++) { const a = Math.random() * 6.283, e = 0.12 + Math.random() * 1.35, D = 160; sv.push(Math.cos(e) * Math.sin(a) * D, Math.sin(e) * D, Math.cos(e) * Math.cos(a) * D); }
starGeo.setAttribute("position", new THREE.Float32BufferAttribute(sv, 3));
const stars = new THREE.Points(starGeo, new THREE.PointsMaterial({ color: 0xffffff, size: 0.8 })); scene.add(stars);
const moon = new THREE.Mesh(new THREE.SphereGeometry(4, 20, 14), new THREE.MeshBasicMaterial({ color: "#fff3cf" })); moon.position.set(-40, 70, -110); scene.add(moon);
const FW = 400, fwGeo = new THREE.BufferGeometry(), fwP = new Float32Array(FW * 3), fwV = new Float32Array(FW * 3), fwC = new Float32Array(FW * 3);
fwGeo.setAttribute("position", new THREE.BufferAttribute(fwP, 3)); fwGeo.setAttribute("color", new THREE.BufferAttribute(fwC, 3));
fwP.fill(-500);   // parked out of sight until a burst; additive, so faded (black) sparks vanish
const fireworks = new THREE.Points(fwGeo, new THREE.PointsMaterial({ size: 0.5, vertexColors: true, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending })); scene.add(fireworks);
let fwNext = 0, fwSlot = 0;
function burst() {
  const c = new THREE.Color().setHSL(Math.random(), 0.8, 0.65), o = new THREE.Vector3((Math.random() - 0.5) * 24, 10 + Math.random() * 5, (Math.random() - 0.5) * 24);   // over the plaza, inside the usual view
  for (let k = 0; k < 80; k++, fwSlot = (fwSlot + 1) % FW) {
    const d = new THREE.Vector3().randomDirection().multiplyScalar(5 + Math.random() * 3);
    fwP.set([o.x, o.y, o.z], fwSlot * 3); fwV.set([d.x, d.y, d.z], fwSlot * 3); fwC.set([c.r, c.g, c.b], fwSlot * 3);
  }
}

// ---------- time of day (visitor's own clock, D26) ----------
function clock() {
  const now = new Date(), h = now.getHours(), xmas = now.getMonth() === 11 && now.getDate() === 25;
  const forced = Q.get("t");
  return { night: forced ? forced === "night" : (h >= 19 || h < 6), xmas: forced ? forced === "xmas" : xmas };
}
let mode = null;
function applyTime(c) {
  const key = `${c.night}|${c.xmas}`; if (key === mode) return; mode = key;
  const night = c.night;
  scene.background = new THREE.Color(night ? "#1b2440" : "#a9c1e6"); scene.fog = new THREE.Fog(night ? "#1b2440" : "#c9d6ea", 40, 120);
  hemi.intensity = night ? 0.6 : 1.5; sun.intensity = night ? 0.35 : 1.6; sun.color.set(night ? "#9fb4ff" : "#fff1de");
  stars.visible = moon.visible = night;
  const lit = night || c.xmas;
  W.windows.forEach(w => w.material.color.set(lit ? "#ffd77a" : "#cfd8e0"));
  W.twinkles.forEach(g => g.visible = lit);
  fireworks.visible = c.xmas;
}

// ---------- state from the Worker ----------
const S = { totalHours: 0, live: 1, canGift: false, items: [], mine: [], ornaments: [] };
const orn = makeOrnaments(scene);
let shownCreatures = 0;
net.onState(st => {
  const ornChanged = st.ornaments !== S.ornaments || st.mine !== S.mine;
  Object.assign(S, st);
  if (st.ghosts) strangers.setGhosts(st.ghosts);
  if (ornChanged) orn.set(S.ornaments || [], S.mine || []);
  $("bagN").textContent = S.items.length;
  // people's released creatures join the field (newest few), built on the client from the small colour spec
  if (st.creatures?.length && !shownCreatures) { st.creatures.slice(0, 4).forEach(c => { try { addCreature(creatureSpec(c)); } catch {} }); shownCreatures = 1; }
});
window.__onGrant = g => toast(t("got", { name: t("orn." + g[0].shape) }));

// ---------- input ----------
const ray = new THREE.Raycaster(), ndc = new THREE.Vector2();
let hanging = null;   // a finished draft waiting for a tap on the tree
// gestures: a tap acts on release (so a pinch never walks); two fingers pinch-zoom, a mouse wheel zooms
const pts = new Map(), ZOOM = [0.45, 2.2];
let zoom = 1, pinch = null, press = null;
const setZoom = z => { zoom = Math.min(ZOOM[1], Math.max(ZOOM[0], z)); };
const spread = () => { const [a, b] = [...pts.values()]; return Math.hypot(a[0] - b[0], a[1] - b[1]) || 1; };
const cv = renderer.domElement;
cv.addEventListener("pointerdown", e => {
  if (window.__uiOpen) return;
  pts.set(e.pointerId, [e.clientX, e.clientY]);
  if (pts.size === 1) press = { x: e.clientX, y: e.clientY, t: performance.now() };
  else { press = null; if (pts.size === 2) pinch = { d: spread(), z: zoom }; }
});
cv.addEventListener("pointermove", e => {
  if (!pts.has(e.pointerId)) return;
  pts.set(e.pointerId, [e.clientX, e.clientY]);
  if (pinch && pts.size >= 2) setZoom(pinch.z * pinch.d / spread());
});
const lift_ = e => {
  pts.delete(e.pointerId); if (pts.size < 2) pinch = null;
  const p = press; press = null;
  if (e.type === "pointerup" && p && !pts.size && Math.hypot(e.clientX - p.x, e.clientY - p.y) < 14 && performance.now() - p.t < 700) tapAt(e.clientX, e.clientY);
};
cv.addEventListener("pointerup", lift_); cv.addEventListener("pointercancel", lift_);
cv.addEventListener("wheel", e => { e.preventDefault(); setZoom(zoom * Math.exp(e.deltaY * 0.0012)); }, { passive: false });
function tapAt(x, y) {
  if (window.__uiOpen) return;
  ndc.set(x / innerWidth * 2 - 1, -(y / innerHeight) * 2 + 1); ray.setFromCamera(ndc, camera);
  if (hanging) {
    const h = ray.intersectObject(W.tree, true)[0];
    if (!h) { const g = ray.intersectObject(W.ground)[0]; if (g) me.goTo(g.point); toast(t("dragHint")); return; }   // a ground tap still walks (review 2 #8)
    const [sx, sy] = orn.scale(), { u, v } = uvOf(h.point, sx, sy), d = hanging; hanging = null;
    const body = { item: d.item, u, v, phrase: d.phrase };
    if (/[1-6]/.test(d.pattern)) body.pattern = d.pattern;
    if (d.outline) body.outline = d.outline;
    net.placeOrnament(body).then(() => { net.store.del("mung.draft." + d.item); toast("🎄 " + phrase(d.phrase)); })
      .catch(err => { toast(err.message === "busy" ? "⏳" : "⚠ " + err.message); });
    return;
  }
  const sh = santa.hits(ray, T);
  if (sh === "gift") {
    net.claimGift().then(r => { if (r) { net.store.set("mung.giftDay", net.localDate()); toast(t("gift", { name: t("orn." + r.shape) })); } else toast(t("santaHi")); });
    return;
  }
  if (sh) { toast(t(sh === "sleigh" ? "santaSky" : net.store.get("mung.giftDay") === net.localDate() ? "santaDone" : "santaHi"), 3600); return; }
  if (ray.intersectObject(W.machine, true).length) { openBooth(); return; }
  const o = orn.pick(ray);
  if (o) { showOrnament(o, new Set((S.mine || []).map(m => m.id))); return; }
  const h = ray.intersectObject(W.ground)[0];
  if (h) me.goTo(h.point); else me.wake();
}

// ---------- HUD ----------
function $(id) { return document.getElementById(id); }
const treePill = $("tree"), mungPill = $("mung"), toastEl = $("toast");
function toast(msg, ms = 2600) { toastEl.textContent = msg; toastEl.classList.add("on"); clearTimeout(toast.t); if (ms) toast.t = setTimeout(() => toastEl.classList.remove("on"), ms); }
window.__toast = toast;
$("bagBtn").onclick = () => openBag(S.items || [], d => { hanging = d; toast(t("dragHint")); me.goTo(new THREE.Vector3(0, 0, 7.5)); });
$("inviteBtn").onclick = async () => {
  const link = net.inviteLink(); if (!link) { toast(t("offline")); return; }
  try { if (navigator.share) await navigator.share({ title: t("title"), url: link }); else { await navigator.clipboard.writeText(link); toast(t("invited")); } }
  catch { try { await navigator.clipboard.writeText(link); toast(t("invited")); } catch { toast(link); } }
};
setTimeout(() => $("hint").style.opacity = 0, 9000);
$("snd").onclick = () => { $("snd").textContent = sound.toggle() ? "🔊" : "🔈"; };
// ---------- the fluff booth ----------
let paused = false;
const FLUFF = SPECS.filter(sp => sp.group === "fluff" || sp.group === "fluff2");
function randomOne() { addCreature(FLUFF[Math.floor(Math.random() * FLUFF.length)]); toast(t("released")); }
function openBooth() {
  const input = el("input", { type: "file", accept: "image/*", style: "display:none" });
  input.onchange = async () => {
    const f = input.files[0]; if (!f) return;
    closeSheet(); toast("⏳ " + t("booth"), 0); paused = true;   // stays until the cut is done (review 2 #18)
    try {
      const { catchFrom } = await import("./booth.js");
      const c = await catchFrom(f);
      if (c) { addCreature(creatureSpec(c)); net.releaseCreature(c).catch(() => {}); toast(t("released")); } else randomOne();
    } catch { randomOne(); } finally { paused = false; last = performance.now(); }
  };
  openSheet([el("h3", { textContent: "🧸 " + t("booth") }), el("p", { className: "muted", textContent: t("boothNote") }), input,
    el("div", { className: "row" }, [
      el("button", { className: "btn", textContent: "📷 " + t("boothGo"), onclick: () => input.click() }),
      el("button", { className: "btn ghost", textContent: t("boothRandom"), onclick: () => { closeSheet(); randomOne(); } }),
      el("button", { className: "btn ghost", textContent: t("cancel"), onclick: closeSheet })])]);
}

// ---------- loop ----------
const camPos = new THREE.Vector3(0, 10, 24), camLook = new THREE.Vector3(0, 2, 4), tmp = new THREE.Vector3(), out = new THREE.Vector3();
let last = performance.now(), T = 0, lookUp = 0, frames = 0, fpsT = 0, sitSent = 0;
let treeShown = treeMetres(0), best = Number(net.store.get("mung.best") || 0);
function frame(now) {
  if (paused) { requestAnimationFrame(frame); return; }   // the booth is cutting a photo: give the phone to it
  const dt = Math.min(0.05, (now - last) / 1000); last = now; T += dt;
  const c = clock(); applyTime(c);
  me.update(dt, T); strangers.update(dt, T); santa.update(dt, T, me, S.canGift);
  for (const r of roam) {
    if (r.target) {
      tmp.copy(r.target).sub(r.o.position); tmp.y = 0; const d = tmp.length();
      if (d < 0.1) { r.target = null; r.c.setPose("idle"); r.wait = 2 + Math.random() * 4; }
      else { r.o.position.addScaledVector(tmp.normalize(), Math.min(d, 0.8 * dt)); r.o.rotation.y = Math.atan2(tmp.x, tmp.z); }
    } else if ((r.wait -= dt) < 0) { r.target = FIELD.clone().add(new THREE.Vector3((Math.random() - 0.5) * 9, 0, (Math.random() - 0.5) * 9)); r.c.setPose("hop"); }
    r.c.update(dt);
  }
  // the tree eases toward the live height
  const want = treeMetres(S.totalHours + net.pending() / 3600);   // + my seconds the Worker has not counted yet
  treeShown += (want - treeShown) * Math.min(1, dt * 0.8);
  LIMITS.treeR = sizeTree(W.tree, treeShown); orn.resize(W.tree.scale.x, W.tree.scale.y);
  treePill.textContent = t("tree", { m: treeShown.toFixed(1), h: fmtHours(S.totalHours), n: S.live });
  // fire + lights
  W.flames.forEach((f, i) => { const s = 1 + 0.12 * Math.sin(T * (9 + i % 3 * 3) + i); f.scale.set(1 / Math.sqrt(s), s, 1 / Math.sqrt(s)); });
  W.fireLights.forEach((l, i) => { const f = 1 + 0.15 * Math.sin(T * 11 + i); if (l.isLight) l.intensity = (c.night ? 5 : 2.5) * f; else { l.material.opacity = (c.night ? 0.7 : 0.25) * f; } });
  if (c.night || c.xmas) { const on = Math.floor(T * 1.3) % 2; W.twinkles.forEach((g, i) => g.visible = (i % 2) === on); }
  if (c.xmas) {
    if (T > fwNext) { burst(); fwNext = T + 0.8 + Math.random() * 1.5; }
    for (let i = 0; i < FW; i++) { fwV[i * 3 + 1] -= 4 * dt; fwP[i * 3] += fwV[i * 3] * dt; fwP[i * 3 + 1] += fwV[i * 3 + 1] * dt; fwP[i * 3 + 2] += fwV[i * 3 + 2] * dt; fwV[i * 3] *= 0.98; fwV[i * 3 + 2] *= 0.98; fwC[i * 3] *= 0.985; fwC[i * 3 + 1] *= 0.985; fwC[i * 3 + 2] *= 0.985; }
    fwGeo.attributes.position.needsUpdate = true; fwGeo.attributes.color.needsUpdate = true;
  }
  // 멍 pill + the Worker beat
  mungPill.classList.toggle("on", me.sitting);
  if (me.sitting) {
    const s = Math.floor(T - me.sitStart), mmss = x => `${Math.floor(x / 60)}:${String(x % 60).padStart(2, "0")}`;
    if (s > best) { best = s; if (s % 5 === 0) net.store.set("mung.best", String(best)); }   // my best sit stays on this phone
    mungPill.textContent = t(nearFire(me.root.position) ? "mungFire" : "mungTree", { t: mmss(s) }) + (best > 30 ? `  ·  ${t("best")} ${mmss(best)}` : "");
  }
  net.tick(T, me);
  if ((frames & 15) === 0) { const f = nearFire(me.root.position, 99); sound.setFire(f ? Math.max(0, 1 - Math.hypot(me.root.position.x - f[0], me.root.position.z - f[1]) / 8) : 0); }
  // camera: follow me; sitting lifts the view a little (more while Santa flies)
  const sky = me.sitting && santa.st.phase === "fly";
  lookUp += ((me.sitting ? (sky ? 1 : 0.5) : 0) - lookUp) * dt * 0.6;
  // a grown tree: lift the view and step back so its top stays in sight (review 2 #5)
  const lift = Math.max(0, treeShown - 6), p = me.root.position, dist = ((me.sitting ? 12.5 : 14) + lift * 0.6) * zoom;
  out.set(p.x, 0, p.z); if (out.lengthSq() < 1e-4) out.set(0, 0, 1); out.normalize();
  camPos.lerp(tmp.set(p.x + out.x * dist * 0.75, p.y + dist * 0.7 - lookUp * 1.5, p.z + out.z * dist * 0.75), dt * 1.5);
  camLook.lerp(tmp.set(p.x - out.x * 3.5, p.y + 1 + lookUp * 3 + lift * 0.45, p.z - out.z * 3.5), dt * 2);
  camera.position.copy(camPos); camera.lookAt(camLook);
  if ((frames & 7) === 0) orn.face(camera);
  sun.position.copy(p).add(new THREE.Vector3(8, 18, 10)); sun.target.position.copy(p);
  snow.position.set(camLook.x, 0, camLook.z);
  for (let i = 0; i < SN; i++) { sp[i * 3 + 1] -= dt * (0.5 + (i % 7) * 0.08); if (sp[i * 3 + 1] < 0) sp[i * 3 + 1] = 14; }
  snowGeo.attributes.position.needsUpdate = true;
  renderer.render(scene, camera);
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
  renderer.shadowMap.enabled = true; sun.castShadow = true; renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
  W.village.traverse(o => { if (o.material) o.material.needsUpdate = true; });
}
if (Q.has("hq")) upgrade();
net.start();
requestAnimationFrame(frame);
document.documentElement.classList.add("ready");
const toScreen = v => { v.project(camera); return [Math.round((v.x + 1) / 2 * innerWidth), Math.round((1 - v.y) / 2 * innerHeight)]; };
window.__dbg = { me, cam: camera, zoom: () => zoom, S, T: () => T, santa, quality, orn, openBooth: () => openBooth(), roamSpecs: () => roam.map(r => r.spec?.id + ":" + r.spec?.color), calls: () => renderer.info.render.calls, tris: () => renderer.info.render.triangles,
  treePoint: () => { const [sx, sy] = orn.scale(), u = ((Math.atan2(camera.position.x, camera.position.z) / 6.283) + 1) % 1; return toScreen(surface(u, 0.35, sx, sy).p); },
  ornPoint: () => { if (!orn.mesh.count) return null; const m = new THREE.Matrix4(); orn.mesh.getMatrixAt(0, m); return toScreen(new THREE.Vector3().setFromMatrixPosition(m)); } };
