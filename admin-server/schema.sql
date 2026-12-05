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

-- Akun VIBELYS (username publik) + hak khusus dari admin.
-- secret_hash = SHA-256 dari rahasia acak yang dibuat app saat pertama kali mendaftar (yang mendaftar duluan memiliki username).
CREATE TABLE IF NOT EXISTS accounts (
  username_lc TEXT PRIMARY KEY,
  username TEXT NOT NULL,
  secret_hash TEXT NOT NULL,
  created TEXT NOT NULL,
  last_seen TEXT NOT NULL,
  install_id TEXT,
  version TEXT,
  device TEXT,
  country TEXT,
  syncs INTEGER NOT NULL DEFAULT 0,
  banned INTEGER NOT NULL DEFAULT 0,
  ban_reason TEXT,
  banned_at TEXT,
  verified INTEGER NOT NULL DEFAULT 0,
  official INTEGER NOT NULL DEFAULT 0,
  staff INTEGER NOT NULL DEFAULT 0,
  listener_no INTEGER,
  rank INTEGER,
  effects TEXT NOT NULL DEFAULT '',
  badges TEXT NOT NULL DEFAULT '',
  note TEXT
);
CREATE INDEX IF NOT EXISTS idx_acc_seen ON accounts(last_seen);
CREATE INDEX IF NOT EXISTS idx_acc_created ON accounts(created);

-- Siaran notifikasi dari admin. target: user | all | staff | verified
CREATE TABLE IF NOT EXISTS notifications (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  ts TEXT NOT NULL,
  target TEXT NOT NULL,
  username_lc TEXT,
  title TEXT NOT NULL,
  body TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_notif_user ON notifications(username_lc);

-- Teman VIBELYS. Satu baris per permintaan: status 'pending' (menunggu) atau 'accepted' (sudah berteman).
CREATE TABLE IF NOT EXISTS friends (
  a_lc TEXT NOT NULL,        -- pengirim permintaan
  b_lc TEXT NOT NULL,        -- penerima
  status TEXT NOT NULL,
  ts TEXT NOT NULL,
  PRIMARY KEY (a_lc, b_lc)
);
CREATE INDEX IF NOT EXISTS idx_friends_b ON friends(b_lc);

-- Profil publik yang disinkron dari app (bio, sampul, favorit) untuk dilihat teman.
CREATE TABLE IF NOT EXISTS account_pub (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL);

-- Login panel admin berbasis username + hak akses (dibuat otomatis oleh Worker juga).
CREATE TABLE IF NOT EXISTS admin_roles (username_lc TEXT PRIMARY KEY, role TEXT NOT NULL, perms TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1, pin_hash TEXT, added_by TEXT, created TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS admin_sessions (token_hash TEXT PRIMARY KEY, username_lc TEXT NOT NULL, created INTEGER NOT NULL, expires INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS admin_fails (username_lc TEXT NOT NULL, ts INTEGER NOT NULL);
-- Foto profil kecil (JPEG base64) yang terlihat pengguna lain.
CREATE TABLE IF NOT EXISTS account_avatar (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL);

-- Chat antar teman (dibuat otomatis oleh Worker juga). room = "usernameA|usernameB" (urut abjad, huruf kecil).
CREATE TABLE IF NOT EXISTS chat_msgs (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT NOT NULL, sender_lc TEXT NOT NULL, body TEXT NOT NULL, ts INTEGER NOT NULL, delivered_at INTEGER NOT NULL DEFAULT 0, read_at INTEGER NOT NULL DEFAULT 0, kind TEXT NOT NULL DEFAULT 'text', media_id INTEGER NOT NULL DEFAULT 0, dur INTEGER NOT NULL DEFAULT 0, deleted_all INTEGER NOT NULL DEFAULT 0);
CREATE INDEX IF NOT EXISTS idx_chat_room ON chat_msgs(room, id);
CREATE TABLE IF NOT EXISTS chat_rooms (room TEXT PRIMARY KEY, a_lc TEXT NOT NULL, b_lc TEXT NOT NULL, streak INTEGER NOT NULL DEFAULT 0, best INTEGER NOT NULL DEFAULT 0, streak_day TEXT, a_day TEXT, b_day TEXT);
CREATE INDEX IF NOT EXISTS idx_chat_rooms_a ON chat_rooms(a_lc);
CREATE INDEX IF NOT EXISTS idx_chat_rooms_b ON chat_rooms(b_lc);
CREATE TABLE IF NOT EXISTS login_fails (username_lc TEXT NOT NULL, ts INTEGER NOT NULL);

-- Salinan lengkap profil milik akun, untuk dipulihkan di HP baru (dibuat otomatis oleh Worker juga).
CREATE TABLE IF NOT EXISTS account_own (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL);

-- Foto & pesan suara chat (base64) dan wallpaper ruang chat bersama (dibuat otomatis oleh Worker juga).
CREATE TABLE IF NOT EXISTS chat_media (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT NOT NULL, mime TEXT NOT NULL, data TEXT NOT NULL, ts INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS chat_wall (room TEXT PRIMARY KEY, kind TEXT NOT NULL DEFAULT '', preset TEXT NOT NULL DEFAULT '', data TEXT NOT NULL DEFAULT '', ver INTEGER NOT NULL DEFAULT 0, by_lc TEXT);
CREATE TABLE IF NOT EXISTS chat_hidden (room TEXT NOT NULL, msg_id INTEGER NOT NULL, user_lc TEXT NOT NULL, PRIMARY KEY (msg_id, user_lc));
CREATE INDEX IF NOT EXISTS idx_chat_hidden_user ON chat_hidden(user_lc, room);
