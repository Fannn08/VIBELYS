// Pemulihan akun: lupa password lewat kode email, atau kode pemulihan dari admin.
// Password tidak pernah ada di server. Yang diganti adalah "rahasia sinkron" (turunan username + password baru).
// Email dikirim lewat relay Gmail/Apps Script (MAIL_RELAY_URL + MAIL_RELAY_KEY), atau Brevo/Resend (API key + MAIL_FROM). Tanpa itu, jalur kode dari admin tetap berfungsi.

import { json, readBody, authIngest, all, sha256, safeEqual } from "./util.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const EMAIL_RE = /^[^\s@,;<>]{1,64}@[^\s@,;<>]{1,190}\.[^\s@,;<>]{2,}$/;
const MAIL_TTL = 15 * 60 * 1000;
const ADMIN_TTL = 24 * 3600 * 1000;
const MAX_ATTEMPTS = 5;
const RESEND_GAP = 60 * 1000;
const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

async function ensure(env) {
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_email (username_lc TEXT PRIMARY KEY, email TEXT NOT NULL, verified INTEGER NOT NULL DEFAULT 0)").run();
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_codes (username_lc TEXT NOT NULL, kind TEXT NOT NULL, code_hash TEXT NOT NULL, expires INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL, extra TEXT, PRIMARY KEY (username_lc, kind))").run();
}

function digits(n) {
  const a = new Uint32Array(n); crypto.getRandomValues(a);
  return Array.from(a, (x) => String(x % 10)).join("");
}
function adminCode() {
  const a = new Uint32Array(8); crypto.getRandomValues(a);
  return Array.from(a, (x) => ALPHABET[x % ALPHABET.length]).join("");
}
const norm = (c) => String(c || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
const hashCode = (lc, code) => sha256(lc + ":" + norm(code));
const mask = (e) => { const [u, d] = String(e).split("@"); return (u.slice(0, 1) + "***@" + d); };

const mailReady = (env) => !!((env.MAIL_RELAY_URL && env.MAIL_RELAY_KEY) || (env.MAIL_FROM && (env.BREVO_API_KEY || env.RESEND_API_KEY)));

/**
 * Kirim email lewat Brevo (BREVO_API_KEY) atau Resend (RESEND_API_KEY); MAIL_FROM = alamat pengirim yang SUDAH diverifikasi
 * di penyedia itu. Mengembalikan {ok, error}. Alasan gagal dicatat di log Worker dan bisa dites dari panel admin.
 */
async function sendMail(env, to, subject, text) {
  if (!mailReady(env)) return { ok: false, error: "mail_not_configured" };
  const from = String(env.MAIL_FROM || "").trim();
  const tries = [];
  // Relay Google Apps Script: kirim lewat Gmail sendiri, tanpa domain dan tanpa verifikasi telepon.
  if (env.MAIL_RELAY_URL && env.MAIL_RELAY_KEY) tries.push(async () => {
    const r = await fetch(String(env.MAIL_RELAY_URL).trim(), {
      method: "POST",
      redirect: "follow",
      headers: { "content-type": "text/plain;charset=utf-8" },
      body: JSON.stringify({ key: env.MAIL_RELAY_KEY, to, subject, text, name: "VIBELYS" }),
    });
    const t = await r.text().catch(() => "");
    let j = null; try { j = JSON.parse(t); } catch {}
    if (r.ok && j && j.ok) return { ok: true };
    return { ok: false, error: "relay " + r.status + ": " + ((j && j.error) || t).slice(0, 180) };
  });
  if (from && env.BREVO_API_KEY) tries.push(async () => {
    const r = await fetch("https://api.brevo.com/v3/smtp/email", {
      method: "POST",
      headers: { "api-key": env.BREVO_API_KEY, "content-type": "application/json", accept: "application/json" },
      body: JSON.stringify({ sender: { email: from, name: "VIBELYS" }, to: [{ email: to }], subject, textContent: text }),
    });
    if (r.ok) return { ok: true };
    return { ok: false, error: "brevo " + r.status + ": " + (await r.text().catch(() => "")).slice(0, 180) };
  });
  if (from && env.RESEND_API_KEY) tries.push(async () => {
    const r = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: { authorization: "Bearer " + env.RESEND_API_KEY, "content-type": "application/json" },
      body: JSON.stringify({ from: "VIBELYS <" + from + ">", to: [to], subject, text }),
    });
    if (r.ok) return { ok: true };
    return { ok: false, error: "resend " + r.status + ": " + (await r.text().catch(() => "")).slice(0, 180) };
  });
  let last = { ok: false, error: "mail_failed" };
  for (const t of tries) {
    try { last = await t(); } catch (e) { last = { ok: false, error: "network: " + String((e && e.message) || e).slice(0, 120) }; }
    if (last.ok) return last;
    console.log("sendMail gagal:", last.error);
  }
  return last;
}

async function putCode(env, lc, kind, code, ttl, extra) {
  const now = Date.now();
  await env.DB.prepare(
    "INSERT INTO account_codes (username_lc, kind, code_hash, expires, attempts, created, extra) VALUES (?1,?2,?3,?4,0,?5,?6) ON CONFLICT(username_lc, kind) DO UPDATE SET code_hash=?3, expires=?4, attempts=0, created=?5, extra=?6"
  ).bind(lc, kind, await hashCode(lc, code), now + ttl, now, extra || null).run();
}

/** Cek kode untuk kinds tertentu. Mengembalikan baris yang cocok atau null. Salah = percobaan bertambah. */
async function checkCode(env, lc, kinds, code) {
  const now = Date.now();
  const h = await hashCode(lc, code);
  const rows = (await all(env, "SELECT * FROM account_codes WHERE username_lc=?", lc)).filter((r) => kinds.includes(r.kind) && r.expires > now && r.attempts < MAX_ATTEMPTS);
  const hit = rows.find((r) => safeEqual(r.code_hash, h));
  if (hit) return hit;
  for (const r of rows) await env.DB.prepare("UPDATE account_codes SET attempts=attempts+1 WHERE username_lc=?1 AND kind=?2").bind(lc, r.kind).run();
  return null;
}

async function readIngest(request, env, limit = 1500) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, limit); } catch { return { err: json({ error: "bad request" }, 400) }; }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u)) return { err: json({ error: "bad request" }, 400) };
  await ensure(env);
  return { b, lc: b.u.toLowerCase() };
}

async function authed(request, env) {
  const m = await readIngest(request, env); if (m.err) return m;
  if (typeof m.b.s !== "string" || !SECRET_RE.test(m.b.s)) return { err: json({ error: "bad request" }, 400) };
  const row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", m.lc))[0];
  if (!row || row.secret_hash !== (await sha256(m.b.s))) return { err: json({ error: "not registered" }, 403) };
  return { ...m, row };
}

/** POST /v1/recover/request {u} -> kirim kode 6 digit ke email terverifikasi (jawaban selalu sama agar akun tidak bisa ditebak). */
export async function recoverRequest(request, env) {
  const m = await readIngest(request, env); if (m.err) return m.err;
  const acc = (await all(env, "SELECT username FROM accounts WHERE username_lc=?", m.lc))[0];
  const em = (await all(env, "SELECT email FROM account_email WHERE username_lc=? AND verified=1", m.lc))[0];
  if (acc && em) {
    const old = (await all(env, "SELECT created FROM account_codes WHERE username_lc=? AND kind='recover'", m.lc))[0];
    if (!old || Date.now() - old.created > RESEND_GAP) {
      const code = digits(6);
      await putCode(env, m.lc, "recover", code, MAIL_TTL);
      const sent = await sendMail(env, em.email, "Kode pemulihan VIBELYS", "Kode pemulihan akun @" + acc.username + ": " + code + "\n\nBerlaku 15 menit. Kalau bukan kamu yang meminta, abaikan email ini.");
      // Gagal kirim: hapus kode supaya percobaan berikutnya tidak tertahan jeda 60 detik.
      if (!sent.ok) {
        await env.DB.prepare("DELETE FROM account_codes WHERE username_lc=? AND kind='recover'").bind(m.lc).run();
        console.log("recover: kirim email gagal untuk", m.lc, sent.error);
        return json({ ok: false, error: sent.error === "mail_not_configured" ? "mail_not_configured" : "mail_failed" }, 503);
      }
    }
  }
  return json({ ok: true });
}

/** POST /v1/recover/confirm {u,code,s} -> kode benar: rahasia akun diganti ke `s` (turunan password baru). */
export async function recoverConfirm(request, env) {
  const m = await readIngest(request, env); if (m.err) return m.err;
  if (typeof m.b.s !== "string" || !SECRET_RE.test(m.b.s)) return json({ error: "bad request" }, 400);
  const acc = (await all(env, "SELECT username_lc FROM accounts WHERE username_lc=?", m.lc))[0];
  const hit = acc && (await checkCode(env, m.lc, ["recover", "admin"], m.b.code));
  if (!hit) return json({ error: "bad_code" }, 400);
  await env.DB.prepare("UPDATE accounts SET secret_hash=?2 WHERE username_lc=?1").bind(m.lc, await sha256(m.b.s)).run();
  await env.DB.prepare("DELETE FROM account_codes WHERE username_lc=? AND kind IN ('recover','admin')").bind(m.lc).run();
  return json({ ok: true });
}

/** POST /v1/auth/email-status {u,s} */
export async function emailStatus(request, env) {
  const m = await authed(request, env); if (m.err) return m.err;
  const e = (await all(env, "SELECT email, verified FROM account_email WHERE username_lc=?", m.lc))[0];
  return json({ ok: true, email: e ? mask(e.email) : "", verified: !!(e && e.verified), mail_ready: mailReady(env) });
}

/** POST /v1/auth/email-set {u,s,email} -> kirim kode verifikasi ke email itu. */
export async function emailSet(request, env) {
  const m = await authed(request, env); if (m.err) return m.err;
  const email = String(m.b.email || "").trim().toLowerCase();
  if (!EMAIL_RE.test(email) || email.length > 254) return json({ error: "bad_email" }, 400);
  if (!mailReady(env)) return json({ error: "mail_not_configured" }, 503);
  const old = (await all(env, "SELECT created FROM account_codes WHERE username_lc=? AND kind='verify'", m.lc))[0];
  if (old && Date.now() - old.created < RESEND_GAP) return json({ error: "too_soon" }, 429);
  const code = digits(6);
  await putCode(env, m.lc, "verify", code, MAIL_TTL, email);
  const sent = await sendMail(env, email, "Verifikasi email VIBELYS", "Kode verifikasi email untuk akun @" + m.row.username + ": " + code + "\n\nBerlaku 15 menit.");
  if (sent.ok) return json({ ok: true });
  await env.DB.prepare("DELETE FROM account_codes WHERE username_lc=? AND kind='verify'").bind(m.lc).run();
  return json({ error: "mail_failed", detail: sent.error }, 502);
}

/** POST /v1/auth/email-verify {u,s,code} */
export async function emailVerify(request, env) {
  const m = await authed(request, env); if (m.err) return m.err;
  const hit = await checkCode(env, m.lc, ["verify"], m.b.code);
  if (!hit || !hit.extra) return json({ error: "bad_code" }, 400);
  await env.DB.prepare("INSERT INTO account_email (username_lc, email, verified) VALUES (?1,?2,1) ON CONFLICT(username_lc) DO UPDATE SET email=?2, verified=1").bind(m.lc, hit.extra).run();
  await env.DB.prepare("DELETE FROM account_codes WHERE username_lc=? AND kind='verify'").bind(m.lc).run();
  return json({ ok: true });
}

/** Panel admin: POST /admin/api/recover {username, info?, email?, clear_email?, make_code?} */
export async function adminRecover(request, env) {
  let b;
  try { b = await readBody(request, 2000); } catch { return json({ error: "bad request" }, 400); }
  const lc = String(b.username || "").toLowerCase().replace(/^@/, "");
  if (!USERNAME_RE.test(lc)) return json({ error: "username tidak valid" }, 400);
  await ensure(env);
  const acc = (await all(env, "SELECT username FROM accounts WHERE username_lc=?", lc))[0];
  if (!acc) return json({ error: "Akun tidak ditemukan" }, 404);
  if (b.clear_email) await env.DB.prepare("DELETE FROM account_email WHERE username_lc=?").bind(lc).run();
  if (typeof b.email === "string" && b.email.trim()) {
    const email = b.email.trim().toLowerCase();
    if (!EMAIL_RE.test(email)) return json({ error: "Email tidak valid" }, 400);
    await env.DB.prepare("INSERT INTO account_email (username_lc, email, verified) VALUES (?1,?2,1) ON CONFLICT(username_lc) DO UPDATE SET email=?2, verified=1").bind(lc, email).run();
  }
  let code = null;
  if (b.make_code) { code = adminCode(); await putCode(env, lc, "admin", code, ADMIN_TTL); }
  const e = (await all(env, "SELECT email, verified FROM account_email WHERE username_lc=?", lc))[0];
  return json({ ok: true, email: e ? e.email : "", verified: !!(e && e.verified), code, expires_hours: code ? 24 : null });
}

/** Panel admin: POST /admin/api/mail-test {to} -> kirim email uji dan tampilkan alasan kalau gagal. */
export async function adminMailTest(request, env) {
  let b;
  try { b = await readBody(request, 500); } catch { return json({ error: "bad request" }, 400); }
  const to = String(b.to || "").trim().toLowerCase();
  if (!EMAIL_RE.test(to)) return json({ error: "Email tidak valid" }, 400);
  const cfg = { brevo: !!env.BREVO_API_KEY, resend: !!env.RESEND_API_KEY, relay: !!(env.MAIL_RELAY_URL && env.MAIL_RELAY_KEY), from: !!env.MAIL_FROM };
  const r = await sendMail(env, to, "Tes email VIBELYS", "Kalau email ini sampai, pengiriman kode verifikasi sudah berfungsi.");
  return json({ ok: r.ok, error: r.error || null, config: cfg });
}
