// talk / chat / snowball / photo with real CDP touch
import { spawn } from "node:child_process";
import fs from "node:fs";
const [OUT, URL_] = process.argv.slice(2);
fs.mkdirSync(OUT, { recursive: true });
const CH = "C:/Program Files/Google/Chrome/Application/chrome.exe", DP = 9384;
const p = spawn(CH, ["--headless=new", `--remote-debugging-port=${DP}`, `--user-data-dir=${OUT}/prof`, "--window-size=500,1000", "--use-angle=swiftshader", "--enable-unsafe-swiftshader", "about:blank"], { stdio: "ignore" });
const sleep = ms => new Promise(r => setTimeout(r, ms)); const errors = [], log = [];
let tg; for (let i = 0; i < 80 && !tg; i++) { try { tg = (await (await fetch(`http://127.0.0.1:${DP}/json`)).json()).find(x => x.type === "page"); } catch {} if (!tg) await sleep(250); }
const ws = new WebSocket(tg.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r);
let id = 0; const pend = {};
ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id && pend[m.id]) { pend[m.id](m); delete pend[m.id]; return; }
  if (m.method === "Runtime.exceptionThrown") errors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text);
  if (m.method === "Runtime.consoleAPICalled" && m.params.type === "error") errors.push(m.params.args.map(a => a.value ?? a.description).join(" ").slice(0, 300)); };
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend[i] = r; ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async e => { const r = (await send("Runtime.evaluate", { expression: e, awaitPromise: true, returnByValue: true })).result; if (r?.exceptionDetails) errors.push("eval: " + (r.exceptionDetails.exception?.description || r.exceptionDetails.text)); return r?.result?.value; };
const shot = async n => { const r = await send("Page.captureScreenshot", { format: "png" }); fs.writeFileSync(`${OUT}/${n}.png`, Buffer.from(r.result.data, "base64")); };
const touch = async (type, x, y) => send("Input.dispatchTouchEvent", { type, touchPoints: type === "touchEnd" ? [] : [{ x, y }] });
const tap = async (x, y) => { await touch("touchStart", x, y); await sleep(40); await touch("touchEnd"); await sleep(150); };
const center = async sel => ev(`(()=>{const r=document.querySelector(${JSON.stringify(sel)}).getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]})()`);
const scr = expr => ev(`(()=>{const v=(${expr}).clone();v.project(__dbg.cam);return [Math.round((v.x+1)/2*innerWidth),Math.round((1-v.y)/2*innerHeight)]})()`);
await send("Runtime.enable"); await send("Page.navigate", { url: URL_ });
for (let i = 0; i < 60 && !(await ev("window.__ready")); i++) await sleep(500);
for (const n of process.argv[4].split(",")) {
  const r = await ev(`__cut(${JSON.stringify(n)})`);
  if (r?.png) fs.writeFileSync(`${OUT}/cut-${n}.png`, Buffer.from(r.png.split(",")[1], "base64"));
  console.log(n, JSON.stringify(r?.found));
}
console.log(errors.join("\n")); p.kill(); process.exit(0);
