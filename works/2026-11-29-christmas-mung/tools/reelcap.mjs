// Reel capture for work #5: GPU headless Chrome, CDP virtual time, one JPEG per 1/30 s (smooth at any render speed).
// node tools/reelcap.mjs <OUT> <site URL> <play|light>
// play  = a night in the village: sit (lights fly), Santa's gift, draw a star, hang it, a fluff from a photo
// light = 12-25 00:00 lighting + fireworks (the page's ?now clock)
// Frames: OUT/f/00001.jpg ...; scene starts in OUT/marks.json. Off-record waits advance time without capture.
import { spawn } from "node:child_process";
import fs from "node:fs";
const [OUT, URL_, SCENE] = process.argv.slice(2);
fs.mkdirSync(`${OUT}/f`, { recursive: true });
const CH = "C:/Program Files/Google/Chrome/Application/chrome.exe", DP = 9440 + Math.floor(Math.random() * 400);   // a killed run can leave its Chrome holding the port
const p = spawn(CH, ["--headless=new", "--enable-gpu", "--use-angle=d3d11", "--ignore-gpu-blocklist", `--remote-debugging-port=${DP}`,
  `--user-data-dir=${OUT}/prof`, "--window-size=500,1000", "--autoplay-policy=no-user-gesture-required", "about:blank"], { stdio: "ignore" });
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
let n = 0; const marks = [];
const rec = async (secs, each) => { for (let i = 0, k = Math.round(secs * 30); i < k; i++) { if (each) await each(i); await adv(1000 / 30);
  const r = await send("Page.captureScreenshot", { format: "jpeg", quality: 92 }); fs.writeFileSync(`${OUT}/f/${String(++n).padStart(5, "0")}.jpg`, Buffer.from(r.result.data, "base64")); } };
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
await send("Page.addScriptToEvaluateOnNewDocument", { source: "{const r=requestAnimationFrame.bind(window);window.requestAnimationFrame=cb=>r(()=>cb(performance.now()));}" });
await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 693, deviceScaleFactor: 2.77   /* 1080x1920: the series frame screen is 9:16 */, mobile: true });
await send("Emulation.setTouchEmulationEnabled", { enabled: true, maxTouchPoints: 2 });
await send("Page.navigate", { url: URL_ }); await sleep(2500);
await ev(`localStorage.setItem("mung.id", crypto.randomUUID().replace(/-/g,"")); localStorage.setItem("mung.intro","1")`);
await send("Page.reload"); await sleep(10000);
await ev(`document.querySelector("#sheet .btn.wide")?.click()`);
await send("Emulation.setVirtualTimePolicy", { policy: "pause" });
await ev(`__dbg.S.sitters = ["JP","US","BR","DE","MX","FR","KR"]`);   // staged: other countries sitting (local Worker has only us)

if (SCENE === "light") {
  // sit facing the tree a few metres out, then the lighting at 00:00 and the show
  await ev(`__dbg.me.root.position.set(0,0,9); __dbg.me.target=null`); await skip(4);
  mark("light"); await rec(40);
} else {
  // 1. sit by the fire: lights fly to the tree, +mm, flags
  await ev(`__dbg.me.root.position.set(3.3,0,7.6); __dbg.me.target=null; __dbg.setZoom(0.8)`); await skip(4.5);
  mark("sit"); await rec(7);
  // 2. Santa (walk phase only): walk over off-record, then the gift
  await until(`__dbg.santa.st.phase === "walk"`, 240);
  await ev(`__dbg.approach("santa", __dbg.santa)`); await until(`__dbg.talk.open`, 40);
  mark("santa"); await rec(1.6);
  await tap(...await center("#talkBtns button.main")); await rec(2.2);
  await ev(`__dbg.talk.close()`); await skip(0.5);
  // 3. the bag -> draw a star in gold -> hang
  await tap(...await center("#bagBtn")); await skip(0.6);
  mark("bag"); await rec(0.8);
  await tap(...await center("#sheet .grid .it")); await rec(0.8);
  // a clean pad (the item opens on its sample picture), then gold: the third swatch
  await ev(`[...document.querySelectorAll("#sheet .tool")].at(-1).click()`);
  await tap(...await ev(`(()=>{const b=document.querySelectorAll("#sheet .sw")[2];const r=b.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`));
  const pad = await ev(`(()=>{const c=document.querySelector("#sheet canvas.pad");c.scrollIntoView({block:"center"});const r=c.getBoundingClientRect();return [r.x,r.y,r.width,r.height]})()`);
  const star = [...Array(11)].map((_, i) => { const a = -Math.PI / 2 + i * Math.PI * 4 / 5; return [0.5 + 0.36 * Math.cos(a), 0.53 + 0.36 * Math.sin(a)]; });
  const path = []; for (let s = 0; s < 10; s++) for (let k = 0; k < 6; k++) { const [a, b] = [star[s], star[s + 1]], u = k / 6; path.push([pad[0] + pad[2] * (a[0] + (b[0] - a[0]) * u), pad[1] + pad[3] * (a[1] + (b[1] - a[1]) * u)]); }
  path.push([pad[0] + pad[2] * star[10][0], pad[1] + pad[3] * star[10][1]]);
  mark("draw"); await touch("touchStart", ...path[0]);
  await rec(path.length / 30 + 0.1, async i => { if (i > 0 && i < path.length) await touch("touchMove", ...path[i]); if (i === path.length) await touch("touchEnd"); });
  await touch("touchEnd"); await rec(1.0);
  await tap(...await ev(`(()=>{const b=[...document.querySelectorAll("#sheet .btn")].find(x=>!x.classList.contains("ghost"));b.scrollIntoView({block:"center"});const r=b.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`));
  await until(`!__dbg.me.target`, 20); await skip(0.4);
  // 4. turn the tree a little, then tap it to hang
  mark("hang"); const c = await scr(`new ${V}(0,3.2,0)`);
  await touch("touchStart", c[0] + 90, c[1] + 60);
  await rec(0.6, async i => { await touch("touchMove", c[0] + 90 - i * 9, c[1] + 60); });
  await touch("touchEnd"); await rec(0.3);
  await tap(c[0], c[1] + 20); await rec(2.0); await ev(`__dbg.setZoom(0.8)`); await rec(1.5);
  // 5. the fluff booth: the sheet with the real before/after, then a calico fluff out of a snow puff
  await ev(`__dbg.openBooth()`); await skip(0.4);
  mark("booth"); await rec(1.6);
  await ev(`[...document.querySelectorAll("#sheet .btn")].at(-1).click(); __dbg.setZoom(0.75)`); await skip(1.2);
  await ev(`__dbg.arriveReal(${JSON.stringify({ kind: "cat", main: "#dcdddc", second: "#c2ad9d", third: "#605e5e", top: "#bababa", bottom: "#dddddd", bald: false })}, 38)`);
  await rec(4.5);
}
fs.writeFileSync(`${OUT}/marks.json`, JSON.stringify(marks)); fs.writeFileSync(`${OUT}/err.txt`, errors.join("\n"));
console.log("frames", n, "errors", errors.length); p.kill(); process.exit(0);
