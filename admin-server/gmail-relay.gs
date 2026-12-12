// Relay email lewat Gmail sendiri (gratis, tanpa domain, tanpa verifikasi telepon).
// Pasang di script.google.com, lihat README. Ganti KEY dengan kata sandi acak panjang
// (nilai yang sama dipakai untuk secret MAIL_RELAY_KEY di GitHub).
var KEY = "GANTI_DENGAN_KUNCI_ACAK_PANJANG";

function doPost(e) {
  try {
    var b = JSON.parse(e.postData.contents);
    if (!b || b.key !== KEY) return out({ ok: false, error: "unauthorized" });
    var to = String(b.to || "");
    if (!/^[^\s@,;<>]+@[^\s@,;<>]+\.[^\s@,;<>]{2,}$/.test(to)) return out({ ok: false, error: "bad_to" });
    MailApp.sendEmail({ to: to, subject: String(b.subject || "").slice(0, 200), body: String(b.text || "").slice(0, 5000), name: String(b.name || "VIBELYS") });
    return out({ ok: true });
  } catch (err) {
    return out({ ok: false, error: String(err && err.message || err).slice(0, 150) });
  }
}

function out(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}
