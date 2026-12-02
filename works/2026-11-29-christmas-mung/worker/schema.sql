-- 떡마을 크리스마스 Worker (D1). No photos, names or e-mails; IPs only as an HMAC of the network (ipk).
-- id = the device's secret id (32 hex); code = its public invite code.
CREATE TABLE IF NOT EXISTS devices (
  id TEXT PRIMARY KEY, code TEXT UNIQUE NOT NULL, ipk TEXT NOT NULL, first_at INTEGER NOT NULL,
  last INTEGER NOT NULL DEFAULT 0, last_delta INTEGER NOT NULL DEFAULT 0, credited INTEGER NOT NULL DEFAULT 0,
  granted_mung INTEGER NOT NULL DEFAULT 0, from_code TEXT, invite_paid INTEGER NOT NULL DEFAULT 0,
  gift_day TEXT, gift_at INTEGER NOT NULL DEFAULT 0, hidden_n INTEGER NOT NULL DEFAULT 0, banned INTEGER NOT NULL DEFAULT 0, country TEXT);
-- live D1 predates country: ALTER TABLE devices ADD COLUMN country TEXT (2026-12-02)
CREATE INDEX IF NOT EXISTS devices_last ON devices(last);

-- kind: orn (a random ornament) | shape (draw-your-own-shape); src: mung | santa | invite
CREATE TABLE IF NOT EXISTS items (
  id INTEGER PRIMARY KEY AUTOINCREMENT, device TEXT NOT NULL, kind TEXT NOT NULL, shape TEXT NOT NULL,
  tier INTEGER NOT NULL, src TEXT NOT NULL, used INTEGER NOT NULL DEFAULT 0, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS items_device ON items(device, used);

-- pattern: 4096 digits 0-6 (64 x 64, 0 = empty); outline: JSON [[x, y], ...] 0-63 for drawn shapes
CREATE TABLE IF NOT EXISTS ornaments (
  id INTEGER PRIMARY KEY AUTOINCREMENT, item INTEGER UNIQUE NOT NULL, device TEXT NOT NULL, country TEXT,
  shape TEXT NOT NULL, tier INTEGER NOT NULL, u REAL NOT NULL, v REAL NOT NULL, pattern TEXT, outline TEXT,
  phrase INTEGER NOT NULL, reports INTEGER NOT NULL DEFAULT 0, hidden INTEGER NOT NULL DEFAULT 0, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS ornaments_hidden_at ON ornaments(hidden, at);
CREATE INDEX IF NOT EXISTS ornaments_device ON ornaments(device);

CREATE TABLE IF NOT EXISTS reports (ornament INTEGER NOT NULL, ipk TEXT NOT NULL, PRIMARY KEY (ornament, ipk));

CREATE TABLE IF NOT EXISTS creatures (
  id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, main TEXT NOT NULL, second TEXT NOT NULL,
  top TEXT NOT NULL, bottom TEXT NOT NULL, bald INTEGER NOT NULL, at INTEGER NOT NULL, third TEXT);
-- live D1 predates third: ALTER TABLE creatures ADD COLUMN third TEXT (2026-12-02)

-- 30-slot ring of recent walks
CREATE TABLE IF NOT EXISTS ghosts (slot INTEGER PRIMARY KEY, path TEXT NOT NULL, at INTEGER NOT NULL);

-- day counters (k = "<UTC day>|<what>|<who>") and running totals (k = "mung" seconds, "ghost" slot cursor)
CREATE TABLE IF NOT EXISTS counts (k TEXT PRIMARY KEY, n INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS totals (k TEXT PRIMARY KEY, n INTEGER NOT NULL);

-- chat (operator 2026-11-29): <= 20 characters, filtered, kept one day; who = an HMAC tag, never the id or invite code
CREATE TABLE IF NOT EXISTS chat (
  id INTEGER PRIMARY KEY AUTOINCREMENT, device TEXT NOT NULL, who TEXT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL,
  reports INTEGER NOT NULL DEFAULT 0, hidden INTEGER NOT NULL DEFAULT 0);
CREATE INDEX IF NOT EXISTS chat_at ON chat(at);
CREATE INDEX IF NOT EXISTS chat_device ON chat(device, id);
CREATE TABLE IF NOT EXISTS chat_reports (msg INTEGER NOT NULL, ipk TEXT NOT NULL, PRIMARY KEY (msg, ipk));

-- the tree's record, one row per UTC day (operator 2026-12-02, growth C)
CREATE TABLE IF NOT EXISTS days (d TEXT PRIMARY KEY, total INTEGER NOT NULL);
-- notes to the maker from the ... menu, read by the daily Telegram digest (operator 2026-12-02); no contact details
CREATE TABLE IF NOT EXISTS feedback (
  id INTEGER PRIMARY KEY AUTOINCREMENT, device TEXT NOT NULL, kind INTEGER NOT NULL, text TEXT NOT NULL,
  lang TEXT, country TEXT, local TEXT, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS feedback_at ON feedback(at);
