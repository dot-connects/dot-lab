// Render one sound track for a cut reel: node tools/sndmix.mjs <events.json> <seconds> <out.wav> [site origin]
// events.json = [[seconds, name, ...args]] on the reel's clock, first a "toggle" at 0, so the music-box carol runs
// unbroken across the cuts while each cut keeps its own fire level and chimes (tools/sndrender.html does the audio).
import { spawn } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
const [EV, SECS, OUTW, ORIGIN = "http://127.0.0.1:8791"] = process.argv.slice(2);
const CH = "C:/Program Files/Google/Chrome/Application/chrome.exe", DP = 9440 + Math.floor(Math.random() * 400);
const prof = fs.mkdtempSync(`${os.tmpdir()}/sndmix-`);
const p = spawn(CH, ["--headless=new", `--remote-debugging-port=${DP}`, `--user-data-dir=${prof}`, "--mute-audio", "about:blank"], { stdio: "ignore" });
const sleep = ms => new Promise(r => setTimeout(r, ms));
let tg; for (let i = 0; i < 80 && !tg; i++) { try { tg = (await (await fetch(`http://127.0.0.1:${DP}/json`)).json()).find(x => x.type === "page"); } catch {} if (!tg) await sleep(250); }
const ws = new WebSocket(tg.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r);
let id = 0; const pend = {};
ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id && pend[m.id]) { pend[m.id](m); delete pend[m.id]; } };
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend[i] = r; ws.send(JSON.stringify({ id: i, method, params })); });
await send("Page.enable");
await send("Page.navigate", { url: `${ORIGIN}/tools/sndrender.html?b=${Date.now()}` }); await sleep(3000);
const events = fs.readFileSync(EV, "utf8");
const r = await send("Runtime.evaluate", { expression: `(async()=>{for(let i=0;i<50&&!window.ready;i++)await new Promise(r=>setTimeout(r,100));try{return await render(${events}, ${Number(SECS)})}catch(e){return "ERR "+e.stack}})()`, awaitPromise: true, returnByValue: true });
const v = r.result?.result?.value;
if (typeof v !== "string" || v.startsWith("ERR")) { console.error("render failed:", String(v).slice(0, 300)); p.kill(); process.exit(1); }
fs.writeFileSync(OUTW, Buffer.from(v, "base64")); console.log(OUTW);
p.kill(); process.exit(0);
