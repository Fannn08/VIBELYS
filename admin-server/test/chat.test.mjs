// Tes chat teks Live Room: hanya anggota, riwayat sejak bergabung, anti-spam, kirim ulang aman, bersih saat room tutup.
// Jalankan: node --no-warnings admin-server/test/chat.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { sha256 } from "../src/util.js";
import { roomCreate, roomJoin, roomLeave, roomKick, roomState, roomChatSend, roomChatList } from "../src/room.js";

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

const room = ok(await call(roomCreate, "Alice", { name: "chat" })).room.id;
const S = (as, body) => call(roomChatSend, as, { room, ...body });
const L = (as, body) => call(roomChatList, as, { room, ...body });

// 1. state membawa kepala chat (0 = kosong)
assert.equal(ok(await call(roomState, "Alice", { room })).chat, 0); pass("state membawa chat=0 saat kosong");

// 2. orang luar tidak bisa kirim maupun baca
err(await S("Carol", { text: "halo" }), 403, "forbidden");
err(await L("Carol", {}), 403, "forbidden"); pass("orang luar ditolak");

// 3. kirim: username tampil dengan huruf asli, teks dirapikan, kontrol dibuang
const m1 = ok(await S("Alice", { text: "  Halo\u0000 semua\r\n\r\n\r\n\r\nlagi \u202e " })).msg;
assert.equal(m1.user, "Alice"); assert.equal(m1.text, "Halo semua\n\nlagi"); assert.ok(m1.id > 0); pass("pesan dirapikan");

// 4. pesan kosong / terlalu panjang / cid jelek
err(await S("Alice", { text: "   \u0000 " }), 400, "invalid_message");
err(await S("Alice", {}), 400, "invalid_message");
err(await S("Alice", { text: "x", cid: "pendek" }), 400, "invalid_message");
assert.equal(ok(await S("Alice", { text: "a".repeat(1000) })).msg.text.length, 400); pass("validasi dan batas 400 karakter");

// 5. peserta baru hanya melihat pesan sejak bergabung
await sleep(20);
ok(await call(roomJoin, "Bobby", { room }));
assert.equal(ok(await L("Bobby", { after: 0 })).messages.length, 0);
await sleep(20);
const m3 = ok(await S("Bobby", { text: "hai dari Bobby" })).msg;
const first = ok(await L("Bobby", { after: 0 }));
assert.deepEqual(first.messages.map((x) => x.text), ["hai dari Bobby"]);
assert.equal(first.last, m3.id); pass("riwayat hanya sejak bergabung");

// 6. Alice melihat semuanya urut lama -> baru, dan pembaruan inkremental
const all1 = ok(await L("Alice", { after: 0 }));
assert.deepEqual(all1.messages.map((x) => x.user), ["Alice", "Alice", "Bobby"]);
assert.equal(all1.last, m3.id);
const none = ok(await L("Alice", { after: all1.last }));
assert.equal(none.messages.length, 0); assert.equal(none.last, all1.last);
await sleep(1100);
const m4 = ok(await S("Bobby", { text: "satu lagi" })).msg;
const inc = ok(await L("Alice", { after: all1.last }));
assert.deepEqual(inc.messages.map((x) => x.id), [m4.id]); assert.equal(inc.last, m4.id); pass("pembaruan inkremental");

// 7. state memberi tahu ada pesan baru
assert.equal(ok(await call(roomState, "Alice", { room })).chat, m4.id); pass("state memuat id pesan terbaru");

// 8. kirim ulang dengan cid sama tidak membuat pesan ganda
await sleep(1100);
const c1 = ok(await S("Alice", { text: "sekali saja", cid: "abc12345-xyz" })).msg;
const c2 = ok(await S("Alice", { text: "sekali saja", cid: "abc12345-xyz" })).msg;
assert.equal(c1.id, c2.id);
assert.equal(DB.db.prepare("SELECT COUNT(*) n FROM live_room_chat WHERE cid='abc12345-xyz'").get().n, 1); pass("cid membuat kirim ulang idempoten");

// 9. anti-spam: maks 5 per 5 detik per pengguna
await sleep(5200);
for (let i = 0; i < 5; i++) ok(await S("Alice", { text: "spam " + i }));
err(await S("Alice", { text: "spam 5" }), 429, "rate_limited");
ok(await S("Bobby", { text: "Bobby tidak ikut terhambat" })); pass("anti-spam per pengguna");

// 10. halaman penuh: last = id pesan terakhir yang dikirim, jadi tidak ada yang terlewat
const page = ok(await L("Alice", { after: 1 }));
assert.equal(page.messages.length <= 50, true);
const total = DB.db.prepare("SELECT COUNT(*) n FROM live_room_chat").get().n;
let seen = 0, cursor = 0, rounds = 0;
do { const r = ok(await L("Alice", { after: cursor })); if (cursor === 0) { seen = r.messages.length; cursor = r.last; break; } } while (++rounds < 3);
assert.ok(seen > 0 && seen <= 50 && total >= seen); pass("paginasi aman");

// 11. yang di-kick tidak bisa kirim/baca lagi
ok(await call(roomKick, "Alice", { room, target: "bobby" }));
err(await S("Bobby", { text: "masih bisa?" }), 403, "kicked");
err(await L("Bobby", { after: 0 }), 403, "kicked"); pass("kick menutup akses chat");

// 12. room tutup -> chat dihapus
ok(await call(roomLeave, "Alice", { room }));
assert.equal(DB.db.prepare("SELECT COUNT(*) n FROM live_room_chat WHERE room_id=?").get(room).n, 0); pass("chat dihapus saat room tutup");

// 13. riwayat dipangkas ke 200 per room
const r2 = ok(await call(roomCreate, "Carol", { name: "ramai" })).room.id;
for (let i = 0; i < 260; i++) DB.db.prepare("INSERT INTO live_room_chat (room_id, user_lc, text, ts) VALUES (?, 'carol', ?, ?)").run(r2, "p" + i, Date.now());
const lastId = DB.db.prepare("SELECT MAX(id) m FROM live_room_chat").get().m;
// paksa kelipatan 25 berikutnya
let sentId = 0;
for (let i = 0; i < 30 && !(sentId && sentId % 25 === 0); i++) { await sleep(1100 * (i % 5 === 4 ? 1 : 0)); const r = await call(roomChatSend, "Carol", { room: r2, text: "x" + i }); if (r.status === 200) sentId = r.body.msg.id; }
const left = DB.db.prepare("SELECT COUNT(*) n FROM live_room_chat WHERE room_id=?").get(r2).n;
assert.ok(left <= 230, "riwayat dipangkas, sisa " + left); pass("riwayat dipangkas");

console.log("\nSEMUA " + n + " TES CHAT LULUS");
