// Tes masuk dengan Google: start/callback/handoff, username, tautan akun lama lewat email, kompatibilitas dengan login VIBELYS lama,
// cadangan awan dan hapus akun. Google dipalsukan (fetch). Jalankan: node --no-warnings admin-server/test/google.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { sha256 } from "../src/util.js";
import { googleRoute } from "../src/google.js";
import { authLogin } from "../src/auth.js";

function fakeD1() {
  const db = new DatabaseSync(":memory:");
  const mk = (sql, args = []) => ({
    bind: (...a) => mk(sql, a),
    run: async () => { const r = db.prepare(sql).run(...args); return { meta: { changes: Number(r.changes) } }; },
    all: async () => ({ results: db.prepare(sql).all(...args) }),
    _exec: () => db.prepare(sql).run(...args),
  });
  return { db, prepare: (sql) => mk(sql), batch: async (st) => { db.exec("BEGIN"); try { for (const s of st) s._exec(); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; } return []; } };
}
function fakeR2() {
  const m = new Map();
  return {
    m,
    put: async (k, body, o) => { m.set(k, { body: new Uint8Array(body), customMetadata: o?.customMetadata || {} }); },
    get: async (k) => (m.has(k) ? { body: new Blob([m.get(k).body]).stream() } : null),
    delete: async (k) => { m.delete(k); },
    list: async ({ prefix }) => ({ objects: [...m.entries()].filter(([k]) => k.startsWith(prefix)).map(([key, v]) => ({ key, size: v.body.length, customMetadata: v.customMetadata })) }),
  };
}

const DB = fakeD1();
const APK = fakeR2();
const env = { DB, APK, INGEST_KEY: "K", GOOGLE_CLIENT_ID: "cid.apps.googleusercontent.com", GOOGLE_CLIENT_SECRET: "gsecret", AUTH_PEPPER: "p".repeat(40), OWNER_USERNAME: "zann" };
DB.db.exec(`CREATE TABLE accounts (username_lc TEXT PRIMARY KEY, username TEXT NOT NULL, secret_hash TEXT NOT NULL, created TEXT NOT NULL, last_seen TEXT NOT NULL, banned INTEGER NOT NULL DEFAULT 0);
CREATE TABLE notifications (id INTEGER PRIMARY KEY AUTOINCREMENT, username_lc TEXT);
CREATE TABLE friends (a_lc TEXT, b_lc TEXT);
CREATE TABLE account_avatar (username_lc TEXT PRIMARY KEY, data TEXT);
CREATE TABLE login_fails (username_lc TEXT NOT NULL, ts INTEGER NOT NULL);`);

let n = 0;
const pass = (name) => console.log("ok ", ++n, name);
const b64u = (buf) => Buffer.from(buf).toString("base64url");
const origin = "https://w.example";

async function call(method, path, { token, body, headers = {}, raw } = {}) {
  const h = { ...headers };
  if (token) h.authorization = `Bearer ${token}`;
  const init = { method, headers: h };
  if (raw !== undefined) init.body = raw; else if (body !== undefined) init.body = JSON.stringify(body);
  const req = new Request(origin + path, init);
  const res = await googleRoute(req, env, new URL(req.url));
  assert.ok(res, `no route for ${method} ${path}`);
  return res;
}

// Google palsu: menukar kode menjadi id_token untuk "akun" yang sedang dipilih
let googleAccount = null;
globalThis.fetch = async (url, init) => {
  assert.equal(String(url), "https://oauth2.googleapis.com/token");
  const p = new URLSearchParams(init.body);
  assert.equal(p.get("client_id"), env.GOOGLE_CLIENT_ID);
  assert.equal(p.get("client_secret"), "gsecret");
  assert.equal(p.get("grant_type"), "authorization_code");
  assert.equal(p.get("redirect_uri"), origin + "/v1/auth/google/callback");
  if (!googleAccount) return new Response(JSON.stringify({ error: "invalid_grant" }), { status: 400 });
  const payload = { iss: "https://accounts.google.com", aud: env.GOOGLE_CLIENT_ID, exp: Math.floor(Date.now() / 1000) + 3600, ...googleAccount };
  const idt = `${b64u(JSON.stringify({ alg: "RS256" }))}.${b64u(JSON.stringify(payload))}.sig`;
  return new Response(JSON.stringify({ id_token: idt }), { status: 200 });
};

/** Satu putaran masuk penuh; mengembalikan jawaban handoff. */
async function signIn(account, { verifier = b64u(crypto.getRandomValues(new Uint8Array(32))), badVerifier = false } = {}) {
  googleAccount = account;
  const state = b64u(crypto.getRandomValues(new Uint8Array(16)));
  const challenge = b64u(createHash("sha256").update(verifier, "ascii").digest());
  const s = await call("GET", `/v1/auth/google/start?state=${state}&challenge=${challenge}`);
  assert.equal(s.status, 302);
  const loc = new URL(s.headers.get("location"));
  assert.equal(loc.origin + loc.pathname, "https://accounts.google.com/o/oauth2/v2/auth");
  assert.equal(loc.searchParams.get("client_id"), env.GOOGLE_CLIENT_ID);
  assert.equal(loc.searchParams.get("redirect_uri"), origin + "/v1/auth/google/callback");
  const cb = await call("GET", `/v1/auth/google/callback?code=abc&state=${encodeURIComponent(loc.searchParams.get("state"))}`);
  assert.equal(cb.status, 200);
  const html = await cb.text();
  const link = /href="(vibelys:\/\/auth\/done\?[^"]+)"/.exec(html)[1].replace(/&amp;/g, "&");
  const q = new URL(link).searchParams;
  assert.equal(q.get("state"), state);
  const code = q.get("code");
  assert.ok(code);
  const res = await call("POST", "/v1/auth/handoff", { body: { code, verifier: badVerifier ? b64u(crypto.getRandomValues(new Uint8Array(32))) : verifier, label: "Pixel" } });
  return { res, code, verifier };
}

// 1. belum dikonfigurasi
{
  const old = { ...env };
  delete env.GOOGLE_CLIENT_SECRET;
  assert.equal((await call("GET", "/v1/auth/google/start?state=" + "a".repeat(22) + "&challenge=" + "b".repeat(43))).status, 503);
  assert.equal((await call("POST", "/v1/auth/handoff", { body: { code: "x", verifier: "v".repeat(43) } })).status, 503);
  Object.assign(env, old);
  pass("tanpa konfigurasi: 503 not_configured");
}

// 2. parameter buruk dan state palsu
{
  assert.equal((await call("GET", "/v1/auth/google/start?state=pendek&challenge=x")).status, 400);
  assert.equal((await call("GET", "/v1/auth/google/callback?code=a&state=abc.def")).status, 400);
  pass("start dan callback menolak parameter buruk / state tanpa tanda tangan");
}

// 3. akun baru
let alice;
{
  const { res } = await signIn({ sub: "g-alice", email: "alice@example.com", email_verified: true, name: "Alice Wonderland", picture: "https://lh3.googleusercontent.com/a" });
  assert.equal(res.status, 200);
  alice = await res.json();
  assert.equal(alice.created, true);
  assert.match(alice.token, /^[0-9a-f]{64}$/);
  assert.equal(alice.user.name, "Alice Wonderland");
  assert.equal(alice.user.username, null);
  assert.equal(alice.email, "alice@example.com");
  assert.equal(alice.picture, "https://lh3.googleusercontent.com/a");
  pass("masuk Google pertama: akun baru, tanpa username, token 64 heks");
}

// 4. kode sekali pakai, verifier salah, kedaluwarsa
{
  const a = await signIn({ sub: "g-x" }, { badVerifier: true });
  assert.equal(a.res.status, 403);
  const again = await call("POST", "/v1/auth/handoff", { body: { code: a.code, verifier: a.verifier } });
  assert.equal(again.status, 404, "kode yang gagal juga hangus");
  const b = await signIn({ sub: "g-y" });
  assert.equal(b.res.status, 200);
  assert.equal((await call("POST", "/v1/auth/handoff", { body: { code: b.code, verifier: b.verifier } })).status, 404, "kode hanya sekali");
  DB.db.exec("INSERT INTO g_handoff VALUES ('h', 's', null, 0, '', null, 'c', 1)");
  pass("kode serah-terima: sekali pakai, verifier salah ditolak");
}

// 5. bearer
{
  assert.equal((await call("GET", "/v1/users/me")).status, 401);
  assert.equal((await call("GET", "/v1/users/me", { token: "0".repeat(64) })).status, 401);
  const me = await (await call("GET", "/v1/users/me", { token: alice.token })).json();
  assert.equal(me.id, alice.user.id);
  const ren = await (await call("PATCH", "/v1/users/me", { token: alice.token, body: { name: "Alice W" } })).json();
  assert.equal(ren.name, "Alice W");
  assert.equal((await call("PATCH", "/v1/users/me", { token: alice.token, body: { name: "   " } })).status, 400);
  pass("bearer: users/me, ganti nama, token salah 401");
}

// 6. username
{
  const chk = async (name) => (await call("GET", "/v1/usernames/" + name, { token: alice.token })).json();
  assert.equal((await chk("ab")).reason, "invalid");
  assert.equal((await chk("zann")).reason, "reserved");
  assert.equal((await chk("vibelysku")).reason, "reserved");
  assert.equal((await chk("ali.ce")).available, true);
  const set = await call("PUT", "/v1/users/me/username", { token: alice.token, body: { username: "@Ali.ce" } });
  assert.equal(set.status, 200);
  assert.equal((await set.json()).username, "ali.ce");
  const row = DB.db.prepare("SELECT * FROM accounts WHERE username_lc='ali.ce'").get();
  assert.equal(row.secret_hash, await sha256(alice.token), "rahasia akun = SHA-256 token");
  const t = await chk("ali.ce");
  assert.equal(t.reason, "taken");
  assert.ok(t.suggestions.length >= 1);
  const again = await call("PUT", "/v1/users/me/username", { token: alice.token, body: { username: "alice2" } });
  assert.equal(again.status, 429);
  assert.equal((await again.json()).error, "too_soon");
  pass("username: aturan, dipesan, terpakai + saran, hanya sekali");
}

// 7. kompatibel dengan login VIBELYS lama (username + rahasia)
{
  const req = new Request(origin + "/v1/auth/login", { method: "POST", headers: { "x-zann-key": "K" }, body: JSON.stringify({ u: "ali.ce", s: alice.token }) });
  const r = await (await authLogin(req, env)).json();
  assert.equal(r.status, "ok");
  pass("endpoint VIBELYS lama menerima (username, token) hasil Google");
}

// 8. HP baru: token dan akun sama
{
  const { res } = await signIn({ sub: "g-alice", email: "alice@example.com", email_verified: true, name: "Alice Wonderland" });
  const j = await res.json();
  assert.equal(j.created, false);
  assert.equal(j.token, alice.token);
  assert.equal(j.user.id, alice.user.id);
  assert.equal(j.user.username, "ali.ce");
  pass("masuk lagi di HP lain: token, id, username sama");
}

// 9. username diambil orang lain
{
  const { res } = await signIn({ sub: "g-bob", email: "bob@example.com", email_verified: true, name: "Bob" });
  const bob = await res.json();
  const r = await call("PUT", "/v1/users/me/username", { token: bob.token, body: { username: "ali.ce" } });
  assert.equal(r.status, 409);
  assert.equal((await r.json()).error, "taken");
  assert.equal((await call("PUT", "/v1/users/me/username", { token: bob.token, body: { username: "bob_" } })).status, 200);
  pass("username yang sudah dipakai ditolak 409");
}

// 10. akun lama (username + password) ditautkan lewat email terverifikasi
{
  DB.db.prepare("INSERT INTO accounts (username_lc, username, secret_hash, created, last_seen) VALUES ('oldie','Oldie','oldhash','2026-01-01','2026-01-01')").run();
  DB.db.prepare("INSERT INTO account_email VALUES ('oldie','Old@Example.com',1)").run();
  DB.db.prepare("INSERT INTO account_email VALUES ('unver','new@example.com',0)").run();
  DB.db.prepare("INSERT INTO accounts (username_lc, username, secret_hash, created, last_seen) VALUES ('unver','Unver','h','2026-01-01','2026-01-01')").run();
  const { res } = await signIn({ sub: "g-old", email: "old@example.com", email_verified: true, name: "Pak Tua" });
  const j = await res.json();
  assert.equal(j.user.username, "Oldie");
  assert.equal(DB.db.prepare("SELECT secret_hash h FROM accounts WHERE username_lc='oldie'").get().h, await sha256(j.token));
  // email yang belum terverifikasi tidak ditautkan
  const u2 = await (await signIn({ sub: "g-new", email: "new@example.com", email_verified: true, name: "Baru" })).res.json();
  assert.equal(u2.user.username, null);
  // dan Google yang belum memverifikasi emailnya tidak boleh mengambil akun lama
  const u3 = await (await signIn({ sub: "g-fake", email: "old@example.com", email_verified: false, name: "Penipu" })).res.json();
  assert.equal(u3.user.username, null);
  pass("akun lama ditautkan hanya lewat email terverifikasi di dua sisi");
}

// 11. cadangan awan
{
  const gz = new Uint8Array([31, 139, 8, 0, 1, 2, 3, 4, 5, 6]);
  const sha = createHash("sha256").update(gz).digest("hex");
  assert.equal((await call("PUT", "/v1/backup", { token: alice.token, raw: gz, headers: { "x-backup-sha256": "0".repeat(64) } })).status, 400);
  const ids = [];
  for (let i = 0; i < 5; i++) {
    await new Promise((r) => setTimeout(r, 3));
    const r = await call("PUT", "/v1/backup", { token: alice.token, raw: gz, headers: { "x-backup-sha256": sha, "x-backup-format": "1" } });
    assert.equal(r.status, 200);
    const j = await r.json();
    assert.equal(j.sha256, sha);
    ids.push(j.id);
  }
  const list = await (await call("GET", "/v1/backup", { token: alice.token })).json();
  assert.equal(list.backups.length, 3, "hanya 3 terbaru");
  assert.equal(list.backups[0].id, ids[4]);
  const got = new Uint8Array(await (await call("GET", "/v1/backup/" + ids[4], { token: alice.token })).arrayBuffer());
  assert.deepEqual([...got], [...gz]);
  assert.equal((await call("GET", "/v1/backup/" + ids[0], { token: alice.token })).status, 404);
  assert.equal((await call("GET", "/v1/backup/..%2Fx", { token: alice.token })).status, 400);
  assert.equal((await call("PUT", "/v1/backup", { token: alice.token, raw: new Uint8Array(4 * 1024 * 1024 + 1) })).status, 413);
  // cadangan milik orang lain tidak terlihat
  const other = await (await signIn({ sub: "g-bob" })).res.json();
  assert.equal((await (await call("GET", "/v1/backup", { token: other.token })).json()).backups.length, 0);
  assert.equal((await call("GET", "/v1/backup/" + ids[4], { token: other.token })).status, 404);
  pass("cadangan: sha dicek, 3 terbaru, unduh, batas 4 MB, terpisah per akun");
}

// 12. sesi dan keluar
{
  const ses = await (await call("GET", "/v1/sessions", { token: alice.token })).json();
  assert.equal(ses.length, 1);
  assert.equal(ses[0].current, true);
  assert.equal((await call("POST", "/v1/auth/logout", { token: alice.token, body: {} })).status, 200);
  pass("sesi dan keluar");
}

// 13. hapus akun
{
  DB.db.prepare("INSERT INTO friends VALUES ('ali.ce','bob_')").run();
  const r = await call("DELETE", "/v1/users/me", { token: alice.token });
  assert.equal(r.status, 200);
  assert.equal(DB.db.prepare("SELECT COUNT(*) c FROM accounts WHERE username_lc='ali.ce'").get().c, 0);
  assert.equal(DB.db.prepare("SELECT COUNT(*) c FROM friends").get().c, 0);
  assert.equal([...APK.m.keys()].filter((k) => k.includes(alice.user.id)).length, 0);
  assert.equal((await call("GET", "/v1/users/me", { token: alice.token })).status, 401);
  pass("hapus akun: akun, teman, cadangan, token");
}

console.log(`\nsemua ${n} tes lulus`);
