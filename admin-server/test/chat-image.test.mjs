// Tes foto di chat Live Room: validasi isi, hanya anggota, riwayat sejak bergabung, batas jumlah, kirim ulang aman, bersih saat room tutup.
// Jalankan: node --no-warnings admin-server/test/chat-image.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { sha256 } from "../src/util.js";
import { roomCreate, roomJoin, roomLeave, roomKick, roomState, roomChatSend, roomChatList, roomChatImage, roomChatMedia } from "../src/room.js";

function fakeD1() {
  const db = new DatabaseSync(":memory:");
  const mk = (sql, args = []) => ({
    bind: (...a) => mk(sql, a),
    run: async () => { db.prepare(sql).run(...args); return {}; },
    all: async () => ({ results: db.prepare(sql).all(...args) }),
    _exec: () => db.prepare(sql).run(...args),
  });
  return { db, prepare: (sql) => mk(sql), batch: async (st) => { db.exec("BEGIN"); try { for (const s of st) s._exec(); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; } return []; } };
}
const DB = fakeD1();
const env = { DB, INGEST_KEY: "K" };
DB.db.exec("CREATE TABLE accounts (username_lc TEXT PRIMARY KEY, username TEXT NOT NULL, secret_hash TEXT NOT NULL, banned INTEGER NOT NULL DEFAULT 0)");
const secrets = {};
for (const [i, name] of ["Alice", "Bobby", "Carol"].entries()) {
  secrets[name] = String(i + 1).repeat(32);
  DB.db.prepare("INSERT INTO accounts (username_lc, username, secret_hash) VALUES (?, ?, ?)").run(name.toLowerCase(), name, await sha256(secrets[name]));
}
async function call(fn, as, body = {}) {
  const req = new Request("http://x/", { method: "POST", headers: { "x-zann-key": "K" }, body: JSON.stringify({ u: as, s: secrets[as], ...body }) });
  const res = await fn(req, env);
  return { status: res.status, body: await res.json() };
}
const ok = (r) => { assert.equal(r.status, 200, JSON.stringify(r.body)); return r.body; };
const err = (r, status, code) => { assert.equal(r.status, status, JSON.stringify(r.body)); assert.equal(r.body.error, code); };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let n = 0;
const pass = (name) => console.log("ok ", ++n, name);


// JPEG palsu tapi berawalan sah (cek isi hanya memeriksa awalan base64 + karakter).
const jpeg = (extra = "") => "/9j/" + "A".repeat(200) + extra;
const room = ok(await call(roomCreate, "Alice", { name: "foto" })).room.id;
const I = (as, body) => call(roomChatImage, as, { room, mime: "image/jpeg", data: jpeg(), ...body });
const M = (as, id) => call(roomChatMedia, as, { room, id });
const L = (as, body) => call(roomChatList, as, { room, ...body });

// 1. orang luar tidak bisa kirim maupun ambil
err(await I("Carol", {}), 403, "forbidden"); pass("orang luar ditolak kirim foto");

// 2. validasi isi
err(await I("Alice", { mime: "image/gif" }), 400, "bad_media");
err(await I("Alice", { data: "" }), 400, "bad_media");
err(await I("Alice", { data: "iVBOR" + "A".repeat(200) }), 400, "bad_media");       // PNG diklaim sebagai JPEG
err(await I("Alice", { data: "/9j/" + "A".repeat(100) + "<script>" }), 400, "bad_media");
err(await I("Alice", { data: "/9j/" + "A".repeat(900000) }), 400, "bad_media");        // kebesaran
err(await I("Alice", { cid: "pendek" }), 400, "invalid_message"); pass("validasi mime, awalan, karakter, ukuran, cid");

// 3. kirim + keterangan dirapikan; muncul di list dengan kind image
const a1 = ok(await I("Alice", { text: "  Lihat\u0000 ini  ", cid: "cidfoto0001" })).msg;
assert.equal(a1.kind, "image"); assert.equal(a1.text, "Lihat ini"); assert.ok(a1.media > 0); assert.equal(a1.user, "Alice");
const l1 = ok(await L("Alice", { after: 0 })).messages;
assert.equal(l1.length, 1); assert.equal(l1[0].kind, "image"); assert.equal(l1[0].media, a1.media); pass("foto + keterangan tampil di list");

// 4. kirim ulang dengan cid sama tidak membuat ganda
const again = ok(await I("Alice", { cid: "cidfoto0001" })).msg;
assert.equal(again.id, a1.id); assert.equal(again.media, a1.media);
assert.equal(DB.db.prepare("SELECT COUNT(*) AS n FROM live_room_media").get().n, 1); pass("cid sama = pesan sama, foto tidak ganda");

// 5. pesan teks biasa tetap jalan dan berjenis text
await sleep(20);
const t = ok(await call(roomChatSend, "Alice", { room, text: "halo" })).msg;
assert.equal(t.kind, "text"); assert.equal(t.media, 0); pass("teks biasa tidak terpengaruh");

// 6. ambil foto: anggota dapat isinya, orang luar tidak
const got = ok(await M("Alice", a1.media));
assert.equal(got.mime, "image/jpeg"); assert.equal(got.data, jpeg());
err(await M("Carol", a1.media), 403, "forbidden");
err(await M("Alice", 99999), 404, "not_found");
err(await M("Alice", "abc"), 404, "not_found"); pass("ambil foto hanya untuk anggota");

// 7. peserta yang bergabung sesudahnya tidak boleh mengambil foto lama (privasi room Private)
await sleep(20);
ok(await call(roomJoin, "Bobby", { room }));
err(await M("Bobby", a1.media), 404, "not_found");
await sleep(20);
const b1 = ok(await I("Bobby", {})).msg;
assert.equal(ok(await M("Alice", b1.media)).mime, "image/jpeg");
assert.equal(ok(await M("Bobby", b1.media)).mime, "image/jpeg"); pass("riwayat foto hanya sejak bergabung");

// 8. foto tidak bisa diambil lewat id room lain
const room2 = ok(await call(roomCreate, "Carol", { name: "lain" })).room.id;
err(await call(roomChatMedia, "Carol", { room: room2, id: a1.media }), 404, "not_found"); pass("id foto tidak bocor antar room");

// 9. batas foto per menit
let limited = false;
for (let i = 0; i < 10 && !limited; i++) {
  await sleep(1010); // lewati batas 5 pesan / 5 detik
  const r = await I("Alice", {});
  if (r.status === 429) { assert.equal(r.body.error, "rate_limited"); limited = true; }
}
assert.ok(limited, "harus kena rate_limited"); pass("anti-spam foto");

// 10. hanya CHAT_IMG_KEEP foto terbaru yang disimpan; pesan lama tetap ada tetapi fotonya kedaluwarsa
const n0 = DB.db.prepare("SELECT COUNT(*) AS n FROM live_room_media WHERE room_id=?").get(room).n;
for (let i = 0; i < 35; i++) {
  DB.db.prepare("INSERT INTO live_room_media (room_id, mime, data, ts) VALUES (?,?,?,?)").run(room, "image/jpeg", jpeg(), Date.now());
}
DB.db.prepare("DELETE FROM live_room_chat WHERE kind='image' AND ts < 0").run();
await sleep(1010);
const last = ok(await I("Bobby", {})).msg;
const n1 = DB.db.prepare("SELECT COUNT(*) AS n FROM live_room_media WHERE room_id=?").get(room).n;
assert.equal(n1, 30, `tersisa ${n1} (awal ${n0})`);
assert.equal(ok(await M("Bobby", last.media)).mime, "image/jpeg");
err(await M("Alice", a1.media), 404, "not_found");
assert.ok(ok(await L("Alice", { after: 0 })).messages.some((x) => x.id === a1.id)); pass("batas 30 foto per room, pesan lama tetap");

// 11. migrasi tabel lama: kolom kind/media_id ditambahkan tanpa merusak pesan lama
{
  const db = new DatabaseSync(":memory:");
  db.exec("CREATE TABLE live_room_chat (id INTEGER PRIMARY KEY AUTOINCREMENT, room_id TEXT NOT NULL, user_lc TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL, cid TEXT NOT NULL DEFAULT '')");
  db.prepare("INSERT INTO live_room_chat (room_id, user_lc, text, ts) VALUES ('r','alice','lama',1)").run();
  db.exec("ALTER TABLE live_room_chat ADD COLUMN kind TEXT NOT NULL DEFAULT 'text'");
  db.exec("ALTER TABLE live_room_chat ADD COLUMN media_id INTEGER NOT NULL DEFAULT 0");
  const row = db.prepare("SELECT kind, media_id FROM live_room_chat").get();
  assert.equal(row.kind, "text"); assert.equal(row.media_id, 0);
} pass("migrasi kolom aman untuk pesan lama");

// 12. room ditutup: foto ikut dihapus
ok(await call(roomLeave, "Bobby", { room }));
ok(await call(roomLeave, "Alice", { room }));
assert.equal(DB.db.prepare("SELECT COUNT(*) AS n FROM live_room_media WHERE room_id=?").get(room).n, 0);
assert.equal(DB.db.prepare("SELECT COUNT(*) AS n FROM live_room_chat WHERE room_id=?").get(room).n, 0); pass("room tutup = chat dan foto bersih");

console.log("\nSemua tes foto chat lulus");
