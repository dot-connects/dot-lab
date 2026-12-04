-- k = "m|<KST month>" (mills spent) or "d|<KST day>" (books made). Nothing about the request itself is stored.
CREATE TABLE IF NOT EXISTS counts (k TEXT PRIMARY KEY, n INTEGER NOT NULL);
-- /layout background jobs (migrations/0002_jobs.sql). body = plan JSON (done) or {"error":...} (failed); never images or
-- prompts. month = the counts key the reservation went to. Pruned after 24 h by the cron.
CREATE TABLE IF NOT EXISTS jobs (job TEXT PRIMARY KEY, resp TEXT, month TEXT, reserved INTEGER, status TEXT, body TEXT, created INTEGER);
CREATE TABLE IF NOT EXISTS made (dev TEXT NOT NULL, book TEXT NOT NULL, created INTEGER, PRIMARY KEY (dev, book));
-- 환불 (operator 12-02): a refunded book per phone per month (the abuse guard) and the feedback that came with it.
-- dev = the phone's hashed ANDROID_ID (as in `made`); feedback holds the book id, quick-chip keys and a note, no device.
CREATE TABLE IF NOT EXISTS refunds (month TEXT NOT NULL, dev TEXT NOT NULL, book TEXT NOT NULL, ts INTEGER, PRIMARY KEY (month, dev, book));
CREATE TABLE IF NOT EXISTS feedback (id INTEGER PRIMARY KEY AUTOINCREMENT, book TEXT, chips TEXT, text TEXT, ts INTEGER);
-- 선물 코드 (operator 12-04): a packed .tbook in R2 (key g/<id>) found by a 6-char code. status: up (uploading) -> ok -> gone
-- (object deleted 7 days after finish; the row stays 60 days so find can say "expired"). title/giver as the giver typed them.
CREATE TABLE IF NOT EXISTS gifts (id TEXT PRIMARY KEY, upload TEXT, code TEXT UNIQUE, size INTEGER, title TEXT, giver TEXT,
  status TEXT NOT NULL, created INTEGER, expires INTEGER);
CREATE TABLE IF NOT EXISTS purchases (token TEXT PRIMARY KEY, order_id TEXT NOT NULL, dev TEXT NOT NULL,
  book TEXT NOT NULL, state TEXT NOT NULL CHECK (state IN ('paid', 'refunding', 'refunded')), ts INTEGER NOT NULL,
  reason TEXT, confirmed INTEGER NOT NULL DEFAULT 0);
