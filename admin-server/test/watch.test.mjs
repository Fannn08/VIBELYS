// Tes sinkronisasi nobar: hanya Host yang mengatur, URL divalidasi, posisi dimajukan oleh server.
// Jalankan: node --no-warnings admin-server/test/watch.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { sha256 } from "../src/util.js";
import { roomCreate, roomJoin, roomState, roomWatch, roomTransfer } from "../src/room.js";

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
const env = { DB, INGEST_KEY: "K" }; // tanpa LiveKit: suara tidak aktif, nobar tetap jalan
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

const created = ok(await call(roomCreate, "Alice", { name: "nobar" }));
const room = created.room.id;
ok(await call(roomJoin, "Bobby", { room }));
const W = (as, body) => call(roomWatch, as, { room, ...body });
const YT = "dQw4w9WgXcQ";

// belum ada nobar
assert.equal(ok(await call(roomState, "Bobby", { room })).watch, null);

// peserta tidak boleh mengatur apa pun; orang luar juga tidak
err(await W("Bobby", { action: "load", kind: "youtube", url: YT }), 403, "not_host");
err(await W("Carol", { action: "load", kind: "youtube", url: YT }), 403, "forbidden");

// Host memuat YouTube (ID polos, youtu.be, dan watch URL dinormalkan sama)
for (const u of [YT, `https://youtu.be/${YT}?t=5`, `https://www.youtube.com/watch?v=${YT}&list=x`, `https://music.youtube.com/watch?v=${YT}`, `https://youtube.com/shorts/${YT}`]) {
  const w = ok(await W("Alice", { action: "load", kind: "youtube", url: u, title: "Judul\nbaris" })).watch;
  assert.equal(w.url, `https://www.youtube.com/watch?v=${YT}`);
  assert.equal(w.kind, "youtube");
  assert.equal(w.title, "Judul baris");
  assert.equal(w.playing, true);
}

// Detail Nonton: nama channel ikut tersimpan, dibersihkan, dipotong 80 karakter, dan terbaca penonton
{
  const w = ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "Judul asli", channel: "  Nama\tChannel \n" })).watch;
  assert.equal(w.title, "Judul asli");
  assert.equal(w.channel, "Nama Channel");
  const seen = ok(await call(roomState, "Bobby", { room })).watch;
  assert.equal(seen.channel, "Nama Channel");
  assert.equal(seen.title, "Judul asli");
  const long = ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "x", channel: "c".repeat(300) })).watch;
  assert.equal(long.channel.length, 80);
  // tanpa channel (klien lama): kosong, bukan error
  assert.equal(ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "x" })).watch.channel, "");
  // play / pause / sync / seek tidak menghapus channel
  ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "T", channel: "Kanal" }));
  ok(await W("Alice", { action: "pause", pos_ms: 1000 }));
  ok(await W("Alice", { action: "sync", pos_ms: 2000 }));
  assert.equal(ok(await W("Alice", { action: "seek", pos_ms: 3000 })).watch.channel, "Kanal");
  // clear mengosongkan semuanya; load berikutnya tidak mewarisi channel lama
  ok(await W("Alice", { action: "clear" }));
  assert.equal(ok(await call(roomState, "Bobby", { room })).watch, null);
  assert.equal(ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "Baru" })).watch.channel, "");
}

// Foto profil channel: hanya host gambar Google / YouTube, https saja; tersimpan, terbaca penonton, dan ikut hilang saat clear
{
  const AV = "https://yt3.ggpht.com/ytc/AIdro_kAbC123=s68-c-k-c0x00ffffff-no-rj";
  const w = ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "T", channel: "Kanal", channel_avatar: AV })).watch;
  assert.equal(w.channel_avatar, AV);
  assert.equal(ok(await call(roomState, "Bobby", { room })).watch.channel_avatar, AV);
  // play / pause / sync / seek tidak menghapusnya
  ok(await W("Alice", { action: "pause", pos_ms: 1000 }));
  ok(await W("Alice", { action: "sync", pos_ms: 2000 }));
  assert.equal(ok(await W("Alice", { action: "seek", pos_ms: 3000 })).watch.channel_avatar, AV);
  // "//host" dan http:// dinaikkan ke https
  assert.equal(ok(await W("Alice", { action: "load", kind: "youtube", url: YT, channel_avatar: "//yt3.googleusercontent.com/a=s88" })).watch.channel_avatar, "https://yt3.googleusercontent.com/a=s88");
  assert.equal(ok(await W("Alice", { action: "load", kind: "youtube", url: YT, channel_avatar: "http://i.ytimg.com/vi/x/a.jpg" })).watch.channel_avatar, "https://i.ytimg.com/vi/x/a.jpg");
  // alamat tidak tepercaya dibuang (video tetap termuat, bukan error)
  for (const bad of [
    "https://evil.example.com/pixel.png", "https://ggpht.com.evil.com/a", "https://evilggpht.com/a", "https://yt3.ggpht.com@evil.com/a",
    "https://user:pw@yt3.ggpht.com/a", "https://yt3.ggpht.com:8443/a", "ftp://yt3.ggpht.com/a", "javascript:alert(1)", "https://yt3.ggpht.com/a b",
    "https://yt3.ggpht.com/" + "a".repeat(400), 42, null, {},
  ]) {
    const x = ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "T", channel: "Kanal", channel_avatar: bad })).watch;
    assert.equal(x.channel_avatar, "", `harus ditolak: ${String(bad).slice(0, 40)}`);
    assert.equal(x.channel, "Kanal");
  }
  // klien lama tanpa channel_avatar: kosong, bukan error
  assert.equal(ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "x" })).watch.channel_avatar, "");
  // clear mengosongkannya; load berikutnya tidak mewarisi avatar lama
  ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "T", channel: "K", channel_avatar: AV }));
  ok(await W("Alice", { action: "clear" }));
  assert.equal(ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "Baru" })).watch.channel_avatar, "");
  // tautan langsung tidak punya foto profil
  assert.equal(ok(await W("Alice", { action: "load", kind: "direct", url: "https://example.com/v.mp4", channel_avatar: AV })).watch.channel_avatar, "");
  ok(await W("Alice", { action: "load", kind: "youtube", url: YT, title: "T" }));
}

// sumber yang ditolak
for (const [kind, url] of [
  ["youtube", "https://evil.com/watch?v=" + YT], ["youtube", "http://www.youtube.com/watch?v=" + YT],
  ["youtube", "https://www.youtube.com/watch?v=pendek"], ["youtube", "https://user:pw@youtu.be/" + YT],
  ["direct", "http://example.com/a.mp4"], ["direct", "https://localhost/a.mp4"],
  ["direct", "https://127.0.0.1/a.mp4"], ["direct", "https://192.168.1.5/a.mp4"], ["direct", "https://10.0.0.1/a.m3u8"],
  ["direct", "https://169.254.169.254/a.mp4"], ["direct", "https://[::1]/a.mp4"], ["direct", "https://2130706433/a.mp4"],
  ["direct", "https://printer.local/a.mp4"], ["direct", "https://example.com:8443/a.mp4"], ["direct", "https://u:p@example.com/a.mp4"],
  ["direct", "file:///sdcard/a.mp4"], ["direct", "javascript:alert(1)"], ["lain", "https://example.com/a.mp4"], ["direct", ""],
]) err(await W("Alice", { action: "load", kind, url }), 400, "invalid_source");

// tautan video langsung format lain (mov/mkv/ts/webm/3gp/flv/audio) dan tautan stream tanpa ekstensi diterima
for (const url of [
  "https://cdn.example.com/a/film.mov", "https://cdn.example.com/a/FILM.MKV", "https://cdn.example.com/live/seg.ts",
  "https://cdn.example.com/a.webm", "https://cdn.example.com/a.3gp", "https://cdn.example.com/a.flv",
  "https://cdn.example.com/a.mp3", "https://cdn.example.com/stream?id=7", "https://cdn.example.com/stream/7",
  "https://cdn.example.com/get_video.php?id=7", "https://cdn.example.com/hls/index.m3u8",
  // halaman web apa saja (Universal Web Stream Sniffer di klien yang mencari stream aslinya)
  "https://anime.example.com/watch/episode-1", "https://film.example.com/movie/123.html", "https://film.example.com/page.htm",
  "https://player.example.org/embed?id=9", "https://example.com/index.shtml",
]) {
  const r = ok(await W("Alice", { action: "load", kind: "direct", url, playing: false })).watch;
  assert.equal(r.kind, "direct", url); assert.equal(r.url, new URL(url).toString(), url);
}
// bukan video: gambar, skrip, arsip, program, dan halaman YouTube yang dikirim sebagai "direct"
for (const url of [
  "https://example.com/a.PNG", "https://example.com/a.zip", "https://example.com/setup.exe",
  "https://example.com/doc.pdf", "https://example.com/app.apk", "https://www.youtube.com/watch?v=short", "https://youtu.be/xyz",
  "http://example.com/stream?id=7", "https://example.com:8443/stream?id=7",
]) err(await W("Alice", { action: "load", kind: "direct", url }), 400, "invalid_source");

// tautan langsung sah
const d = ok(await W("Alice", { action: "load", kind: "direct", url: "https://cdn.example.com/film/a.m3u8?token=1", playing: false, pos_ms: 5000 })).watch;
assert.equal(d.kind, "direct"); assert.equal(d.playing, false); assert.equal(d.pos_ms, 5000);
const seq0 = d.seq;

// pause diam, play maju seiring waktu, seek/play/pause menaikkan seq, sync tidak
const p = ok(await W("Alice", { action: "play", pos_ms: 10000 })).watch;
assert.equal(p.playing, true); assert.equal(p.seq, seq0 + 1);
await new Promise((r) => setTimeout(r, 120));
const seen = ok(await call(roomState, "Bobby", { room })).watch;
assert.ok(seen.pos_ms >= 10100 && seen.pos_ms < 11000, "posisi dimajukan server: " + seen.pos_ms);
assert.equal(seen.seq, p.seq);
const s = ok(await W("Alice", { action: "sync", pos_ms: 20000 })).watch;
assert.equal(s.seq, p.seq); assert.ok(s.pos_ms >= 20000);
const k = ok(await W("Alice", { action: "seek", pos_ms: 30000 })).watch;
assert.equal(k.seq, p.seq + 1); assert.equal(k.playing, true);
const z = ok(await W("Alice", { action: "pause", pos_ms: 31000 })).watch;
assert.equal(z.playing, false); assert.equal(z.pos_ms, 31000);
await new Promise((r) => setTimeout(r, 60));
assert.equal(ok(await call(roomState, "Bobby", { room })).watch.pos_ms, 31000, "saat jeda posisi tidak maju");

// input aneh
err(await W("Alice", { action: "seek", pos_ms: -1 }), 400, "invalid_position");
err(await W("Alice", { action: "seek", pos_ms: "x" }), 400, "invalid_position");
err(await W("Alice", { action: "seek", pos_ms: 1e12 }), 400, "invalid_position");
err(await W("Alice", { action: "ngawur" }), 400, "bad_action");

// state yang tidak berubah tetap membawa watch
const rev = ok(await call(roomState, "Bobby", { room })).room.rev;
const un = ok(await call(roomState, "Bobby", { room, rev }));
assert.equal(un.unchanged, true); assert.equal(un.watch.url, "https://cdn.example.com/film/a.m3u8?token=1");

// kontrol pindah bersama peran Host
ok(await call(roomTransfer, "Alice", { room, target: "bobby" }));
err(await W("Alice", { action: "play", pos_ms: 0 }), 403, "not_host");
ok(await W("Bobby", { action: "play", pos_ms: 1000 }));

// clear: penonton melihat watch null, aksi play setelahnya ditolak
const c = ok(await W("Bobby", { action: "clear" }));
assert.equal(c.watch, null);
assert.equal(ok(await call(roomState, "Alice", { room })).watch, null);
err(await W("Bobby", { action: "play", pos_ms: 0 }), 409, "no_source");
// memuat lagi setelah clear melanjutkan seq (tidak mundur)
assert.ok(ok(await W("Bobby", { action: "load", kind: "youtube", url: YT })).watch.seq > p.seq + 2);

console.log("watch.test.mjs: semua tes lulus");
