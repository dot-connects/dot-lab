import { spawn } from "node:child_process";
import fs from "node:fs";
const OUT = process.argv[2];
const CH = "C:/Program Files/Google/Chrome/Application/chrome.exe", DP = 9611;
const p = spawn(CH, ["--headless=new", "--enable-gpu", "--use-angle=d3d11", "--ignore-gpu-blocklist", `--remote-debugging-port=${DP}`, `--user-data-dir=${OUT}/prof`, "--window-size=500,1000", "about:blank"], { stdio: "ignore" });
const sleep = ms => new Promise(r => setTimeout(r, ms)); const errors = [];
let tg; for (let i = 0; i < 120 && !tg; i++) { try { tg = (await (await fetch(`http://127.0.0.1:${DP}/json`)).json()).find(x => x.type === "page"); } catch {} if (!tg) await sleep(250); }
const ws = new WebSocket(tg.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r);
let id = 0; const pend = {};
ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id && pend[m.id]) { pend[m.id](m); delete pend[m.id]; return; }
  if (m.method === "Runtime.exceptionThrown") errors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text); };
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend[i] = r; ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async e => (await send("Runtime.evaluate", { expression: e, awaitPromise: true, returnByValue: true })).result?.result?.value;
const shot = async n => { const r = await send("Page.captureScreenshot", { format: "jpeg", quality: 90 }); fs.writeFileSync(`${OUT}/${n}.jpg`, Buffer.from(r.result.data, "base64")); };
await send("Runtime.enable"); await send("Page.enable");
await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 693, deviceScaleFactor: 2, mobile: true });
const B = "http://127.0.0.1:8792/site/take.html?api=http://127.0.0.1:8798&lang=ko&treem=9.4&star=now&now=2026-12-20T19:00";
const hide = `document.head.append(Object.assign(document.createElement("style"),{textContent:"body *{visibility:hidden!important} canvas{visibility:visible!important}"}))`;
const SH = [['overview', '12.50,17,21.65,0.00,2.5,-1.00'], ['house', '-0.29,3.4,8.20,-3.04,1.5,14.28'], ['stall', '10.19,2.5,2.54,10.57,1.0,6.10'], ['fire', '6.42,2.4,7.13,3.44,0.4,4.91'], ['lamp', '2.60,1.8,7.14,2.06,1.6,9.68'], ['snowman', '-2.96,1.6,-6.34,-4.31,0.8,-9.24'], ['machine', '8.83,3.0,-5.10,12.99,1.3,-7.50'], ['bench', '0.00,4.6,-8.50,0.00,2.9,-15.00'], ['presents', '1.32,1.7,7.48,0.00,0.4,5.30']];
for (const [k, c] of SH) { if (process.env.ONLY && !process.env.ONLY.split(",").includes(k)) continue;
  await send("Page.navigate", { url: `${B}&cam2=${c}` }); await sleep(3500); await ev(`localStorage.setItem("mung.intro","1")`);
  await sleep(8000); await ev(hide); await sleep(300); await shot(k); console.log(k); }
console.log("errors", JSON.stringify(errors.slice(0, 5))); p.kill(); process.exit(0);
