// API Streak (api streak) khusus dari OWNER.
// Owner bisa menyetel / menambah / mencabut nilai api streak, gaya api, dan label lencana untuk akun mana pun.
// Hanya owner (OWNER_USERNAME atau akun yang diangkat owner) yang lolos; semua pengguna lain ditolak server,
// jadi tombol di app hanyalah kemudahan, bukan penjaga keamanan.
//
// Nilai ini disimpan di D1 (tabel account_flame), sehingga:
//  - ikut ke HP mana pun lewat /v1/sync (grants.flame) setelah instal ulang,
//  - tampil di profil publik lewat decorate() (field "flame"),
//  - tidak bisa dipalsukan dari app (app tidak pernah mengirim nilai flame ke server).

import { json, readBody, authIngest, all, sha256 } from "./util.js";
import { isOwner } from "./admins.js";
import { pushTo } from "./push.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;

/** auto = warna mengikuti angka (oranye, biru, ungu, emas, pelangi). Lainnya = dipaksa. */
export const FLAME_STYLES = ["auto", "orange", "blue", "purple", "gold", "rainbow"];
export const FLAME_MAX = 99999;

let ready = false;
export async function ensureFlame(env) {
  if (ready) return;
  await env.DB.batch([
    env.DB.prepare("CREATE TABLE IF NOT EXISTS account_flame (username_lc TEXT PRIMARY KEY, value INTEGER NOT NULL DEFAULT 0, style TEXT NOT NULL DEFAULT 'auto', label TEXT NOT NULL DEFAULT '', set_by TEXT, updated INTEGER NOT NULL DEFAULT 0, ver INTEGER NOT NULL DEFAULT 0)"),
    env.DB.prepare("CREATE TABLE IF NOT EXISTS account_flame_log (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, by_lc TEXT NOT NULL, to_lc TEXT NOT NULL, old_value INTEGER NOT NULL, new_value INTEGER NOT NULL, style TEXT NOT NULL, label TEXT NOT NULL)"),
  ]);
  ready = true;
}

const cleanLabel = (v) => String(v == null ? "" : v).replace(/[\u0000-\u001f\u007f<>]/g, "").trim().slice(0, 16);
const has = (v) => v !== undefined && v !== null && v !== "";

/** Peta username_lc -> {v, s, l, ver}. Hanya akun yang nilainya > 0 (api padam = tidak ada). */
export async function flameMap(env, lcs) {
  const map = {};
  const uniq = [...new Set(lcs)];
  if (!uniq.length) return map;
  try {
    await ensureFlame(env);
    for (let i = 0; i < uniq.length; i += 50) {
      const part = uniq.slice(i, i + 50);
      const rows = await all(env, `SELECT * FROM account_flame WHERE value > 0 AND username_lc IN (${part.map(() => "?").join(",")})`, ...part);
      for (const r of rows) map[r.username_lc] = { v: r.value | 0, s: r.style || "auto", l: r.label || "", ver: r.ver | 0 };
    }
  } catch {}
  return map;
}

/**
 * Inti perubahan. body: { value? | delta? | clear?, style?, label? }.
 * value = nilai mutlak, delta = tambah/kurang, clear = cabut total.
 */
export async function applyFlame(env, byLc, toLc, body) {
  const acc = (await all(env, "SELECT username FROM accounts WHERE username_lc=?", toLc))[0];
  if (!acc) return { status: 404, error: "Pengguna tidak ditemukan" };
  await ensureFlame(env);
  const cur = (await all(env, "SELECT * FROM account_flame WHERE username_lc=?", toLc))[0] || { value: 0, style: "auto", label: "", ver: 0 };

  let value = cur.value | 0;
  let style = FLAME_STYLES.includes(cur.style) ? cur.style : "auto";
  let label = cur.label || "";
  if (body.clear === true) {
    value = 0; style = "auto"; label = "";
  } else {
    if (has(body.value) && Number.isFinite(Number(body.value))) value = Math.trunc(Number(body.value));
    else if (has(body.delta) && Number.isFinite(Number(body.delta))) value += Math.trunc(Number(body.delta));
    if (typeof body.style === "string") {
      if (!FLAME_STYLES.includes(body.style)) return { status: 400, error: "Gaya api tidak dikenal" };
      style = body.style;
    }
    if (typeof body.label === "string") label = cleanLabel(body.label);
  }
  value = Math.max(0, Math.min(FLAME_MAX, value));

  const now = Date.now();
  const ver = (cur.ver | 0) + 1;
  await env.DB.batch([
    env.DB.prepare(
      "INSERT INTO account_flame (username_lc, value, style, label, set_by, updated, ver) VALUES (?1,?2,?3,?4,?5,?6,?7) ON CONFLICT(username_lc) DO UPDATE SET value=?2, style=?3, label=?4, set_by=?5, updated=?6, ver=?7"
    ).bind(toLc, value, style, label, byLc, now, ver),
    env.DB.prepare("INSERT INTO account_flame_log (ts, by_lc, to_lc, old_value, new_value, style, label) VALUES (?1,?2,?3,?4,?5,?6,?7)")
      .bind(now, byLc, toLc, cur.value | 0, value, style, label),
  ]);
  return { ok: true, flame: value > 0 ? { v: value, s: style, l: label, ver } : null, username: acc.username };
}

/** POST /v1/owner/flame {u,s,to,value|delta|clear,style,label} — dari app (akun owner). Real-time: target dibangunkan lewat push. */
export async function ownerFlameSet(request, env, ctx) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 2000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return json({ error: "bad request" }, 400);
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  if (row.banned) return json({ error: "banned" }, 403);
  if (!(await isOwner(env, lc))) return json({ error: "Hanya owner yang bisa mengatur API Streak" }, 403);

  const to = String(b.to || "").toLowerCase().replace(/^@/, "");
  if (!USERNAME_RE.test(to)) return json({ error: "bad target" }, 400);
  const r = await applyFlame(env, lc, to, b);
  if (r.error) return json({ error: r.error }, r.status || 400);
  if (ctx && ctx.waitUntil) ctx.waitUntil(pushTo(env, to));
  return json({ ok: true, username: r.username, flame: r.flame });
}

/** POST /admin/api/flame {username,value|delta|clear,style,label} — dari panel admin web; sudah lolos authAdmin, di sini hanya owner. */
export async function adminFlameSet(request, env, who, ctx) {
  let b;
  try { b = await readBody(request, 2000); } catch { return json({ error: "bad request" }, 400); }
  const to = String((b && b.username) || "").toLowerCase().replace(/^@/, "");
  if (!USERNAME_RE.test(to)) return json({ error: "bad target" }, 400);
  const r = await applyFlame(env, String(who.username || "owner").toLowerCase(), to, b);
  if (r.error) return json({ error: r.error }, r.status || 400);
  if (ctx && ctx.waitUntil) ctx.waitUntil(pushTo(env, to));
  return json({ ok: true, username: r.username, flame: r.flame });
}
