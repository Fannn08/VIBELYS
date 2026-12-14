// Pemulihan profil milik sendiri: setelah instal ulang / HP baru, app mengambil kembali bio, sampul pilihan, lagu favorit,
// pin badge, efek yang dipilih, dan pengaturan privasi. Foto profil & sampul diunduh dari endpoint publik yang sudah ada.

import { json, readBody, authIngest, all, sha256 } from "./util.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;

async function ver(env, sql, lc) {
  try { const r = (await all(env, sql, lc))[0]; return r ? Number(r.ver) || 0 : 0; } catch { return 0; }
}

/** POST /v1/profile/mine {u,s} -> {own, avatar_ver, banner_ver, banner_video_ver}. Hanya untuk pemilik akun. */
export async function profileMine(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 2000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return json({ error: "bad request" }, 400);
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);

  let own = null;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_own (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL)").run();
    const r = (await all(env, "SELECT data FROM account_own WHERE username_lc=?", lc))[0];
    if (r) own = JSON.parse(r.data);
  } catch {}
  return json({
    ok: true, own,
    avatar_ver: await ver(env, "SELECT ver FROM account_avatar WHERE username_lc=?", lc),
    banner_ver: await ver(env, "SELECT ver FROM account_banner WHERE username_lc=?", lc),
    banner_video_ver: await ver(env, "SELECT ver FROM account_banner_vmeta WHERE username_lc=?", lc),
  });
}
