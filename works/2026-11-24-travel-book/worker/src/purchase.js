const json = (body, status = 200) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
const DEVICE = /^[0-9a-f]{8,32}$/;
const BOOK = /^[A-Za-z0-9_-]{1,64}$/;
const TOKEN = /^[A-Za-z0-9._:-]{1,2048}$/;
let cached;

const base64url = bytes => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

export async function serviceJwt(sa, now = Math.floor(Date.now() / 1000)) {
  const payload = { iss: sa.client_email, scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600 };
  const part = value => base64url(new TextEncoder().encode(JSON.stringify(value)));
  const unsigned = `${part({ alg: "RS256", typ: "JWT" })}.${part(payload)}`;
  const key = await crypto.subtle.importKey("pkcs8", Uint8Array.from(atob(sa.private_key.replace(/-----[^-]+-----|\s/g, "")), c => c.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  return `${unsigned}.${base64url(new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned))))}`;
}

async function accessToken(env) {
  if (cached?.key === env.GOOGLE_SA_JSON && cached.expires > Date.now() + 60_000) return cached.token;
  const sa = JSON.parse(env.GOOGLE_SA_JSON);
  const r = await (env.fetchGoogle || fetch)("https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    signal: AbortSignal.timeout(20_000),
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: await serviceJwt(sa) }),
  });
  if (!r.ok) throw new Error("oauth");
  const data = await r.json();
  if (typeof data.access_token !== "string") throw new Error("oauth");
  cached = { key: env.GOOGLE_SA_JSON, token: data.access_token, expires: Date.now() + (data.expires_in || 3600) * 1000 };
  return cached.token;
}

const AUTO_MONTH = 10;   // default for env.AUTO_MONTH: refunds the app makes on its own (pick failure, AI ceiling, unsaved book) a KST month per phone
const kstMonthStart = () => Date.parse(new Date(Date.now() + 9 * 3600_000).toISOString().slice(0, 7) + "-01T00:00:00Z") - 9 * 3600_000;
const google = (env, path, init = {}) => accessToken(env).then(auth => (env.fetchGoogle || fetch)(
  `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(env.PACKAGE)}/${path}`,
  { signal: AbortSignal.timeout(20_000), ...init, headers: { authorization: `Bearer ${auth}` } }));

/** What Google says about the order (orders.get), or null when it will not say. */
async function orderState(env, order) {
  const r = await google(env, `orders/${encodeURIComponent(order)}`);
  return r.ok ? (await r.json()).state || null : null;
}
const GIVEN_BACK = ["REFUNDED", "PENDING_REFUND", "CANCELED"];
const stuck = row => row.state === "refunding" && String(row.reason || "").startsWith("stuck:");
const markRefunded = (env, token, reason) => env.DB.prepare(
  "UPDATE purchases SET state = 'refunded', reason = ?2 WHERE token = ?1 AND state IN ('refunding', 'paid')").bind(token, reason).run();

/** Refunds Google refuses for good: the operator gives these back by hand in Play Console (GET /usage -> refundStuck). */
export const stuckRefunds = async env =>
  (await env.DB.prepare("SELECT COUNT(*) AS n FROM purchases WHERE state = 'refunding' AND reason LIKE ?1").bind("stuck:%").first()).n;

/** Cron: a row left at 'refunding' (a line or a Worker lost half-way, or refused for good) is set to what Google says. */
export async function settleRefunds(env) {
  const rows = (await env.DB.prepare("SELECT * FROM purchases WHERE state = 'refunding' ORDER BY reason IS NOT NULL, ts LIMIT ?1").bind(20).all()).results;
  for (const row of rows) {
    try {
      const state = await orderState(env, row.order_id);
      if (GIVEN_BACK.includes(state)) await markRefunded(env, row.token, String(row.reason || "auto").replace("stuck:", ""));
      else if (state && !stuck(row)) await env.DB.prepare("UPDATE purchases SET state = 'paid' WHERE token = ?1 AND state = 'refunding' AND reason IS NULL").bind(row.token).run();
    } catch { console.log("settle refund failed"); }
  }
}

/** Refund one paid row. 503 busy = another refund of it is running: the app keeps its request and asks again (a 409 would
 *  read as "nothing to refund"). */
async function refundClaimed(env, b, row) {
  const claim = await env.DB.prepare("UPDATE purchases SET state = 'refunding' WHERE token = ?1 AND state = 'paid' AND confirmed = 0").bind(b.token).run();
  if (!claim.meta?.changes) return json({ error: "busy" }, 503);
  try {
    const r = await google(env, `orders/${encodeURIComponent(row.order_id)}:refund?revoke=false`, { method: "POST" });
    if (!r.ok) {
      const state = await orderState(env, row.order_id).catch(() => null);
      const forGood = r.status >= 400 && r.status < 500 && ![401, 408, 409, 429].includes(r.status);
      if (!GIVEN_BACK.includes(state)) {
        console.log(JSON.stringify({ route: "/purchase/refund", order: row.order_id, httpStatus: r.status, orderState: state, forGood }));
        if (!forGood) throw new Error("refund");
        // asked again it would fail again, and a waiting refund blocks the phone's next purchase: the operator gives the
        // money back by hand. 200 so the installed apps take the book back too (a 409 left the person both book and money).
        // 'paid' too: the cron may have put the row back while Google was deciding
        const parked = await env.DB.prepare("UPDATE purchases SET state = 'refunding', reason = ?2 WHERE token = ?1 AND state IN ('refunding', 'paid') AND confirmed = 0")
          .bind(b.token, `stuck:${b.reason}`).run();
        return parked.meta?.changes ? json({ ok: true, manual: true }) : json({ error: "confirmed" }, 409);
      }
    }
    await markRefunded(env, b.token, b.reason);
    return json({ ok: true });
  } catch {
    await env.DB.prepare("UPDATE purchases SET state = 'paid' WHERE token = ?1 AND state = 'refunding'").bind(b.token).run();
    return json({ error: "verify" }, 503);
  }
}

/** Is [token] a purchase this Worker verified and has not refunded? */
export const isPaid = async (env, token) => TOKEN.test(token || "") &&
  !!(await env.DB.prepare("SELECT 1 AS n FROM purchases WHERE token = ?1 AND state = 'paid'").bind(token).first());

export async function handlePurchase(req, env, path, hashDevice, ctx) {
  if (req.method !== "POST") return json({ error: "not found" }, 404);
  let b;
  try { b = await req.json(); } catch { return json({ error: "body" }, 400); }
  if (path === "/purchase/open") {   // after a reinstall: this phone's paid, unconfirmed purchases, so the app can use or refund them
    if (!DEVICE.test(b?.device)) return json({ error: "body" }, 400);
    const dev = await hashDevice(b.device);
    if (env.PURCHASE_LIMIT && !(await env.PURCHASE_LIMIT.limit({ key: dev })).success) return json({ error: "slow" }, 429);
    const rows = (await env.DB.prepare("SELECT book, token FROM purchases WHERE dev = ?1 AND state = 'paid' AND confirmed = 0 ORDER BY ts LIMIT 20").bind(dev).all()).results;
    return json({ open: rows.map(r => ({ book: r.book, token: r.token })) });
  }
  if (!DEVICE.test(b?.device) || !BOOK.test(b?.book) || !TOKEN.test(b?.token)) return json({ error: "body" }, 400);
  if (path === "/purchase/refund" && !["user", "auto", "lost"].includes(b.reason)) return json({ error: "body" }, 400);
  const dev = await hashDevice(b.device);
  // per phone, not per IP (a carrier NAT shares one IP among many phones)
  if (env.PURCHASE_LIMIT && !(await env.PURCHASE_LIMIT.limit({ key: dev })).success) return json({ error: "slow" }, 429);
  if (path === "/purchase" && b.product !== "book_1") return json({ error: "unpaid" }, 402);
  const row = await env.DB.prepare("SELECT * FROM purchases WHERE token = ?1").bind(b.token).first();
  if (path === "/purchase/confirm") {   // [결제 확정]: the book is kept, so it can no longer be refunded
    if (!row || row.book !== b.book || row.dev !== dev || row.state !== "paid") return json({ error: "used" }, 409);
    const c = await env.DB.prepare("UPDATE purchases SET confirmed = 1 WHERE token = ?1 AND state = 'paid'").bind(b.token).run();
    if (!c.meta?.changes) return json({ error: "used" }, 409);   // a refund claimed it first
    return json({ ok: true });
  }
  if (path === "/purchase/refund") {
    if (!row || row.book !== b.book || row.dev !== dev) return json({ error: "used" }, 409);
    if (row.state === "refunded") return json({ ok: true });
    if (stuck(row)) return json({ ok: true, manual: true });
    if (row.confirmed) return json({ error: "confirmed" }, 409);
    const month = new Date(Date.now() + 9 * 3600_000).toISOString().slice(0, 7);
    if (b.reason === "user") {
      // counted here, not trusted to the app: this refund is recorded (idempotent per book, the same row /refund writes), then the month counted
      await env.DB.prepare("INSERT OR IGNORE INTO refunds (month, dev, book, ts) VALUES (?1, ?2, ?3, ?4)").bind(month, dev, b.book, Date.now()).run();
      const n = (await env.DB.prepare("SELECT COUNT(*) AS n FROM refunds WHERE month = ?1 AND dev = ?2").bind(month, dev).first()).n;
      // the count is per book id, which the app picks: a second purchase under a book already refunded this way is refused
      const again = await env.DB.prepare("SELECT 1 AS n FROM purchases WHERE dev = ?1 AND book = ?2 AND token != ?3 AND state = 'refunded' AND reason = 'user'").bind(dev, b.book, b.token).first();
      if (n > Number(env.REFUND_MONTH ?? 3) || again) return json({ error: "limit" }, 429);
    } else if (b.reason === "lost") {
      // the book is gone from the phone (reinstalled, or an old version deleted it unrefunded): not one of the person's own
      // refunds, so a count of its own. Same table under "lost|<month>", by refund time and per order (not per
      // book id, which the app picks); the insert is the check (atomic)
      const key = `lost|${month}`;
      await env.DB.prepare(`INSERT OR IGNORE INTO refunds (month, dev, book, ts) SELECT ?1, ?2, ?3, ?4
        WHERE (SELECT COUNT(*) FROM refunds WHERE month = ?1 AND dev = ?2) < ?5`).bind(key, dev, row.order_id, Date.now(), Number(env.LOST_MONTH ?? 3)).run();
      if (!await env.DB.prepare("SELECT 1 AS n FROM refunds WHERE month = ?1 AND dev = ?2 AND book = ?3").bind(key, dev, row.order_id).first()) return json({ error: "limit" }, 429);
    } else {
      // ponytail: counted by purchase time (no refunded_at column), add one if the month edge ever matters
      const n = (await env.DB.prepare("SELECT COUNT(*) AS n FROM purchases WHERE dev = ?1 AND state = 'refunded' AND reason = 'auto' AND ts >= ?2")
        .bind(dev, kstMonthStart()).first()).n;
      if (n >= Number(env.AUTO_MONTH ?? AUTO_MONTH)) return json({ error: "limit" }, 429);
    }
    // claim the row before asking Google, so two refunds at once (or a confirm racing a refund) can't both go through.
    // waitUntil: a phone that drops the line must not leave the row at 'refunding' for good
    const work = refundClaimed(env, b, row);
    ctx?.waitUntil?.(work);
    return work;
  }
  if (row && row.dev !== dev) return json({ error: "used" }, 409);
  // this phone's own token, already spent on another book or refunded: the app consumes it so it never blocks a new buy
  // book + refundable: a 200 lost on its way back left the token on a book the app never made; the app refunds that one
  if (row && (row.book !== b.book && row.book !== "credit" || row.state !== "paid")) {
    return json({ error: "used", known: true, book: row.book, refundable: row.state === "paid" && !row.confirmed }, 409);
  }
  try {
    const r = await google(env, `purchases/products/book_1/tokens/${encodeURIComponent(b.token)}`);
    if (r.status === 404 || r.status === 400) return json({ error: "unpaid" }, 402);
    if (!r.ok) throw new Error("verify");
    const data = await r.json();
    if (data.purchaseState !== 0 || !data.orderId) return json({ error: "unpaid" }, 402);
    if (row?.book === "credit" && b.book !== "credit") {
      await env.DB.prepare("UPDATE purchases SET book = ?2 WHERE token = ?1 AND book = 'credit' AND dev = ?3 AND state = 'paid'").bind(b.token, b.book, dev).run();
    } else if (!row) {
      await env.DB.prepare("INSERT OR IGNORE INTO purchases (token, order_id, dev, book, state, ts) VALUES (?1, ?2, ?3, ?4, 'paid', ?5)")
        .bind(b.token, data.orderId, dev, b.book, Date.now()).run();
    }
    const saved = await env.DB.prepare("SELECT * FROM purchases WHERE token = ?1").bind(b.token).first();
    if (saved.dev !== dev || saved.book !== b.book || saved.state !== "paid") return json({ error: "used" }, 409);
    // an unacknowledged purchase is refunded by Google after 3 days; the app's consume acknowledges too, this covers a lost consume
    if (data.acknowledgementState === 0) {
      try { await google(env, `purchases/products/book_1/tokens/${encodeURIComponent(b.token)}:acknowledge`, { method: "POST" }); } catch {}
    }
    return json({ ok: true, order: saved.order_id });
  } catch { return json({ error: "verify" }, 503); }
}
