-- 환불 (operator 12-02): a refunded book per phone per month (the abuse guard) and the feedback that came with it.
-- dev = the phone's hashed ANDROID_ID (as in `made`); feedback holds the book id, quick-chip keys and a note, no device.
CREATE TABLE IF NOT EXISTS refunds (month TEXT NOT NULL, dev TEXT NOT NULL, book TEXT NOT NULL, ts INTEGER, PRIMARY KEY (month, dev, book));
CREATE TABLE IF NOT EXISTS feedback (id INTEGER PRIMARY KEY AUTOINCREMENT, book TEXT, chips TEXT, text TEXT, ts INTEGER);
