// Data untuk notifikasi sosial di app (dikirim lewat /v1/sync, app yang memutuskan apa yang baru):
//  1. Pesan baru (teks, foto, pesan suara)      -> chat_unread
//  2. Permintaan pertemanan diterima             -> friend_accepted
//  3. Streak chat hampir putus / naik            -> streaks
// (Hadiah dari owner dideteksi di app dari perubahan hak; permintaan pertemanan sudah ada sejak dulu.)
// Semua kueri dibungkus try/catch: tabel chat/teman dibuat Worker saat dipakai pertama kali, jadi bisa saja belum ada.

import { all } from "./util.js";

const TZ_OFFSET_MS = 7 * 3600 * 1000; // WIB, sama dengan chat.js
const dayKey = (ms) => new Date(ms + TZ_OFFSET_MS).toISOString().slice(0, 10);
const prevDay = (day) => new Date(Date.parse(day + "T00:00:00Z") - 86400000).toISOString().slice(0, 10);
const MAX_PEOPLE = 15;
const PREVIEW_LEN = 80;
const ACCEPT_WINDOW_MS = 7 * 86400000;

function previewOf(m) {
  if (m.kind === "image") return "📷 Foto";
  if (m.kind === "voice") return "🎤 Pesan suara";
  const t = String(m.body || "").replace(/\s+/g, " ").trim();
  return t.length > PREVIEW_LEN ? t.slice(0, PREVIEW_LEN - 1) + "…" : t;
}

export async function buildAlerts(env, lc) {
  const out = { chat_unread: [], friend_accepted: [], streaks: [] };
  const now = Date.now();

  // 1. Pesan belum dibaca, dikelompokkan per pengirim.
  try {
    const rows = await all(
      env,
      `SELECT m.sender_lc AS sender, a.username AS username, COUNT(*) AS n, MAX(m.id) AS last_id
         FROM chat_msgs m
         JOIN accounts a ON a.username_lc = m.sender_lc AND a.banned=0
        WHERE m.sender_lc != ?1 AND m.read_at=0
          AND m.room IN (SELECT room FROM chat_rooms WHERE a_lc=?1 OR b_lc=?1)
        GROUP BY m.sender_lc ORDER BY last_id DESC LIMIT ${MAX_PEOPLE}`,
      lc
    );
    for (const r of rows) {
      const last = (await all(env, "SELECT kind, body FROM chat_msgs WHERE id=?", r.last_id))[0] || {};
      out.chat_unread.push({ from: r.username, count: r.n, last_id: r.last_id, preview: previewOf(last) });
    }
  } catch {}

  // 2. Teman yang baru menerima permintaan kita (ts diperbarui saat diterima).
  try {
    const since = new Date(now - ACCEPT_WINDOW_MS).toISOString();
    const rows = await all(
      env,
      `SELECT ac.username AS username, f.ts AS ts FROM friends f JOIN accounts ac ON ac.username_lc=f.b_lc
        WHERE f.a_lc=?1 AND f.status='accepted' AND f.ts >= ?2 AND ac.banned=0 ORDER BY f.ts DESC LIMIT ${MAX_PEOPLE}`,
      lc, since
    );
    out.friend_accepted = rows.map((r) => ({ username: r.username, ts: r.ts }));
  } catch {}

  // 3. Streak chat: yang masih hidup, apakah hari ini sudah selesai, dan angkanya (untuk "hampir putus" dan tonggak).
  try {
    const today = dayKey(now);
    const rows = await all(env, "SELECT * FROM chat_rooms WHERE (a_lc=?1 OR b_lc=?1) AND streak > 0 AND streak_day >= ?2", lc, prevDay(today));
    for (const r of rows) {
      const other = r.a_lc === lc ? r.b_lc : r.a_lc;
      const acc = (await all(env, "SELECT username FROM accounts WHERE username_lc=? AND banned=0", other))[0];
      if (!acc) continue;
      const mine = r.a_lc === lc ? r.a_day : r.b_day;
      out.streaks.push({
        with: acc.username, count: r.streak, day: today,
        done_today: r.streak_day === today, me_today: mine === today,
      });
    }
  } catch {}
  return out;
}
