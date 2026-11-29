// ZANN MUSIC admin: menerima ping anonim dari APK dan menampilkan statistiknya di /admin.
// Tidak menyimpan IP, nama, akun, atau lagu. Hanya ID acak per instalasi, versi app, model HP, bahasa, negara.

import { ADMIN_HTML } from "./admin.js";

const DAY_MS = 86400000;

const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extra },
  });

function safeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const x = enc.encode(a), y = enc.encode(b);
  let diff = x.length ^ y.length;
  const n = Math.max(x.length, y.length);
  for (let i = 0; i < n; i++) diff |= (x[i] || 0) ^ (y[i] || 0);
  return diff === 0;
}

const clip = (v, n) => (typeof v === "string" ? v.slice(0, n) : null);
const int = (v) => (Number.isFinite(v) ? Math.trunc(v) : null);
const dayOf = (ms) => new Date(ms).toISOString().slice(0, 10);
const ID_RE = /^[0-9a-f-]{32,40}$/i;
const EVENT_RE = /^[a-z0-9_]{1,32}$/;

async function readBody(request, limit) {
  const text = await request.text();
  if (text.length > limit) throw new Error("too large");
  return JSON.parse(text);
}

function authIngest(request, env) {
  return safeEqual(request.headers.get("x-zann-key") || "", env.INGEST_KEY || "\0");
}

function authAdmin(request, env) {
  const h = request.headers.get("authorization") || "";
  return safeEqual(h.replace(/^Bearer\s+/i, ""), env.ADMIN_TOKEN || "\0");
}

async function handlePing(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 4000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.id !== "string" || !ID_RE.test(b.id)) return json({ error: "bad id" }, 400);

  const now = Date.now();
  const day = dayOf(now);
  const iso = new Date(now).toISOString();
  const country = clip(request.cf && request.cf.country, 2);

  const stmts = [
    env.DB.prepare(
      `INSERT INTO users (id, first_seen, last_seen, version, version_code, sdk, device, lang, country, launches)
       VALUES (?1, ?2, ?2, ?3, ?4, ?5, ?6, ?7, ?8, 1)
       ON CONFLICT(id) DO UPDATE SET last_seen=?2, version=?3, version_code=?4, sdk=?5, device=?6, lang=?7,
         country=COALESCE(?8, country), launches=launches+1`
    ).bind(b.id, iso, clip(b.v, 24), int(b.vc), int(b.sdk), clip(b.device, 60), clip(b.lang, 12), country),
    env.DB.prepare("INSERT OR IGNORE INTO daily (day, id) VALUES (?1, ?2)").bind(day, b.id),
    env.DB.prepare(
      `INSERT INTO events (day, name, count) VALUES (?1, 'launches', 1)
       ON CONFLICT(day, name) DO UPDATE SET count=count+1`
    ).bind(day),
  ];

  // b.events: { plays: 12, zanntube_open: 2, ... } = jumlah sejak ping terakhir; b.flags: { discord: true, ... }
  const ev = b.events && typeof b.events === "object" ? Object.entries(b.events).slice(0, 20) : [];
  for (const [name, count] of ev) {
    const c = int(count);
    if (!EVENT_RE.test(name) || c === null || c <= 0 || c > 100000) continue;
    stmts.push(
      env.DB.prepare(
        `INSERT INTO events (day, name, count) VALUES (?1, ?2, ?3)
         ON CONFLICT(day, name) DO UPDATE SET count=count+?3`
      ).bind(day, name, c)
    );
  }
  const flags = b.flags && typeof b.flags === "object" ? Object.entries(b.flags).slice(0, 20) : [];
  for (const [name, on] of flags) {
    if (!EVENT_RE.test(name) || on !== true) continue;
    stmts.push(
      env.DB.prepare("INSERT OR IGNORE INTO daily_flags (day, name, id) VALUES (?1, ?2, ?3)").bind(day, name, b.id)
    );
  }
  await env.DB.batch(stmts);
  return json({ ok: true });
}

async function handleCrash(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  let b;
  try { b = await readBody(request, 12000); } catch { return json({ error: "bad request" }, 400); }
  if (!b || typeof b.id !== "string" || !ID_RE.test(b.id)) return json({ error: "bad id" }, 400);
  await env.DB.batch([
    env.DB.prepare(
      "INSERT INTO crashes (ts, install_id, version, device, sdk, message, trace) VALUES (?1,?2,?3,?4,?5,?6,?7)"
    ).bind(new Date().toISOString(), b.id, clip(b.v, 24), clip(b.device, 60), int(b.sdk), clip(b.message, 300), clip(b.trace, 6000)),
    // simpan maksimal 500 crash terakhir
    env.DB.prepare("DELETE FROM crashes WHERE id NOT IN (SELECT id FROM crashes ORDER BY id DESC LIMIT 500)"),
  ]);
  return json({ ok: true });
}

async function all(env, sql, ...args) {
  const r = await env.DB.prepare(sql).bind(...args).all();
  return r.results || [];
}

async function handleStats(env) {
  const now = Date.now();
  const today = dayOf(now);
  const d7 = dayOf(now - 6 * DAY_MS);
  const d30 = dayOf(now - 29 * DAY_MS);

  const [tot] = await all(env, "SELECT COUNT(*) AS n FROM users");
  const [new1] = await all(env, "SELECT COUNT(*) AS n FROM users WHERE substr(first_seen,1,10)=?", today);
  const [new7] = await all(env, "SELECT COUNT(*) AS n FROM users WHERE substr(first_seen,1,10)>=?", d7);
  const [dau] = await all(env, "SELECT COUNT(*) AS n FROM daily WHERE day=?", today);
  const [wau] = await all(env, "SELECT COUNT(DISTINCT id) AS n FROM daily WHERE day>=?", d7);
  const [mau] = await all(env, "SELECT COUNT(DISTINCT id) AS n FROM daily WHERE day>=?", d30);

  const dauSeries = await all(env, "SELECT day, COUNT(*) AS n FROM daily WHERE day>=? GROUP BY day ORDER BY day", d30);
  const newSeries = await all(env, "SELECT substr(first_seen,1,10) AS day, COUNT(*) AS n FROM users WHERE substr(first_seen,1,10)>=? GROUP BY 1 ORDER BY 1", d30);

  const versions = await all(env, "SELECT COALESCE(version,'?') AS k, COUNT(*) AS n FROM users GROUP BY 1 ORDER BY n DESC LIMIT 12");
  const sdks = await all(env, "SELECT COALESCE(sdk,0) AS k, COUNT(*) AS n FROM users GROUP BY 1 ORDER BY n DESC LIMIT 12");
  const devices = await all(env, "SELECT COALESCE(device,'?') AS k, COUNT(*) AS n FROM users GROUP BY 1 ORDER BY n DESC LIMIT 12");
  const countries = await all(env, "SELECT COALESCE(country,'?') AS k, COUNT(*) AS n FROM users GROUP BY 1 ORDER BY n DESC LIMIT 12");
  const langs = await all(env, "SELECT COALESCE(lang,'?') AS k, COUNT(*) AS n FROM users GROUP BY 1 ORDER BY n DESC LIMIT 8");

  const features = await all(
    env,
    "SELECT name AS k, SUM(count) AS n FROM events WHERE day>=? GROUP BY name ORDER BY n DESC LIMIT 30",
    d30
  );
  const featuresToday = await all(env, "SELECT name AS k, count AS n FROM events WHERE day=?", today);
  const flags = await all(env, "SELECT name AS k, COUNT(DISTINCT id) AS n FROM daily_flags WHERE day>=? GROUP BY name ORDER BY n DESC", d30);
  const flagsToday = await all(env, "SELECT name AS k, COUNT(*) AS n FROM daily_flags WHERE day=? GROUP BY name", today);

  const crashGroups = await all(
    env,
    `SELECT message AS k, COUNT(*) AS n, MAX(ts) AS last, MAX(version) AS version
     FROM crashes WHERE ts>=? GROUP BY message ORDER BY n DESC LIMIT 15`,
    new Date(now - 30 * DAY_MS).toISOString()
  );
  const crashes = await all(env, "SELECT id, ts, version, device, sdk, message, trace FROM crashes ORDER BY id DESC LIMIT 20");

  return {
    generated: new Date(now).toISOString(),
    totals: { users: tot.n, new_today: new1.n, new_7d: new7.n, dau: dau.n, wau: wau.n, mau: mau.n },
    dau_series: dauSeries,
    new_series: newSeries,
    versions, sdks, devices, countries, langs,
    features, features_today: featuresToday, flags, flags_today: flagsToday,
    crash_groups: crashGroups,
    crashes,
  };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const { pathname } = url;

    if (request.method === "POST" && pathname === "/v1/ping") return handlePing(request, env);
    if (request.method === "POST" && pathname === "/v1/crash") return handleCrash(request, env);

    if (request.method === "GET" && (pathname === "/admin" || pathname === "/admin/")) {
      return new Response(ADMIN_HTML, {
        headers: {
          "content-type": "text/html; charset=utf-8",
          "cache-control": "no-store",
          "x-robots-tag": "noindex",
          "content-security-policy": "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src data:",
        },
      });
    }
    if (request.method === "GET" && pathname === "/admin/api/stats") {
      if (!authAdmin(request, env)) return json({ error: "unauthorized" }, 401);
      return json(await handleStats(env));
    }
    if (pathname === "/") return new Response("ZANN MUSIC admin", { status: 200 });
    return new Response("Not found", { status: 404 });
  },
};
