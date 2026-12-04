// Chat antar teman (gaya WhatsApp): kirim pesan, centang terkirim/sampai/dibaca, dan streak chat ala TikTok.
// Hanya dua orang yang sudah berteman (status 'accepted') yang bisa saling kirim pesan.
// Streak: naik 1 setiap hari (zona WIB) kalau KEDUA pihak sama-sama mengirim minimal 1 pesan hari itu.
// Kalau ada hari yang terlewat, streak kembali ke 0.

import { json, readBody, authIngest, all, sha256 } from "./util.js";
import { decorate } from "./accounts.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const csv = (s) => (s ? String(s).split(",").filter(Boolean) : []);
const TZ_OFFSET_MS = 7 * 3600 * 1000; // WIB
const MAX_TEXT = 1000;
const SEND_LIMIT_PER_MIN = 30;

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
  ready = true;
}

async function me(request, env) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, 6000); } catch { return { err: json({ error: "bad request" }, 400) }; }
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

const msgOut = (m, viewer) => ({
  id: m.id, mine: m.sender_lc === viewer, text: m.body, ts: m.ts,
  delivered: m.delivered_at > 0, read: m.read_at > 0,
});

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
       SELECT room, MAX(id) AS mid FROM chat_msgs WHERE room IN (SELECT room FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1) GROUP BY room
     ) t ON t.mid = msg.id`, m.lc
  );
  const unreadRows = await all(
    env,
    "SELECT room, COUNT(*) AS n FROM chat_msgs WHERE sender_lc != ?1 AND read_at=0 AND room IN (SELECT room FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1) GROUP BY room", m.lc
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
  const rows = after > 0
    ? await all(env, "SELECT * FROM chat_msgs WHERE room=?1 AND id>?2 ORDER BY id LIMIT 100", room, after)
    : (await all(env, "SELECT * FROM chat_msgs WHERE room=?1 ORDER BY id DESC LIMIT 80", room)).reverse();
  const receipts = (await all(
    env, "SELECT id, delivered_at, read_at FROM chat_msgs WHERE room=?1 AND sender_lc=?2 ORDER BY id DESC LIMIT 80", room, m.lc
  )).map((r) => ({ id: r.id, delivered: r.delivered_at > 0, read: r.read_at > 0 }));

  const peer = card(target);
  await decorate(env, [peer]);
  const rr = (await all(env, "SELECT * FROM chat_rooms WHERE room=?", room))[0];
  return json({ ok: true, messages: rows.map((x) => msgOut(x, m.lc)), receipts, peer, streak: streakView(rr, m.lc, now) });
}

/** POST /v1/chat/send {u,s,to,text} -> simpan pesan, perbarui streak. */
export async function chatSend(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const to = String(m.b.to || "").toLowerCase();
  if (!USERNAME_RE.test(to) || to === m.lc) return json({ error: "bad target" }, 400);
  const text = String(m.b.text || "").replace(/\r\n/g, "\n").trim().slice(0, MAX_TEXT);
  if (!text) return json({ error: "empty" }, 400);
  if (!(await areFriends(env, m.lc, to))) return json({ error: "not friends" }, 403);
  const target = (await all(env, "SELECT username_lc FROM accounts WHERE username_lc=? AND banned=0", to))[0];
  if (!target) return json({ error: "not found" }, 404);

  const now = Date.now();
  const recent = (await all(env, "SELECT COUNT(*) AS n FROM chat_msgs WHERE sender_lc=?1 AND ts>?2", m.lc, now - 60000))[0];
  if (recent && recent.n >= SEND_LIMIT_PER_MIN) return json({ error: "too fast" }, 429);

  const room = roomOf(m.lc, to);
  const a = m.lc < to ? m.lc : to, b = m.lc < to ? to : m.lc;
  const ins = await env.DB.prepare("INSERT INTO chat_msgs (room, sender_lc, body, ts) VALUES (?1,?2,?3,?4)").bind(room, m.lc, text, now).run();
  const id = ins.meta && ins.meta.last_row_id;
  const rr = await bumpStreak(env, room, a, b, m.lc, now);
  return json({
    ok: true,
    message: { id, mine: true, text, ts: now, delivered: false, read: false },
    streak: streakView(rr, m.lc, now),
  });
}
