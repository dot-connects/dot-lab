// Reel capture for work #6: GPU headless Chrome, CDP virtual time, one JPEG per 1/30 s (smooth at any render speed),
// with the page's own sound (music box carol, campfire, chimes, steps) re-rendered offline in step (tools/sndrender.html).
// node tools/reelcap.mjs <OUT> <site URL> <play|count> [stride]
// v4 (operator 12-03, design/plan-v4.md A, DECISIONS D53-D54): one through-line, few words.
// play  = ONE unbroken shot: the dark star, back to me by the fire, my minute flies to the tree, and the tree grows as
//         everyone's hours go 0 -> 50 in 13 s (a time-lapse of the total only: window.__H stands in for the Worker's
//         total, the height and the growing are the game's; grow.json keeps hours and height per frame for the cut's
//         counter). While it grows: Santa's gift, hang it, a snowball fight. URL needs &santa=walk.
// count = the 12-24 night at 50 h, the game's own camera: 6..1, the gold wave, the star and 1.5 s of the show
//         (the cut stops before the star; the rest is there to see what comes when).
// v5 (operator 12-03, design/plan-v5.md, DECISIONS D55): a line of the story under every shot, a red stocking hung big,
//         and the two takes meet on the dark star: play ends with the camera up on it, count starts on it (the same rig)
//         and comes down to the game's camera as the 3 comes up.
// v6 (operator 12-03, design/plan-v6.md, DECISIONS D56): no star between the takes. play ends on the snowball shot, held
//         still after the last ball (the cut dissolves from there); count is the game's camera from the 5 on (number
//         hidden until the 3), with nobody standing between the camera and me. The snowball camera sits north of the
//         lamp post at 132 deg, which used to stand in the middle of the picture.
// v7 (operator 12-03, DECISIONS D57): "dizzy, and the move to Santa is choppy". (1) The page's rAF fired on the real
//         compositor clock, so a captured 1/30 s held 0, 1 or 2 game frames: whoever walked moved 0 / 8 / 16 cm a frame
//         under an even camera. Now the game's clock steps exactly once per captured frame (__t).
//         (2) No camera swings: every shot is still or drifts slowly, the camera jumps between shots off record and the
//         cut dissolves across (marks seat, santa, tree, snow = the first frame of a new shot). (3) The snowball fight is
//         seen from far out, the tree behind it, between the lamps at 132 and 192 deg; two throws, 3.7 s apart.
// probe = one still per snowball rig candidate (OUT/probe-N.jpg), to choose the camera without a take.
// hang  = v5 phase 1 (design/plan-v5.md): only the hang, for comparing ?impact=b and c in real footage. Off record: the
//         tree at 31 h, Santa's gift, the editor's red stocking sample. On record: the tap on the tree and 4.3 s after it,
//         the game's own camera, the same spot every take (remove the ornament between takes).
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
let id = 0, expired = null; const pend = {}, open = new Map();   // open: requests in flight (virtual time waits for them)
ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id && pend[m.id]) { pend[m.id](m); delete pend[m.id]; return; }
  if (m.method === "Emulation.virtualTimeBudgetExpired" && expired) { const f = expired; expired = null; f(); }
  if (m.method === "Network.requestWillBeSent") open.set(m.params.requestId, m.params.request.url); if (m.method === "Network.loadingFinished" || m.method === "Network.loadingFailed") open.delete(m.params.requestId);
  if (m.method === "Runtime.exceptionThrown") errors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text); };
// a call that never answers (seen now and then before the first frame, cause unknown) says which, and stops: run the take again
const send = (method, params = {}) => new Promise(r => { const i = ++id, w = setTimeout(() => { console.log("NO ANSWER in 90 s:", method, JSON.stringify(params).slice(0, 120), "frame", n); p.kill(); process.exit(4); }, 90000); pend[i] = m => { clearTimeout(w); r(m); }; ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async e => { const r = (await send("Runtime.evaluate", { expression: e, awaitPromise: true, returnByValue: true })).result; if (r?.exceptionDetails) errors.push("eval: " + (r.exceptionDetails.exception?.description || r.exceptionDetails.text)); return r?.result?.value; };
// a fetch that never ends holds virtual time for ever: after 60 real seconds say which, and stop
const adv = ms => new Promise(r => { const w = setTimeout(() => { console.log("STALLED at frame", n, "waiting for", JSON.stringify([...open.values()]), "errors", JSON.stringify(errors)); p.kill(); process.exit(2); }, 60000);
  expired = () => { clearTimeout(w); manual ? send("Runtime.evaluate", { expression: "new Promise(res=>{window.__t=performance.now();window.__done=res})", awaitPromise: true }).then(r) : r(); }; send("Emulation.setVirtualTimePolicy", { policy: "pauseIfNetworkFetchesPending", budget: ms }); });
let n = 0, tick = 0, H = SCENE === "count" ? 50 : SCENE === "hang" ? 31 : SCENE === "probe" ? 45 : 0, ramp = null; const marks = [], times = [], pos = [], grow = [];
// the camera: the game's own zoom, plus a rig (installed below) that can take over for close tracking shots.
// w = how much the rig rules (0 = the game's camera); it sits `back` metres out from me (away from the tree), `side`
// metres round, `h` up, and looks `ly` above me; s pulls the centre toward Santa, tl turns the gaze to the tree at ty.
const cam = { zoom: 1.55, w: 0, back: 5.5, side: 0, h: 2.3, ly: 0.9, s: 0, tl: 0, ty: 3 }; let tw = [];
const to = (goal, secs) => { for (const k in goal) { tw = tw.filter(x => x.k !== k); tw.push({ k, a: cam[k], b: goal[k], i: 0, n: Math.max(1, Math.round(secs * 30)) }); } };
// round me at arm's length to another side (a straight tween of back/side would cut through me);
// dip: come this much closer on the way (past the snowman at 95 deg)
const orbit = (back, side, secs, dip = 0) => { const a0 = Math.atan2(cam.side, cam.back), a1 = Math.atan2(side, back), r0 = Math.hypot(cam.side, cam.back), r1 = Math.hypot(side, back);
  tw = tw.filter(x => x.k !== "back" && x.k !== "side"); tw.push({ k: "back", i: 0, n: Math.max(1, Math.round(secs * 30)), f: u => { const a = a0 + (a1 - a0) * u, r = r0 + (r1 - r0) * u - dip * Math.sin(Math.PI * u); cam.back = r * Math.cos(a); cam.side = r * Math.sin(a); } }); };
const push = () => ev(`window.__H=${H};__dbg.setZoom(${cam.zoom.toFixed(4)});Object.assign(__rig,${JSON.stringify(cam)})`);
const frame = async () => {
  for (const x of tw) { const u = ++x.i / x.n, e = u * u * (3 - 2 * u); if (x.f) x.f(e); else cam[x.k] = x.a + (x.b - x.a) * e; } tw = tw.filter(x => x.i < x.n);
  if (ramp) H = ramp.to * Math.min(1, ++ramp.i / ramp.n);
  await push(); await adv(1000 / 30); if (tick++ % STRIDE) return;
  const [t, x, z, th] = await ev("[performance.now()/1000,__dbg.me.root.position.x,__dbg.me.root.position.z,__dbg.orn.scale()[1]*9.3]"); times.push(t); grow.push([+H.toFixed(2), +th.toFixed(3)]); pos.push([+x.toFixed(2), +z.toFixed(2)]);
  const r = await send("Page.captureScreenshot", { format: "jpeg", quality: 92 }); fs.writeFileSync(`${OUT}/f/${String(++n).padStart(5, "0")}.jpg`, Buffer.from(r.result.data, "base64")); };
const rec = async (secs, each) => { for (let i = 0, k = Math.round(secs * 30); i < k; i++) { if (each) await each(i); await frame(); } };
const recUntil = async (cond, max) => { let i = 0; for (; i < max * 30 && !(await ev(cond)); i++) await frame(); return i / 30; };
const skip = async secs => { for (let i = 0; i < secs * 30; i++) await adv(1000 / 30); };   // 1/30 s steps: the game caps a frame at 50 ms
const until = async (cond, max = 30) => { for (let i = 0; i < max * 30 && !(await ev(cond)); i++) await adv(1000 / 30); };
const mark = name => { marks.push([name, n + 1]); console.log("scene", name, n + 1); };
const touch = (type, x, y) => send("Input.dispatchTouchEvent", { type, touchPoints: type === "touchEnd" ? [] : [{ x, y }] });
const tap = async (x, y) => { await touch("touchStart", x, y); await adv(60); await touch("touchEnd"); };
const center = sel => ev(`(()=>{const r=document.querySelector(${JSON.stringify(sel)}).getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`);
const scr = expr => ev(`(()=>{const v=(${expr}).clone();v.project(__dbg.cam);return [Math.round((v.x+1)/2*innerWidth),Math.round((1-v.y)/2*innerHeight)]})()`);
const V = "__dbg.me.root.position.constructor";

await send("Runtime.enable"); await send("Page.enable"); await send("Network.enable");
// rAF hands the page the compositor's real frame time; the game must see virtual time, or it runs as fast as the capture is slow
await send("Page.addScriptToEvaluateOnNewDocument", { source: "window.__snd=[];{const r=requestAnimationFrame.bind(window);window.__man=false;window.requestAnimationFrame=cb=>r(()=>{const t=window.__man?window.__t:performance.now();cb(t);if(window.__done&&window.__man){const d=window.__done;window.__done=null;d();}});}" });
let manual = false;   // v7: from the pause on the game's clock is a number set here once per step (__t). The real rAF goes on firing as it likes (touch input needs it), but every frame between two steps sees the same time: dt 0, nothing moves. So the game takes exactly one step per captured frame
await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 693, deviceScaleFactor: 2.77, mobile: true });   // 1080x1920: the series frame screen is 9:16
await send("Emulation.setTouchEmulationEnabled", { enabled: true, maxTouchPoints: 2 });
await send("Page.navigate", { url: URL_ }); await sleep(2500);
await ev(`localStorage.setItem("mung.id", crypto.randomUUID().replace(/-/g,"")); localStorage.setItem("mung.intro","1")`);
await send("Page.reload"); await sleep(1500);
{ let up = false; for (let i = 0; i < 180 && !up; i++) { up = await ev("!!window.__dbg"); if (!up) await sleep(500); }   // a busy PC loads slowly: wait for the game itself, 90 s at most
  if (!up) { console.log("NOT LOADED in 90 s", JSON.stringify(errors)); p.kill(); process.exit(3); } errors.length = 0; await sleep(4000); }
await ev(`document.querySelector("#sheet .btn.wide")?.click()`);
await send("Emulation.setVirtualTimePolicy", { policy: "pause" });
await ev("window.__t=performance.now();window.__man=true"); manual = true;
await tap(...await center("#snd")); await skip(0.3);   // sound on, as a visitor would

// a clean picture (operator 12-02 + research: no game UI in the reel): only the 3D view and the countdown number
await ev(`document.head.append(Object.assign(document.createElement("style"),{textContent:"body *{visibility:hidden!important} canvas.reel,#bignum,#bignum *{visibility:visible!important}"})); __dbg.cam && document.querySelectorAll("canvas").forEach(c=>c.classList.add("reel"))`);   // the bag's ornament pictures are canvases too: only the ones here now
// the rig: the game places its camera once a frame and then calls updateMatrixWorld; step in there (no game code changed).
// It follows a smoothed copy of my position, so a start or a stop of mine never jerks the picture.
await ev(`(()=>{const cam=__dbg.cam,me=__dbg.me.root.position,P=me.constructor,up=cam.updateMatrixWorld,R=window.__rig={w:0},sp=me.clone(),last=new P(1e9,0,0),gp=new P(),c=new P(),gq=cam.quaternion.clone(),q=gq.clone();
cam.updateMatrixWorld=function(f){
  if(!this.position.equals(last)){
    if(R.path&&R.path.length){const t=__dbg.me.target;if(!t||Math.hypot(t.x-me.x,t.z-me.z)<0.35){const p=R.path.shift();__dbg.me.goTo(new P(p[0],0,p[1]));}}
    if(R.w>0){sp.lerp(me,0.26);gp.copy(this.position);gq.copy(this.quaternion);
      c.copy(sp);c.x+=R.ox||0;c.z+=R.oz||0;if(R.s>0){const s=__dbg.santa.walker.root.position;c.x+=(s.x-c.x)*R.s;c.z+=(s.z-c.z)*R.s;}
      const l=Math.hypot(c.x,c.z)||1,ox=c.x/l,oz=c.z/l;
      this.position.set(c.x+ox*R.back+oz*R.side,c.y+R.h,c.z+oz*R.back-ox*R.side);
      this.lookAt(c.x*(1-R.tl),(c.y+R.ly)*(1-R.tl)+R.ty*R.tl,c.z*(1-R.tl));
      q.copy(this.quaternion);this.position.lerpVectors(gp,this.position,R.w);this.quaternion.copy(gq).slerp(q,R.w);
    }else sp.copy(me);
    last.copy(this.position);
  }
  return up.call(this,f);};})()`);
// everyone's hours: the page reads window.__H where it would read the Worker's total (its 60 s poll cannot undo it)
await ev(`window.__H=${H};Object.defineProperty(__dbg.S,"totalHours",{get:()=>window.__H,set(){}})`);
const click = sel => ev(`(()=>{const b=document.querySelector(${JSON.stringify(sel)});b&&b.click();return !!b})()`);
// v3 (operator 12-03, design/plan-v3.md B): everything happens round the campfire at 155 deg, next to the fluff field.
// AT is the game's own polar helper (world.js): [x, z] at `deg` round the tree, `r` metres out.
const AT = (deg, r) => [+(Math.sin(deg * Math.PI / 180) * r).toFixed(2), +(Math.cos(deg * Math.PI / 180) * r).toFixed(2)];
// PB, PC are not the plan's AT(125, 12), AT(100, 12.5): that line runs into a lamp post (132 deg), its camera into the
// capsule machine, and the seat at 100 deg has a snowman (95 deg) between the camera and me
const SEAT = AT(155, 7.6), PA = (process.env.SNOW_ME || "162,11").split(",").map(Number).reduce((d, r) => AT(d, r)), PB = AT(115, 11), PC = AT(110, 14.5);   // my seat, the snowball spot, the walk
const walkTo = (...pts) => ev(`__rig.path=${JSON.stringify(pts)}`), ARRIVED = `!__rig.path.length && !__dbg.me.target`;
// v7: the snowball spot is out in the square at 162 deg, half way between the lamps at 132 and 192 deg (v6: AT(140, 8), 2.3 m
// from a lamp); the two I throw at stand between me and the tree; the camera is far out behind me, looking in at the tree
// v10 (operator 12-04: "too little snowball"): the two stand closer together (156 and 168 deg, 7.8 m; 1.6 m apart) and the
// camera is nearer (7.5 m back, 3.6 m up), centred between us (ox, oz). Out past 12 m the ground rises and the market stalls
// stand (probe pr10a), so the fight stays here
const atEnv = (k, d) => (process.env[k] || d).split(",").map(Number).reduce((a, r) => AT(a, r));
const SNOW_A = atEnv("SNOW_A", "156,7.8"), SNOW_B = atEnv("SNOW_B", "168,7.8");
const SNOW_MID = [((SNOW_A[0] + SNOW_B[0]) / 2 + PA[0]) / 2 - PA[0], ((SNOW_A[1] + SNOW_B[1]) / 2 + PA[1]) / 2 - PA[1]];
const SNOW_RIG = { w: 1, back: 7.5, side: 1.2, h: 3.6, ly: 1.1, s: 0, tl: 0, ox: SNOW_MID[0], oz: SNOW_MID[1], ...JSON.parse(process.env.SNOW_RIG || "{}") };
const snap = async goal => { tw = []; Object.assign(cam, goal); await push(); };   // a new shot: the camera is simply there (the cut dissolves)
const WALK = { w: 1, back: -6.3, side: -1.0, h: 2.4, ly: 0.55, s: 0, tl: 0 };   // from the tree side, looking out over me at the villagers and the fluff field I walk into

// the dark star close-up at the tree's height now: 2.6 m from the trunk on my side, a little above it (both takes)
const starRig = async () => { const [y, r] = await ev(`[__dbg.orn.scale()[1]*8.9,Math.hypot(__dbg.me.root.position.x,__dbg.me.root.position.z)]`); return { w: 1, tl: 1, s: 0, ty: +y.toFixed(2), back: +(2.6 - r).toFixed(2), side: 0.5, h: +(y + 0.45).toFixed(2), ly: 0.9 }; };
if (SCENE === "count") {
  // at my seat, the game's own lighting camera (low behind me from 15 s before, the gaze climbs with the wave)
  await ev(`__dbg.me.root.position.set(${SEAT[0]},0,${SEAT[1]}); __dbg.me.target=null`);
  const left = sec => `document.getElementById("banner").textContent.includes("00:00:${sec}")`, num = k => `document.getElementById("bignum").textContent==="${k}"`;
  await until(left("08"), 90); for (let i = 0; i < 90 && !(await ev(num(6))); i++) await adv(1000 / 30);
  console.log("tree", await ev(`__dbg.orn.scale()[1]*9.3`), "sitting", await ev(`__dbg.me.sitting`));
  // v6: the game's camera all the way. From the 5 on its number is hidden (the cut dissolves in here), back for the 3.
  // Off record, places only (as in the play take): whoever stands near me or between the camera and me, or walks
  // there, sits down beyond the fire, and nobody sets off on a new walk during the count.
  for (let i = 0; i < 150 && !(await ev(num(5))); i++) await adv(1000 / 30);
  await ev(`document.getElementById("bignum").style.opacity=0`);
  console.log("cleared", await ev(`(()=>{const L=__dbg.strangers.list,me=__dbg.me.root.position,F=${JSON.stringify(AT(155, 6))};
    const hold=(s,p,f,pose)=>{s.root.position.set(p[0],0,p[1]);s.target=null;s.path=null;s.toFire=null;s.talk=false;s.wait=45;s.pose=pose;s.root.rotation.y=Math.atan2(f[0]-p[0],f[1]-p[1]);};
    const ol=Math.hypot(me.x,me.z),ox=me.x/ol,oz=me.z/ol,seats=[[-75,1.7],[75,1.7],[-35,2.0],[48,2.4],[-55,3.0],[100,2.4],[20,3.2],[-100,2.6]];let moved=0,stopped=0;
    const inWay=(x,z)=>{const dx=x-me.x,dz=z-me.z,d=Math.hypot(dx,dz);return d<2.5||(d<9.5&&(dx*ox+dz*oz)/d>Math.cos(28*Math.PI/180));};
    for(const s of L){const p=s.root.position,t=s.target;
      if(inWay(p.x,p.z)){const [deg,r]=seats[moved++%seats.length],a=Math.atan2(-ox,-oz)+deg*Math.PI/180;hold(s,[F[0]+Math.sin(a)*r,F[1]+Math.cos(a)*r],F,"sit");}
      else if(t&&[...Array(13)].some((_,k)=>inWay(p.x+(t.x-p.x)*k/12,p.z+(t.z-p.z)*k/12))){s.target=null;s.path=null;s.wait=20;s.pose="stand";stopped++;}
      else if(!t)s.wait=Math.max(s.wait,20);}
    return {moved,stopped};})()`));
  await adv(1000 / 30); await adv(1000 / 30);
  mark("pre"); await recUntil(num(3), 3);
  await ev(`document.getElementById("bignum").style.opacity=""`);
  mark("three"); await recUntil(`__dbg.light().lightT>=0`, 5);
  mark("zero"); await recUntil(`__dbg.light().showT>=0`, 6);
  mark("lit"); console.log("at the star", JSON.stringify(await ev(`__dbg.light()`))); await rec(1.0);
} else if (SCENE === "probe") {
  await ev(`__dbg.me.root.position.set(${PA[0]},0,${PA[1]}); __dbg.me.target=null; __dbg.me.noSit=true`); await push(); await skip(8);
  await ev(`(()=>{const L=__dbg.strangers.list;[${JSON.stringify(SNOW_A)},${JSON.stringify(SNOW_B)}].forEach((p,i)=>{const s=L[i];s.root.position.set(p[0],0,p[1]);s.target=null;s.path=null;s.wait=99;s.pose="stand";});})()`);
  { await ev(`__dbg.me.goTo(new ${V}(${PA[0] + 2},0,${PA[1]}))`); const xs = []; for (let i = 0; i < 24; i++) { await adv(1000 / 30); xs.push(await ev(`__dbg.me.root.position.x`)); }
    console.log("walk steps, cm a frame:", xs.slice(1).map((x, i) => Math.round((x - xs[i]) * 100)).join(" ")); await ev(`__dbg.me.goTo(new ${V}(${PA[0]},0,${PA[1]}))`); await skip(2.5); }
  const rigs = JSON.parse(process.env.PROBE || "[]");
  for (let i = 0; i < rigs.length; i++) { Object.assign(cam, SNOW_RIG, rigs[i]); await push(); await skip(1.5); await push(); await adv(1000 / 30);
    const r = await send("Page.captureScreenshot", { format: "jpeg", quality: 85 }); fs.writeFileSync(`${OUT}/probe-${i}.jpg`, Buffer.from(r.result.data, "base64")); console.log("probe", i, JSON.stringify(rigs[i])); }
  p.kill(); process.exit(0);
} else if (SCENE === "hang") {
  await ev(`__dbg.me.root.position.set(${SEAT[0]},0,${SEAT[1]}); __dbg.me.target=null`); await push(); await skip(9);   // the tree eases up to 31 h
  await ev(`__dbg.santa.st.walkT=${(72 * Math.PI / 180 / 0.12).toFixed(2)};__dbg.santa.st.nearT=0`); await skip(0.5);
  await ev(`__dbg.approach("santa", __dbg.santa)`); await until(`__dbg.talk.open`, 12); await skip(0.5);
  console.log("santa buttons", await ev(`(()=>{const b=[...document.querySelectorAll("#talkBtns button")].find(x=>x.textContent.includes("🎁"));b&&b.click();return b?b.textContent:"NO GIFT"})()`)); await skip(1.4);
  // bag -> the gift -> red (the first swatch) -> the stocking sample -> hang
  const SMP = [...fs.readFileSync("site/js/ornstyle.js", "utf8").matchAll(/^  (\w+)\(p, c\)/gm)].map(m => m[1]).indexOf("stocking");
  await ev(`__dbg.talk.close()`); await click("#bagBtn"); await skip(0.2); await click("#sheet .grid .it"); await skip(0.3);
  console.log("stocking", SMP, await ev(`(()=>{const sw=document.querySelector("#sheet .sw"),sm=document.querySelectorAll("#sheet .smp")[${SMP}];sw&&sw.click();sm&&sm.click();return [!!sw,!!sm]})()`)); await skip(0.3);
  await ev(`[...document.querySelectorAll("#sheet .btn")].find(x=>!x.classList.contains("ghost")).click()`);
  await ev(`__dbg.me.goTo(new ${V}(${PA[0]},0,${PA[1]}))`); cam.zoom = 1.0; await push(); await skip(1.6);
  console.log("tree", await ev(`__dbg.orn.scale()[1]*9.3`));
  const turn = 80, hy = 3.6, K = 27;
  await touch("touchStart", 200, 450);
  for (let k = 1; k <= K; k++) { const u = k / K; await send("Input.dispatchTouchEvent", { type: "touchMove", touchPoints: [{ x: 200 + turn * u * u * (3 - 2 * u), y: 450 }] }); await adv(1000 / 30); }
  await touch("touchEnd"); await skip(0.5);
  mark("hang"); await rec(0.7);
  const c = await scr(`new ${V}(0,${hy},0)`); await tap(c[0], c[1]);
  mark("tap"); await rec(0.3);
  // a tap that did not hang (seen once, cause unknown): say what the page shows and tap once more a little higher
  if (!(await ev(`__dbg.light().focus`))) { console.log("NO FOCUS: tap", c, "toast", await ev(`document.getElementById("toast")?.textContent`), "walking", await ev(`!!__dbg.me.target`), "ui", await ev(`!!window.__uiOpen`));
    const c2 = await scr(`new ${V}(0,${hy + 0.4},0)`); await tap(c2[0], c2[1]); mark("tap"); await rec(0.3); }
  console.log("hung", await ev(`__dbg.light().focus ? "ok" : "NO FOCUS"`)); await rec(4.0);
} else {
  // off record: sit by the fire and let the village settle
  await ev(`__dbg.me.root.position.set(${SEAT[0]},0,${SEAT[1]}); __dbg.me.target=null`);
  Object.assign(cam, { zoom: 1.3, w: 1, tl: 1, ty: 4.05, back: -5.3, side: 0.5, h: 4.5 }); await push(); await skip(6);   // on the dark star
  // off record, the staging (places only: what everyone does is the game's): two villagers stand beyond the fire for
  // the snowball fight (A, B), four stand together at the edge of the fluff field, where I walk past (G), and whoever
  // stands on me or between me and the camera, or is walking there, sits down at the far side of the fire (operator
  // 12-03: the first shot had villagers on top of me). Santa is put at 72 deg (v3: 95, with 3.3 s less before I get up): he strolls in, stops 5 m from me (his
  // own rule) and is there when I get up.
  const A = SNOW_A, B = SNOW_B, G = [[10.2, -7.6], [11.9, -6.6], [11.6, -9.0], [9.6, -8.8]];
  console.log("staged", await ev(`(()=>{const L=__dbg.strangers.list,me=__dbg.me.root.position,F=${JSON.stringify(AT(155, 6))},PA=${JSON.stringify(PA)};
    const hold=(s,p,f,pose)=>{s.root.position.set(p[0],0,p[1]);s.target=null;s.path=null;s.toFire=null;s.talk=false;s.wait=45;s.pose=pose;s.root.rotation.y=Math.atan2(f[0]-p[0],f[1]-p[1]);};
    hold(L[0],${JSON.stringify(A)},PA,"stand");hold(L[1],${JSON.stringify(B)},PA,"stand");
    ${JSON.stringify(G)}.forEach((g,i)=>hold(L[2+i],g,i%2?[10.6,-7.6]:[8.5,-5.2],"stand"));
    const ol=Math.hypot(me.x,me.z),ox=me.x/ol,oz=me.z/ol,seats=[[-75,1.7],[75,1.7],[-35,2.0],[48,2.4],[-55,3.0],[100,2.4]];let moved=0;
    const inWay=(x,z)=>{const dx=x-me.x,dz=z-me.z,d=Math.hypot(dx,dz);return d<2.5||(d<9.5&&(dx*ox+dz*oz)/d>Math.cos(25*Math.PI/180));};
    for(const s of L.slice(6)){const p=s.root.position,t=s.target;
      if(inWay(p.x,p.z)){const [deg,r]=seats[moved++%seats.length],a=Math.atan2(-ox,-oz)+deg*Math.PI/180;hold(s,[F[0]+Math.sin(a)*r,F[1]+Math.cos(a)*r],F,"sit");}
      else if(t&&[...Array(13)].some((_,k)=>inWay(p.x+(t.x-p.x)*k/12,p.z+(t.z-p.z)*k/12))){s.target=null;s.path=null;s.wait=20;s.pose="stand";}}
    __dbg.santa.st.walkT=${(72 * Math.PI / 180 / 0.12).toFixed(2)};__dbg.santa.st.nearT=0;
    // snowballs in the air, and how many of them were not mine (thrown back at me)
    const balls=__dbg.scene.children.filter(m=>m.isMesh&&!m.visible&&m.geometry.type==="SphereGeometry"&&m.geometry.parameters.radius===0.13),up=new Set();window.__back=0;
    window.__ballsUp=()=>{let n=0;for(const m of balls){if(!m.visible){up.delete(m);continue;}n++;if(!up.has(m)){up.add(m);if(Math.hypot(m.position.x-me.x,m.position.z-me.z)>1.5)__back++;}}return n;};
    // fluffs (the game scales them 2.4): at least three within 5 m of the walk's corner
    const fl=__dbg.scene.children.filter(o=>o.isObject3D&&!o.isMesh&&Math.abs(o.scale.x-2.4)<1e-3),PB=${JSON.stringify(PB)},dPB=o=>Math.hypot(o.position.x-PB[0],o.position.z-PB[1]);
    fl.sort((a,b)=>dPB(a)-dPB(b));const nearN=fl.filter(o=>dPB(o)<5).length,spots=[[11.2,-8.8],[11.8,-6.2],[10.0,-9.8]];
    for(let i=nearN;i<3&&i<fl.length;i++)fl[i].position.set(spots[i][0],fl[i].position.y,spots[i][1]);
    window.__fl=fl;return {moved,balls:balls.length,fluffs:fl.length,nearPB:nearN};})()`));
  await skip(0.5);
  // 1. the dark star, and back along the tree to me by the fire  2. a slow drift while my minute flies to the tree
  // (sixty real seconds of sitting, less the wait)  3. the same view, still: the tree grows with everyone's hours
  console.log("tree", await ev(`__dbg.orn.scale()[1]*9.3`), "sitting", await ev(`__dbg.me.sitting`));
  await ev(`__dbg.me.sitStart=__dbg.T()-60+3.7`);
  mark("star"); to({ h: cam.h + 0.12, side: cam.side + 0.1 }, 1.8); await rec(1.8);   // the dark star, a breath of drift
  await snap({ back: 6.2, side: -1.4, h: 2.0, ty: 3.5 }); await adv(1000 / 30);
  mark("seat"); to({ back: 6.4, ty: 3.65 }, 1.0); await rec(1.0);
  mark("push"); to({ back: 7.0, ty: 4.1 }, 3.9); await rec(3.9);
  mark("grow"); ramp = { to: 50, i: 0, n: Math.round(14.5 * 30) }; await rec(4.3);
  // 4. Santa: off record I get up and walk over, and the camera is beside us (v6: it swung round in 2.6 s). The gift
  // (its card is hidden; he hops, it jingles)
  console.log("santa at", await ev(`[__dbg.santa.walker.root.position.x,__dbg.santa.walker.root.position.z,__dbg.santa.st.phase]`));
  // wide enough that both of us stand well inside the frame; from behind my shoulder, so it is his face and not his sack
  await ev(`__dbg.approach("santa", __dbg.santa)`); await snap({ tl: 0, s: 0.5, back: 0.3, side: 7.4, h: 2.4, ly: 1.5 });   // ly: his hat and the gift over it stay under the caption
  await until(`__dbg.talk.open`, 8); await skip(0.8);   // arrived, and the camera's follow has come to rest
  mark("santa"); to({ side: 7.1 }, 3.0); await rec(0.8);
  // the gift button is the one with the 🎁 (the main button can be "Bye" when Santa has nothing yet)
  const gave = await ev(`(()=>{const b=[...document.querySelectorAll("#talkBtns button")].find(x=>x.textContent.includes("🎁"));b&&b.click();return b?b.textContent:[...document.querySelectorAll("#talkBtns button")].map(x=>x.textContent).join("|")})()`);
  if (!String(gave).includes("🎁")) { console.log("NO GIFT (the Worker did not say canGift): take again", gave); p.kill(); process.exit(5); }
  const SP = `__dbg.santa.walker.root.position`;
  console.log("santa buttons", gave, "me", await scr(`__dbg.me.root.position.clone().setY(1)`), "santa", await scr(`${SP}.clone().setY(1)`), "hat", await scr(`${SP}.clone().setY(2.2)`), "of 390x693"); await rec(1.7);
  // 5. hang it: bag -> the ornament -> hang (all hidden); the camera lifts to the whole tree. The game sends me to the
  // tree's front (0, 6.5), the far side from here; a tap on the ground still walks in hang mode, so I go to PA instead
  await ev(`__dbg.talk.close()`); await click("#bagBtn"); await rec(0.2); await click("#sheet .grid .it"); await rec(0.2);
  // v5: red (the first swatch), the stocking sample
  const SMP = [...fs.readFileSync("site/js/ornstyle.js", "utf8").matchAll(/^  (\w+)\(p, c\)/gm)].map(m => m[1]).indexOf("stocking");
  console.log("stocking", SMP, await ev(`(()=>{const sw=document.querySelector("#sheet .sw"),sm=document.querySelectorAll("#sheet .smp")[${SMP}];sw&&sw.click();sm&&sm.click();return [!!sw,!!sm]})()`)); await rec(0.1);
  await ev(`[...document.querySelectorAll("#sheet .btn")].find(x=>!x.classList.contains("ghost")).click()`);
  await ev(`__dbg.me.goTo(new ${V}(${PA[0]},0,${PA[1]}))`);
  // v7: off record the camera is the game's again (the whole tree) and the tree is turned to the spot; then it stands
  cam.zoom = 1.0; await snap({ w: 0, s: 0 }); await skip(0.4);
  // a new spot every take (operator 12-03: every take hung it in the same place, so they piled up): a sideways drag
  // turns the tree a random amount, then the tap lands at a random height on the tree's middle column
  const turn = 80, hy = 3.6, K = 21;   // v5: the spot the phase-1 takes proved (the take's ornament is removed after, so nothing piles up)
  await touch("touchStart", 200, 450);
  for (let k = 1; k <= K; k++) { const u = k / K; await send("Input.dispatchTouchEvent", { type: "touchMove", touchPoints: [{ x: 200 + turn * u * u * (3 - 2 * u), y: 450 }] }); await adv(1000 / 30); }
  await touch("touchEnd"); await skip(1.0);
  mark("tree"); await rec(0.9);
  const c = await scr(`new ${V}(0,${hy.toFixed(2)},0)`); console.log("hang spot", turn, hy.toFixed(2));
  await tap(c[0], c[1]); mark("tap"); await rec(0.3);
  if (!(await ev(`__dbg.light().focus`))) { console.log("NO FOCUS: tap again"); const c2 = await scr(`new ${V}(0,${(hy + 0.4).toFixed(2)},0)`); await tap(c2[0], c2[1]); mark("tap"); await rec(0.3); }
  console.log("hung", await ev(`__dbg.light().focus ? "ok" : "NO FOCUS"`)); await rec(1.9);   // the whole visit: the stocking big, lit, swinging
  // 6. the snowball fight (the game's own mode, the button's function): on from here, so the village's first throw at
  // me (3 s after it starts, the game's rule) lands inside the shot
  await rec(0.4);
  // while the picture is on the ornament: Santa, who would walk his round straight through the snowball fight (and
  // whose fat tap target would catch my throws), is put on the far side of the tree, if he is out of the picture
  console.log("santa moved", await ev(`(()=>{const v=${SP}.clone().setY(1).project(__dbg.cam),seen=v.z<1&&Math.abs(v.x)<1.15&&Math.abs(v.y)<1.3;__dbg.santa.st.walkT=${(250 * Math.PI / 180 / 0.12).toFixed(2)};return seen?"IN THE PICTURE":"unseen"})()`));
  // v7: from far out in the square, still: my back small, the two of them and the tree beyond. Two throws 3.7 s apart
  // (v6: three in 1.2 s, from close behind me); whoever is hit may throw one back (the game's rule)
  // v10 (operator 12-04: "too little snowball"): A and B stand again where they were staged, facing me, just before the shot
  await ev(`(()=>{const L=__dbg.strangers.list,me=__dbg.me.root.position;[${JSON.stringify(SNOW_A)},${JSON.stringify(SNOW_B)}].forEach((p,i)=>{const s=L[i];s.root.position.set(p[0],0,p[1]);s.target=null;s.path=null;s.toFire=null;s.talk=false;s.wait=60;s.pose="stand";s.root.rotation.y=Math.atan2(me.x-p[0],me.z-p[1]);});})()`);
  await snap(SNOW_RIG); await skip(1.0);
  console.log("at the spot", await ev(`[__dbg.me.root.position.x.toFixed(2),__dbg.me.root.position.z.toFixed(2),!__dbg.me.target]`));
  // v10: I throw three times (A, B, A); only B throws back, and hits me: one hit on me. The village's own throws are off
  await ev(`__dbg.SNOW_SCRIPT.auto=false;__dbg.SNOW_SCRIPT.replies=[[false],[true,true],[false]]`);
  await ev(`__dbg.setSnow(true)`);
  mark("snow"); to({ back: SNOW_RIG.back + 0.5 }, 7);   // a very slow drift back
  const head = i => scr(`__dbg.strangers.list[${i}].root.position.clone().setY(1)`);
  let flying = 0; const shots = [];   // two taps (one frame long each): A, then B
  const AT_I = { 12: 0, 66: 1, 150: 0 };   // frame -> thrower: B's reply lands on me between my second and third
  await rec(6.0, async i => { if (i in AT_I) { const h = await head(AT_I[i]); shots.push(h); await touch("touchStart", h[0], h[1]); } else if (i - 1 in AT_I) await touch("touchEnd"); flying = await ev(`__ballsUp()`); });
  for (let i = 0; i < 45 && flying; i++) { await frame(); flying = await ev(`__ballsUp()`); }   // never cut on a ball in the air
  console.log("snow taps", JSON.stringify(shots), "thrown back", await ev(`__back`), "replies left", await ev(`__dbg.SNOW_SCRIPT.replies.length`)); await ev(`__dbg.setSnow(false)`);
  // v6: no star. Still for 0.8 s after the last ball has landed, then 0.7 s more for the cut's dissolve into the count take
  for (let i = 0; i < 45 && (await ev(`__ballsUp()`)); i++) await frame();   // a ball thrown back after the mode went off
  await rec(0.6);
  // v9 (operator 12-04): then a short walk among the fluffs ("산책도 하다 보면,"). Off record I stand at 140 deg on my
  // way to PB, the fluffs and the four villagers are set round the walk again (they wander in 20 s), and the camera is
  // the WALK rig: from the tree side, over me, out at the fluff field I walk into
  await ev(`(()=>{const me=__dbg.me;me.root.position.set(${AT(140, 11)[0]},0,${AT(140, 11)[1]});me.target=null;__rig.path=[];
    const spots=[[11.0,-6.4],[12.6,-3.6],[10.2,-2.4],[13.2,-6.8],[9.4,-7.4]];window.__fl.slice(0,spots.length).forEach((o,i)=>o.position.set(spots[i][0],o.position.y,spots[i][1]));
    const L=__dbg.strangers.list,G=${JSON.stringify([[10.2, -7.6], [11.9, -6.6], [11.6, -9.0], [9.6, -8.8]])};
    G.forEach((g,i)=>{const s=L[2+i];s.root.position.set(g[0],0,g[1]);s.target=null;s.path=null;s.toFire=null;s.talk=false;s.wait=30;s.pose="stand";});})()`);
  await snap(WALK); await skip(0.3);
  mark("walk"); await walkTo(PB, PC); to({ side: WALK.side - 0.6 }, 4.5); await rec(4.5);
  mark("end");
}
fs.writeFileSync(`${OUT}/pos.json`, JSON.stringify(pos)); fs.writeFileSync(`${OUT}/grow.json`, JSON.stringify(grow));
fs.writeFileSync(`${OUT}/marks.json`, JSON.stringify(marks)); fs.writeFileSync(`${OUT}/times.json`, JSON.stringify(times));
// the sound: the same sound.js in an OfflineAudioContext, fed the recorded calls; WAV time 0 = the sound-on tap
const snd = await ev("__snd"), t0 = snd.find(e => e[1] === "toggle")[0];
fs.writeFileSync(`${OUT}/sound.json`, JSON.stringify({ t0, snd }));
manual = false; await send("Emulation.setVirtualTimePolicy", { policy: "advance" });
await send("Page.navigate", { url: new URL("/tools/sndrender.html", URL_).href }); await sleep(3000);
const b64 = await ev(`(async()=>{for(let i=0;i<50&&!window.ready;i++)await new Promise(r=>setTimeout(r,100));return render(${JSON.stringify(snd)}, ${times.at(-1) - t0 + 1})})()`);
if (typeof b64 === "string") fs.writeFileSync(`${OUT}/sound.wav`, Buffer.from(b64, "base64")); else console.log("no sound.wav (the cut renders its own from sound.json)");
fs.writeFileSync(`${OUT}/err.txt`, errors.join("\n"));
console.log("frames", n, "sound", !!b64, "errors", errors.length); p.kill(); process.exit(0);
