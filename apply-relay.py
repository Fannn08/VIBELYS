# Menambah jalur email relay Gmail ke admin-server yang SUDAH ada di repo (tanpa menimpa file lain).
# Jalankan dari root repo: python3 apply-relay.py
import os, sys

def edit(path, pairs, marker="MAIL_RELAY_URL"):
    if not os.path.exists(path):
        print("MISS file tidak ada:", path); return False
    s = open(path, encoding="utf-8").read()
    if marker in s:
        print("SKIP sudah terpasang:", path); return True
    ok = True
    for i, (a, b) in enumerate(pairs, 1):
        if a not in s:
            print("MISS", path, "bagian", i); ok = False; continue
        s = s.replace(a, b, 1)
    if ok:
        open(path, "w", encoding="utf-8").write(s)
        print("OK  ", path)
    return ok

res = []
res.append(edit("admin-server/src/recovery.js", [
 ('const mailReady = (env) => !!(env.MAIL_FROM && (env.BREVO_API_KEY || env.RESEND_API_KEY));',
  'const mailReady = (env) => !!((env.MAIL_RELAY_URL && env.MAIL_RELAY_KEY) || (env.MAIL_FROM && (env.BREVO_API_KEY || env.RESEND_API_KEY)));'),
 ('  const from = String(env.MAIL_FROM).trim();\n  const tries = [];\n',
  '''  const from = String(env.MAIL_FROM || "").trim();
  const tries = [];
  // Relay Google Apps Script: kirim lewat Gmail sendiri, tanpa domain dan tanpa verifikasi telepon.
  if (env.MAIL_RELAY_URL && env.MAIL_RELAY_KEY) tries.push(async () => {
    const r = await fetch(String(env.MAIL_RELAY_URL).trim(), {
      method: "POST",
      redirect: "follow",
      headers: { "content-type": "text/plain;charset=utf-8" },
      body: JSON.stringify({ key: env.MAIL_RELAY_KEY, to, subject, text, name: "VIBELYS" }),
    });
    const t = await r.text().catch(() => "");
    let j = null; try { j = JSON.parse(t); } catch {}
    if (r.ok && j && j.ok) return { ok: true };
    return { ok: false, error: "relay " + r.status + ": " + ((j && j.error) || t).slice(0, 180) };
  });
'''),
 ('if (env.BREVO_API_KEY) tries.push', 'if (from && env.BREVO_API_KEY) tries.push'),
 ('if (env.RESEND_API_KEY) tries.push', 'if (from && env.RESEND_API_KEY) tries.push'),
 ('const cfg = { brevo: !!env.BREVO_API_KEY, resend: !!env.RESEND_API_KEY, from: !!env.MAIL_FROM };',
  'const cfg = { brevo: !!env.BREVO_API_KEY, resend: !!env.RESEND_API_KEY, relay: !!(env.MAIL_RELAY_URL && env.MAIL_RELAY_KEY), from: !!env.MAIL_FROM };'),
]))
res.append(edit("admin-server/src/admin.js", [
 ('+" · Resend: "+(r.config.resend?"ada":"kosong")', '+" · Resend: "+(r.config.resend?"ada":"kosong")+" · Relay Gmail: "+(r.config.relay?"ada":"kosong")'),
], marker="Relay Gmail"))
res.append(edit(".github/workflows/deploy-admin.yml", [
 ("          OWNER_USERNAME: ${{ secrets.OWNER_USERNAME }}\n        run: |",
  "          MAIL_RELAY_URL: ${{ secrets.MAIL_RELAY_URL }}\n          MAIL_RELAY_KEY: ${{ secrets.MAIL_RELAY_KEY }}\n          OWNER_USERNAME: ${{ secrets.OWNER_USERNAME }}\n        run: |"),
 ("          if [ -n \"$OWNER_USERNAME\" ]",
  "          if [ -n \"$MAIL_RELAY_URL\" ]; then printf '%s' \"$MAIL_RELAY_URL\" | npx --yes wrangler@4 secret put MAIL_RELAY_URL; fi\n          if [ -n \"$MAIL_RELAY_KEY\" ]; then printf '%s' \"$MAIL_RELAY_KEY\" | npx --yes wrangler@4 secret put MAIL_RELAY_KEY; fi\n          if [ -n \"$OWNER_USERNAME\" ]"),
]))
print("\nSEMUA OK" if all(res) else "\nADA YANG MISS, kirim hasil ini ke Claude")
sys.exit(0 if all(res) else 1)
