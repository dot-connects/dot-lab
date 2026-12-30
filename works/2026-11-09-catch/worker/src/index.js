// 「우리 집 몬스터 잡기」 transform: a caught dog / cat / person cut-out -> an image model -> a cute picture of THAT one.
// /transform (web game + app preview): style "fluff" = our pale fur-ball creatures (a style reference image goes along),
// "figure" = a small 3D figurine of itself. /sheet (app, bought): a 3 x 2 pose sheet of the fur-ball for the pet.
// /sheet style "both" = both looks from one free sheet or one sheet_both purchase. /card: the catch card's line.
// The photo is passed through and never stored. Cost guards: PREVIEW_FREE previews per device in all, ALL_DAY previews for
// everyone (a device id is client-made, so ALL_DAY is the real ceiling; IP_DAY keeps one network from eating it all),
// and MONTH_CENTS = a money ceiling for the month over both routes (cents reserved before each OpenAI call).
// The Origin / x-app check only keeps other web pages out; it is not a cost guard (any client can send the header).
// Secrets: OPENAI_KEY (none = 503 "off"), DEBUG_PURCHASE (the dev app's token: /sheet + previews without day limits,
// on its own month ceiling DEV_MONTH_CENTS; empty = /sheet refused).
// Who pays for a failure (r61 A1): a refused picture and an OpenAI error status are not billed, so the month's cents
// come back; the player's own count comes back too (for a refused or empty answer at most FAIL_BACK times a day).
// GET /usage = the month's numbers, polled by ai-hub for the operator's Telegram alerts (as the travel book's).
// Set ALL_DAY = "0" to stop previews, MONTH_CENTS = "0" to stop every AI call at once.

import { secret } from "./secret.js";
import { decodeIntegrity, getPurchase, acknowledgePurchase } from "./google.js";
import { purchaseVerdict, integrityVerdict, certHex, requestHash, PRODUCT_STYLE } from "./verdicts.js";
import { Ledger } from "./ledger.js";
export { secret };
const ORIGINS = [/^https:\/\/dot-connects\.github\.io$/, /^http:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/];
const STYLES = ["fluff", "figure"];
// the app's dex kinds (Dex.KIND_NAMES): each is an English word the prompts use as is
export const KINDS = ["dog", "cat", "person", "bird", "cow", "horse", "sheep", "elephant", "bear", "zebra", "giraffe",
  "hamster", "rabbit", "turtle", "fish", "guinea pig", "lizard"];
// a group caught together (operator 11-15): up to 3 kinds joined by "+", e.g. "person+cat"
export const validKind = k => typeof k === "string" && k.split("+").length <= 3 && k.split("+").every(x => KINDS.includes(x));
const groupWho = k => { const a = k.split("+"); return a.length === 1 ? null : a.map(x => "a " + x).join(" and ") };
export const GROUP_PROMPTS = {
  fluff: k => `Image 1 is a real photo of ${groupWho(k)} together (${k.split("+").length} of them). Image 2 is the art style of our game creatures: small round pale 3D plush fur balls, soft felt/fur texture, tiny black dot eyes, small pink blush, short stubby feet, no outline, soft studio light.

Draw EACH of them as its own chubby round fur-ball plush creature in exactly the style of image 2, keeping what makes each one recognisable (hair or fur colours and markings, glasses, clothing colours, anything they hold or carry, never any text), and keep them TOGETHER the way they are in the photo: touching, side by side or one held by the other, the same relative sizes. All of them fully in view, centred as one group, front view, square image, no text. Background: one flat solid pure green (#00FF00) colour edge to edge, no floor, no shadow, no gradient.`,
  figure: k => `Image 1 is a real photo of ${groupWho(k)} together (${k.split("+").length} of them). Make a cute small 3D figurine set of THEM: each one its own figurine with its real body shape simplified, slightly chibi proportions (bigger heads), soft matte clay/plush 3D render, real colours, markings, glasses, face features and clothing colours (no text on clothes), tiny black dot eyes, small pink blush, gentle smiles. Keep them TOGETHER the way they are in the photo: touching, side by side or one held by the other, the same relative sizes. All of them fully in view, centred as one group, front three-quarter view, square image, no text. Background: one flat solid pure green (#00FF00) colour edge to edge, no floor, no shadow, no gradient.`,
};
const IMAGE_MAX = 2_000_000;
const LOOK_MAX = 800_000;   // base64 chars of a chosen preview sent with /sheet (a webp of ~100-300 KB)
const BODY_MAX = IMAGE_MAX + 2 * LOOK_MAX + 2000;   // style "both" sends two previews
const MODEL = "gpt-image-2.6-flare";
const OPENAI_URL = "https://api.openai.com/v1/images/edits";
const STYLE_URL = "https://dot-connects.github.io/dot-lab/works/2026-11-09-catch/site/img/style-ref.jpg";
const CENTS = { preview: 5, sheet: 8, card: 1 };   // reserved per call: a conservative price incl. input image tokens

export const PROMPTS = {
  fluff: who => `Image 1 is a real photo of a ${who}. Image 2 is the art style of our game creatures: small round pale 3D plush fur balls, soft felt/fur texture, tiny black dot eyes, small pink blush, short stubby feet, no outline, soft studio light.

Draw THIS ${who} as one of our creatures: keep what makes it recognisable (its fur or hair colours and markings, ear shape, nose and face features, clothing colour for a person, never any text, and anything it holds or carries) but turn the whole body into a chubby round fur-ball plush in exactly the style of image 2. Front view, full body, centred, square image, no text. Background: one flat solid pure green (#00FF00) colour edge to edge, no floor, no shadow, no gradient.`,
  figure: who => `Image 1 is a real photo of a ${who}. Make a cute small 3D figurine of THIS ${who} itself (not a ball): its real body shape and pose simplified, slightly chibi proportions (bigger head), soft matte clay/plush 3D render, keep its real colours, markings, ear shape, face features and clothing colour (no text on clothes), and anything it holds or carries. Tiny black dot eyes, small pink blush, gentle smile. Full body, front three-quarter view, centred, standing, square image, no text. Background: one flat solid pure green (#00FF00) colour edge to edge, no floor, no shadow, no gradient.`,
};

// operator 11-17: keep the original prompts, only add that whatever it holds stays with it (a hugged teddy was lost)
const HELD = "Anything it holds or carries in the photo stays with it in every cell.";

export const SHEET_PROMPT = who => `Image 1 is a real photo of a ${who} (it may be seen from the side or lying down). Image 2 shows the art style of our game creatures: small round pale 3D plush fur balls, soft fur texture, tiny black dot eyes, small pink blush, short stubby feet, no outline, soft studio light.

Make a character pose sheet of THIS ${who} as ONE of our chubby round fur-ball plush creatures, in exactly the style of image 2. Keep what makes it recognisable: its exact fur colours and where its markings are, ear shape, nose and face. The SAME creature appears 6 times in a 3 x 2 grid of equal square cells, every cell the same size and scale, the creature centred in its cell with space around it:
top row: 1) standing, front view, calm; 2) front view, big happy smile with eyes closed in joy; 3) side view walking to the right, left foot forward.
bottom row: 4) side view walking to the right, right foot forward; 5) lying down asleep, eyes closed; 6) curled up asleep in a round ball.
${HELD}
No text, no numbers, no grid lines. Background of the whole image: one flat solid pure green (#00FF00), no floor, no shadows.`;

// the figurine look of PROMPTS.figure as a pose sheet (operator 11-15: both looks can be bought as a pet)
export const FIGURE_SHEET_PROMPT = who => `Image 1 is a real photo of a ${who} (it may be seen from the side or lying down).

Make a character pose sheet of THIS ${who} as a cute small 3D figurine of itself (not a ball): its real body shape simplified, slightly chibi proportions (bigger head), soft matte clay/plush 3D render, keep its real colours, markings, ear shape, face features and clothing colour (no text on clothes). Tiny black dot eyes, small pink blush. The SAME figurine appears 6 times in a 3 x 2 grid of equal square cells, every cell the same size and scale, the figurine centred in its cell with space around it:
top row: 1) standing, front view, calm; 2) front view, big happy smile with eyes closed in joy; 3) side view walking to the right, left foot forward.
bottom row: 4) side view walking to the right, right foot forward; 5) lying down asleep, eyes closed; 6) curled up asleep, sitting hugging its knees.
${HELD}
No text, no numbers, no grid lines. Background of the whole image: one flat solid pure green (#00FF00), no floor, no shadows.`;

const SHEET_STYLES = ["fluff", "figure"];   // style "both" = one request draws each of these (operator 11-28)

// operator 11-15: walking with crossing arms and legs, flailing while held, a pratfall when dropped -> 12 cells
const CELLS12 = `A 4 x 3 grid of 12 equal cells, every cell the same scale, the subject centred in its cell with space around it, feet at the same height in every cell of a row:
row 1: 1) standing, front view, calm; 2) front view, big happy smile, eyes closed in joy; 3) side view walking to the right: LEFT leg forward and RIGHT arm forward (contact pose); 4) side view walking to the right: legs passing, both feet under the body, arms by the sides.
row 2: 5) side view walking to the right: RIGHT leg forward and LEFT arm forward; 6) side view walking to the right: legs passing again, the other leg in front; 7) lying down asleep, eyes closed; 8) curled up asleep in a round ball.
row 3: 9) lifted into the air (do NOT draw any hand or whoever lifts it), dangling, arms and legs flailing wide, surprised open mouth; 10) dangling with the arms and legs swung the other way, still flailing; 11) fallen flat on the belly after a tumble, arms and legs spread, dizzy swirl eyes; 12) sitting up on the floor, dizzy and dazed, one hand on the head.`;

/** The 12-cell pose sheet: look = how it is drawn, who = what is in the photo. */
export const SHEET12_PROMPT = (style, k) => {
  const group = k.includes("+");
  const who = group ? `${groupWho(k)} together (${k.split("+").length} of them)` : `a ${k}`;
  const look = group ? GROUP_LOOK[style] : style === "fluff"
    ? "ONE of our chubby round fur-ball plush creatures in exactly the style of image 2 (small round pale 3D plush fur ball, soft fur texture, tiny black dot eyes, small pink blush, short stubby arms and feet)"
    : "a cute small 3D figurine of itself (not a ball): real body shape simplified, slightly chibi proportions (bigger head), soft matte clay/plush 3D render, tiny black dot eyes, small pink blush";
  return `Image 1 is a real photo of ${who} (it may be seen from the side or lying down).${style === "fluff" ? " Image 2 shows the art style of our game creatures." : ""}

Make a character pose sheet of THIS ${group ? "GROUP, each of them as" : ""} ${look}. Keep what makes ${group ? "each one" : "it"} recognisable: hair or fur colours and markings, glasses, ear shape, face, clothing colours (no text).${group ? " In EVERY cell the SAME group appears TOGETHER, touching, with the same relative sizes." : " The SAME character in every cell."}
${CELLS12}
${HELD}
No text, no numbers, no grid lines. Background of the whole image: one flat solid pure green (#00FF00), no floor, no shadows.`;
};

/** The 12-cell sheet drawn from the chosen preview (image 2): the same character, only the pose changes. */
export const LOOK_SHEET_PROMPT = k => {
  const group = k.includes("+");
  return `Image 1 is a real photo of ${group ? `${groupWho(k)} together` : `a ${k}`}. Image 2 is ${group ? "THIS group" : "THIS character"} already drawn in our style.

Make a character pose sheet of exactly the ${group ? "group" : "character"} in image 2: the same look in every detail (face, eyes, colours, fur or hair, clothes, proportions, style, and anything it holds). Only the pose changes. Use image 1 only to understand the real subject.${group ? " In EVERY cell the SAME group appears TOGETHER, touching, with the same relative sizes." : ""}
${CELLS12}
${HELD}
No text, no numbers, no grid lines. Background of the whole image: one flat solid pure green (#00FF00), no floor, no shadows.`;
};

// a group's pose sheet (operator 11-15): the same group in every cell, always together
const GROUP_LOOK = {
  fluff: "each of them as its own chubby round fur-ball plush creature in exactly the style of image 2 (small round pale 3D plush fur balls, soft fur texture, tiny black dot eyes, small pink blush, short stubby feet)",
  figure: "each of them as its own cute small 3D figurine: real body shape simplified, slightly chibi proportions (bigger heads), soft matte clay/plush 3D render, tiny black dot eyes, small pink blush",
};
export const GROUP_SHEET_PROMPT = (style, k) => `Image 1 is a real photo of ${groupWho(k)} together (${k.split("+").length} of them).${style === "fluff" ? " Image 2 shows the art style of our game creatures." : ""}

Make a character pose sheet of THIS GROUP, ${GROUP_LOOK[style]}. Keep what makes each one recognisable: hair or fur colours and markings, glasses, face features, clothing colours (no text). In EVERY cell the SAME group appears TOGETHER, touching, with the same relative sizes. A 3 x 2 grid of equal square cells, every cell the same scale, the group centred in its cell with space around it:
top row: 1) standing together, front view, calm; 2) front view, all with big happy smiles, eyes closed in joy; 3) side view walking together to the right, left feet forward.
bottom row: 4) side view walking together to the right, right feet forward; 5) lying down together asleep, eyes closed; 6) curled up together asleep in one cosy round pile.
${HELD}
No text, no numbers, no grid lines. Background of the whole image: one flat solid pure green (#00FF00), no floor, no shadows.`;

const allowed = o => !!o && ORIGINS.some(r => r.test(o));
function cors(origin) {
  return { "access-control-allow-origin": origin, "access-control-allow-methods": "POST, OPTIONS", "access-control-allow-headers": "content-type", "access-control-max-age": "86400", vary: "origin" };
}
const json = (body, status, origin) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json; charset=utf-8", ...(origin ? cors(origin) : {}) } });
const b64bytes = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));

let styleRef = null;   // fetched once per isolate
async function styleImage() {
  if (styleRef) return styleRef;
  const r = await fetch(STYLE_URL);
  if (!r.ok) throw new Error("style ref " + r.status);
  return (styleRef = new Uint8Array(await r.arrayBuffer()));
}

const statusError = (what, r, body) => {
  const e = body?.error || {};
  // known codes only: a refusal is final (a purchase waits 3 days for Play's refund), and billing_hard_limit_reached was
  // reported with type "image_generation_user_error". An unknown 4xx is ours: it can be tried again and the operator hears of it
  const rejected = r.status < 500 && /^(moderation|content_policy|safety|invalid_image)/.test(e.code || "");
  return Object.assign(new Error(`${what} HTTP ${r.status} ${e.code || ""}`), { sent: true, unbilled: true, rejected, ours: r.status < 500 && !rejected });
};

/**
 * One OpenAI image edit: {prompt, image (base64 PNG), ref (send the style picture too), quality, size} -> {mime, data}.
 * Errors carry .sent once the request left for OpenAI (the money reservation then stays), .billed when OpenAI answered
 * 200 without a picture, .unbilled for any error status (the reservation comes back), .rejected when it will not draw
 * THIS picture, .ours when the 4xx is our own trouble (quota, rate, key, a bad parameter). One retry on 5xx, none on 4xx.
 */
export async function callOpenAI({ prompt, image, ref, look, quality, size }, env) {
  const form = new FormData();
  for (const [k, v] of Object.entries({ model: env.MODEL || MODEL, prompt, quality, size, output_format: "webp", output_compression: "80" })) form.append(k, v);
  form.append("image[]", new Blob([b64bytes(image)], { type: "image/png" }), "photo.png");
  if (look) form.append("image[]", new Blob([b64bytes(look)], { type: "image/webp" }), "look.webp");
  else if (ref) form.append("image[]", new Blob([await styleImage()], { type: "image/jpeg" }), "style.jpg");
  const sent = e => Object.assign(e, { sent: true });
  for (let attempt = 0; ; attempt++) {
    let r;
    try { r = await fetch(OPENAI_URL, { method: "POST", headers: { authorization: `Bearer ${secret(env.OPENAI_KEY)}` }, body: form }); }
    catch (e) { throw sent(new Error("model network " + (e?.message || e))); }
    if (r.status >= 500 && attempt === 0) continue;
    const body = await r.json().catch(() => ({}));
    if (!r.ok) throw statusError("model", r, body);
    const data = body?.data?.[0]?.b64_json;
    if (!data) throw Object.assign(sent(new Error("model gave no image")), { billed: true });
    return { mime: `image/${body.output_format || "webp"}`, data };
  }
}

// ---------- /card: the catch card's one line + two traits (operator 11-27) ----------
// llm-registry: lab.catch_card (ai-hub/llm-registry.toml). This Worker cannot read that file: keep CARD_MODEL and
// CARD_PROMPT in step with the entry.
const CARD_MODEL = "gpt-5.4-mini";
const CARD_URL = "https://api.openai.com/v1/responses";
const CARD_IMAGE_MAX = 300_000;   // base64 chars: the app sends a small (<= 512 px) JPEG
const CARD_LINE_MAX = 34, CARD_TAG_MAX = 8;
const KO_KIND = { dog: "강아지", cat: "고양이", person: "사람" };
export const CARD_PROMPT = `너는 '리얼뽑기' 앱의 뽑기 카드 문구를 쓴다. 사진은 방금 집게로 뽑힌 진짜 녀석이다.
- line: 사진 속 장소와 하던 일로 "(어디)에서 (무엇)하다 뽑힘." + 짧은 뒷이야기 한 문장. 전부 ${CARD_LINE_MAX}자 이내, 한 줄.
- tags: 이 녀석의 성격이나 특징 두 개. 각각 2~5자 한 단어.
- 사람이면 외모·몸매·나이·성별·인종·건강·감정 상태를 평가하거나 짐작하지 않는다. 장소·하던 일·든 물건만 쓴다.
- 사진에 보이는 글자·이름·상표는 옮겨 적지 않는다. 뒷이야기는 귀엽고 무해하게 지어내도 된다.
- 사진이 흐리면 종류와 장소만 보고 무난하게 쓴다.
예시 (그대로 베끼지 말 것):
{"line":"소파 구석에서 동그랗게 자다 뽑힘. 꿈에서 츄르 먹던 중","tags":["잠꾸러기","말랑함"]}
{"line":"책상 앞에서 마감이랑 눈싸움하다 뽑힘. 커피는 이미 식음","tags":["야근러","커피수혈"]}
{"line":"산책길 전봇대 냄새 맡다 뽑힘. 아직 반도 못 맡음","tags":["킁킁박사","직진"]}`;
const CARD_SCHEMA = { type: "object", additionalProperties: false, required: ["line", "tags"],
  properties: { line: { type: "string" }, tags: { type: "array", items: { type: "string" } } } };
const imageMime = b64 => (b64.startsWith("iVBOR") ? "image/png" : b64.startsWith("UklGR") ? "image/webp" : "image/jpeg");

/** The model's {line, tags} -> the card's {line, tags:[2]}, cut to length; null when it is not usable. */
export function cardLine(out) {
  const clean = s => (typeof s === "string" ? s.replace(/\s+/g, " ").trim().replace(/^["'“”]+|["'“”]+$/g, "").trim() : "");
  const cut = (s, n) => Array.from(s).slice(0, n).join("").trim();
  const line = cut(clean(out?.line), CARD_LINE_MAX);
  const tags = Array.isArray(out?.tags) ? out.tags.map(t => cut(clean(t).replace(/^#/, ""), CARD_TAG_MAX)).filter(Boolean) : [];
  return line && tags.length >= 2 ? { line, tags: tags.slice(0, 2) } : null;
}

/** One Responses API call for the card line; errors carry .sent / .rejected / .billed like callOpenAI. */
export async function callCard({ kind, image }, env) {
  const sent = e => Object.assign(e, { sent: true });
  const who = kind.split("+").map(k => KO_KIND[k] || k).join(" + ");
  let r;
  try {
    r = await fetch(CARD_URL, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${secret(env.OPENAI_KEY)}` },
      body: JSON.stringify({ model: env.CARD_MODEL || CARD_MODEL, max_output_tokens: 600, reasoning: { effort: "low" }, store: false,
        input: [{ role: "system", content: CARD_PROMPT },
                { role: "user", content: [{ type: "input_text", text: `종류: ${who}` },
                                          { type: "input_image", image_url: `data:${imageMime(image)};base64,${image}`, detail: "low" }] }],
        text: { format: { type: "json_schema", name: "card", schema: CARD_SCHEMA, strict: true } } }),
    });
  } catch (e) { throw sent(new Error("card network " + (e?.message || e))); }
  const body = await r.json().catch(() => ({}));
  if (!r.ok) throw statusError("card", r, body);
  let out = null;
  try { out = cardLine(JSON.parse(body.output?.find(o => o.type === "message")?.content?.[0]?.text ?? "")); } catch {}
  if (!out) throw Object.assign(sent(new Error("card unusable")), { billed: true });
  return out;
}

// ---------- counters ----------
// take(k, limit) adds one only while below limit and returns the new count (0 = refused); give(k) hands one back.
// add(k, n, limit) adds n only if the total stays <= limit and returns the new total (0 = refused); add(k, -n) refunds.
export class MemoryCounts {
  constructor() { this.m = new Map(); }
  async take(k, limit) { const n = this.m.get(k) || 0; if (n >= limit) return 0; this.m.set(k, n + 1); return n + 1; }
  async give(k) { const n = this.m.get(k) || 0; if (n > 0) this.m.set(k, n - 1); }
  async add(k, n, limit) { const t = (this.m.get(k) || 0) + n; if (t > limit) return 0; this.m.set(k, t); return t; }
  async get(k) { return this.m.get(k) || 0; }
}
// one row per key per day; the day rows (they hold network addresses) go after 3 days (prune, daily cron)
export class D1Counts {
  constructor(db) { this.db = db; }
  async take(k, limit) {
    if (limit <= 0) return 0;   // "0" = off: the INSERT branch below has no WHERE
    const r = await this.db.prepare("INSERT INTO counts (k, n) VALUES (?1, 1) ON CONFLICT(k) DO UPDATE SET n = n + 1 WHERE n < ?2 RETURNING n").bind(k, limit).first();
    return r ? r.n : 0;
  }
  async give(k) { await this.db.prepare("UPDATE counts SET n = n - 1 WHERE k = ?1 AND n > 0").bind(k).run(); }
  async add(k, n, limit) {
    if (n > limit) return 0;   // the INSERT branch has no WHERE
    const r = await this.db.prepare("INSERT INTO counts (k, n) VALUES (?1, ?2) ON CONFLICT(k) DO UPDATE SET n = n + ?2 WHERE n + ?2 <= ?3 RETURNING n").bind(k, n, limit).first();
    return r ? r.n : 0;
  }
  async get(k) { const r = await this.db.prepare("SELECT n FROM counts WHERE k = ?1").bind(k).first(); return r ? r.n : 0; }
  /** Drops the rows of days before `day`. Only keys that start with a date: usd|, pv: and the rest live on. */
  async prune(day) { await this.db.prepare("DELETE FROM counts WHERE k GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]|*' AND k < ?1").bind(day).run(); }
}

// one IPv6 user holds a whole /64: count per network, not per address (security review)
// expanded to 8 groups first, so every spelling of one /64 is one key; anything malformed shares the "?" bucket
export function ipKey(ip) {
  if (!ip || typeof ip !== "string") return "?";
  if (!ip.includes(":")) return /^\d{1,3}(\.\d{1,3}){3}$/.test(ip) ? ip : "?";
  let t = ip.toLowerCase();
  const v4 = t.match(/:(\d{1,3}(?:\.\d{1,3}){3})$/);   // an IPv4 tail fills the last two groups
  if (v4) t = t.slice(0, -v4[1].length) + "0:0";
  const halves = t.split("::");
  if (halves.length > 2) return "?";
  const head = halves[0] ? halves[0].split(":") : [], tail = halves.length === 2 && halves[1] ? halves[1].split(":") : [];
  const fill = 8 - head.length - tail.length;
  if (halves.length === 1 ? fill !== 0 : fill < 1) return "?";
  const g = [...head, ...Array(halves.length === 2 ? fill : 0).fill("0"), ...tail];
  if (!g.every(x => /^[0-9a-f]{1,4}$/.test(x))) return "?";
  return g.slice(0, 4).map(x => x.replace(/^0+(?=.)/, "")).join(":") + "::/64";
}
const num = (v, d) => (v === undefined || v === "" ? d : +v);   // "0" is a real limit (the off switch)
const goodLook = s => typeof s === "string" && !!s && s.length <= LOOK_MAX && /^[A-Za-z0-9+/=]+$/.test(s);
const goodImage = s => typeof s === "string" && !!s && s.length <= IMAGE_MAX && /^[A-Za-z0-9+/=]+$/.test(s);
const goodDevice = s => /^dev-[a-z0-9]{8,32}$/.test(s || "");

/** Reserve the month's cents, call the model, refund the cents only if the request never left for OpenAI. */
// dev = the operator's debug token (the dev app): its own month ceiling DEV_MONTH_CENTS, so testing never eats the
// public ceiling and the public never blocks testing; MONTH_CENTS = "0" still stops both (operator 11-16).
// bucket "paid" = bought sheets, on PAID_MONTH_CENTS (a runaway guard only): free testers can never block a buyer (review M3)
const BUCKETS = { pub: ["usd", "MONTH_CENTS", 500], dev: ["devusd", "DEV_MONTH_CENTS", 2000], paid: ["paidusd", "PAID_MONTH_CENTS", 5000],
  // card lines (security review 11-28): their own ceiling, so they can never eat the previews' and free sheets' month
  card: ["cardusd", "CARD_MONTH_CENTS", 300] };
// several jobs (style "both") are reserved as one sum and drawn in parallel -> {off} or [{img} | {err}] in job order
async function paidCalls(jobs, cents, env, counts, day, dev = false) {
  const [key, capVar, capDefault] = BUCKETS[dev === true ? "dev" : dev || "pub"];
  const kUsd = `${key}|${day.slice(0, 7)}`;
  const cap = num(env.MONTH_CENTS, 500) <= 0 ? 0 : num(env[capVar], capDefault);
  if (cap <= 0 || !(await counts.add(kUsd, cents * jobs.length, cap))) return { off: true, month: cap > 0 };   // month: full until the 1st
  return Promise.all(jobs.map(async job => {
    try {
      return { img: await (job.card ? env.callCard || callCard : env.callModel || callOpenAI)(job, env) };
    } catch (e) {
      console.log("model failed", e?.message || e);   // status only: never the model's words about the photo
      if (!e?.sent || e?.rejected || e?.unbilled) await counts.add(kUsd, -cents, cap);
      if (e?.ours) await counts.take(`${day}|ours`, 1e9);   // no credit, rate limit, key: the operator hears of it (/usage)
      return { err: e };
    }
  }));
}
async function paidCall(job, cents, env, counts, day, onFail, dev = false) {
  const r = await paidCalls([job], cents, env, counts, day, dev);
  if (r.off) { await onFail({}); return r; }
  if (r[0].err) await onFail(r[0].err);
  return r[0];
}
// not the picture's fault: the call never left, OpenAI failed, or it was our own trouble (429, key)
const refundable = e => !e.sent || (!e.rejected && !e.billed);
const FAIL_BACK = 3;
/**
 * What a failed free draw gives back: {slot} the device's own count, {day} the network's and everyone's day slots.
 * A refused or billed picture keeps the day slots, and the device gets its own back [FAIL_BACK] times a day (counted
 * under [key]): junk pictures cannot be retried for free until they drain the month (review M1 11-13, r61 A1).
 */
async function givesBack(errs, counts, key) {
  if (errs.every(refundable)) return { slot: true, day: true };
  return { slot: !!(await counts.take(key, FAIL_BACK)), day: false };
}
/** The answer to a failed draw. "month" = full until the 1st, "refused" = this picture will not be drawn. */
function failure(rs, back) {
  if (rs.off) return json({ error: rs.month ? "month" : "off" }, 503);
  if (rs.some(r => r.err?.rejected)) return json({ error: "refused", back }, 422);
  return json({ error: "model", back }, 502);
}

const previewJob = b => ({ prompt: (b.kind.includes("+") ? GROUP_PROMPTS : PROMPTS)[b.style](b.kind), image: b.image, ref: b.style === "fluff", quality: "low", size: "1024x1024" });

async function transform(b, req, env, counts, day, origin, dev, ledger) {
  if (!STYLES.includes(b.style) || !validKind(b.kind) || !goodDevice(b.device) || !goodImage(b.image)) return json({ error: "bad request" }, 400, origin);
  if (!secret(env.OPENAI_KEY)) return json({ error: "off" }, 503, origin);
  if (dev) {   // the dev app: no day counters, its own month ceiling
    const r = await paidCall(previewJob(b), CENTS.preview, env, counts, day, async () => {}, true);
    if (r.off) return json({ error: "off" }, 503, origin);
    if (r.err) return json({ error: "model" }, 502, origin);
    return json({ mime: r.img.mime, image: r.img.data }, 200, origin);
  }

  // operator 11-18: PREVIEW_FREE previews per device in all (not a day), on top of the network and site day caps
  const perDev = num(env.PREVIEW_FREE, 10), all = num(env.ALL_DAY, 30), perIp = num(env.IP_DAY, 15);
  const kAll = `${day}|all`, kDev = `pv:${b.device}`, kIp = `${day}|ip:${ipKey(req.headers.get("cf-connecting-ip"))}`;
  if (!(await counts.take(kAll, all))) return json({ error: "all" }, 429, origin);
  let used = false, ipOk = 0, broke = false;
  try {
    ipOk = await counts.take(kIp, perIp);
    if (ipOk) used = await ledger.takeFree(kDev, perDev);
  } catch (e) { broke = true; console.log("counter failed", e?.message); }
  if (!ipOk || !used) {
    await counts.give(kAll); if (ipOk) await counts.give(kIp);
    // a D1 failure is ours: "busy", not "your previews are gone" (review 11-19 L5)
    // a network's day cap is not the device's own count: "all", so the app keeps its "N left" (review 11-19 M1)
    return broke ? json({ error: "busy" }, 503, origin) : json({ error: ipOk ? "device" : "all" }, 429, origin);
  }
  const rs = await paidCalls([previewJob(b)], CENTS.preview, env, counts, day);
  if (rs.off || rs[0].err) {
    const back = rs.off ? { slot: true, day: true } : await givesBack([rs[0].err], counts, `${day}|fail:${b.device}`);
    if (back.slot) await ledger.giveFree(kDev);
    if (back.day) { await counts.give(kIp); await counts.give(kAll); }
    return failure(rs, back.slot);
  }
  const r = rs[0];
  return json({ mime: r.img.mime, image: r.img.data, left: await ledger.freeLeft(kDev, perDev).catch(() => null) }, 200, origin);
}

// a card line per catch: CARD_DAY a device, CARD_IP_DAY a network, CARD_ALL_DAY for everyone a day, on CARD_MONTH_CENTS
async function card(b, req, env, counts, day, dev, text) {
  const goodSmall = typeof b.image === "string" && !!b.image && b.image.length <= CARD_IMAGE_MAX && /^[A-Za-z0-9+/=]+$/.test(b.image);
  if (!validKind(b.kind) || !goodDevice(b.device) || !goodSmall) return json({ error: "bad request" }, 400);
  if (!secret(env.OPENAI_KEY)) return json({ error: "off" }, 503);
  const job = { card: true, kind: b.kind, image: b.image };
  const answer = r => (r.off ? json({ error: "off" }, 503) : r.err ? json({ error: "model" }, 502) : json(r.img));
  if (dev) return answer(await paidCall(job, CENTS.card, env, counts, day, async () => {}, true));
  const ig = await integrity(req, env, "/card", b, text, counts, day);
  if (ig === "off" || ig === "busy") return json({ error: ig }, 503);
  if (ig !== "ok") return json({ error: "integrity" }, 403);
  // a device id is app-made: one network is capped a day too, like the free sheets (security review 11-28)
  const kAll = `${day}|cardall`, kIp = `${day}|cardip:${ipKey(req.headers.get("cf-connecting-ip"))}`, kDev = `${day}|card:${b.device}`;
  const taken = [];
  for (const [k, lim, err] of [[kAll, num(env.CARD_ALL_DAY, 300), "all"], [kIp, num(env.CARD_IP_DAY, 60), "all"], [kDev, num(env.CARD_DAY, 40), "device"]]) {
    if (!(await counts.take(k, lim))) { for (const t of taken) await counts.give(t); return json({ error: err }, 429); }
    taken.push(k);
  }
  return answer(await paidCall(job, CENTS.card, env, counts, day, async e => { if (refundable(e)) for (const t of taken) await counts.give(t); }, "card"));
}

function sheetJob(b, style) {
  // operator 11-18: the pet is the preview the player liked, in poses: that picture goes in as image 2
  if (String(b.layout) === "12" && goodLook(b.look)) return { prompt: LOOK_SHEET_PROMPT(b.kind), image: b.image, look: b.look, quality: "medium", size: "1536x1024" };
  return String(b.layout) === "12"
    ? { prompt: SHEET12_PROMPT(style, b.kind), image: b.image, ref: style === "fluff", quality: "medium", size: "1536x1024" }
    : b.kind.includes("+")
    ? { prompt: GROUP_SHEET_PROMPT(style, b.kind), image: b.image, ref: style === "fluff", quality: "medium", size: "1536x1024" }
    : style === "figure"
    ? { prompt: FIGURE_SHEET_PROMPT(b.kind), image: b.image, ref: false, quality: "medium", size: "1536x1024" }
    : { prompt: SHEET_PROMPT(b.kind), image: b.image, ref: true, quality: "medium", size: "1536x1024" };
}
const layoutOf = b => (String(b.layout) === "12" ? "12" : "6");

// ---------- Play: integrity, purchases, free test sheets (spec-release.md §2-§4) ----------

const google = env => env.google || { decodeIntegrity, getPurchase, acknowledgePurchase };
const bytesB64 = u8 => { let s = ""; for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode(...u8.subarray(i, i + 0x8000)); return btoa(s); };
const sha256hex = async t => Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t))), x => x.toString(16).padStart(2, "0")).join("");

/** "ok" | "off" (no service account: nothing can be checked) | a failure reason. Statuses only in logs. */
async function integrity(req, env, path, b, text, counts, day) {
  if (!env.google && !secret(env.GOOGLE_SA)) return "off";
  const tok = req.headers.get("x-integrity") || "";
  if (!tok) return "missing";
  // Google allows about 10,000 of these a day for the app: /usage shows the number and ai-hub warns at 7,000. Counting only
  const tally = k => counts.add(`${day}|${k}`, 1, 1e9).catch(() => {});
  await tally("integrity");
  try {
    const v = await google(env).decodeIntegrity(env, tok);
    const want = await requestHash(path, b.device, text);
    const r = integrityVerdict(v, { pkg: env.PKG || "kr.dot.catchpet", certHex: certHex(env.CERT_SHA256), requestHash: want, now: Date.now() });
    if (r !== "ok") console.log("integrity", r, v?.appIntegrity?.appRecognitionVerdict, v?.deviceIntegrity?.deviceRecognitionVerdict);   // Google leaves the names empty for a phone it does not trust: "pkg" alone does not say which
    // a phone frozen between the token and the upload: the app asks again with a new token, a 403 would end its purchase
    return r === "old" ? "busy" : r;
  } catch (e) {
    console.log("integrity call", e?.status);
    if (e?.status === 429) await tally("google429");
    return e?.status === 0 ? "off" : (e?.status === 400 ? "badtoken" : "busy");   // Google trouble is retryable (review M2)
  }
}

const BEAT = 20_000, REDO_DAY = 3;
/** Keeps the row of a live draw fresh, so only a dead one is taken over (free and paid, r61 fix 3). */
async function drawing(token, ledger, work) {
  const beat = setInterval(() => ledger.beat(token, Date.now()).catch(() => {}), BEAT);
  try { return await work(); } finally { clearInterval(beat); }
}
/**
 * A dead draw is taken over [REDO_DAY] times a day per [who] (a device, or one purchase): each may cost OpenAI money
 * again, and an app closed over and over must not drain the month. Beyond that the row stays as it is, dead and with
 * its free one still counted, and the answer is "later" ("all" would offer the 700-won button).
 */
async function tooOften(token, who, counts, day, ledger) {
  if (await counts.take(`${day}|redo:${who}`, REDO_DAY)) return false;
  await ledger.beat(token, 0);
  return true;
}

async function sheet(b, req, env, counts, day, dev, ledger, text) {
  if (!validKind(b.kind) || !goodDevice(b.device) || !goodImage(b.image) || !/^[A-Za-z0-9_-]{1,64}$/.test(b.entry || "")) return json({ error: "bad request" }, 400);
  const style = b.style ?? "fluff";   // apps before 0.3.8 send no style: the fur-ball sheet
  const both = style === "both";      // operator 11-28: fur-ball AND figurine in one request, one free sheet / one purchase
  if (!both && !SHEET_STYLES.includes(style)) return json({ error: "bad request" }, 400);
  if (!secret(env.OPENAI_KEY)) return json({ error: "off" }, 503);
  const styles = both ? SHEET_STYLES : [style];
  // both: each style's own chosen preview comes in looks.{fluff, figure}
  const jobOf = s => sheetJob(both ? { ...b, look: b.looks?.[s] } : b, s);
  const out = imgs => (both ? { sheets: Object.fromEntries(styles.map((s, i) => [s, { mime: imgs[i].mime, image: imgs[i].data }])) }
                            : { mime: imgs[0].mime, image: imgs[0].data });
  const failed = rs => !!rs.off || rs.some(r => r.err);

  if (dev) {   // the dev app: no integrity, no purchase, no limits, its own month ceiling (operator 11-16)
    const rs = await paidCalls(styles.map(jobOf), CENTS.sheet, env, counts, day, true);
    if (failed(rs)) return failure(rs);
    return json({ ...out(rs.map(r => r.img)), layout: layoutOf(b) });
  }

  const ig = await integrity(req, env, "/sheet", b, text, counts, day);
  if (ig === "off" || ig === "busy") return json({ error: ig }, 503);
  if (ig !== "ok") return json({ error: "integrity" }, 403);

  const token = typeof b.purchaseToken === "string" ? b.purchaseToken : "";
  const fromR2 = async o => ({ mime: o.httpMetadata?.contentType || "image/webp", data: bytesB64(new Uint8Array(await o.arrayBuffer())) });
  if (!token) return freeSheet(b, req, env, counts, day, ledger, { style, styles, jobOf, out, failed, fromR2 });

  if (token.length > 512 || PRODUCT_STYLE[b.product] !== style) return json({ error: "bad request" }, 400);
  const g = google(env);
  // acknowledge, never consume: the app consumes once the sheets are saved on the phone (review 11-29 C1)
  const ack = async () => {
    try { if (await g.acknowledgePurchase(env, b.product, token)) await ledger.markConsumed(token); }
    catch (e) { console.log("acknowledge", e?.status); }   // the next fetch of the stored sheet tries again
  };
  // both: one R2 object per style, "<key>.fluff" and "<key>.figure"
  const partKey = (key, s) => (both ? `${key}.${s}` : key);
  let c = await ledger.claim(token, b.product, b.device, Date.now());
  if (c.go === "mismatch") return json({ error: "bad request" }, 400);
  if (c.go === "busy") return json({ error: "busy" }, 409);
  // 402 and not 422: every app version reads a 402 as final and says "Play refunds it in 3 days"
  if (c.go === "refused") return json({ error: "refused" }, 402);
  if (c.go === "cached") {
    if (c.device && c.device !== b.device) return json({ error: "purchase" }, 402);   // another phone's token (review M2)
    const parts = await Promise.all(styles.map(s => env.SHEETS.get(partKey(c.key, s))));
    if (!parts.some(o => !o)) {
      if (!c.consumed) await ack();
      return json({ ...out(await Promise.all(parts.map(fromR2))), layout: c.layout });
    }
    // a part expired from R2: draw it again below if Google still holds the purchase unconsumed, else 402 (review H3)
    await ledger.redo(token);
    c = await ledger.claim(token, b.product, b.device, Date.now());
    if (c.go !== "draw") return json({ error: "busy" }, 409);
  }
  const key = `sheet/${await sha256hex(token)}`;
  // what an earlier try stored is not drawn (or paid) again: one half of "both", or all of it when only the row died
  const have = await Promise.all(styles.map(s => env.SHEETS.get(partKey(key, s)).catch(() => null)));
  if (c.dead && !have.every(Boolean) && await tooOften(token, await sha256hex(token), counts, day, ledger)) return json({ error: "later" }, 429);
  return drawing(token, ledger, async () => {
    // "new" and "draw" (a failed or dead earlier try) both ask Google first: a refund in between draws nothing (review M1)
    const drop = async () => (c.go === "new" ? ledger.forget(token) : ledger.fail(token));
    let p;
    try { p = await g.getPurchase(env, b.product, token); }
    catch (e) {
      console.log("purchase check", e?.status);
      await drop();
      if (e?.status === 0) return json({ error: "off" }, 503);
      // only "this token is not a purchase" is final; a Google outage or our auth trouble is retryable (review M2)
      return [400, 404, 410].includes(e?.status) ? json({ error: "purchase" }, 402) : json({ error: "busy" }, 503);
    }
    const v = purchaseVerdict(p);
    if (v !== "ok") { await drop(); return json({ error: v === "pending" ? "pending" : "purchase" }, 402); }
    // the app puts its device id on the purchase (obfuscatedAccountId): another phone's token draws nothing (review M2)
    if (p.obfuscatedExternalAccountId && p.obfuscatedExternalAccountId !== b.device) { await drop(); return json({ error: "purchase" }, 402); }
    const todo = styles.filter((s, i) => !have[i]);
    const rs = todo.length ? await paidCalls(todo.map(jobOf), CENTS.sheet, env, counts, day, "paid") : [];
    const fresh = rs.off ? [] : rs;
    try {
      await Promise.all(todo.map((s, i) => fresh[i]?.img && env.SHEETS.put(partKey(key, s), b64bytes(fresh[i].img.data), { httpMetadata: { contentType: fresh[i].img.mime } })));
      if (!failed(rs)) await ledger.finish(token, key, layoutOf(b));
    } catch (e) {   // the sheet is drawn and paid for: hand it over anyway (review M4); unconsumed, a retry draws again
      console.log("store failed", e?.message);
      if (!failed(rs)) await ledger.fail(token).catch(() => {});
    }
    if (failed(rs)) {
      if (!rs.off && rs.some(r => r.err?.rejected)) { await ledger.refuse(token); return json({ error: "refused" }, 402); }
      await ledger.fail(token); return failure(rs);
    }
    const imgs = await Promise.all(styles.map((s, i) => (have[i] ? fromR2(have[i]) : fresh[todo.indexOf(s)].img)));
    await ack();
    return json({ ...out(imgs), layout: layoutOf(b) });
  });
}

const FREE_KEEP = 24 * 3600e3, REFUSED_DAY = 3;
/**
 * A free pet sheet, kept a day in R2 (r61 A3): the app may be closed while it is drawn, and it is the player's only
 * one. The row "free:<hash>" makes the same request one draw and one count: a repeat gets the stored pictures, or 409
 * while the first still draws. The key holds the picture's hash, not only the entry id: ids started over with a
 * reinstall before 0.8.4. A failed draw drops its row; a drawn half stays in R2 and is not drawn again. A refused
 * picture is not billed and never costs the free one; after [REFUSED_DAY] of them the device waits for tomorrow.
 */
async function freeSheet(b, req, env, counts, day, ledger, { style, styles, jobOf, out, failed, fromR2 }) {
  const total = num(env.FREE_SHEETS, 0);
  const id = await sha256hex([b.device, b.entry, b.kind, style, layoutOf(b), await sha256hex(b.image)].join("|"));
  const row = `free:${id}`, keyOf = s => `free/${id}.${s}`;
  const stored = async s => { const o = await env.SHEETS.get(keyOf(s)).catch(() => null); return o && !(o.uploaded && Date.now() - +new Date(o.uploaded) > FREE_KEEP) ? o : null; };
  const answer = async imgs => json({ ...out(imgs), layout: layoutOf(b), free_left: await ledger.freeLeft(b.device, total).catch(() => null) });
  const claim = () => ledger.claim(row, `free_${style}`, b.device, Date.now());
  let c = await claim();
  if (c.go === "cached") {
    const parts = await Promise.all(styles.map(stored));
    if (parts.every(Boolean)) return answer(await Promise.all(parts.map(fromR2)));
    // older than a day: drawn again on the free one it already counted, like a dead draw
    await ledger.redo(row);
    c = await claim();
  }
  if (c.go !== "new" && c.go !== "draw") return json({ error: "busy" }, 409);
  const isNew = c.go === "new", kRefused = `${day}|refused:${b.device}`;
  const have = await Promise.all(styles.map(stored));
  const whole = !isNew && have.every(Boolean);   // only its row died: nothing to draw, so no limit applies
  if (!whole && await counts.get(kRefused) >= REFUSED_DAY) {
    if (isNew) await ledger.drop(row); else await ledger.beat(row, 0);
    return json({ error: "later" }, 429);
  }
  if (!whole && (c.dead || c.drawn) && await tooOften(row, b.device, counts, day, ledger)) return json({ error: "later" }, 429);

  // a device id is app-made: one network and everyone are capped a day too (security review)
  const kIp = `${day}|freeip:${ipKey(req.headers.get("cf-connecting-ip"))}`, kAll = `${day}|freeall`;
  if (isNew) {   // "draw" = a Worker died mid-draw: that one is counted already
    const refuse = async (error, status, ...taken) => { for (const k of taken) await counts.give(k); await ledger.drop(row); return json({ error }, status); };
    if (!(await counts.take(kAll, num(env.FREE_ALL_DAY, 60)))) return refuse("all", 429);
    if (!(await counts.take(kIp, num(env.FREE_IP_DAY, 6)))) return refuse("all", 429, kAll);
    let got = false;
    try { got = await ledger.takeFree(b.device, total); }
    catch (e) { console.log("counter failed", e?.message); return refuse("busy", 503, kIp, kAll); }
    if (!got) return refuse("free", 429, kIp, kAll);
  }
  return drawing(row, ledger, async () => {
    const todo = styles.filter((s, i) => !have[i]);
    const rs = todo.length ? await paidCalls(todo.map(jobOf), CENTS.sheet, env, counts, day) : [];
    const drawn = s => (rs.off ? null : rs[todo.indexOf(s)]?.img);
    let kept = true;
    await Promise.all(todo.map(s => drawn(s) && env.SHEETS.put(keyOf(s), b64bytes(drawn(s).data), { httpMetadata: { contentType: drawn(s).mime } })))
      .catch(e => { kept = false; console.log("store failed", e?.message); });   // handed over anyway
    // drawn once before: its free one paid for that, so it is not handed back, and the row waits for the next try
    if (failed(rs) && c.drawn) { await ledger.fail(row); return json({ error: "later" }, 429); }
    if (failed(rs)) {
      const errs = rs.off ? [] : rs.filter(r => r.err).map(r => r.err), refused = errs.some(e => e.rejected);
      if (refused) await counts.take(kRefused, 1e9);
      const back = refused ? { slot: true, day: false } : await givesBack(errs, counts, `${day}|sheetfail:${b.device}`);
      if (back.slot) await ledger.giveFree(b.device);
      if (back.day && isNew) { await counts.give(kIp); await counts.give(kAll); }   // a taken-over one took none today
      await ledger.drop(row);
      return failure(rs, back.slot);
    }
    if (kept) await ledger.finish(row, keyOf(""), layoutOf(b)); else await ledger.drop(row);
    return answer(await Promise.all(styles.map((s, i) => (have[i] ? fromR2(have[i]) : drawn(s)))));
  });
}

const REASONS = ["odd", "person", "other"];
// one rate-limit gate for every metered path, before integrity: a junk token must not cost a Google call (review 11-19 L4)
const slow = async (req, env) => !!env.LIMIT && !(await env.LIMIT.limit({ key: req.headers.get("cf-connecting-ip") || "?" })).success;

// room for one more free pet (two sheets) under the public month ceiling
const roomLeft = (spent, cap) => cap > 0 && spent + 2 * CENTS.sheet <= cap;

export async function handle(req, env, counts, { day = new Date(Date.now() + 9 * 3600e3).toISOString().slice(0, 10), ledger = new Ledger(env.DB) } = {}) {   // KST day
  if (req.method === "GET" && new URL(req.url).pathname === "/usage") {   // aggregates only, no app header (ai-hub's poller)
    if (await slow(req, env)) return json({ error: "slow down" }, 429);
    const month = day.slice(0, 7), cap = num(env.MONTH_CENTS, 500);
    const [spent, paid, cards, ours, checks, refused, reports, reportsBefore] = await Promise.all([`usd|${month}`, `paidusd|${month}`, `cardusd|${month}`, `${day}|ours`,
      `${day}|integrity`, `${day}|google429`, `${day}|reportall`, `${new Date(Date.parse(day) - 86400e3).toISOString().slice(0, 10)}|reportall`].map(k => counts.get(k)));
    return json({ month, day, spentCents: spent, capCents: cap, capHit: !roomLeft(spent, cap), paidCents: paid, paidCapCents: num(env.PAID_MONTH_CENTS, 5000),
                  cardCents: cards, cardCapCents: num(env.CARD_MONTH_CENTS, 300), openaiTrouble: ours,
                  integrityToday: checks, google429: refused, reportsToday: reports, reportsYesterday: reportsBefore });
  }
  const origin = req.headers.get("origin"), app = req.headers.get("x-app") === "catchpet";
  const dbg = secret(env.DEBUG_PURCHASE), given = req.headers.get("x-purchase") || "";
  // compared as digests so the time taken says nothing about the token (review L4)
  const dev = app && !origin && !!dbg && !!given && (await sha256hex(given)) === (await sha256hex(dbg));
  if (origin ? !allowed(origin) : !app) return json({ error: "origin" }, 403);   // no Origin = the app, no CORS headers
  if (req.method === "OPTIONS" && origin) return new Response(null, { status: 204, headers: cors(origin) });
  const url = new URL(req.url), path = url.pathname;
  if (origin) return json({ error: "off" }, 503, origin);   // the frozen web game: AI is app-only now, it keeps its own picture
  if (req.method === "GET" && path === "/quota") {
    if (await slow(req, env)) return json({ error: "slow down" }, 429);
    const device = url.searchParams.get("device") || "";
    if (!goodDevice(device)) return json({ error: "bad request" }, 400);
    const total = num(env.FREE_SHEETS, 0), pv = num(env.PREVIEW_FREE, 10);
    return json({ free_left: await ledger.freeLeft(device, total), free_total: total,
                  preview_left: await ledger.freeLeft(`pv:${device}`, pv), preview_total: pv,
                  month_open: roomLeft(await counts.get(`usd|${day.slice(0, 7)}`), num(env.MONTH_CENTS, 500)),
                  // asked before Play's payment sheet opens: nobody pays for a picture that cannot be drawn
                  paid_open: !!secret(env.OPENAI_KEY) && num(env.MONTH_CENTS, 500) > 0 && roomLeft(await counts.get(`paidusd|${day.slice(0, 7)}`), num(env.PAID_MONTH_CENTS, 5000)) });
  }
  if (req.method !== "POST" || !["/transform", "/sheet", "/report", "/card"].includes(path)) return json({ error: "not found" }, 404);
  if (+(req.headers.get("content-length") || 0) > BODY_MAX) return json({ error: "too big" }, 413);
  const text = await req.text();
  // Content-Length can be absent (chunked) or wrong: the body itself is held to the same cap (Codex review 11-18)
  if (text.length > BODY_MAX) return json({ error: "too big" }, 413);
  let b = null;
  try { b = JSON.parse(text); } catch {}
  if (!b || typeof b !== "object") return json({ error: "bad request" }, 400);
  if (path === "/report") {
    if (!goodDevice(b.device) || !/^[A-Za-z0-9_-]{1,64}$/.test(b.entry || "") || !validKind(b.kind) || ![...STYLES, "card"].includes(b.style) || !REASONS.includes(b.reason)) return json({ error: "bad request" }, 400);
    if (env.LIMIT) { const { success } = await env.LIMIT.limit({ key: req.headers.get("cf-connecting-ip") || "?" }); if (!success) return json({ error: "slow down" }, 429); }
    // a report needs no app check, so one network and the whole day are capped too, not only the (app-made) device id
    for (const [k, lim] of [[`report:${b.device}`, 20], [`reportip:${ipKey(req.headers.get("cf-connecting-ip"))}`, 30], ["reportall", 500]]) {
      if (!(await counts.take(`${day}|${k}`, lim))) return json({ error: "slow down" }, 429);   // review L2
    }
    await ledger.report(b, Date.now());
    return json({ ok: true });
  }
  if (await slow(req, env)) return json({ error: "slow down" }, 429);
  if (path === "/sheet") return sheet(b, req, env, counts, day, dev, ledger, text);
  if (path === "/card") return card(b, req, env, counts, day, dev, text);
  if (!dev) {
    if (!STYLES.includes(b.style) || !validKind(b.kind) || !goodDevice(b.device) || !goodImage(b.image)) return json({ error: "bad request" }, 400);
    const ig = await integrity(req, env, "/transform", b, text, counts, day);
    if (ig === "off" || ig === "busy") return json({ error: ig }, 503);
    if (ig !== "ok") return json({ error: "integrity" }, 403);
  }
  return transform(b, req, env, counts, day, null, dev, ledger);
}

export default {
  async fetch(req, env, ctx) {
    const res = handle(req, env, new D1Counts(env.DB), { ledger: new Ledger(env.DB) });
    ctx?.waitUntil(res.catch(() => {}));   // the app left: up to 30 s more to finish and store what is nearly drawn
    return res;
  },
  async scheduled(event, env) {   // daily, 04:00 KST: today and the 3 days before it stay
    await new D1Counts(env.DB).prune(new Date(event.scheduledTime + 9 * 3600e3 - 3 * 86400e3).toISOString().slice(0, 10));
  },
};
