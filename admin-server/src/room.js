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
  ready = true;
}

/** Sama seperti me() di chat.js / listen.js: buktikan pemilik akun lewat username + rahasia. */
async function me(request, env) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, 4000); } catch { return { err: json({ error: "bad request" }, 400) }; }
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

/** POST /v1/room/create {name, visibility, password?} -> {room} */
export async function roomCreate(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const name = cleanName(m.b.name);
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

  if (Number(m.b.rev) === room.rev) return json({ ok: true, unchanged: true });
  return json({ ok: true, room: await roomView(env, room) });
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
