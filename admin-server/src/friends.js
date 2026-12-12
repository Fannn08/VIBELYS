// Teman VIBELYS: cari username, kirim/terima permintaan, daftar teman.
// Setiap panggilan membuktikan pemilik akun lewat username + rahasia (sama seperti /v1/sync).

import { json, readBody, authIngest, all, sha256, clip } from "./util.js";
import { decorate } from "./accounts.js";
import { pushTo } from "./push.js";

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
export async function friendsAdd(request, env, ctx) {
  const m = await me(request, env); if (m.err) return m.err;
  const to = String(m.b.to || "").toLowerCase();
  if (!USERNAME_RE.test(to) || to === m.lc) return json({ error: "bad target" }, 400);
  const target = (await all(env, "SELECT username_lc FROM accounts WHERE username_lc=? AND banned=0", to))[0];
  if (!target) return json({ error: "not found" }, 404);
  const rel = await relation(env, m.lc, to);
  const iso = new Date().toISOString();
  if (rel === "incoming") {
    await env.DB.prepare("UPDATE friends SET status='accepted', ts=?3 WHERE a_lc=?1 AND b_lc=?2").bind(to, m.lc, iso).run();
    // Dia sudah meminta kita lebih dulu: kita baru saja menerima, jadi dia perlu tahu pertemanannya jadi.
    if (ctx && ctx.waitUntil) ctx.waitUntil(pushTo(env, to));
    return json({ ok: true, relation: "friends" });
  }
  if (rel === "none") {
    const pending = (await all(env, "SELECT COUNT(*) AS n FROM friends WHERE a_lc=? AND status='pending'", m.lc))[0];
    if (pending && pending.n >= 50) return json({ error: "too many pending" }, 429);
    await env.DB.prepare("INSERT OR IGNORE INTO friends (a_lc,b_lc,status,ts) VALUES (?1,?2,'pending',?3)").bind(m.lc, to, iso).run();
    if (ctx && ctx.waitUntil) ctx.waitUntil(pushTo(env, to));
    return json({ ok: true, relation: "sent" });
  }
  return json({ ok: true, relation: rel });
}

/** POST /v1/friends/respond {u,s,from,accept} -> terima atau tolak permintaan masuk. */
export async function friendsRespond(request, env, ctx) {
  const m = await me(request, env); if (m.err) return m.err;
  const from = String(m.b.from || "").toLowerCase();
  if (!USERNAME_RE.test(from)) return json({ error: "bad target" }, 400);
  if (m.b.accept) {
    await env.DB.prepare("UPDATE friends SET status='accepted', ts=?3 WHERE a_lc=?1 AND b_lc=?2 AND status='pending'").bind(from, m.lc, new Date().toISOString()).run();
    // Pengirim permintaan diberi tahu bahwa permintaannya diterima.
    if (ctx && ctx.waitUntil) ctx.waitUntil(pushTo(env, from));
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
  const hidden = !!(pub && pub.hidden);
  const listening = hidden ? null : await listeningOf(env, to);
  let bannerVer = 0, bannerVideoVer = 0;
  if (!hidden) try {
    await ensureBannerVideo(env);
    const vr = (await all(env, "SELECT ver FROM account_banner_vmeta WHERE username_lc=?", to))[0];
    if (vr) bannerVideoVer = Number(vr.ver) || 0;
  } catch {}
  if (!hidden) try {
    await ensureBanner(env);
    const br = (await all(env, "SELECT ver FROM account_banner WHERE username_lc=?", to))[0];
    if (br) bannerVer = Number(br.ver) || 0;
  } catch {}
  return json({ ok: true, profile: prof, pub, friends, friend_count: friends.length, listening, banner_ver: bannerVer, banner_video_ver: bannerVideoVer });
}

/** Tabel status "sedang mendengarkan". Dibuat otomatis (tanpa migrasi). */
let presenceReady = false;
async function ensurePresence(env) {
  if (presenceReady) return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS presence (username_lc TEXT PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL DEFAULT '', artwork TEXT NOT NULL DEFAULT '', playing INTEGER NOT NULL DEFAULT 0, ts TEXT NOT NULL)").run();
  presenceReady = true;
}

/** Status pemutaran aktif seorang pengguna, hanya kalau masih segar (<= 10 menit). Null kalau tidak ada. */
async function listeningOf(env, lc) {
  await ensurePresence(env);
  const r = (await all(env, "SELECT title, artist, artwork, playing, ts FROM presence WHERE username_lc=?", lc))[0];
  if (!r || Date.now() - Date.parse(r.ts) > 10 * 60 * 1000) return null;
  return { title: r.title, artist: r.artist, artwork: r.artwork || null, playing: !!r.playing };
}

/** POST /v1/friends/presence {u,s,title,artist,artwork,playing | clear:true} -> lapor lagu yang sedang diputar. */
export async function friendsPresence(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  await ensurePresence(env);
  if (m.b.clear || !m.b.title) {
    await env.DB.prepare("DELETE FROM presence WHERE username_lc=?").bind(m.lc).run();
    return json({ ok: true });
  }
  await env.DB.prepare(
    "INSERT INTO presence (username_lc, title, artist, artwork, playing, ts) VALUES (?1,?2,?3,?4,?5,?6) ON CONFLICT(username_lc) DO UPDATE SET title=?2, artist=?3, artwork=?4, playing=?5, ts=?6"
  ).bind(
    m.lc,
    clip(String(m.b.title), 160),
    clip(String(m.b.artist || ""), 160),
    clip(String(m.b.artwork || ""), 400),
    m.b.playing ? 1 : 0,
    new Date().toISOString(),
  ).run();
  return json({ ok: true });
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

/** POST /v1/banner/set {u,s,img (base64 JPEG) | clear:true} -> simpan sampul kustom agar terlihat pengguna lain. */
export async function bannerSet(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 200000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) return json({ error: "bad request" }, 400);
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  await ensureBanner(env);
  if (b.clear) {
    await env.DB.prepare("DELETE FROM account_banner WHERE username_lc=?").bind(lc).run();
    await dropBannerVideo(env, lc);
    return json({ ok: true, ver: 0 });
  }
  if (b.novideo) await dropBannerVideo(env, lc);
  const img = clip(b.img, 160000);
  if (!img || !/^[A-Za-z0-9+/=]{100,}$/.test(img)) return json({ error: "bad image" }, 400);
  const ver = Date.now();
  await env.DB.prepare("INSERT INTO account_banner (username_lc, data, ver) VALUES (?1,?2,?3) ON CONFLICT(username_lc) DO UPDATE SET data=?2, ver=?3").bind(lc, img, ver).run();
  return json({ ok: true, ver });
}

let bannerReady = false;
async function ensureBanner(env) {
  if (bannerReady) return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_banner (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL)").run();
  bannerReady = true;
}

/** GET /v1/banner/<username>?v=<versi> -> gambar JPEG sampul (publik). */
export async function bannerGet(request, env, name) {
  const lc = decodeURIComponent(name || "").toLowerCase();
  if (!USERNAME_RE.test(lc)) return new Response("Not found", { status: 404 });
  let r;
  try {
    await ensureBanner(env);
    r = (await all(env, "SELECT data FROM account_banner WHERE username_lc=?", lc))[0];
  } catch { r = null; }
  if (!r) return new Response("Not found", { status: 404 });
  const bin = Uint8Array.from(atob(r.data), (c) => c.charCodeAt(0));
  return new Response(bin, { headers: { "content-type": "image/jpeg", "cache-control": "public, max-age=86400, immutable", "x-content-type-options": "nosniff" } });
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

let bannerVideoReady = false;
async function ensureBannerVideo(env) {
  if (bannerVideoReady) return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_banner_vid (username_lc TEXT NOT NULL, idx INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY (username_lc, idx))").run();
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_banner_vmeta (username_lc TEXT PRIMARY KEY, ver INTEGER NOT NULL, chunks INTEGER NOT NULL)").run();
  bannerVideoReady = true;
}

async function dropBannerVideo(env, lc) {
  await ensureBannerVideo(env);
  await env.DB.prepare("DELETE FROM account_banner_vid WHERE username_lc=?").bind(lc).run();
  await env.DB.prepare("DELETE FROM account_banner_vmeta WHERE username_lc=?").bind(lc).run();
}

const VIDEO_MAX_CHUNKS = 14;      // 14 x ~450 KB = sekitar 6 MB per video sampul
const VIDEO_CHUNK_B64 = 620000;   // panjang base64 maksimum per potongan (di bawah batas baris D1)

/**
 * POST /v1/banner/video {u,s,ver,idx,total,data(base64 potongan MP4)} | {u,s,clear:true}
 * Video sampul diunggah berpotong-potong supaya muat di D1. Potongan terakhir (idx = total-1) mengesahkan video:
 * sebelum itu pengunjung belum melihat versi baru.
 */
export async function bannerVideoSet(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, VIDEO_CHUNK_B64 + 2000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) return json({ error: "bad request" }, 400);
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return json({ error: "not registered" }, 403);
  if (b.clear) { await dropBannerVideo(env, lc); return json({ ok: true, ver: 0 }); }
  const idx = Number(b.idx), total = Number(b.total), ver = Number(b.ver);
  if (!Number.isInteger(idx) || !Number.isInteger(total) || !Number.isInteger(ver) || total < 1 || total > VIDEO_MAX_CHUNKS || idx < 0 || idx >= total || ver <= 0) return json({ error: "bad chunk" }, 400);
  const data = clip(b.data, VIDEO_CHUNK_B64);
  if (!data || !/^[A-Za-z0-9+/=]{100,}$/.test(data)) return json({ error: "bad data" }, 400);
  await ensureBannerVideo(env);
  if (idx === 0) await dropBannerVideo(env, lc);
  await env.DB.prepare("INSERT INTO account_banner_vid (username_lc, idx, data) VALUES (?1,?2,?3) ON CONFLICT(username_lc, idx) DO UPDATE SET data=?3").bind(lc, idx, data).run();
  if (idx === total - 1) {
    const have = (await all(env, "SELECT COUNT(*) AS n FROM account_banner_vid WHERE username_lc=?", lc))[0];
    if (!have || (have.n | 0) !== total) return json({ error: "incomplete" }, 409);
    await env.DB.prepare("INSERT INTO account_banner_vmeta (username_lc, ver, chunks) VALUES (?1,?2,?3) ON CONFLICT(username_lc) DO UPDATE SET ver=?2, chunks=?3").bind(lc, ver, total).run();
  }
  return json({ ok: true, ver });
}

/** GET /v1/banner/video/<username>?v=<versi> -> berkas MP4 sampul (publik, seperti sampul foto). */
export async function bannerVideoGet(request, env, name) {
  const lc = decodeURIComponent(name || "").toLowerCase();
  if (!USERNAME_RE.test(lc)) return new Response("Not found", { status: 404 });
  let parts = [];
  try {
    await ensureBannerVideo(env);
    const meta = (await all(env, "SELECT chunks FROM account_banner_vmeta WHERE username_lc=?", lc))[0];
    if (!meta) return new Response("Not found", { status: 404 });
    const rows = await all(env, "SELECT idx, data FROM account_banner_vid WHERE username_lc=? ORDER BY idx", lc);
    if (rows.length !== (meta.chunks | 0)) return new Response("Not found", { status: 404 });
    for (const r of rows) parts.push(Uint8Array.from(atob(r.data), (c) => c.charCodeAt(0)));
  } catch { return new Response("Not found", { status: 404 }); }
  const size = parts.reduce((n, p) => n + p.length, 0);
  const out = new Uint8Array(size);
  let off = 0;
  for (const p of parts) { out.set(p, off); off += p.length; }
  return new Response(out, { headers: { "content-type": "video/mp4", "cache-control": "public, max-age=86400, immutable", "x-content-type-options": "nosniff" } });
}
