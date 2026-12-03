// Reel capture for work #6: GPU headless Chrome, CDP virtual time, one JPEG per 1/30 s (smooth at any render speed),
// with the page's own sound (music box carol, campfire, chimes, steps) re-rendered offline in step (tools/sndrender.html).
// node tools/reelcap.mjs <OUT> <site URL> <play|count> [stride]
// play  = ONE unbroken shot (operator 12-03: the cuts were choppy): sit by the fire while my minute flies to the tree,
//         stand up, walk to Santa, the gift, hang it, a snowball fight, walk past villagers and fluffs. URL needs &santa=walk.
// count = the 12-24 night: walking too (so the cut can dissolve walk into walk), sit, the countdown 10..1 (the page's
//         ?now clock, e.g. now=12-24T23:59:05), stopped at 0: the lighting and the fireworks are never recorded.
// stride = keep only every n-th frame (a quick framing preview; the page still steps 1/30 s).
// Out: OUT/f/00001.jpg ..., OUT/times.json (each frame's page time, s), OUT/pos.json (my x, z per frame),
//      OUT/marks.json, OUT/sound.wav (from sound-on).
import { spawn } from "node:child_process";
import fs from "node:fs";
const [OUT, URL_, SCENE, STRIDE = 1] = process.argv.slice(2);
fs.mkdirSync(`${OUT}/f`, { recursive: true });
const CH = "C:/Program Files/Google/Chrome/Application/chrome.exe", DP = 9440 + Math.floor(Math.random() * 400);   // a killed run can leave its Chrome holding the port
const p = spawn(CH, ["--headless=new", "--enable-gpu", "--use-angle=d3d11", "--ignore-gpu-blocklist", `--remote-debugging-port=${DP}`,
  `--user-data-dir=${OUT}/prof`, "--window-size=500,1000", "--autoplay-policy=no-user-gesture-required", "--mute-audio", "about:blank"], { stdio: "ignore" });
const sleep = ms => new Promise(r => setTimeout(r, ms)); const errors = [];
let tg; for (let i = 0; i < 80 && !tg; i++) { try { tg = (await (await fetch(`http://127.0.0.1:${DP}/json`)).json()).find(x => x.type === "page"); } catch {} if (!tg) await sleep(250); }
const ws = new WebSocket(tg.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r);
let id = 0, expired = null; const pend = {};
ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id && pend[m.id]) { pend[m.id](m); delete pend[m.id]; return; }
  if (m.method === "Emulation.virtualTimeBudgetExpired" && expired) { const f = expired; expired = null; f(); }
  if (m.method === "Runtime.exceptionThrown") errors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text); };
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend[i] = r; ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async e => { const r = (await send("Runtime.evaluate", { expression: e, awaitPromise: true, returnByValue: true })).result; if (r?.exceptionDetails) errors.push("eval: " + (r.exceptionDetails.exception?.description || r.exceptionDetails.text)); return r?.result?.value; };
const adv = ms => new Promise(r => { expired = r; send("Emulation.setVirtualTimePolicy", { policy: "pauseIfNetworkFetchesPending", budget: ms }); });
let n = 0, tick = 0; const marks = [], times = [], pos = [];
// the camera: the game's own zoom, plus a rig (installed below) that can take over for close tracking shots.
// w = how much the rig rules (0 = the game's camera); it sits `back` metres out from me (away from the tree), `side`
// metres round, `h` up, and looks `ly` above me; s pulls the centre toward Santa, tl turns the gaze to the tree at ty.
const cam = { zoom: 1.55, w: 0, back: 5.5, side: 0, h: 2.3, ly: 0.9, s: 0, tl: 0, ty: 3 }; let tw = [];
const to = (goal, secs) => { for (const k in goal) { tw = tw.filter(x => x.k !== k); tw.push({ k, a: cam[k], b: goal[k], i: 0, n: Math.max(1, Math.round(secs * 30)) }); } };
// round me at arm's length to another side (a straight tween of back/side would cut through me);
// dip: come this much closer on the way (past the snowman at 95 deg)
const orbit = (back, side, secs, dip = 0) => { const a0 = Math.atan2(cam.side, cam.back), a1 = Math.atan2(side, back), r0 = Math.hypot(cam.side, cam.back), r1 = Math.hypot(side, back);
  tw = tw.filter(x => x.k !== "back" && x.k !== "side"); tw.push({ k: "back", i: 0, n: Math.max(1, Math.round(secs * 30)), f: u => { const a = a0 + (a1 - a0) * u, r = r0 + (r1 - r0) * u - dip * Math.sin(Math.PI * u); cam.back = r * Math.cos(a); cam.side = r * Math.sin(a); } }); };
const push = () => ev(`__dbg.setZoom(${cam.zoom.toFixed(4)});Object.assign(__rig,${JSON.stringify(cam)})`);
const frame = async () => {
  for (const x of tw) { const u = ++x.i / x.n, e = u * u * (3 - 2 * u); if (x.f) x.f(e); else cam[x.k] = x.a + (x.b - x.a) * e; } tw = tw.filter(x => x.i < x.n);
  await push(); await adv(1000 / 30); if (tick++ % STRIDE) return;
  const [t, x, z] = await ev("[performance.now()/1000,__dbg.me.root.position.x,__dbg.me.root.position.z]"); times.push(t); pos.push([+x.toFixed(2), +z.toFixed(2)]);
  const r = await send("Page.captureScreenshot", { format: "jpeg", quality: 92 }); fs.writeFileSync(`${OUT}/f/${String(++n).padStart(5, "0")}.jpg`, Buffer.from(r.result.data, "base64")); };
const rec = async (secs, each) => { for (let i = 0, k = Math.round(secs * 30); i < k; i++) { if (each) await each(i); await frame(); } };
const recUntil = async (cond, max) => { let i = 0; for (; i < max * 30 && !(await ev(cond)); i++) await frame(); return i / 30; };
const skip = async secs => { for (let i = 0; i < secs * 10; i++) await adv(100); };
const until = async (cond, max = 30) => { for (let i = 0; i < max * 10 && !(await ev(cond)); i++) await adv(100); };
const mark = name => { marks.push([name, n + 1]); console.log("scene", name, n + 1); };
const touch = (type, x, y) => send("Input.dispatchTouchEvent", { type, touchPoints: type === "touchEnd" ? [] : [{ x, y }] });
const tap = async (x, y) => { await touch("touchStart", x, y); await adv(60); await touch("touchEnd"); };
const center = sel => ev(`(()=>{const r=document.querySelector(${JSON.stringify(sel)}).getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`);
const scr = expr => ev(`(()=>{const v=(${expr}).clone();v.project(__dbg.cam);return [Math.round((v.x+1)/2*innerWidth),Math.round((1-v.y)/2*innerHeight)]})()`);
const V = "__dbg.me.root.position.constructor";

await send("Runtime.enable"); await send("Page.enable");
// rAF hands the page the compositor's real frame time; the game must see virtual time, or it runs as fast as the capture is slow
await send("Page.addScriptToEvaluateOnNewDocument", { source: "window.__snd=[];{const r=requestAnimationFrame.bind(window);window.requestAnimationFrame=cb=>r(()=>cb(performance.now()));}" });
await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 693, deviceScaleFactor: 2.77, mobile: true });   // 1080x1920: the series frame screen is 9:16
await send("Emulation.setTouchEmulationEnabled", { enabled: true, maxTouchPoints: 2 });
await send("Page.navigate", { url: URL_ }); await sleep(2500);
await ev(`localStorage.setItem("mung.id", crypto.randomUUID().replace(/-/g,"")); localStorage.setItem("mung.intro","1")`);
await send("Page.reload"); await sleep(10000);
await ev(`document.querySelector("#sheet .btn.wide")?.click()`);
await send("Emulation.setVirtualTimePolicy", { policy: "pause" });
await tap(...await center("#snd")); await skip(0.3);   // sound on, as a visitor would

// a clean picture (operator 12-02 + research: no game UI in the reel): only the 3D view and the countdown number
await ev(`document.head.append(Object.assign(document.createElement("style"),{textContent:"body *{visibility:hidden!important} canvas.reel,#bignum,#bignum *{visibility:visible!important}"})); __dbg.cam && document.querySelectorAll("canvas").forEach(c=>c.classList.add("reel"))`);   // the bag's ornament pictures are canvases too: only the ones here now
// the rig: the game places its camera once a frame and then calls updateMatrixWorld; step in there (no game code changed).
// It follows a smoothed copy of my position, so a start or a stop of mine never jerks the picture.
await ev(`(()=>{const cam=__dbg.cam,me=__dbg.me.root.position,P=me.constructor,up=cam.updateMatrixWorld,R=window.__rig={w:0},sp=me.clone(),last=new P(1e9,0,0),gp=new P(),c=new P(),gq=cam.quaternion.clone(),q=gq.clone();
cam.updateMatrixWorld=function(f){
  if(!this.position.equals(last)){
    if(R.path&&R.path.length){const t=__dbg.me.target;if(!t||Math.hypot(t.x-me.x,t.z-me.z)<0.35){const p=R.path.shift();__dbg.me.goTo(new P(p[0],0,p[1]));}}
    if(R.w>0){sp.lerp(me,0.14);gp.copy(this.position);gq.copy(this.quaternion);
      c.copy(sp);if(R.s>0){const s=__dbg.santa.walker.root.position;c.x+=(s.x-c.x)*R.s;c.z+=(s.z-c.z)*R.s;}
      const l=Math.hypot(c.x,c.z)||1,ox=c.x/l,oz=c.z/l;
      this.position.set(c.x+ox*R.back+oz*R.side,c.y+R.h,c.z+oz*R.back-ox*R.side);
      this.lookAt(c.x*(1-R.tl),(c.y+R.ly)*(1-R.tl)+R.ty*R.tl,c.z*(1-R.tl));
      q.copy(this.quaternion);this.position.lerpVectors(gp,this.position,R.w);this.quaternion.copy(gq).slerp(q,R.w);
    }else sp.copy(me);
    last.copy(this.position);
  }
  return up.call(this,f);};})()`);
const click = sel => ev(`(()=>{const b=document.querySelector(${JSON.stringify(sel)});b&&b.click();return !!b})()`);
// v3 (operator 12-03, design/plan-v3.md B): everything happens round the campfire at 155 deg, next to the fluff field.
// AT is the game's own polar helper (world.js): [x, z] at `deg` round the tree, `r` metres out.
const AT = (deg, r) => [+(Math.sin(deg * Math.PI / 180) * r).toFixed(2), +(Math.cos(deg * Math.PI / 180) * r).toFixed(2)];
// PB, PC are not the plan's AT(125, 12), AT(100, 12.5): that line runs into a lamp post (132 deg), its camera into the
// capsule machine, and the seat at 100 deg has a snowman (95 deg) between the camera and me
const SEAT = AT(155, 7.6), PA = AT(140, 8), PB = AT(115, 11), PC = AT(110, 14.5);   // my seat, the snowball spot, the walk
const walkTo = (...pts) => ev(`__rig.path=${JSON.stringify(pts)}`), ARRIVED = `!__rig.path.length && !__dbg.me.target`;
const WALK = { w: 1, back: -6.3, side: -1.0, h: 2.4, ly: 0.55, s: 0, tl: 0 };   // from the tree side, looking out over me at the villagers and the fluff field I walk into

if (SCENE === "count") {
  // walking already, seen from behind as the play take leaves me (so the one cut can dissolve my back into my back),
  // but on the way back to my seat by the fire: the field the play take ends in is no place to watch the tree from
  // (far off, a snowman and the fluffs between). The banner (hidden) carries the clock.
  const K0 = AT(150, 11.5);
  Object.assign(cam, WALK, { back: -WALK.back, zoom: 1.0 }); await push();
  await ev(`__dbg.me.root.position.set(${K0[0]},0,${K0[1]}); __dbg.me.target=null`);
  const left = sec => `document.getElementById("banner").textContent.includes("00:00:${sec}")`;
  await until(left(11), 90); await walkTo(SEAT); await skip(0.3);   // 4 m: I am still walking when the 10 comes up
  const ty = await ev(`__dbg.orn.scale()[1]*9.3`); console.log("tree", ty);
  mark("walk"); await rec(0.4);
  // the camera looks up from me to the tree before the 10 lands on me; I stop, sit down facing the tree, and it
  // creeps in and looks further up as the numbers fall
  mark("count"); to({ tl: 1, ty: ty * 0.45 }, 1.2); to({ back: 5.6, side: -1.3, h: 2.2 }, 2.6); await rec(2.6);
  to({ back: 4.8, side: -1.0, h: 1.9, ty: ty * 0.6 }, 8.5);
  for (let i = 0; i < 400 && !(await ev(`document.getElementById("bignum").classList.contains("on")`)); i++) await frame();
  for (let i = 0; i < 400 && await ev(`document.getElementById("bignum").classList.contains("on")`); i++) await frame();
} else {
  // off record: sit by the fire and let the village settle
  await ev(`__dbg.me.root.position.set(${SEAT[0]},0,${SEAT[1]}); __dbg.me.target=null`);
  cam.zoom = 1.62; await push(); await skip(6);
  // off record, the staging (places only: what everyone does is the game's): two villagers stand beyond the fire for
  // the snowball fight (A, B), four stand together at the edge of the fluff field, where I walk past (G), and whoever
  // stands on me or between me and the camera, or is walking there, sits down at the far side of the fire (operator
  // 12-03: the first shot had villagers on top of me). Santa is put at 95 deg: he strolls in, stops 5 m from me (his
  // own rule) and is there when I get up.
  const A = [1.0, -4.7], B = [0.2, -8.0], G = [[10.2, -7.6], [11.9, -6.6], [11.6, -9.0], [9.6, -8.8]];
  console.log("staged", await ev(`(()=>{const L=__dbg.strangers.list,me=__dbg.me.root.position,F=${JSON.stringify(AT(155, 6))},PA=${JSON.stringify(PA)};
    const hold=(s,p,f,pose)=>{s.root.position.set(p[0],0,p[1]);s.target=null;s.path=null;s.toFire=null;s.talk=false;s.wait=45;s.pose=pose;s.root.rotation.y=Math.atan2(f[0]-p[0],f[1]-p[1]);};
    hold(L[0],${JSON.stringify(A)},PA,"stand");hold(L[1],${JSON.stringify(B)},PA,"stand");
    ${JSON.stringify(G)}.forEach((g,i)=>hold(L[2+i],g,i%2?[10.6,-7.6]:[8.5,-5.2],"stand"));
    const ol=Math.hypot(me.x,me.z),ox=me.x/ol,oz=me.z/ol,seats=[[-75,1.7],[75,1.7],[-35,2.0],[48,2.4],[-55,3.0],[100,2.4]];let moved=0;
    const inWay=(x,z)=>{const dx=x-me.x,dz=z-me.z,d=Math.hypot(dx,dz);return d<2.5||(d<6&&(dx*ox+dz*oz)/d>Math.cos(25*Math.PI/180));};
    for(const s of L.slice(6)){const p=s.root.position,t=s.target;
      if(inWay(p.x,p.z)){const [deg,r]=seats[moved++%seats.length],a=Math.atan2(-ox,-oz)+deg*Math.PI/180;hold(s,[F[0]+Math.sin(a)*r,F[1]+Math.cos(a)*r],F,"sit");}
      else if(t&&[...Array(13)].some((_,k)=>inWay(p.x+(t.x-p.x)*k/12,p.z+(t.z-p.z)*k/12))){s.target=null;s.path=null;s.wait=20;s.pose="stand";}}
    __dbg.santa.st.walkT=${(95 * Math.PI / 180 / 0.12).toFixed(2)};__dbg.santa.st.nearT=0;
    // snowballs in the air, and how many of them were not mine (thrown back at me)
    const balls=__dbg.scene.children.filter(m=>m.isMesh&&!m.visible&&m.geometry.type==="SphereGeometry"&&m.geometry.parameters.radius===0.13),up=new Set();window.__back=0;
    window.__ballsUp=()=>{let n=0;for(const m of balls){if(!m.visible){up.delete(m);continue;}n++;if(!up.has(m)){up.add(m);if(Math.hypot(m.position.x-me.x,m.position.z-me.z)>1.5)__back++;}}return n;};
    // fluffs (the game scales them 2.4): at least three within 5 m of the walk's corner
    const fl=__dbg.scene.children.filter(o=>o.isObject3D&&!o.isMesh&&Math.abs(o.scale.x-2.4)<1e-3),PB=${JSON.stringify(PB)},dPB=o=>Math.hypot(o.position.x-PB[0],o.position.z-PB[1]);
    fl.sort((a,b)=>dPB(a)-dPB(b));const nearN=fl.filter(o=>dPB(o)<5).length,spots=[[11.2,-8.8],[11.8,-6.2],[10.0,-9.8]];
    for(let i=nearN;i<3&&i<fl.length;i++)fl[i].position.set(spots[i][0],fl[i].position.y,spots[i][1]);
    window.__fl=fl;return {moved,balls:balls.length,fluffs:fl.length,nearPB:nearN};})()`));
  await skip(0.5);
  // 1. the whole village, me small by the fire  2. slow push in while my minute flies to the tree (the minute is set
  // to end 2 s in: sixty real seconds of sitting, less the wait)  3. back out: the tree answers, one tree for everyone
  await ev(`__dbg.me.sitStart=__dbg.T()-58`);
  mark("wide"); to({ zoom: 1.5 }, 1.6); await rec(1.6);
  mark("push"); to({ zoom: 0.9 }, 3.0); await rec(3.0);
  mark("crowd"); to({ zoom: 1.25 }, 2.2); await rec(1.7);
  // 4. Santa: I get up and walk over, the camera drops in beside me; the gift (its card is hidden; he hops, it jingles)
  console.log("santa at", await ev(`[__dbg.santa.walker.root.position.x,__dbg.santa.walker.root.position.z,__dbg.santa.st.phase]`));
  to({ w: 1, back: 5.5, side: 2.5, h: 2.0, ly: 0.7 }, 1.4); await rec(0.4);
  // wide enough that both of us stand well inside the frame (operator 12-03: v2 was too close, we were at the edges);
  // from behind my shoulder, so it is his face and not his sack (the plan's side -1.6 was v2's, mirrored: his back)
  mark("santa"); await ev(`__dbg.approach("santa", __dbg.santa)`); to({ s: 0.5, back: 0.3, side: 7.4, h: 2.4, ly: 1.5 }, 2.0);   // ly: his hat and the gift over it stay under the caption
  console.log("to santa", await recUntil(`__dbg.talk.open`, 8)); await rec(0.5);
  // the gift button is the one with the 🎁 (the main button can be "Bye" when Santa has nothing yet)
  const gave = await ev(`(()=>{const b=[...document.querySelectorAll("#talkBtns button")].find(x=>x.textContent.includes("🎁"));b&&b.click();return b?b.textContent:[...document.querySelectorAll("#talkBtns button")].map(x=>x.textContent).join("|")})()`);
  const SP = `__dbg.santa.walker.root.position`;
  console.log("santa buttons", gave, "me", await scr(`__dbg.me.root.position.clone().setY(1)`), "santa", await scr(`${SP}.clone().setY(1)`), "hat", await scr(`${SP}.clone().setY(2.2)`), "of 390x693"); await rec(1.4);
  // 5. hang it: bag -> the ornament -> hang (all hidden); the camera lifts to the whole tree. The game sends me to the
  // tree's front (0, 6.5), the far side from here; a tap on the ground still walks in hang mode, so I go to PA instead
  await ev(`__dbg.talk.close()`); await click("#bagBtn"); await rec(0.2); await click("#sheet .grid .it"); await rec(0.2);
  await ev(`[...document.querySelectorAll("#sheet .btn")].find(x=>!x.classList.contains("ghost")).click()`);
  await ev(`__dbg.me.goTo(new ${V}(${PA[0]},0,${PA[1]}))`);
  mark("hang"); to({ w: 0, s: 0 }, 1.2); cam.zoom = 1.0; await rec(0.7);
  // a new spot every take (operator 12-03: every take hung it in the same place, so they piled up): a sideways drag
  // turns the tree a random amount, then the tap lands at a random height on the tree's middle column
  const turn = (Math.random() < 0.5 ? -1 : 1) * Math.round(40 + Math.random() * 110),   // > 14 px, or it is a tap
    hy = 2.4 + Math.random() * 1.6, K = 27;   // not low: the visit to a low ornament looks at the campfire instead
  await touch("touchStart", 200, 450);
  for (let k = 1; k <= K; k++) { const u = k / K; await send("Input.dispatchTouchEvent", { type: "touchMove", touchPoints: [{ x: 200 + turn * u * u * (3 - 2 * u), y: 450 }] }); await frame(); }
  await touch("touchEnd"); await rec(0.5);
  const c = await scr(`new ${V}(0,${hy.toFixed(2)},0)`); console.log("hang spot", turn, hy.toFixed(2));
  await tap(c[0], c[1]); await rec(0.3); console.log("hung", await ev(`__dbg.light().focus ? "ok" : "NO FOCUS"`));
  // 6. the snowball fight (the game's own mode, the button's function): on from here, so the village's first throw at
  // me (3 s after it starts, the game's rule) lands inside the shot
  await ev(`__dbg.setSnow(true)`); await rec(0.7);
  // while the picture is on the ornament: Santa, who would walk his round straight through the snowball fight (and
  // whose fat tap target would catch my throws), is put on the far side of the tree, if he is out of the picture
  console.log("santa moved", await ev(`(()=>{const v=${SP}.clone().setY(1).project(__dbg.cam),seen=v.z<1&&Math.abs(v.x)<1.15&&Math.abs(v.y)<1.3;__dbg.santa.st.walkT=${(250 * Math.PI / 180 / 0.12).toFixed(2)};return seen?"IN THE PICTURE":"unseen"})()`));
  // from the field side: my back, the two of them beyond the fire, the balls crossing the whole picture
  to({ w: 1, back: 3.5, side: -5.5, h: 2.6, ly: 0.8, s: 0 }, 1.2); await rec(1.0);
  console.log("at the spot", await ev(`[__dbg.me.root.position.x.toFixed(2),__dbg.me.root.position.z.toFixed(2),!__dbg.me.target]`));
  mark("snow");
  const head = i => scr(`__dbg.strangers.list[${i}].root.position.clone().setY(1)`);
  let flying = 0; const shots = [];   // three taps (one frame long each): A, B, A
  await rec(3.4, async i => { if (i % 18 === 0 && i < 54) { const h = await head(i === 18 ? 1 : 0); shots.push(h); await touch("touchStart", h[0], h[1]); } else if (i % 18 === 1 && i < 56) await touch("touchEnd"); flying = await ev(`__ballsUp()`); });
  for (let i = 0; i < 18 && flying; i++) { await frame(); flying = await ev(`__ballsUp()`); }   // never cut on a ball in the air
  console.log("snow taps", JSON.stringify(shots), "thrown back", await ev(`__back`)); await ev(`__dbg.setSnow(false)`);
  // 7. a slow walk past the villagers and the fluffs (operator 12-03); the camera swings round to walk ahead of me
  console.log("fluffs near the corner", await ev(`__fl.filter(o=>Math.hypot(o.position.x-(${PB[0]}),o.position.z-(${PB[1]}))<5).length`));
  mark("walk"); await walkTo(PB, PC); orbit(WALK.back, WALK.side, 2.0, 2.5); to({ h: WALK.h, ly: WALK.ly }, 2.0);
  console.log("walk", await recUntil(ARRIVED, 6));
}
fs.writeFileSync(`${OUT}/pos.json`, JSON.stringify(pos));
fs.writeFileSync(`${OUT}/marks.json`, JSON.stringify(marks)); fs.writeFileSync(`${OUT}/times.json`, JSON.stringify(times));
// the sound: the same sound.js in an OfflineAudioContext, fed the recorded calls; WAV time 0 = the sound-on tap
const snd = await ev("__snd"), t0 = snd.find(e => e[1] === "toggle")[0];
fs.writeFileSync(`${OUT}/sound.json`, JSON.stringify({ t0, snd }));
await send("Emulation.setVirtualTimePolicy", { policy: "advance" });
await send("Page.navigate", { url: new URL("/tools/sndrender.html", URL_).href }); await sleep(3000);
const b64 = await ev(`(async()=>{for(let i=0;i<50&&!window.ready;i++)await new Promise(r=>setTimeout(r,100));return render(${JSON.stringify(snd)}, ${times.at(-1) - t0 + 1})})()`);
if (b64) fs.writeFileSync(`${OUT}/sound.wav`, Buffer.from(b64, "base64"));
fs.writeFileSync(`${OUT}/err.txt`, errors.join("\n"));
console.log("frames", n, "sound", !!b64, "errors", errors.length); p.kill(); process.exit(0);
