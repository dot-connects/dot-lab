// Reel capture for work #6: GPU headless Chrome, CDP virtual time, one JPEG per 1/30 s (smooth at any render speed),
// with the page's own sound (music box carol, campfire, chimes, steps) re-rendered offline in step (tools/sndrender.html).
// node tools/reelcap.mjs <OUT> <site URL> <play|count> [stride]
// play  = ONE unbroken shot (operator 12-03: the cuts were choppy): sit by the fire while my minute flies to the tree,
//         stand up, walk to Santa, the gift, walk to the tree, hang it, walk off along the lamps. URL needs &santa=walk.
// count = the 12-24 night: the same walk (so the cut can dissolve walk into walk), sit, the countdown 10..1 (the page's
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
const push = () => ev(`__dbg.setZoom(${cam.zoom.toFixed(4)});Object.assign(__rig,${JSON.stringify(cam)})`);
const frame = async () => {
  for (const x of tw) { const u = ++x.i / x.n; cam[x.k] = x.a + (x.b - x.a) * u * u * (3 - 2 * u); } tw = tw.filter(x => x.i < x.n);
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
// the walk both takes share: from the tree's front (where hanging leaves me) round past a lamp to a seat with a clear
// view of the tree. __rig.path hands me the next point just before I arrive, so the walking pose never breaks.
const WA = [0, 6.5], WB = [-4.5, 7.6], WC = [-7.6, 2.9];
const walkTo = (...pts) => ev(`__rig.path=${JSON.stringify(pts)}`), ARRIVED = `!__rig.path.length && !__dbg.me.target`;
const WALK = { w: 1, back: 4.2, side: -4.2, h: 1.9, ly: 0.55, s: 0, tl: 0 };   // well ahead of me, looking back: my face, my feet, my footprints

if (SCENE === "count") {
  // on the walk already, the rig as the play take left it; the banner (hidden) carries the clock
  Object.assign(cam, WALK, { zoom: 1.0 }); await push();
  await ev(`__dbg.me.root.position.set(${WB[0] + 1.94},0,${WB[1] - 0.47}); __dbg.me.target=null`);
  const left = sec => `document.getElementById("banner").textContent.includes("00:00:${sec}")`;
  await until(left(15), 90); await walkTo(WB, WC);   // 7.7 m to go = 3.2 s: I arrive with two seconds to spare
  await until(left(14), 5);
  mark("walk"); const walked = await recUntil(`Math.hypot(__dbg.me.root.position.x-(${WC[0]}),__dbg.me.root.position.z-(${WC[1]}))<1.2`, 5); console.log("count walk", walked);
  // I stop and sit facing the tree; the camera comes round from my face to behind my shoulder (the tree comes into
  // view), then creeps in and looks up as the numbers fall
  const ty = await ev(`__dbg.orn.scale()[1]*9.3`); console.log("tree", ty);
  mark("count"); to({ back: 5.6, side: -1.3, h: 2.2, tl: 1, ty: ty * 0.45 }, 2.6); await rec(2.6);
  to({ back: 4.4, h: 1.9, ty: ty * 0.6 }, 8.5);
  for (let i = 0; i < 400 && !(await ev(`document.getElementById("bignum").classList.contains("on")`)); i++) await frame();
  for (let i = 0; i < 400 && await ev(`document.getElementById("bignum").classList.contains("on")`); i++) await frame();
} else {
  // off record: sit by the fire; Santa set on his round so that he strolls past me in the opening and is a short
  // walk away when I get up (he stops 3 s for anyone within 5 m, so he is put down inside that and let go again)
  await ev(`__dbg.me.root.position.set(2.6,0,7.4); __dbg.me.target=null; __dbg.santa.st.walkT=${((6.283 + 0.2) / 0.12).toFixed(2)}`);   // further back the camera ends up inside a house
  cam.zoom = 1.62; await push(); await skip(6);
  // 1. the whole village, me small by the fire  2. slow push in while my minute flies to the tree (the minute is set
  // to end 2 s in: sixty real seconds of sitting, less the wait)  3. back out: the tree answers, one tree for everyone
  await ev(`__dbg.me.sitStart=__dbg.T()-58`);
  mark("wide"); to({ zoom: 1.5 }, 1.8); await rec(1.8);
  mark("push"); to({ zoom: 0.9 }, 3.6); await rec(3.6);
  mark("crowd"); to({ zoom: 1.25 }, 2.2); await rec(1.7);
  // 4. Santa: I get up and walk over, the camera drops in beside me; the gift (its card is hidden; he hops, it jingles)
  console.log("santa at", await ev(`[__dbg.santa.walker.root.position.x,__dbg.santa.walker.root.position.z,__dbg.santa.st.phase]`));
  to({ w: 1, back: 6.0, side: 0, h: 2.0, ly: 0.7 }, 1.4); await rec(0.4);   // side on: my steps show, the tree stays behind us
  mark("santa"); await ev(`__dbg.approach("santa", __dbg.santa)`); to({ s: 0.5, back: 2.6, side: -3.2, h: 1.9 }, 2.0);   // round behind my shoulder: his face, not his back (and the lamps stay out)
  console.log("to santa", await recUntil(`__dbg.talk.open`, 8)); await rec(0.5);
  // the gift button is the one with the 🎁 (the main button can be "Bye" when Santa has nothing yet)
  const gave = await ev(`(()=>{const b=[...document.querySelectorAll("#talkBtns button")].find(x=>x.textContent.includes("🎁"));b&&b.click();return b?b.textContent:[...document.querySelectorAll("#talkBtns button")].map(x=>x.textContent).join("|")})()`);
  console.log("santa buttons", gave); await rec(1.4);
  // 5. hang it: bag -> the ornament -> hang (all hidden); I walk to the tree as the camera lifts to the whole tree
  await ev(`__dbg.talk.close()`); await click("#bagBtn"); await rec(0.2); await click("#sheet .grid .it"); await rec(0.2);
  await ev(`[...document.querySelectorAll("#sheet .btn")].find(x=>!x.classList.contains("ghost")).click()`);
  mark("hang"); to({ w: 0, s: 0 }, 1.2); cam.zoom = 1.0; await rec(0.7);
  // a new spot every take (operator 12-03: every take hung it in the same place, so they piled up): a sideways drag
  // turns the tree a random amount, then the tap lands at a random height on the tree's middle column
  const turn = (Math.random() < 0.5 ? -1 : 1) * Math.round(40 + Math.random() * 110),   // > 14 px, or it is a tap
    hy = 1.6 + Math.random() * 2.4, K = 27;
  await touch("touchStart", 200, 450);
  for (let k = 1; k <= K; k++) { const u = k / K; await send("Input.dispatchTouchEvent", { type: "touchMove", touchPoints: [{ x: 200 + turn * u * u * (3 - 2 * u), y: 450 }] }); await frame(); }
  await touch("touchEnd"); await rec(0.5);
  const c = await scr(`new ${V}(0,${hy.toFixed(2)},0)`); console.log("hang spot", turn, hy.toFixed(2));
  await tap(c[0], c[1]); await rec(1.0); console.log("hung", await ev(`__dbg.light().focus ? "ok" : "NO FOCUS"`));
  await rec(1.0);
  // 6. a slow walk through the village (operator 12-02: no pets, peaceful; 12-03: show me walking): off along the
  // lamps, the camera coming down from the ornament to walk beside me
  mark("walk"); await walkTo(WB, WC); to(WALK, 1.6);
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
