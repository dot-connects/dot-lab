// Speech: a dialogue card at the bottom (villagers, Santa) and speech bubbles that float over heads (chat, snowball
// shouts). Bubbles are DOM, placed each frame from the 3D head position, so Korean text stays sharp.
import * as THREE from "three";

const v = new THREE.Vector3();
const $ = id => document.getElementById(id);

export function makeTalk() {
  const panel = $("talk"), nameEl = $("talkName"), textEl = $("talkText"), row = $("talkBtns");
  let typing = 0, onClose = null;
  const api = {
    open: false,
    /** buttons: [{ label, fn, main }]; the card stays until a button or close(). */
    show(name, text, buttons, closeCb) {
      api.open = true; onClose = closeCb || null;
      nameEl.textContent = name; textEl.textContent = ""; panel.classList.add("on"); document.body.classList.add("talking");
      clearInterval(typing); let i = 0; const chars = [...text];
      typing = setInterval(() => { textEl.textContent = chars.slice(0, ++i).join(""); if (i >= chars.length) clearInterval(typing); }, 28);
      row.replaceChildren(...buttons.map(b => { const e = document.createElement("button"); e.textContent = b.label; if (b.main) e.className = "main"; e.onclick = b.fn; return e; }));
    },
    close() {
      if (!api.open) return; api.open = false; clearInterval(typing);
      panel.classList.remove("on"); document.body.classList.remove("talking");
      const f = onClose; onClose = null; f?.();
    },
  };

  // ---------- bubbles ----------
  const layer = $("bubbles"), list = [];
  api.bubble = (obj, text, { secs = 6, y = 1.75, mine = false } = {}) => {
    for (let i = list.length - 1; i >= 0; i--) if (list[i].obj === obj) { list[i].el.remove(); list.splice(i, 1); }   // one per head
    const el = document.createElement("div"); el.className = "bub" + (mine ? " mine" : ""); el.textContent = text; layer.append(el);
    list.push({ obj, el, y, until: performance.now() + secs * 1000 });
    if (list.length > 8) list.shift().el.remove();
  };
  // a name chip over the nearest villager in reach, so people learn they can talk
  const tag = $("nametag");
  api.update = (camera, near) => {
    const now = performance.now(), W = innerWidth, H = innerHeight;
    for (let i = list.length - 1; i >= 0; i--) {
      const b = list[i];
      if (now > b.until || !b.obj.visible) { b.el.remove(); list.splice(i, 1); continue; }
      b.obj.getWorldPosition(v); v.y += b.y; v.project(camera);
      const off = v.z > 1 || Math.abs(v.x) > 1.2 || Math.abs(v.y) > 1.2;
      b.el.style.opacity = off ? 0 : Math.min(1, (b.until - now) / 400);
      b.el.style.transform = `translate(${((v.x + 1) / 2 * W).toFixed(1)}px, ${((1 - v.y) / 2 * H).toFixed(1)}px) translate(-50%, -100%)`;
    }
    if (near && !api.open) {
      near.obj.getWorldPosition(v); v.y += near.y; v.project(camera);
      tag.textContent = near.label; tag.style.opacity = v.z > 1 ? 0 : 1;
      tag.style.transform = `translate(${((v.x + 1) / 2 * W).toFixed(1)}px, ${((1 - v.y) / 2 * H).toFixed(1)}px) translate(-50%, -100%)`;
    } else tag.style.opacity = 0;
  };
  return api;
}
