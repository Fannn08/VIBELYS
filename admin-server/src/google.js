// Masuk dengan Google untuk VIBELYS (satu-satunya cara masuk): tanpa username dan password.
//
// Alurnya sama dengan yang dipakai app (Custom Tab + penyerahan kode):
//   1. app membuka  GET /v1/auth/google/start?state=..&challenge=..   -> diteruskan ke Google
//   2. Google kembali ke GET /v1/auth/google/callback?code=..&state=.. -> server menukar kode, menyimpan "serah-terima" 2 menit,
//      lalu membuka app lewat  vibelys://auth/done?code=..&state=..
//   3. app menukar kode: POST /v1/auth/handoff {code, verifier, label} -> {user, token, created, merged, email, picture}
// "token" = rahasia 64 heks akun ini (HMAC dari AUTH_PEPPER + id akun). Sama di semua HP, jadi masuk di HP baru memberi token yang
// sama; server hanya menyimpan SHA-256-nya di accounts.secret_hash, jadi semua endpoint VIBELYS lama (teman, chat, Live Room, ...)
// yang memakai (username, rahasia) tetap bekerja tanpa diubah.
//
// Rahasia Worker (wrangler secret put): GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, AUTH_PEPPER (acak, min. 24 karakter; JANGAN diganti
// setelah dipakai, kalau tidak semua token berubah). Opsional: PUBLIC_URL (alamat Worker untuk redirect_uri bila bukan origin permintaan).

import { json, readBody, all, sha256, safeEqual } from "./util.js";
import { adminUserDelete } from "./accounts.js";

const enc = new TextEncoder();
const SCHEME = "vibelys";
const STATE_TTL = 15 * 60 * 1000;
const HANDOFF_TTL = 2 * 60 * 1000;
const BACKUP_MAX = 4 * 1024 * 1024;
const BACKUP_KEEP = 3;
const TOKEN_RE = /^[0-9a-f]{64}$/;
const APP_STATE_RE = /^[A-Za-z0-9_-]{16,128}$/;
const CHALLENGE_RE = /^[A-Za-z0-9_-]{43}$/;
const VERIFIER_RE = /^[A-Za-z0-9._~-]{43,128}$/;
const SAFE_ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
const RESERVED = new Set(["admin", "administrator", "vibelys", "zann", "zannmusic", "owner", "support", "help", "moderator", "mod", "official", "system", "server", "root", "null", "undefined", "everyone", "here", "staff", "team"]);

export const googleConfigured = (env) => !!(env.GOOGLE_CLIENT_ID && env.GOOGLE_CLIENT_SECRET && String(env.AUTH_PEPPER || "").length >= 24);

const b64u = (bytes) => btoa(String.fromCharCode(...new Uint8Array(bytes))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
function unb64u(s) {
  const t = String(s).replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(t + "=".repeat((4 - (t.length % 4)) % 4));
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
const randomHex = (n) => hex(crypto.getRandomValues(new Uint8Array(n)));

async function hmacHex(env, msg) {
  const key = await crypto.subtle.importKey("raw", enc.encode(env.AUTH_PEPPER), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return hex(await crypto.subtle.sign("HMAC", key, enc.encode(msg)));
}

const notConfigured = () => json({ error: "not_configured" }, 503);
const bad = () => json({ error: "bad_request" }, 400);
const unauthorized = () => json({ error: "unauthorized" }, 401);

const readyDbs = new WeakSet();
async function ensure(env) {
  if (readyDbs.has(env.DB)) return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS g_users (id TEXT PRIMARY KEY, sub TEXT NOT NULL UNIQUE, name TEXT NOT NULL DEFAULT '', email TEXT, picture TEXT, created INTEGER NOT NULL, username_lc TEXT, token_hash TEXT NOT NULL DEFAULT '')").run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_g_users_token ON g_users(token_hash)").run();
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS g_handoff (code_hash TEXT PRIMARY KEY, sub TEXT NOT NULL, email TEXT, email_verified INTEGER NOT NULL DEFAULT 0, name TEXT, picture TEXT, challenge TEXT NOT NULL, exp INTEGER NOT NULL)").run();
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_email (username_lc TEXT PRIMARY KEY, email TEXT NOT NULL, verified INTEGER NOT NULL DEFAULT 0)").run();
  readyDbs.add(env.DB);
}

const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

/** Halaman kecil yang membuka app (Custom Tab tidak selalu mau mengikuti redirect 302 ke skema khusus). */
function openAppPage(query) {
  const url = `${SCHEME}://auth/done?${query}`;
  const html = `<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="dark light"><title>VIBELYS</title><style>body{margin:0;min-height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:18px;font:16px system-ui,sans-serif;background:#100f0b;color:#f4efe2}a{padding:14px 28px;border-radius:999px;background:#d9b45a;color:#100f0b;text-decoration:none;font-weight:700}</style></head><body><p>Membuka VIBELYS\u2026</p><a href="${esc(url)}">Buka VIBELYS</a><script>location.replace(${JSON.stringify(url).replace(/</g, "\\u003c")});</script></body></html>`;
  return new Response(html, {
    status: 200,
    headers: {
      "content-type": "text/html; charset=utf-8",
      "cache-control": "no-store",
      "referrer-policy": "no-referrer",
      "content-security-policy": "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; base-uri 'none'",
    },
  });
}

const redirectUri = (env, url) => `${String(env.PUBLIC_URL || url.origin).replace(/\/+$/, "")}/v1/auth/google/callback`;

/** GET /v1/auth/google/start */
async function googleStart(request, env, url) {
  if (!googleConfigured(env)) return notConfigured();
  const state = url.searchParams.get("state") || "";
  const challenge = url.searchParams.get("challenge") || "";
  if (!APP_STATE_RE.test(state) || !CHALLENGE_RE.test(challenge)) return bad();
  const blob = b64u(enc.encode(JSON.stringify({ s: state, c: challenge, t: Date.now() })));
  const sig = (await hmacHex(env, "st:" + blob)).slice(0, 32);
  const q = new URLSearchParams({
    client_id: env.GOOGLE_CLIENT_ID,
    redirect_uri: redirectUri(env, url),
    response_type: "code",
    scope: "openid email profile",
    state: `${blob}.${sig}`,
    prompt: "select_account",
  });
  return new Response(null, { status: 302, headers: { location: `https://accounts.google.com/o/oauth2/v2/auth?${q}`, "cache-control": "no-store", "referrer-policy": "no-referrer" } });
}

function decodeIdToken(idToken, env) {
  const parts = String(idToken || "").split(".");
  if (parts.length !== 3) return null;
  let p;
  try { p = JSON.parse(new TextDecoder().decode(unb64u(parts[1]))); } catch { return null; }
  if (!p || typeof p.sub !== "string" || !p.sub) return null;
  // token ini datang langsung dari endpoint token Google lewat TLS (OIDC Core 3.1.3.7), jadi tanda tangan tidak perlu dicek ulang
  if (p.iss !== "https://accounts.google.com" && p.iss !== "accounts.google.com") return null;
  const aud = Array.isArray(p.aud) ? p.aud : [p.aud];
  if (!aud.includes(env.GOOGLE_CLIENT_ID)) return null;
  if (typeof p.exp === "number" && p.exp * 1000 < Date.now() - 60_000) return null;
  return p;
}

/** GET /v1/auth/google/callback */
async function googleCallback(request, env, url) {
  if (!googleConfigured(env)) return notConfigured();
  const raw = url.searchParams.get("state") || "";
  const [blob, sig] = raw.split(".");
  if (!blob || !sig || !safeEqual((await hmacHex(env, "st:" + blob)).slice(0, 32), sig)) return bad();
  let st;
  try { st = JSON.parse(new TextDecoder().decode(unb64u(blob))); } catch { return bad(); }
  if (!st || !APP_STATE_RE.test(st.s || "") || !CHALLENGE_RE.test(st.c || "") || !(Date.now() - st.t < STATE_TTL)) return bad();
  const back = (err) => openAppPage(`error=${encodeURIComponent(err)}&state=${encodeURIComponent(st.s)}`);

  const code = url.searchParams.get("code");
  if (url.searchParams.get("error") || !code) return back(/^[a-z_]{1,40}$/.test(url.searchParams.get("error") || "") ? url.searchParams.get("error") : "access_denied");

  let tok;
  try {
    const r = await fetch("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ code, client_id: env.GOOGLE_CLIENT_ID, client_secret: env.GOOGLE_CLIENT_SECRET, redirect_uri: redirectUri(env, url), grant_type: "authorization_code" }),
    });
    tok = await r.json();
    if (!r.ok) return back("exchange_failed");
  } catch { return back("exchange_failed"); }
  const claims = decodeIdToken(tok && tok.id_token, env);
  if (!claims) return back("exchange_failed");

  await ensure(env);
  const handoff = randomHex(24);
  await env.DB.prepare("INSERT INTO g_handoff (code_hash, sub, email, email_verified, name, picture, challenge, exp) VALUES (?1,?2,?3,?4,?5,?6,?7,?8)")
    .bind(await sha256(handoff), claims.sub, typeof claims.email === "string" ? claims.email.slice(0, 254) : null, claims.email_verified === true || claims.email_verified === "true" ? 1 : 0,
      typeof claims.name === "string" ? claims.name.slice(0, 120) : "", typeof claims.picture === "string" && claims.picture.startsWith("https://") ? claims.picture.slice(0, 500) : null, st.c, Date.now() + HANDOFF_TTL).run();
  await env.DB.prepare("DELETE FROM g_handoff WHERE exp < ?1").bind(Date.now()).run();
  return openAppPage(`code=${encodeURIComponent(handoff)}&state=${encodeURIComponent(st.s)}`);
}

const cleanName = (v) => {
  const t = String(v || "").replace(/[\u0000-\u001f\u007f\u061c\u200e\u200f\u202a-\u202e\u2066-\u2069]/g, "").trim();
  return t && [...t].length <= 30 ? t : null;
};
const nameFromGoogle = (v) => [...(cleanName(String(v || "").slice(0, 60)) || "")].slice(0, 30).join("").trim() || "Pengguna";

async function tokenFor(env, id) { return hmacHex(env, "tok:" + id); }

async function userJson(env, u) {
  let username = null;
  let effects = [];
  if (u.username_lc) {
    const row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", u.username_lc))[0];
    username = row?.username || u.username_lc;
    effects = String(row?.effects || "").split(",").filter(Boolean);
  }
  return { id: u.id, name: u.name, createdAt: u.created, google: true, username, role: "user", avatar: null, effects };
}

/** POST /v1/auth/handoff */
async function handoff(request, env) {
  if (!googleConfigured(env)) return notConfigured();
  let b;
  try { b = await readBody(request, 2000); } catch { return bad(); }
  if (!b || typeof b.code !== "string" || b.code.length > 512 || typeof b.verifier !== "string" || !VERIFIER_RE.test(b.verifier)) return bad();
  await ensure(env);
  const ch = await sha256(b.code);
  const h = (await all(env, "SELECT * FROM g_handoff WHERE code_hash=?", ch))[0];
  // dipakai sekali: dihapus dulu, baru diperiksa
  await env.DB.prepare("DELETE FROM g_handoff WHERE code_hash=?").bind(ch).run();
  if (!h || h.exp < Date.now()) return json({ error: "not_found" }, 404);
  const challenge = b64u(await crypto.subtle.digest("SHA-256", enc.encode(b.verifier)));
  if (!safeEqual(challenge, h.challenge)) return json({ error: "forbidden" }, 403);

  let u = (await all(env, "SELECT * FROM g_users WHERE sub=?", h.sub))[0];
  let created = false;
  if (!u) {
    // akun VIBELYS lama (username + password) yang emailnya sama dan sudah terverifikasi ditautkan otomatis (tepat satu yang cocok)
    let link = null;
    if (h.email && h.email_verified) {
      const m = await all(env, "SELECT e.username_lc FROM account_email e WHERE lower(e.email)=?1 AND e.verified=1 AND e.username_lc IN (SELECT username_lc FROM accounts) AND e.username_lc NOT IN (SELECT username_lc FROM g_users WHERE username_lc IS NOT NULL)", h.email.toLowerCase());
      if (m.length === 1) link = m[0].username_lc;
    }
    const id = "u_" + randomHex(12);
    const name = link ? ((await all(env, "SELECT username FROM accounts WHERE username_lc=?", link))[0]?.username || nameFromGoogle(h.name)) : nameFromGoogle(h.name);
    await env.DB.prepare("INSERT OR IGNORE INTO g_users (id, sub, name, email, picture, created, username_lc, token_hash) VALUES (?1,?2,?3,?4,?5,?6,?7,'')").bind(id, h.sub, name, h.email, h.picture, Date.now(), link).run();
    u = (await all(env, "SELECT * FROM g_users WHERE sub=?", h.sub))[0];
    created = u.id === id;
  }
  const token = await tokenFor(env, u.id);
  const th = await sha256(token);
  if (u.token_hash !== th) await env.DB.prepare("UPDATE g_users SET token_hash=?1 WHERE id=?2").bind(th, u.id).run();
  await env.DB.prepare("UPDATE g_users SET email=?1, picture=?2 WHERE id=?3").bind(h.email, h.picture, u.id).run();
  if (u.username_lc) await env.DB.prepare("UPDATE accounts SET secret_hash=?1, last_seen=?2 WHERE username_lc=?3").bind(th, new Date().toISOString(), u.username_lc).run();
  return json({ user: await userJson(env, u), token, created, merged: false, email: h.email || undefined, picture: h.picture || undefined });
}

async function authed(request, env) {
  const m = /^Bearer ([0-9a-f]{64})$/.exec(request.headers.get("authorization") || "");
  if (!m || !TOKEN_RE.test(m[1])) return null;
  await ensure(env);
  return (await all(env, "SELECT * FROM g_users WHERE token_hash=?", await sha256(m[1])))[0] || null;
}

const USERNAME_OK = /^[a-z0-9][a-z0-9_.]{1,18}[a-z0-9_]$/;
function usernameProblem(name, env) {
  if (!USERNAME_OK.test(name) || name.includes("..")) return "invalid";
  if (RESERVED.has(name) || name.startsWith("vibelys") || (env.OWNER_USERNAME && name === String(env.OWNER_USERNAME).toLowerCase())) return "reserved";
  return null;
}
const takenName = async (env, lc) => !!(await all(env, "SELECT 1 FROM accounts WHERE username_lc=?", lc))[0];

async function suggest(env, base) {
  const out = [];
  const stem = base.replace(/[._]+$/, "").slice(0, 16);
  for (let i = 0; i < 12 && out.length < 3; i++) {
    const n = stem + String(Math.floor(Math.random() * 900) + 10);
    if (!usernameProblem(n, env) && !(await takenName(env, n)) && !out.includes(n)) out.push(n);
  }
  return out;
}

/** GET /v1/usernames/{name} */
async function usernameCheck(env, name) {
  const lc = String(name || "").toLowerCase();
  const p = usernameProblem(lc, env);
  if (p === "invalid") return json({ name: lc, available: false, reason: "invalid" });
  if (p === "reserved") return json({ name: lc, available: false, reason: "reserved", suggestions: await suggest(env, lc.replace(/^vibelys/, "user")) });
  if (await takenName(env, lc)) return json({ name: lc, available: false, reason: "taken", suggestions: await suggest(env, lc) });
  return json({ name: lc, available: true });
}

/** PUT /v1/users/me/username: memilih username (sekali; nama dipakai sebagai kunci di teman, chat dan Live Room). */
async function usernameSet(request, env, u) {
  let b;
  try { b = await readBody(request, 500); } catch { return bad(); }
  const lc = String((b && b.username) || "").trim().replace(/^@/, "").toLowerCase();
  if (u.username_lc) return json({ error: "too_soon" }, 429, { "retry-after": "2592000" });
  const p = usernameProblem(lc, env);
  if (p) return json({ error: p === "reserved" ? "reserved" : "bad_request" }, p === "reserved" ? 409 : 400);
  if (await takenName(env, lc)) return json({ error: "taken" }, 409);
  const now = new Date().toISOString();
  const r = await env.DB.prepare("INSERT OR IGNORE INTO accounts (username_lc, username, secret_hash, created, last_seen) VALUES (?1,?2,?3,?4,?4)").bind(lc, lc, u.token_hash, now).run();
  if (r.meta && r.meta.changes === 0) return json({ error: "taken" }, 409);
  await env.DB.prepare("UPDATE g_users SET username_lc=?1 WHERE id=?2").bind(lc, u.id).run();
  return json(await userJson(env, { ...u, username_lc: lc }));
}

/** DELETE /v1/users/me */
async function deleteMe(env, u) {
  if (u.username_lc) {
    await adminUserDelete(new Request("http://x/", { method: "POST", body: JSON.stringify({ username: u.username_lc }) }), env);
    for (const t of ["account_email", "account_pub", "account_own", "account_tags"]) {
      try { await env.DB.prepare(`DELETE FROM ${t} WHERE username_lc=?`).bind(u.username_lc).run(); } catch {}
    }
  }
  if (env.APK) {
    const l = await env.APK.list({ prefix: `backup/${u.id}/` });
    for (const o of l.objects) await env.APK.delete(o.key);
  }
  await env.DB.prepare("DELETE FROM g_users WHERE id=?").bind(u.id).run();
  return json({ ok: true });
}

/* ---------------- cadangan awan (R2, binding APK) ---------------- */

async function backupList(env, u) {
  if (!env.APK) return notConfigured();
  const l = await env.APK.list({ prefix: `backup/${u.id}/`, include: ["customMetadata"] });
  const backups = l.objects.map((o) => {
    const id = o.key.slice(o.key.lastIndexOf("/") + 1);
    return { id, at: Number(id.split("-")[0]) || 0, size: o.size, sha256: (o.customMetadata && o.customMetadata.sha256) || undefined };
  }).sort((a, b) => b.at - a.at);
  return json({ backups });
}

async function backupPut(request, env, u) {
  if (!env.APK) return notConfigured();
  const len = Number(request.headers.get("content-length") || 0);
  if (len > BACKUP_MAX) return json({ error: "too_large" }, 413);
  const buf = await request.arrayBuffer();
  if (buf.byteLength > BACKUP_MAX) return json({ error: "too_large" }, 413);
  if (buf.byteLength === 0) return bad();
  const sha = hex(await crypto.subtle.digest("SHA-256", buf));
  const want = (request.headers.get("x-backup-sha256") || "").toLowerCase();
  if (want && want !== sha) return bad();
  const at = Date.now();
  const id = `${at}-${randomHex(3)}`;
  await env.APK.put(`backup/${u.id}/${id}`, buf, { httpMetadata: { contentType: "application/gzip" }, customMetadata: { sha256: sha, format: request.headers.get("x-backup-format") || "" } });
  const l = await env.APK.list({ prefix: `backup/${u.id}/` });
  const old = l.objects.map((o) => o.key).sort().reverse().slice(BACKUP_KEEP);
  for (const k of old) await env.APK.delete(k);
  return json({ id, at, size: buf.byteLength, sha256: sha });
}

async function backupGet(env, u, id) {
  if (!env.APK) return notConfigured();
  if (!SAFE_ID_RE.test(id)) return bad();
  const o = await env.APK.get(`backup/${u.id}/${id}`);
  if (!o) return json({ error: "not_found" }, 404);
  return new Response(o.body, { status: 200, headers: { "content-type": "application/gzip", "cache-control": "no-store" } });
}

/** Semua rute akun/Google. Mengembalikan null bila bukan rute ini. */
export async function googleRoute(request, env, url) {
  const { pathname } = url;
  const m = request.method;
  if (m === "GET" && pathname === "/v1/auth/google/start") return googleStart(request, env, url);
  if (m === "GET" && pathname === "/v1/auth/google/callback") return googleCallback(request, env, url);
  if (m === "POST" && pathname === "/v1/auth/handoff") return handoff(request, env);
  const mine = pathname === "/v1/users/me" || pathname === "/v1/users/me/username" || pathname === "/v1/auth/logout" || pathname === "/v1/sessions" || pathname.startsWith("/v1/sessions/")
    || pathname.startsWith("/v1/usernames/") || pathname === "/v1/backup" || pathname.startsWith("/v1/backup/");
  if (!mine) return null;
  const u = await authed(request, env);
  if (!u) return unauthorized();
  if (m === "GET" && pathname === "/v1/users/me") return json(await userJson(env, u));
  if (m === "PATCH" && pathname === "/v1/users/me") {
    let b;
    try { b = await readBody(request, 500); } catch { return bad(); }
    const name = cleanName(b && b.name);
    if (!name) return bad();
    await env.DB.prepare("UPDATE g_users SET name=?1 WHERE id=?2").bind(name, u.id).run();
    return json(await userJson(env, { ...u, name }));
  }
  if (m === "DELETE" && pathname === "/v1/users/me") return deleteMe(env, u);
  if (m === "GET" && pathname.startsWith("/v1/usernames/")) return usernameCheck(env, decodeURIComponent(pathname.slice(14)));
  if (m === "PUT" && pathname === "/v1/users/me/username") return usernameSet(request, env, u);
  if (m === "POST" && pathname === "/v1/auth/logout") return json({ ok: true });
  if (m === "GET" && pathname === "/v1/sessions") return json([{ id: "current", label: "Perangkat ini", createdAt: u.created, lastSeen: Date.now(), current: true }]);
  if (m === "DELETE" && pathname.startsWith("/v1/sessions/")) return json({ ok: true });
  if (m === "GET" && pathname === "/v1/backup") return backupList(env, u);
  if (m === "PUT" && pathname === "/v1/backup") return backupPut(request, env, u);
  if (m === "GET" && pathname.startsWith("/v1/backup/")) return backupGet(env, u, pathname.slice(11));
  return null;
}
