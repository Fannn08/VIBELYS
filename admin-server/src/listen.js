// Dengar bersama: host mengundang seorang teman, teman menerima, lalu host mengirim lagu dan posisinya.
// Satu host hanya punya satu ruang. Setiap panggilan membuktikan pemilik akun lewat username + rahasia.

import { json, readBody, authIngest, all, sha256, clip } from "./util.js";

const USERNAME_RE = /^[A-Za-z0-9_.]{3,20}$/;
const SECRET_RE = /^[0-9a-f]{32,64}$/;

let listenReady = false;
async function ensureListen(env) {
  if (listenReady) return;
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS listen_room (host_lc TEXT PRIMARY KEY, guest_lc TEXT, accepted INTEGER NOT NULL DEFAULT 0, state TEXT, ts TEXT NOT NULL DEFAULT '')"
  ).run();
  listenReady = true;
}

async function me(request, env) {
  if (!authIngest(request, env)) return { err: json({ error: "unauthorized" }, 401) };
  let b;
  try { b = await readBody(request, 4000); } catch { return { err: json({ error: "bad request" }, 400) }; }
  if (!b || typeof b.u !== "string" || !USERNAME_RE.test(b.u) || typeof b.s !== "string" || !SECRET_RE.test(b.s)) {
    return { err: json({ error: "bad request" }, 400) };
  }
  const lc = b.u.toLowerCase();
  const row = (await all(env, "SELECT secret_hash, banned FROM accounts WHERE username_lc=?", lc))[0];
  if (!row || row.secret_hash !== (await sha256(b.s))) return { err: json({ error: "not registered" }, 403) };
  if (row.banned) return { err: json({ error: "banned" }, 403) };
  return { lc, b };
}

async function areFriends(env, x, y) {
  const r = (await all(env, "SELECT status FROM friends WHERE ((a_lc=?1 AND b_lc=?2) OR (a_lc=?2 AND b_lc=?1))", x, y))[0];
  return !!r && r.status === "accepted";
}

/** POST /v1/listen/invite {u,s,to} -> undang teman ke ruang dengar bersama milik kita. */
export async function listenInvite(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  await ensureListen(env);
  const to = typeof m.b.to === "string" ? m.b.to.toLowerCase() : "";
  if (!to || to === m.lc || !(await areFriends(env, m.lc, to))) return json({ error: "not friends" }, 403);
  await env.DB.prepare(
    "INSERT INTO listen_room (host_lc, guest_lc, accepted, state, ts) VALUES (?1,?2,0,NULL,?3) ON CONFLICT(host_lc) DO UPDATE SET guest_lc=?2, accepted=0, state=NULL, ts=?3"
  ).bind(m.lc, to, new Date().toISOString()).run();
  return json({ ok: true });
}

/** POST /v1/listen/join {u,s,host} -> terima undangan dari host. */
export async function listenJoin(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  await ensureListen(env);
  const host = typeof m.b.host === "string" ? m.b.host.toLowerCase() : "";
  await env.DB.prepare("UPDATE listen_room SET accepted=1 WHERE host_lc=?1 AND guest_lc=?2").bind(host, m.lc).run();
  return json({ ok: true });
}

/** POST /v1/listen/state {u,s,id,title,artist,artwork,position,playing,sentAt} -> host melaporkan lagu dan posisi. */
export async function listenState(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  await ensureListen(env);
  const b = m.b;
  if (typeof b.id !== "string" || !b.id) return json({ error: "bad request" }, 400);
  const state = JSON.stringify({
    id: clip(String(b.id), 80),
    title: clip(String(b.title || ""), 160),
    artist: clip(String(b.artist || ""), 160),
    artwork: clip(String(b.artwork || ""), 400),
    position: Math.max(0, Math.floor(Number(b.position) || 0)),
    playing: !!b.playing,
    sentAt: Date.now(),
  });
  await env.DB.prepare("UPDATE listen_room SET state=?2, ts=?3 WHERE host_lc=?1 AND accepted=1").bind(m.lc, state, new Date().toISOString()).run();
  return json({ ok: true });
}

/** POST /v1/listen/status {u,s} -> peran kita (host/guest/none) dan status ruang terakhir. */
export async function listenStatus(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  await ensureListen(env);
  const rows = await all(env, "SELECT host_lc, guest_lc, accepted, state FROM listen_room WHERE host_lc=?1 OR guest_lc=?1", m.lc);
  const r = rows.find((x) => x.host_lc === m.lc) || rows.find((x) => x.guest_lc === m.lc);
  if (!r) return json({ role: "none" });
  const role = r.host_lc === m.lc ? "host" : "guest";
  let state = null;
  if (r.state) { try { state = JSON.parse(r.state); } catch { state = null; } }
  return json({
    role,
    host: r.host_lc,
    guest: r.guest_lc || null,
    accepted: !!r.accepted,
    state,
  });
}

/** POST /v1/listen/leave {u,s} -> host menutup ruang, atau tamu keluar dari ruang. */
export async function listenLeave(request, env) {
  const m = await me(request, env); if (m.err) return m.err;
  await ensureListen(env);
  await env.DB.prepare("DELETE FROM listen_room WHERE host_lc=?1").bind(m.lc).run();
  await env.DB.prepare("UPDATE listen_room SET guest_lc=NULL, accepted=0, state=NULL WHERE guest_lc=?1").bind(m.lc).run();
  return json({ ok: true });
}
