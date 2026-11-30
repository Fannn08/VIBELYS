// Teman VIBELYS: cari username, kirim/terima permintaan, daftar teman.
// Setiap panggilan membuktikan pemilik akun lewat username + rahasia (sama seperti /v1/sync).

import { json, readBody, authIngest, all, sha256, clip } from "./util.js";
import { decorate } from "./accounts.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
const csv = (s) => (s ? String(s).split(",").filter(Boolean) : []);

const card = (r) => ({
  username: r.username,
  verified: !!r.verified,
  official: !!r.official,
  badges: csv(r.badges),
  effects: csv(r.effects),
});

async function me(request, env) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, 2000); } catch { return { err: json({ error: "bad request" }, 400) }; }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return { err: json({ error: "bad request" }, 400) };
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return { err: json({ error: "not registered" }, 403) };
  if (row.banned) return { err: json({ error: "banned" }, 403) };
  return { lc, row, b };
}

async function relation(env, x, y) {
  const r = (await all(env, "SELECT * FROM friends WHERE (a_lc=?1 AND b_lc=?2) OR (a_lc=?2 AND b_lc=?1)", x, y))[0];
  if (!r) return "none";
  if (r.status === "accepted") return "friends";
  return r.a_lc === x ? "sent" : "incoming";
}

/** POST /v1/friends/search {u,s,q} -> pengguna yang username-nya diawali / mengandung q, beserta status hubungan. */
export async function friendsSearch(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const q = String(m.b.q || "").trim().toLowerCase().replace(/[^a-z0-9_.]/g, "").slice(0, 20);
  if (q.length < 2) return json({ ok: true, results: [] });
  const rows = await all(
    env,
    `SELECT * FROM accounts WHERE banned=0 AND username_lc != ?1 AND (username_lc LIKE ?2 ESCAPE '\\' OR username_lc LIKE ?3 ESCAPE '\\')
     ORDER BY (username_lc = ?4) DESC, (username_lc LIKE ?2 ESCAPE '\\') DESC, length(username_lc) LIMIT 20`,
    m.lc, q.replace(/[_%]/g, "\\$&") + "%", "%" + q.replace(/[_%]/g, "\\$&") + "%", q
  );
  const out = [];
  for (const r of rows) out.push({ ...card(r), relation: await relation(env, m.lc, r.username_lc) });
  await decorate(env, out);
  return json({ ok: true, results: out });
}

/** POST /v1/friends/add {u,s,to} -> kirim permintaan; kalau dia sudah meminta kita, langsung jadi teman. */
export async function friendsAdd(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const to = String(m.b.to || "").toLowerCase();
  if (!USERNAME_RE.test(to) || to === m.lc) return json({ error: "bad target" }, 400);
  const target = (await all(env, "SELECT username_lc FROM accounts WHERE username_lc=? AND banned=0", to))[0];
  if (!target) return json({ error: "not found" }, 404);
  const rel = await relation(env, m.lc, to);
  const iso = new Date().toISOString();
  if (rel === "incoming") {
    await env.DB.prepare("UPDATE friends SET status='accepted', ts=?3 WHERE a_lc=?1 AND b_lc=?2").bind(to, m.lc, iso).run();
    return json({ ok: true, relation: "friends" });
  }
  if (rel === "none") {
    const pending = (await all(env, "SELECT COUNT(*) AS n FROM friends WHERE a_lc=? AND status='pending'", m.lc))[0];
    if (pending && pending.n >= 50) return json({ error: "too many pending" }, 429);
    await env.DB.prepare("INSERT OR IGNORE INTO friends (a_lc,b_lc,status,ts) VALUES (?1,?2,'pending',?3)").bind(m.lc, to, iso).run();
    return json({ ok: true, relation: "sent" });
  }
  return json({ ok: true, relation: rel });
}

/** POST /v1/friends/respond {u,s,from,accept} -> terima atau tolak permintaan masuk. */
export async function friendsRespond(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const from = String(m.b.from || "").toLowerCase();
  if (!USERNAME_RE.test(from)) return json({ error: "bad target" }, 400);
  if (m.b.accept) {
    await env.DB.prepare("UPDATE friends SET status='accepted', ts=?3 WHERE a_lc=?1 AND b_lc=?2 AND status='pending'").bind(from, m.lc, new Date().toISOString()).run();
  } else {
    await env.DB.prepare("DELETE FROM friends WHERE a_lc=?1 AND b_lc=?2 AND status='pending'").bind(from, m.lc).run();
  }
  return json({ ok: true });
}

/** POST /v1/friends/remove {u,s,to} -> batalkan permintaan atau hapus teman. */
export async function friendsRemove(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const to = String(m.b.to || "").toLowerCase();
  if (!USERNAME_RE.test(to)) return json({ error: "bad target" }, 400);
  await env.DB.prepare("DELETE FROM friends WHERE (a_lc=?1 AND b_lc=?2) OR (a_lc=?2 AND b_lc=?1)").bind(m.lc, to).run();
  return json({ ok: true });
}

/** POST /v1/friends/list {u,s} -> teman, permintaan masuk, permintaan terkirim. */
export async function friendsList(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const rows = await all(
    env,
    `SELECT f.a_lc, f.b_lc, f.status, ac.* FROM friends f
     JOIN accounts ac ON ac.username_lc = CASE WHEN f.a_lc=?1 THEN f.b_lc ELSE f.a_lc END
     WHERE (f.a_lc=?1 OR f.b_lc=?1) AND ac.banned=0 ORDER BY f.ts DESC LIMIT 300`,
    m.lc
  );
  const friends = [], incoming = [], sent = [];
  for (const r of rows) {
    if (r.status === "accepted") friends.push(card(r));
    else if (r.b_lc === m.lc) incoming.push(card(r));
    else sent.push(card(r));
  }
  await decorate(env, friends); await decorate(env, incoming); await decorate(env, sent);
  return json({ ok: true, friends, incoming, sent });
}

/**
 * POST /v1/friends/profile {u,s,to} -> profil publik + daftar teman milik `to`.
 * Terbuka untuk semua pengguna yang sudah login: cukup cari username, seluruh isi profil (bio, sampul, badge, efek,
 * lagu favorit, daftar teman) bisa dilihat tanpa harus berteman dulu.
 */
export async function friendsProfile(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  const to = String(m.b.to || "").toLowerCase();
  if (!USERNAME_RE.test(to)) return json({ error: "bad target" }, 400);
  const target = (await all(env, "SELECT * FROM accounts WHERE username_lc=? AND banned=0", to))[0];
  if (!target) return json({ error: "not found" }, 404);
  const rows = await all(
    env,
    `SELECT ac.* FROM friends f
     JOIN accounts ac ON ac.username_lc = CASE WHEN f.a_lc=?1 THEN f.b_lc ELSE f.a_lc END
     WHERE (f.a_lc=?1 OR f.b_lc=?1) AND f.status='accepted' AND ac.banned=0 ORDER BY f.ts DESC LIMIT 200`,
    to
  );
  const friends = [];
  for (const r of rows) {
    friends.push({ ...card(r), relation: r.username_lc === m.lc ? "self" : await relation(env, m.lc, r.username_lc) });
  }
  let pub = {};
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_pub (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL)").run();
    const r = (await all(env, "SELECT data FROM account_pub WHERE username_lc=?", to))[0];
    if (r) pub = JSON.parse(r.data);
  } catch {}
  const prof = { ...card(target), listener_no: target.listener_no, rank: target.rank, created: target.created, last_seen: target.last_seen };
  await decorate(env, [prof]); await decorate(env, friends);
  let presence = null;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_presence (username_lc TEXT PRIMARY KEY, title TEXT, artist TEXT, paused INTEGER NOT NULL DEFAULT 0, ts INTEGER NOT NULL)").run();
    const pr = (await all(env, "SELECT title, artist, paused, ts FROM account_presence WHERE username_lc=?", to))[0];
    if (pr && Date.now() - pr.ts < 10 * 60 * 1000) presence = { title: pr.title, artist: pr.artist, paused: !!pr.paused };
  } catch {}
  return json({ ok: true, profile: prof, pub, friends, friend_count: friends.length, presence });
}

/** POST /v1/avatar/set {u,s,img (base64 JPEG <= ~60 KB) | clear:true} -> simpan foto profil agar terlihat pengguna lain. */
export async function avatarSet(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 100000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) return json({ error: "bad request" }, 400);
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_avatar (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL)").run();
  if (b.clear) {
    await env.DB.prepare("DELETE FROM account_avatar WHERE username_lc=?").bind(lc).run();
    return json({ ok: true, ver: 0 });
  }
  const img = clip(b.img, 90000);
  if (!img || !/^[A-Za-z0-9+/=]{100,}$/.test(img)) return json({ error: "bad image" }, 400);
  const ver = Date.now();
  await env.DB.prepare("INSERT INTO account_avatar (username_lc, data, ver) VALUES (?1,?2,?3) ON CONFLICT(username_lc) DO UPDATE SET data=?2, ver=?3").bind(lc, img, ver).run();
  return json({ ok: true, ver });
}

/** GET /v1/avatar/<username>?v=<versi> -> gambar JPEG (publik; foto profil memang tampil ke semua pengguna). */
export async function avatarGet(request, env, name) {
  const lc = decodeURIComponent(name || "").toLowerCase();
  if (!USERNAME_RE.test(lc)) return new Response("Not found", { status: 404 });
  let r;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_avatar (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL)").run();
    r = (await all(env, "SELECT data FROM account_avatar WHERE username_lc=?", lc))[0];
  } catch { r = null; }
  if (!r) return new Response("Not found", { status: 404 });
  const bin = Uint8Array.from(atob(r.data), (c) => c.charCodeAt(0));
  return new Response(bin, { headers: { "content-type": "image/jpeg", "cache-control": "public, max-age=86400, immutable", "x-content-type-options": "nosniff" } });
}

/** POST /v1/banner/set {u,s,img (base64 JPEG 960x320) | clear:true} -> simpan foto sampul agar terlihat pengguna lain. */
export async function bannerSet(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 200000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) return json({ error: "bad request" }, 400);
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_banner (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL)").run();
  if (b.clear) {
    await env.DB.prepare("DELETE FROM account_banner WHERE username_lc=?").bind(lc).run();
    return json({ ok: true, ver: 0 });
  }
  const img = clip(b.img, 180000);
  if (!img || !/^[A-Za-z0-9+/=]{100,}$/.test(img)) return json({ error: "bad image" }, 400);
  const ver = Date.now();
  await env.DB.prepare("INSERT INTO account_banner (username_lc, data, ver) VALUES (?1,?2,?3) ON CONFLICT(username_lc) DO UPDATE SET data=?2, ver=?3").bind(lc, img, ver).run();
  return json({ ok: true, ver });
}

/** GET /v1/banner/<username>?v=<versi> -> gambar JPEG sampul (publik). */
export async function bannerGet(request, env, name) {
  const lc = decodeURIComponent(name || "").toLowerCase();
  if (!USERNAME_RE.test(lc)) return new Response("Not found", { status: 404 });
  let r;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_banner (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL)").run();
    r = (await all(env, "SELECT data FROM account_banner WHERE username_lc=?", lc))[0];
  } catch { r = null; }
  if (!r) return new Response("Not found", { status: 404 });
  const bin = Uint8Array.from(atob(r.data), (c) => c.charCodeAt(0));
  return new Response(bin, { headers: { "content-type": "image/jpeg", "cache-control": "public, max-age=86400, immutable", "x-content-type-options": "nosniff" } });
}

/** POST /v1/presence/set {u,s,title,artist,paused | clear:true} -> lagu yang sedang diputar, tampil di profil. */
export async function presenceSet(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 4000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) return json({ error: "bad request" }, 400);
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_presence (username_lc TEXT PRIMARY KEY, title TEXT, artist TEXT, paused INTEGER NOT NULL DEFAULT 0, ts INTEGER NOT NULL)").run();
  if (b.clear) {
    await env.DB.prepare("DELETE FROM account_presence WHERE username_lc=?").bind(lc).run();
    return json({ ok: true });
  }
  const title = clip(b.title, 120) || "";
  if (!title) return json({ error: "bad request" }, 400);
  await env.DB.prepare("INSERT INTO account_presence (username_lc, title, artist, paused, ts) VALUES (?1,?2,?3,?4,?5) ON CONFLICT(username_lc) DO UPDATE SET title=?2, artist=?3, paused=?4, ts=?5")
    .bind(lc, title, clip(b.artist, 120) || "", b.paused ? 1 : 0, Date.now()).run();
  return json({ ok: true });
}
