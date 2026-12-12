// Jembatan ke LiveKit (server suara WebRTC) untuk Live Room. Tanpa dependensi: token JWT HS256 dibuat dengan WebCrypto.
// Secret Worker yang dibutuhkan: LIVEKIT_URL (wss://xxx.livekit.cloud), LIVEKIT_API_KEY, LIVEKIT_API_SECRET.
// API secret TIDAK PERNAH dikirim ke app; app hanya menerima token berumur pendek untuk satu room.

const TOKEN_TTL_S = 120;   // hanya untuk menyambung; setelah tersambung LiveKit memperbarui token sendiri
const API_TIMEOUT_MS = 4000;

export const voiceConfigured = (env) => !!(env.LIVEKIT_URL && env.LIVEKIT_API_KEY && env.LIVEKIT_API_SECRET);

export const voiceRoomName = (roomId) => "vibelys-" + roomId;

const b64url = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const b64urlJson = (o) => b64url(new TextEncoder().encode(JSON.stringify(o)));

async function signJwt(env, claims, ttl) {
  const now = Math.floor(Date.now() / 1000);
  // nbf = sekarang (bukan dimundurkan): LiveKit Cloud menolak token yang terbit sebelum batas pencabutan (revoke_token_ts).
  const head = b64urlJson({ alg: "HS256", typ: "JWT" }) + "." + b64urlJson({ iss: env.LIVEKIT_API_KEY, nbf: now, iat: now, exp: now + ttl, ...claims });
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(env.LIVEKIT_API_SECRET), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(head));
  return head + "." + b64url(new Uint8Array(sig));
}

/** Token masuk untuk satu peserta. Hanya boleh mengirim mikrofon (tanpa kamera, layar, atau data). */
export function voiceToken(env, { roomId, identity, name, canPublish }) {
  return signJwt(env, {
    sub: identity,
    name,
    video: {
      room: voiceRoomName(roomId),
      roomJoin: true,
      canSubscribe: true,
      canPublish,
      canPublishData: false,
      canPublishSources: ["microphone"],
    },
  }, TOKEN_TTL_S);
}

/** Panggilan RoomService (Twirp). Tidak pernah melempar: LiveKit sedang bermasalah tidak boleh menggagalkan aksi Host. */
async function roomService(env, roomId, method, body) {
  if (!voiceConfigured(env)) return null;
  try {
    const base = env.LIVEKIT_URL.trim().replace(/^ws/, "http").replace(/\/+$/, "");
    const token = await signJwt(env, { video: { room: voiceRoomName(roomId), roomAdmin: true } }, 60);
    const res = await fetch(base + "/twirp/livekit.RoomService/" + method, {
      method: "POST",
      headers: { authorization: "Bearer " + token, "content-type": "application/json" },
      body: JSON.stringify({ room: voiceRoomName(roomId), ...body }),
      signal: AbortSignal.timeout(API_TIMEOUT_MS),
    });
    return res.ok ? await res.json() : null;
  } catch {
    return null;
  }
}

/** Putus suara peserta dan cabut tokennya (pencabutan token berlaku di LiveKit Cloud). */
export const voiceRemove = (env, roomId, identity) =>
  roomService(env, roomId, "RemoveParticipant", { identity, revoke_token_ts: Math.floor(Date.now() / 1000) });

/** Izinkan / cabut hak mengirim suara. Saat dicabut, LiveKit langsung menurunkan track mic peserta. */
export const voiceSetCanPublish = (env, roomId, identity, canPublish) =>
  roomService(env, roomId, "UpdateParticipant", {
    identity,
    permission: { can_subscribe: true, can_publish: canPublish, can_publish_data: false, can_publish_sources: ["MICROPHONE"] },
  });

/** Daftar peserta yang sedang tersambung ke suara; null kalau tidak bisa ditanya. */
export async function voiceParticipants(env, roomId) {
  const r = await roomService(env, roomId, "ListParticipants", {});
  if (!r) return null;
  return (r.participants || []).map((p) => ({
    identity: p.identity,
    canPublish: !!(p.permission && (p.permission.can_publish ?? p.permission.canPublish)),
  }));
}
