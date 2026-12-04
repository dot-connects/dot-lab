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
const B = "http://127.0.0.1:8792/site/take.html?api=http://127.0.0.1:8798&lang=ko&star=now&now=2026-12-20T19:00";
const hide = `document.head.append(Object.assign(document.createElement("style"),{textContent:"body *{visibility:hidden!important} canvas{visibility:visible!important}"}))`;
const SH = [['gift4', 'treem=4&cam2=10.34,2.6,1.82,0,1.6,0'], ['gift6', 'treem=6.5&cam2=10.34,2.6,1.82,0,1.6,0'], ['gift9', 'treem=9.4&cam2=10.34,2.6,1.82,0,1.6,0'], ['pines', 'treem=9.4&cam2=-7.03,2.8,-7.80,-12.61,1.2,-5.61'], ['sign', 'treem=9.4&cam2=-5.20,1.8,-4.68,-8.31,1.0,-4.80'], ['mailbox', 'treem=9.4&cam2=3.67,1.4,9.09,3.20,0.9,11.15'], ['logs', 'treem=9.4&cam2=-3.86,1.2,7.91,-5.72,0.3,9.16'], ['lake', 'treem=9.4&cam2=-7.79,4,4.50,-12.99,0,7.50'], ['treeclose', 'treem=9.4&cam2=4.50,3.5,7.79,0.00,3.6,0.00']];
for (const [k, c] of SH) { if (process.env.ONLY && !process.env.ONLY.split(",").includes(k)) continue;
  await send("Page.navigate", { url: `${B}&${c}` }); await sleep(3500); await ev(`localStorage.setItem("mung.intro","1")`);
  await sleep(8000); await ev(hide); await sleep(300); await shot(k); console.log(k); }
console.log("errors", JSON.stringify(errors.slice(0, 5))); p.kill(); process.exit(0);
