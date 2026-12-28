// The purchase ledger: one Play purchase token draws one sheet, ever. Every step is one atomic SQL statement, so two
// requests with the same token can never both draw (D1 runs each statement on its own).
//   absent  -> claim inserts "drawing"            -> {go:"new"}  (the caller asks Google on new AND draw; refused -> forget/fail)
//   drawing -> claim within 90 s of the last beat -> {go:"busy"}; older (its Worker died) -> taken over -> {go:"draw", dead:true}
//   failed  -> claim                              -> {go:"draw"}
//   done    -> claim                              -> {go:"cached", key, layout, consumed, device}
//   done, a stored part gone (R2 30 days) -> redo -> failed -> the next claim draws (review 11-29 H3)
//   refused (OpenAI will not draw this picture)    -> claim -> {go:"refused"}, for good: Play refunds the unacknowledged purchase
// A free sheet is one row too (token "free:<hash of the request>"), so a lost answer is fetched again, not drawn and
// counted again (r61 A3); and, like a paid one, keeps `at` fresh while it is drawn (beat).
// The column "consumed" means acknowledged since 11-29 (the Worker no longer consumes; no migration needed).
const STALE = 90_000;   // a live draw beats every 20 s (index.js drawing)

export class Ledger {
  constructor(db) { this.db = db; }
  #q(sql, ...a) { return this.db.prepare(sql).bind(...a); }

  async claim(token, product, device, now) {
    const ins = await this.#q("INSERT INTO purchases (token, product, device, state, at) VALUES (?1, ?2, ?3, 'drawing', ?4) ON CONFLICT(token) DO NOTHING RETURNING token",
      token, product, device, now).first();
    if (ins) return { go: "new" };
    const row = await this.#q("SELECT product, state, sheet_key, layout, consumed, device FROM purchases WHERE token = ?1", token).first();
    if (!row) return { go: "busy" };   // forgotten between the two statements: let the app retry
    if (row.product !== product) return { go: "mismatch" };
    if (row.state === "done") return { go: "cached", key: row.sheet_key, layout: row.layout, consumed: row.consumed, device: row.device };
    if (row.state === "refused") return { go: "refused" };
    const took = row.state === "failed"
      ? await this.#q("UPDATE purchases SET state = 'drawing', at = ?2 WHERE token = ?1 AND state = 'failed' RETURNING token", token, now).first()
      : await this.#q("UPDATE purchases SET at = ?2 WHERE token = ?1 AND state = 'drawing' AND at <= ?3 RETURNING token", token, now, now - STALE).first();
    // drawn: it was finished once before (redo), so whatever it cost has been handed over already
    return !took ? { go: "busy" } : { go: "draw", ...(row.state === "failed" ? {} : { dead: true }), ...(row.sheet_key ? { drawn: true } : {}) };
  }

  async forget(token) { await this.#q("DELETE FROM purchases WHERE token = ?1 AND state = 'drawing'", token).run(); }
  async finish(token, key, layout) { await this.#q("UPDATE purchases SET state = 'done', sheet_key = ?2, layout = ?3 WHERE token = ?1", token, key, layout).run(); }
  async fail(token) { await this.#q("UPDATE purchases SET state = 'failed' WHERE token = ?1 AND state = 'drawing'", token).run(); }
  async refuse(token) { await this.#q("UPDATE purchases SET state = 'refused' WHERE token = ?1 AND state = 'drawing'", token).run(); }
  async beat(token, now) { await this.#q("UPDATE purchases SET at = ?2 WHERE token = ?1 AND state = 'drawing'", token, now).run(); }
  async drop(token) { await this.#q("DELETE FROM purchases WHERE token = ?1", token).run(); }
  async redo(token) { await this.#q("UPDATE purchases SET state = 'failed' WHERE token = ?1 AND state = 'done'", token).run(); }
  async markConsumed(token) { await this.#q("UPDATE purchases SET consumed = 1 WHERE token = ?1", token).run(); }

  async freeLeft(device, total) {
    if (!(total > 0)) return 0;
    const r = await this.#q("SELECT n FROM free WHERE device = ?1", device).first();
    return Math.max(0, total - (r ? r.n : 0));
  }
  /** Reserve one free sheet before drawing (atomic, review H1); giveFree hands it back when the draw fails. */
  async takeFree(device, total) {
    if (!(total > 0)) return false;
    return !!(await this.#q("INSERT INTO free (device, n) VALUES (?1, 1) ON CONFLICT(device) DO UPDATE SET n = n + 1 WHERE n < ?2 RETURNING n", device, total).first());
  }
  async giveFree(device) { await this.#q("UPDATE free SET n = n - 1 WHERE device = ?1 AND n > 0", device).run(); }

  async report({ device, entry, kind, style, reason }, now) {
    await this.#q("INSERT INTO reports (at, device, entry, kind, style, reason) VALUES (?1, ?2, ?3, ?4, ?5, ?6)", now, device, entry, kind, style, reason).run();
  }
}
