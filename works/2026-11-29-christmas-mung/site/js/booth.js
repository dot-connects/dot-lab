// 털뭉치 들판 booth (D17, D24, D28): one photo -> on-device cut-out (MediaPipe DeepLab in seg-worker.js, copied from
// works/2026-11-09-catch) -> colours (fluffify.palette) -> a fur creature released into the village. Only the colour
// spec leaves the phone. A file input is the main path (in-app browsers often refuse the live camera, review 18).
// Loaded with a dynamic import when the booth is tapped; the worker is terminated after one cut (review 16).
import { palette } from "./fluffify.js";

const LONG = 320;
function worker() {
  const cpu = /[?&]cpu\b/.test(location.search) || /iPhone|iPad|iPod/.test(navigator.userAgent);
  return new Worker(new URL(cpu ? "./seg-worker.js?cpu" : "./seg-worker.js", import.meta.url));
}
function ask(W, msg, transfer, ms) {
  return new Promise((ok, no) => {
    const t = setTimeout(() => no(new Error("timeout")), ms);
    W.onmessage = ({ data }) => { clearTimeout(t); data.error ? no(new Error(data.error)) : ok(data); };
    W.postMessage({ id: 1, ...msg }, transfer);
  });
}

/** Photo File -> { kind, main, second, top, bottom, bald } or null when nothing was found. */
export async function catchFrom(file) {
  const src = await createImageBitmap(file);
  const k = LONG / Math.max(src.width, src.height), w = Math.max(1, Math.round(src.width * k)), h = Math.max(1, Math.round(src.height * k));
  const c = Object.assign(document.createElement("canvas"), { width: w, height: h }), g = c.getContext("2d", { willReadFrequently: true });
  g.drawImage(src, 0, 0, w, h); src.close?.();
  const W = worker();
  try {
    const found = await ask(W, { mode: "find", img: await createImageBitmap(c) }, [], 40000);
    const a = found.animal, p = found.person;
    const pickA = !!a;   // operator 12-02: a pet in someone's arms is the one they mean (was: the bigger of the two)
    if (!a && !p) return null;
    const kind = pickA ? a.kind : "person";
    const m = await ask(W, { mode: "cut", kind: pickA ? "animal" : "person", img: await createImageBitmap(c) }, [], 40000);
    if (!m.data) return null;
    // the mask (model size) as alpha over the photo
    const mc = Object.assign(document.createElement("canvas"), { width: m.width, height: m.height }), md = mc.getContext("2d").createImageData(m.width, m.height);
    for (let i = 0; i < m.data.length; i++) md.data[i * 4 + 3] = m.data[i] > 0.5 ? 255 : 0;
    mc.getContext("2d").putImageData(md, 0, 0);
    g.globalCompositeOperation = "destination-in"; g.drawImage(mc, 0, 0, w, h);
    const pal = palette(g.getImageData(0, 0, w, h).data, w, h);
    return { kind: kind === "dog" || kind === "cat" ? kind : "person", ...pal, bald: !!pal.bald };
  } finally { W.terminate(); }
}
