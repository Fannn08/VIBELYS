// Tes API Streak dari owner: hanya owner, nilai/delta/cabut, validasi gaya, tampil di flameMap (profil/sync).
// Jalankan: node --no-warnings admin-server/test/flame.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { sha256 } from "../src/util.js";
import { ownerFlameSet, adminFlameSet, flameMap } from "../src/flame.js";

function fakeD1() {
  const db = new DatabaseSync(":memory:");
  const mk = (sql, args = []) => ({
    bind: (...a) => mk(sql, a),
    run: async () => { db.prepare(sql).run(...args); return {}; },
    all: async () => ({ results: db.prepare(sql).all(...args) }),
    _exec: () => db.prepare(sql).run(...args),
  });
  return { db, prepare: (sql) => mk(sql), batch: async (st) => { db.exec("BEGIN"); try { for (const s of st) s._exec(); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; } return []; } };
}
const DB = fakeD1();
const env = { DB, INGEST_KEY: "K", OWNER_USERNAME: "zann" };
DB.db.exec("CREATE TABLE accounts (username_lc TEXT PRIMARY KEY, username TEXT NOT NULL, secret_hash TEXT NOT NULL, banned INTEGER NOT NULL DEFAULT 0)");
const secrets = {};
for (const [i, name] of ["ZANN", "Bobby", "Carol"].entries()) {
  secrets[name] = String(i + 1).repeat(32);
  DB.db.prepare("INSERT INTO accounts (username_lc, username, secret_hash) VALUES (?, ?, ?)").run(name.toLowerCase(), name, await sha256(secrets[name]));
}
async function call(as, body, key = "K") {
  const req = new Request("http://x/", { method: "POST", headers: { "x-zann-key": key }, body: JSON.stringify({ u: as, s: secrets[as], ...body }) });
  const res = await ownerFlameSet(req, env, { waitUntil() {} });
  return { status: res.status, body: await res.json() };
}
let n = 0;
const pass = (name) => console.log("ok ", ++n, name);

// 1. Pengguna biasa ditolak.
let r = await call("Bobby", { to: "Carol", value: 50 });
assert.equal(r.status, 403); pass("non-owner ditolak");
assert.deepEqual(await flameMap(env, ["carol"]), {}); pass("tidak ada perubahan setelah ditolak");

// 2. Kunci app salah.
r = await call("ZANN", { to: "Carol", value: 50 }, "salah");
assert.equal(r.status, 401); pass("kunci app salah ditolak");

// 3. Owner menyetel nilai + gaya + label.
r = await call("ZANN", { to: "Carol", value: 120, style: "gold", label: "  LEGEND  " });
assert.equal(r.status, 200, JSON.stringify(r.body));
assert.deepEqual({ v: r.body.flame.v, s: r.body.flame.s, l: r.body.flame.l }, { v: 120, s: "gold", l: "LEGEND" }); pass("owner menyetel nilai, gaya, label");
let m = await flameMap(env, ["carol", "bobby"]);
assert.equal(m.carol.v, 120); assert.equal(m.bobby, undefined); pass("flameMap hanya akun yang punya api");

// 4. Delta menambah / mengurangi, tidak di bawah 0 dan tidak di atas batas.
r = await call("ZANN", { to: "Carol", delta: 5 }); assert.equal(r.body.flame.v, 125); pass("delta menambah");
r = await call("ZANN", { to: "Carol", delta: -1000 }); assert.equal(r.body.flame, null); pass("delta tidak bisa di bawah 0 (api padam)");
r = await call("ZANN", { to: "Carol", value: 9999999 }); assert.equal(r.body.flame.v, 99999); pass("nilai dibatasi 99999");

// 5. Validasi.
r = await call("ZANN", { to: "Carol", style: "neon" }); assert.equal(r.status, 400); pass("gaya tidak dikenal ditolak");
r = await call("ZANN", { to: "NoSuchUser", value: 1 }); assert.equal(r.status, 404); pass("target tidak ada = 404");
r = await call("ZANN", { to: "x", value: 1 }); assert.equal(r.status, 400); pass("username target tidak valid");

// 6. Cabut total; ada riwayat audit.
r = await call("ZANN", { to: "Carol", clear: true }); assert.equal(r.body.flame, null);
assert.deepEqual(await flameMap(env, ["carol"]), {}); pass("cabut total");
const log = DB.db.prepare("SELECT COUNT(*) AS n FROM account_flame_log WHERE to_lc='carol'").get();
assert.ok(log.n >= 5); pass("setiap perubahan tercatat di log");

// 7. Panel admin web (who sudah owner).
const aReq = new Request("http://x/", { method: "POST", body: JSON.stringify({ username: "@Bobby", value: 7 }) });
const aRes = await adminFlameSet(aReq, env, { username: "zann", role: "owner" }, { waitUntil() {} });
assert.equal(aRes.status, 200); assert.equal((await flameMap(env, ["bobby"])).bobby.v, 7); pass("panel admin web bisa menyetel");
console.log("semua lulus:", n);
