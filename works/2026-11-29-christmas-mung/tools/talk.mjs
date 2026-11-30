// talk / chat / snowball / photo with real CDP touch
import { spawn } from "node:child_process";
import fs from "node:fs";
const [OUT, URL_] = process.argv.slice(2);
fs.mkdirSync(OUT, { recursive: true });
const CH = "C:/Program Files/Google/Chrome/Application/chrome.exe", DP = 9371;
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
await send("Runtime.enable"); await send("Page.enable");
await send("Emulation.setDeviceMetricsOverride", { width: 430, height: 932, deviceScaleFactor: 1, mobile: true });
await send("Emulation.setTouchEmulationEnabled", { enabled: true, maxTouchPoints: 1 });
await send("Page.navigate", { url: URL_ }); await sleep(2000);
await ev(`localStorage.setItem("mung.id","${"c".repeat(32)}")`);
await send("Page.reload"); await sleep(9000);
log.push(["canGift", await ev("__dbg.S.canGift")]);
await shot("0-start");
// 1. walk to a villager: tap the nearest stranger
const sIdx = await ev(`(()=>{const p=__dbg.me.root.position;let b=0,bd=1e9;__dbg.strangers.list.forEach((s,i)=>{const d=s.root.position.distanceTo(p);if(d<bd){bd=d;b=i}});return b})()`);
const sp = await scr(`__dbg.strangers.list[${sIdx}].root.position.clone().setY(0.6)`);
log.push(["stranger", sIdx, sp]);
await tap(...sp); await sleep(6000);
log.push(["talk open", await ev("__dbg.talk.open"), await ev("document.getElementById('talkName').textContent"), await ev("document.getElementById('talkText').textContent")]);
await shot("1-villager");
await tap(...await center("#talkBtns button")); await sleep(1500);
log.push(["more", await ev("document.getElementById('talkText').textContent")]);
await tap(...await center("#talkBtns button.main")); await sleep(500);
log.push(["closed", await ev("__dbg.talk.open")]);
// 2. Santa: force walk phase by waiting is slow; call approach directly if flying
log.push(["santa phase", await ev("__dbg.santa.st.phase")]);
if (await ev("__dbg.santa.st.phase") === "walk") {
  const s2 = await scr("__dbg.santa.walker.root.position.clone().setY(0.8)"); await tap(...s2);
} else await ev("__dbg.approach('santa', __dbg.santa)");
await sleep(9000);
log.push(["santa talk", await ev("__dbg.talk.open"), await ev("document.getElementById('talkText').textContent"), await ev("[...document.querySelectorAll('#talkBtns button')].map(b=>b.textContent)")]);
await shot("2-santa");
if (await ev("__dbg.talk.open")) {
  const hasGift = await ev("!!document.querySelector('#talkBtns button.main')?.textContent.includes('🎁')");
  if (hasGift) { await tap(...await center("#talkBtns button.main")); await sleep(2500); log.push(["after gift", await ev("document.getElementById('talkText').textContent"), await ev("__dbg.S.items.length")]); await shot("3-gift"); }
  await ev("__dbg.talk.close()");
}
// 3. chat
await tap(...await center("#chatBtn")); await sleep(500);
await ev(`(()=>{const i=document.getElementById('chatIn');i.value='메리 크리스마스!';})()`);
await tap(...await center("#chatSend")); await sleep(1500);
await ev(`(()=>{const i=document.getElementById('chatIn');i.value='시발';})()`);
await tap(...await center("#chatSend")); await sleep(1500);
log.push(["toast", await ev("document.getElementById('toast').textContent")]);
log.push(["log", await ev("[...document.querySelectorAll('#chatLog .cl')].map(x=>x.textContent)")]);
await shot("4-chat");
await tap(200, 400); await sleep(400);   // closes the keyboard
log.push(["chat open", await ev("document.body.classList.contains('chatting')")]);
await shot("5-bubble");
// 4. snowball fight
await tap(...await center("#snowBtn")); await sleep(300);
const st = await scr(`__dbg.strangers.list[${sIdx}].root.position.clone().setY(0.6)`);
for (let k = 0; k < 3; k++) { await tap(...st); await sleep(500); }
await sleep(300); await shot("6-snow");
await sleep(4000); await shot("7-snow2");
await tap(...await center("#hangX")); await sleep(300);
// 5. photo
await tap(...await center("#photoBtn")); await sleep(2000);
await shot("8-photo");
const src = await ev("document.querySelector('#sheet img')?.src.slice(0,30)");
log.push(["photo", src]);
const data = await ev("document.querySelector('#sheet img')?.src");
if (data) fs.writeFileSync(`${OUT}/card.jpg`, Buffer.from(data.split(",")[1], "base64"));
log.push(["calls", await ev("__dbg.calls()")]);
console.log(JSON.stringify(log, null, 1)); console.log("ERRORS", JSON.stringify(errors));
ws.close(); p.kill();
