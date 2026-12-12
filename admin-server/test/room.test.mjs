// Tes alur Live Room di server tanpa Cloudflare: D1 ditiru dengan node:sqlite (Node 22+).
// Jalankan: node admin-server/test/room.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { sha256 } from "../src/util.js";
import { roomCreate, roomJoin, roomList, roomLeave, roomState, roomKick, roomMute, roomTransfer, roomMic } from "../src/room.js";

function fakeD1() {
  const db = new DatabaseSync(":memory:");
  const mk = (sql, args = []) => ({
    bind: (...a) => mk(sql, a),
    run: async () => { db.prepare(sql).run(...args); return {}; },
    all: async () => ({ results: db.prepare(sql).all(...args) }),
    _exec: () => db.prepare(sql).run(...args),
  });
  return {
    db,
    prepare: (sql) => mk(sql),
    batch: async (stmts) => {
      db.exec("BEGIN");
      try { for (const s of stmts) s._exec(); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; }
      return [];
    },
  };
}

const DB = fakeD1();
const env = { DB, INGEST_KEY: "K" };
DB.db.exec("CREATE TABLE accounts (username_lc TEXT PRIMARY KEY, username TEXT NOT NULL, secret_hash TEXT NOT NULL, banned INTEGER NOT NULL DEFAULT 0)");

const secrets = {};
for (const name of ["Alice", "Bobby", "Carol", "Dave_", "Erin_"]) {
  secrets[name] = (name.toLowerCase().replace(/[^a-z]/g, "") + "0".repeat(40)).slice(0, 32).replace(/[^0-9a-f]/g, "a");
  DB.db.prepare("INSERT INTO accounts (username_lc, username, secret_hash) VALUES (?, ?, ?)").run(name.toLowerCase(), name, await sha256(secrets[name]));
}

async function call(fn, as, body = {}) {
  const req = new Request("http://x/", { method: "POST", headers: { "x-zann-key": "K" }, body: JSON.stringify({ u: as, s: secrets[as], ...body }) });
  const res = await fn(req, env);
  return { status: res.status, body: await res.json() };
}
const err = (r, status, code) => { assert.equal(r.status, status, JSON.stringify(r.body)); assert.equal(r.body.error, code); };
const ok = (r) => { assert.equal(r.status, 200, JSON.stringify(r.body)); return r.body; };
const find = (room, u) => room.members.find((m) => m.username === u);

let n = 0;
const test = async (name, fn) => { await fn(); console.log("ok  " + ++n + " " + name); };

let id;
await test("create: nama kosong -> username; password pendek ditolak", async () => {
  // Nama kosong bukan error lagi: nama room = username pembuat.
  const blank = ok(await call(roomCreate, "Alice", { name: "  \n ", visibility: "public" })).room;
  assert.equal(blank.name, "Alice");
  const missing = ok(await call(roomLeave, "Alice", { room: blank.id }));
  assert.equal(missing.ok, true);
  err(await call(roomCreate, "Alice", { name: "X", visibility: "private", password: "abc" }), 400, "invalid_password");
  err(await call(roomCreate, "Alice", { name: "X", visibility: "private" }), 400, "invalid_password");
});
await test("create public: pembuat jadi Host, nama dirapikan", async () => {
  const { room } = ok(await call(roomCreate, "Alice", { name: "  Santai   malam \n minggu  ", visibility: "public" }));
  id = room.id;
  assert.equal(room.name, "Santai malam minggu");
  assert.equal(room.host, "Alice");
  assert.equal(room.visibility, "public");
  assert.equal(find(room, "Alice").role, "host");
});
await test("satu pengguna hanya satu room aktif", async () => {
  err(await call(roomCreate, "Alice", { name: "Lagi", visibility: "public" }), 409, "room_limit");
});
await test("join public tanpa password", async () => {
  ok(await call(roomJoin, "Bobby", { room: id }));
  const { room } = ok(await call(roomJoin, "Carol", { room: id }));
  assert.equal(room.members.length, 3);
  assert.equal(find(room, "Bobby").role, "member");
});
await test("peserta biasa TIDAK bisa kick / mute / transfer", async () => {
  err(await call(roomKick, "Bobby", { room: id, target: "carol" }), 403, "not_host");
  err(await call(roomMute, "Bobby", { room: id, target: "carol", muted: true }), 403, "not_host");
  err(await call(roomTransfer, "Bobby", { room: id, target: "carol" }), 403, "not_host");
});
await test("host mute: peserta tidak bisa membuka mic sendiri", async () => {
  let r = ok(await call(roomMute, "Alice", { room: id, target: "bobby", muted: true })).room;
  assert.equal(find(r, "Bobby").muted_by_host, true);
  assert.equal(find(r, "Bobby").mic_muted, true);
  err(await call(roomMic, "Bobby", { room: id, muted: false }), 403, "forbidden");
});
await test("lepas mute: kunci terbuka tapi mic tetap mati sampai peserta menyalakan sendiri", async () => {
  let r = ok(await call(roomMute, "Alice", { room: id, target: "bobby", muted: false })).room;
  assert.equal(find(r, "Bobby").muted_by_host, false);
  assert.equal(find(r, "Bobby").mic_muted, true);
  r = ok(await call(roomMic, "Bobby", { room: id, muted: false })).room;
  assert.equal(find(r, "Bobby").mic_muted, false);
});
await test("host tidak bisa menarget dirinya sendiri", async () => {
  err(await call(roomKick, "Alice", { room: id, target: "alice" }), 403, "forbidden");
  err(await call(roomMute, "Alice", { room: id, target: "alice", muted: true }), 403, "forbidden");
  err(await call(roomTransfer, "Alice", { room: id, target: "alice" }), 403, "forbidden");
});
await test("kick: target keluar, state = kicked, tidak bisa join lagi", async () => {
  const r = ok(await call(roomKick, "Alice", { room: id, target: "carol" })).room;
  assert.equal(r.members.length, 2);
  err(await call(roomState, "Carol", { room: id, rev: 0 }), 403, "kicked");
  err(await call(roomJoin, "Carol", { room: id }), 403, "kicked");
});
await test("state: unchanged bila rev sama, penuh bila rev lama", async () => {
  const full = ok(await call(roomState, "Bobby", { room: id, rev: 0 }));
  assert.ok(full.room);
  const same = ok(await call(roomState, "Bobby", { room: id, rev: full.room.rev }));
  assert.equal(same.unchanged, true);
});
await test("transfer: Host berpindah, Host lama kehilangan hak", async () => {
  const r = ok(await call(roomTransfer, "Alice", { room: id, target: "bobby" })).room;
  assert.equal(r.host, "Bobby");
  assert.equal(find(r, "Alice").role, "member");
  err(await call(roomKick, "Alice", { room: id, target: "bobby" }), 403, "not_host");
  ok(await call(roomMute, "Bobby", { room: id, target: "alice", muted: true }));
});
await test("host keluar: anggota tertua otomatis jadi Host; kosong = room tertutup", async () => {
  ok(await call(roomLeave, "Bobby", { room: id }));
  let r = ok(await call(roomState, "Alice", { room: id, rev: 0 })).room;
  assert.equal(r.host, "Alice");
  assert.equal(find(r, "Alice").muted_by_host, false);
  ok(await call(roomLeave, "Alice", { room: id }));
  err(await call(roomState, "Alice", { room: id, rev: 0 }), 404, "not_found");
});
let pid;
await test("private: password salah ditolak, benar diterima, hash tidak bocor", async () => {
  const c = ok(await call(roomCreate, "Dave_", { name: "Rahasia", visibility: "private", password: "kunci-123" }));
  pid = c.room.id;
  assert.equal(c.room.visibility, "private");
  assert.ok(!JSON.stringify(c).includes("pw_"), "hash/salt tidak boleh ada di balasan");
  const row = DB.db.prepare("SELECT pw_hash, pw_salt FROM live_rooms WHERE id=?").get(pid);
  assert.ok(row.pw_hash.length === 64 && row.pw_salt.length === 32);
  assert.ok(!row.pw_hash.includes("kunci-123"));
  err(await call(roomJoin, "Erin_", { room: pid, password: "salah" }), 403, "wrong_password");
  err(await call(roomJoin, "Erin_", { room: pid }), 403, "wrong_password");
  const j = ok(await call(roomJoin, "Erin_", { room: pid, password: "kunci-123" }));
  assert.equal(j.room.members.length, 2);
});
await test("private: terlalu banyak salah password = rate_limited", async () => {
  DB.db.prepare("DELETE FROM live_room_members WHERE user_lc='erin_'").run();
  for (let i = 0; i < 10; i++) await call(roomJoin, "Erin_", { room: pid, password: "salah" + i });
  err(await call(roomJoin, "Erin_", { room: pid, password: "kunci-123" }), 429, "rate_limited");
});
await test("anggota yang berhenti polling dibuang otomatis (stale)", async () => {
  DB.db.prepare("DELETE FROM live_room_fails").run();
  ok(await call(roomJoin, "Erin_", { room: pid, password: "kunci-123" }));
  DB.db.prepare("UPDATE live_room_members SET seen = seen - 120000 WHERE user_lc='erin_'").run();
  const r = ok(await call(roomState, "Dave_", { room: pid, rev: 0 })).room;
  assert.equal(r.members.length, 1);
  assert.equal(r.host, "Dave_");
});
await test("bukan anggota: tidak bisa melihat state / mic", async () => {
  err(await call(roomState, "Erin_", { room: pid, rev: 0 }), 403, "forbidden");
  err(await call(roomMic, "Erin_", { room: pid, muted: false }), 403, "forbidden");
});

let aid;
await test("list: room aktif tampil lengkap (public + private), tanpa data rahasia", async () => {
  aid = ok(await call(roomCreate, "Alice", { name: "Room A", visibility: "public" })).room.id;
  const res = ok(await call(roomList, "Bobby"));
  assert.equal(res.rooms.length, 2);
  const a = res.rooms.find((r) => r.id === aid);
  assert.deepEqual(a, { id: aid, name: "Room A", visibility: "public", host: "Alice", count: 1, max: 20, joined: false });
  const p = res.rooms.find((r) => r.id === pid);
  assert.equal(p.visibility, "private");
  assert.ok(!JSON.stringify(res).includes("pw_") && !JSON.stringify(res).includes("kunci-123"));
});
await test("list: urut paling ramai dulu, dan flag joined benar", async () => {
  ok(await call(roomJoin, "Bobby", { room: aid }));
  ok(await call(roomJoin, "Carol", { room: aid }));
  const res = ok(await call(roomList, "Alice"));
  assert.equal(res.rooms[0].id, aid);
  assert.equal(res.rooms[0].count, 3);
  assert.equal(res.rooms[0].joined, true);
  assert.equal(res.rooms[1].joined, false);
});
await test("list: room tempat pengguna di-kick disembunyikan untuknya saja", async () => {
  ok(await call(roomKick, "Alice", { room: aid, target: "carol" }));
  assert.ok(!ok(await call(roomList, "Carol")).rooms.some((r) => r.id === aid));
  assert.ok(ok(await call(roomList, "Erin_")).rooms.some((r) => r.id === aid));
});
await test("list: room terbengkalai (semua anggota stale) dan room tertutup tidak tampil", async () => {
  DB.db.prepare("UPDATE live_room_members SET seen = seen - 120000 WHERE room_id=?").run(pid);
  let res = ok(await call(roomList, "Erin_"));
  assert.ok(!res.rooms.some((r) => r.id === pid));
  ok(await call(roomLeave, "Alice", { room: aid }));
  ok(await call(roomLeave, "Bobby", { room: aid }));
  res = ok(await call(roomList, "Erin_"));
  assert.equal(res.rooms.length, 0);
});
await test("list: butuh akun sah", async () => {
  const req = new Request("http://x/", { method: "POST", headers: { "x-zann-key": "SALAH" }, body: "{}" });
  assert.equal((await roomList(req, env)).status, 401);
});

console.log("\nSEMUA " + n + " TES LULUS");
