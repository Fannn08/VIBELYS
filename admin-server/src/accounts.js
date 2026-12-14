// Akun VIBELYS: sinkron dari app (/v1/sync) dan API panel admin (/admin/api/*).

import { json, clip, int, readBody, authIngest, all, sha256 } from "./util.js";
import { isOwner } from "./admins.js";
import { buildAlerts } from "./alerts.js";
import { flameMap } from "./flame.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;
export const EFFECTS = ["gradient", "glow", "shimmer", "rainbow", "fire", "neon", "glitch", "blood", "ghost", "toxic", "ice", "gold", "jelly", "candy", "alien", "pumpkin", "aurora", "sakuraname", "galaxy", "sunset", "hologram", "bubbletea", "kitty", "wobble", "popcorn", "pixel", "pfx_liquidglass", "pfx_glitchspark", "pfx_velvetsmoke", "pfx_golddust", "pfx_circuit", "pfx_crimsonflame", "pfx_frostshards", "pfx_voidshadow", "pfx_neonpulse", "pfx_starfield", "pfx_indigostorm", "pfx_raindrop", "pfx_warp", "pfx_solarflare", "pfx_signature", "pfx_bloodrain", "pfx_batswarm", "pfx_ghostfog", "pfx_hellfire", "pfx_demoneyes", "pfx_souls", "pfx_pinkhearts", "pfx_sakurapink", "pfx_candybubble", "pfx_pinksparkle", "pfx_catpaws", "pfx_aurorawave", "pfx_firefly", "pfx_snowfall", "pfx_matrixrain", "pfx_confetti", "pfx_bobapop", "pfx_lavalamp", "pfx_musicnotes", "pfx_meteor", "pfx_toxicgas", "pfx_rosepetals", "pfx_stardrop", "pfx_synthwave", "pfx_jellyfish", "pfx_emeraldfire", "frm_rosegold", "frm_sakurabloom", "frm_stormring", "frm_cutebubble", "frm_gothicbat", "frm_ghostwisp", "frm_neonhalo", "frm_glassring", "frm_circuitring", "frm_voideclipse", "frm_crimsonthorn", "frm_frostcrystal", "frm_auroraorbit", "frm_starhalo", "frm_prismring", "frm_emberring", "cvr_sakura", "cvr_thunder", "cvr_cute", "cvr_gothic", "cvr_ghostfog", "cvr_aurora", "cvr_ocean", "cvr_galaxy", "cvr_snowmoon", "cvr_neoncity", "cvr_fireflyforest", "cvr_volcano", "cvr_matrix", "cvr_deepsea", "cvr_royalgold", "cvr_twilightpeak", "cvr_glasswave", "cvr_cybergrid", "cvr_blackhole", "cvr_sakuranight", "cvr_crimsonmoon", "cvr_icecave", "cvr_stargazer", "cvr_holoprism", "cvr_lavendermist"];
export const BADGES = ["early", "streak7", "streak30", "streak100", "listen10h", "songs100", "crown", "diamond", "skull", "ghost", "devil", "bolt", "heart", "cat", "alien", "dev", "dragon", "clown"];
const TARGETS = ["user", "all", "staff", "verified"];
const ONLINE_MS = 30 * 60 * 1000;
const MAX_SYNC_NOTIFS = 20;

const csv = (s) => (s ? String(s).split(",").filter(Boolean) : []);
const pick = (arr, allowed) => [...new Set((Array.isArray(arr) ? arr : []).filter((x) => allowed.includes(x)))];
const flag = (v) => (v ? 1 : 0);

function publicUser(r) {
  return {
    username: r.username,
    created: r.created,
    last_seen: r.last_seen,
    version: r.version,
    device: r.device,
    country: r.country,
    syncs: r.syncs,
    banned: !!r.banned,
    ban_reason: r.ban_reason,
    verified: !!r.verified,
    official: !!r.official,
    staff: !!r.staff,
    listener_no: r.listener_no,
    rank: r.rank,
    effects: csv(r.effects),
    badges: csv(r.badges),
    note: r.note,
  };
}


/* ---------------- tag kustom & centang banyak ---------------- */
// Tabel dibuat otomatis (tanpa migrasi). tags: JSON [{n:"DEVELOPER",c:"#FF5A5F"}], checks: jumlah centang biru (0-5).
export const TAG_PRESETS = { DEVELOPER: "#7C5CFF", OWNER: "#FFB020", ADMIN: "#FF5A5F", STAFF: "#2DD4BF", PRINCESS: "#FF7EB6", QUEEN: "#E040FB", KING: "#FFC107", VIP: "#FFD54F", MODERATOR: "#4DA3FF" };
let checkColorReady = false;
async function ensureTags(env) {
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_tags (username_lc TEXT PRIMARY KEY, tags TEXT NOT NULL DEFAULT '[]', checks INTEGER NOT NULL DEFAULT 0)").run();
  // Warna centang bebas (#RRGGBB, kosong = biru bawaan). SQLite tidak punya ADD COLUMN IF NOT EXISTS, jadi cukup sekali per Worker.
  if (!checkColorReady) {
    try { await env.DB.prepare("ALTER TABLE account_tags ADD COLUMN check_color TEXT NOT NULL DEFAULT ''").run(); } catch {}
    checkColorReady = true;
  }
}
const cleanColor = (v) => (/^#[0-9a-fA-F]{6}$/.test(String(v || "")) ? String(v).toUpperCase() : "");
function cleanTags(v) {
  const out = [];
  for (const t of Array.isArray(v) ? v : []) {
    const n = clip(String((t && t.n) || "").trim(), 20);
    if (!n || out.some((x) => x.n.toLowerCase() === n.toLowerCase())) continue;
    const c = /^#[0-9a-fA-F]{6}$/.test(String(t && t.c)) ? t.c : (TAG_PRESETS[n.toUpperCase()] || "#8E8E93");
    out.push({ n, c });
    if (out.length >= 6) break;
  }
  return out;
}
/** Peta username_lc -> {tags, checks}. */
export async function tagMap(env, lcs) {
  const map = {};
  if (!lcs.length) return map;
  try {
    await ensureTags(env);
    const ph = lcs.map(() => "?").join(",");
    for (const r of await all(env, `SELECT * FROM account_tags WHERE username_lc IN (${ph})`, ...lcs)) {
      let tags = []; try { tags = cleanTags(JSON.parse(r.tags)); } catch {}
      map[r.username_lc] = { tags, checks: r.checks | 0, check_color: cleanColor(r.check_color) };
    }
  } catch {}
  return map;
}
/** Tambahkan tags & checks ke daftar objek yang punya username. */
export async function decorate(env, list) {
  const lcs = list.map((x) => String(x.username).toLowerCase());
  const m = await tagMap(env, lcs);
  const av = await avatarVersions(env, lcs);
  const fx = await animationKeys(env, lcs);
  const fl = await flameMap(env, lcs);
  const looks = await lookMap(env, lcs);
  for (const x of list) {
    const k = String(x.username).toLowerCase();
    const t = m[k] || { tags: [], checks: 0, check_color: "" };
    x.tags = t.tags; x.checks = t.checks; x.check_color = t.check_color || ""; x.av = av[k] || 0; x.fx = fx[k] || ""; x.flame = fl[k] || null;
    const look = looks[k] || {};
    x.effect = look.effect || ""; x.frm = look.frm || ""; x.cvr = look.cvr || "";
  }
  return list;
}

/** Hiasan pilihan tiap pengguna (efek nama, bingkai, sampul). Profil privat = kosong. */
async function lookMap(env, lcs) {
  const map = {};
  const uniq = [...new Set(lcs)];
  if (!uniq.length) return map;
  const key = (v) => (typeof v === "string" && /^[a-z]{1,20}$/.test(v) ? v : "");
  try {
    for (let i = 0; i < uniq.length; i += 50) {
      const part = uniq.slice(i, i + 50);
      const rows = await all(env, `SELECT username_lc, data FROM account_pub WHERE username_lc IN (${part.map(() => "?").join(",")})`, ...part);
      for (const r of rows) {
        try {
          const d = JSON.parse(r.data);
          if (d && !d.hidden) map[r.username_lc] = { effect: key(d.effect), frm: key(d.frm), cvr: key(d.cvr) };
        } catch {}
      }
    }
  } catch {}
  return map;
}

/** Animasi (kunci "fx") yang dipilih tiap pengguna, supaya avatarnya bisa ikut beraura di daftar/pencarian. Profil privat = kosong. */
export async function animationKeys(env, lcs) {
  const map = {};
  const uniq = [...new Set(lcs)];
  if (!uniq.length) return map;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_pub (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL)").run();
    for (let i = 0; i < uniq.length; i += 50) {
      const part = uniq.slice(i, i + 50);
      const rows = await all(env, `SELECT username_lc, data FROM account_pub WHERE username_lc IN (${part.map(() => "?").join(",")})`, ...part);
      for (const r of rows) {
        try {
          const d = JSON.parse(r.data);
          if (d && !d.hidden && typeof d.fx === "string" && /^[a-z]{1,20}$/.test(d.fx)) map[r.username_lc] = d.fx;
        } catch {}
      }
    }
  } catch {}
  return map;
}

/** Kolom pengirim siaran ditambah sekali saja (SQLite tidak punya ADD COLUMN IF NOT EXISTS). */
let notifSenderReady = false;
export async function ensureNotifSender(env) {
  if (notifSenderReady) return;
  try { await env.DB.prepare("ALTER TABLE notifications ADD COLUMN sender TEXT").run(); } catch {}
  notifSenderReady = true;
}

/** Versi foto profil per username (0 = belum ada). Dipakai app untuk memuat /v1/avatar/<username>?v=<versi>. */
export async function avatarVersions(env, lcs) {
  const map = {};
  if (!lcs.length) return map;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_avatar (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL, ver INTEGER NOT NULL)").run();
    const ph = lcs.map(() => "?").join(",");
    for (const r of await all(env, `SELECT username_lc, ver FROM account_avatar WHERE username_lc IN (${ph})`, ...lcs)) map[r.username_lc] = r.ver;
  } catch {}
  return map;
}

/** Akun owner otomatis menjadi centang + tag DEVELOPER/OWNER + staf, tanpa perlu diatur manual. */
async function grantOwner(env, lc, row) {
  try {
    await ensureTags(env);
    const cur = (await tagMap(env, [lc]))[lc] || { tags: [], checks: 0 };
    const want = [{ n: "DEVELOPER", c: TAG_PRESETS.DEVELOPER }, { n: "OWNER", c: TAG_PRESETS.OWNER }];
    const tags = cleanTags([...want, ...cur.tags]);
    const checks = Math.max(cur.checks, 1);
    if (JSON.stringify(tags) !== JSON.stringify(cur.tags) || checks !== cur.checks) {
      await env.DB.prepare("INSERT INTO account_tags (username_lc, tags, checks) VALUES (?1,?2,?3) ON CONFLICT(username_lc) DO UPDATE SET tags=?2, checks=?3").bind(lc, JSON.stringify(tags), checks).run();
    }
    if (!row.verified || !row.staff) {
      await env.DB.prepare("UPDATE accounts SET verified=1, staff=1 WHERE username_lc=?").bind(lc).run();
      row.verified = 1; row.staff = 1;
    }
    // Owner otomatis memegang semua animasi aura (bisa langsung dipakai tanpa diberikan manual).
    const have = csv(row.effects);
    const merged = [...new Set([...have, ...EFFECTS.filter((e) => e.startsWith("pfx_"))])];
    if (merged.length !== have.length) {
      await env.DB.prepare("UPDATE accounts SET effects=?1 WHERE username_lc=?2").bind(merged.join(","), lc).run();
      row.effects = merged.join(",");
    }
  } catch {}
}

/* ---------------- dari app ---------------- */

export async function handleSync(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 12000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u)) return json({ error: "bad username" }, 400);
  if (typeof b.s !== "string" || !SECRET_RE.test(b.s)) return json({ error: "bad secret" }, 400);

  const lc = b.u.toLowerCase();
  const hash = await sha256(b.s);
  const iso = new Date().toISOString();
  const country = clip(request.cf && request.cf.country, 2);

  let row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
  if (!row) {
    await env.DB.prepare(
      `INSERT OR IGNORE INTO accounts (username_lc, username, secret_hash, created, last_seen, install_id, version, device, country, syncs)
       VALUES (?1,?2,?3,?4,?4,?5,?6,?7,?8,0)`
    ).bind(lc, b.u, hash, iso, clip(b.id, 40), clip(b.v, 24), clip(b.device, 60), country).run();
    row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
  }
  if (row && !row.secret_hash) {
    // Admin mereset pemilik akun: sinkron berikutnya (dari HP mana pun) mengklaim ulang akun ini.
    await env.DB.prepare("UPDATE accounts SET secret_hash=?2 WHERE username_lc=?1").bind(lc, hash).run();
    row.secret_hash = hash;
  }
  if (!row || row.secret_hash !== hash) {
    // Username ini sudah dimiliki akun lain (di HP lain).
    return json({ ok: true, status: "taken" });
  }

  await env.DB.prepare(
    `UPDATE accounts SET username=?2, last_seen=?3, install_id=COALESCE(?4,install_id), version=COALESCE(?5,version),
       device=COALESCE(?6,device), country=COALESCE(?7,country), syncs=syncs+1 WHERE username_lc=?1`
  ).bind(lc, b.u, iso, clip(b.id, 40), clip(b.v, 24), clip(b.device, 60), country).run();

  // Profil publik (bio, sampul, favorit) agar teman bisa melihatnya. Hanya disimpan, tidak pernah memberi hak khusus.
  if (b.p && typeof b.p === "object") {
    const pub = JSON.stringify(b.p.public === false ? { hidden: true } : {
      bio: clip(b.p.bio, 160) || "", banner: Number(b.p.banner) | 0, effect: clip(b.p.effect, 20) || "", fx: clip(b.p.fx, 20) || "", cfx: clip(b.p.cfx, 20) || "", frm: clip(b.p.frm, 20) || "", cvr: clip(b.p.cvr, 20) || "",
      pinned: (Array.isArray(b.p.pinned) ? b.p.pinned : []).slice(0, 6).map((x) => clip(x, 20) || ""),
      stats: b.p.stats && typeof b.p.stats === "object" ? {
        time_ms: Math.max(0, Number(b.p.stats.time_ms) || 0), songs: Math.max(0, Number(b.p.stats.songs) | 0),
        streak: Math.max(0, Number(b.p.stats.streak) | 0), best: Math.max(0, Number(b.p.stats.best) | 0), month_ms: Math.max(0, Number(b.p.stats.month_ms) || 0),
      } : null,
      favorites: (Array.isArray(b.p.favorites) ? b.p.favorites : []).slice(0, 3).map((f) => ({
        id: clip(f && f.id, 40) || "", title: clip(f && f.title, 100) || "", artist: clip(f && f.artist, 100) || "", thumbnail: clip(f && f.thumbnail, 300) || "",
      })),
    });
    try {
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_pub (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL)").run();
      await env.DB.prepare("INSERT INTO account_pub (username_lc, data) VALUES (?1, ?2) ON CONFLICT(username_lc) DO UPDATE SET data=?2").bind(lc, pub).run();
    } catch {}
  }

  // Salinan LENGKAP profil milik akun (termasuk saat profil privat) supaya bisa dipulihkan di HP baru / setelah instal ulang.
  // Hanya pemilik akun yang bisa membacanya (/v1/profile/mine); tidak pernah tampil ke pengguna lain.
  if (b.p && typeof b.p === "object") {
    try {
      const ownJson = JSON.stringify({
        bio: clip(b.p.bio, 160) || "", banner: Number(b.p.banner) | 0, effect: clip(b.p.effect, 20) || "", fx: clip(b.p.fx, 20) || "",
        cfx: clip(b.p.cfx, 20) || "", frm: clip(b.p.frm, 20) || "", cvr: clip(b.p.cvr, 20) || "",
        pinned: (Array.isArray(b.p.pinned) ? b.p.pinned : []).slice(0, 6).map((x) => clip(x, 20) || ""),
        favorites: (Array.isArray(b.p.favorites) ? b.p.favorites : []).slice(0, 3).map((f) => ({
          id: clip(f && f.id, 40) || "", title: clip(f && f.title, 100) || "", artist: clip(f && f.artist, 100) || "", thumbnail: clip(f && f.thumbnail, 300) || "",
        })),
        public: b.p.public !== false, showl: b.p.showl !== false,
      });
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS account_own (username_lc TEXT PRIMARY KEY, data TEXT NOT NULL)").run();
      await env.DB.prepare("INSERT INTO account_own (username_lc, data) VALUES (?1, ?2) ON CONFLICT(username_lc) DO UPDATE SET data=?2").bind(lc, ownJson).run();
    } catch {}
  }

  if (row.banned) {
    return json({ ok: true, status: "banned", banned: true, ban_reason: row.ban_reason || "" });
  }

  const owner = await isOwner(env, lc);
  if (owner) await grantOwner(env, lc, row);
  const flame = (await flameMap(env, [lc]))[lc] || null;
  const tg = (await tagMap(env, [lc]))[lc] || { tags: [], checks: 0, check_color: "" };
  let friendRequests = [];
  try {
    friendRequests = (await all(
      env,
      `SELECT ac.username AS username, f.ts AS ts FROM friends f JOIN accounts ac ON ac.username_lc=f.a_lc
       WHERE f.b_lc=?1 AND f.status='pending' AND ac.banned=0 ORDER BY f.ts DESC LIMIT 20`, lc
    )).map((r) => ({ username: r.username, ts: r.ts }));
  } catch {}
  const since = Math.max(0, int(b.since) || 0);
  await ensureNotifSender(env);
  const rawNotifs = await all(
    env,
    `SELECT id, ts, title, body, sender FROM notifications
     WHERE id > ?1 AND (
       (target='user' AND username_lc=?2) OR
       (ts >= ?3 AND (target='all' OR (target='staff' AND ?4=1) OR (target='verified' AND ?5=1)))
     ) ORDER BY id LIMIT ${MAX_SYNC_NOTIFS}`,
    since, lc, row.created, row.staff ? 1 : 0, row.verified ? 1 : 0
  );
  // Pengirim siaran: username + versi foto profilnya, supaya app bisa menampilkan foto pengirim di notifikasi.
  const senderLcs = [...new Set(rawNotifs.map((n) => (n.sender || "").toLowerCase()).filter(Boolean))];
  const senderAv = await avatarVersions(env, senderLcs);
  const notifs = rawNotifs.map((n) => {
    const from = n.sender ? String(n.sender) : null;
    return {
      id: n.id, ts: n.ts, title: n.title, body: n.body,
      from, from_av: from ? (senderAv[from.toLowerCase()] || 0) : 0,
    };
  });

  return json({
    ok: true,
    status: "ok",
    banned: false,
    grants: {
      verified: !!row.verified,
      official: !!row.official,
      badges: csv(row.badges),
      effects: csv(row.effects),
      listener_no: row.listener_no,
      rank: row.rank,
      tags: tg.tags,
      checks: tg.checks,
      check_color: tg.check_color || "",
      flame,
    },
    owner,
    notifications: notifs,
    friend_requests: friendRequests,
    alerts: await buildAlerts(env, lc),
  });
}

/* ---------------- untuk panel admin ---------------- */

export async function adminOverview(env) {
  const now = Date.now();
  const today = new Date(now).toISOString().slice(0, 10);
  const d7 = new Date(now - 6 * 86400000).toISOString();
  const online = new Date(now - ONLINE_MS).toISOString();
  const [a] = await all(
    env,
    `SELECT COUNT(*) AS total,
       SUM(staff) AS staff, SUM(verified) AS verified, SUM(banned) AS banned, SUM(official) AS official,
       SUM(CASE WHEN substr(last_seen,1,10)=?1 THEN 1 ELSE 0 END) AS active_today,
       SUM(CASE WHEN last_seen>=?2 THEN 1 ELSE 0 END) AS active_7d,
       SUM(CASE WHEN last_seen>=?3 THEN 1 ELSE 0 END) AS online,
       SUM(CASE WHEN substr(created,1,10)=?1 THEN 1 ELSE 0 END) AS new_today
     FROM accounts`,
    today, d7, online
  );
  // Perangkat aktif = instalasi yang membuka app dalam 30 hari terakhir. Instalasi lama (instal ulang, hapus data)
  // tetap ada di tabel users, jadi jumlah totalnya dilaporkan terpisah dan tidak dipakai sebagai "perangkat".
  const since30 = new Date(now - 30 * 86400000).toISOString();
  const [inst] = await all(env, "SELECT COUNT(*) AS n FROM users WHERE last_seen>=?1", since30);
  const [instAll] = await all(env, "SELECT COUNT(*) AS n FROM users");
  const [notif] = await all(env, "SELECT COUNT(*) AS n FROM notifications");
  const recent = await all(env, "SELECT * FROM accounts ORDER BY created DESC LIMIT 5");
  const n = (v) => v || 0;
  return {
    accounts: n(a.total), staff: n(a.staff), verified: n(a.verified), banned: n(a.banned), official: n(a.official),
    active_today: n(a.active_today), active_7d: n(a.active_7d), online: n(a.online), new_today: n(a.new_today),
    installs: inst.n, installs_total: instAll.n, notifications: notif.n,
    sync_ready: true,
    recent: recent.map(publicUser),
  };
}

export async function adminUsers(env, url) {
  const q = (url.searchParams.get("q") || "").trim().toLowerCase().replace(/^@/, "").replace(/[%_]/g, "");
  const f = url.searchParams.get("f") || "all";
  const limit = Math.min(100, Math.max(1, int(Number(url.searchParams.get("limit"))) || 50));
  const offset = Math.max(0, int(Number(url.searchParams.get("offset"))) || 0);
  const where = [];
  const args = [];
  if (q) { where.push("username_lc LIKE ?"); args.push(`%${q}%`); }
  if (f === "staff") where.push("staff=1");
  else if (f === "verified") where.push("verified=1");
  else if (f === "banned") where.push("banned=1");
  else if (f === "effects") where.push("effects<>''");
  else if (f === "online") { where.push("last_seen>=?"); args.push(new Date(Date.now() - ONLINE_MS).toISOString()); }
  const w = where.length ? "WHERE " + where.join(" AND ") : "";
  const rows = await all(env, `SELECT * FROM accounts ${w} ORDER BY last_seen DESC LIMIT ${limit} OFFSET ${offset}`, ...args);
  const [c] = await all(env, `SELECT COUNT(*) AS n FROM accounts ${w}`, ...args);
  return { total: c.n, users: await decorate(env, rows.map(publicUser)) };
}

export async function adminUserPatch(request, env) {
  let b;
  try { b = await readBody(request, 4000); } catch { return json({ error: "bad request" }, 400); }
  const lc = String(b.username || "").toLowerCase().replace(/^@/, "");
  const row = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
  if (!row) return json({ error: "Akun tidak ditemukan. Akun baru muncul setelah pemiliknya membuka app versi terbaru." }, 404);

  const set = [];
  const args = [];
  const add = (col, val) => { set.push(`${col}=?`); args.push(val); };
  if ("verified" in b) add("verified", flag(b.verified));
  if ("official" in b) add("official", flag(b.official));
  if ("staff" in b) add("staff", flag(b.staff));
  if ("effects" in b) add("effects", pick(b.effects, EFFECTS).join(","));
  if ("badges" in b) add("badges", pick(b.badges, BADGES).join(","));
  if ("listener_no" in b) {
    const v = int(Number(b.listener_no));
    add("listener_no", v && v > 0 ? v : null);
  }
  if ("rank" in b) {
    const v = int(Number(b.rank));
    add("rank", v && v > 0 ? v : null);
  }
  if ("note" in b) add("note", clip(String(b.note || ""), 200) || null);
  if ("banned" in b) {
    add("banned", flag(b.banned));
    add("ban_reason", b.banned ? clip(String(b.ban_reason || ""), 200) || null : null);
    add("banned_at", b.banned ? new Date().toISOString() : null);
  }
  if (b.reset_secret) add("secret_hash", "");
  const hasTags = "tags" in b, hasChecks = "checks" in b, hasCheckColor = "check_color" in b;
  if (!set.length && !hasTags && !hasChecks && !hasCheckColor) return json({ error: "tidak ada perubahan" }, 400);
  if (hasTags || hasChecks || hasCheckColor) {
    await ensureTags(env);
    const cur = (await tagMap(env, [lc]))[lc] || { tags: [], checks: 0, check_color: "" };
    const tags = hasTags ? cleanTags(b.tags) : cur.tags;
    // Hanya satu centang verifikasi standar (0 atau 1). Pilihan 2-5 sudah dihapus.
    const checks = hasChecks ? Math.max(0, Math.min(1, int(Number(b.checks)) || 0)) : cur.checks;
    // Warna centang bebas, dipilih owner/admin (#RRGGBB). Kosong = kembali ke biru bawaan.
    const checkColor = hasCheckColor ? cleanColor(b.check_color) : (cur.check_color || "");
    await env.DB.prepare("INSERT INTO account_tags (username_lc, tags, checks, check_color) VALUES (?1,?2,?3,?4) ON CONFLICT(username_lc) DO UPDATE SET tags=?2, checks=?3, check_color=?4").bind(lc, JSON.stringify(tags), checks, checkColor).run();
  }
  if (!set.length) {
    const fresh0 = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
    return json({ ok: true, user: (await decorate(env, [publicUser(fresh0)]))[0] });
  }
  args.push(lc);
  await env.DB.prepare(`UPDATE accounts SET ${set.join(", ")} WHERE username_lc=?`).bind(...args).run();
  const fresh = (await all(env, "SELECT * FROM accounts WHERE username_lc=?", lc))[0];
  return json({ ok: true, user: (await decorate(env, [publicUser(fresh)]))[0] });
}

export async function adminUserDelete(request, env) {
  let b;
  try { b = await readBody(request, 1000); } catch { return json({ error: "bad request" }, 400); }
  const lc = String(b.username || "").toLowerCase().replace(/^@/, "");
  await env.DB.batch([
    env.DB.prepare("DELETE FROM accounts WHERE username_lc=?").bind(lc),
    env.DB.prepare("DELETE FROM notifications WHERE username_lc=?").bind(lc),
    env.DB.prepare("DELETE FROM friends WHERE a_lc=?1 OR b_lc=?1").bind(lc),
  ]);
  try { await env.DB.prepare("DELETE FROM account_avatar WHERE username_lc=?").bind(lc).run(); } catch {}
  return json({ ok: true });
}

export async function adminNotify(request, env) {
  let b;
  try { b = await readBody(request, 3000); } catch { return json({ error: "bad request" }, 400); }
  const target = String(b.target || "");
  const title = clip(String(b.title || "").trim(), 80);
  const body = clip(String(b.body || "").trim(), 300);
  if (!TARGETS.includes(target)) return json({ error: "penerima tidak valid" }, 400);
  if (!title || !body) return json({ error: "judul dan isi wajib diisi" }, 400);
  let lc = null;
  if (target === "user") {
    lc = String(b.username || "").toLowerCase().replace(/^@/, "");
    const row = (await all(env, "SELECT username_lc FROM accounts WHERE username_lc=?", lc))[0];
    if (!row) return json({ error: "Akun tidak ditemukan" }, 404);
  }
  // Pengirim: owner (OWNER_USERNAME) secara default, supaya notifikasi "dari ZANN" memakai foto akun ZANN.
  await ensureNotifSender(env);
  const sender = String(b.from || env.OWNER_USERNAME || "").trim().replace(/^@/, "").slice(0, 20) || null;
  const r = await env.DB.prepare("INSERT INTO notifications (ts, target, username_lc, title, body, sender) VALUES (?,?,?,?,?,?)")
    .bind(new Date().toISOString(), target, lc, title, body, sender).run();
  // simpan maksimal 300 siaran terakhir
  await env.DB.prepare("DELETE FROM notifications WHERE id NOT IN (SELECT id FROM notifications ORDER BY id DESC LIMIT 300)").run();
  return json({ ok: true, id: r.meta && r.meta.last_row_id });
}

export async function adminNotifications(env) {
  const rows = await all(env, "SELECT id, ts, target, username_lc, title, body FROM notifications ORDER BY id DESC LIMIT 50");
  return { notifications: rows };
}

export async function adminNotificationDelete(request, env) {
  let b;
  try { b = await readBody(request, 500); } catch { return json({ error: "bad request" }, 400); }
  await env.DB.prepare("DELETE FROM notifications WHERE id=?").bind(int(Number(b.id)) || 0).run();
  return json({ ok: true });
}
