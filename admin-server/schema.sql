CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  first_seen TEXT NOT NULL,
  last_seen TEXT NOT NULL,
  version TEXT,
  version_code INTEGER,
  sdk INTEGER,
  device TEXT,
  lang TEXT,
  country TEXT,
  launches INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_users_first ON users(first_seen);
CREATE INDEX IF NOT EXISTS idx_users_last ON users(last_seen);

CREATE TABLE IF NOT EXISTS daily (
  day TEXT NOT NULL,
  id TEXT NOT NULL,
  PRIMARY KEY (day, id)
);

CREATE TABLE IF NOT EXISTS events (
  day TEXT NOT NULL,
  name TEXT NOT NULL,
  count INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (day, name)
);

CREATE TABLE IF NOT EXISTS crashes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  ts TEXT NOT NULL,
  install_id TEXT,
  version TEXT,
  device TEXT,
  sdk INTEGER,
  message TEXT,
  trace TEXT
);
CREATE INDEX IF NOT EXISTS idx_crashes_ts ON crashes(ts);

CREATE TABLE IF NOT EXISTS daily_flags (
  day TEXT NOT NULL,
  name TEXT NOT NULL,
  id TEXT NOT NULL,
  PRIMARY KEY (day, name, id)
);
