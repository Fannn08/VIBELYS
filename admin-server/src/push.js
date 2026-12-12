// Push instan lewat Firebase Cloud Messaging (FCM HTTP v1), dikirim langsung dari Worker ini.
// Isi push SENGAJA kosong ({t:"sync"}): hanya membangunkan app, lalu app mengambil data asli lewat /v1/sync (alerts).
// Jadi tidak ada isi pesan yang lewat Google, dan logika notifikasi (nama kontak, deep link, anti-ganda) tetap satu jalur.
//
// Butuh secret FIREBASE_SERVICE_ACCOUNT (isi JSON service account Firebase). Kalau kosong, semua fungsi di sini diam saja
// dan app tetap memakai jalur lama (sinkron saat app terbuka + WorkManager tiap 15 menit).

import { json, readBody, authIngest, all, sha256 } from "./util.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const TOKEN_RE = /^[A-Za-z0-9_:.\-]{40,4096}$/;
const MAX_TOKENS_PER_USER = 5;

let ready = false;
async function ensureTable(env) {
  if (ready) return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS push_tokens (token TEXT PRIMARY KEY, username_lc TEXT NOT NULL, ts INTEGER NOT NULL)").run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_push_user ON push_tokens(username_lc)").run();
  ready = true;
}

/** POST /v1/push/register {u,s,token} -> simpan token FCM milik akun ini. Satu token hanya milik satu akun (akun terakhir yang login di HP itu). */
export async function pushRegister(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 6000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s) || !TOKEN_RE.test(String(b.token || ""))) {
    return json({ error: "bad request" }, 400);
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  if (row.banned) return json({ error: "banned" }, 403);
  await ensureTable(env);
  await env.DB.prepare("INSERT INTO push_tokens (token, username_lc, ts) VALUES (?1,?2,?3) ON CONFLICT(token) DO UPDATE SET username_lc=?2, ts=?3")
    .bind(b.token, lc, Date.now()).run();
  // Batasi token per akun (HP lama yang sudah tidak dipakai).
  await env.DB.prepare(
    "DELETE FROM push_tokens WHERE username_lc=?1 AND token NOT IN (SELECT token FROM push_tokens WHERE username_lc=?1 ORDER BY ts DESC LIMIT ?2)"
  ).bind(lc, MAX_TOKENS_PER_USER).run();
  return json({ ok: true, enabled: !!env.FIREBASE_SERVICE_ACCOUNT });
}

/** POST /v1/push/unregister {u,s,token} -> hapus token (saat keluar akun). */
export async function pushUnregister(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 6000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s) || !TOKEN_RE.test(String(b.token || ""))) {
    return json({ error: "bad request" }, 400);
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  await ensureTable(env);
  await env.DB.prepare("DELETE FROM push_tokens WHERE token=?1 AND username_lc=?2").bind(b.token, lc).run();
  return json({ ok: true });
}

// ---------- OAuth service account -> access token (di-cache selama Worker hidup) ----------
let cached = { token: "", exp: 0 };

const b64u = (buf) => {
  let s = "";
  for (const x of new Uint8Array(buf)) s += String.fromCharCode(x);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
};
const b64uJson = (o) => b64u(new TextEncoder().encode(JSON.stringify(o)));

function serviceAccount(env) {
  try { const sa = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT || ""); return sa && sa.private_key && sa.client_email && sa.project_id ? sa : null; } catch { return null; }
}

async function accessToken(sa) {
  if (cached.token && Date.now() < cached.exp - 60000) return cached.token;
  const now = Math.floor(Date.now() / 1000);
  const head = b64uJson({ alg: "RS256", typ: "JWT" });
  const claim = b64uJson({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  });
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(head + "." + claim));
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    body: "grant_type=" + encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer") + "&assertion=" + head + "." + claim + "." + b64u(sig),
  });
  const j = await r.json().catch(() => ({}));
  if (!j.access_token) throw new Error("fcm oauth: " + (j.error_description || j.error || r.status));
  cached = { token: j.access_token, exp: Date.now() + (Number(j.expires_in) || 3600) * 1000 };
  return cached.token;
}

/**
 * Bangunkan semua HP milik [lc] supaya langsung sinkron (pesan baru / permintaan teman / pertemanan diterima).
 * Tidak pernah melempar error: kegagalan push tidak boleh menggagalkan kirim pesan. Panggil lewat ctx.waitUntil().
 */
export async function pushTo(env, lc) {
  try {
    const sa = serviceAccount(env);
    if (!sa) return;
    await ensureTable(env);
    const rows = await all(env, "SELECT token FROM push_tokens WHERE username_lc=?", lc);
    if (!rows.length) return;
    const at = await accessToken(sa);
    const url = "https://fcm.googleapis.com/v1/projects/" + encodeURIComponent(sa.project_id) + "/messages:send";
    await Promise.all(rows.map(async ({ token }) => {
      const r = await fetch(url, {
        method: "POST",
        headers: { authorization: "Bearer " + at, "content-type": "application/json" },
        body: JSON.stringify({
          message: {
            token, data: { t: "sync" },
            // HIGH = tembus mode hemat daya (Doze). collapse_key: banyak pesan beruntun cukup satu bangunan.
            android: { priority: "HIGH", collapse_key: "vibelys_sync", ttl: "3600s" },
          },
        }),
      });
      if (r.status === 404 || r.status === 400) {
        // Token sudah tidak berlaku (app dihapus / token diganti): buang.
        const j = await r.json().catch(() => ({}));
        const code = JSON.stringify(j).toUpperCase();
        if (r.status === 404 || code.includes("UNREGISTERED") || code.includes("INVALID_ARGUMENT")) {
          await env.DB.prepare("DELETE FROM push_tokens WHERE token=?").bind(token).run();
        }
      } else if (r.status === 401) {
        cached = { token: "", exp: 0 };
      }
    }));
  } catch {}
}
