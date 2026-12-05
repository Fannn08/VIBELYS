// Chat antar teman (gaya WhatsApp): kirim pesan, centang terkirim/sampai/dibaca, dan streak chat ala TikTok.
// Hanya dua orang yang sudah berteman (status 'accepted') yang bisa saling kirim pesan.
// Streak: naik 1 setiap hari (zona WIB) kalau KEDUA pihak sama-sama mengirim minimal 1 pesan hari itu.
// Kalau ada hari yang terlewat, streak kembali ke 0.
// Pesan bisa berupa teks, foto (image), atau pesan suara (voice). Wallpaper ruang chat dipakai bersama kedua pihak.

import { json, readBody, authIngest, all, sha256 } from "./util.js";
import { decorate } from "./accounts.js";
import { pushTo } from "./push.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const csv = (s) => (s ? String(s).split(",").filter(Boolean) : []);
const TZ_OFFSET_MS = 7 * 3600 * 1000; // WIB
const MAX_TEXT = 1000;
const SEND_LIMIT_PER_MIN = 30;
const MEDIA_LIMIT_PER_MIN = 10;
const KINDS = new Set(["text", "image", "voice", "sticker"]);
const IMG_MIME = new Set(["image/jpeg", "image/png", "image/webp"]);
const VOICE_MIME = new Set(["audio/mp4", "audio/aac", "audio/mpeg", "audio/ogg", "audio/webm", "audio/3gpp", "audio/x-m4a"]);
// Panjang base64 maksimum (kira-kira 675 KB foto, 600 KB suara). D1 membatasi satu baris sekitar 2 MB.
const MAX_IMG_B64 = 900000;
const MAX_VOICE_B64 = 800000;
const MAX_WALL_B64 = 900000;
const MAX_DUR = 180;
const MEDIA_BODY_LIMIT = 1100000;

const dayKey = (ms) => new Date(ms + TZ_OFFSET_MS).toISOString().slice(0, 10);
const prevDay = (day) => new Date(Date.parse(day + "T00:00:00Z") - 86400000).toISOString().slice(0, 10);
const roomOf = (x, y) => (x < y ? x + "|" + y : y + "|" + x);

const card = (r) => ({
  username: r.username, verified: !!r.verified, official: !!r.official, badges: csv(r.badges), effects: csv(r.effects),
});

let ready = false;
async function ensureTables(env) {
  if (ready) return;
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS chat_msgs (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT NOT NULL, sender_lc TEXT NOT NULL, body TEXT NOT NULL, ts INTEGER NOT NULL, delivered_at INTEGER NOT NULL DEFAULT 0, read_at INTEGER NOT NULL DEFAULT 0)"
  ).run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_chat_room ON chat_msgs(room, id)").run();
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS chat_rooms (room TEXT PRIMARY KEY, a_lc TEXT NOT NULL, b_lc TEXT NOT NULL, streak INTEGER NOT NULL DEFAULT 0, best INTEGER NOT NULL DEFAULT 0, streak_day TEXT, a_day TEXT, b_day TEXT)"
  ).run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_chat_rooms_a ON chat_rooms(a_lc)").run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_chat_rooms_b ON chat_rooms(b_lc)").run();
  // Migrasi: kolom baru untuk foto & pesan suara (aman dijalankan berulang).
  const cols = new Set((await all(env, "PRAGMA table_info(chat_msgs)")).map((c) => c.name));
  const add = [
    ["kind", "kind TEXT NOT NULL DEFAULT 'text'"],
    ["media_id", "media_id INTEGER NOT NULL DEFAULT 0"],
    ["dur", "dur INTEGER NOT NULL DEFAULT 0"],
    ["deleted_all", "deleted_all INTEGER NOT NULL DEFAULT 0"],
  ];
  for (const [name, def] of add) {
    if (!cols.has(name)) { try { await env.DB.prepare("ALTER TABLE chat_msgs ADD COLUMN " + def).run(); } catch {} }
  }
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS chat_media (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT NOT NULL, mime TEXT NOT NULL, data TEXT NOT NULL, ts INTEGER NOT NULL)"
  ).run();
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS chat_wall (room TEXT PRIMARY KEY, kind TEXT NOT NULL DEFAULT '', preset TEXT NOT NULL DEFAULT '', data TEXT NOT NULL DEFAULT '', ver INTEGER NOT NULL DEFAULT 0, by_lc TEXT)"
  ).run();
  // Hapus pesan: "untuk saya" disimpan per pengguna di chat_hidden, "untuk semua" menandai baris pesan (deleted_all).
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS chat_hidden (room TEXT NOT NULL, msg_id INTEGER NOT NULL, user_lc TEXT NOT NULL, PRIMARY KEY (msg_id, user_lc))"
  ).run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_chat_hidden_user ON chat_hidden(user_lc, room)").run();
  ready = true;
}

async function me(request, env, limit = 6000) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, limit); } catch { return { err: json({ error: "bad request" }, 400) }; }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return { err: json({ error: "bad request" }, 400) };
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return { err: json({ error: "not registered" }, 403) };
  if (row.banned) return { err: json({ error: "banned" }, 403) };
  await ensureTables(env);
  return { lc, row, b };
}

async function areFriends(env, x, y) {
  const r = (await all(env, "SELECT 1 AS ok FROM friends WHERE status='accepted' AND ((a_lc=?1 AND b_lc=?2) OR (a_lc=?2 AND b_lc=?1))", x, y))[0];
  return !!r;
}

/** Tampilan streak untuk [viewer]. Streak dianggap putus kalau hari streak terakhir lebih lama dari kemarin. */
function streakView(r, viewer, now) {
  const today = dayKey(now);
  if (!r) return { count: 0, best: 0, at_risk: false, done_today: false, me_today: false, them_today: false };
  const alive = r.streak_day && r.streak_day >= prevDay(today);
  const count = alive ? r.streak : 0;
  const mine = viewer === r.a_lc ? r.a_day : r.b_day;
  const theirs = viewer === r.a_lc ? r.b_day : r.a_day;
  const done = r.streak_day === today;
  return {
    count, best: r.best, done_today: done,
    me_today: mine === today, them_today: theirs === today,
    at_risk: count > 0 && !done, // sudah ada streak tapi hari ini belum selesai: tampil jam pasir
  };
}

async function bumpStreak(env, room, a, b, sender, now) {
  const today = dayKey(now);
  let r = (await all(env, "SELECT * FROM chat_rooms WHERE room=?", room))[0];
  if (!r) {
    await env.DB.prepare("INSERT OR IGNORE INTO chat_rooms (room, a_lc, b_lc) VALUES (?1,?2,?3)").bind(room, a, b).run();
    r = (await all(env, "SELECT * FROM chat_rooms WHERE room=?", room))[0];
  }
  const senderIsA = sender === r.a_lc;
  const aDay = senderIsA ? today : r.a_day;
  const bDay = senderIsA ? r.b_day : today;
  let streak = r.streak, best = r.best, sd = r.streak_day;
  if (sd && sd < prevDay(today)) streak = 0; // ada hari terlewat
  if (aDay === today && bDay === today && sd !== today) {
    streak = sd === prevDay(today) ? streak + 1 : 1;
    sd = today;
    best = Math.max(best, streak);
  }
  await env.DB.prepare("UPDATE chat_rooms SET streak=?2, best=?3, streak_day=?4, a_day=?5, b_day=?6 WHERE room=?1")
    .bind(room, streak, best, sd, aDay, bDay).run();
  return (await all(env, "SELECT * FROM chat_rooms WHERE room=?", room))[0];
}

// Pesan yang sudah "dihapus untuk semua" tidak boleh membawa teks, foto, atau suara lagi: hanya penanda deleted.
const msgOut = (m, viewer) => (m.deleted_all
  ? {
      id: m.id, mine: m.sender_lc === viewer, text: "", ts: m.ts,
      delivered: m.delivered_at > 0, read: m.read_at > 0,
      kind: "text", media: 0, dur: 0, deleted: true,
    }
  : {
      id: m.id, mine: m.sender_lc === viewer, text: m.body, ts: m.ts,
      delivered: m.delivered_at > 0, read: m.read_at > 0,
      kind: m.kind || "text", media: m.media_id || 0, dur: m.dur || 0, deleted: false,
    });


const wallOut = (kind, preset, ver) => ({ ver: ver || 0, preset: kind === "preset" ? preset : "", image: kind === "image" });

/** POST /v1/chat/rooms {u,s} -> daftar obrolan (pesan terakhir, belum dibaca, streak). Sekaligus menandai pesan masuk "sampai". */
export async function chatRooms(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const now = Date.now();
  await env.DB.prepare(
    "UPDATE chat_msgs SET delivered_at=?2 WHERE delivered_at=0 AND sender_lc != ?1 AND room IN (SELECT room FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1)"
  ).bind(m.lc, now).run();

  const rooms = await all(env, "SELECT * FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1", m.lc);
  if (!rooms.length) return json({ ok: true, rooms: [], unread_total: 0 });

  const lastRows = await all(
    env,
    `SELECT msg.* FROM chat_msgs msg JOIN (
       SELECT room, MAX(id) AS mid FROM chat_msgs WHERE room IN (SELECT room FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1) AND id NOT IN (SELECT msg_id FROM chat_hidden WHERE user_lc=?1) GROUP BY room
     ) t ON t.mid = msg.id`, m.lc
  );
  const unreadRows = await all(
    env,
    "SELECT room, COUNT(*) AS n FROM chat_msgs WHERE sender_lc != ?1 AND read_at=0 AND deleted_all=0 AND id NOT IN (SELECT msg_id FROM chat_hidden WHERE user_lc=?1) AND room IN (SELECT room FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1) GROUP BY room", m.lc
  );
  const friendRows = await all(
    env, "SELECT CASE WHEN a_lc=?1 THEN b_lc ELSE a_lc END AS o FROM friends WHERE (a_lc=?1 OR b_lc=?1) AND status='accepted'", m.lc
  );
  const friendSet = new Set(friendRows.map((r) => r.o));
  const last = Object.fromEntries(lastRows.map((r) => [r.room, r]));
  const unread = Object.fromEntries(unreadRows.map((r) => [r.room, r.n]));

  const items = rooms
    .map((r) => ({ r, other: r.a_lc === m.lc ? r.b_lc : r.a_lc, lm: last[r.room] }))
    .filter((x) => x.lm && friendSet.has(x.other))
    .sort((p, q) => q.lm.id - p.lm.id)
    .slice(0, 80);
  if (!items.length) return json({ ok: true, rooms: [], unread_total: 0 });

  const ph = items.map((_, i) => "?" + (i + 1)).join(",");
  const accs = await all(env, `SELECT * FROM accounts WHERE username_lc IN (${ph}) AND banned=0`, ...items.map((x) => x.other));
  const byLc = Object.fromEntries(accs.map((a) => [a.username_lc, a]));
  const out = [];
  for (const x of items) {
    const acc = byLc[x.other]; if (!acc) continue;
    out.push({ user: card(acc), last: msgOut(x.lm, m.lc), unread: unread[x.r.room] || 0, streak: streakView(x.r, m.lc, now) });
  }
  await decorate(env, out.map((o) => o.user));
  return json({ ok: true, rooms: out, unread_total: out.reduce((s, o) => s + o.unread, 0) });
}

/**
 * POST /v1/chat/messages {u,s,with,after,read} -> pesan baru (id > after), status centang pesan milik kita,
 * kartu lawan bicara (centang biru + tag) dan streak. read=true: layar chat sedang terbuka, pesan masuk ditandai dibaca.
 */
export async function chatMessages(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const other = String(m.b.with || "").toLowerCase();
  if (!USERNAME_RE.test(other) || other === m.lc) return json({ error: "bad target" }, 400);
  if (!(await areFriends(env, m.lc, other))) return json({ error: "not friends" }, 403);
  const target = (await all(env, "SELECT * FROM accounts WHERE username_lc=? AND banned=0", other))[0];
  if (!target) return json({ error: "not found" }, 404);

  const room = roomOf(m.lc, other);
  const now = Date.now();
  const after = Math.max(0, Number(m.b.after) | 0);
  if (m.b.read) {
    await env.DB.prepare("UPDATE chat_msgs SET read_at=?3, delivered_at=CASE WHEN delivered_at=0 THEN ?3 ELSE delivered_at END WHERE room=?1 AND sender_lc != ?2 AND read_at=0").bind(room, m.lc, now).run();
  } else {
    await env.DB.prepare("UPDATE chat_msgs SET delivered_at=?3 WHERE room=?1 AND sender_lc != ?2 AND delivered_at=0").bind(room, m.lc, now).run();
  }
  // Pesan yang kita \"hapus untuk saya\" tidak pernah dikirim ke kita lagi.
  const rows = after > 0
    ? await all(
        env, "SELECT * FROM chat_msgs WHERE room=?1 AND id>?2 AND id NOT IN (SELECT msg_id FROM chat_hidden WHERE user_lc=?3) ORDER BY id LIMIT 100",
        room, after, m.lc
      )
    : (await all(
        env, "SELECT * FROM chat_msgs WHERE room=?1 AND id NOT IN (SELECT msg_id FROM chat_hidden WHERE user_lc=?2) ORDER BY id DESC LIMIT 80",
        room, m.lc
      )).reverse();
  // Perubahan pada pesan lama (klien hanya meminta id > after): pesan yang dihapus untuk semua, dan yang kita sembunyikan sendiri.
  const gone = (await all(env, "SELECT id FROM chat_msgs WHERE room=?1 AND deleted_all=1 ORDER BY id DESC LIMIT 200", room)).map((r) => r.id);
  const hidden = (await all(env, "SELECT msg_id FROM chat_hidden WHERE room=?1 AND user_lc=?2 ORDER BY msg_id DESC LIMIT 200", room, m.lc)).map((r) => r.msg_id);
  const receipts = (await all(
    env, "SELECT id, delivered_at, read_at FROM chat_msgs WHERE room=?1 AND sender_lc=?2 ORDER BY id DESC LIMIT 80", room, m.lc
  )).map((r) => ({ id: r.id, delivered: r.delivered_at > 0, read: r.read_at > 0 }));

  const peer = card(target);
  await decorate(env, [peer]);
  const rr = (await all(env, "SELECT * FROM chat_rooms WHERE room=?", room))[0];
  const w = (await all(env, "SELECT kind, preset, ver FROM chat_wall WHERE room=?", room))[0];
  return json({
    ok: true, messages: rows.map((x) => msgOut(x, m.lc)), receipts, gone, hidden, peer, streak: streakView(rr, m.lc, now),
    wall: w ? wallOut(w.kind, w.preset, w.ver) : wallOut("", "", 0),
  });
}

/**
 * POST /v1/chat/send {u,s,to,kind,text,data,mime,dur} -> simpan pesan, perbarui streak.
 * kind = text (default) | sticker (data = WebP/PNG base64) | image (data = foto base64, text = keterangan) | voice (data = suara base64, dur = detik).
 */
export async function chatSend(request, env, ctx) {
  const m = await me(request, env, MEDIA_BODY_LIMIT); if (m.err) return m.err;
  const to = String(m.b.to || "").toLowerCase();
  if (!USERNAME_RE.test(to) || to === m.lc) return json({ error: "bad target" }, 400);
  const kind = KINDS.has(m.b.kind) ? m.b.kind : "text";
  let text = String(m.b.text || "").replace(/\r\n/g, "\n").trim().slice(0, MAX_TEXT);
  let mime = "", data = "", dur = 0;
  if (kind === "text") {
    if (!text) return json({ error: "empty" }, 400);
  } else {
    data = typeof m.b.data === "string" ? m.b.data : "";
    mime = String(m.b.mime || "").toLowerCase();
    const okMime = kind === "voice" ? VOICE_MIME.has(mime) : IMG_MIME.has(mime);
    const max = kind === "voice" ? MAX_VOICE_B64 : MAX_IMG_B64;
    if (!okMime || data.length < 100 || data.length > max) return json({ error: "bad media" }, 400);
    if (kind === "sticker") text = "";
    if (kind === "voice") { text = ""; dur = Math.max(1, Math.min(MAX_DUR, Number(m.b.dur) | 0)); }
  }
  if (!(await areFriends(env, m.lc, to))) return json({ error: "not friends" }, 403);
  const target = (await all(env, "SELECT username_lc FROM accounts WHERE username_lc=? AND banned=0", to))[0];
  if (!target) return json({ error: "not found" }, 404);

  const now = Date.now();
  const recent = (await all(env, "SELECT COUNT(*) AS n FROM chat_msgs WHERE sender_lc=?1 AND ts>?2", m.lc, now - 60000))[0];
  if (recent && recent.n >= SEND_LIMIT_PER_MIN) return json({ error: "too fast" }, 429);
  if (kind !== "text") {
    const rm = (await all(env, "SELECT COUNT(*) AS n FROM chat_msgs WHERE sender_lc=?1 AND kind != 'text' AND ts>?2", m.lc, now - 60000))[0];
    if (rm && rm.n >= MEDIA_LIMIT_PER_MIN) return json({ error: "too fast" }, 429);
  }

  const room = roomOf(m.lc, to);
  const a = m.lc < to ? m.lc : to, b = m.lc < to ? to : m.lc;
  let mediaId = 0;
  if (kind !== "text") {
    const mi = await env.DB.prepare("INSERT INTO chat_media (room, mime, data, ts) VALUES (?1,?2,?3,?4)").bind(room, mime, data, now).run();
    mediaId = (mi.meta && mi.meta.last_row_id) || 0;
  }
  const ins = await env.DB.prepare("INSERT INTO chat_msgs (room, sender_lc, body, ts, kind, media_id, dur) VALUES (?1,?2,?3,?4,?5,?6,?7)")
    .bind(room, m.lc, text, now, kind, mediaId, dur).run();
  const id = ins.meta && ins.meta.last_row_id;
  const rr = await bumpStreak(env, room, a, b, m.lc, now);
  // Push instan ke HP penerima (isi kosong; app langsung sinkron dan menampilkan notifikasi).
  if (ctx && ctx.waitUntil) ctx.waitUntil(pushTo(env, to));
  return json({
    ok: true,
    message: { id, mine: true, text, ts: now, delivered: false, read: false, kind, media: mediaId, dur },
    streak: streakView(rr, m.lc, now),
  });
}

/** POST /v1/chat/media {u,s,with,id} -> {mime,data(base64)} milik ruang chat kita. Hanya teman di ruang itu yang boleh. */
export async function chatMedia(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const other = String(m.b.with || "").toLowerCase();
  const id = Number(m.b.id) | 0;
  if (!USERNAME_RE.test(other) || other === m.lc || id <= 0) return json({ error: "bad request" }, 400);
  if (!(await areFriends(env, m.lc, other))) return json({ error: "not friends" }, 403);
  const r = (await all(env, "SELECT mime, data FROM chat_media WHERE id=?1 AND room=?2", id, roomOf(m.lc, other)))[0];
  if (!r) return json({ error: "not found" }, 404);
  return json({ ok: true, mime: r.mime, data: r.data });
}

/**
 * POST /v1/chat/wall/set {u,s,with,preset | data | reset} -> ganti wallpaper ruang chat. Berlaku untuk kedua pihak:
 * preset = nama tema bawaan, data = foto base64, reset = kembali ke polos.
 */
export async function chatWallSet(request, env) {
  const m = await me(request, env, MEDIA_BODY_LIMIT); if (m.err) return m.err;
  const other = String(m.b.with || "").toLowerCase();
  if (!USERNAME_RE.test(other) || other === m.lc) return json({ error: "bad target" }, 400);
  if (!(await areFriends(env, m.lc, other))) return json({ error: "not friends" }, 403);
  let kind = "", preset = "", data = "";
  if (m.b.reset) {
    // polos
  } else if (typeof m.b.preset === "string" && /^[a-z0-9_]{1,24}$/.test(m.b.preset)) {
    kind = "preset"; preset = m.b.preset;
  } else if (typeof m.b.data === "string" && m.b.data.length >= 100 && m.b.data.length <= MAX_WALL_B64) {
    kind = "image"; data = m.b.data;
  } else {
    return json({ error: "bad wallpaper" }, 400);
  }
  const now = Date.now();
  await env.DB.prepare(
    "INSERT INTO chat_wall (room, kind, preset, data, ver, by_lc) VALUES (?1,?2,?3,?4,?5,?6) ON CONFLICT(room) DO UPDATE SET kind=?2, preset=?3, data=?4, ver=?5, by_lc=?6"
  ).bind(roomOf(m.lc, other), kind, preset, data, now, m.lc).run();
  return json({ ok: true, wall: wallOut(kind, preset, now) });
}

/** POST /v1/chat/wall/get {u,s,with} -> wallpaper saat ini (+ foto base64 kalau wallpaper berupa foto). */
export async function chatWallGet(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const other = String(m.b.with || "").toLowerCase();
  if (!USERNAME_RE.test(other) || other === m.lc) return json({ error: "bad target" }, 400);
  if (!(await areFriends(env, m.lc, other))) return json({ error: "not friends" }, 403);
  const w = (await all(env, "SELECT kind, preset, data, ver FROM chat_wall WHERE room=?", roomOf(m.lc, other)))[0];
  if (!w) return json({ ok: true, wall: wallOut("", "", 0), data: "" });
  return json({ ok: true, wall: wallOut(w.kind, w.preset, w.ver), data: w.kind === "image" ? w.data : "" });
}

/**
 * POST /v1/chat/delete {u,s,with,id,scope} -> hapus satu pesan.
 * scope = "me"  : pesan disembunyikan hanya dari layar kita (pengirim maupun penerima boleh).
 * scope = "all" : hanya pengirim. Isi pesan (teks/foto/suara/stiker) dibuang dari server, kedua pihak melihat
 *                 penanda "Pesan ini telah dihapus". Pesan tetap dihitung untuk streak hari itu.
 */
export async function chatDelete(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const other = String(m.b.with || "").toLowerCase();
  const id = Number(m.b.id) | 0;
  const scope = m.b.scope === "all" ? "all" : m.b.scope === "me" ? "me" : "";
  if (!USERNAME_RE.test(other) || other === m.lc || id <= 0 || !scope) return json({ error: "bad request" }, 400);
  if (!(await areFriends(env, m.lc, other))) return json({ error: "not friends" }, 403);
  const room = roomOf(m.lc, other);
  const msg = (await all(env, "SELECT id, sender_lc, media_id, deleted_all FROM chat_msgs WHERE id=?1 AND room=?2", id, room))[0];
  if (!msg) return json({ error: "not found" }, 404);

  if (scope === "me") {
    await env.DB.prepare("INSERT OR IGNORE INTO chat_hidden (room, msg_id, user_lc) VALUES (?1,?2,?3)").bind(room, id, m.lc).run();
    return json({ ok: true, id, scope });
  }
  if (msg.sender_lc !== m.lc) return json({ error: "not yours" }, 403);
  if (!msg.deleted_all) {
    await env.DB.prepare("UPDATE chat_msgs SET body='', kind='text', media_id=0, dur=0, deleted_all=1 WHERE id=?1").bind(id).run();
    if (msg.media_id > 0) await env.DB.prepare("DELETE FROM chat_media WHERE id=?1 AND room=?2").bind(msg.media_id, room).run();
  }
  return json({ ok: true, id, scope });
}
