// Live Room: ruang suara bersama dengan Host. Public (tanpa password) atau Private (password).
// Host bisa mengeluarkan peserta (kick), membisukan mic secara paksa, dan memindahkan kontrol (peran Host).
// Penegakan hak akses ada DI SINI (server), bukan di app: setiap aksi Host memeriksa bahwa pemanggil memang Host.
// Peserta yang berhenti polling lebih dari STALE_MS dianggap pergi dan dikeluarkan otomatis.

import { json, readBody, authIngest, all, sha256, safeEqual } from "./util.js";
import { avatarVersions } from "./accounts.js";
import { voiceConfigured, voiceToken, voiceRemove, voiceSetCanPublish, voiceParticipants } from "./livekit.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const ROOM_ID_RE = /^[0-9a-f]{12}$/;

const NAME_MAX = 40;
const PASSWORD_MIN = 4;
const PASSWORD_MAX = 32;
const MAX_MEMBERS = 20;
const LIST_LIMIT = 50;
const CREATE_PER_HOUR = 5;
const JOIN_FAILS_MAX = 10;
const JOIN_FAILS_WINDOW_MS = 10 * 60 * 1000;
const STALE_MS = 60 * 1000;       // tidak polling selama ini = dianggap pergi
const TOUCH_EVERY_MS = 15 * 1000; // batasi tulis "terakhir terlihat" supaya hemat kuota tulis D1
const PBKDF2_ITER = 100000;       // batas maksimum PBKDF2 di Cloudflare Workers
const VOICE_SYNC_MS = 20 * 1000;  // seberapa sering keadaan LiveKit dicocokkan ulang dengan database
const CHAT_MAX = 400;             // panjang pesan chat (karakter); badan permintaan dibatasi 4000 byte oleh me()
const CHAT_BURST = 5;             // maks pesan per pengguna per room dalam CHAT_BURST_MS
const CHAT_BURST_MS = 5 * 1000;
const CHAT_PAGE = 50;             // pesan per panggilan list
const CHAT_KEEP = 200;            // riwayat yang disimpan per room
const CHAT_IMG_MAX_B64 = 900000;  // panjang base64 foto chat maksimum (kira-kira 675 KB); D1 membatasi satu baris sekitar 2 MB
const CHAT_IMG_BODY = 1100000;    // batas badan permintaan kirim foto (karakter)
const CHAT_IMG_KEEP = 30;         // foto yang disimpan per room; yang lebih lama dihapus (pesannya tetap, fotonya kedaluwarsa)
const CHAT_IMG_PER_MIN = 6;       // maks foto per pengguna per room per menit
const CHAT_IMG_MIME = { "image/jpeg": "/9j/", "image/png": "iVBOR", "image/webp": "UklGR" }; // awalan base64 tiap format (cek isi)
const CID_RE = /^[A-Za-z0-9_-]{8,36}$/;

let ready = false;
async function ensureTables(env) {
  if (ready) return;
  const run = (sql) => env.DB.prepare(sql).run();
  await run(
    "CREATE TABLE IF NOT EXISTS live_rooms (id TEXT PRIMARY KEY, name TEXT NOT NULL, visibility TEXT NOT NULL, pw_salt TEXT NOT NULL DEFAULT '', pw_hash TEXT NOT NULL DEFAULT '', host_lc TEXT NOT NULL, creator_lc TEXT NOT NULL, rev INTEGER NOT NULL DEFAULT 1, created INTEGER NOT NULL, closed INTEGER NOT NULL DEFAULT 0)"
  );
  await run(
    "CREATE TABLE IF NOT EXISTS live_room_members (room_id TEXT NOT NULL, user_lc TEXT NOT NULL, role TEXT NOT NULL DEFAULT 'member', mic_muted INTEGER NOT NULL DEFAULT 1, muted_by_host INTEGER NOT NULL DEFAULT 0, joined INTEGER NOT NULL, seen INTEGER NOT NULL, PRIMARY KEY (room_id, user_lc))"
  );
  await run("CREATE INDEX IF NOT EXISTS idx_lrm_user ON live_room_members(user_lc, seen)");
  await run(
    "CREATE TABLE IF NOT EXISTS live_room_kicked (room_id TEXT NOT NULL, user_lc TEXT NOT NULL, ts INTEGER NOT NULL, PRIMARY KEY (room_id, user_lc))"
  );
  await run(
    "CREATE TABLE IF NOT EXISTS live_room_fails (room_id TEXT NOT NULL, user_lc TEXT NOT NULL, ts INTEGER NOT NULL)"
  );
  await run("CREATE INDEX IF NOT EXISTS idx_lrf ON live_room_fails(room_id, user_lc, ts)");
  await run("CREATE TABLE IF NOT EXISTS live_room_voice (room_id TEXT PRIMARY KEY, synced INTEGER NOT NULL)");
  await run(
    "CREATE TABLE IF NOT EXISTS live_room_watch (room_id TEXT PRIMARY KEY, kind TEXT NOT NULL DEFAULT '', url TEXT NOT NULL DEFAULT '', title TEXT NOT NULL DEFAULT '', playing INTEGER NOT NULL DEFAULT 0, pos_ms INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL DEFAULT 0, seq INTEGER NOT NULL DEFAULT 0)"
  );
  // Migrasi: nama channel + alamat foto profil channel pemilik video (Detail Nonton). Aman dijalankan berulang.
  {
    const cols = new Set((await all(env, "PRAGMA table_info(live_room_watch)")).map((c) => c.name));
    if (!cols.has("channel")) {
      try { await run("ALTER TABLE live_room_watch ADD COLUMN channel TEXT NOT NULL DEFAULT ''"); } catch {}
    }
    if (!cols.has("channel_avatar")) {
      try { await run("ALTER TABLE live_room_watch ADD COLUMN channel_avatar TEXT NOT NULL DEFAULT ''"); } catch {}
    }
  }
  await run(
    "CREATE TABLE IF NOT EXISTS live_room_chat (id INTEGER PRIMARY KEY AUTOINCREMENT, room_id TEXT NOT NULL, user_lc TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL, cid TEXT NOT NULL DEFAULT '')"
  );
  // Migrasi: foto di chat (kind = text | image, media_id = baris live_room_media). Aman dijalankan berulang.
  {
    const cols = new Set((await all(env, "PRAGMA table_info(live_room_chat)")).map((c) => c.name));
    if (!cols.has("kind")) {
      try { await run("ALTER TABLE live_room_chat ADD COLUMN kind TEXT NOT NULL DEFAULT 'text'"); } catch {}
    }
    if (!cols.has("media_id")) {
      try { await run("ALTER TABLE live_room_chat ADD COLUMN media_id INTEGER NOT NULL DEFAULT 0"); } catch {}
    }
  }
  await run(
    "CREATE TABLE IF NOT EXISTS live_room_media (id INTEGER PRIMARY KEY AUTOINCREMENT, room_id TEXT NOT NULL, mime TEXT NOT NULL, data TEXT NOT NULL, ts INTEGER NOT NULL)"
  );
  await run("CREATE INDEX IF NOT EXISTS idx_lrm_room ON live_room_media(room_id, id)");
  await run("CREATE INDEX IF NOT EXISTS idx_lrc_room ON live_room_chat(room_id, id)");
  await run("CREATE UNIQUE INDEX IF NOT EXISTS idx_lrc_cid ON live_room_chat(room_id, user_lc, cid) WHERE cid <> ''");
  ready = true;
}

/** Sama seperti me() di chat.js / listen.js: buktikan pemilik akun lewat username + rahasia. */
async function me(request, env, limit = 4000) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, limit); } catch { return { err: json({ error: "bad request" }, 400) }; }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return { err: json({ error: "bad request" }, 400) };
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT username, secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return { err: json({ error: "not registered" }, 403) };
  if (row.banned) return { err: json({ error: "banned" }, 403) };
  await ensureTables(env);
  return { lc, row, b };
}

const fail = (error, status) => json({ error }, status);

// ---------- password ----------

const toHex = (buf) => [...new Uint8Array(buf)].map((x) => x.toString(16).padStart(2, "0")).join("");

async function hashPassword(password, saltHex) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  const salt = Uint8Array.from(saltHex.match(/../g).map((h) => parseInt(h, 16)));
  return toHex(await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt, iterations: PBKDF2_ITER }, key, 256));
}

const newSalt = () => toHex(crypto.getRandomValues(new Uint8Array(16)));

// ---------- tampilan room ----------

async function getRoom(env, id) {
  return (await all(env, "SELECT * FROM live_rooms WHERE id=?1 AND closed=0", id))[0] || null;
}

async function roomView(env, room) {
  const rows = await all(
    env,
    "SELECT m.user_lc, m.role, m.mic_muted, m.muted_by_host, a.username FROM live_room_members m JOIN accounts a ON a.username_lc = m.user_lc WHERE m.room_id=?1 ORDER BY m.joined, m.user_lc",
    room.id
  );
  const av = await avatarVersions(env, rows.map((r) => r.user_lc));
  const host = rows.find((r) => r.role === "host");
  return {
    id: room.id,
    name: room.name,
    visibility: room.visibility,
    host: host ? host.username : "",
    rev: room.rev,
    members: rows.map((r) => ({
      username: r.username,
      role: r.role === "host" ? "host" : "member",
      mic_muted: !!r.mic_muted,
      muted_by_host: !!r.muted_by_host,
      av: av[r.user_lc] || 0,
    })),
  };
}

const memberOf = async (env, roomId, lc) =>
  (await all(env, "SELECT * FROM live_room_members WHERE room_id=?1 AND user_lc=?2", roomId, lc))[0] || null;

const bump = (env, roomId) => env.DB.prepare("UPDATE live_rooms SET rev = rev + 1 WHERE id=?1").bind(roomId);

/**
 * Setelah ada anggota yang pergi: kalau room kosong -> tutup; kalau Host-nya pergi -> anggota tertua jadi Host.
 * Mengembalikan pernyataan SQL untuk dijalankan dalam satu batch bersama penghapusan anggotanya.
 */
async function afterDeparture(env, roomId, leavingLcs) {
  const left = new Set(leavingLcs);
  const rest = (await all(env, "SELECT user_lc, role FROM live_room_members WHERE room_id=?1 ORDER BY joined, user_lc", roomId))
    .filter((r) => !left.has(r.user_lc));
  const stmts = [];
  if (rest.length === 0) {
    stmts.push(env.DB.prepare("UPDATE live_rooms SET closed=1, rev = rev + 1 WHERE id=?1").bind(roomId));
    stmts.push(env.DB.prepare("DELETE FROM live_room_chat WHERE room_id=?1").bind(roomId));
    stmts.push(env.DB.prepare("DELETE FROM live_room_media WHERE room_id=?1").bind(roomId));
    return stmts;
  }
  if (!rest.some((r) => r.role === "host")) {
    const next = rest[0].user_lc;
    stmts.push(env.DB.prepare("UPDATE live_room_members SET role='host', muted_by_host=0 WHERE room_id=?1 AND user_lc=?2").bind(roomId, next));
    stmts.push(env.DB.prepare("UPDATE live_rooms SET host_lc=?2 WHERE id=?1").bind(roomId, next));
  }
  stmts.push(bump(env, roomId));
  return stmts;
}

/** Buang anggota yang sudah lama tidak polling. Mengembalikan baris room terbaru (null kalau room jadi tertutup). */
async function pruneStale(env, room, now) {
  const stale = await all(env, "SELECT user_lc FROM live_room_members WHERE room_id=?1 AND seen<?2", room.id, now - STALE_MS);
  if (!stale.length) return room;
  const lcs = stale.map((s) => s.user_lc);
  const stmts = lcs.map((u) => env.DB.prepare("DELETE FROM live_room_members WHERE room_id=?1 AND user_lc=?2").bind(room.id, u));
  stmts.push(...(await afterDeparture(env, room.id, lcs)));
  await env.DB.batch(stmts);
  await Promise.all(lcs.map((u) => voiceRemove(env, room.id, u)));
  await allowHostVoice(env, room.id);
  return getRoom(env, room.id);
}

/** Host tidak pernah dibisukan: setelah peran Host berpindah, pastikan hak bicaranya di LiveKit pulih. */
async function allowHostVoice(env, roomId) {
  const host = (await all(env, "SELECT user_lc FROM live_room_members WHERE room_id=?1 AND role='host'", roomId))[0];
  if (host) await voiceSetCanPublish(env, roomId, host.user_lc, true);
}

/**
 * Cocokkan LiveKit dengan database (paling sering tiap VOICE_SYNC_MS per room): yang bukan anggota diputus,
 * hak bicara disamakan dengan status host mute. Menambal panggilan yang gagal dan klien yang menyambung dengan token lama.
 */
async function reconcileVoice(env, roomId, now) {
  if (!voiceConfigured(env)) return;
  const last = (await all(env, "SELECT synced FROM live_room_voice WHERE room_id=?1", roomId))[0];
  if (last && now - last.synced < VOICE_SYNC_MS) return;
  await env.DB.prepare("INSERT OR REPLACE INTO live_room_voice (room_id, synced) VALUES (?1,?2)").bind(roomId, now).run();
  const connected = await voiceParticipants(env, roomId);
  if (!connected || !connected.length) return;
  const rows = await all(env, "SELECT user_lc, muted_by_host FROM live_room_members WHERE room_id=?1", roomId);
  const members = new Map(rows.map((r) => [r.user_lc, r]));
  await Promise.all(connected.map((p) => {
    const m = members.get(p.identity);
    if (!m) return voiceRemove(env, roomId, p.identity);
    const allowed = !m.muted_by_host;
    return p.canPublish === allowed ? null : voiceSetCanPublish(env, roomId, p.identity, allowed);
  }));
}

const cleanName = (raw) =>
  String(raw ?? "").replace(/\s+/g, " ").replace(/[\u0000-\u001f\u007f-\u009f]/g, "").trim().slice(0, NAME_MAX).trim();

// ---------- endpoint ----------

/** POST /v1/room/create {name?, visibility, password?} -> {room}. Tanpa name: nama room = username pembuat. */
export async function roomCreate(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  // Nama kosong = pakai username pembuat sebagai nama room.
  const name = cleanName(m.b.name) || cleanName(m.row.username);
  if (!name) return fail("invalid_name", 400);
  const visibility = m.b.visibility === "private" ? "private" : "public";
  let salt = "", hash = "";
  if (visibility === "private") {
    const pw = m.b.password;
    if (typeof pw !== "string" || pw.length < PASSWORD_MIN || pw.length > PASSWORD_MAX) return fail("invalid_password", 400);
    salt = newSalt();
    hash = await hashPassword(pw, salt);
  }
  const now = Date.now();
  const recent = (await all(env, "SELECT COUNT(*) AS n FROM live_rooms WHERE creator_lc=?1 AND created>?2", m.lc, now - 3600000))[0];
  if (recent && recent.n >= CREATE_PER_HOUR) return fail("rate_limited", 429);
  // Satu pengguna hanya boleh berada di satu room aktif pada satu waktu.
  const active = (await all(env, "SELECT 1 AS ok FROM live_room_members mm JOIN live_rooms r ON r.id = mm.room_id AND r.closed=0 WHERE mm.user_lc=?1 AND mm.seen>?2 LIMIT 1", m.lc, now - STALE_MS))[0];
  if (active) return fail("room_limit", 409);

  const id = crypto.randomUUID().replace(/-/g, "").slice(0, 12);
  await env.DB.batch([
    env.DB.prepare("INSERT INTO live_rooms (id, name, visibility, pw_salt, pw_hash, host_lc, creator_lc, rev, created) VALUES (?1,?2,?3,?4,?5,?6,?6,1,?7)")
      .bind(id, name, visibility, salt, hash, m.lc, now),
    env.DB.prepare("INSERT INTO live_room_members (room_id, user_lc, role, mic_muted, muted_by_host, joined, seen) VALUES (?1,?2,'host',1,0,?3,?3)")
      .bind(id, m.lc, now),
  ]);
  return json({ ok: true, room: await roomView(env, await getRoom(env, id)) });
}

/** POST /v1/room/join {room, password?} -> {room} */
export async function roomJoin(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return fail("not_found", 404);
  const now = Date.now();
  let room = await getRoom(env, id);
  if (!room) return fail("not_found", 404);
  room = await pruneStale(env, room, now);
  if (!room) return fail("not_found", 404);

  if (await memberOf(env, id, m.lc)) return json({ ok: true, room: await roomView(env, room) }); // sudah anggota
  const banned = (await all(env, "SELECT 1 AS ok FROM live_room_kicked WHERE room_id=?1 AND user_lc=?2", id, m.lc))[0];
  if (banned) return fail("kicked", 403);

  const count = (await all(env, "SELECT COUNT(*) AS n FROM live_room_members WHERE room_id=?1", id))[0];
  if (count && count.n >= MAX_MEMBERS) return fail("room_limit", 409);
  const other = (await all(env, "SELECT 1 AS ok FROM live_room_members mm JOIN live_rooms r ON r.id = mm.room_id AND r.closed=0 WHERE mm.user_lc=?1 AND mm.room_id != ?2 AND mm.seen>?3 LIMIT 1", m.lc, id, now - STALE_MS))[0];
  if (other) return fail("room_limit", 409);

  if (room.visibility === "private") {
    const fails = (await all(env, "SELECT COUNT(*) AS n FROM live_room_fails WHERE room_id=?1 AND user_lc=?2 AND ts>?3", id, m.lc, now - JOIN_FAILS_WINDOW_MS))[0];
    if (fails && fails.n >= JOIN_FAILS_MAX) return fail("rate_limited", 429);
    const pw = typeof m.b.password === "string" ? m.b.password.slice(0, PASSWORD_MAX) : "";
    const ok = pw && safeEqual(await hashPassword(pw, room.pw_salt), room.pw_hash);
    if (!ok) {
      await env.DB.prepare("INSERT INTO live_room_fails (room_id, user_lc, ts) VALUES (?1,?2,?3)").bind(id, m.lc, now).run();
      await env.DB.prepare("DELETE FROM live_room_fails WHERE ts<?1").bind(now - 24 * 3600 * 1000).run();
      return fail("wrong_password", 403);
    }
    await env.DB.prepare("DELETE FROM live_room_fails WHERE room_id=?1 AND user_lc=?2").bind(id, m.lc).run();
  }

  await env.DB.batch([
    env.DB.prepare("INSERT INTO live_room_members (room_id, user_lc, role, mic_muted, muted_by_host, joined, seen) VALUES (?1,?2,'member',1,0,?3,?3)").bind(id, m.lc, now),
    bump(env, id),
  ]);
  return json({ ok: true, room: await roomView(env, await getRoom(env, id)) });
}

/**
 * POST /v1/room/list {} -> {rooms: [{id, name, visibility, host, count, max, joined}]}
 * Room aktif = belum ditutup dan masih punya anggota yang terlihat dalam STALE_MS terakhir (room terbengkalai tidak tampil).
 * Private ikut tampil (dengan gembok); password tetap wajib saat join. Room tempat pemanggil pernah di-kick disembunyikan.
 * Urutan: paling ramai dulu, lalu paling baru.
 */
export async function roomList(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const fresh = Date.now() - STALE_MS;
  const rows = await all(
    env,
    `SELECT r.id, r.name, r.visibility, r.created, a.username AS host,
            (SELECT COUNT(*) FROM live_room_members x WHERE x.room_id = r.id AND x.seen > ?1) AS n,
            EXISTS (SELECT 1 FROM live_room_members y WHERE y.room_id = r.id AND y.user_lc = ?2) AS joined
       FROM live_rooms r
       JOIN accounts a ON a.username_lc = r.host_lc
      WHERE r.closed = 0
        AND EXISTS (SELECT 1 FROM live_room_members z WHERE z.room_id = r.id AND z.seen > ?1)
        AND NOT EXISTS (SELECT 1 FROM live_room_kicked k WHERE k.room_id = r.id AND k.user_lc = ?2)
      ORDER BY n DESC, r.created DESC
      LIMIT ?3`,
    fresh, m.lc, LIST_LIMIT
  );
  return json({
    ok: true,
    rooms: rows.map((r) => ({
      id: r.id, name: r.name, visibility: r.visibility === "private" ? "private" : "public",
      host: r.host, count: r.n, max: MAX_MEMBERS, joined: !!r.joined,
    })),
  });
}

/** POST /v1/room/leave {room} -> {ok} */
export async function roomLeave(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return json({ ok: true });
  if (!(await memberOf(env, id, m.lc))) return json({ ok: true });
  const stmts = [env.DB.prepare("DELETE FROM live_room_members WHERE room_id=?1 AND user_lc=?2").bind(id, m.lc)];
  stmts.push(...(await afterDeparture(env, id, [m.lc])));
  await env.DB.batch(stmts);
  await voiceRemove(env, id, m.lc);
  await allowHostVoice(env, id);
  return json({ ok: true });
}

/** POST /v1/room/state {room, rev} -> {room} | {unchanged:true}. Sekaligus tanda "masih di sini". */
export async function roomState(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return fail("not_found", 404);
  const now = Date.now();
  let room = await getRoom(env, id);
  if (!room) return fail("not_found", 404);

  const mine = await memberOf(env, id, m.lc);
  if (!mine) {
    const kicked = (await all(env, "SELECT 1 AS ok FROM live_room_kicked WHERE room_id=?1 AND user_lc=?2", id, m.lc))[0];
    return kicked ? fail("kicked", 403) : fail("forbidden", 403);
  }
  if (now - mine.seen > TOUCH_EVERY_MS) {
    await env.DB.prepare("UPDATE live_room_members SET seen=?3 WHERE room_id=?1 AND user_lc=?2").bind(id, m.lc, now).run();
  }
  room = await pruneStale(env, room, now);
  if (!room) return fail("not_found", 404);
  await reconcileVoice(env, id, now);

  // Keadaan nobar selalu ikut (kecil), karena posisinya bergerak terus meski struktur room tidak berubah.
  const watch = await watchView(env, id, now);
  // Id pesan chat terbaru: klien hanya memanggil chat/list kalau angka ini lebih besar dari yang sudah dilihat.
  const chat = await chatHead(env, id);
  if (Number(m.b.rev) === room.rev) return json({ ok: true, unchanged: true, watch, chat });
  return json({ ok: true, room: await roomView(env, room), watch, chat });
}

/** Pembuka bersama untuk aksi Host: memastikan room ada, pemanggil Host, dan target anggota lain. */
async function hostGuard(request, env) {
  const m = await me(request, env); if (m.err) return { err: m.err };
  const id = String(m.b.room || "");
  const target = String(m.b.target || "").toLowerCase();
  if (!ROOM_ID_RE.test(id)) return { err: fail("not_found", 404) };
  if (!USERNAME_RE.test(target)) return { err: fail("not_found", 404) };
  const room = await getRoom(env, id);
  if (!room) return { err: fail("not_found", 404) };
  const mine = await memberOf(env, id, m.lc);
  if (!mine) return { err: fail("forbidden", 403) };
  if (mine.role !== "host") return { err: fail("not_host", 403) };
  if (target === m.lc) return { err: fail("forbidden", 403) }; // Host tidak boleh menarget dirinya sendiri
  const tm = await memberOf(env, id, target);
  if (!tm) return { err: fail("not_found", 404) };
  return { m, id, target, room };
}

const finish = async (env, id) => json({ ok: true, room: await roomView(env, await getRoom(env, id)) });

/** POST /v1/room/kick {room, target} -> {room}. Hanya Host. Yang dikeluarkan tidak bisa masuk lagi ke room ini. */
export async function roomKick(request, env) {
  const g = await hostGuard(request, env); if (g.err) return g.err;
  await env.DB.batch([
    env.DB.prepare("DELETE FROM live_room_members WHERE room_id=?1 AND user_lc=?2").bind(g.id, g.target),
    env.DB.prepare("INSERT OR REPLACE INTO live_room_kicked (room_id, user_lc, ts) VALUES (?1,?2,?3)").bind(g.id, g.target, Date.now()),
    bump(env, g.id),
  ]);
  await voiceRemove(env, g.id, g.target);
  return finish(env, g.id);
}

/**
 * POST /v1/room/mute {room, target, muted} -> {room}. Hanya Host.
 * muted=true: mic dimatikan paksa dan peserta tidak bisa menyalakannya sendiri.
 * muted=false: kunci dibuka, tetapi mic tetap mati sampai peserta menyalakannya sendiri (tidak ada mic yang tiba-tiba hidup).
 */
export async function roomMute(request, env) {
  const g = await hostGuard(request, env); if (g.err) return g.err;
  const muted = g.m.b.muted === true;
  await env.DB.batch([
    muted
      ? env.DB.prepare("UPDATE live_room_members SET mic_muted=1, muted_by_host=1 WHERE room_id=?1 AND user_lc=?2").bind(g.id, g.target)
      : env.DB.prepare("UPDATE live_room_members SET muted_by_host=0 WHERE room_id=?1 AND user_lc=?2").bind(g.id, g.target),
    bump(env, g.id),
  ]);
  await voiceSetCanPublish(env, g.id, g.target, !muted);
  return finish(env, g.id);
}

/** POST /v1/room/transfer {room, target} -> {room}. Hanya Host. Host lama menjadi peserta biasa. */
export async function roomTransfer(request, env) {
  const g = await hostGuard(request, env); if (g.err) return g.err;
  await env.DB.batch([
    env.DB.prepare("UPDATE live_room_members SET role='member' WHERE room_id=?1 AND user_lc=?2").bind(g.id, g.m.lc),
    env.DB.prepare("UPDATE live_room_members SET role='host', muted_by_host=0 WHERE room_id=?1 AND user_lc=?2").bind(g.id, g.target),
    env.DB.prepare("UPDATE live_rooms SET host_lc=?2 WHERE id=?1").bind(g.id, g.target),
    bump(env, g.id),
  ]);
  await voiceSetCanPublish(env, g.id, g.target, true);
  return finish(env, g.id);
}

/** POST /v1/room/mic {room, muted} -> {room}. Peserta mengatur mic sendiri; ditolak kalau sedang dibisukan Host. */
export async function roomMic(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return fail("not_found", 404);
  const room = await getRoom(env, id);
  if (!room) return fail("not_found", 404);
  const mine = await memberOf(env, id, m.lc);
  if (!mine) return fail("forbidden", 403);
  if (mine.muted_by_host) return fail("forbidden", 403);
  await env.DB.batch([
    env.DB.prepare("UPDATE live_room_members SET mic_muted=?3 WHERE room_id=?1 AND user_lc=?2").bind(id, m.lc, m.b.muted === false ? 0 : 1),
    bump(env, id),
  ]);
  return finish(env, id);
}

/**
 * POST /v1/room/voice {room} -> {url, token, can_publish}. Token LiveKit berumur pendek, hanya untuk anggota room ini.
 * Peserta yang dibisukan Host mendapat token tanpa hak bicara, jadi host mute tidak bisa diakali dari app.
 */
export async function roomVoice(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return fail("not_found", 404);
  if (!(await getRoom(env, id))) return fail("not_found", 404);
  const mine = await memberOf(env, id, m.lc);
  if (!mine) {
    const kicked = (await all(env, "SELECT 1 AS ok FROM live_room_kicked WHERE room_id=?1 AND user_lc=?2", id, m.lc))[0];
    return kicked ? fail("kicked", 403) : fail("forbidden", 403);
  }
  if (!voiceConfigured(env)) return fail("voice_unavailable", 503);
  const canPublish = !mine.muted_by_host;
  const token = await voiceToken(env, { roomId: id, identity: m.lc, name: m.row.username, canPublish });
  return json({ ok: true, url: env.LIVEKIT_URL.trim(), token, can_publish: canPublish });
}

// ---------- Nobar / Watch Party ----------
// Host menyimpan keadaan pemutaran (sumber, main/jeda, posisi). Penonton hanya membaca lewat /v1/room/state.
// Server TIDAK pernah mengambil URL-nya: ia hanya menyimpan teks, jadi tidak ada SSRF dari sisi server.
// Karena URL dibuka oleh perangkat penonton, URL langsung dibatasi ke https publik (bukan localhost / jaringan lokal).

const WATCH_URL_MAX = 2000;
const WATCH_TITLE_MAX = 120;
const WATCH_CHANNEL_MAX = 80;
const WATCH_AVATAR_MAX = 400;
// Foto profil channel dibuka oleh perangkat SEMUA anggota. Host bisa menyelipkan alamat pelacak (membocorkan IP
// anggota), jadi hanya host gambar milik Google / YouTube yang diterima. Aturan yang sama: YtAvatars.clean di Android.
const AVATAR_DOMAINS = ["ggpht.com", "googleusercontent.com", "ytimg.com"];
const WATCH_POS_MAX = 48 * 3600 * 1000;
// Tautan langsung: ekstensi apa pun boleh (.mp4 .mov .webm .mkv .m3u8 .ts ...) dan tautan tanpa ekstensi (stream) juga,
// KECUALI yang jelas bukan video. Aturan yang sama dipakai klien (WatchSources di WatchModels.kt). Apakah isinya
// benar-benar video diperiksa pemutar di HP (DirectStreamProbe); server tidak pernah membuka URL-nya.
// Halaman web (.html/.htm/tanpa ekstensi) SEKARANG diterima: tiap HP membuka halaman itu di WebView tersembunyi
// (WebStreamSniffer) untuk menangkap alamat video aslinya. Server tetap hanya menyimpan teks URL.
const BLOCKED_EXT_RE = /\.(js|mjs|css|json|xml|txt|pdf|docx?|xlsx?|pptx?|zip|rar|7z|tar|gz|exe|msi|apk|dmg|iso|bat|sh|jpe?g|png|gif|webp|svg|bmp|ico)$/i;
const YT_ID_RE = /^[A-Za-z0-9_-]{11}$/;
const YT_HOSTS = new Set(["youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be"]);

function privateHost(host) {
  const h = host.toLowerCase().replace(/\.$/, "");
  if (!h.includes(".") || h === "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal") || h.endsWith(".lan")) return true;
  if (h.startsWith("[") || h.includes(":")) return true; // IPv6 literal: tolak semua, tidak ada alasan memakainya
  const m = h.match(/^(\d+)\.(\d+)\.(\d+)\.(\d+)$/);
  if (m) {
    const [a, b] = [Number(m[1]), Number(m[2])];
    return a === 0 || a === 10 || a === 127 || (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168) || (a === 100 && b >= 64 && b <= 127) || a >= 224;
  }
  return /^[0-9.x]+$/i.test(h); // bentuk IP tidak lazim (hex / desimal tunggal)
}

/** Alamat foto profil channel yang aman dimuat anggota, atau "" (https saja, tanpa user:password, port 443, host Google / YouTube). */
export function cleanAvatar(raw) {
  let t = String(raw || "").trim();
  if (!t) return "";
  if (t.startsWith("//")) t = "https:" + t;
  else if (/^http:\/\//i.test(t)) t = "https://" + t.slice(7);
  if (t.length > WATCH_AVATAR_MAX || /[\u0000-\u0020\u007f]/.test(t)) return "";
  let u; try { u = new URL(t); } catch { return ""; }
  if (u.protocol !== "https:" || u.username || u.password || (u.port && u.port !== "443")) return "";
  const h = u.hostname.toLowerCase();
  return AVATAR_DOMAINS.some((d) => h === d || h.endsWith("." + d)) ? t : "";
}

/** Kembalikan {kind, url} yang sudah dinormalkan, atau null kalau tidak boleh. */
function parseSource(kind, raw) {
  const text = String(raw || "").trim();
  if (!text || text.length > WATCH_URL_MAX) return null;
  if (kind === "youtube") {
    if (YT_ID_RE.test(text)) return { kind, url: "https://www.youtube.com/watch?v=" + text };
    let u; try { u = new URL(text); } catch { return null; }
    if (u.protocol !== "https:" || !YT_HOSTS.has(u.hostname.toLowerCase()) || u.username || u.password) return null;
    let id = "";
    if (u.hostname.toLowerCase() === "youtu.be") id = u.pathname.slice(1).split("/")[0];
    else if (u.pathname === "/watch") id = u.searchParams.get("v") || "";
    else { const mm = u.pathname.match(/^\/(?:shorts|embed|live)\/([^/?#]+)/); id = mm ? mm[1] : ""; }
    return YT_ID_RE.test(id) ? { kind, url: "https://www.youtube.com/watch?v=" + id } : null;
  }
  if (kind === "direct") {
    let u; try { u = new URL(text); } catch { return null; }
    if (u.protocol !== "https:" || u.username || u.password || privateHost(u.hostname)) return null;
    if (u.port && u.port !== "443") return null;
    if (YT_HOSTS.has(u.hostname.toLowerCase())) return null; // halaman YouTube bukan aliran langsung: pakai kind "youtube"
    if (BLOCKED_EXT_RE.test(u.pathname)) return null;
    return { kind, url: u.toString() };
  }
  return null;
}

async function watchView(env, roomId, now) {
  const w = (await all(env, "SELECT * FROM live_room_watch WHERE room_id=?1", roomId))[0];
  if (!w || !w.kind) return null;
  // pos_ms dikirim sudah dimajukan sampai "now", jadi penonton tinggal menambah waktu sejak respons diterima.
  const pos = w.playing ? w.pos_ms + Math.max(0, now - w.updated) : w.pos_ms;
  return { seq: w.seq, kind: w.kind, url: w.url, title: w.title, channel: w.channel || "", channel_avatar: w.channel_avatar || "", playing: !!w.playing, pos_ms: Math.min(pos, WATCH_POS_MAX), now };
}

/**
 * POST /v1/room/watch {room, action, ...} -> {watch}. HANYA Host (dicek di server).
 *   load  {kind:"youtube"|"direct", url, title?, channel?, channel_avatar?, pos_ms?, playing?}  ganti sumber
 *   play  {pos_ms}   pause {pos_ms}   seek {pos_ms}
 *   sync  {pos_ms}   detak Host (posisi sebenarnya), tidak menambah seq
 *   clear            hentikan nobar
 */
export async function roomWatch(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return fail("not_found", 404);
  const room = await getRoom(env, id);
  if (!room) return fail("not_found", 404);
  const mine = await memberOf(env, id, m.lc);
  if (!mine) return fail("forbidden", 403);
  if (mine.role !== "host") return fail("not_host", 403);

  const action = String(m.b.action || "");
  const now = Date.now();
  const cur = (await all(env, "SELECT * FROM live_room_watch WHERE room_id=?1", id))[0] || null;
  const hasSource = !!(cur && cur.kind);
  const pos = Number(m.b.pos_ms);
  const posOk = Number.isFinite(pos) && pos >= 0 && pos <= WATCH_POS_MAX;
  const seq = cur ? cur.seq : 0;

  if (action === "load") {
    const src = parseSource(String(m.b.kind || ""), m.b.url);
    if (!src) return fail("invalid_source", 400);
    const title = String(m.b.title || "").replace(/[\u0000-\u001f\u007f]/g, " ").trim().slice(0, WATCH_TITLE_MAX);
    const channel = String(m.b.channel || "").replace(/[\u0000-\u001f\u007f]/g, " ").trim().slice(0, WATCH_CHANNEL_MAX);
    // Foto profil hanya bermakna untuk video YouTube; alamat di luar host Google / YouTube dibuang (bukan error).
    const channelAvatar = src.kind === "youtube" ? cleanAvatar(m.b.channel_avatar) : "";
    const startPos = posOk ? Math.floor(pos) : 0;
    await env.DB.prepare(
      "INSERT INTO live_room_watch (room_id, kind, url, title, channel, channel_avatar, playing, pos_ms, updated, seq) VALUES (?1,?2,?3,?4,?9,?10,?5,?6,?7,?8) ON CONFLICT(room_id) DO UPDATE SET kind=?2, url=?3, title=?4, channel=?9, channel_avatar=?10, playing=?5, pos_ms=?6, updated=?7, seq=?8"
    ).bind(id, src.kind, src.url, title, m.b.playing === false ? 0 : 1, startPos, now, seq + 1, channel, channelAvatar).run();
  } else if (action === "play" || action === "pause" || action === "seek" || action === "sync") {
    if (!hasSource) return fail("no_source", 409);
    if (!posOk) return fail("invalid_position", 400);
    const p = Math.floor(pos);
    if (action === "sync") {
      await env.DB.prepare("UPDATE live_room_watch SET pos_ms=?2, updated=?3 WHERE room_id=?1").bind(id, p, now).run();
    } else {
      const playing = action === "play" ? 1 : action === "pause" ? 0 : cur.playing;
      await env.DB.prepare("UPDATE live_room_watch SET playing=?2, pos_ms=?3, updated=?4, seq=?5 WHERE room_id=?1").bind(id, playing, p, now, seq + 1).run();
    }
  } else if (action === "clear") {
    if (hasSource) await env.DB.prepare("UPDATE live_room_watch SET kind='', url='', title='', channel='', channel_avatar='', playing=0, pos_ms=0, updated=?2, seq=?3 WHERE room_id=?1").bind(id, now, seq + 1).run();
  } else {
    return fail("bad_action", 400);
  }
  return json({ ok: true, watch: await watchView(env, id, Date.now()) });
}

// ---------- chat teks ----------

async function chatHead(env, roomId) {
  const r = (await all(env, "SELECT MAX(id) AS h FROM live_room_chat WHERE room_id=?1", roomId))[0];
  return Number(r && r.h) || 0;
}

/** Buang karakter kontrol (kecuali baris baru), rapikan baris kosong berlebih, potong ke CHAT_MAX. */
function cleanChat(raw) {
  return String(raw ?? "")
    .replace(/\r\n?/g, "\n")
    .replace(/[\u0000-\u0009\u000b-\u001f\u007f-\u009f\u2028\u2029\u202a-\u202e\u2066-\u2069]/g, "")
    .replace(/[ \t]+\n/g, "\n")
    .replace(/\n{3,}/g, "\n\n")
    .trim()
    .slice(0, CHAT_MAX)
    .trim();
}

const chatView = (r) => ({
  id: r.id, user: r.username, text: r.text, ts: r.ts,
  kind: r.kind === "image" ? "image" : "text", media: Number(r.media_id) || 0,
});

/** Anggota room yang valid, atau {err}. Dipakai send dan list. */
async function chatGuard(request, env, limit = 4000) {
  const m = await me(request, env, limit); if (m.err) return { err: m.err };
  const id = String(m.b.room || "");
  if (!ROOM_ID_RE.test(id)) return { err: fail("not_found", 404) };
  const room = await getRoom(env, id);
  if (!room) return { err: fail("not_found", 404) };
  const mine = await memberOf(env, id, m.lc);
  if (!mine) {
    const kicked = (await all(env, "SELECT 1 AS ok FROM live_room_kicked WHERE room_id=?1 AND user_lc=?2", id, m.lc))[0];
    return { err: kicked ? fail("kicked", 403) : fail("forbidden", 403) };
  }
  return { m, id, mine };
}

/**
 * POST /v1/room/chat/send {room, text, cid?} -> {msg}. Semua anggota boleh.
 * `cid` = id acak dari klien: kirim ulang dengan cid yang sama (jaringan putus) tidak membuat pesan ganda.
 * Maks CHAT_BURST pesan per CHAT_BURST_MS per pengguna per room (429 rate_limited).
 */
export async function roomChatSend(request, env) {
  const g = await chatGuard(request, env); if (g.err) return g.err;
  const { m, id, mine } = g;
  const text = cleanChat(m.b.text);
  if (!text) return fail("invalid_message", 400);
  const cid = m.b.cid == null ? "" : String(m.b.cid);
  if (cid && !CID_RE.test(cid)) return fail("invalid_message", 400);
  const now = Date.now();

  if (cid) {
    const dup = (await all(env, "SELECT id, text, ts, kind, media_id FROM live_room_chat WHERE room_id=?1 AND user_lc=?2 AND cid=?3", id, m.lc, cid))[0];
    if (dup) return json({ ok: true, msg: chatView({ ...dup, username: m.row.username }) });
  }
  const recent = (await all(env, "SELECT COUNT(*) AS n FROM live_room_chat WHERE room_id=?1 AND user_lc=?2 AND ts>?3", id, m.lc, now - CHAT_BURST_MS))[0];
  if (Number(recent.n) >= CHAT_BURST) return fail("rate_limited", 429);

  const ins = (await all(
    env,
    "INSERT INTO live_room_chat (room_id, user_lc, text, ts, cid) VALUES (?1,?2,?3,?4,?5) RETURNING id",
    id, m.lc, text, now, cid
  ))[0];
  const msgId = Number(ins && ins.id);
  // Kirim pesan = tanda masih hadir (hemat tulis: sama seperti polling state).
  if (now - mine.seen > TOUCH_EVERY_MS) {
    await env.DB.prepare("UPDATE live_room_members SET seen=?3 WHERE room_id=?1 AND user_lc=?2").bind(id, m.lc, now).run();
  }
  // Rapikan riwayat sesekali (tiap kelipatan 25 pesan), bukan di setiap kiriman.
  if (msgId % 25 === 0) await trimChat(env, id);
  return json({ ok: true, msg: chatView({ id: msgId, username: m.row.username, text, ts: now }) });
}

/** Pangkas riwayat ke CHAT_KEEP pesan dan buang foto yatim (pesannya sudah terpangkas). */
async function trimChat(env, roomId) {
  await env.DB.prepare(
    "DELETE FROM live_room_chat WHERE room_id=?1 AND id <= (SELECT id FROM live_room_chat WHERE room_id=?1 ORDER BY id DESC LIMIT 1 OFFSET ?2)"
  ).bind(roomId, CHAT_KEEP).run();
  await env.DB.prepare(
    "DELETE FROM live_room_media WHERE room_id=?1 AND id NOT IN (SELECT media_id FROM live_room_chat WHERE room_id=?1 AND media_id > 0)"
  ).bind(roomId).run();
}

/**
 * POST /v1/room/chat/image {room, data, mime, text?, cid?} -> {msg}. Semua anggota boleh.
 * `data` = foto base64 (JPEG/PNG/WebP, maks CHAT_IMG_MAX_B64 karakter), `text` = keterangan (boleh kosong).
 * Aturan `cid` dan anti-spam sama dengan chat/send, ditambah maks CHAT_IMG_PER_MIN foto per menit.
 * Foto disimpan di live_room_media; hanya CHAT_IMG_KEEP foto terbaru per room yang dipertahankan.
 */
export async function roomChatImage(request, env) {
  const g = await chatGuard(request, env, CHAT_IMG_BODY); if (g.err) return g.err;
  const { m, id, mine } = g;
  const mime = String(m.b.mime || "").toLowerCase();
  const data = typeof m.b.data === "string" ? m.b.data : "";
  const magic = CHAT_IMG_MIME[mime];
  if (!magic || data.length < 100 || data.length > CHAT_IMG_MAX_B64 || !data.startsWith(magic) || !/^[A-Za-z0-9+/]+={0,2}$/.test(data)) {
    return fail("bad_media", 400);
  }
  const text = cleanChat(m.b.text);
  const cid = m.b.cid == null ? "" : String(m.b.cid);
  if (cid && !CID_RE.test(cid)) return fail("invalid_message", 400);
  const now = Date.now();

  if (cid) {
    const dup = (await all(env, "SELECT id, text, ts, kind, media_id FROM live_room_chat WHERE room_id=?1 AND user_lc=?2 AND cid=?3", id, m.lc, cid))[0];
    if (dup) return json({ ok: true, msg: chatView({ ...dup, username: m.row.username }) });
  }
  const recent = (await all(env, "SELECT COUNT(*) AS n FROM live_room_chat WHERE room_id=?1 AND user_lc=?2 AND ts>?3", id, m.lc, now - CHAT_BURST_MS))[0];
  if (Number(recent.n) >= CHAT_BURST) return fail("rate_limited", 429);
  const imgs = (await all(env, "SELECT COUNT(*) AS n FROM live_room_chat WHERE room_id=?1 AND user_lc=?2 AND kind='image' AND ts>?3", id, m.lc, now - 60 * 1000))[0];
  if (Number(imgs.n) >= CHAT_IMG_PER_MIN) return fail("rate_limited", 429);

  const mi = (await all(env, "INSERT INTO live_room_media (room_id, mime, data, ts) VALUES (?1,?2,?3,?4) RETURNING id", id, mime, data, now))[0];
  const mediaId = Number(mi && mi.id);
  const ins = (await all(
    env,
    "INSERT INTO live_room_chat (room_id, user_lc, text, ts, cid, kind, media_id) VALUES (?1,?2,?3,?4,?5,'image',?6) RETURNING id",
    id, m.lc, text, now, cid, mediaId
  ))[0];
  const msgId = Number(ins && ins.id);
  if (now - mine.seen > TOUCH_EVERY_MS) {
    await env.DB.prepare("UPDATE live_room_members SET seen=?3 WHERE room_id=?1 AND user_lc=?2").bind(id, m.lc, now).run();
  }
  // Batasi jumlah foto tersimpan per room (hemat ruang D1).
  await env.DB.prepare(
    "DELETE FROM live_room_media WHERE room_id=?1 AND id <= (SELECT id FROM live_room_media WHERE room_id=?1 ORDER BY id DESC LIMIT 1 OFFSET ?2)"
  ).bind(id, CHAT_IMG_KEEP).run();
  if (msgId % 25 === 0) await trimChat(env, id);
  return json({ ok: true, msg: chatView({ id: msgId, username: m.row.username, text, ts: now, kind: "image", media_id: mediaId }) });
}

/**
 * POST /v1/room/chat/media {room, id} -> {mime, data(base64)}. Hanya anggota, dan hanya foto dari pesan sejak ia bergabung.
 * 404 not_found kalau fotonya sudah kedaluwarsa (terpangkas) atau bukan milik room ini.
 */
export async function roomChatMedia(request, env) {
  const g = await chatGuard(request, env); if (g.err) return g.err;
  const { m, id, mine } = g;
  const mediaId = Math.floor(Number(m.b.id));
  if (!Number.isFinite(mediaId) || mediaId <= 0) return fail("not_found", 404);
  const row = (await all(
    env,
    "SELECT md.mime, md.data FROM live_room_media md JOIN live_room_chat c ON c.media_id = md.id AND c.room_id = md.room_id " +
    "WHERE md.id=?1 AND md.room_id=?2 AND c.ts>=?3",
    mediaId, id, mine.joined
  ))[0];
  if (!row) return fail("not_found", 404);
  return json({ ok: true, mime: row.mime, data: row.data });
}

/**
 * POST /v1/room/chat/list {room, after?} -> {messages, last}. Hanya anggota, dan hanya pesan sejak ia bergabung.
 *   after = 0 (muat pertama): CHAT_PAGE pesan terbaru. after > 0: pesan baru sesudah id itu, terlama dulu.
 *   last = id yang boleh dijadikan `after` berikutnya (kalau halaman penuh, id pesan terakhir yang dikirim).
 */
export async function roomChatList(request, env) {
  const g = await chatGuard(request, env); if (g.err) return g.err;
  const { m, id, mine } = g;
  const after = Math.max(0, Math.floor(Number(m.b.after) || 0));
  const head = await chatHead(env, id);
  const base =
    "SELECT c.id, c.text, c.ts, c.kind, c.media_id, a.username FROM live_room_chat c JOIN accounts a ON a.username_lc = c.user_lc " +
    "WHERE c.room_id=?1 AND c.id>?2 AND c.id<=?3 AND c.ts>=?4 ";
  let rows;
  if (after === 0) {
    rows = (await all(env, base + "ORDER BY c.id DESC LIMIT ?5", id, 0, head, mine.joined, CHAT_PAGE)).reverse();
    return json({ ok: true, messages: rows.map(chatView), last: head });
  }
  rows = await all(env, base + "ORDER BY c.id ASC LIMIT ?5", id, after, head, mine.joined, CHAT_PAGE);
  const last = rows.length === CHAT_PAGE ? rows[rows.length - 1].id : Math.max(head, after);
  return json({ ok: true, messages: rows.map(chatView), last });
}
