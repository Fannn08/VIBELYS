// VIBELYS admin: menerima ping anonim dari APK dan menampilkan statistiknya di /admin.
// Tidak menyimpan IP, nama, akun, atau lagu. Hanya ID acak per instalasi, versi app, model HP, bahasa, negara.

import { ADMIN_HTML } from "./admin.js";

import {
  handleSync, adminOverview, adminUsers, adminUserPatch, adminUserDelete,
  adminNotify, adminNotifications, adminNotificationDelete,
} from "./accounts.js";
import { json, clip, int, dayOf, readBody, authIngest, all } from "./util.js";
import { authAdmin, can, protectedTarget, adminLogin, adminMe, adminLogout, adminList, adminUpsert, adminRemove } from "./admins.js";
import { avatarSet, avatarGet, bannerSet, bannerGet, bannerVideoSet, bannerVideoGet } from "./friends.js";
import { recoverRequest, recoverConfirm, emailStatus, emailSet, emailVerify, adminRecover, adminMailTest } from "./recovery.js";
import { friendsSearch, friendsAdd, friendsRespond, friendsRemove, friendsList, friendsProfile, friendsPresence } from "./friends.js";
import { authLogin } from "./auth.js";
import { googleRoute } from "./google.js";
import { ownerFlameSet, adminFlameSet } from "./flame.js";
import { updateLatest, updateApk, adminReleaseUpload, adminReleasePublish, adminReleaseList } from "./update.js";
import { profileMine } from "./profile.js";
import { pushRegister, pushUnregister } from "./push.js";
import { chatRooms, chatMessages, chatSend, chatMedia, chatWallSet, chatWallGet, chatDelete } from "./chat.js";
import { listenInvite, listenJoin, listenState, listenStatus, listenLeave } from "./listen.js";
import { roomCreate, roomJoin, roomList, roomLeave, roomState, roomKick, roomMute, roomTransfer, roomMic, roomVoice, roomWatch, roomChatSend, roomChatList, roomChatImage, roomChatMedia } from "./room.js";

const DAY_MS = 86400000;
const ID_RE = /^[0-9a-f-]{32,40}$/i;
const EVENT_RE = /^[a-z0-9_]{1,32}$/;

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
  // Sebaran model HP hanya dari perangkat yang aktif 30 hari terakhir (sama dengan kartu "Perangkat aktif").
  const devices = await all(env, "SELECT COALESCE(device,'?') AS k, COUNT(*) AS n FROM users WHERE substr(last_seen,1,10)>=? GROUP BY 1 ORDER BY n DESC LIMIT 12", d30);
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
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const { pathname } = url;

    if (request.method === "POST" && pathname === "/v1/ping") return handlePing(request, env);
    if (request.method === "POST" && pathname === "/v1/crash") return handleCrash(request, env);
    if (request.method === "POST" && pathname === "/v1/sync") return handleSync(request, env);
    if (request.method === "POST" && pathname === "/v1/recover/request") return recoverRequest(request, env);
    if (request.method === "POST" && pathname === "/v1/recover/confirm") return recoverConfirm(request, env);
    if (request.method === "POST" && pathname === "/v1/auth/email-status") return emailStatus(request, env);
    if (request.method === "POST" && pathname === "/v1/auth/email-set") return emailSet(request, env);
    if (request.method === "POST" && pathname === "/v1/auth/email-verify") return emailVerify(request, env);
    if (request.method === "POST" && pathname === "/v1/avatar/set") return avatarSet(request, env);
    if (request.method === "GET" && pathname.startsWith("/v1/avatar/")) return avatarGet(request, env, pathname.slice(11));
    if (request.method === "POST" && pathname === "/v1/banner/set") return bannerSet(request, env);
    if (request.method === "POST" && pathname === "/v1/banner/video") return bannerVideoSet(request, env);
    if (request.method === "GET" && pathname.startsWith("/v1/banner/video/")) return bannerVideoGet(request, env, pathname.slice(17));
    if (request.method === "GET" && pathname.startsWith("/v1/banner/")) return bannerGet(request, env, pathname.slice(11));
    if (request.method === "POST" && pathname === "/v1/friends/search") return friendsSearch(request, env);
    if (request.method === "POST" && pathname === "/v1/friends/add") return friendsAdd(request, env, ctx);
    if (request.method === "POST" && pathname === "/v1/friends/respond") return friendsRespond(request, env, ctx);
    if (request.method === "POST" && pathname === "/v1/friends/remove") return friendsRemove(request, env);
    if (request.method === "POST" && pathname === "/v1/friends/list") return friendsList(request, env);
    if (request.method === "POST" && pathname === "/v1/friends/profile") return friendsProfile(request, env);
    if (request.method === "POST" && pathname === "/v1/friends/presence") return friendsPresence(request, env);
    if (request.method === "POST" && pathname === "/v1/auth/login") return authLogin(request, env);
    if (request.method === "POST" && pathname === "/v1/profile/mine") return profileMine(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/rooms") return chatRooms(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/messages") return chatMessages(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/send") return chatSend(request, env, ctx);
    if (request.method === "POST" && pathname === "/v1/push/register") return pushRegister(request, env);
    if (request.method === "POST" && pathname === "/v1/push/unregister") return pushUnregister(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/media") return chatMedia(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/wall/set") return chatWallSet(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/wall/get") return chatWallGet(request, env);
    if (request.method === "POST" && pathname === "/v1/chat/delete") return chatDelete(request, env);
    if (request.method === "POST" && pathname === "/v1/listen/invite") return listenInvite(request, env);
    if (request.method === "POST" && pathname === "/v1/listen/join") return listenJoin(request, env);
    if (request.method === "POST" && pathname === "/v1/listen/state") return listenState(request, env);
    if (request.method === "POST" && pathname === "/v1/listen/status") return listenStatus(request, env);
    if (request.method === "POST" && pathname === "/v1/listen/leave") return listenLeave(request, env);
    if (request.method === "POST" && pathname === "/v1/room/create") return roomCreate(request, env);
    if (request.method === "POST" && pathname === "/v1/room/join") return roomJoin(request, env);
    if (request.method === "POST" && pathname === "/v1/room/list") return roomList(request, env);
    if (request.method === "POST" && pathname === "/v1/room/leave") return roomLeave(request, env);
    if (request.method === "POST" && pathname === "/v1/room/state") return roomState(request, env);
    if (request.method === "POST" && pathname === "/v1/room/kick") return roomKick(request, env);
    if (request.method === "POST" && pathname === "/v1/room/mute") return roomMute(request, env);
    if (request.method === "POST" && pathname === "/v1/room/transfer") return roomTransfer(request, env);
    if (request.method === "POST" && pathname === "/v1/room/mic") return roomMic(request, env);
    if (request.method === "POST" && pathname === "/v1/room/voice") return roomVoice(request, env);
    if (request.method === "POST" && pathname === "/v1/room/watch") return roomWatch(request, env);
    if (request.method === "POST" && pathname === "/v1/room/chat/send") return roomChatSend(request, env);
    if (request.method === "POST" && pathname === "/v1/room/chat/list") return roomChatList(request, env);
    if (request.method === "POST" && pathname === "/v1/room/chat/image") return roomChatImage(request, env);
    if (request.method === "POST" && pathname === "/v1/room/chat/media") return roomChatMedia(request, env);

    if (request.method === "POST" && pathname === "/v1/owner/flame") return ownerFlameSet(request, env, ctx);
    // Masuk dengan Google + akun, username, cadangan awan (src/google.js)
    const g = await googleRoute(request, env, url);
    if (g) return g;
    if ((request.method === "POST" || request.method === "GET") && pathname === "/v1/update/latest") return updateLatest(request, env);
    if ((request.method === "GET" || request.method === "HEAD") && pathname.startsWith("/v1/update/apk/")) return updateApk(request, env, decodeURIComponent(pathname.slice(15)));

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
    if (request.method === "POST" && pathname === "/admin/api/login") return adminLogin(request, env);
    if (pathname.startsWith("/admin/api/")) {
      const who = await authAdmin(request, env);
      if (!who) return json({ error: "unauthorized" }, 401);
      const get = request.method === "GET";
      const post = request.method === "POST";
      const deny = () => json({ error: "Kamu tidak punya izin untuk ini" }, 403);
      try {
        if (get && pathname === "/admin/api/me") return await adminMe(who);
        if (post && pathname === "/admin/api/logout") return await adminLogout(request, env);
        if (get && pathname === "/admin/api/stats") return can(who, "stats") ? json(await handleStats(env)) : deny();
        if (get && pathname === "/admin/api/overview") return json(await adminOverview(env));
        if (get && pathname === "/admin/api/users") return json(await adminUsers(env, url));
        if (post && pathname === "/admin/api/user") {
          if (!can(who, "users")) return deny();
          const raw = await request.clone().json().catch(() => ({}));
          const lc = String(raw.username || "").toLowerCase().replace(/^@/, "");
          if ("banned" in raw && !can(who, "ban")) return deny();
          if (("staff" in raw || "official" in raw) && who.role !== "owner") return deny();
          // Fase 3: animasi (pfx_), sampul eksklusif (cvr_), dan warna centang HANYA bisa diatur owner. Admin lain boleh mengirim
          // daftar efek lengkap (panel selalu mengirim semuanya), asalkan bagian pfx_/cvr_ tidak berubah dari yang tersimpan.
          if (who.role !== "owner") {
            if ("check_color" in raw) return json({ error: "Warna centang hanya bisa diatur owner" }, 403);
            if ("effects" in raw) {
              const cur = (await all(env, "SELECT effects FROM accounts WHERE username_lc=?", lc))[0];
              const ownerKey = (k) => k.startsWith("pfx_") || k.startsWith("cvr_");
              const before = new Set(String((cur && cur.effects) || "").split(",").filter((k) => k && ownerKey(k)));
              const after = new Set((Array.isArray(raw.effects) ? raw.effects : []).map(String).filter(ownerKey));
              const same = before.size === after.size && [...before].every((k) => after.has(k));
              if (!same) return json({ error: "Animasi dan sampul eksklusif hanya bisa diberikan owner" }, 403);
            }
          }
          if (await protectedTarget(env, who, lc)) return json({ error: "Akun owner/admin hanya bisa diubah owner" }, 403);
          return await adminUserPatch(request, env);
        }
        if (post && pathname === "/admin/api/recover") return can(who, "recover") ? await adminRecover(request, env) : deny();
        if (post && pathname === "/admin/api/mail-test") return can(who, "recover") ? await adminMailTest(request, env) : deny();
        if (post && pathname === "/admin/api/user/delete") {
          if (!can(who, "delete")) return deny();
          const raw = await request.clone().json().catch(() => ({}));
          if (await protectedTarget(env, who, String(raw.username || "").toLowerCase().replace(/^@/, ""))) return json({ error: "Akun owner/admin hanya bisa dihapus owner" }, 403);
          return await adminUserDelete(request, env);
        }
        if (post && pathname === "/admin/api/notify") return can(who, "notify") ? await adminNotify(request, env) : deny();
        if (get && pathname === "/admin/api/notifications") return can(who, "notify") ? json(await adminNotifications(env)) : deny();
        if (post && pathname === "/admin/api/notifications/delete") return can(who, "notify") ? await adminNotificationDelete(request, env) : deny();
        // Hanya owner: API Streak + rilis update OTA.
        if (post && pathname === "/admin/api/flame") return who.role === "owner" ? await adminFlameSet(request, env, who, ctx) : deny();
        if (get && pathname === "/admin/api/releases") return who.role === "owner" ? json(await adminReleaseList(env)) : deny();
        if (post && pathname === "/admin/api/release") return who.role === "owner" ? await adminReleasePublish(request, env) : deny();
        if (request.method === "PUT" && pathname === "/admin/api/release/apk") return who.role === "owner" ? await adminReleaseUpload(request, env, url) : deny();
        // Hanya owner: kelola admin/staf.
        if (get && pathname === "/admin/api/admins") return who.role === "owner" ? json(await adminList(env)) : deny();
        if (post && pathname === "/admin/api/admins") return who.role === "owner" ? await adminUpsert(request, env, who) : deny();
        if (post && pathname === "/admin/api/admins/delete") return who.role === "owner" ? await adminRemove(request, env) : deny();
      } catch (e) {
        return json({ error: "server: " + String((e && e.message) || e).slice(0, 200) }, 500);
      }
      return json({ error: "not found" }, 404);
    }
    if (pathname === "/") return new Response("VIBELYS admin", { status: 200 });
    return new Response("Not found", { status: 404 });
  },
};
