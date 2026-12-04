// Sound off until the 🔈 tap (D14): a fire crackle that swells near a campfire + a music-box "Silent Night"
// (Franz Gruber, 1818, public domain) synthesised on the spot. No audio files.
// reel capture (tools/reelcap.mjs) records what the page asked of the sound, to re-render it offline in step with the frames
const rec = (...a) => window.__snd?.push([performance.now() / 1000, ...a]);
let ctx = null, master = null, tuneOut = null, crackleGain = null, on = false, timer = 0, hushed = false, play = null, finaleAt = -1e9;
const SILENT_NIGHT = [["G4", 1.5], ["A4", .5], ["G4", 1], ["E4", 3], ["G4", 1.5], ["A4", .5], ["G4", 1], ["E4", 3], ["D5", 2], ["D5", 1], ["B4", 3],
  ["C5", 2], ["C5", 1], ["G4", 3], ["A4", 2], ["A4", 1], ["C5", 1.5], ["B4", .5], ["A4", 1], ["G4", 1.5], ["A4", .5], ["G4", 1], ["E4", 3],
  ["A4", 2], ["A4", 1], ["C5", 1.5], ["B4", .5], ["A4", 1], ["G4", 1.5], ["A4", .5], ["G4", 1], ["E4", 3], ["D5", 2], ["D5", 1], ["F5", 1.5], ["D5", .5], ["B4", 1],
  ["C5", 3], ["E5", 3], ["C5", 1.5], ["G4", .5], ["E4", 1], ["G4", 1.5], ["F4", .5], ["D4", 1], ["C4", 6]];
const freq = n => { const i = { C: -9, D: -7, E: -5, F: -4, G: -2, A: 0, B: 2 }[n[0]]; return 440 * 2 ** ((i + (+n[1] - 4) * 12) / 12); };
function boot() {
  try { if (navigator.audioSession) navigator.audioSession.type = "playback"; } catch {}   // iOS: play past the silent switch
  ctx = new (window.AudioContext || window.webkitAudioContext)();
  master = ctx.createGain(); master.gain.value = 0.55; master.connect(ctx.destination);
  tuneOut = ctx.createGain(); tuneOut.gain.value = hushed ? 0 : 1; tuneOut.connect(master);   // the carol, ducked under the 12-25 show
  // crackle: sparse random pops in a looped noise buffer through a low-pass
  const len = ctx.sampleRate * 4, buf = ctx.createBuffer(1, len, ctx.sampleRate), d = buf.getChannelData(0);
  for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * 0.02;
  for (let k = 0; k < 90; k++) { const at = Math.floor(Math.random() * (len - 600)), a = 0.3 + Math.random() * 0.7; for (let j = 0; j < 400; j++) d[at + j] += (Math.random() * 2 - 1) * a * Math.exp(-j / 60); }
  const src = ctx.createBufferSource(); src.buffer = buf; src.loop = true;
  const lp = ctx.createBiquadFilter(); lp.type = "lowpass"; lp.frequency.value = 2400;
  crackleGain = ctx.createGain(); crackleGain.gain.value = 0;
  src.connect(lp).connect(crackleGain).connect(master); src.start();
}
const BEAT_S = 0.42, LAST = SILENT_NIGHT.slice(0, -1).reduce((t, [, b]) => t + b * BEAT_S, 0);   // 27.72 s from the first note to the last
/** One playthrough from `from` s into the song (negative = start later), on its own gain so a newer one can fade it out. */
function playTune(from = 0, loop = true) {
  if (!on || !ctx) return;
  if (ctx.state !== "running") { timer = setTimeout(() => playTune(from, loop), 2000); return; }   // hidden tab: don't stack copies (review 5 A10)
  const now = ctx.currentTime, t0 = now + 0.1 - from, out = ctx.createGain();
  out.connect(tuneOut);
  if (play) { const g = play.gain; g.cancelScheduledValues(now); g.setValueAtTime(g.value, now); g.linearRampToValueAtTime(0, now + 0.3); }
  play = out;
  let t = t0;
  for (const [n, b] of SILENT_NIGHT) {
    const f = freq(n);
    if (t >= now) for (const [mul, vol] of [[1, 0.16], [2, 0.05], [3.01, 0.02]]) {   // a music-box comb tine: bright attack, long ring
      const o = ctx.createOscillator(), g = ctx.createGain(); o.type = "sine"; o.frequency.value = f * mul;
      g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(vol, t + 0.005); g.gain.exponentialRampToValueAtTime(0.0001, t + 1.6);
      o.connect(g).connect(out); o.start(t); o.stop(t + 1.7);
    }
    t += b * BEAT_S;
  }
  clearTimeout(timer);
  timer = setTimeout(playTune, (t - now + (loop ? 6 : 45)) * 1000);   // a pause, then again (after the midnight show: once its chorus is over)
}
/** Midnight (operator 12-04, design/carol-midnight B): a fresh playthrough whose last note lands `secs` from now, on the "1".
 *  Nothing loops after it until the show's chorus is over. */
export function finale(secs) {
  rec("finale", secs); hushed = false; finaleAt = performance.now() / 1000 + secs;
  if (!ctx || !on) return;
  tuneOut.gain.cancelScheduledValues(ctx.currentTime); tuneOut.gain.setValueAtTime(1, ctx.currentTime);
  playTune(LAST - secs, false);
}
export function toggle() {
  on = !on; rec("toggle");
  if (on) { boot(); const left = finaleAt - performance.now() / 1000; left > -2 && left < LAST ? playTune(LAST - left, false) : playTune(); }   // sound on mid-finale: join the song where it is
  else { clearTimeout(timer); ctx?.close(); ctx = null; crackleGain = null; stepBufs = null; play = null; }   // close drops the scheduled notes (review 2 #19)
  return on;
}
document.addEventListener("visibilitychange", () => { if (!ctx) return; document.hidden ? ctx.suspend() : ctx.resume(); });
/** 0..1: how close the nearest fire is. */
/** The carol stops (0.15 s) for the midnight countdown and the lighting: only the chimes, the rockets and the wave are
 *  heard (operator 12-03, D58). It comes back after the show's chorus (jingle). */
export function hush() {
  rec("hush");
  if (performance.now() / 1000 - finaleAt < 4) return;   // the finale's last note rings out over the star
  hushed = true;
  if (!ctx || !on) return;
  const now = ctx.currentTime; tuneOut.gain.cancelScheduledValues(now); tuneOut.gain.setValueAtTime(tuneOut.gain.value, now); tuneOut.gain.linearRampToValueAtTime(0, now + 0.15);
}
export function setFire(k) { rec("fire", k); if (crackleGain) crackleGain.gain.setTargetAtTime(0.05 + 0.6 * k, ctx.currentTime, 0.3); }

/** Small synthesised effects, only while sound is on: a snow crunch per step, a chime when a minute reaches the tree,
 *  a bell jingle when an ornament is hung (review 4 win 5). */
export function sfx(kind, delay = 0) {
  rec("sfx", kind, delay);
  if (!ctx || !on) return;
  const t = ctx.currentTime + (kind === "boom" || kind === "crackle" ? delay : 0);   // light first, sound later: a boom 60 m away lands ~0.18 s after its flash
  if (kind === "step") {   // at most 4 a second, from two prebuilt buffers (review 5 A10)
    if (t - lastStep < 0.25) return; lastStep = t;
    bufs();
    const src = ctx.createBufferSource(), bp = ctx.createBiquadFilter(), g = ctx.createGain();
    src.buffer = stepBufs[(stepI++) & 1]; bp.type = "bandpass"; bp.frequency.value = 1400 + Math.random() * 600; bp.Q.value = 0.8; g.gain.value = 0.1;
    src.connect(bp).connect(g).connect(master); src.start(t);
    return;
  }
  if (kind === "boom" || kind === "crackle" || kind === "whistle") {   // the firework show (D44)
    if (kind === "whistle") {   // a rocket rising: a soft whoosh of air with a low whistle inside it, not a shrill one (operator 12-03, D56: it could not be heard)
      if (t - lastWhistle < 0.3) return; lastWhistle = t;
      const n = ctx.createBufferSource(), bp = ctx.createBiquadFilter(), ng = ctx.createGain(), o = ctx.createOscillator(), g = ctx.createGain();
      n.buffer = air(); bp.type = "bandpass"; bp.Q.value = 1.4; bp.frequency.setValueAtTime(500, t); bp.frequency.exponentialRampToValueAtTime(2600, t + 1.0);
      ng.gain.setValueAtTime(0, t); ng.gain.linearRampToValueAtTime(0.36, t + 0.25); ng.gain.linearRampToValueAtTime(0, t + 1.1);
      n.connect(bp).connect(ng).connect(master); n.start(t, Math.random() * 0.3, 1.15);
      o.type = "sine"; o.frequency.setValueAtTime(520, t); o.frequency.exponentialRampToValueAtTime(1250, t + 1.1);
      g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.04, t + 0.3); g.gain.linearRampToValueAtTime(0, t + 1.1);
      o.connect(g).connect(master); o.start(t); o.stop(t + 1.15); return; }
    if (t - lastBoom < 0.08) return; lastBoom = t;
    const src = ctx.createBufferSource(), lp = ctx.createBiquadFilter(), g = ctx.createGain(), boom = kind === "boom";
    src.buffer = bufs()[1]; src.playbackRate.value = boom ? 0.18 + Math.random() * 0.06 : 1.6; lp.type = "lowpass"; lp.frequency.value = boom ? 380 : 5000;
    g.gain.setValueAtTime(boom ? 0.9 : 0.12, t); g.gain.exponentialRampToValueAtTime(0.001, t + (boom ? 1.2 : 0.3));
    src.connect(lp).connect(g).connect(master); src.start(t, 0); return;
  }
  if (kind === "thump" || kind === "talk") {   // a snowball landing (low, soft) / a blip when someone starts talking
    const thump = kind === "thump";
    if (thump) {
      const src = ctx.createBufferSource(), lp = ctx.createBiquadFilter(), g = ctx.createGain();
      src.buffer = bufs()[0]; src.playbackRate.value = 0.45; lp.type = "lowpass"; lp.frequency.value = 700; g.gain.value = 0.35;
      src.connect(lp).connect(g).connect(master); src.start(t); return;
    }
    const o = ctx.createOscillator(), g = ctx.createGain(); o.type = "triangle"; o.frequency.setValueAtTime(660, t); o.frequency.exponentialRampToValueAtTime(990, t + 0.08);
    g.gain.setValueAtTime(0.06, t); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.18); o.connect(g).connect(master); o.start(t); o.stop(t + 0.2);
    return;
  }
  if (kind === "shimmer") {   // the gold wave climbing the tree: small bells up a pentatonic scale, five up and three back, closer and brighter toward the top; `delay` = how long the climb takes (D56)
    const secs = delay || 4, N = 30, SC = [0, 2, 4, 7, 9];
    for (let k = 0; k < N; k++) {
      const u = k / (N - 1), at = t + secs * (1 - (1 - u) ** 1.25) * 0.97, m = k - 3 * Math.floor(k / 5), f = 523.25 * 2 ** ((SC[m % 5] + 12 * Math.floor(m / 5)) / 12), vol = 0.035 + 0.05 * u;
      for (const [mul, v] of [[1, vol], [2.01, vol * 0.3]]) {
        const o = ctx.createOscillator(), g = ctx.createGain(); o.type = "sine"; o.frequency.value = f * mul;
        g.gain.setValueAtTime(0, at); g.gain.linearRampToValueAtTime(v, at + 0.006); g.gain.exponentialRampToValueAtTime(0.0001, at + 0.7);
        o.connect(g).connect(master); o.start(at); o.stop(at + 0.75);
      }
    }
    return;
  }
  const notes = kind === "chime" ? [[1568, 0], [2093, 0.09]] : [[1319, 0], [1568, 0.08], [1976, 0.16], [2637, 0.24]];
  for (const [f, at] of notes) {
    const o = ctx.createOscillator(), g = ctx.createGain(); o.type = "sine"; o.frequency.value = f;
    g.gain.setValueAtTime(0, t + at); g.gain.linearRampToValueAtTime(0.09, t + at + 0.005); g.gain.exponentialRampToValueAtTime(0.0001, t + at + 1.1);
    o.connect(g).connect(master); o.start(t + at); o.stop(t + at + 1.2);
  }
}
export const isOn = () => on;
let lastStep = 0, stepBufs = null, stepI = 0, lastBoom = 0, lastWhistle = 0;
let airBuf = null, airCtx = null;
const air = () => { if (airCtx !== ctx) { airCtx = ctx; const n = Math.floor(ctx.sampleRate * 1.5); airBuf = ctx.createBuffer(1, n, ctx.sampleRate); const d = airBuf.getChannelData(0); for (let i = 0; i < n; i++) d[i] = Math.random() * 2 - 1; } return airBuf; };
const bufs = () => stepBufs ||= [0, 1].map(() => { const n = Math.floor(ctx.sampleRate * 0.09), b = ctx.createBuffer(1, n, ctx.sampleRate), d = b.getChannelData(0); for (let i = 0; i < n; i++) d[i] = (Math.random() * 2 - 1) * Math.exp(-i / (n * 0.25)); return b; });
// iOS suspends a context it did not start inside a gesture: resume on the next touch
addEventListener("pointerdown", () => { if (ctx && on && ctx.state === "suspended" && !document.hidden) ctx.resume(); }, { passive: true });

// ---------- 12-25 show music: the Jingle Bells chorus (James Lord Pierpont, 1857, public domain), 16 bars at 128 bpm ----------
// on a music box with bass and sleigh bells; the firework script lands its bursts on these beats (D46, design/lighting2.html)
export const BEAT = 60 / 128, MUS0 = 0.4, bt = b => MUS0 + b * BEAT;
const NOTE = { C: 523.25, D: 587.33, E: 659.25, F: 698.46, G: 783.99 };
const A1 = [["E", 1], ["E", 1], ["E", 2], ["E", 1], ["E", 1], ["E", 2], ["E", 1], ["G", 1], ["C", 1.5], ["D", 0.5], ["E", 4]];
const MEL = [...A1, ["F", 1], ["F", 1], ["F", 1.5], ["F", 0.5], ["F", 1], ["E", 1], ["E", 1], ["E", 0.5], ["E", 0.5], ["E", 1], ["D", 1], ["D", 1], ["E", 1], ["D", 2], ["G", 2],
  ...A1, ["F", 1], ["F", 1], ["F", 1.5], ["F", 0.5], ["F", 1], ["E", 1], ["E", 1], ["E", 0.5], ["E", 0.5], ["G", 1], ["G", 1], ["F", 1], ["D", 1], ["C", 4]];
const ROOT = [130.8, 130.8, 130.8, 130.8, 174.6, 130.8, 146.8, 98, 130.8, 130.8, 130.8, 130.8, 174.6, 130.8, 98, 130.8];
/** Play the chorus from `from` seconds after the star; the carol goes quiet meanwhile. */
export function jingle(from = 0) {
  rec("jingle", from); hushed = false;
  if (!ctx || !on) return;
  const now = ctx.currentTime, T0 = now - from, end = T0 + bt(64) + 1.5;
  tuneOut.gain.cancelScheduledValues(now); tuneOut.gain.setTargetAtTime(0, now, 0.2); tuneOut.gain.setTargetAtTime(1, end, 1.5);
  const out = ctx.createGain(); out.gain.value = 0.9; out.connect(master);
  const note = (st, f, dur, gain, type = "sine") => { if (st < from) return; const o = ctx.createOscillator(), g = ctx.createGain(), t = T0 + st; o.type = type; o.frequency.value = f; g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(gain, t + 0.006); g.gain.exponentialRampToValueAtTime(0.001, t + dur); o.connect(g).connect(out); o.start(t); o.stop(t + dur + 0.05); };
  let b = 0; for (const [n, d] of MEL) { note(bt(b), NOTE[n], 0.9 + d * 0.2, 0.22); note(bt(b), NOTE[n] * 2, 0.4, 0.06); b += d; }
  ROOT.forEach((f, bar) => { note(bt(bar * 4), f, 0.8, 0.18, "triangle"); note(bt(bar * 4 + 2), f * 1.5, 0.6, 0.12, "triangle"); });
  const bell = bufs()[1];
  for (let k = 1; k < 64; k += 2) { const st = bt(k); if (st < from) continue; const n = ctx.createBufferSource(), hp = ctx.createBiquadFilter(), g = ctx.createGain(), t = T0 + st; n.buffer = bell; hp.type = "highpass"; hp.frequency.value = 7000; g.gain.setValueAtTime(0.08, t); g.gain.exponentialRampToValueAtTime(0.001, t + 0.12); n.connect(hp).connect(g).connect(out); n.start(t); }
}
