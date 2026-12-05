// What a visitor looks like (D61, mockup C): a colour and an accessory, picked once and shown on every screen.
// The index is what goes over the wire (worker/src/room.js checks the same ranges).
import { store } from "./net.js";

export const COLOURS = ["#f3c9d3", "#cfe5c6", "#f6e3a6", "#c9d7f0", "#e6d3f2", "#cfcac3"];
export const ACCS = ["scarf", "beanie:#5b84c4", "earmuffs:#e48fb0", "bowtie:#c2463b", "flower:#e48fb0"];
export const LOOK_DEFAULT = { c: 5, a: 0 };   // grey + red scarf: everyone's look before D61
const KEY = "mung.look";

export const cleanLook = l => (l && Number.isInteger(l.c) && Number.isInteger(l.a) && l.c >= 0 && l.c < COLOURS.length && l.a >= 0 && l.a < ACCS.length) ? { c: l.c, a: l.a } : { ...LOOK_DEFAULT };
export const lookCfg = l => { const k = cleanLook(l); return { color: COLOURS[k.c], acc: [ACCS[k.a]] }; };
/** My saved look, or null when I have not picked one yet. */
export function myLook() { try { const l = JSON.parse(store.get(KEY) || "null"); return l ? cleanLook(l) : null; } catch { return null; } }
export const saveLook = l => store.set(KEY, JSON.stringify(cleanLook(l)));
