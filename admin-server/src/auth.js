// Masuk lewat server: membuktikan username + password di HP mana pun (mis. setelah instal ulang / HP baru).
// App tidak pernah mengirim password. Yang dikirim adalah "rahasia sinkron" (PBKDF2 dari username + password),
// sama seperti yang dipakai /v1/sync. Server hanya membandingkan SHA-256-nya dengan yang tersimpan.

import { json, readBody, authIngest, all, sha256 } from "./util.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const MAX_FAILS = 10;
const WINDOW_MS = 10 * 60 * 1000;

/** POST /v1/auth/login {u,s} -> {ok, status: ok|wrong|not_found|locked, username?} */
export async function authLogin(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 2000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return json({ error: "bad request" }, 400);
  }
  const lc = b.u.toLowerCase();
  const now = Date.now();
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS login_fails (username_lc TEXT NOT NULL, ts INTEGER NOT NULL)").run();

  const fails = (await all(env, "SELECT COUNT(*) AS n FROM login_fails WHERE username_lc=? AND ts>?", lc, now - WINDOW_MS))[0];
  if (fails && fails.n >= MAX_FAILS) return json({ ok: true, status: "locked" });

  const row = (await all(env, "SELECT username, secret_hash FROM accounts WHERE username_lc=?", lc))[0];
  if (!row) return json({ ok: true, status: "not_found" });

  if (!row.secret_hash || row.secret_hash !== (await sha256(b.s))) {
    await env.DB.prepare("INSERT INTO login_fails (username_lc, ts) VALUES (?1, ?2)").bind(lc, now).run();
    await env.DB.prepare("DELETE FROM login_fails WHERE ts < ?1").bind(now - 24 * 3600 * 1000).run();
    return json({ ok: true, status: "wrong" });
  }
  await env.DB.prepare("DELETE FROM login_fails WHERE username_lc=?1").bind(lc).run();
  // Akun yang diblokir tetap boleh masuk: layar blokir tampil lewat /v1/sync.
  return json({ ok: true, status: "ok", username: row.username });
}
