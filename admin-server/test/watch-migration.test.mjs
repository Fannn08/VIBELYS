// Migrasi tabel nobar lama (tanpa kolom channel dan channel_avatar) -> kolom ditambahkan otomatis, data lama tetap terbaca.
// Jalankan: node --no-warnings admin-server/test/watch-migration.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { sha256 } from "../src/util.js";
import { roomCreate, roomState, roomWatch } from "../src/room.js";

const db = new DatabaseSync(":memory:");
const mk = (sql, args = []) => ({
  bind: (...a) => mk(sql, a),
  run: async () => { db.prepare(sql).run(...args); return {}; },
  all: async () => ({ results: db.prepare(sql).all(...args) }),
  _exec: () => db.prepare(sql).run(...args),
});
const DB = { prepare: (sql) => mk(sql), batch: async (st) => { for (const s of st) s._exec(); return []; } };
const env = { DB, INGEST_KEY: "K" };
db.exec("CREATE TABLE accounts (username_lc TEXT PRIMARY KEY, username TEXT NOT NULL, secret_hash TEXT NOT NULL, banned INTEGER NOT NULL DEFAULT 0)");
const secret = "1".repeat(32);
db.prepare("INSERT INTO accounts (username_lc, username, secret_hash) VALUES (?, ?, ?)").run("alice", "Alice", await sha256(secret));
// bentuk tabel dari versi sebelum Detail Nonton
db.exec("CREATE TABLE live_room_watch (room_id TEXT PRIMARY KEY, kind TEXT NOT NULL DEFAULT '', url TEXT NOT NULL DEFAULT '', title TEXT NOT NULL DEFAULT '', playing INTEGER NOT NULL DEFAULT 0, pos_ms INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL DEFAULT 0, seq INTEGER NOT NULL DEFAULT 0)");

const call = async (fn, body) => {
  const res = await fn(new Request("http://x/", { method: "POST", headers: { "x-zann-key": "K" }, body: JSON.stringify({ u: "Alice", s: secret, ...body }) }), env);
  return { status: res.status, body: await res.json() };
};
const room = (await call(roomCreate, { name: "nobar" })).body.room.id;
const AV = "https://yt3.ggpht.com/a=s68-c-k";
const r = await call(roomWatch, { room, action: "load", kind: "youtube", url: "dQw4w9WgXcQ", title: "T", channel: "Kanal", channel_avatar: AV });
assert.equal(r.status, 200, JSON.stringify(r.body));
assert.equal(r.body.watch.channel, "Kanal");
assert.equal(r.body.watch.channel_avatar, AV);
const cols = db.prepare("PRAGMA table_info(live_room_watch)").all().map((c) => c.name);
assert.ok(cols.includes("channel") && cols.includes("channel_avatar"));
assert.equal((await call(roomState, { room })).body.watch.channel_avatar, AV);
console.log("watch-migration.test.mjs: semua tes lulus");
