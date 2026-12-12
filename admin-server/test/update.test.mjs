// Tes update OTA: rilis terbaru, unduh APK dengan Range, kunci app, unggah diverifikasi sha256.
// Jalankan: node --no-warnings admin-server/test/update.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { updateLatest, updateApk, adminReleaseUpload, adminReleasePublish, adminReleaseList } from "../src/update.js";

function fakeD1() {
  const db = new DatabaseSync(":memory:");
  const mk = (sql, args = []) => ({
    bind: (...a) => mk(sql, a),
    run: async () => { db.prepare(sql).run(...args); return {}; },
    all: async () => ({ results: db.prepare(sql).all(...args) }),
  });
  return { db, prepare: (sql) => mk(sql) };
}
// R2 palsu: put memverifikasi sha256 seperti R2 asli; get mendukung Range.
function fakeR2() {
  const store = new Map();
  return {
    async put(key, body, opts = {}) {
      const buf = Buffer.from(await new Response(body).arrayBuffer());
      if (opts.sha256 && createHash("sha256").update(buf).digest("hex") !== opts.sha256) throw new Error("checksum mismatch");
      store.set(key, { buf, meta: opts.customMetadata || {} });
      return { key, size: buf.length };
    },
    async head(key) { const o = store.get(key); return o ? { size: o.buf.length, customMetadata: o.meta } : null; },
    async get(key, opts = {}) {
      const o = store.get(key); if (!o) return null;
      const m = /bytes=(\d+)-(\d*)/.exec((opts.range && opts.range.get && opts.range.get("range")) || "");
      let buf = o.buf, range;
      if (m) { const off = +m[1]; const end = m[2] ? +m[2] : o.buf.length - 1; buf = o.buf.subarray(off, end + 1); range = { offset: off, length: buf.length }; }
      return { size: o.buf.length, body: new Response(buf).body, httpEtag: '"e"', range, writeHttpMetadata() {} };
    },
  };
}
const env = { DB: fakeD1(), APK: fakeR2(), INGEST_KEY: "K" };
let n = 0; const pass = (name) => console.log("ok ", ++n, name);
const get = (path, key = "K", headers = {}) => new Request("http://x" + path, { headers: { "x-zann-key": key, ...headers } });

// Belum ada rilis.
let res = await updateLatest(get("/v1/update/latest"), env);
assert.equal((await res.json()).release, null); pass("belum ada rilis = release null");
res = await updateLatest(get("/v1/update/latest", "salah"), env);
assert.equal(res.status, 401); pass("kunci app salah ditolak");

// Unggah APK palsu 1 MB dengan sha256 benar, lalu umumkan.
const apk = Buffer.alloc(1_000_000, 7);
const sha = createHash("sha256").update(apk).digest("hex");
const up = (version, sha256) => adminReleaseUpload(new Request("http://x/", { method: "PUT", body: apk }), env, new URL(`http://x/admin/api/release/apk?version=${version}&sha256=${sha256}`));
res = await up("2.1.18", "0".repeat(64)); assert.equal(res.status, 400); pass("sha256 salah menggagalkan unggahan");
res = await up("2.1.18", sha); assert.equal(res.status, 200); pass("unggah APK dengan sha256 benar");
res = await up("bukan-versi", sha); assert.equal(res.status, 400); pass("versi tidak valid ditolak");
const pub = (b) => adminReleasePublish(new Request("http://x/", { method: "POST", body: JSON.stringify(b) }), env);
res = await pub({ version: "9.9.9", version_code: 9 }); assert.equal(res.status, 404); pass("umumkan tanpa APK = 404");
res = await pub({ version: "2.1.18", version_code: 0 }); assert.equal(res.status, 400); pass("version_code wajib");
res = await pub({ version: "2.1.18", version_code: 2118, notes: "### Yang baru\n- API Streak" }); assert.equal(res.status, 200); pass("rilis diumumkan");

// App melihat rilis terbaru.
const rel = (await (await updateLatest(get("/v1/update/latest"), env)).json()).release;
assert.equal(rel.version, "2.1.18"); assert.equal(rel.size, 1_000_000); assert.equal(rel.sha256, sha); assert.equal(rel.url, "/v1/update/apk/2.1.18"); pass("latest memberi versi, ukuran, sha256, url relatif");

// Unduh penuh + Range.
res = await updateApk(get(rel.url), env, "2.1.18");
assert.equal(res.status, 200); assert.equal(res.headers.get("content-length"), "1000000");
assert.equal(res.headers.get("content-type"), "application/vnd.android.package-archive"); pass("unduh penuh punya Content-Length (untuk progress bar)");
res = await updateApk(get(rel.url, "K", { range: "bytes=100-199" }), env, "2.1.18");
assert.equal(res.status, 206); assert.equal(res.headers.get("content-range"), "bytes 100-199/1000000"); assert.equal((await res.arrayBuffer()).byteLength, 100); pass("Range (lanjut unduh) bekerja");
res = await updateApk(get(rel.url, "salah"), env, "2.1.18"); assert.equal(res.status, 401); pass("unduh tanpa kunci ditolak");
res = await updateApk(get("/x"), env, "1.0.0"); assert.equal(res.status, 404); pass("versi tidak ada = 404");

// Rilis lebih baru menggantikan; rilis yang di-unpublish tidak tampil.
await up("2.1.19", sha);
await pub({ version: "2.1.19", version_code: 2119, notes: "n" });
assert.equal((await (await updateLatest(get("/x"), env)).json()).release.version, "2.1.19"); pass("rilis terbaru = version_code terbesar");
await pub({ version: "2.1.19", version_code: 2119, published: false });
assert.equal((await (await updateLatest(get("/x"), env)).json()).release.version, "2.1.18"); pass("rilis yang ditarik tidak lagi ditawarkan");
assert.equal((await adminReleaseList(env)).releases.length, 2); pass("daftar rilis owner");
console.log("semua lulus:", n);
