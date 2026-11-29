// Fungsi bersama untuk Worker ZANN MUSIC.

export const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extra },
  });

export function safeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const x = enc.encode(a), y = enc.encode(b);
  let diff = x.length ^ y.length;
  const n = Math.max(x.length, y.length);
  for (let i = 0; i < n; i++) diff |= (x[i] || 0) ^ (y[i] || 0);
  return diff === 0;
}

export const clip = (v, n) => (typeof v === "string" ? v.slice(0, n) : null);
export const int = (v) => (Number.isFinite(v) ? Math.trunc(v) : null);
export const dayOf = (ms) => new Date(ms).toISOString().slice(0, 10);

export async function readBody(request, limit) {
  const text = await request.text();
  if (text.length > limit) throw new Error("too large");
  return JSON.parse(text);
}

export const authIngest = (request, env) => safeEqual(request.headers.get("x-zann-key") || "", env.INGEST_KEY || "\0");

export function authAdmin(request, env) {
  const h = request.headers.get("authorization") || "";
  return safeEqual(h.replace(/^Bearer\s+/i, ""), env.ADMIN_TOKEN || "\0");
}

export async function all(env, sql, ...args) {
  const r = await env.DB.prepare(sql).bind(...args).all();
  return r.results || [];
}

export async function sha256(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
