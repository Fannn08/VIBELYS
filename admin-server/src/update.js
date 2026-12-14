// Update OTA VIBELYS langsung dari Worker ini (tanpa GitHub).
// APK disimpan di bucket R2 (binding "APK"), metadata rilis di D1 (tabel app_releases).
//
//  App   : POST/GET /v1/update/latest            -> rilis terbaru (versi, catatan, ukuran, sha256, alamat unduh)
//          GET      /v1/update/apk/<versi>       -> streaming APK (mendukung Range, Content-Length untuk progress bar)
//  Owner : PUT      /admin/api/release/apk?version=2.1.18&sha256=<hex>   (body = berkas .apk mentah)
//          POST     /admin/api/release  {version, version_code, notes, published}
//          GET      /admin/api/releases
//
// Semua endpoint app memakai kunci x-zann-key yang sama dengan endpoint lain. Keamanan instalasi sebenarnya ada di app:
// APK hanya dipasang kalau sha256-nya cocok DAN tanda tangannya sama dengan app yang terpasang.

import { json, readBody, authIngest, all } from "./util.js";

const VERSION_RE = /^[0-9]{1,3}(\.[0-9]{1,3}){1,3}(-[A-Za-z0-9.]{1,16})?$/;
const SHA_RE = /^[0-9a-f]{64}$/;
const MAX_NOTES = 4000;
const keyOf = (version) => `apk/VIBELYS-${version}.apk`;

let ready = false;
async function ensure(env) {
  if (ready) return;
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS app_releases (version TEXT PRIMARY KEY, version_code INTEGER NOT NULL, notes TEXT NOT NULL DEFAULT '', apk_key TEXT NOT NULL, size INTEGER NOT NULL, sha256 TEXT NOT NULL, created INTEGER NOT NULL, published INTEGER NOT NULL DEFAULT 1)"
  ).run();
  await env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_rel_code ON app_releases(version_code)").run();
  ready = true;
}

const view = (r) => ({
  version: r.version,
  version_code: r.version_code,
  notes: r.notes,
  size: r.size,
  sha256: r.sha256,
  url: `/v1/update/apk/${r.version}`,
  created: r.created,
});

/** GET|POST /v1/update/latest[?vc=<versionCode>] -> {ok, release|null}. */
export async function updateLatest(request, env) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  await ensure(env);
  const r = (await all(env, "SELECT * FROM app_releases WHERE published=1 ORDER BY version_code DESC, created DESC LIMIT 1"))[0];
  return json({ ok: true, release: r ? view(r) : null });
}

/** GET /v1/update/apk/<versi> -> APK dari R2, dengan dukungan Range (lanjut unduh) dan Content-Length. */
export async function updateApk(request, env, version) {
  if (!authIngest(request, env)) return json({ error: "unauthorized" }, 401);
  if (!env.APK) return json({ error: "R2 belum dipasang (binding APK)" }, 503);
  if (!VERSION_RE.test(version)) return json({ error: "bad version" }, 400);
  await ensure(env);
  const r = (await all(env, "SELECT * FROM app_releases WHERE version=? AND published=1", version))[0];
  if (!r) return json({ error: "not found" }, 404);
  const obj = await env.APK.get(r.apk_key, { range: request.headers });
  if (!obj) return json({ error: "not found" }, 404);

  const h = new Headers();
  h.set("content-type", "application/vnd.android.package-archive");
  h.set("accept-ranges", "bytes");
  h.set("cache-control", "private, no-store");
  h.set("etag", obj.httpEtag);
  h.set("content-disposition", `attachment; filename="VIBELYS-${r.version}.apk"`);
  let status = 200;
  // R2 bisa mengisi obj.range walau tidak ada header Range: 206 hanya kalau app memang memintanya
  if (request.headers.has("range") && obj.range) {
    const offset = obj.range.offset || 0;
    const length = obj.range.length != null ? obj.range.length : obj.size - offset;
    status = 206;
    h.set("content-range", `bytes ${offset}-${offset + length - 1}/${obj.size}`);
    h.set("content-length", String(length));
  } else {
    h.set("content-length", String(obj.size));
  }
  if (request.method === "HEAD") return new Response(null, { status, headers: h });
  return new Response(obj.body, { status, headers: h });
}

/** PUT /admin/api/release/apk?version=2.1.18&sha256=<hex>  (hanya owner). R2 sendiri menolak unggahan kalau sha256 tidak cocok. */
export async function adminReleaseUpload(request, env, url) {
  if (!env.APK) return json({ error: "R2 belum dipasang (binding APK)" }, 503);
  const version = String(url.searchParams.get("version") || "");
  const sha = String(url.searchParams.get("sha256") || "").toLowerCase();
  if (!VERSION_RE.test(version)) return json({ error: "Versi tidak valid (contoh 2.1.18)" }, 400);
  if (!SHA_RE.test(sha)) return json({ error: "sha256 wajib (64 hex)" }, 400);
  if (!request.body) return json({ error: "Body kosong" }, 400);
  try {
    const put = await env.APK.put(keyOf(version), request.body, {
      sha256: sha,
      httpMetadata: { contentType: "application/vnd.android.package-archive" },
      customMetadata: { sha256: sha, version },
    });
    return json({ ok: true, key: put.key, size: put.size });
  } catch (e) {
    return json({ error: "Unggah gagal (sha256 tidak cocok / berkas terlalu besar): " + String((e && e.message) || e).slice(0, 120) }, 400);
  }
}

/** POST /admin/api/release {version, version_code, notes, published} -> daftarkan / umumkan rilis (APK harus sudah diunggah). */
export async function adminReleasePublish(request, env) {
  if (!env.APK) return json({ error: "R2 belum dipasang (binding APK)" }, 503);
  let b;
  try { b = await readBody(request, 12000); } catch { return json({ error: "bad request" }, 400); }
  const version = String((b && b.version) || "");
  const code = Math.trunc(Number(b && b.version_code));
  if (!VERSION_RE.test(version)) return json({ error: "Versi tidak valid" }, 400);
  if (!Number.isFinite(code) || code <= 0) return json({ error: "version_code wajib (angka > 0)" }, 400);
  const head = await env.APK.head(keyOf(version));
  if (!head) return json({ error: "APK versi ini belum diunggah" }, 404);
  const sha = String((head.customMetadata && head.customMetadata.sha256) || "").toLowerCase();
  if (!SHA_RE.test(sha)) return json({ error: "sha256 tidak ada di metadata APK; unggah ulang" }, 400);
  const notes = String((b && b.notes) || "").slice(0, MAX_NOTES);
  const published = b && b.published === false ? 0 : 1;
  await ensure(env);
  await env.DB.prepare(
    "INSERT INTO app_releases (version, version_code, notes, apk_key, size, sha256, created, published) VALUES (?1,?2,?3,?4,?5,?6,?7,?8) ON CONFLICT(version) DO UPDATE SET version_code=?2, notes=?3, apk_key=?4, size=?5, sha256=?6, published=?8"
  ).bind(version, code, notes, keyOf(version), head.size, sha, Date.now(), published).run();
  return json({ ok: true, version, version_code: code, size: head.size, sha256: sha, published: !!published });
}

/** GET /admin/api/releases */
export async function adminReleaseList(env) {
  await ensure(env);
  const rows = await all(env, "SELECT * FROM app_releases ORDER BY version_code DESC LIMIT 30");
  return { releases: rows.map((r) => ({ ...view(r), published: !!r.published })) };
}
