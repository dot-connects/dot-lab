CREATE TABLE IF NOT EXISTS purchases (token TEXT PRIMARY KEY, order_id TEXT NOT NULL, dev TEXT NOT NULL,
  book TEXT NOT NULL, state TEXT NOT NULL CHECK (state IN ('paid', 'refunding', 'refunded')), ts INTEGER NOT NULL,
  reason TEXT, confirmed INTEGER NOT NULL DEFAULT 0);
