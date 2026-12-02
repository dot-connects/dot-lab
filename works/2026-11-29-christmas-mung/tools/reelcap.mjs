// Reel capture for work #6: GPU headless Chrome, CDP virtual time, one JPEG per 1/30 s (smooth at any render speed),
// with the page's own sound (music box carol, campfire, chimes, steps) re-rendered offline in step (tools/sndrender.html).
// node tools/reelcap.mjs <OUT> <site URL> <play|count>
// play  = a night in the village: sit and watch the tree, Santa's gift, hang it, fluffs roaming and one arriving
// count = the 12-24 countdown 10..1 (the page's ?now clock), cut before the lighting and the fireworks (operator 12-02)
// Out: OUT/f/00001.jpg ..., OUT/times.json (each frame's page time, s), OUT/marks.json, OUT/sound.wav (from sound-on).
import { spawn } from "node:child_process";
import fs from "node:fs";
const [OUT, URL_, SCENE] = process.argv.slice(2);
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
let n = 0; const marks = [], times = [];
const frame = async () => { await adv(1000 / 30); times.push(await ev("performance.now() / 1000"));
  const r = await send("Page.captureScreenshot", { format: "jpeg", quality: 92 }); fs.writeFileSync(`${OUT}/f/${String(++n).padStart(5, "0")}.jpg`, Buffer.from(r.result.data, "base64")); };
const rec = async (secs, each) => { for (let i = 0, k = Math.round(secs * 30); i < k; i++) { if (each) await each(i); await frame(); } };
const skip = async secs => { for (let i = 0; i < secs * 10; i++) await adv(100); };
const until = async (cond, max = 30) => { for (let i = 0; i < max * 10 && !(await ev(cond)); i++) await adv(100); };
const mark = name => { marks.push([name, n + 1]); console.log("scene", name, n + 1); };
const touch = (type, x, y) => send("Input.dispatchTouchEvent", { type, touchPoints: type === "touchEnd" ? [] : [{ x, y }] });
const tap = async (x, y) => { await touch("touchStart", x, y); await adv(60); await touch("touchEnd"); };
const center = sel => ev(`(()=>{const r=document.querySelector(${JSON.stringify(sel)}).getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`);
const scr = expr => ev(`(()=>{const v=(${expr}).clone();v.project(__dbg.cam);return [Math.round((v.x+1)/2*innerWidth),Math.round((1-v.y)/2*innerHeight)]})()`);
const V = "__dbg.me.root.position.constructor";
const CAT = { kind: "cat", main: "#dcdddc", second: "#c2ad9d", third: "#605e5e", top: "#bababa", bottom: "#dddddd", bald: false };
const DOG = { kind: "dog", main: "#e9d2b0", second: "#b07a4a", third: null, top: "#d9bf98", bottom: "#f1e2c8", bald: false };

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

if (SCENE === "count") {
  // sit facing the tree a few metres out; record from the "10" until the number goes, before the star lights
  await ev(`__dbg.me.root.position.set(0,0,9); __dbg.me.target=null; __dbg.setZoom(0.9)`);
  await until(`document.getElementById("bignum").textContent === "10" && document.getElementById("bignum").classList.contains("on")`, 60);
  mark("count");
  for (let i = 0; i < 400 && await ev(`document.getElementById("bignum").classList.contains("on")`); i++) await frame();
} else {
  // 1. sit by the fire facing the tree: mung, lights flying to the tree, +1분, the crackle
  await ev(`__dbg.me.root.position.set(2.6,0,7.4); __dbg.me.target=null; __dbg.setZoom(0.85)`); await skip(2);
  // two fluffs already in the village (they roam; seen later)
  await ev(`__dbg.arriveReal(${JSON.stringify(DOG)}, 31)`); await skip(0.5); await ev(`__dbg.arriveReal(${JSON.stringify(CAT)}, 32)`); await skip(3);
  // walk the last steps to the fire and sit; slow push-in while the minute flies to the tree
  await ev(`__dbg.me.root.position.set(2.6,0,10.2); __dbg.me.target=null; __dbg.setZoom(0.95)`); await skip(1);
  await ev(`__dbg.me.goTo(new ${V}(2.6,0,7.4))`); await until(`__dbg.me.root.position.z < 8.3`, 10);
  mark("sit"); await rec(10, async i => { await ev(`__dbg.setZoom(${(0.95 - 0.25 * i / 300).toFixed(4)})`); });
  // 2. Santa (walk phase only): walk over off-record, then the gift
  await until(`__dbg.santa.st.phase === "walk"`, 240);
  await ev(`__dbg.approach("santa", __dbg.santa)`); await until(`__dbg.talk.open`, 40);
  mark("santa"); await rec(1.5);
  await tap(...await center("#talkBtns button.main")); await rec(2.2);
  await ev(`__dbg.talk.close()`); await skip(0.3);
  // 3. the bag -> the ornament as it comes -> hang it on the tree
  await tap(...await center("#bagBtn")); await skip(0.5);
  mark("bag"); await rec(0.7);
  await tap(...await center("#sheet .grid .it")); await rec(1.0);
  await tap(...await ev(`(()=>{const b=[...document.querySelectorAll("#sheet .btn")].find(x=>!x.classList.contains("ghost"));b.scrollIntoView({block:"center"});const r=b.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`));
  await until(`!__dbg.me.target`, 20); await skip(0.3);
  mark("hang"); const c = await scr(`new ${V}(0,3.2,0)`);
  await rec(0.5);
  await tap(c[0], c[1] + 20); await rec(2.0); await ev(`__dbg.setZoom(0.8)`); await rec(1.2);
  // 4. fluffs: walk out among them, then a new one pops out of a snow puff
  // 4. one pet photo (the booth's real before/after), then a fluff pops out of a snow puff and roams
  await ev(`__dbg.openBooth()`); await skip(0.4);
  mark("booth"); await rec(1.4);
  await ev(`[...document.querySelectorAll("#sheet .btn")].at(-1).click(); __dbg.setZoom(0.75)`); await skip(0.8);
  await ev(`__dbg.arriveReal(${JSON.stringify(CAT)}, 38)`); mark("arrive"); await rec(6);
}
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
