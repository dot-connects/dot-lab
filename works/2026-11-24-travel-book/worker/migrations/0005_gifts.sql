-- 선물 코드 (operator 12-04): a packed .tbook in R2 (key g/<id>) found by a 6-char code. status: up (uploading) -> ok -> gone
-- (object deleted 7 days after finish; the row stays 60 days so find can say "expired"). title/giver as the giver typed them.
CREATE TABLE IF NOT EXISTS gifts (id TEXT PRIMARY KEY, upload TEXT, code TEXT UNIQUE, size INTEGER, title TEXT, giver TEXT,
  status TEXT NOT NULL, created INTEGER, expires INTEGER);
