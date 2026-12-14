// Login panel admin berbasis username + hak akses bertingkat.
// OWNER (pemilik tertinggi) = username di secret OWNER_USERNAME, atau akun yang diangkat owner lain lewat tab "Akses".
// Hanya owner yang bisa menambah, mengubah, atau mencabut admin/staf. Admin key lama (ADMIN_TOKEN) tetap berlaku
// sebagai kunci darurat milik owner, tapi tidak perlu dibagikan ke siapa pun.

import { json, readBody, all, sha256, safeEqual } from "./util.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SESSION_TTL = 30 * 24 * 3600 * 1000;
const MAX_FAILS = 5;
const FAIL_WINDOW = 10 * 60 * 1000;

/** Daftar hak akses. view = melihat beranda & daftar pengguna (selalu ada untuk semua admin). */
export const PERMS = ["users", "ban", "delete", "recover", "notify", "stats"];
export const ROLE_DEFAULTS = {
  admin: ["users", "ban", "recover", "notify", "stats"],
  staff: ["users", "notify"],
};

async function ensure(env) {
  await env.DB.batch([
    env.DB.prepare("CREATE TABLE IF NOT EXISTS admin_roles (username_lc TEXT PRIMARY KEY, role TEXT NOT NULL, perms TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1, pin_hash TEXT, added_by TEXT, created TEXT NOT NULL)"),
    env.DB.prepare("CREATE TABLE IF NOT EXISTS admin_sessions (token_hash TEXT PRIMARY KEY, username_lc TEXT NOT NULL, created INTEGER NOT NULL, expires INTEGER NOT NULL)"),
    env.DB.prepare("CREATE TABLE IF NOT EXISTS admin_fails (username_lc TEXT NOT NULL, ts INTEGER NOT NULL)"),
  ]);
}

const csv = (s) => (s ? String(s).split(",").filter(Boolean) : []);
const envOwner = (env) => String(env.OWNER_USERNAME || "").trim().toLowerCase().replace(/^@/, "");
const cleanPerms = (a) => [...new Set((Array.isArray(a) ? a : []).filter((p) => PERMS.includes(p)))];

function randToken() {
  const a = new Uint8Array(32); crypto.getRandomValues(a);
  return Array.from(a, (x) => x.toString(16).padStart(2, "0")).join("");
}

/** Peran efektif sebuah username: {role, perms} atau null kalau bukan admin. */
export async function roleOf(env, lc) {
  await ensure(env);
  if (lc && lc === envOwner(env)) return { role: "owner", perms: PERMS.slice(), env: true };
  const r = (await all(env, "SELECT * FROM admin_roles WHERE username_lc=?", lc))[0];
  if (!r || !r.active) return null;
  if (r.role === "owner") return { role: "owner", perms: PERMS.slice() };
  return { role: r.role, perms: cleanPerms(csv(r.perms)) };
}

export async function isOwner(env, lc) {
  const r = await roleOf(env, String(lc || "").toLowerCase());
  return !!(r && r.role === "owner");
}

/** Dari header Authorization: Bearer <session> atau Bearer <ADMIN_TOKEN>. Mengembalikan {username, role, perms} atau null. */
export async function authAdmin(request, env) {
  const t = (request.headers.get("authorization") || "").replace(/^Bearer\s+/i, "").trim();
  if (!t) return null;
  if (env.ADMIN_TOKEN && safeEqual(t, env.ADMIN_TOKEN)) {
    return { username: envOwner(env) || "owner", role: "owner", perms: PERMS.slice(), legacy: true };
  }
  await ensure(env);
  const s = (await all(env, "SELECT * FROM admin_sessions WHERE token_hash=?", await sha256(t)))[0];
  if (!s || s.expires < Date.now()) return null;
  const role = await roleOf(env, s.username_lc);
  if (!role) return null;
  return { username: s.username_lc, ...role };
}

export const can = (who, perm) => !!who && (who.role === "owner" || who.perms.includes(perm));

/** Akun owner tidak boleh diubah oleh non-owner. */
export async function protectedTarget(env, who, lc) {
  if (who.role === "owner") return false;
  const r = await roleOf(env, lc);
  return !!(r && (r.role === "owner" || r.role === "admin"));
}

/** POST /admin/api/login {username, pin?, key?} (publik; hasilnya token sesi). */
export async function adminLogin(request, env) {
  let b;
  try { b = await readBody(request, 1000); } catch { return json({ error: "bad request" }, 400); }
  await ensure(env);
  const now = Date.now();
  const key = typeof b.key === "string" ? b.key.trim() : "";
  let lc = String(b.username || "").trim().toLowerCase().replace(/^@/, "");

  let who = null;
  if (key) {
    // Kunci darurat milik owner: tetap bisa masuk walau username belum diatur.
    if (!env.ADMIN_TOKEN || !safeEqual(key, env.ADMIN_TOKEN)) return json({ error: "Kunci admin salah" }, 401);
    if (!lc) lc = envOwner(env) || "owner";
    who = { role: "owner", perms: PERMS.slice() };
  } else {
    if (!USERNAME_RE.test(lc)) return json({ error: "Username tidak valid" }, 400);
    const fails = (await all(env, "SELECT COUNT(*) AS n FROM admin_fails WHERE username_lc=? AND ts>?", lc, now - FAIL_WINDOW))[0];
    if (fails && fails.n >= MAX_FAILS) return json({ error: "Terlalu banyak percobaan. Coba lagi 10 menit lagi." }, 429);
    const acc = (await all(env, "SELECT banned FROM accounts WHERE username_lc=?", lc))[0];
    const role = acc && !acc.banned ? await roleOf(env, lc) : null;
    if (!role) {
      await env.DB.prepare("INSERT INTO admin_fails (username_lc, ts) VALUES (?1,?2)").bind(lc, now).run();
      return json({ error: "Username ini tidak punya akses admin" }, 403);
    }
    const row = (await all(env, "SELECT pin_hash FROM admin_roles WHERE username_lc=?", lc))[0];
    if (row && row.pin_hash) {
      const pin = String(b.pin || "");
      if (!pin) return json({ error: "pin_required" }, 401);
      if (!safeEqual(row.pin_hash, await sha256("pin:" + lc + ":" + pin))) {
        await env.DB.prepare("INSERT INTO admin_fails (username_lc, ts) VALUES (?1,?2)").bind(lc, now).run();
        return json({ error: "PIN salah" }, 401);
      }
    }
    who = role;
  }
  await env.DB.prepare("DELETE FROM admin_fails WHERE ts<?").bind(now - FAIL_WINDOW).run();
  const token = randToken();
  await env.DB.prepare("INSERT INTO admin_sessions (token_hash, username_lc, created, expires) VALUES (?1,?2,?3,?4)").bind(await sha256(token), lc, now, now + SESSION_TTL).run();
  await env.DB.prepare("DELETE FROM admin_sessions WHERE expires<?").bind(now).run();
  return json({ ok: true, token, username: lc, role: who.role, perms: who.perms });
}

export async function adminMe(who) {
  return json({ ok: true, username: who.username, role: who.role, perms: who.perms, legacy: !!who.legacy });
}

export async function adminLogout(request, env) {
  const t = (request.headers.get("authorization") || "").replace(/^Bearer\s+/i, "").trim();
  if (t) { await ensure(env); await env.DB.prepare("DELETE FROM admin_sessions WHERE token_hash=?").bind(await sha256(t)).run(); }
  return json({ ok: true });
}

/** GET /admin/api/admins (owner). */
export async function adminList(env) {
  await ensure(env);
  const rows = await all(env, "SELECT username_lc, role, perms, active, pin_hash, added_by, created FROM admin_roles ORDER BY created");
  const list = rows.map((r) => ({
    username: r.username_lc, role: r.role, perms: r.role === "owner" ? PERMS.slice() : cleanPerms(csv(r.perms)),
    active: !!r.active, has_pin: !!r.pin_hash, added_by: r.added_by, created: r.created,
  }));
  const eo = envOwner(env);
  if (eo && !list.some((x) => x.username === eo)) list.unshift({ username: eo, role: "owner", perms: PERMS.slice(), active: true, has_pin: false, added_by: "(sistem)", created: "", env: true });
  else if (eo) list.forEach((x) => { if (x.username === eo) x.env = true; });
  return { admins: list, all_perms: PERMS, defaults: ROLE_DEFAULTS };
}

/** POST /admin/api/admins {username, role: owner|admin|staff, perms?, active?, pin?} (owner). */
export async function adminUpsert(request, env, who) {
  let b;
  try { b = await readBody(request, 1500); } catch { return json({ error: "bad request" }, 400); }
  await ensure(env);
  const lc = String(b.username || "").trim().toLowerCase().replace(/^@/, "");
  if (!USERNAME_RE.test(lc)) return json({ error: "Username tidak valid" }, 400);
  const acc = (await all(env, "SELECT username FROM accounts WHERE username_lc=?", lc))[0];
  if (!acc) return json({ error: "Akun belum terdaftar. Minta dia membuka app VIBELYS dulu." }, 404);
  const eo = envOwner(env);
  const cur = (await all(env, "SELECT * FROM admin_roles WHERE username_lc=?", lc))[0];
  const role = ["owner", "admin", "staff"].includes(b.role) ? b.role : (cur ? cur.role : "staff");
  if (lc === eo && role !== "owner") return json({ error: "Owner utama tidak bisa diturunkan" }, 400);
  const perms = "perms" in b ? cleanPerms(b.perms) : (cur ? csv(cur.perms) : ROLE_DEFAULTS[role] || []);
  const active = "active" in b ? (b.active ? 1 : 0) : (cur ? cur.active : 1);
  let pin = cur ? cur.pin_hash : null;
  if ("pin" in b) {
    const p = String(b.pin || "");
    if (p && !/^[0-9]{4,12}$/.test(p)) return json({ error: "PIN harus 4-12 angka" }, 400);
    pin = p ? await sha256("pin:" + lc + ":" + p) : null;
  }
  await env.DB.prepare(
    "INSERT INTO admin_roles (username_lc, role, perms, active, pin_hash, added_by, created) VALUES (?1,?2,?3,?4,?5,?6,?7) ON CONFLICT(username_lc) DO UPDATE SET role=?2, perms=?3, active=?4, pin_hash=?5"
  ).bind(lc, role, perms.join(","), active, pin, who.username, new Date().toISOString()).run();
  if (!active || role === "staff" || b.revoke_sessions) await env.DB.prepare("DELETE FROM admin_sessions WHERE username_lc=?").bind(lc).run();
  return json({ ok: true });
}

/** POST /admin/api/admins/delete {username} (owner). */
export async function adminRemove(request, env) {
  let b;
  try { b = await readBody(request, 500); } catch { return json({ error: "bad request" }, 400); }
  await ensure(env);
  const lc = String(b.username || "").trim().toLowerCase().replace(/^@/, "");
  if (lc === envOwner(env)) return json({ error: "Owner utama tidak bisa dihapus" }, 400);
  await env.DB.batch([
    env.DB.prepare("DELETE FROM admin_roles WHERE username_lc=?").bind(lc),
    env.DB.prepare("DELETE FROM admin_sessions WHERE username_lc=?").bind(lc),
  ]);
  return json({ ok: true });
}
