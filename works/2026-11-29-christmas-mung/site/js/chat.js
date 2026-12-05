// Chat (operator 2026-11-29): 20 characters, a bubble over my head and the same line over one villager on everyone
// else's screen (visitors have no avatars of their own yet, so a line lands on the villager its tag maps to).
// The Worker filters words, rate-limits, hides reported lines and forgets them after a day.
import * as net from "./net.js";
import { t, flag } from "./i18n.js";

const $ = id => document.getElementById(id);
const MUTE_KEY = "mung.mute";

export function makeChat({ talk, me, strangers, players, toast, now }) {
  const bar = $("chatBar"), input = $("chatIn"), log = $("chatLog"), btn = $("chatBtn"), dot = $("chatDot");
  input.maxLength = 20; input.placeholder = t("chatPh");
  $("chatSend").textContent = t("chatSend"); $("chatX").setAttribute("aria-label", t("cancel"));
  let after = 0, myWho = net.store.get("mung.who") || "", active = 0, open = false, lines = [];
  const muted = new Set((() => { try { return JSON.parse(net.store.get(MUTE_KEY) || "[]"); } catch { return []; } })());
  const holder = who => { const q = players?.get(who); if (q?.root) return q; let h = 0; for (const c of who) h = (h * 31 + c.charCodeAt(0)) | 0; return strangers.list[Math.abs(h) % strangers.list.length]; };

  function render() {
    log.replaceChildren(...lines.slice(-5).map(m => {
      const row = document.createElement("div"); row.className = "cl" + (m.who === myWho ? " me" : "");
      row.textContent = m.text;
      if (m.who !== myWho && m.id) row.onclick = () => {
        if (row.querySelector(".acts")) return;
        const acts = document.createElement("span"); acts.className = "acts";
        const rep = document.createElement("button"); rep.textContent = t("report");
        rep.onclick = e => { e.stopPropagation(); net.reportChat(m.id).catch(() => {}); hide(m.who); toast(t("reported")); };
        const mute = document.createElement("button"); mute.textContent = t("chatMute");
        mute.onclick = e => { e.stopPropagation(); hide(m.who); };
        acts.append(rep, mute); row.append(acts);
      };
      return row;
    }));
  }
  function hide(who) { muted.add(who); net.store.set(MUTE_KEY, JSON.stringify([...muted].slice(-200))); lines = lines.filter(l => l.who !== who); render(); }
  function show(m) {
    if (muted.has(m.who) || lines.some(l => l.id && l.id === m.id)) return;
    lines.push(m); if (lines.length > 30) lines.shift(); render();
    if (m.who === myWho) return;
    const s = holder(m.who); if (s) { s.hopT = now(); talk.bubble(s.root, (m.cc ? flag(m.cc) + " " : "") + m.text, { secs: 8, y: 1.2 }); }   // D62: the flag rides in the bubble
    if (!open) dot.hidden = false;
  }
  async function poll() {
    try { const j = await net.listen(after); for (const m of j.chat || []) { after = Math.max(after, m.id); show(m); } } catch {}
  }
  // ponytail: polling, not a socket. 5 s while chatting, 30 s otherwise: ~120-720 requests an hour per visitor on the
  // free plan's 100k a day. A Durable Object room when visitors get avatars (multiplayer, planned for 12-19).
  (function loop() { const fast = open || performance.now() - active < 90000; setTimeout(async () => { if (!document.hidden) await poll(); loop(); }, fast ? 5000 : 30000); })();
  poll();

  async function send() {
    const text = input.value.trim(); if (!text) return;
    input.value = ""; active = performance.now();
    try {
      const j = await net.say(text);
      if (j.msg) { talk.bubble(me.root, j.msg.text, { secs: 8, y: 1.3, mine: true }); me.hopT = now(); myWho = j.msg.who; net.store.set("mung.who", myWho); show(j.msg); }
    } catch (e) {
      toast(e.message === "blocked" ? t("chatBlocked") : e.message === "slow down" ? t("chatSlow") : e.message === "off" ? t("chatOff") : t("offline"), 3000);
    }
  }
  function setOpen(o) {
    open = o; bar.classList.toggle("on", o); document.body.classList.toggle("chatting", o);
    if (o) { dot.hidden = true; active = performance.now(); render(); input.focus(); poll(); } else input.blur();
  }
  btn.onclick = () => setOpen(!open);
  $("chatX").onclick = () => setOpen(false);
  $("chatSend").onclick = send;
  input.addEventListener("keydown", e => { if (e.key === "Enter" && !e.isComposing) { e.preventDefault(); send(); } });
  // keep the bar above the phone keyboard (iOS does not shrink the layout viewport)
  const vv = window.visualViewport;
  if (vv) { const fit = () => { bar.style.transform = `translateY(${-Math.max(0, innerHeight - vv.height - vv.offsetTop)}px)`; }; vv.addEventListener("resize", fit); vv.addEventListener("scroll", fit); }
  return { get open() { return open; }, close: () => setOpen(false), show, muted: who => muted.has(who), mute: hide,
    setMe(who) { if (who && who !== myWho) { myWho = who; net.store.set("mung.who", who); } } };
}
