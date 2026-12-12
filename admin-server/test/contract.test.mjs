// Tes kontrak Android <-> server: setiap path yang dipanggil klien Live Room (VsRoomApi.kt, VsRoomPhoto.kt) harus punya rute POST di index.js,
// dan kode error server harus dikenali (atau jatuh ke pemetaan status HTTP) di sisi Android.
// Jalankan: node --no-warnings admin-server/test/contract.test.mjs
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const here = new URL(".", import.meta.url);
const read = (p) => readFileSync(new URL(p, here), "utf8");
const vs = "../../app/src/main/kotlin/com/zann/music/feature/vsocial/";
const kotlin = read(vs + "VsRoomApi.kt") + read(vs + "VsRoomPhoto.kt");
const ui = read(vs + "VsRoomUi.kt") + kotlin;
const index = read("../src/index.js");
const room = read("../src/room.js");

// Path yang dipanggil klien: call(context, "x")
const clientPaths = new Set([...kotlin.matchAll(/\bcall\(context, "([a-z/]+)"/g)].map((m) => m[1]));
// Rute server: pathname === "/v1/room/x" dengan method POST
const serverPaths = new Set(
  [...index.matchAll(/request\.method === "POST" && pathname === "\/v1\/room\/([a-z/]+)"/g)].map((m) => m[1])
);

let n = 0;
const ok = (name) => console.log(`ok  ${++n} ${name}`);

assert.ok(clientPaths.size >= 12, `klien seharusnya memanggil >= 12 endpoint, ditemukan ${clientPaths.size}`);
const missing = [...clientPaths].filter((p) => !serverPaths.has(p));
assert.deepEqual(missing, [], `Endpoint dipanggil Android tapi tidak ada di server (HTTP 404): ${missing.join(", ")}`);
ok(`semua ${clientPaths.size} endpoint yang dipanggil Android punya rute POST di index.js`);

for (const p of ["create", "join", "list", "leave", "state", "chat/send", "chat/list", "chat/image", "chat/media", "watch", "voice", "kick", "mute", "transfer", "mic"]) {
  assert.ok(clientPaths.has(p), `Android tidak memanggil /v1/room/${p}`);
  assert.ok(serverPaths.has(p), `server tidak punya /v1/room/${p}`);
}
ok("endpoint inti room, chat, nobar dan suara ada di kedua sisi");

// Setiap rute room di index.js harus mengimpor fungsi yang benar-benar diekspor room.js
const imported = (index.match(/import \{([^}]+)\} from "\.\/room\.js"/) || [, ""])[1].split(",").map((s) => s.trim()).filter(Boolean);
for (const fn of imported) assert.match(room, new RegExp(`export (?:async )?function ${fn}\\b`), `room.js tidak mengekspor ${fn}`);
ok(`${imported.length} fungsi yang diimpor index.js diekspor room.js`);

// Kode error server vs pemetaan klien
const serverCodes = new Set([...room.matchAll(/fail\("([a-z_]+)"/g)].map((m) => m[1]));
const clientCodes = new Set([...ui.matchAll(/"([a-z_]+)"/g)].map((m) => m[1]));
const unmapped = [...serverCodes].filter((c) => !clientCodes.has(c));
// Kode tanpa pemetaan khusus tampil sebagai pesan error umum -> hanya dilaporkan.
if (unmapped.length) console.log(`    info: kode server tanpa pemetaan khusus di Android: ${unmapped.join(", ")}`);
for (const must of ["rate_limited", "kicked", "not_found", "wrong_password", "voice_unavailable"]) {
  assert.ok(serverCodes.has(must) || must === "voice_unavailable", `server tidak pernah mengirim ${must}`);
  assert.ok(clientCodes.has(must), `Android tidak memetakan ${must}`);
}
ok("kode error penting dipetakan di Android");

// Field balasan yang dibaca Android ada di server
for (const field of ["chat", "watch", "unchanged", "members", "msg", "messages", "last", "channel_avatar"]) {
  assert.ok(new RegExp(`\\b${field}\\b`).test(room), `room.js tidak menyebut field "${field}"`);
}
ok("field balasan yang dibaca Android (chat, watch, unchanged, members, msg, messages, last, channel_avatar) ada di room.js");

console.log(`\nSEMUA ${n} TES KONTRAK LULUS`);
