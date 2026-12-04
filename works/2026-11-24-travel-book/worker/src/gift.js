// 선물 코드 (operator 12-04, docs/gift-code-api.md): the app uploads a packed .tbook to R2 (multipart, key g/<id>), gets a
// 6-char code, the receiver downloads it by code. Kept 7 days from finish; the row stays 60 days so `find` says "expired".
const MAX_SIZE = 600 * 1024 * 1024, MAX_PART = 16 * 1024 * 1024;
const KEEP_MS = 7 * 86400_000, ROW_MS = 60 * 86400_000, STALE_UP_MS = 86400_000;
const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // 32 letters: a random byte & 31 is uniform
const CODE = /^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$/, ID = /^[0-9a-f]{32}$/;
const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json" } });
const key = id => `g/${id}`;
// an IPv6 user holds a whole /64: limit by that, or a guesser walks fresh addresses
export function ip(req) {
  const a = req.headers.get("cf-connecting-ip") || "?";
  if (!a.includes(":")) return a;
  const [head, tail = ""] = a.toLowerCase().split("::"), h = head ? head.split(":") : [], t = tail ? tail.split(":") : [];
  const all = a.includes("::") ? [...h, ...Array(Math.max(0, 8 - h.length - t.length)).fill("0"), ...t] : h;   // "::" written out
  return all.slice(0, 4).map(g => g.replace(/^0+(?=.)/, "")).join(":");
}
const goodUpload = u => typeof u === "string" && u.length > 0 && u.length <= 1024;

export function newCode() {
  return [...crypto.getRandomValues(new Uint8Array(6))].map(b => ALPHABET[b & 31]).join("");
}

/** What the receiver typed: any case, with or without the dash or spaces. */
export const normCode = c => (typeof c === "string" ? c.toUpperCase().replace(/[\s-]/g, "") : "");

// part / finish / abort only touch an upload this Worker started (the id alone is not enough)
const upRow = (env, id, upload) => env.DB.prepare("SELECT * FROM gifts WHERE id = ?1 AND upload = ?2 AND status = 'up'")
  .bind(id, upload).first();

/** A finished gift by code: the row, or the 404 / 410 answer. */
async function byCode(env, raw, now) {
  const code = normCode(raw);
  const row = CODE.test(code) ? await env.DB.prepare("SELECT * FROM gifts WHERE code = ?1").bind(code).first() : null;
  if (!row) return { res: json({ error: "code" }, 404) };
  if (row.status !== "ok" || row.expires <= now) return { res: json({ error: "expired" }, 410) };
  return { row };
}

/** /gift/<route>; the caller has checked the app token. */
export async function handleGift(req, env, url, now = Date.now()) {
  const route = url.pathname.slice("/gift/".length);
  const method = { start: "POST", part: "PUT", finish: "POST", abort: "POST", find: "POST", file: "GET" }[route];
  if (!method || req.method !== method) return json({ error: "not found" }, 404);
  // find / file are where codes get guessed: a limiter of their own; start shares the 4-a-minute one
  const limiter = route === "start" ? env.LIMIT : route === "find" || route === "file" ? env.GIFT_LIMIT : null;
  if (limiter && !(await limiter.limit({ key: ip(req) })).success) return json({ error: "slow" }, 429);
  // 32^6 codes: one cap for every lookup together as well, so many addresses cannot add up to a sweep
  if ((route === "find" || route === "file") && env.GIFT_ALL && !(await env.GIFT_ALL.limit({ key: "all" })).success) return json({ error: "slow" }, 429);

  if (route === "part") {
    const p = url.searchParams, id = p.get("id"), upload = p.get("upload"), n = +p.get("n");
    if (!ID.test(id || "") || !goodUpload(upload) || !Number.isInteger(n) || n < 1 || n > 10000) return json({ error: "body" }, 400);
    if (+(req.headers.get("content-length") || 0) > MAX_PART) return json({ error: "size" }, 413);
    const row = await upRow(env, id, upload);
    if (!row) return json({ error: "upload" }, 404);
    // every part but the last is >= 5 MiB, so the size said at start caps how many parts there can be (no 160 GB of parts)
    if (n > Math.ceil(row.size / (5 * 1024 * 1024))) return json({ error: "size" }, 413);
    const bytes = await req.arrayBuffer();   // ≤ 16 MB: read whole so the length is known and capped
    if (!bytes.byteLength || bytes.byteLength > MAX_PART) return json({ error: "size" }, 413);
    const part = await env.GIFTS.resumeMultipartUpload(key(id), upload).uploadPart(n, bytes);
    return json({ etag: part.etag });
  }
  if (route === "file") {
    const { res, row } = await byCode(env, url.searchParams.get("code"), now);
    if (res) return res;
    const obj = await env.GIFTS.get(key(row.id));
    if (!obj) return json({ error: "expired" }, 410);
    return new Response(obj.body, { headers: { "content-type": "application/octet-stream", "content-length": String(obj.size) } });
  }

  let b;
  try { b = await req.json(); } catch { return json({ error: "body" }, 400); }
  if (!b || typeof b !== "object") return json({ error: "body" }, 400);

  if (route === "start") {
    const { size, title, giver } = b;
    if (!Number.isInteger(size) || size < 1 || typeof title !== "string" || !title.trim() || title.length > 40 ||
      typeof giver !== "string" || giver.length > 20) return json({ error: "body" }, 400);
    if (size > MAX_SIZE) return json({ error: "size" }, 413);
    const id = [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, "0")).join("");
    const up = await env.GIFTS.createMultipartUpload(key(id), { httpMetadata: { contentType: "application/octet-stream" } });
    await env.DB.prepare("INSERT INTO gifts (id, upload, size, title, giver, status, created) VALUES (?1, ?2, ?3, ?4, ?5, 'up', ?6)")
      .bind(id, up.uploadId, size, title, giver, now).run();
    return json({ id, upload: up.uploadId });
  }
  if (route === "find") {
    const { res, row } = await byCode(env, b.code, now);
    return res || json({ title: row.title, giver: row.giver, size: row.size, expires: new Date(row.expires).toISOString() });
  }

  // finish / abort
  if (!ID.test(b.id || "") || !goodUpload(b.upload)) return json({ error: "body" }, 400);
  const row = await upRow(env, b.id, b.upload);
  if (!row) return json({ error: "upload" }, 404);
  const mp = env.GIFTS.resumeMultipartUpload(key(b.id), b.upload);
  if (route === "abort") {
    try { await mp.abort(); } catch { /* already gone on R2: the row still goes */ }
    await env.DB.prepare("DELETE FROM gifts WHERE id = ?1").bind(b.id).run();
    return json({ ok: true });
  }
  const parts = b.parts;
  if (!Array.isArray(parts) || !parts.length || parts.length > 10000 ||
    !parts.every(p => Number.isInteger(p?.n) && p.n >= 1 && p.n <= 10000 && typeof p.etag === "string" && p.etag.length <= 200)) {
    return json({ error: "body" }, 400);
  }
  let obj;
  try { obj = await mp.complete(parts.map(p => ({ partNumber: p.n, etag: p.etag }))); } catch { return json({ error: "parts" }, 400); }
  // the size said at start is the cap that was checked: anything else is not the book that was promised
  if (obj.size !== row.size || obj.size > MAX_SIZE) {
    await env.GIFTS.delete(key(b.id));
    await env.DB.prepare("DELETE FROM gifts WHERE id = ?1").bind(b.id).run();
    return json({ error: "size" }, 400);
  }
  const expires = now + KEEP_MS;
  for (let i = 0; i < 8; i++) {   // 32^6 ≈ 1e9 codes: a collision is rare, a retry settles it
    const code = newCode();
    try {
      await env.DB.prepare("UPDATE gifts SET code = ?2, expires = ?3, status = 'ok' WHERE id = ?1").bind(b.id, code, expires).run();
      return json({ code, expires: new Date(expires).toISOString() });
    } catch (e) {
      if (!/UNIQUE/i.test(String(e?.message))) throw e;
    }
  }
  return json({ error: "code" }, 503);
}

/** Cron, every minute: a few expired objects deleted (row marked gone), stale uploads aborted, old rows dropped. */
export async function giftCron(env, now = Date.now()) {
  if (!env.GIFTS) return;
  const old = (await env.DB.prepare("SELECT id FROM gifts WHERE status = 'ok' AND expires <= ?1 LIMIT 20").bind(now).all()).results;
  if (old.length) {
    await env.GIFTS.delete(old.map(r => key(r.id)));
    for (const r of old) await env.DB.prepare("UPDATE gifts SET status = 'gone' WHERE id = ?1").bind(r.id).run();
  }
  // an upload the app never finished or aborted (closed mid-way): its parts cost storage until aborted
  const stale = (await env.DB.prepare("SELECT id, upload FROM gifts WHERE status = 'up' AND created < ?1 LIMIT 20")
    .bind(now - STALE_UP_MS).all()).results;
  for (const r of stale) {
    try { await env.GIFTS.resumeMultipartUpload(key(r.id), r.upload).abort(); } catch { /* R2 already dropped it */ }
    await env.DB.prepare("DELETE FROM gifts WHERE id = ?1").bind(r.id).run();
  }
  await env.DB.prepare("DELETE FROM gifts WHERE status = 'gone' AND expires < ?1").bind(now - ROW_MS).run();
}
