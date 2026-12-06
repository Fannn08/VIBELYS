// Tes token suara + penegakan host mute / kick di LiveKit (LiveKit ditiru lewat fetch palsu).
// Jalankan: node --no-warnings admin-server/test/voice.test.mjs
import { DatabaseSync } from "node:sqlite";
import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import { sha256 } from "../src/util.js";
import { roomCreate, roomJoin, roomLeave, roomState, roomKick, roomMute, roomTransfer, roomVoice } from "../src/room.js";

function fakeD1() {
  const db = new DatabaseSync(":memory:");
  const mk = (sql, args = []) => ({
    bind: (...a) => mk(sql, a),
    run: async () => { db.prepare(sql).run(...args); return {}; },
    all: async () => ({ results: db.prepare(sql).all(...args) }),
    _exec: () => db.prepare(sql).run(...args),
  });
  return {
    db,
    prepare: (sql) => mk(sql),
    batch: async (stmts) => {
      db.exec("BEGIN");
      try { for (const s of stmts) s._exec(); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; }
      return [];
    },
  };
}

const DB = fakeD1();
const SECRET = "s".repeat(40);
const env = { DB, INGEST_KEY: "K", LIVEKIT_URL: "wss://demo.livekit.cloud/", LIVEKIT_API_KEY: "APIkey", LIVEKIT_API_SECRET: SECRET };
DB.db.exec("CREATE TABLE accounts (username_lc TEXT PRIMARY KEY, username TEXT NOT NULL, secret_hash TEXT NOT NULL, banned INTEGER NOT NULL DEFAULT 0)");
const secrets = {};
for (const [i, name] of ["Alice", "Bobby", "Carol"].entries()) {
  secrets[name] = String(i + 1).repeat(32);
  DB.db.prepare("INSERT INTO accounts (username_lc, username, secret_hash) VALUES (?, ?, ?)").run(name.toLowerCase(), name, await sha256(secrets[name]));
}

const calls = [];
let connected = [];
let down = false;
globalThis.fetch = async (url, init) => {
  if (down) throw new Error("network down");
  const method = url.split("/").pop();
  calls.push({ url, method, body: JSON.parse(init.body), auth: init.headers.authorization });
  return Response.json(method === "ListParticipants" ? { participants: connected } : {});
};

async function call(fn, as, body = {}, e = env) {
  const req = new Request("http://x/", { method: "POST", headers: { "x-zann-key": "K" }, body: JSON.stringify({ u: as, s: secrets[as], ...body }) });
  const res = await fn(req, e);
  return { status: res.status, body: await res.json() };
}
const ok = (r) => { assert.equal(r.status, 200, JSON.stringify(r.body)); return r.body; };
const err = (r, status, code) => { assert.equal(r.status, status, JSON.stringify(r.body)); assert.equal(r.body.error, code); };
const decode = (jwt) => {
  const [h, p, s] = jwt.split(".");
  assert.equal(createHmac("sha256", SECRET).update(h + "." + p).digest("base64url"), s, "tanda tangan JWT");
  return JSON.parse(Buffer.from(p, "base64url"));
};
const take = () => calls.splice(0);
let n = 0;
const test = async (name, fn) => { await fn(); console.log("ok  " + ++n + " " + name); };

const id = ok(await call(roomCreate, "Alice", { name: "Podcast", visibility: "public" })).room.id;
ok(await call(roomJoin, "Bobby", { room: id }));
take();

await test("voice: token anggota sah, hanya mikrofon, umur pendek", async () => {
  const r = ok(await call(roomVoice, "Bobby", { room: id }));
  assert.equal(r.url, "wss://demo.livekit.cloud/");
  assert.equal(r.can_publish, true);
  const c = decode(r.token);
  assert.equal(c.iss, "APIkey");
  assert.equal(c.sub, "bobby");
  assert.equal(c.video.room, "vibelys-" + id);
  assert.equal(c.video.roomJoin, true);
  assert.equal(c.video.canPublishData, false);
  assert.deepEqual(c.video.canPublishSources, ["microphone"]);
  assert.equal(c.video.roomAdmin, undefined);
  assert.equal(c.exp - c.iat, 120);
});
await test("voice: bukan anggota ditolak; belum dikonfigurasi = voice_unavailable", async () => {
  err(await call(roomVoice, "Carol", { room: id }), 403, "forbidden");
  err(await call(roomVoice, "Bobby", { room: id }, { DB, INGEST_KEY: "K" }), 503, "voice_unavailable");
});
await test("host mute mencabut hak bicara di LiveKit dan token berikutnya", async () => {
  take();
  ok(await call(roomMute, "Alice", { room: id, target: "Bobby", muted: true }));
  const [c] = take();
  assert.equal(c.method, "UpdateParticipant");
  assert.ok(c.url.startsWith("https://demo.livekit.cloud/twirp/livekit.RoomService/"));
  assert.equal(c.body.identity, "bobby");
  assert.equal(c.body.permission.can_publish, false);
  assert.equal(decode(c.auth.slice(7)).video.roomAdmin, true);
  const t = ok(await call(roomVoice, "Bobby", { room: id }));
  assert.equal(t.can_publish, false);
  assert.equal(decode(t.token).video.canPublish, false);
  ok(await call(roomMute, "Alice", { room: id, target: "Bobby", muted: false }));
  assert.equal(take()[0].body.permission.can_publish, true);
});
await test("bukan Host: tidak ada panggilan ke LiveKit", async () => {
  err(await call(roomMute, "Bobby", { room: id, target: "Alice", muted: true }), 403, "not_host");
  err(await call(roomKick, "Bobby", { room: id, target: "Alice" }), 403, "not_host");
  assert.equal(take().length, 0);
});
await test("LiveKit mati tidak menggagalkan aksi Host; sinkron berikutnya menambal", async () => {
  down = true;
  ok(await call(roomMute, "Alice", { room: id, target: "Bobby", muted: true }));
  down = false;
  take();
  connected = [{ identity: "bobby", permission: { can_publish: true } }, { identity: "intruder", permission: { can_publish: true } }, { identity: "alice", permission: { can_publish: true } }];
  DB.db.exec("DELETE FROM live_room_voice");
  ok(await call(roomState, "Alice", { room: id, rev: 0 }));
  const c = take();
  // Update dan Remove berjalan paralel, jadi urutannya tidak dijamin: yang dicek isinya, bukan urutannya.
  assert.equal(c[0].method, "ListParticipants");
  assert.deepEqual(c.slice(1).map((x) => [x.method, x.body.identity]).sort(), [["RemoveParticipant", "intruder"], ["UpdateParticipant", "bobby"]]);
  assert.equal(c.find((x) => x.method === "UpdateParticipant").body.permission.can_publish, false);
  ok(await call(roomState, "Alice", { room: id, rev: 0 }));
  assert.equal(take().length, 0, "dibatasi tiap 20 detik");
  connected = [];
});
await test("transfer ke peserta yang dibisukan memulihkan hak bicaranya", async () => {
  ok(await call(roomTransfer, "Alice", { room: id, target: "Bobby" }));
  const c = take();
  assert.equal(c[0].body.identity, "bobby");
  assert.equal(c[0].body.permission.can_publish, true);
});
await test("kick memutus suara + mencabut token; yang di-kick tidak dapat token", async () => {
  ok(await call(roomKick, "Bobby", { room: id, target: "Alice" }));
  const [c] = take();
  assert.equal(c.method, "RemoveParticipant");
  assert.equal(c.body.identity, "alice");
  assert.ok(c.body.revoke_token_ts > 0);
  err(await call(roomVoice, "Alice", { room: id }), 403, "kicked");
});
await test("keluar room memutus suara", async () => {
  ok(await call(roomJoin, "Carol", { room: id }));
  take();
  ok(await call(roomLeave, "Bobby", { room: id }));
  const c = take();
  assert.deepEqual(c.map((x) => [x.method, x.body.identity]), [["RemoveParticipant", "bobby"], ["UpdateParticipant", "carol"]]);
});
console.log("semua " + n + " tes suara lulus");
